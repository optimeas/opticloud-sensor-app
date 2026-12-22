package com.optimeas.opticloudsensor.core.api

import com.optimeas.opticloudsensor.core.DashboardTemplate
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Errors of the REST interface. */
sealed class OptiCloudException(message: String) : Exception(message) {
    /** The server answered with an error. [errorCode] decides what the app does (see `docs/spec/sign-in.md`, Errors). */
    class Api(val status: Int, val errorCode: Int?, val serverMessage: String?, val path: String, val details: String? = null) :
        OptiCloudException("HTTP $status at $path, errorCode $errorCode: $serverMessage")

    /**
     * The answer did not have the expected form. [detail] says where, for support; it names keys and positions
     * but never values of the answer, which can hold tokens.
     */
    class UnexpectedAnswer(val detail: String? = null) : OptiCloudException("unexpected answer" + (detail?.let { ": $it" } ?: ""))

    /** The server does not let people create accounts: it is switched off, has no terms of use, or is too old. */
    class RegistrationUnavailable : OptiCloudException("registration unavailable")

    /** The server did not accept the input of the registration: the e-mail address or the version of the terms of use. */
    class RegistrationRefused(val serverMessage: String?) : OptiCloudException("registration refused: $serverMessage")

    /** The terms of use changed or were removed since the user accepted them; nothing was created. */
    class TermsChanged : OptiCloudException("terms of use changed")

    /** The server refused a request without sign-in because there were too many from this network or address. */
    class TooManyRequests(val serverMessage: String?) : OptiCloudException("too many requests: $serverMessage")

    /** The password that confirms the deletion of the account is wrong. */
    class WrongPassword : OptiCloudException("wrong password")

    /** The request needs a signed-in user. */
    class NotSignedIn : OptiCloudException("not signed in")

    /** The error codes the app distinguishes. */
    object Code {
        const val SIGN_IN_FAILED = 10
        const val TOKEN_EXPIRED = 11
        const val ACCOUNT_EXPIRED = 12
        const val LICENSE_LIMIT = 14
        const val PERMISSION_MISSING = 20
        const val INVALID_REQUEST = 31
        const val TOO_MANY_ATTEMPTS = 33
    }
}

/** The `errorCode` of the server, if this is an error answer of the REST interface. */
val Throwable.errorCode: Int? get() = (this as? OptiCloudException.Api)?.errorCode

/**
 * The REST interface of optiCLOUD for sign-in, projects, devices, and their binding (see `docs/spec/sign-in.md`).
 *
 * The client keeps the user's tokens. It renews the session when the access token expires within
 * [RENEWAL_MARGIN_SECONDS] and, when the server reports an expired token, renews it and repeats the request once.
 * [onTokensChanged] is called whenever the tokens change, so that the app can store them; null means signed out.
 */
