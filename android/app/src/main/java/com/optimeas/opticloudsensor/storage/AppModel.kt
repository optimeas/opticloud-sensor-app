package com.optimeas.opticloudsensor.storage

import android.content.Context
import android.os.Build
import android.provider.Settings as SystemSettings
import com.optimeas.opticloudsensor.BuildConfig
import com.optimeas.opticloudsensor.ReleaseNotes
import com.optimeas.opticloudsensor.StartScreen
import com.optimeas.opticloudsensor.Tab
import com.optimeas.opticloudsensor.connection.HiveMqConnector
import com.optimeas.opticloudsensor.connection.NetworkMonitor
import com.optimeas.opticloudsensor.core.TelemetryValue
import com.optimeas.opticloudsensor.core.api.BINDING_ATTRIBUTE
import com.optimeas.opticloudsensor.core.api.CountingTransport
import com.optimeas.opticloudsensor.core.api.UrlConnectionTransport
import com.optimeas.opticloudsensor.core.api.OptiCloudClient
import com.optimeas.opticloudsensor.core.api.PendingAccount
import com.optimeas.opticloudsensor.core.api.ServerAddress
import com.optimeas.opticloudsensor.core.api.TokenPair
import com.optimeas.opticloudsensor.core.connection.ConnectionService
import com.optimeas.opticloudsensor.core.connection.EventLog
import com.optimeas.opticloudsensor.core.connection.FileLogStore
import com.optimeas.opticloudsensor.core.connection.LogEntry
import com.optimeas.opticloudsensor.core.connection.MqttEndpoint
import com.optimeas.opticloudsensor.core.connection.TelemetryQueue
import com.optimeas.opticloudsensor.sensors.PhoneSensors
import com.optimeas.opticloudsensor.storage.SecretStore.Key
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** What the user interface shows of the app's lasting state. */
data class AppState(val address: ServerAddress, val signedIn: Boolean, val device: DeviceChoice?)

/**
 * The lasting state of the app: the address, the user's session, the chosen device and its token, and the
 * installation identifier (see `docs/spec/configuration.md`, Stored data), and the service layer of the
 * connection. One instance per process.
 */
class AppModel(context: Context, foreground: StateFlow<Boolean>) {
    private val assets = context.assets
    private val settings = Settings(context)
    private val secrets = SecretStore(context)

    /** The random identifier of this installation; it binds devices to this phone. Lower case with hyphens. */
    val installationId: String = secrets.get(Key.INSTALLATION_ID)
        ?: UUID.randomUUID().toString().also { secrets.set(Key.INSTALLATION_ID, it) }

    /** The name of the phone as the user set it in the system settings, else the model. */
    val phoneName: String =
        SystemSettings.Global.getString(context.contentResolver, SystemSettings.Global.DEVICE_NAME) ?: Build.MODEL

    /** The account the app created, until its first sign-in (see `docs/spec/onboarding.md`). */
    var pendingAccount: PendingAccount? by settings::pendingAccount

    private val _startScreen = MutableStateFlow(
        ReleaseNotes.startScreen(settings.lastSeenVersion, BuildConfig.VERSION_NAME, settings.deviceChoice != null),
    )

    /** The welcome or what is new, until the user closes it; null for none (see `docs/spec/whats-new.md`). */
    val startScreen: StateFlow<StartScreen?> = _startScreen.asStateFlow()

    init {
        if (_startScreen.value == null) settings.lastSeenVersion = BuildConfig.VERSION_NAME
    }

    /** The tab the app opens with. */
    var selectedTab: Tab
        get() = Tab.entries.firstOrNull { it.name == settings.selectedTab } ?: Tab.LIVE
        set(value) {
            settings.selectedTab = value.name
        }

    /** The log of the diagnosis; it survives a restart of the app. */
    val log = EventLog(FileLogStore(File(context.filesDir, "log.jsonl"))).also { it.add(LogEntry.Event.APP_STARTED) }

    private val network = NetworkMonitor(context)

    /** The app's own data volume, counted for MQTT and REST (see `docs/spec/connection.md`, Data volume). */
    val dataVolume = DataVolumeCounter(context, network)

    var client: OptiCloudClient = createClient(settings.address, storedTokens())
        private set

    private val _state = MutableStateFlow(AppState(settings.address, client.isSignedIn, settings.deviceChoice))
    val state: StateFlow<AppState> = _state.asStateFlow()

    /** The access token of the chosen device. Never shown and never logged. */
    val deviceToken: String? get() = secrets.get(Key.DEVICE_TOKEN)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    init {
        scope.launch {
            foreground.drop(1).collect { log.add(if (it) LogEntry.Event.FOREGROUND else LogEntry.Event.BACKGROUND) }
        }
    }

    val queue = TelemetryQueue(SqliteQueueStore(context))

    val sensors = PhoneSensors(context, network, dataVolume)

    /** The journal entries and their queue (see `docs/spec/journal.md`). */
    val journal = Journal(context, scope, { client }, { settings.deviceChoice?.device?.id }).also {
        it.follow(foreground, state.map { s -> s.signedIn }.distinctUntilChanged())
    }

