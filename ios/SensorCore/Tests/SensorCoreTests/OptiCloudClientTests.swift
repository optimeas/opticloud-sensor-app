import Foundation
import SensorCore
import Synchronization
import Testing

/// A transport that answers from a list of prepared answers and records the requests.
final class MockTransport: HTTPTransport {
    struct Answer {
        let status: Int
        let body: String
    }

    private let state: Mutex<(answers: [Answer], requests: [URLRequest])>

    init(_ answers: [Answer]) {
        state = Mutex((answers, []))
    }

    var requests: [URLRequest] { state.withLock { $0.requests } }

    func send(_ request: URLRequest) async throws -> (Data, HTTPURLResponse) {
        let answer = state.withLock { state in
            state.requests.append(request)
            return state.answers.removeFirst()
        }
        let response = HTTPURLResponse(url: request.url!, statusCode: answer.status, httpVersion: nil, headerFields: nil)!
        return (Data(answer.body.utf8), response)
    }
}

/// A JWT with the given claims and no valid signature; the client does not check it.
func jwt(_ claims: [String: Any]) -> String {
    let header = Data(#"{"alg":"none"}"#.utf8).base64URL
    let payload = try! JSONSerialization.data(withJSONObject: claims).base64URL
    return "\(header).\(payload).signature"
}

extension Data {
    var base64URL: String {
        base64EncodedString()
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
    }
}

func body(of request: URLRequest) throws -> JSONValue {
    try JSONDecoder().decode(JSONValue.self, from: request.httpBody ?? Data())
}

struct OptiCloudClientTests {
    let address = ServerAddress(parsing: "https://cloud.example.com")!
    let now = Date(timeIntervalSince1970: 1_760_000_000)

    let validToken = jwt(["tenantId": "t1", "projectId": "p1", "userId": "u1", "authorityDataId": "a1", "exp": 1_760_003_600])

    @Test func webFavoritesLeaveOutIncompleteEntries() async throws {
        let transport = MockTransport([.init(status: 200, body: """
            {"id":{"id":"u1"},"email":"user@example.com","authority":"TENANT_ADMIN","additionalInfo":{"lang":"de","favoritePages":[
              {"title":"Overview","icon":"dashboard","path":"/dashboards/d1","isLandingPage":true},
              {"title":"","icon":"star","path":"/devices"},
              {"title":"No path","icon":"star"},
              {"title":"Website","icon":"open_in_new","path":"https://www.example.com/"}
            ]}}
            """)])
        let client = OptiCloudClient(address: address, tokens: TokenPair(token: validToken, refreshToken: "r"), transport: transport, now: { now })
        let favorites = try await client.webFavorites()
        #expect(favorites == [Favorite(title: "Overview", path: "/dashboards/d1"), Favorite(title: "Website", path: "https://www.example.com/")])
        #expect(favorites.map(\.kind) == [.dashboard, .external])
        #expect(favorites.first?.dashboardId == "d1")
        #expect(transport.requests.first?.url?.path() == "/api/user-data")
        let query = URLComponents(url: transport.requests[0].url!, resolvingAgainstBaseURL: false)!.queryItems ?? []
        #expect(query == [URLQueryItem(name: "projectId", value: "p1")])
    }

    @Test(arguments: [
        (#"{"tenant":{"origin":"SELF_SIGNUP"},"authority":"TENANT_ADMIN"}"#, AccountDeletion.tenant),
        (#"{"tenant":{"origin":"SELF_SIGNUP"},"authority":"CUSTOMER_USER"}"#, .ownAccount),
        (#"{"tenant":{"origin":"ADMIN"},"authority":"TENANT_ADMIN"}"#, .askAdministrator),
        (#"{"tenant":{},"authority":"TENANT_ADMIN"}"#, .askAdministrator),
    ])
    func userDataSaysWhatMayBeDeleted(body: String, deletion: AccountDeletion) async throws {
        let transport = MockTransport([.init(status: 200, body: body)])
        let client = OptiCloudClient(address: address, tokens: TokenPair(token: validToken, refreshToken: "r"), transport: transport, now: { now })
        #expect(try await client.userData().deletion == deletion)
    }

    @Test func webFavoritesMayBeMissing() async throws {
        let transport = MockTransport([.init(status: 200, body: #"{"id":{"id":"u1"},"additionalInfo":null}"#)])
        let client = OptiCloudClient(address: address, tokens: TokenPair(token: validToken, refreshToken: "r"), transport: transport, now: { now })
        #expect(try await client.webFavorites().isEmpty)
    }

    @Test func dashboardsAreReadPageByPage() async throws {
        let transport = MockTransport([
            .init(status: 200, body: #"{"data":[{"id":{"entityType":"DASHBOARD","id":"d1"},"title":"One","projectIds":[]}],"hasNext":true}"#),
            .init(status: 200, body: #"{"data":[{"id":{"entityType":"DASHBOARD","id":"d2"},"title":"Two"}],"hasNext":false}"#),
        ])
        let client = OptiCloudClient(address: address, tokens: TokenPair(token: validToken, refreshToken: "r"), transport: transport, now: { now })
        let dashboards = try await client.dashboards(projectId: "p1")
        #expect(dashboards.map(\.id) == ["d1", "d2"])
        #expect(dashboards.map(\.title) == ["One", "Two"])
        let query = transport.requests.map { URLComponents(url: $0.url!, resolvingAgainstBaseURL: false)!.queryItems ?? [] }
        #expect(query[1].contains(URLQueryItem(name: "page", value: "1")))
        #expect(query[0].contains(URLQueryItem(name: "projectId", value: "p1")))
        #expect(transport.requests[0].url?.path() == "/api/dashboards")
    }

    @Test func favoriteKinds() {
        #expect(Favorite(title: "", path: "/home").kind == .home)
        #expect(Favorite(title: "", path: "/dashboards").kind == .dashboardList)
        #expect(Favorite(title: "", path: "/dashboards?x=1").kind == .dashboardList)
        #expect(Favorite(title: "", path: "/dashboards/d1?state=abc").dashboardId == "d1")
        #expect(Favorite(title: "", path: "/devices").kind == .deviceList)
        #expect(Favorite(title: "", path: "/devices/x/telemetry").kind == .device)
        #expect(Favorite(title: "", path: "/notes").kind == .page)
        #expect(Favorite(title: "", path: "https://example.com").kind == .external)
    }

    @Test func rolesOfTheSession() async throws {
        let transport = MockTransport([.init(status: 200, body: """
            [{"authorityId":{"id":"a1"},"authority":"TENANT_USER","tenant":{"id":"t1","name":"Example"},"enabled":true}]
            """)])
        let client = OptiCloudClient(address: address, tokens: TokenPair(token: validToken, refreshToken: "r"), transport: transport, now: { now })
        let roles = try await client.roles()
        #expect(roles.map(\.tenantName) == ["Example"])
        #expect(transport.requests.first?.url?.path() == "/api/auth/user/u1/authorities")
    }

    @Test func webSessionLeavesTheSessionOfTheApp() async throws {
        let browserToken = jwt(["exp": 1_760_007_200])
        let browserRefresh = jwt(["exp": 1_760_600_000])
        let transport = MockTransport([.init(status: 200, body: #"{"token":"\#(browserToken)","refreshToken":"\#(browserRefresh)"}"#)])
        let client = OptiCloudClient(address: address, tokens: TokenPair(token: validToken, refreshToken: "r"), transport: transport, now: { now })
        let session = try await client.webSession()
        #expect(session == TokenPair(token: browserToken, refreshToken: browserRefresh))
        #expect(try body(of: transport.requests[0]) == .object(["refreshToken": .string("r")]))
        #expect(await client.claims?.userId == "u1", "the app keeps its own token")
        let entries = WebSessionStorage.entries(for: session)
        #expect(entries["jwt_token"] == browserToken)
        #expect(entries["refresh_token"] == browserRefresh)
        #expect(entries["jwt_token_expiration"] == "1760007200000")
        #expect(entries["refresh_token_expiration"] == "1760600000000")
    }

    @Test func addressNeedsHTTPS() {
        #expect(ServerAddress(parsing: "http://cloud.example.com") == nil)
        #expect(ServerAddress(parsing: "cloud.example.com") == nil)
        #expect(ServerAddress(parsing: "https://") == nil)
        #expect(ServerAddress(parsing: " https://cloud.example.com/home/ ")?.text == "https://cloud.example.com")
        #expect(ServerAddress.official.host == "dashboard.opticloud.io")
    }

    @Test func rolesAreReadWithIdentifiersInBothForms() async throws {
        let transport = MockTransport([.init(status: 200, body: """
            [{"authorityId":{"id":"r1"},"authority":"TENANT_ADMIN","tenant":{"id":"t1","name":"Example"},"enabled":true,"projectCount":2},
             {"authorityId":{"entityType":"AUTHORITY_DATA","id":"r2"},"tenant":{"id":{"entityType":"TENANT","id":"t2"},"name":"Other"},"enabled":false}]
            """)])
        let client = OptiCloudClient(address: address, transport: transport, now: { now })
        let roles = try await client.roles(username: "user@example.com", password: "secret")
        #expect(roles.map(\.id) == ["r1", "r2"])
        #expect(roles.map(\.tenant?.id.id) == ["t1", "t2"])
        #expect(roles.map(\.enabled) == [true, false])
        let request = try #require(transport.requests.first)
        #expect(request.url?.absoluteString == "https://cloud.example.com/api/noauth/authorization")
        #expect(request.value(forHTTPHeaderField: "X-Authorization") == nil)
        #expect(try body(of: request) == .object(["username": .string("user@example.com"), "password": .string("secret")]))
    }

    @Test func loginWithCodeRequired() async throws {
        let transport = MockTransport([
            .init(status: 200, body: #"{"twoFactorRequired":true,"twoFactorToken":"tf","twoFactorEmail":"u***@example.com"}"#),
            .init(status: 200, body: #"{"token":"\#(validToken)","refreshToken":"r","twoFactorRequired":false}"#),
        ])
        let client = OptiCloudClient(address: address, transport: transport, now: { now })
        let result = try await client.login(username: "u", password: "p", authorityId: "r1")
        #expect(result == .codeRequired(twoFactorToken: "tf", email: "u***@example.com"))
        #expect(await !client.isSignedIn)
        try await client.verify(twoFactorToken: "tf", code: "123456")
        #expect(await client.isSignedIn)
        #expect(await client.claims?.noteClaims == NoteClaims(tenantId: "t1", projectId: "p1", authorityDataId: "a1"))
        #expect(transport.requests.last?.url?.path() == "/api/noauth/2fa/verify")
    }

    @Test func authorizedRequestsSendTheToken() async throws {
        let transport = MockTransport([.init(status: 200, body: #"{"data":[],"hasNext":false}"#)])
        let client = OptiCloudClient(
            address: address, tokens: TokenPair(token: validToken, refreshToken: "r"), transport: transport, now: { now }
        )
        _ = try await client.devices(projectId: "p1")
        let request = try #require(transport.requests.first)
        #expect(request.value(forHTTPHeaderField: "X-Authorization") == "Bearer \(validToken)")
        #expect(request.url?.absoluteString == "https://cloud.example.com/api/devices?projectId=p1&limit=100&page=0")
    }

    @Test func devicesAreReadPageByPage() async throws {
        let transport = MockTransport([
            .init(status: 200, body: #"{"data":[{"id":{"entityType":"DEVICE","id":"d1"},"name":"A","type":"optiCLOUD Sensor App"}],"hasNext":true}"#),
            .init(status: 200, body: #"{"data":[{"id":{"entityType":"DEVICE","id":"d2"},"name":"B","type":"Machine"}],"hasNext":false}"#),
        ])
        let client = OptiCloudClient(
            address: address, tokens: TokenPair(token: validToken, refreshToken: "r"), transport: transport, now: { now }
        )
        let devices = try await client.devices(projectId: "p1")
        #expect(devices.map(\.id) == ["d1", "d2"])
        #expect(devices.map(\.isSensorAppDevice) == [true, false])
        #expect(transport.requests.last?.url?.query()?.contains("page=1") == true)
    }

    @Test func expiredTokenIsRenewedAndTheRequestRepeatedOnce() async throws {
        let renewed = jwt(["exp": 1_760_007_200])
        let transport = MockTransport([
            .init(status: 401, body: #"{"status":401,"message":"Token has expired","errorCode":11}"#),
            .init(status: 200, body: #"{"token":"\#(renewed)","refreshToken":"r2"}"#),
            .init(status: 200, body: #"[]"#),
        ])
        let client = OptiCloudClient(
            address: address, tokens: TokenPair(token: validToken, refreshToken: "r1"), transport: transport, now: { now }
        )
        let stored = Mutex<TokenPair?>(nil)
        await client.onTokensChanged { pair in stored.withLock { $0 = pair } }
        _ = try await client.projects()
        #expect(transport.requests.map { $0.url!.path() } == ["/api/projects/enabled", "/api/auth/token", "/api/projects/enabled"])
        #expect(try body(of: transport.requests[1]) == .object(["refreshToken": .string("r1")]))
        #expect(transport.requests[2].value(forHTTPHeaderField: "X-Authorization") == "Bearer \(renewed)")
        #expect(stored.withLock { $0 } == TokenPair(token: renewed, refreshToken: "r2"))
    }

    @Test func tokenCloseToExpiryIsRenewedBeforeTheRequest() async throws {
        let expiring = jwt(["exp": 1_760_000_060])
        let transport = MockTransport([
            .init(status: 200, body: #"{"token":"\#(validToken)","refreshToken":"r2"}"#),
            .init(status: 200, body: #"[]"#),
        ])
        let client = OptiCloudClient(
            address: address, tokens: TokenPair(token: expiring, refreshToken: "r1"), transport: transport, now: { now }
        )
        _ = try await client.projects()
        #expect(transport.requests.map { $0.url!.path() } == ["/api/auth/token", "/api/projects/enabled"])
    }

    @Test func errorBodyIsReported() async throws {
        let transport = MockTransport([
            .init(status: 400, body: #"{"status":400,"message":"Device with such name already exists!","errorCode":31}"#),
        ])
        let client = OptiCloudClient(
            address: address, tokens: TokenPair(token: validToken, refreshToken: "r"), transport: transport, now: { now }
        )
        await #expect(throws: OptiCloudError.self) {
            _ = try await client.createDevice(name: "Phone")
        }
        #expect(try body(of: transport.requests[0]) == .object(["name": .string("Phone"), "type": .string("optiCLOUD Sensor App")]))
        do {
            _ = try await OptiCloudClient(
                address: address, tokens: TokenPair(token: validToken, refreshToken: "r"),
                transport: MockTransport([.init(status: 401, body: #"{"errorCode":10}"#)]), now: { now }
            ).projects()
        } catch let error as OptiCloudError {
            #expect(error.errorCode == OptiCloudError.Code.signInFailed)
        }
    }

    // The next three bodies were seen on optiCLOUD servers (see `docs/spec/sign-in.md`, Errors).

    @Test func errorBodyWithStatusAsNameIsRead() async {
        let client = OptiCloudClient(address: address, transport: MockTransport([
            .init(status: 401, body: #"{"status":"UNAUTHORIZED","message":"Authentication failed","errorCode":10,"timestamp":1760000000000}"#),
        ]), now: { now })
        await #expect(throws: OptiCloudError.api(status: 401, body: APIErrorBody(message: "Authentication failed", errorCode: 10))) {
            _ = try await client.login(username: "a@example.com", password: "wrong", authorityId: "r1")
        }
    }

    @Test func unknownUserIsSignInFailed() async {
        let client = OptiCloudClient(address: address, transport: MockTransport([
            .init(status: 400, body: #"{"timestamp":"2026-10-25T10:00:00.000+00:00","status":400,"error":"Bad Request","path":"/api/noauth/authorization"}"#),
        ]), now: { now })
        do {
            _ = try await client.roles(username: "nobody@example.com", password: "x")
            Issue.record("expected an error")
        } catch let error as OptiCloudError {
            #expect(error == .signInRejected(status: 400, message: nil))
            #expect(error.errorCode == OptiCloudError.Code.signInFailed)
        } catch {
            Issue.record("unexpected \(error)")
        }
    }

    @Test func lockedAccountKeepsTheServerMessage() async {
        let message = "Authentication Failed. Username was locked due to security policy."
        let client = OptiCloudClient(address: address, transport: MockTransport([
            .init(status: 500, body: #"{"status":500,"message":"\#(message)"}"#),
        ]), now: { now })
        await #expect(throws: OptiCloudError.api(status: 500, body: APIErrorBody(message: message, errorCode: nil))) {
            _ = try await client.roles(username: "a@example.com", password: "x")
        }
    }

    @Test func roleWithoutTenantIsReadButNotUsable() async throws {
        let client = OptiCloudClient(address: address, transport: MockTransport([
            .init(status: 200, body: """
                [{"authorityId":{"id":"r0"},"authority":"SYS_ADMIN","enabled":true},
                 {"authorityId":{"id":"r1"},"authority":"TENANT_ADMIN","tenant":{"id":"t1","name":"Example"},"enabled":true}]
                """),
        ]), now: { now })
        let roles = try await client.roles(username: "a@example.com", password: "x")
        #expect(roles.map(\.id) == ["r0", "r1"])
        #expect(roles.map(\.isUsable) == [false, true])
        #expect(roles.map(\.tenantName) == ["", "Example"])
    }

    @Test func requestsWithoutSessionFail() async {
        let client = OptiCloudClient(address: address, transport: MockTransport([]), now: { now })
        await #expect(throws: OptiCloudError.notSignedIn) {
            _ = try await client.projects()
        }
    }

    @Test func projectTreeAndCredentials() async throws {
        let transport = MockTransport([
            .init(status: 200, body: #"[{"id":{"id":"root"},"name":"Root","children":[{"id":{"id":"p1"},"name":"Main","children":[]}]}]"#),
            .init(status: 200, body: #"{"credentialsType":"ACCESS_TOKEN","credentialsId":"device-token","enabled":true}"#),
            .init(status: 200, body: #"[{"key":"sensorAppInstallation","value":"abc","lastUpdateTs":1760000000000}]"#),
            .init(status: 200, body: #"[{"key":"sensorAppInstallation","value":"abc","lastUpdateTs":1760000000000}]"#),
            .init(status: 200, body: ""),
        ])
        let client = OptiCloudClient(
            address: address, tokens: TokenPair(token: validToken, refreshToken: "r"), transport: transport, now: { now }
        )
        let projects = try await client.projects()
        #expect(projects.flatMap(\.flattened).map(\.name) == ["Root", "Main"])
        #expect(projects[0].childProjects?.first?.childProjects == nil)
        let credentials = try await client.credentials(deviceId: "d1")
        #expect(credentials.credentialsId == "device-token")
        let attributes = try await client.sharedAttributes(deviceId: "d1")
        #expect(attributes.first?.value == .string("abc"))
        try await client.setSharedAttributes(deviceId: "d1", ["sensorAppInstallation": .string("abc")])
        #expect(transport.requests.last?.url?.path() == "/api/plugins/telemetry/DEVICE/d1/attributes/SHARED_SCOPE")
        #expect(transport.requests.last?.httpMethod == "PUT")
    }

    /// optiCLOUD refuses POST for a key that exists and PUT for a key that is missing (see `docs/spec/sign-in.md`).
    @Test func sharedAttributesChangeExistingKeysAndCreateNewOnes() async throws {
        let transport = MockTransport([
            .init(status: 200, body: #"[{"key":"sensorAppInstallation","value":"other","lastUpdateTs":1760000000000}]"#),
            .init(status: 204, body: ""),
            .init(status: 200, body: ""),
        ])
        let client = OptiCloudClient(
            address: address, tokens: TokenPair(token: validToken, refreshToken: "r"), transport: transport, now: { now }
        )
        try await client.setSharedAttributes(deviceId: "d1", ["sensorAppInstallation": .string("mine"), "dashboard": .string("x")])
        let requests = transport.requests
        #expect(requests.count == 3)
        #expect(requests[0].httpMethod == "GET")
        #expect(requests[1].httpMethod == "PUT")
        #expect(try body(of: requests[1]) == .object(["sensorAppInstallation": .string("mine")]))
        #expect(requests[2].httpMethod == "POST")
        #expect(try body(of: requests[2]) == .object(["dashboard": .string("x")]))
    }
}

/// Creating an account and the dashboard from the template (see `docs/spec/onboarding.md`).
struct OnboardingClientTests {
    let address = ServerAddress(parsing: "https://cloud.example.com")!

    static let terms = Terms(lang: "en-US", updateTime: 1_797_000_000_000, text: "<p>Terms</p>")

    @Test func registrationSendsTheAcceptedTermsAndAccepts202WithoutBody() async throws {
        let transport = MockTransport([.init(status: 202, body: "")])
        let client = OptiCloudClient(address: address, transport: transport)
        try await client.register(email: " Anna@Example.com ", firstName: " Anna ", lastName: "Muster", terms: Self.terms)
        let request = try #require(transport.requests.first)
        #expect(request.url?.path() == "/api/noauth/registration")
        #expect(request.httpMethod == "POST")
        #expect(request.value(forHTTPHeaderField: "X-Authorization") == nil)
        #expect(try body(of: request) == .object([
            "email": .string("anna@example.com"), "firstName": .string("Anna"), "lastName": .string("Muster"),
            "lang": .string("en-US"), "acceptedTermsVersion": .number(1_797_000_000_000),
        ]))
    }

    @Test(arguments: [
        (400, #"{"message":"Terms changed","errorCode":31,"status":400}"#, OptiCloudClient.RegistrationError.refused),
        (404, "", .unavailable),
        (429, #"{"message":"Too many","errorCode":33,"status":429}"#, .tooManyAttempts),
        (400, #"{"message":"Too many","errorCode":33,"status":400}"#, .tooManyAttempts),
    ])
    func registrationErrors(status: Int, body: String, error: OptiCloudClient.RegistrationError) async throws {
        let client = OptiCloudClient(address: address, transport: MockTransport([.init(status: status, body: body)]))
        await #expect(throws: error) {
            try await client.register(email: "anna@example.com", firstName: "Anna", lastName: "Muster", terms: Self.terms)
        }
    }

    @Test func termsOfFreeAccountsAreReadInTheLanguageOfTheApp() async throws {
        let transport = MockTransport([.init(status: 200, body: #"{"defaultPolicy":{"type":"FREE_ACCOUNT","lang":"de-DE","updateTime":1797000000000,"text":"<p>Bedingungen</p>"},"other":1}"#)])
        let client = OptiCloudClient(address: address, transport: transport)
        let terms = try await client.freeAccountTerms(language: "de")
        #expect(terms == Terms(lang: "de-DE", updateTime: 1_797_000_000_000, text: "<p>Bedingungen</p>"))
        let request = try #require(transport.requests.first)
        #expect(request.url?.path() == "/api/noauth/policy-template")
        let query = URLComponents(url: request.url!, resolvingAgainstBaseURL: false)!.queryItems ?? []
        #expect(query == [URLQueryItem(name: "type", value: "FREE_ACCOUNT"), URLQueryItem(name: "lang", value: "de")])
    }

    @Test(arguments: [
        (200, #"{"defaultPolicy":{"type":"GENERAL","lang":"en-US","updateTime":1,"text":"x"}}"#),
        (200, #"{"defaultPolicy":{"updateTime":1687171419611,"text":"<p>General</p>"},"tenant":null}"#),
        (404, ""),
    ])
    func termsOfAnOlderOrClosedServerMeanNoNewAccounts(status: Int, body: String) async throws {
        let client = OptiCloudClient(address: address, transport: MockTransport([.init(status: status, body: body)]))
        await #expect(throws: OptiCloudClient.RegistrationError.unavailable) {
            try await client.freeAccountTerms(language: "en")
        }
    }

    @Test func deletingTheAccountSendsThePassword() async throws {
        let transport = MockTransport([.init(status: 204, body: "")])
        let client = OptiCloudClient(address: address, tokens: TokenPair(token: jwt(["projectId": "p1", "exp": 4_000_000_000]), refreshToken: "r"), transport: transport)
        try await client.deleteAccount(password: "secret")
        let request = try #require(transport.requests.first)
        #expect(request.url?.path() == "/api/account/delete")
        #expect(request.httpMethod == "POST")
        #expect(try body(of: request) == .object(["password": .string("secret")]))
    }

    @Test func deletingTheAccountWithAWrongPassword() async throws {
        let transport = MockTransport([.init(status: 400, body: #"{"message":"Wrong password","status":400}"#)])
        let client = OptiCloudClient(address: address, tokens: TokenPair(token: jwt(["projectId": "p1", "exp": 4_000_000_000]), refreshToken: "r"), transport: transport)
        await #expect(throws: OptiCloudClient.WrongPassword()) { try await client.deleteAccount(password: "wrong") }
    }

    @Test func dashboardFromTemplateReadsDefaultsCreatesAndSetsTheAttribute() async throws {
        let token = jwt(["tenantId": "t1", "projectId": "p1", "userId": "u1", "authorityDataId": "a1", "exp": 4_000_000_000])
        let template = Data(#"{"title":"x","configuration":{"entityAliases":{"a":{"filter":{"singleEntity":{"id":"${deviceId}"}}}},"widgets":{"w1":{"bundleAlias":"cards","typeAlias":"value_card","isSystemType":true,"config":{"title":"Steps"}}}}}"#.utf8)
        let transport = MockTransport([
            .init(status: 200, body: #"{"descriptor":{"defaultConfig":"{\"showTitle\":true,\"settings\":{\"units\":\"m\"}}"}}"#),
            .init(status: 200, body: #"{"id":{"id":"dash1","entityType":"DASHBOARD"}}"#),
            .init(status: 200, body: #"[{"key":"sensorAppInstallation","value":"abc","lastUpdateTs":1760000000000}]"#),
            .init(status: 200, body: ""),
        ])
        let client = OptiCloudClient(address: address, tokens: TokenPair(token: token, refreshToken: "r"), transport: transport)
        let id = try await client.createDashboard(fromTemplate: template, deviceId: "dev1", deviceName: "iPhone Anna")
        #expect(id == "dash1")
        let requests = transport.requests
        #expect(requests.count == 4)
        #expect(requests[0].url?.path() == "/api/widgetDescriptor")
        #expect(requests[0].url?.query()?.contains("bundleAlias=cards") == true)
        #expect(requests[1].url?.path() == "/api/dashboard")
        let created = try body(of: requests[1])
        #expect(created.jsonText.contains(#""id":"dev1""#))
        #expect(created.jsonText.contains(#""showTitle":true"#))
        #expect(requests[2].url?.path() == "/api/plugins/telemetry/DEVICE/dev1/values/attributes/SHARED_SCOPE")
        #expect(requests[3].url?.path() == "/api/plugins/telemetry/DEVICE/dev1/attributes/SHARED_SCOPE")
        #expect(requests[3].httpMethod == "POST")
        #expect(try body(of: requests[3]) == .object(["dashboard": .string("dash1")]))
    }
}
