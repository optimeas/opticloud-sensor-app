package com.optimeas.opticloudsensor.core.api

import java.util.Base64
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A transport that answers from a list of rules and records every request. */
private class FakeTransport : HttpTransport {
    val requests = mutableListOf<HttpRequest>()
    private val rules = mutableListOf<Pair<(HttpRequest) -> Boolean, (HttpRequest) -> HttpResponse>>()

    fun on(method: String, path: String, answer: (HttpRequest) -> HttpResponse) {
        rules += { r: HttpRequest -> r.method == method && r.url.substringAfter("example.com").substringBefore('?') == path } to answer
    }

    override suspend fun send(request: HttpRequest): HttpResponse {
        requests += request
        return rules.lastOrNull { it.first(request) }?.second?.invoke(request) ?: error("no rule for ${request.method} ${request.url}")
    }
}

private fun ok(json: String) = HttpResponse(200, json.toByteArray())

private fun error(status: Int, errorCode: Int) =
    HttpResponse(status, """{"status":$status,"message":"detail","errorCode":$errorCode}""".toByteArray())

/** An unsigned JWT with the given claims. */
private fun jwt(exp: Long, projectId: String = "p1"): String {
    val encoder = Base64.getUrlEncoder().withoutPadding()
    val payload = """{"tenantId":"t1","projectId":"$projectId","userId":"u1","authorityDataId":"a1","exp":$exp}"""
    return encoder.encodeToString("{}".toByteArray()) + "." + encoder.encodeToString(payload.toByteArray()) + ".sig"
}

private fun HttpRequest.json(): JsonObject = Json.parseToJsonElement(body!!.toString(Charsets.UTF_8)).jsonObject

class OptiCloudClientTest {
    private val address = ServerAddress.parse("https://example.com")!!
    private val now = 1_760_000_000_000L
    private val fresh = TokenPair(jwt(exp = now / 1000 + 3600), "refresh-1")

    @Test
    fun rolesAndLoginWithoutCode() = runTest {
        val transport = FakeTransport()
        transport.on("POST", "/api/noauth/authorization") {
            ok("""[{"authorityId":{"id":"r1"},"authority":"TENANT_USER","tenant":{"id":{"entityType":"TENANT","id":"t1"},"name":"Example"},"enabled":true,"projectCount":3,"extra":1}]""")
        }
        transport.on("POST", "/api/auth/login") { ok("""{"token":"${fresh.token}","refreshToken":"refresh-1","twoFactorRequired":false}""") }
        val changes = mutableListOf<TokenPair?>()
        val client = OptiCloudClient(address, transport = transport, nowMillis = { now }, onTokensChanged = { changes += it })

        val roles = client.roles("user@example.com", "secret")
        assertEquals(listOf(Role("r1", "TENANT_USER", Role.Tenant("t1", "Example"), true, 3)), roles)
        assertEquals("secret", transport.requests[0].json().getValue("password").jsonPrimitive.content)

        val result = client.login("user@example.com", "secret", "r1")
        assertEquals(LoginResult.SignedIn(fresh), result)
        assertEquals("r1", transport.requests[1].json().getValue("authorityId").jsonPrimitive.content)
        assertEquals(listOf<TokenPair?>(fresh), changes)
        assertEquals("p1", client.claims?.projectId)
    }

    @Test
    fun roleWithoutTenantIsReadButNotUsable() = runTest {
        // As the production server lists a role without tenant at the front.
        val transport = FakeTransport()
        transport.on("POST", "/api/noauth/authorization") {
            ok("""[{"authorityId":{"id":"r0"},"authority":"SYS_ADMIN","enabled":true},{"authorityId":{"id":"r1"},"authority":"TENANT_ADMIN","tenant":{"id":{"id":"t1"},"name":"Example"},"enabled":true}]""")
        }
        val roles = OptiCloudClient(address, transport = transport).roles("u", "p")
        assertEquals(listOf(false, true), roles.map { it.isUsable })
        assertNull(roles[0].tenant)
    }