    val connection = ConnectionService(
        scope = scope,
        connector = HiveMqConnector(),
        queue = queue,
        settingsStore = settings,
        source = sensors,
        binder = ::bind,
        installationId = installationId,
        endpoint = ::endpoint,
        network = network.available,
        staticAttributes = mapOf(
            "appVersion" to TelemetryValue.Text(BuildConfig.VERSION_NAME),
            "os" to TelemetryValue.Text("Android"),
            "osVersion" to TelemetryValue.Text(Build.VERSION.RELEASE),
            // Android has no public interface for the name a phone is sold under; this is the model identifier.
            "model" to TelemetryValue.Text(Build.MODEL),
        ),
        traffic = dataVolume,
        log = log,
    ).also {
        it.start()
        sensors.follow(scope, it.settings, foreground)
    }

    /** The favorites of the user (see `docs/spec/favorites.md`). */
    val favorites = FavoritesModel(context, scope, { client }, connection, { settings.deviceChoice })

    /**
     * Changes the address of the web application. This switches transmission off, disconnects, signs the user out,
     * and forgets the device, because the device belongs to the old server (see `docs/spec/configuration.md`,
     * Signing out and changing the device).
     */
    fun changeAddress(address: ServerAddress) {
        if (address == settings.address) return
        connection.setTransmitting(false)
        connection.disconnect()
        client.signOut()
        forgetDevice()
        settings.address = address
        client = createClient(address, null)
        _state.update { AppState(address, signedIn = false, device = null) }
    }

    /** A client for creating an account. It does not touch the session of the app. */
    fun registrationClient(address: ServerAddress) =
        OptiCloudClient(address, transport = CountingTransport(UrlConnectionTransport(), dataVolume))

    fun closeStartScreen() {
        settings.lastSeenVersion = BuildConfig.VERSION_NAME
        _startScreen.value = null
    }

    /** Deletes the session tokens. The device, its token, and the settings stay. */
    fun signOut() = client.signOut()

    /**
     * Deletes the account of the signed-in user and then everything on the phone that belongs to it (see
     * `docs/spec/onboarding.md`, Deleting the account). Once started it runs to its end, also when the caller is gone.
     */
    suspend fun deleteAccount(password: String) = scope.async {
        val client = client
        val userId = client.claims?.userId
        client.deleteAccount(password)
        connection.setTransmitting(false)
        connection.disconnect()
        forgetDevice()
        userId?.let(journal.queue::deleteAllOf)
        pendingAccount = null
        _state.update { it.copy(device = null) }
    }.await()

    /**
     * Uses [choice] from now on. The samples in the queue belong to the old device and are discarded; the user was
     * asked before (see `docs/spec/offline-queue.md`, Changing the device). [shared] are the shared attributes of the
     * device if they could be read.
     */
    fun setDevice(choice: DeviceChoice, token: String, shared: Map<String, JsonElement>?) {
        val deviceChanged = choice.device.id != settings.deviceChoice?.device?.id
        val tokenChanged = token != deviceToken
        if (deviceChanged) {
            queue.discardAll()
            connection.forgetManagedSettings()
        }
        secrets.set(Key.DEVICE_TOKEN, token)
        settings.deviceChoice = choice
        _state.update { it.copy(device = choice) }
        if (deviceChanged || tokenChanged) connection.deviceChanged()
        shared?.let(connection::deviceAttributesRead)
    }

    /** The template of the dashboard for a new device, `docs/spec/templates/dashboard.json`. */
    suspend fun dashboardTemplate(): JsonObject = withContext(Dispatchers.IO) {
        Json.parseToJsonElement(assets.open("dashboard.json").use { it.readBytes() }.decodeToString()).jsonObject
    }

    private fun forgetDevice() {
        queue.discardAll()
        connection.forgetManagedSettings()
        secrets.set(Key.DEVICE_TOKEN, null)
        settings.deviceChoice = null
    }

    private fun endpoint(): MqttEndpoint? {
        val token = deviceToken ?: return null
        if (settings.deviceChoice == null) return null
        return MqttEndpoint(settings.address.mqttHost, ServerAddress.MQTT_PORT, settings.clientId, token)
    }

    /** Binds the chosen device to this phone through the user's session (see `docs/spec/sign-in.md`, Binding). */
    private suspend fun bind(): Boolean {
        val device = settings.deviceChoice?.device ?: return false
        if (!client.isSignedIn) return false
        return runCatching {
            client.setSharedAttributes(device.id, JsonObject(mapOf(BINDING_ATTRIBUTE to JsonPrimitive(installationId))))
        }.isSuccess
    }

    private fun storedTokens(): TokenPair? {
        val token = secrets.get(Key.ACCESS_TOKEN) ?: return null
        val refreshToken = secrets.get(Key.REFRESH_TOKEN) ?: return null
        return TokenPair(token, refreshToken)
    }

    private fun createClient(address: ServerAddress, tokens: TokenPair?) =
        OptiCloudClient(address, tokens, CountingTransport(UrlConnectionTransport(), dataVolume), onTokensChanged = ::storeTokens)

    private fun storeTokens(tokens: TokenPair?) {
        secrets.set(Key.ACCESS_TOKEN, tokens?.token)
        secrets.set(Key.REFRESH_TOKEN, tokens?.refreshToken)
        // The client never reports during its construction, so the state exists by now.
        _state.update { it.copy(signedIn = tokens != null) }
    }
}
