import Foundation

/// Errors of the REST interface.
public enum OptiCloudError: Error, Hashable, Sendable {
    /// The server answered with an error body.
    case api(status: Int, body: APIErrorBody)
    /// The server answered with an error and no readable body.
    case http(status: Int)
    /// The server did not accept e-mail address and password, but sent no `errorCode`.
    case signInRejected(status: Int, message: String?)
    /// The answer did not have the expected form.
    case unexpectedAnswer
    /// The request needs a signed-in user.
    case notSignedIn

    /// The `errorCode` of the server, if there is one.
    public var errorCode: Int? {
        switch self {
        case .api(_, let body): body.errorCode
        case .signInRejected: Code.signInFailed
        default: nil
        }
    }

    /// The error codes the app distinguishes (see `docs/spec/sign-in.md`, Errors).
    public enum Code {
        public static let signInFailed = 10
        public static let tokenExpired = 11
        public static let accountExpired = 12
        public static let licenseLimit = 14
        public static let permissionMissing = 20
        public static let invalidRequest = 31
        public static let tooManyAttempts = 33
    }
}

/// Sends HTTP requests. `URLSession` is the transport of the app; tests replace it.
public protocol HTTPTransport: Sendable {
    func send(_ request: URLRequest) async throws -> (Data, HTTPURLResponse)
}

extension URLSession: HTTPTransport {
    public func send(_ request: URLRequest) async throws -> (Data, HTTPURLResponse) {
        let (data, response) = try await data(for: request)
        guard let http = response as? HTTPURLResponse else { throw OptiCloudError.unexpectedAnswer }
        return (data, http)
    }
}