    @Test
    fun loginWithCode() = runTest {
        val transport = FakeTransport()
        transport.on("POST", "/api/auth/login") { ok("""{"twoFactorRequired":true,"twoFactorToken":"2fa","twoFactorEmail":"u***@example.com"}""") }
        transport.on("POST", "/api/noauth/2fa/verify") { ok("""{"token":"${fresh.token}","refreshToken":"refresh-1"}""") }
        val client = OptiCloudClient(address, transport = transport, nowMillis = { now })

        assertEquals(LoginResult.CodeRequired("2fa", "u***@example.com"), client.login("u", "p", "r1"))
        assertNull(client.tokens)
        client.verify("2fa", "123456")
        assertEquals(fresh, client.tokens)
        assertEquals(JsonObject(mapOf("twoFactorToken" to JsonPrimitive("2fa"), "code" to JsonPrimitive("123456"))), transport.requests[1].json())
    }

    @Test
    fun requestsCarryTheAccessToken() = runTest {
        val transport = FakeTransport()
        transport.on("GET", "/api/projects/enabled") {
            ok("""[{"id":{"entityType":"PROJECT","id":"p1"},"name":"Root","children":[{"id":{"id":"p2"},"name":"Child","children":[]}]}]""")
        }
        val client = OptiCloudClient(address, fresh, transport, nowMillis = { now })

        val projects = client.projects()
        assertEquals(listOf("Root" to 0, "Child" to 1), projects.single().flattened().map { (p, depth) -> p.name to depth })
        assertEquals("Bearer ${fresh.token}", transport.requests.single().headers["X-Authorization"])
    }

    @Test
    fun renewsShortlyBeforeExpiry() = runTest {
        val expiring = TokenPair(jwt(exp = now / 1000 + 60), "refresh-0")
        val transport = FakeTransport()
        transport.on("POST", "/api/auth/token") { ok("""{"token":"${fresh.token}","refreshToken":"refresh-1"}""") }
        transport.on("GET", "/api/projects/enabled") { ok("[]") }
        val client = OptiCloudClient(address, expiring, transport, nowMillis = { now })

        client.projects()
        assertEquals(listOf("/api/auth/token", "/api/projects/enabled"), transport.requests.map { it.url.substringAfter("example.com") })
        assertEquals("refresh-0", transport.requests[0].json().getValue("refreshToken").jsonPrimitive.content)
        assertEquals("Bearer ${fresh.token}", transport.requests[1].headers["X-Authorization"])
    }

    @Test
    fun doesNotRenewWellBeforeExpiry() = runTest {
        val transport = FakeTransport()
        transport.on("GET", "/api/projects/enabled") { ok("[]") }
        OptiCloudClient(address, TokenPair(jwt(exp = now / 1000 + 180), "r"), transport, nowMillis = { now }).projects()
        assertEquals(1, transport.requests.size)
    }

    @Test
    fun expiredTokenIsRenewedAndTheRequestRepeatedOnce() = runTest {
        val transport = FakeTransport()
        var calls = 0
        transport.on("GET", "/api/projects/enabled") { if (calls++ == 0) error(401, 11) else ok("[]") }
        transport.on("POST", "/api/auth/token") { ok("""{"token":"${fresh.token}","refreshToken":"refresh-2"}""") }
        val client = OptiCloudClient(address, fresh, transport, nowMillis = { now })

        client.projects()
        assertEquals(3, transport.requests.size)
        assertEquals("refresh-2", client.tokens?.refreshToken)

        calls = 0
        transport.on("GET", "/api/projects/enabled") { error(401, 11) }
        val e = assertFailsWith<OptiCloudException.Api> { client.projects() }
        assertEquals(11, e.errorCode)
    }

    @Test
    fun errorBodyGivesTheErrorCode() = runTest {
        val transport = FakeTransport()
        transport.on("POST", "/api/devices") { error(400, 31) }
        val client = OptiCloudClient(address, fresh, transport, nowMillis = { now })

        val e = assertFailsWith<OptiCloudException.Api> { client.createDevice("Phone") }
        assertEquals(31, e.errorCode)
        assertEquals("detail", e.serverMessage)
        assertEquals(JsonObject(mapOf("name" to JsonPrimitive("Phone"), "type" to JsonPrimitive(DEVICE_TYPE))), transport.requests.single().json())
    }

