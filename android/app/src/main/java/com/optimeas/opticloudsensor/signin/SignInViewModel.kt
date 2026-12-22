package com.optimeas.opticloudsensor.signin

import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.optimeas.opticloudsensor.R
import com.optimeas.opticloudsensor.core.api.BINDING_ATTRIBUTE
import com.optimeas.opticloudsensor.core.api.Binding
import com.optimeas.opticloudsensor.core.api.Device
import com.optimeas.opticloudsensor.core.api.DeviceCredentials
import com.optimeas.opticloudsensor.core.api.FreeAccountTerms
import com.optimeas.opticloudsensor.core.api.LoginResult
import com.optimeas.opticloudsensor.core.api.NewAccount
import com.optimeas.opticloudsensor.core.api.OptiCloudException
import com.optimeas.opticloudsensor.core.api.Project
import com.optimeas.opticloudsensor.core.api.Role
import com.optimeas.opticloudsensor.core.api.ServerAddress
import com.optimeas.opticloudsensor.storage.AppModel
import com.optimeas.opticloudsensor.storage.DeviceChoice
import com.optimeas.opticloudsensor.storage.Named
import java.io.IOException
import javax.net.ssl.SSLException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** A message for the user, with the server's message as a detail for support. */
data class UserMessage(@param:StringRes val text: Int, val detail: String? = null)

/** A device in the list, with its binding to a phone. */
data class DeviceRow(val device: Device, val binding: Binding)

/** The steps of sign-in and device selection (see `docs/spec/sign-in.md`, Overview). */
sealed interface Step {
    data object Credentials : Step

    /** "Try optiCLOUD": creating an account (see `docs/spec/onboarding.md`). */
    data object Register : Step

    /**
     * The note to activate the account from the e-mail. The e-mail can be asked for again from [resendAt] on, a time of
     * [android.os.SystemClock.elapsedRealtime]; [resent] says that it was, [resendOffered] that the server allows it.
     */
    data class Activation(
        val email: String,
        val resendAt: Long = 0,
        val resent: Boolean = false,
        val resendOffered: Boolean = true,
    ) : Step

    data class Tenants(val roles: List<Role>) : Step

    data class Code(val role: Role, val twoFactorToken: String, val email: String) : Step

    /** The project tree, flattened depth first with the depth of each project; [current] is the session's project. */
    data class Projects(val projects: List<Pair<Project, Int>>, val current: String?) : Step

    data class Devices(val rows: List<DeviceRow>, val search: String = "") : Step
}

/** The input of the sign-in and of creating an account, kept while the user goes between the two. */
data class AccountForm(val address: String, val email: String = "", val firstName: String = "", val lastName: String = "")

data class SignInState(
    /** Whether the flow is shown. It ends when a device is chosen or the user leaves it. */
    val active: Boolean = false,
    val step: Step = Step.Credentials,
    val form: AccountForm = AccountForm(""),
    val busy: Boolean = false,
    val message: UserMessage? = null,
    /** The terms of use the user accepts when creating an account; null until the server has sent them. */
    val terms: FreeAccountTerms? = null,
    /** A device bound to another phone that the user wants to take over; asks for confirmation. */
    val takeOverCandidate: DeviceRow? = null,
    /** A new device whose dashboard could not be created; the flow ends with it once the user has read the note. */
    val deviceWithoutDashboard: Device? = null,
)

/**
 * Leads through sign-in and device selection (see `docs/spec/sign-in.md`). The password stays in memory only
 * until sign-in with the role is finished.
 */
class SignInViewModel(private val app: AppModel) : ViewModel() {
    private val _state = MutableStateFlow(SignInState(active = false))
    val state: StateFlow<SignInState> = _state.asStateFlow()

    private var email = ""
    private var password: String? = null
    private var tenant: Named? = null
    private var project: Named? = null
    private var projectCount = 0

    private val client get() = app.client

