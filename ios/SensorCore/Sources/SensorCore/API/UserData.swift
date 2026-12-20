import Foundation

/// What the app reads from `GET /api/user-data` for the project of the session.
public struct UserData: Hashable, Sendable {
    /// The favorites of the role in the web application (see `docs/spec/favorites.md`).
    public let favorites: [Favorite]
    /// How the tenant was created, `tenant.origin`; `SELF_SIGNUP` for a tenant of "Try optiCLOUD".
    public let tenantOrigin: String?
    /// The role of the user, such as `TENANT_ADMIN`.
    public let authority: String?

    public init(favorites: [Favorite] = [], tenantOrigin: String? = nil, authority: String? = nil) {
        self.favorites = favorites
        self.tenantOrigin = tenantOrigin
        self.authority = authority
    }

    init(_ json: JSONValue) {
        var origin: String?
        var authority: String?
        if case .object(let object) = json {
            if case .object(let tenant)? = object["tenant"], case .string(let value)? = tenant["origin"] { origin = value }
            if case .string(let value)? = object["authority"] { authority = value }
        }
        self.init(favorites: WebFavorites.favorites(inUserData: json), tenantOrigin: origin, authority: authority)
    }

    /// What the user may delete (see `docs/spec/onboarding.md`, Deleting the account).
    public var deletion: AccountDeletion {
        guard tenantOrigin == "SELF_SIGNUP" else { return .askAdministrator }
        return authority == "TENANT_ADMIN" ? .tenant : .ownAccount
    }
}

/// What deleting the account removes.
public enum AccountDeletion: Hashable, Sendable {
    /// The account and the tenant with all its users, devices, dashboards, and data.
    case tenant
    /// The user's own account; the tenant stays.
    case ownAccount
    /// Nothing: an administrator set the account up.
    case askAdministrator
}