    @Test
    fun errorBodyWithStatusAsName() = runTest {
        // As POST /api/auth/login answers a wrong password on the test server.
        val transport = FakeTransport()
        transport.on("POST", "/api/auth/login") {
            HttpResponse(401, """{"status":"UNAUTHORIZED","message":"Authentication failed","errorCode":10,"timestamp":1792938638669,"details":null}""".toByteArray())
        }
        val e = assertFailsWith<OptiCloudException.Api> { OptiCloudClient(address, transport = transport).login("u", "p", "r") }
        assertEquals(401, e.status)
        assertEquals(10, e.errorCode)
        assertEquals("Authentication failed", e.serverMessage)
        assertEquals("/api/auth/login", e.path)
    }

    @Test
    fun unknownUserIsSignInFailed() = runTest {
        // As POST /api/noauth/authorization answers an unknown e-mail address on the test server.
        val transport = FakeTransport()
        transport.on("POST", "/api/noauth/authorization") {
            HttpResponse(400, """{"timestamp":"2026-10-25T14:30:38.586+00:00","status":400,"error":"Bad Request","path":"/api/noauth/authorization"}""".toByteArray())
        }
        val e = assertFailsWith<OptiCloudException.Api> { OptiCloudClient(address, transport = transport).roles("nobody@example.com", "p") }
        assertEquals(OptiCloudException.Code.SIGN_IN_FAILED, e.errorCode)
    }

    private val terms = FreeAccountTerms(1_797_000_000_000, "de-DE", "<p>Terms</p>")

    @Test
    fun registrationSendsTheTrimmedInputAndTheAcceptedTermsWithoutASession() = runTest {
        val transport = FakeTransport()
        transport.on("POST", "/api/noauth/registration") { HttpResponse(202, ByteArray(0)) }
        val account = NewAccount.of(" Anna@Example.com ", " Anna ", " Muster")!!
        OptiCloudClient(address, transport = transport, nowMillis = { now }).register(account, terms)
        val request = transport.requests.single()
        assertEquals(
            """{"email":"anna@example.com","firstName":"Anna","lastName":"Muster","lang":"de-DE","acceptedTermsVersion":1797000000000}""",
            request.json().toString(),
        )
        assertNull(request.headers["X-Authorization"])
        assertEquals(PendingAccount("anna@example.com", "Anna"), account.pending)
    }

    @Test
    fun registrationTellsRefusedInputFromASwitchedOffRegistration() = runTest {
        val transport = FakeTransport()
        val client = OptiCloudClient(address, transport = transport, nowMillis = { now })
        val account = NewAccount.of("anna@example.com", "Anna", "Muster")!!
        transport.on("POST", "/api/noauth/registration") { error(400, 31) }
        assertFailsWith<OptiCloudException.RegistrationRefused> { client.register(account, terms) }
        transport.on("POST", "/api/noauth/registration") { HttpResponse(404, ByteArray(0)) }
        assertFailsWith<OptiCloudException.RegistrationUnavailable> { client.register(account, terms) }
        transport.on("POST", "/api/noauth/registration") { error(429, 33) }
        assertEquals(33, assertFailsWith<OptiCloudException.Api> { client.register(account, terms) }.errorCode)
        transport.on("POST", "/api/noauth/registration") { HttpResponse(503, ByteArray(0)) }
        assertEquals(503, assertFailsWith<OptiCloudException.Api> { client.register(account, terms) }.status)
    }

    @Test
    fun registrationTellsChangedTermsByTheMarkerOfTheServer() = runTest {
        val transport = FakeTransport()
        val client = OptiCloudClient(address, transport = transport, nowMillis = { now })
        val account = NewAccount.of("anna@example.com", "Anna", "Muster")!!
        transport.on("POST", "/api/noauth/registration") {
            HttpResponse(400, """{"status":400,"message":"The current terms of use must be accepted!","errorCode":31,"details":"TERMS_VERSION_MISMATCH"}""".toByteArray())
        }
        assertFailsWith<OptiCloudException.TermsChanged> { client.register(account, terms) }
        // Details that are not this marker, or not a text, leave a refused registration.
        transport.on("POST", "/api/noauth/registration") {
            HttpResponse(400, """{"status":400,"message":"no","errorCode":31,"details":{"field":"email"}}""".toByteArray())
        }
        assertFailsWith<OptiCloudException.RegistrationRefused> { client.register(account, terms) }
    }