    /** Starts the flow: at the projects when the user is still signed in, otherwise at the credentials. */
    fun start() {
        val pending = app.pendingAccount
        val form = AccountForm(app.state.value.address.text, pending?.email.orEmpty(), pending?.firstName.orEmpty())
        _state.value = SignInState(active = true, form = form)
        if (client.isSignedIn) step { loadProjects() }
    }

    /** The language of the app, for the terms of use. */
    private var language = ""

    /** Opens "Try optiCLOUD" with what the user has entered for the sign-in, and reads the terms of use in [language]. */
    fun tryOptiCloud(addressText: String, email: String, language: String) {
        this.language = language
        _state.update { it.copy(form = it.form.copy(address = addressText, email = email), terms = null) }
        go(Step.Register)
        step {
            val address = ServerAddress.parse(addressText) ?: return@step
            val client = app.registrationClient(address)
            // An older server does not know whether it is switched on (null); its terms of use tell then.
            if (client.registrationEnabled() == false) throw OptiCloudException.RegistrationUnavailable()
            val terms = client.freeAccountTerms(language)
            _state.update { it.copy(terms = terms) }
        }
    }

    /** Creates the account. The next step tells the user to activate it from the e-mail. */
    fun register(form: AccountForm) {
        _state.update { it.copy(form = form) }
        step {
            val address = ServerAddress.parse(form.address)?.takeIf(Trial::isOffered) ?: run {
                show(UserMessage(R.string.error_address))
                return@step
            }
            val account = NewAccount.of(form.email, form.firstName, form.lastName) ?: run {
                show(UserMessage(R.string.error_email_refused))
                return@step
            }
            val accepted = _state.value.terms ?: return@step
            val client = app.registrationClient(address)
            try {
                client.register(account, accepted)
            } catch (e: OptiCloudException.TermsChanged) {
                termsChanged(client.freeAccountTerms(language))
                return@step
            } catch (e: OptiCloudException.RegistrationRefused) {
                // An older server refuses an old version of the terms like a wrong address; only the version tells.
                val current = client.freeAccountTerms(language)
                if (current.version == accepted.version) throw e
                termsChanged(current)
                return@step
            }
            app.pendingAccount = account.pending
            _state.update { it.copy(form = form.copy(email = account.email)) }
            // The server sent the first e-mail just now and allows the next one after a minute.
            go(Step.Activation(account.email, resendAt = SystemClock.elapsedRealtime() + RESEND_WAIT_MILLIS))
        }
    }

    /** The user accepts the [current] terms again; the form keeps its input. */
    private fun termsChanged(current: FreeAccountTerms) {
        _state.update { it.copy(terms = current) }
        show(UserMessage(R.string.error_terms_changed))
    }

    /**
     * From the form of "Try optiCLOUD": the account was created before, and its e-mail is asked for again (see
     * `docs/spec/onboarding.md`, Sending the e-mail again).
     */
    fun resendFromForm(form: AccountForm) {
        _state.update { it.copy(form = form) }
        val email = form.email.trim().lowercase()
        if (NewAccount.of(email, "-", "-") == null) return show(UserMessage(R.string.error_email_refused))
        step {
            // The form stays open until the server has taken the request, so that the user can correct the input.
            if (!requestResend(email)) return@step
            // After a new installation the app no longer knows the account; with the names filled in it sets it up
            // at the first sign-in as after a registration.
            if (app.pendingAccount?.isFor(email) != true) {
                NewAccount.of(email, form.firstName, form.lastName)?.let { app.pendingAccount = it.pending }
            }
            _state.update { it.copy(form = form.copy(email = email)) }
            go(Step.Activation(email, resendAt = SystemClock.elapsedRealtime() + RESEND_WAIT_MILLIS, resent = true))
        }
    }

    /** Asks the server to send the activation e-mail again. */
    fun resendActivation() {
        val current = _state.value.step as? Step.Activation ?: return
        if (!current.resendOffered || SystemClock.elapsedRealtime() < current.resendAt) return
        step {
            try {
                if (!requestResend(current.email)) return@step
            } catch (e: OptiCloudException.RegistrationUnavailable) {
                updateActivation { it.copy(resendOffered = false) }
                throw e
            }
            updateActivation { it.copy(resent = true, resendAt = SystemClock.elapsedRealtime() + RESEND_WAIT_MILLIS) }
        }
    }