/// The REST interface of optiCLOUD for sign-in, projects, devices, and their binding
/// (see `docs/spec/sign-in.md`).
///
/// The client keeps the user's tokens. It renews the session shortly before the access token expires and,
/// when the server reports an expired token, renews it and repeats the request once.
public actor OptiCloudClient {
    public let address: ServerAddress
    private let transport: HTTPTransport
    private let now: @Sendable () -> Date
    private var tokens: TokenPair?
    private var refreshTask: Task<TokenPair, Error>?
    private var tokensChanged: (@Sendable (TokenPair?) -> Void)?

    /// Renew the session when the access token expires within this time.
    public static let renewalMargin: TimeInterval = 120

    public init(
        address: ServerAddress,
        tokens: TokenPair? = nil,
        transport: HTTPTransport = URLSession.shared,
        now: @escaping @Sendable () -> Date = Date.init,
        tokensChanged: (@Sendable (TokenPair?) -> Void)? = nil
    ) {
        self.address = address
        self.tokens = tokens
        self.transport = transport
        self.now = now
        self.tokensChanged = tokensChanged
    }

    /// Called whenever the tokens change, so that the app can store the refresh token. Nil means signed out.
    public func onTokensChanged(_ handler: @escaping @Sendable (TokenPair?) -> Void) {
        tokensChanged = handler
    }

    public var isSignedIn: Bool { tokens != nil }

    /// The claims of the current access token.
    public var claims: AccessTokenClaims? {
        tokens.flatMap { try? AccessTokenClaims(jwt: $0.token) }
    }

    /// Forgets the tokens. The server does not invalidate them.
    public func signOut() {
        refreshTask?.cancel()
        refreshTask = nil
        setTokens(nil)
    }

    // MARK: Sign-in

    /// The user's roles, one per tenant. Issues no token.
    ///
    /// An unknown e-mail address is answered with status 400 and no `errorCode`; this counts as sign-in failed.
    public func roles(username: String, password: String) async throws -> [Role] {
        do {
            return try await send("POST", "/api/noauth/authorization", body: ["username": username, "password": password])
        } catch OptiCloudError.api(400, let body) where body.errorCode == nil {
            throw OptiCloudError.signInRejected(status: 400, message: body.message)
        }
    }

    // MARK: Creating an account

    /// Why no account was created.
    public enum RegistrationError: Error, Hashable, Sendable {
        /// Creating accounts is switched off on this server, or it has no terms of use for free accounts.
        case unavailable
        /// The server did not accept the registration (status 400): the terms changed, or the address was refused.
        case refused
        /// Too many new accounts from this network (`errorCode` 33).
        case tooManyAttempts
    }

    /// The terms of use for free accounts in a language, or in English if the server does not have them in it
    /// (see `docs/spec/onboarding.md`, Terms of use). Needs no sign-in.
    public func freeAccountTerms(language: String) async throws -> Terms {
        struct Policy: Decodable {
            let type: String?
            let lang: String?
            let updateTime: Int64?
            let text: String?
        }
        struct Answer: Decodable { let defaultPolicy: Policy? }
        do {
            let answer: Answer = try await send("GET", "/api/noauth/policy-template", query: [
                URLQueryItem(name: "type", value: Terms.freeAccount),
                URLQueryItem(name: "lang", value: language),
            ])
            // An older server ignores the type and answers with its general terms.
            guard let policy = answer.defaultPolicy, policy.type == Terms.freeAccount,
                  let lang = policy.lang, let version = policy.updateTime, let text = policy.text
            else { throw RegistrationError.unavailable }
            return Terms(lang: lang, updateTime: version, text: text)
        } catch OptiCloudError.api(404, _), OptiCloudError.http(404) {
            throw RegistrationError.unavailable
        }
    }

    /// Creates a tenant and a user in it, who gets an e-mail to activate the account
    /// (see `docs/spec/onboarding.md`, Creating an account). Needs no sign-in. The server answers the same for an
    /// address that has an account.
    public func register(email: String, firstName: String, lastName: String, terms: Terms) async throws {
        struct Registration: Encodable, Sendable {
            let email, firstName, lastName, lang: String
            let acceptedTermsVersion: Int64
        }
        let registration = Registration(
            email: email.trimmingCharacters(in: .whitespaces).lowercased(),
            firstName: firstName.trimmingCharacters(in: .whitespaces),
            lastName: lastName.trimmingCharacters(in: .whitespaces),
            lang: terms.lang,
            acceptedTermsVersion: terms.updateTime
        )
        do {
            let _: Empty = try await send("POST", "/api/noauth/registration", body: registration)
        } catch let error as OptiCloudError where error.errorCode == OptiCloudError.Code.tooManyAttempts {
            throw RegistrationError.tooManyAttempts
        } catch OptiCloudError.api(404, _), OptiCloudError.http(404) {
            throw RegistrationError.unavailable
        } catch OptiCloudError.api(400, _), OptiCloudError.http(400) {
            throw RegistrationError.refused
        }
    }

    // MARK: Deleting the account

    /// The password was not correct.
    public struct WrongPassword: Error, Hashable, Sendable {
        public init() {}
    }

    /// Deletes the account of the signed-in user, and with a tenant administrator of a self-created tenant the tenant
    /// (see `docs/spec/onboarding.md`, Deleting the account). Throws `WrongPassword` on status 400. Afterwards the
    /// session is not valid any more.
    public func deleteAccount(password: String) async throws {
        do {
            let _: Empty = try await authorized("POST", "/api/account/delete", body: ["password": password])
        } catch OptiCloudError.api(400, _), OptiCloudError.http(400) {
            throw WrongPassword()
        }
    }

    /// Signs in with a role. If the server requires a code, confirm it with `verify(twoFactorToken:code:)`.
    public func login(username: String, password: String, authorityId: String) async throws -> LoginResult {
        let response: LoginResponse = try await send(
            "POST", "/api/auth/login",
            body: ["username": username, "password": password, "authorityId": authorityId]
        )
        let result = try response.result()
        if case .signedIn(let pair) = result { setTokens(pair) }
        return result
    }

    /// Confirms the code sent by e-mail.
    public func verify(twoFactorToken: String, code: String) async throws {
        let response: LoginResponse = try await send(
            "POST", "/api/noauth/2fa/verify", body: ["twoFactorToken": twoFactorToken, "code": code]
        )
        setTokens(try response.tokens())
    }

    /// Renews the session. Concurrent calls share one request.
    @discardableResult
    public func refresh() async throws -> TokenPair {
        if let refreshTask { return try await refreshTask.value }
        guard let refreshToken = tokens?.refreshToken else { throw OptiCloudError.notSignedIn }
        let task = Task { () throws -> TokenPair in
            let response: LoginResponse = try await self.send(
                "POST", "/api/auth/token", body: ["refreshToken": refreshToken]
            )
            return try response.tokens()
        }
        refreshTask = task
        defer { refreshTask = nil }
        let pair = try await task.value
        setTokens(pair)
        return pair
    }

    /// A second session of the same user and role for the web application, so that a page opens without a new
    /// sign-in. The app keeps its own session; refresh tokens stay valid when they are used (see
    /// `docs/spec/favorites.md`, Opening a page).
    public func webSession() async throws -> TokenPair {
        guard let refreshToken = tokens?.refreshToken else { throw OptiCloudError.notSignedIn }
        let response: LoginResponse = try await send("POST", "/api/auth/token", body: ["refreshToken": refreshToken])
        return try response.tokens()
    }

    /// The roles of the signed-in user, in the same form as before sign-in (see `docs/spec/sign-in.md`, The session).
    public func roles() async throws -> [Role] {
        guard let userId = claims?.userId else { throw OptiCloudError.unexpectedAnswer }
        return try await authorized("GET", "/api/auth/user/\(userId)/authorities")
    }

    // MARK: Projects

    /// The project tree of the role.
    public func projects() async throws -> [Project] {
        try await authorized("GET", "/api/projects/enabled")
    }

    /// Moves the session into another project. The answer is a new token pair.
    public func selectProject(id: String) async throws {
        let response: LoginResponse = try await authorized("POST", "/api/auth/selectProject/\(id)")
        setTokens(try response.tokens())
    }

    // MARK: Devices

    /// All devices of a project, of every type, without those of its sub-projects. Filter with
    /// `Device.isSensorAppDevice`. `textSearch` matches the start of the name with regard to case.
    public func devices(projectId: String, textSearch: String? = nil) async throws -> [Device] {
        var devices: [Device] = []
        var page = 0
        while true {
            var query = [
                URLQueryItem(name: "projectId", value: projectId),
                URLQueryItem(name: "limit", value: "100"),
                URLQueryItem(name: "page", value: String(page)),
            ]
            if let textSearch, !textSearch.isEmpty {
                query.append(URLQueryItem(name: "textSearch", value: textSearch))
            }
            let result: Page<Device> = try await authorized("GET", "/api/devices", query: query)
            devices += result.data
            guard result.hasNext else { return devices }
            page += 1
        }
    }

    /// Creates a device of the app in the project of the session.
    public func createDevice(name: String) async throws -> Device {
        try await authorized("POST", "/api/devices", body: ["name": name, "type": SensorCore.deviceType])
    }

    public func credentials(deviceId: String) async throws -> DeviceCredentials {
        try await authorized("GET", "/api/device/\(deviceId)/credentials")
    }

    // MARK: Favorites

    /// The data of the signed-in user in the project of the session: the favorites of the role
    /// (see `docs/spec/favorites.md`) and who the user is (see `docs/spec/onboarding.md`, Deleting the account).
    public func userData() async throws -> UserData {
        guard let projectId = claims?.projectId else { throw OptiCloudError.unexpectedAnswer }
        let data: JSONValue = try await authorized(
            "GET", "/api/user-data", query: [URLQueryItem(name: "projectId", value: projectId)]
        )
        return UserData(data)
    }

    /// The favorites the user keeps in the web application, for the role of the session (see `docs/spec/favorites.md`).
    public func webFavorites() async throws -> [Favorite] {
        try await userData().favorites
    }

    /// All dashboards of a project.
    public func dashboards(projectId: String, textSearch: String? = nil) async throws -> [DashboardInfo] {
        var dashboards: [DashboardInfo] = []
        var page = 0
        while true {
            var query = [
                URLQueryItem(name: "projectId", value: projectId),
                URLQueryItem(name: "limit", value: "100"),
                URLQueryItem(name: "page", value: String(page)),
            ]
            if let textSearch, !textSearch.isEmpty {
                query.append(URLQueryItem(name: "textSearch", value: textSearch))
            }
            let result: Page<DashboardInfo> = try await authorized("GET", "/api/dashboards", query: query)
            dashboards += result.data
            guard result.hasNext else { return dashboards }
            page += 1
        }
    }

    public func dashboard(id: String) async throws -> DashboardInfo {
        try await authorized("GET", "/api/dashboard/info/\(id)")
    }

    // MARK: Dashboard from the template

    /// The `defaultConfig` of a widget type (see `docs/spec/onboarding.md`, Defaults of the widgets).
    public func widgetDefaults(_ type: DashboardTemplate.WidgetType) async throws -> JSONValue {
        let answer: JSONValue = try await authorized("GET", "/api/widgetDescriptor", query: [
            URLQueryItem(name: "isSystem", value: type.isSystem ? "true" : "false"),
            URLQueryItem(name: "bundleAlias", value: type.bundleAlias),
            URLQueryItem(name: "alias", value: type.typeAlias),
        ])
        guard case .object(let members) = answer, case .object(let descriptor)? = members["descriptor"],
              let defaults = descriptor["defaultConfig"]
        else { throw OptiCloudError.unexpectedAnswer }
        return defaults
    }

    /// Creates a dashboard in the project of the session and returns its identifier.
    public func createDashboard(_ dashboard: JSONValue) async throws -> String {
        let answer: JSONValue = try await authorized("POST", "/api/dashboard", body: dashboard)
        guard case .object(let members) = answer, case .object(let id)? = members["id"],
              case .string(let value)? = id["id"]
        else { throw OptiCloudError.unexpectedAnswer }
        return value
    }

    /// Creates the dashboard of a device from the template and makes it the default dashboard of the device
    /// (see `docs/spec/onboarding.md`, Dashboard from the template). Returns the identifier of the dashboard.
    public func createDashboard(fromTemplate template: Data, deviceId: String, deviceName: String) async throws -> String {
        let filled = try DashboardTemplate.fill(template, deviceId: deviceId, deviceName: deviceName)
        var defaults: [DashboardTemplate.WidgetType: JSONValue] = [:]
        for type in DashboardTemplate.widgetTypes(in: filled) {
            defaults[type] = try await widgetDefaults(type)
        }
        let dashboardId = try await createDashboard(DashboardTemplate.complete(filled, defaults: defaults))
        try await setSharedAttributes(deviceId: deviceId, ["dashboard": .string(dashboardId)])
        return dashboardId
    }

    // MARK: Journal

    /// Creates a note on a device (see `docs/spec/journal.md`, Note). The answer, the stored note, is not needed.
    public func createNote(_ request: NoteRequest) async throws {
        let _: Empty = try await authorized("POST", "/api/notes", body: request)
    }

    // MARK: Attributes

    public func sharedAttributes(deviceId: String) async throws -> [AttributeEntry] {
        try await authorized("GET", "/api/plugins/telemetry/DEVICE/\(deviceId)/values/attributes/SHARED_SCOPE")
    }

    /// Writes shared attributes (see `docs/spec/sign-in.md`, Binding). optiCLOUD creates keys with POST and refuses
    /// one that exists; it changes keys with PUT and refuses one that is missing. So the client reads the keys first,
    /// then changes the existing ones and creates the new ones.
    public func setSharedAttributes(deviceId: String, _ attributes: [String: JSONValue]) async throws {
        guard !attributes.isEmpty else { return }
        let path = "/api/plugins/telemetry/DEVICE/\(deviceId)/attributes/SHARED_SCOPE"
        let existing = Set(try await sharedAttributes(deviceId: deviceId).map(\.key))
        let changed = attributes.filter { existing.contains($0.key) }
        let added = attributes.filter { !existing.contains($0.key) }
        if !changed.isEmpty {
            let _: Empty = try await authorized("PUT", path, body: changed)
        }
        if !added.isEmpty {
            let _: Empty = try await authorized("POST", path, body: added)
        }
    }

    // MARK: Requests

    private struct Empty: Decodable {}

    private func setTokens(_ pair: TokenPair?) {
        tokens = pair
        tokensChanged?(pair)
    }

    /// Sends a request with the user's access token.
    private func authorized<Answer: Decodable>(
        _ method: String, _ path: String, query: [URLQueryItem] = [], body: (some Encodable & Sendable)? = nil as String?
    ) async throws -> Answer {
        guard tokens != nil else { throw OptiCloudError.notSignedIn }
        if let expiresAt = claims?.expiresAt, expiresAt.timeIntervalSince(now()) < Self.renewalMargin {
            try await refresh()
        }
        do {
            return try await send(method, path, query: query, body: body, token: tokens?.token)
        } catch let error as OptiCloudError where error.errorCode == OptiCloudError.Code.tokenExpired {
            try await refresh()
            return try await send(method, path, query: query, body: body, token: tokens?.token)
        }
    }

    private func send<Answer: Decodable>(
        _ method: String, _ path: String, query: [URLQueryItem] = [],
        body: (some Encodable & Sendable)? = nil as String?, token: String? = nil
    ) async throws -> Answer {
        var request = URLRequest(url: address.url(path: path, query: query))
        request.httpMethod = method
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        if let token {
            request.setValue("Bearer \(token)", forHTTPHeaderField: "X-Authorization")
        }
        if let body {
            request.setValue("application/json", forHTTPHeaderField: "Content-Type")
            request.httpBody = try JSONEncoder().encode(body)
        }

        let (data, response) = try await transport.send(request)
        guard (200..<300).contains(response.statusCode) else {
            if let body = try? JSONDecoder().decode(APIErrorBody.self, from: data) {
                throw OptiCloudError.api(status: response.statusCode, body: body)
            }
            throw OptiCloudError.http(status: response.statusCode)
        }
        if Answer.self == Empty.self, data.isEmpty || (try? JSONDecoder().decode(JSONValue.self, from: data)) != nil {
            return Empty() as! Answer
        }
        do {
            return try JSONDecoder().decode(Answer.self, from: data)
        } catch {
            throw OptiCloudError.unexpectedAnswer
        }
    }
}