    @Test
    fun whetherCreatingAccountsIsSwitchedOn() = runTest {
        val transport = FakeTransport()
        val client = OptiCloudClient(address, transport = transport, nowMillis = { now })
        transport.on("GET", "/api/noauth/registration") { ok("""{"enabled":true}""") }
        assertEquals(true, client.registrationEnabled())
        assertNull(transport.requests.single().headers["X-Authorization"])
        transport.on("GET", "/api/noauth/registration") { ok("""{"enabled":false}""") }
        assertEquals(false, client.registrationEnabled())
        // An older server does not know the request.
        transport.on("GET", "/api/noauth/registration") { HttpResponse(404, ByteArray(0)) }
        assertNull(client.registrationEnabled())
        transport.on("GET", "/api/noauth/registration") { ok("""{}""") }
        assertFailsWith<OptiCloudException.UnexpectedAnswer> { client.registrationEnabled() }
        transport.on("GET", "/api/noauth/registration") { HttpResponse(503, ByteArray(0)) }
        assertEquals(503, assertFailsWith<OptiCloudException.Api> { client.registrationEnabled() }.status)
    }

    @Test
    fun resendingTheActivationEmail() = runTest {
        val transport = FakeTransport()
        val client = OptiCloudClient(address, transport = transport, nowMillis = { now })
        val path = "/api/noauth/registration/resend"
        transport.on("POST", path) { HttpResponse(202, ByteArray(0)) }
        client.resendActivation(" Anna@Example.com ")
        val request = transport.requests.single()
        assertEquals("""{"email":"anna@example.com"}""", request.json().toString())
        assertNull(request.headers["X-Authorization"])
        transport.on("POST", path) { error(400, 31) }
        assertFailsWith<OptiCloudException.RegistrationRefused> { client.resendActivation("anna@example.com") }
        transport.on("POST", path) { HttpResponse(404, ByteArray(0)) }
        assertFailsWith<OptiCloudException.RegistrationUnavailable> { client.resendActivation("anna@example.com") }
        transport.on("POST", path) { HttpResponse(429, ByteArray(0)) }
        assertFailsWith<OptiCloudException.TooManyRequests> { client.resendActivation("anna@example.com") }
        transport.on("POST", path) { HttpResponse(503, ByteArray(0)) }
        assertEquals(503, assertFailsWith<OptiCloudException.Api> { client.resendActivation("anna@example.com") }.status)
    }

    @Test
    fun termsOfUseOfFreeAccounts() = runTest {
        val transport = FakeTransport()
        val client = OptiCloudClient(address, transport = transport, nowMillis = { now })
        val path = "/api/noauth/policy-template"
        transport.on("GET", path) {
            ok("""{"defaultPolicy":{"type":"FREE_ACCOUNT","lang":"de-DE","updateTime":1797000000000,"text":"<p>Terms</p>"},"tenantPolicy":null}""")
        }
        assertEquals(terms, client.freeAccountTerms("de"))
        assertTrue(transport.requests.single().url.endsWith("?type=FREE_ACCOUNT&lang=de"))
        // A server that does not know free accounts answers with its general terms.
        transport.on("GET", path) { ok("""{"defaultPolicy":{"updateTime":1543497143145,"text":"general"}}""") }
        assertFailsWith<OptiCloudException.RegistrationUnavailable> { client.freeAccountTerms("de") }
        transport.on("GET", path) { error(404, 32) }
        assertFailsWith<OptiCloudException.RegistrationUnavailable> { client.freeAccountTerms("de") }
    }

    @Test
    fun whatDeletingTheAccountRemoves() = runTest {
        suspend fun deletion(user: String): AccountDeletion {
            val transport = FakeTransport()
            transport.on("GET", "/api/user-data") { ok(user) }
            return OptiCloudClient(address, fresh, transport, { now }).accountDeletion()
        }
        assertEquals(AccountDeletion.TENANT, deletion("""{"authority":"TENANT_ADMIN","tenant":{"origin":"SELF_SIGNUP"}}"""))
        assertEquals(AccountDeletion.USER, deletion("""{"authority":"TENANT_USER","tenant":{"origin":"SELF_SIGNUP"}}"""))
        assertEquals(AccountDeletion.NOT_OFFERED, deletion("""{"authority":"TENANT_ADMIN","tenant":{"origin":"ADMIN"}}"""))
        assertEquals(AccountDeletion.NOT_OFFERED, deletion("""{"authority":"TENANT_ADMIN"}"""))
    }