    /** Sends the request for the activation e-mail; false when the address of the server is not usable. */
    private suspend fun requestResend(email: String): Boolean {
        val address = ServerAddress.parse(_state.value.form.address)?.takeIf(Trial::isOffered) ?: run {
            show(UserMessage(R.string.error_address))
            return false
        }
        app.registrationClient(address).resendActivation(email)
        return true
    }

    private fun updateActivation(change: (Step.Activation) -> Step.Activation) =
        _state.update { state -> (state.step as? Step.Activation)?.let { state.copy(step = change(it)) } ?: state }

    /** To the sign-in, with the e-mail address of the new account filled in. */
    fun signInAfterRegistration() = go(Step.Credentials)

    fun signIn(addressText: String, email: String, password: String) = step {
        _state.update { it.copy(form = it.form.copy(address = addressText, email = email)) }
        val address = ServerAddress.parse(addressText) ?: run {
            show(UserMessage(R.string.error_address))
            return@step
        }
        app.changeAddress(address)
        this.email = email.trim()
        this.password = password
        val all = client.roles(this.email, password)
        val roles = all.filter { it.isUsable }
        when (roles.size) {
            // Name the kinds of roles the account has, such as SYS_ADMIN, for support.
            0 -> show(UserMessage(R.string.error_no_tenant, all.mapNotNull { it.authority }.distinct().joinToString().ifEmpty { null }))
            1 -> login(roles.single())
            else -> go(Step.Tenants(roles.sortedBy { it.tenant!!.name.lowercase() }))
        }
    }

    fun chooseTenant(role: Role) = step { login(role) }

    fun submitCode(code: String) = step {
        val current = _state.value.step as? Step.Code ?: return@step
        client.verify(current.twoFactorToken, code.trim())
        signedIn(current.role)
    }

    /** Asks the server for a new code by signing in with the role again; there is no other request for it. */
    fun resendCode() = step {
        val current = _state.value.step as? Step.Code ?: return@step
        login(current.role)
    }

    fun chooseProject(chosen: Project) = step { enterProject(chosen) }

    fun search(text: String) = step { loadDevices(text) }

    fun refreshDevices() = step { loadDevices((_state.value.step as? Step.Devices)?.search ?: "") }

    /** Picks a device. A device bound to another phone is taken over only after confirmation. */
    fun choose(row: DeviceRow, takeOver: Boolean = false) {
        if (row.binding == Binding.OTHER_PHONE && !takeOver) {
            _state.update { it.copy(takeOverCandidate = row) }
            return
        }
        _state.update { it.copy(takeOverCandidate = null) }
        step {
            if (row.binding != Binding.THIS_PHONE) bind(row.device.id)
            finish(row.device)
        }
    }

    fun cancelTakeOver() = _state.update { it.copy(takeOverCandidate = null) }

    fun createDevice(name: String, withDashboard: Boolean) = step {
        setUpDevice(client.createDevice(name.trim()), withDashboard)
    }

    /** Binds a new device, creates its dashboard, and ends the flow with it. */
    private suspend fun setUpDevice(device: Device, withDashboard: Boolean) {
        bind(device.id)
        if (withDashboard && !createDashboard(device)) {
            _state.update { it.copy(deviceWithoutDashboard = device) }
        } else {
            finish(device)
        }
    }

    /** Ends the flow with the new device after the note that its dashboard is missing. */
    fun continueWithoutDashboard() {
        val device = _state.value.deviceWithoutDashboard ?: return
        _state.update { it.copy(deviceWithoutDashboard = null) }
        step { finish(device) }
    }