class OptiCloudClient(
    val address: ServerAddress,
    tokens: TokenPair? = null,
    private val transport: HttpTransport = UrlConnectionTransport(),
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val onTokensChanged: (TokenPair?) -> Unit = {},
) {
    @Volatile
    var tokens: TokenPair? = tokens
        private set

    private val renewal = Mutex()

    val isSignedIn: Boolean get() = tokens != null

    /** The claims of the current access token. */
    val claims: AccessTokenClaims? get() = tokens?.let { runCatching { AccessTokenClaims.parse(it.token) }.getOrNull() }

    /** Forgets the tokens. The server does not invalidate them. */
    fun signOut() = setTokens(null)

    // Sign-in

    /** The user's roles, one per tenant. Issues no token. */
    suspend fun roles(username: String, password: String): List<Role> = try {
        send("POST", "/api/noauth/authorization", ListSerializer(Role.serializer()), body = obj("username" to username, "password" to password))
    } catch (e: OptiCloudException.Api) {
        // An unknown e-mail address is answered with status 400 and no errorCode.
        if (e.status != 400 || e.errorCode != null) throw e
        throw OptiCloudException.Api(e.status, OptiCloudException.Code.SIGN_IN_FAILED, e.serverMessage, e.path)
    }

    /**
     * The terms of use for free accounts in [lang], or in English when the server does not have them in it. Needs no
     * sign-in.
     */
    suspend fun freeAccountTerms(lang: String): FreeAccountTerms {
        val answer = try {
            send("GET", "/api/noauth/policy-template", JsonObject.serializer(), listOf("type" to FREE_ACCOUNT, "lang" to lang))
        } catch (e: OptiCloudException.Api) {
            throw if (e.status == 404) OptiCloudException.RegistrationUnavailable() else e
        }
        val terms = answer["defaultPolicy"] as? JsonObject
        fun member(key: String) = (terms?.get(key) as? JsonPrimitive)?.contentOrNull
        // A server without free accounts ignores the type and answers with its general terms.
        if (member("type") != FREE_ACCOUNT) throw OptiCloudException.RegistrationUnavailable()
        return FreeAccountTerms(
            version = member("updateTime")?.toLongOrNull() ?: throw OptiCloudException.UnexpectedAnswer("terms without updateTime"),
            lang = member("lang") ?: lang,
            html = member("text").orEmpty(),
        )
    }

    /**
     * Whether the server lets people create accounts. Null when the server does not know the request (an older
     * server); the terms of use then tell. Needs no sign-in.
     */
    suspend fun registrationEnabled(): Boolean? {
        val answer = try {
            send("GET", "/api/noauth/registration", JsonObject.serializer())
        } catch (e: OptiCloudException.Api) {
            if (e.status == 404) return null
            throw e
        }
        val enabled = answer["enabled"] as? JsonPrimitive ?: throw OptiCloudException.UnexpectedAnswer("registration without enabled")
        return enabled.contentOrNull?.toBooleanStrictOrNull() ?: throw OptiCloudException.UnexpectedAnswer("enabled is not a boolean")
    }

    /**
     * Creates a tenant and a user in it, who accepted [terms] and gets an e-mail to activate the account (see
     * `docs/spec/onboarding.md`, Creating an account). The server does not tell when the address already has an
     * account. Needs no sign-in.
     */
    suspend fun register(account: NewAccount, terms: FreeAccountTerms) {
        try {
            send<Unit>(
                "POST", "/api/noauth/registration", null,
                body = JsonObject(
                    obj(
                        "email" to account.email, "firstName" to account.firstName, "lastName" to account.lastName,
                        "lang" to terms.lang,
                    ) + ("acceptedTermsVersion" to JsonPrimitive(terms.version)),
                ),
            )
        } catch (e: OptiCloudException.Api) {
            throw when {
                e.status == 400 && e.details == TERMS_VERSION_MISMATCH -> OptiCloudException.TermsChanged()
                e.status == 400 -> OptiCloudException.RegistrationRefused(e.serverMessage)
                e.status == 404 -> OptiCloudException.RegistrationUnavailable()
                else -> e
            }
        }
    }

    /**
     * Asks the server to send the activation e-mail of an account created by the registration again (see
     * `docs/spec/onboarding.md`, Sending the e-mail again). The server answers the same whether it sent one or not.
     * Needs no sign-in.
     */
    suspend fun resendActivation(email: String) {
        try {
            send<Unit>("POST", "/api/noauth/registration/resend", null, body = obj("email" to email.trim().lowercase()))
        } catch (e: OptiCloudException.Api) {
            throw when (e.status) {
                400 -> OptiCloudException.RegistrationRefused(e.serverMessage)
                404 -> OptiCloudException.RegistrationUnavailable()
                429 -> OptiCloudException.TooManyRequests(e.serverMessage)
                else -> e
            }
        }
    }

    /** What deleting the account of the session removes. */
    suspend fun accountDeletion(): AccountDeletion {
        val user = userData()
        val origin = ((user["tenant"] as? JsonObject)?.get("origin") as? JsonPrimitive)?.contentOrNull
        return when {
            origin != "SELF_SIGNUP" -> AccountDeletion.NOT_OFFERED
            (user["authority"] as? JsonPrimitive)?.contentOrNull == "TENANT_ADMIN" -> AccountDeletion.TENANT
            else -> AccountDeletion.USER
        }
    }

    /** Deletes the account of the session for good, confirmed with the user's [password], and forgets the tokens. */
    suspend fun deleteAccount(password: String) {
        try {
            authorized<Unit>("POST", "/api/account/delete", null, body = obj("password" to password))
        } catch (e: OptiCloudException.Api) {
            throw if (e.status == 400) OptiCloudException.WrongPassword() else e
        }
        signOut()
    }

    /** Signs in with a role. If the server requires a code, confirm it with [verify]. */
    suspend fun login(username: String, password: String, authorityId: String): LoginResult {
        val result = send(
            "POST", "/api/auth/login", LoginResponse.serializer(),
            body = obj("username" to username, "password" to password, "authorityId" to authorityId),
        ).result()
        if (result is LoginResult.SignedIn) setTokens(result.tokens)
        return result
    }

    /** Confirms the code sent by e-mail. */
    suspend fun verify(twoFactorToken: String, code: String) {
        setTokens(send("POST", "/api/noauth/2fa/verify", LoginResponse.serializer(), body = obj("twoFactorToken" to twoFactorToken, "code" to code)).tokens())
    }

    /** Renews the session. A call that waited while another one renewed takes over its result. */
    suspend fun renew(): TokenPair {
        val before = tokens
        return renewal.withLock {
            val current = tokens ?: throw OptiCloudException.NotSignedIn()
            if (current !== before) return@withLock current
            send("POST", "/api/auth/token", LoginResponse.serializer(), body = obj("refreshToken" to current.refreshToken))
                .tokens()
                .also(::setTokens)
        }
    }

    /** The role of the running session, read from the user's roles; it carries the name of the tenant. */
    suspend fun sessionRole(): Role? {
        val claims = claims ?: throw OptiCloudException.NotSignedIn()
        val userId = claims.userId ?: throw OptiCloudException.UnexpectedAnswer("access token without userId")
        return authorized("GET", "/api/auth/user/$userId/authorities", ListSerializer(Role.serializer()))
            .firstOrNull { it.authorityId == claims.authorityDataId }
    }

    // Projects

    /** The project tree of the role. */
    suspend fun projects(): List<Project> = authorized("GET", "/api/projects/enabled", ListSerializer(Project.serializer()))

    /** Moves the session into another project. The answer is a new token pair. */
    suspend fun selectProject(projectId: String) {
        setTokens(authorized("POST", "/api/auth/selectProject/$projectId", LoginResponse.serializer()).tokens())
    }

    // Devices

    /**
     * All devices of exactly this project, without those of its sub-projects, of every type.
     * Keep those with [Device.isSensorAppDevice].
     */
    suspend fun devices(projectId: String, textSearch: String? = null): List<Device> {
        val devices = mutableListOf<Device>()
        var page = 0
        while (true) {
            val query = buildList {
                add("projectId" to projectId)
                add("limit" to PAGE_SIZE.toString())
                add("page" to page.toString())
                if (!textSearch.isNullOrEmpty()) add("textSearch" to textSearch)
            }
            val result = authorized("GET", "/api/devices", Page.serializer(Device.serializer()), query)
            devices += result.data
            if (!result.hasNext) return devices
            page++
        }
    }

    /** Creates a device of the app in the project of the session. */
    suspend fun createDevice(name: String): Device =
        authorized("POST", "/api/devices", Device.serializer(), body = obj("name" to name, "type" to DEVICE_TYPE))

    /**
     * Creates the first device of a new account, named [name]. If the server refuses the name as invalid, the app
     * tries it with " 2" to " 5" appended (see `docs/spec/onboarding.md`, Automatic setup).
     */
    suspend fun createFirstDevice(name: String): Device {
        var number = 1
        while (true) {
            try {
                return createDevice(if (number == 1) name else "$name $number")
            } catch (e: OptiCloudException.Api) {
                if (e.errorCode != OptiCloudException.Code.INVALID_REQUEST || number == 5) throw e
                number++
            }
        }
    }

    suspend fun credentials(deviceId: String): DeviceCredentials =
        authorized("GET", "/api/device/$deviceId/credentials", DeviceCredentials.serializer())

    // Attributes

    suspend fun sharedAttributes(deviceId: String): List<AttributeEntry> =
        authorized("GET", "/api/plugins/telemetry/DEVICE/$deviceId/values/attributes/SHARED_SCOPE", ListSerializer(AttributeEntry.serializer()))

    /**
     * Writes shared attributes. optiCLOUD creates keys only with POST and changes them only with PUT, so the
     * existing keys are read first.
     */
    suspend fun setSharedAttributes(deviceId: String, attributes: JsonObject) {
        val existing = sharedAttributes(deviceId).mapTo(HashSet()) { it.key }
        val (changed, created) = attributes.entries.partition { it.key in existing }
        val path = "/api/plugins/telemetry/DEVICE/$deviceId/attributes/SHARED_SCOPE"
        if (changed.isNotEmpty()) authorized<Unit>("PUT", path, null, body = JsonObject(changed.associate { it.toPair() }))
        if (created.isNotEmpty()) authorized<Unit>("POST", path, null, body = JsonObject(created.associate { it.toPair() }))
    }

    // Favorites

    /**
     * The favorites of the signed-in user in the role of the session, from `additionalInfo.favoritePages` of
     * `GET /api/user-data`, in their order. `GET /api/auth/user` answers with the user without the role and its favorites.
     * Entries without a title or a path are left out; whether the app can open a path is decided by
     * [com.optimeas.opticloudsensor.core.Favorites.url].
     */
    suspend fun favoritePages(): List<FavoritePage> {
        val pages = (userData()["additionalInfo"] as? JsonObject)?.get("favoritePages") as? JsonArray ?: return emptyList()
        return pages.mapNotNull { page ->
            val member = page as? JsonObject ?: return@mapNotNull null
            val title = (member["title"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
            val path = (member["path"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            if (title == null || path == null) null else FavoritePage(title, path)
        }
    }

    /** The signed-in user in the role of the session, with the tenant. */
    private suspend fun userData(): JsonObject =
        authorized("GET", "/api/user-data", JsonObject.serializer(), listOfNotNull(claims?.projectId?.let { "projectId" to it }))

    /** The dashboards of a project, all pages. */
    suspend fun dashboards(projectId: String, textSearch: String? = null): List<Dashboard> {
        val dashboards = mutableListOf<Dashboard>()
        var page = 0
        while (true) {
            val query = buildList {
                add("projectId" to projectId)
                add("limit" to PAGE_SIZE.toString())
                add("page" to page.toString())
                if (!textSearch.isNullOrEmpty()) add("textSearch" to textSearch)
            }
            val result = authorized("GET", "/api/dashboards", Page.serializer(Dashboard.serializer()), query)
            dashboards += result.data
            if (!result.hasNext) return dashboards
            page++
        }
    }

    /** The title of a dashboard, or null if it has none. */
    suspend fun dashboardTitle(dashboardId: String): String? =
        authorized("GET", "/api/dashboard/info/$dashboardId", DashboardInfo.serializer()).title?.takeIf { it.isNotBlank() }

    // Dashboard from the template

    /** The `defaultConfig` of a widget type (see `docs/spec/onboarding.md`, Defaults of the widgets). */
    private suspend fun widgetDefaults(type: DashboardTemplate.WidgetType): JsonElement {
        val query = listOf("isSystem" to "true", "bundleAlias" to type.bundleAlias, "alias" to type.typeAlias)
        val answer = authorized("GET", "/api/widgetDescriptor", JsonObject.serializer(), query)
        return (answer["descriptor"] as? JsonObject)?.get("defaultConfig")
            ?: throw OptiCloudException.UnexpectedAnswer("/api/widgetDescriptor: no defaults for $type")
    }

    /**
     * Creates the dashboard of a device from [template] and makes it the default dashboard of the device (see
     * `docs/spec/onboarding.md`, Dashboard from the template). Returns the identifier of the dashboard.
     */
    suspend fun createDashboard(template: JsonObject, deviceId: String, deviceName: String): String {
        val defaults = DashboardTemplate.widgetTypes(template).associateWith { widgetDefaults(it) }
        val body = DashboardTemplate.build(template, deviceId, deviceName, defaults)
        val dashboard = authorized("POST", "/api/dashboard", Dashboard.serializer(), body = body)
        setSharedAttributes(deviceId, JsonObject(mapOf("dashboard" to JsonPrimitive(dashboard.id))))
        return dashboard.id
    }

    /**
     * A second session of the same user and role, for the browser view (see `docs/spec/favorites.md`, Opening a page).
     * The client keeps its own token pair.
     */
    suspend fun secondSession(): TokenPair {
        val current = tokens ?: throw OptiCloudException.NotSignedIn()
        return send("POST", "/api/auth/token", LoginResponse.serializer(), body = obj("refreshToken" to current.refreshToken)).tokens()
    }

    // Requests

    /** Creates a note (see `docs/spec/journal.md`, Note). The answer, the stored note, is not needed. */
    suspend fun createNote(body: JsonObject) {
        authorized<Unit>("POST", "/api/notes", null, body = body)
    }

    private fun setTokens(pair: TokenPair?) {
        tokens = pair
        onTokensChanged(pair)
    }

    /** Sends a request with the user's access token. */
    private suspend fun <T> authorized(
        method: String,
        path: String,
        answer: DeserializationStrategy<T>?,
        query: List<Pair<String, String>> = emptyList(),
        body: JsonElement? = null,
    ): T {
        if (tokens == null) throw OptiCloudException.NotSignedIn()
        val exp = claims?.exp
        if (exp != null && exp * 1000 - nowMillis() < RENEWAL_MARGIN_SECONDS * 1000) renew()
        return try {
            send(method, path, answer, query, body, tokens?.token)
        } catch (e: OptiCloudException.Api) {
            if (e.errorCode != OptiCloudException.Code.TOKEN_EXPIRED) throw e
            renew()
            send(method, path, answer, query, body, tokens?.token)
        }
    }

    /** With [answer] null the answer is not read, and the function returns `Unit`. */
    @Suppress("UNCHECKED_CAST")
    private suspend fun <T> send(
        method: String,
        path: String,
        answer: DeserializationStrategy<T>?,
        query: List<Pair<String, String>> = emptyList(),
        body: JsonElement? = null,
        token: String? = null,
    ): T {
        val headers = buildMap {
            put("Accept", "application/json")
            if (token != null) put("X-Authorization", "Bearer $token")
            if (body != null) put("Content-Type", "application/json")
        }
        val response = transport.send(HttpRequest(method, address.url(path, query), headers, body?.toString()?.toByteArray()))
        val text = response.body.toString(Charsets.UTF_8)
        if (response.status !in 200..299) {
            val error = runCatching { json.decodeFromString(ApiErrorBody.serializer(), text) }.getOrNull()
            throw OptiCloudException.Api(response.status, error?.errorCode, error?.message, path, error?.detailsText)
        }
        if (answer == null) return Unit as T
        return try {
            json.decodeFromString(answer, text)
        } catch (e: OptiCloudException.UnexpectedAnswer) {
            throw OptiCloudException.UnexpectedAnswer("$path: ${e.detail}")
        } catch (e: Exception) {
            throw OptiCloudException.UnexpectedAnswer("$path: ${e.javaClass.simpleName}: ${parseProblem(e.message)}")
        }
    }

    /** The problem the JSON reader reports, without the excerpt of the answer it appends. */
    private fun parseProblem(message: String?): String =
        message.orEmpty().substringBefore("JSON input").substringBefore('\n').replace(Regex("""'[^']{24,}'"""), "'…'").trim()

    private fun obj(vararg members: Pair<String, String>) = JsonObject(members.associate { (key, value) -> key to JsonPrimitive(value) })

    companion object {
        /** Renew the session when the access token expires within this time. */
        const val RENEWAL_MARGIN_SECONDS = 120L

        private const val PAGE_SIZE = 100

        /** The type of the terms of use for free accounts. */
        private const val FREE_ACCOUNT = "FREE_ACCOUNT"

        /** The `details` of the answer to a registration whose terms of use are no longer the current ones. */
        private const val TERMS_VERSION_MISMATCH = "TERMS_VERSION_MISMATCH"

        private val json = Json { ignoreUnknownKeys = true }
    }
}