    @Test
    fun deletingTheAccountNeedsThePasswordAndEndsTheSession() = runTest {
        val transport = FakeTransport()
        val client = OptiCloudClient(address, fresh, transport, { now })
        transport.on("POST", "/api/account/delete") { error(400, 31) }
        assertFailsWith<OptiCloudException.WrongPassword> { client.deleteAccount("wrong") }
        assertTrue(client.isSignedIn)
        transport.on("POST", "/api/account/delete") { error(403, 20) }
        assertEquals(403, assertFailsWith<OptiCloudException.Api> { client.deleteAccount("secret") }.status)
        assertTrue(client.isSignedIn)
        transport.on("POST", "/api/account/delete") { HttpResponse(204, ByteArray(0)) }
        client.deleteAccount("secret")
        assertEquals("""{"password":"secret"}""", transport.requests.last().json().toString())
        assertEquals("Bearer ${fresh.token}", transport.requests.last().headers["X-Authorization"])
        assertTrue(!client.isSignedIn)
    }

    @Test
    fun newAccountNeedsAnAddressAndBothNames() {
        assertNull(NewAccount.of("anna", "Anna", "Muster"))
        assertNull(NewAccount.of("@example.com", "Anna", "Muster"))
        assertNull(NewAccount.of("anna@", "Anna", "Muster"))
        assertNull(NewAccount.of("anna@example.com", " ", "Muster"))
        assertNull(NewAccount.of("anna@example.com", "Anna", ""))
        val pending = PendingAccount("anna@example.com", "Anna")
        assertTrue(pending.isFor(" Anna@example.com"))
        assertTrue(!pending.isFor("ben@example.com"))
        assertEquals("Pixel 9 Anna", pending.deviceName("Pixel 9"))
    }

    @Test
    fun firstDeviceTriesOtherNames() = runTest {
        val transport = FakeTransport()
        val client = OptiCloudClient(address, fresh, transport, { now })
        fun names() = transport.requests.map { it.json().getValue("name").jsonPrimitive.content }
        transport.on("POST", "/api/devices") {
            if (transport.requests.size < 3) error(400, 31) else ok("""{"id":{"id":"d1"},"name":"Phone Anna 3","type":"x"}""")
        }
        assertEquals("d1", client.createFirstDevice("Phone Anna").id)
        assertEquals(listOf("Phone Anna", "Phone Anna 2", "Phone Anna 3"), names())

        transport.requests.clear()
        transport.on("POST", "/api/devices") { error(400, 31) }
        assertFailsWith<OptiCloudException.Api> { client.createFirstDevice("Phone Anna") }
        assertEquals(listOf("Phone Anna", "Phone Anna 2", "Phone Anna 3", "Phone Anna 4", "Phone Anna 5"), names())

        transport.requests.clear()
        transport.on("POST", "/api/devices") { error(403, 14) }
        assertFailsWith<OptiCloudException.Api> { client.createFirstDevice("Phone Anna") }
        assertEquals(1, names().size)
    }

    @Test
    fun errorWithoutBody() = runTest {
        val transport = FakeTransport()
        transport.on("GET", "/api/projects/enabled") { HttpResponse(502, ByteArray(0)) }
        val e = assertFailsWith<OptiCloudException.Api> { OptiCloudClient(address, fresh, transport, nowMillis = { now }).projects() }
        assertEquals(502, e.status)
        assertNull(e.errorCode)
    }

    @Test
    fun notSignedIn() = runTest {
        assertFailsWith<OptiCloudException.NotSignedIn> { OptiCloudClient(address, transport = FakeTransport()).projects() }
    }

    @Test
    fun devicesAreReadPageByPage() = runTest {
        val transport = FakeTransport()
        transport.on("GET", "/api/devices") { request ->
            if ("page=0" in request.url) {
                ok("""{"data":[{"id":{"entityType":"DEVICE","id":"d1"},"name":"Pump","type":"default"}],"hasNext":true}""")
            } else {
                ok("""{"data":[{"id":{"entityType":"DEVICE","id":"d2"},"name":"Anna's phone","type":"$DEVICE_TYPE","label":null}],"hasNext":false}""")
            }
        }
        val client = OptiCloudClient(address, fresh, transport, nowMillis = { now })

        val devices = client.devices("p1", textSearch = "an na")
        assertEquals(listOf("d1", "d2"), devices.map { it.id })
        assertEquals(listOf(false, true), devices.map { it.isSensorAppDevice })
        assertEquals(
            "https://example.com/api/devices?projectId=p1&limit=100&page=1&textSearch=an%20na",
            transport.requests[1].url,
        )
    }