    /** Creates the dashboard of a new device from the template. A failure does not stop the flow. */
    private suspend fun createDashboard(device: Device): Boolean = try {
        client.createDashboard(app.dashboardTemplate(), device.id, device.name)
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    /** One step back. From the devices to the projects if there was a choice; otherwise the flow ends. */
    fun back() {
        val current = _state.value.step
        when {
            current is Step.Devices && projectCount > 1 -> step { loadProjects() }
            current is Step.Register -> go(Step.Credentials)
            current is Step.Activation -> go(Step.Register)
            current is Step.Tenants || current is Step.Code -> go(Step.Credentials)
            else -> _state.value = SignInState(active = false)
        }
    }

    // Steps

    private suspend fun login(role: Role) {
        val password = password ?: return go(Step.Credentials)
        when (val result = client.login(email, password, role.authorityId)) {
            is LoginResult.SignedIn -> signedIn(role)
            is LoginResult.CodeRequired -> go(Step.Code(role, result.twoFactorToken, result.email))
        }
    }

    private suspend fun signedIn(role: Role) {
        password = null
        tenant = role.tenant?.let { Named(it.id, it.name) }
        loadProjects()
    }

    private suspend fun loadProjects() {
        val flattened = client.projects().flatMap { it.flattened() }
        projectCount = flattened.size
        when (flattened.size) {
            0 -> show(UserMessage(R.string.error_permission_projects))
            1 -> enterProject(flattened.single().first, setUp = true)
            else -> go(Step.Projects(flattened, client.claims?.projectId))
        }
    }

    private suspend fun enterProject(chosen: Project, setUp: Boolean = false) {
        if (chosen.id != client.claims?.projectId) client.selectProject(chosen.id)
        project = Named(chosen.id, chosen.name)
        if (!setUp || !setUpNewAccount()) loadDevices("")
    }

    /**
     * Sets up the tenant after the first sign-in of an account the app created: a device, bound to this phone, with a
     * dashboard (see `docs/spec/onboarding.md`, Automatic setup). Returns false when this is not such a sign-in.
     */
    private suspend fun setUpNewAccount(): Boolean {
        val pending = app.pendingAccount?.takeIf { it.isFor(email) } ?: return false
        // The setup is tried once only.
        app.pendingAccount = null
        val rows = deviceRows("")
        if (rows.isNotEmpty()) return false
        try {
            setUpDevice(client.createFirstDevice(pending.deviceName(app.phoneName)), withDashboard = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The device selection shows the error, as after a normal sign-in. It lists a device that was created.
            go(Step.Devices(runCatching { deviceRows("") }.getOrDefault(rows)))
            throw e
        }
        return true
    }

    private suspend fun loadDevices(search: String) = go(Step.Devices(deviceRows(search), search))

    private suspend fun deviceRows(search: String): List<DeviceRow> {
        val claims = client.claims ?: throw OptiCloudException.NotSignedIn()
        val projectId = claims.projectId ?: throw OptiCloudException.UnexpectedAnswer()
        val devices = client.devices(projectId, search.trim()).filter { it.isSensorAppDevice }
        val rows = coroutineScope {
            devices.map { device ->
                async { DeviceRow(device, Binding.of(client.sharedAttributes(device.id), app.installationId)) }
            }.awaitAll()
        }
        return rows.sortedBy { it.device.name.lowercase() }
    }

    private suspend fun bind(deviceId: String) {
        client.setSharedAttributes(deviceId, JsonObject(mapOf(BINDING_ATTRIBUTE to JsonPrimitive(app.installationId))))
    }

    private suspend fun finish(device: Device) {
        val credentials = client.credentials(device.id)
        val token = credentials.credentialsId
        when {
            credentials.credentialsType != DeviceCredentials.ACCESS_TOKEN || token.isNullOrEmpty() ->
                show(UserMessage(R.string.error_not_access_token))
            credentials.enabled == false -> show(UserMessage(R.string.error_device_blocked))
            else -> {
                val claims = client.claims
                val tenant = tenant ?: sessionTenant() ?: app.state.value.device?.tenant ?: Named(claims?.tenantId ?: "", "")
                val project = project ?: Named(claims?.projectId ?: "", "")
                app.setDevice(DeviceChoice(tenant, project, Named(device.id, device.name)), token, settingsOf(device))
                _state.value = SignInState(active = false)
            }
        }
    }

    /** The shared attributes of the device; without them its settings come with the connection. */
    private suspend fun settingsOf(device: Device): Map<String, JsonElement>? = try {
        client.sharedAttributes(device.id).associate { it.key to it.value }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /**
     * The tenant of a running session, when the user picks a device without signing in again. Only its name is
     * missing, so a failure here does not stop the choice of the device.
     */
    private suspend fun sessionTenant(): Named? = try {
        client.sessionRole()?.tenant?.let { Named(it.id, it.name) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun go(step: Step) = _state.update { it.copy(step = step, message = null) }

    private fun show(message: UserMessage) = _state.update { it.copy(message = message) }

    /** Runs a step in the background, shows that it is busy, and turns errors into a message. */
    private fun step(block: suspend () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, message = null) }
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                show(messageFor(e))
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    /** What the app says about an error (see `docs/spec/sign-in.md`, Errors). */
    private fun messageFor(e: Exception): UserMessage = when (e) {
        is SSLException -> UserMessage(R.string.error_certificate, e.message)
        is IOException -> UserMessage(R.string.error_network, e.message)
        is OptiCloudException.RegistrationUnavailable -> UserMessage(R.string.error_sign_up_unavailable)
        is OptiCloudException.RegistrationRefused -> UserMessage(R.string.error_email_refused, e.serverMessage)
        is OptiCloudException.TooManyRequests -> UserMessage(R.string.error_too_many_resends, e.serverMessage)
        is OptiCloudException.NotSignedIn -> sessionExpired(null)
        is OptiCloudException.UnexpectedAnswer -> UserMessage(R.string.error_unexpected, e.detail)
        is OptiCloudException.Api -> {
            // For support: which request failed, and what the server said.
            val detail = "HTTP ${e.status}, ${e.path}" + (e.errorCode?.let { ", errorCode $it" } ?: "") +
                (e.serverMessage?.let { ": $it" } ?: "")
            when (e.errorCode) {
                OptiCloudException.Code.SIGN_IN_FAILED -> {
                    go(Step.Credentials)
                    UserMessage(R.string.error_sign_in_failed, detail)
                }
                // The client has already renewed the session once; it is over.
                OptiCloudException.Code.TOKEN_EXPIRED -> sessionExpired(detail)
                OptiCloudException.Code.ACCOUNT_EXPIRED -> UserMessage(R.string.error_account_expired, detail)
                OptiCloudException.Code.LICENSE_LIMIT -> UserMessage(R.string.error_license_limit, detail)
                OptiCloudException.Code.PERMISSION_MISSING -> UserMessage(permissionMessage(), detail)
                OptiCloudException.Code.INVALID_REQUEST -> UserMessage(invalidMessage(), detail)
                OptiCloudException.Code.TOO_MANY_ATTEMPTS -> UserMessage(
                    if (_state.value.step is Step.Register) R.string.error_too_many_sign_ups else R.string.error_too_many_attempts,
                    detail,
                )
                else -> UserMessage(R.string.error_server, detail)
            }
        }
        else -> UserMessage(R.string.error_unexpected, e.message)
    }

    private fun sessionExpired(detail: String?): UserMessage {
        app.signOut()
        go(Step.Credentials)
        return UserMessage(R.string.error_session_expired, detail)
    }

    /** Names the step that failed for lack of a permission. */
    private fun permissionMessage(): Int = when (_state.value.step) {
        is Step.Devices -> R.string.error_permission_device
        is Step.Projects -> R.string.error_permission_projects
        else -> R.string.error_permission
    }

    private fun invalidMessage(): Int =
        if (_state.value.step is Step.Devices) R.string.error_device_name else R.string.error_invalid

    private companion object {
        /** The server sends an address at most one activation e-mail a minute. */
        const val RESEND_WAIT_MILLIS = 60_000L
    }
}