    @Test
    fun credentialsAndBinding() = runTest {
        val transport = FakeTransport()
        transport.on("GET", "/api/device/d1/credentials") { ok("""{"credentialsType":"ACCESS_TOKEN","credentialsId":"tok","enabled":true}""") }
        transport.on("GET", "/api/plugins/telemetry/DEVICE/d1/values/attributes/SHARED_SCOPE") {
            ok("""[{"key":"sendRate","value":5,"lastUpdateTs":1},{"key":"sensorAppInstallation","value":"abc","lastUpdateTs":2}]""")
        }
        val client = OptiCloudClient(address, fresh, transport, nowMillis = { now })

        assertEquals(DeviceCredentials("ACCESS_TOKEN", "tok", true), client.credentials("d1"))
        val attributes = client.sharedAttributes("d1")
        assertEquals(Binding.THIS_PHONE, Binding.of(attributes, "abc"))
        assertEquals(Binding.OTHER_PHONE, Binding.of(attributes, "xyz"))
        assertEquals(Binding.NONE, Binding.of(attributes.take(1), "abc"))
    }

    @Test
    fun existingSharedAttributesAreChangedWithPutNewOnesCreatedWithPost() = runTest {
        // optiCLOUD answers POST for an existing key and PUT for a missing one with 400 (dev server, 2026-12-15).
        val path = "/api/plugins/telemetry/DEVICE/d1/attributes/SHARED_SCOPE"
        val transport = FakeTransport()
        transport.on("GET", "/api/plugins/telemetry/DEVICE/d1/values/attributes/SHARED_SCOPE") {
            ok("""[{"key":"sensorAppInstallation","value":"other","lastUpdateTs":2}]""")
        }
        transport.on("POST", path) { HttpResponse(200, ByteArray(0)) }
        transport.on("PUT", path) { HttpResponse(200, ByteArray(0)) }
        val client = OptiCloudClient(address, fresh, transport, nowMillis = { now })

        client.setSharedAttributes("d1", JsonObject(mapOf(BINDING_ATTRIBUTE to JsonPrimitive("abc"), "dashboard" to JsonPrimitive("db1"))))
        val writes = transport.requests.drop(1)
        assertEquals(listOf("PUT", "POST"), writes.map { it.method })
        assertEquals(JsonObject(mapOf(BINDING_ATTRIBUTE to JsonPrimitive("abc"))), writes[0].json())
        assertEquals(JsonObject(mapOf("dashboard" to JsonPrimitive("db1"))), writes[1].json())
    }

    @Test
    fun onlyNewSharedAttributesNeedNoPut() = runTest {
        val path = "/api/plugins/telemetry/DEVICE/d1/attributes/SHARED_SCOPE"
        val transport = FakeTransport()
        transport.on("GET", "/api/plugins/telemetry/DEVICE/d1/values/attributes/SHARED_SCOPE") { ok("[]") }
        transport.on("POST", path) { HttpResponse(200, ByteArray(0)) }
        val client = OptiCloudClient(address, fresh, transport, nowMillis = { now })

        client.setSharedAttributes("d1", JsonObject(mapOf(BINDING_ATTRIBUTE to JsonPrimitive("abc"))))
        assertEquals(listOf("GET", "POST"), transport.requests.map { it.method })
    }

    @Test
    fun authoritiesOfTheSessionUser() = runTest {
        val transport = FakeTransport()
        transport.on("GET", "/api/auth/user/u1/authorities") {
            ok("""[{"authorityId":{"id":"a0"},"authority":"TENANT_USER","tenant":{"id":{"id":"t0"},"name":"Other"},"enabled":true},{"authorityId":{"id":"a1"},"authority":"TENANT_ADMIN","tenant":{"id":{"id":"t1"},"name":"Example"},"enabled":true}]""")
        }
        val client = OptiCloudClient(address, fresh, transport, nowMillis = { now })

        assertEquals("Example", client.sessionRole()?.tenant?.name)
        assertEquals("Bearer ${fresh.token}", transport.requests.single().headers["X-Authorization"])
    }

    @Test
    fun sessionRoleIsNullWhenNoRoleMatches() = runTest {
        val transport = FakeTransport()
        transport.on("GET", "/api/auth/user/u1/authorities") { ok("""[{"authorityId":{"id":"a0"},"enabled":true}]""") }
        assertNull(OptiCloudClient(address, fresh, transport, nowMillis = { now }).sessionRole())
    }

    @Test
    fun unexpectedAnswer() = runTest {
        val transport = FakeTransport()
        transport.on("POST", "/api/auth/login") { ok("""{"twoFactorRequired":false}""") }
        assertIs<OptiCloudException.UnexpectedAnswer>(
            runCatching { OptiCloudClient(address, transport = transport).login("u", "p", "r") }.exceptionOrNull(),
        )
    }

    @Test
    fun unexpectedAnswerSaysWhereButShowsNoValues() = runTest {
        val transport = FakeTransport()
        transport.on("GET", "/api/projects/enabled") { ok("""[{"id":{"id":"p1"},"name":null,"secret":"eyJhbGciOiJIUzUxMiJ9.very-long-token-value"}]""") }
        val e = assertFailsWith<OptiCloudException.UnexpectedAnswer> { OptiCloudClient(address, fresh, transport, nowMillis = { now }).projects() }
        val detail = e.detail!!
        assertTrue(detail.startsWith("/api/projects/enabled: "), detail)
        assertTrue("eyJ" !in detail, detail)
    }

    @Test
    fun signOutForgetsTheTokens() {
        val changes = mutableListOf<TokenPair?>()
        val client = OptiCloudClient(address, fresh, FakeTransport(), onTokensChanged = { changes += it })
        client.signOut()
        assertTrue(!client.isSignedIn)
        assertEquals(listOf<TokenPair?>(null), changes)
    }
}

class ServerAddressTest {
    @Test
    fun acceptsHttpsWithHost() {
        assertEquals("https://cloud.example.com", ServerAddress.parse("  https://Cloud.Example.com/home?x=1 ")?.text)
        assertEquals("https://cloud.example.com:8443", ServerAddress.parse("https://cloud.example.com:8443/")?.text)
        assertEquals("cloud.example.com", ServerAddress.parse("https://cloud.example.com")?.mqttHost)
    }

    @Test
    fun refusesOtherAddresses() {
        assertNull(ServerAddress.parse("http://cloud.example.com"))
        assertNull(ServerAddress.parse("cloud.example.com"))
        assertNull(ServerAddress.parse("https://"))
        assertNull(ServerAddress.parse("https://exa mple.com"))
    }
}

class AccessTokenClaimsTest {
    @Test
    fun readsTheClaims() {
        val claims = AccessTokenClaims.parse(jwt(exp = 1_760_003_600, projectId = "p9"))
        assertEquals(AccessTokenClaims("t1", "p9", "u1", "a1", 1_760_003_600), claims)
    }

    @Test
    fun refusesSomethingElse() {
        assertFailsWith<OptiCloudException.UnexpectedAnswer> { AccessTokenClaims.parse("not a token") }
    }
}

class FavoritesApiTest {
    private val address = ServerAddress.parse("https://example.com")!!
    private val now = 1_760_000_000_000L
    private val fresh = TokenPair(jwt(exp = now / 1000 + 3600), "refresh-1")

    @Test
    fun favoritePagesLeaveOutEntriesWithoutTitleOrPath() = runTest {
        val transport = FakeTransport()
        transport.on("GET", "/api/user-data") {
            ok(
                """{"id":{"id":"u1"},"additionalInfo":{"favoritePages":[
                {"title":"Overview","path":"/dashboards/d1","icon":"dashboard","isLandingPage":true},
                {"path":"/devices"},{"title":"No path"},{"title":" ","path":"/home"},
                {"title":"Site","path":"https://www.optimeas.de/"}]}}""",
            )
        }
        val client = OptiCloudClient(address, fresh, transport, nowMillis = { now })
        assertEquals(
            listOf(FavoritePage("Overview", "/dashboards/d1"), FavoritePage("Site", "https://www.optimeas.de/")),
            client.favoritePages(),
        )
        assertTrue(transport.requests.single().url.endsWith("/api/user-data?projectId=${client.claims!!.projectId}"))
        transport.on("GET", "/api/user-data") { ok("""{"id":{"id":"u1"},"additionalInfo":null}""") }
        assertEquals(emptyList(), client.favoritePages())
    }

    @Test
    fun dashboardsAreReadPageByPage() = runTest {
        val transport = FakeTransport()
        transport.on("GET", "/api/dashboards") { request ->
            if ("page=0" in request.url) ok("""{"data":[{"id":{"entityType":"DASHBOARD","id":"d1"},"title":"One"}],"hasNext":true}""")
            else ok("""{"data":[{"id":{"entityType":"DASHBOARD","id":"d2"},"title":"Two"}],"hasNext":false}""")
        }
        transport.on("GET", "/api/dashboard/info/d1") { ok("""{"id":{"id":"d1"},"title":"One"}""") }
        val client = OptiCloudClient(address, fresh, transport, nowMillis = { now })
        assertEquals(listOf(Dashboard("d1", "One"), Dashboard("d2", "Two")), client.dashboards("p1", "O"))
        assertTrue(transport.requests[0].url.contains("projectId=p1") && transport.requests[0].url.contains("textSearch=O"))
        assertEquals("One", client.dashboardTitle("d1"))
    }

    @Test
    fun aSecondSessionLeavesTheTokensOfTheAppAsTheyAre() = runTest {
        val transport = FakeTransport()
        val second = TokenPair(jwt(exp = now / 1000 + 7200), "refresh-2")
        transport.on("POST", "/api/auth/token") { ok("""{"token":"${second.token}","refreshToken":"refresh-2"}""") }
        val changes = mutableListOf<TokenPair?>()
        val client = OptiCloudClient(address, fresh, transport, nowMillis = { now }, onTokensChanged = { changes += it })
        assertEquals(second, client.secondSession())
        assertEquals(fresh, client.tokens)
        assertTrue(changes.isEmpty())
        assertEquals("refresh-1", transport.requests.single().json().getValue("refreshToken").jsonPrimitive.content)
    }

    @Test
    fun aDashboardFromTheTemplateBecomesTheDefaultOfTheDevice() = runTest {
        val transport = FakeTransport()
        transport.on("GET", "/api/widgetDescriptor") { ok("""{"descriptor":{"defaultConfig":"{\"showTitle\":true,\"settings\":{\"a\":1}}"}}""") }
        transport.on("POST", "/api/dashboard") { ok("""{"id":{"entityType":"DASHBOARD","id":"d9"},"title":"T"}""") }
        val attributes = "/api/plugins/telemetry/DEVICE/dev1"
        transport.on("GET", "$attributes/values/attributes/SHARED_SCOPE") { ok("[]") }
        transport.on("POST", "$attributes/attributes/SHARED_SCOPE") { ok("") }
        val widget = """{"bundleAlias":"charts","typeAlias":"line","config":{"settings":{"b":2}}}"""
        val template = Json.parseToJsonElement(
            """{"title":"x","configuration":{"widgets":{"w1":$widget,"w2":$widget},"device":"${'$'}{deviceId}"}}""",
        ).jsonObject
        val client = OptiCloudClient(address, fresh, transport, nowMillis = { now })
        assertEquals("d9", client.createDashboard(template, "dev1", "A17"))
        // The defaults of a widget type are read once.
        assertEquals(listOf("GET", "POST", "GET", "POST"), transport.requests.map { it.method })
        assertTrue(transport.requests[0].url.endsWith("?isSystem=true&bundleAlias=charts&alias=line"))
        val body = transport.requests[1].json()
        assertEquals("optiCLOUD Sensor – A17", body.getValue("title").jsonPrimitive.content)
        val built = body.getValue("configuration").jsonObject
        assertEquals("dev1", built.getValue("device").jsonPrimitive.content)
        assertEquals(
            Json.parseToJsonElement("""{"showTitle":true,"settings":{"a":1,"b":2}}"""),
            built.getValue("widgets").jsonObject.getValue("w2").jsonObject["config"],
        )
        assertEquals("d9", transport.requests[3].json().getValue("dashboard").jsonPrimitive.content)
    }
}
