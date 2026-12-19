package com.optimeas.opticloudsensor.core.connection

import com.optimeas.opticloudsensor.core.Catalog
import com.optimeas.opticloudsensor.core.DataVolume.Direction
import com.optimeas.opticloudsensor.core.JsonCodec
import com.optimeas.opticloudsensor.core.MqttPacketSize
import com.optimeas.opticloudsensor.core.Readings
import com.optimeas.opticloudsensor.core.Sample
import com.optimeas.opticloudsensor.core.Selection
import com.optimeas.opticloudsensor.core.SendFilter
import com.optimeas.opticloudsensor.core.SendMode
import com.optimeas.opticloudsensor.core.Telemetry
import com.optimeas.opticloudsensor.core.TelemetryValue
import com.optimeas.opticloudsensor.core.TestSignal
import com.optimeas.opticloudsensor.core.TrafficCounter
import com.optimeas.opticloudsensor.core.api.BINDING_ATTRIBUTE
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Keeps the settings of transmission across a restart of the app. */
interface SettingsStore {
    fun load(): DeviceSettings

    fun save(settings: DeviceSettings)
}

/** The sensors of the phone (see `docs/spec/sensors.md`). */
interface SensorSource {
    /** The keys of the items this phone offers. */
    val offered: Set<String>

    /** Measures the given items for a sample at [moment]. Values that are not available are missing. */
    fun measure(items: List<String>, moment: Moment): Map<String, TelemetryValue>
}

/**
 * The moment of a sample: its time stamp [now] in milliseconds, the maximum age of its values (see
 * `docs/spec/sensors.md`, Age of values), and whether it is a [tick] of the send rate rather than a sample sent by
 * the command `sendNow`.
 */
data class Moment(val now: Long, val maxAgeMillis: Long, val tick: Boolean)

/** What happens to the binding check (see `docs/spec/connection.md`, Checking the binding). */
fun interface Binder {
    /** Binds the device to this phone through the REST interface. Returns false if no user is signed in or it failed. */
    suspend fun bind(): Boolean
}

/**
 * What the app sends right now: since when transmission is on (null while it is off), the number of samples that went
 * into the queue since then, and the values of the last tick, rounded as they are sent.
 */
data class LiveState(val since: Long? = null, val samples: Long = 0, val values: Map<String, TelemetryValue> = emptyMap())

/**
 * The service layer of the connection (see `docs/spec/connection.md`): it connects as the device, keeps the
 * connection alive and reconnects, applies shared attributes and commands, samples the selected sensors while
 * transmission is on, and delivers the offline queue. It does not depend on the user interface.
 */
class ConnectionService(
    private val scope: CoroutineScope,
    private val connector: MqttConnector,
    private val queue: TelemetryQueue,
    private val settingsStore: SettingsStore,
    private val source: SensorSource,
    private val binder: Binder,
    private val installationId: String,
    /** The endpoint of the chosen device, or null if no device is chosen. */
    private val endpoint: () -> MqttEndpoint?,
    /** Whether the operating system reports a network. */
    private val network: StateFlow<Boolean>,
    /** Client attributes of the app and the phone, such as `appVersion` and `model`. */
    private val staticAttributes: Map<String, TelemetryValue>,
    private val clock: () -> Long = System::currentTimeMillis,
    private val random: () -> Double = Math::random,
    /** Counts the MQTT packets for the data volume (see `docs/spec/connection.md`, Data volume). */
    private val traffic: TrafficCounter = TrafficCounter.NONE,
    /** The log the diagnosis shows. */
    val log: EventLog = EventLog(clock = clock),
) {
    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private val _settings = MutableStateFlow(settingsStore.load())
    val settings: StateFlow<DeviceSettings> = _settings.asStateFlow()

    private val _live = MutableStateFlow(LiveState())
    val live: StateFlow<LiveState> = _live.asStateFlow()

    private val settingsLock = Any()
    private val control = Mutex()
    private var connection: Job? = null
    private val sendNow = Channel<Unit>(Channel.CONFLATED)

    /** Starts the service: connects if the user wished so before, and samples while transmission is on. */
    fun start() {
        scope.launch { transmit() }
        if (settings.value.connected) scope.launch { control.withLock { restartConnection() } }
    }

    /** The user connects: Disconnected or Refused → Connecting. */
    fun connect() {
        changeSettings { it.copy(connected = true) }
        scope.launch {
            control.withLock {
                if (connection?.isActive != true) restartConnection()
            }
        }
    }

    /** The user disconnects: any state → Disconnected. */
    fun disconnect() {
        changeSettings { it.copy(connected = false) }
        scope.launch { control.withLock { stopConnection() } }
    }

    /** The device or its token changed. A running connection starts again with the new device. */
    fun deviceChanged() {
        scope.launch {
            control.withLock {
                stopConnection()
                if (settings.value.connected) restartConnection()
            }
        }
    }

    /** Forgets the settings that optiCLOUD managed for the device before. Call it when another device is used. */
    fun forgetManagedSettings() = changeSettings { it.forOtherDevice() }

    fun setTransmitting(on: Boolean) = changeSettings { it.copy(transmitting = on) }

    /** Changes a setting of the user. Returns false if optiCLOUD manages it. */
    fun setSendRate(seconds: Int): Boolean = changeUnmanaged("sendRate") { it.copy(sendRate = seconds) }

    fun setSensors(sensors: String): Boolean = changeUnmanaged("sensors") { it.copy(sensors = sensors) }

    /**
     * Selects exactly the items [selected], given as item keys of the catalog; other keys are ignored. Returns false if
     * optiCLOUD manages the selection.
     */
    fun setSelection(selected: Set<String>): Boolean = changeUnmanaged("sensors") {
        val all = Catalog.items.map { item -> item.key }.toSet()
        it.copy(sensors = Selection.parse(selected.filter(all::contains).joinToString(","))!!.report(all).joinToString(","))
    }

    fun setDashboard(dashboard: String?): Boolean = changeUnmanaged("dashboard") { it.copy(dashboard = dashboard) }

    /**
     * Applies a default dashboard that optiCLOUD has accepted for the shared attribute `dashboard`; the app changed it
     * there (see `docs/spec/favorites.md`, Default dashboard). The setting stays managed.
     */
    fun dashboardAccepted(dashboard: String) = changeSettings { it.copy(dashboard = dashboard) }

    /**
     * Applies the shared attributes of a device the user has just chosen, read through the user's session, as if they
     * came over the connection (see `docs/spec/onboarding.md`, Dashboard from the template). Call it after [deviceChanged].
     */
    fun deviceAttributesRead(shared: Map<String, JsonElement>) =
        applyShared(shared.filterKeys { it in DeviceSettings.MANAGED_KEYS }, LogEntry.Event.SHARED_READ, complete = true)

    fun setSendMode(mode: SendMode) = changeSettings { it.copy(sendMode = mode) }

    // Test area

    /** Puts a single value into the offline queue. It is sent as it is, without rounding. */
    fun sendTestTelemetry(key: String, value: TelemetryValue) {
        queue.append(Sample(clock(), mapOf(key to value)))
        log.add(LogEntry.Event.TELEMETRY_SENT, key, JsonCodec.compact(JsonCodec.encode(value)))
    }

    /** Publishes a single client attribute. Returns false without a connection. */
    suspend fun sendTestAttribute(key: String, value: TelemetryValue): Boolean {
        val text = JsonCodec.compact(JsonCodec.encode(value))
        val sent = try {
            currentSession?.let { publish(it, DeviceMessages.ATTRIBUTES, DeviceMessages.clientAttributes(mapOf(key to value))) } != null
        } catch (_: MqttFailure) {
            false
        }
        log.add(if (sent) LogEntry.Event.ATTRIBUTE_SENT else LogEntry.Event.ATTRIBUTE_NOT_SENT, key, text)
        return sent
    }

    /** The selection as the app reports it, for example `device,location`. */
    fun reportedSensors(settings: DeviceSettings = this.settings.value): String =
        settings.selection.report(offered).joinToString(",")

    /** The items the phone offers: those of its sensors, and the group `test`, which needs none. */
    val offered: Set<String> get() = source.offered + TestSignal.items

    /**
     * Measures [items] for a sample with the time stamp [ts]. [tick] is the number of the tick since transmission
     * was switched on, or null for a sample that is not a tick; such a sample leaves `testCounter` out.
     */
    private fun measure(items: List<String>, ts: Long, tick: Long?): Map<String, TelemetryValue> = buildMap {
        val moment = Moment(ts, Readings.maxAgeMillis(settings.value.sendRate), tick = tick != null)
        putAll(source.measure(items.filter { it !in TestSignal.items }, moment))
        if (TestSignal.COUNTER in items && tick != null) put(TestSignal.COUNTER, TelemetryValue.Number(tick.toDouble()))
        if (TestSignal.SINE in items) put(TestSignal.SINE, TelemetryValue.Number(TestSignal.sine(ts)))
    }

    private fun changeUnmanaged(key: String, change: (DeviceSettings) -> DeviceSettings): Boolean {
        require(key in DeviceSettings.MANAGED_KEYS)
        var changed = false
        changeSettings {
            if (key in it.managed) {
                it
            } else {
                changed = true
                change(it)
            }
        }
        return changed
    }

    private fun changeSettings(change: (DeviceSettings) -> DeviceSettings) {
        synchronized(settingsLock) {
            val old = _settings.value
            val new = change(old)
            if (new != old) {
                _settings.value = new
                settingsStore.save(new)
            }
        }
    }

    private fun setState(state: ConnectionState) {
        _state.value = state
        val (name, reason) = when (state) {
            ConnectionState.Disconnected -> LogEntry.State.DISCONNECTED to null
            ConnectionState.Connecting -> LogEntry.State.CONNECTING to null
            ConnectionState.Connected -> LogEntry.State.CONNECTED to null
            is ConnectionState.Waiting -> LogEntry.State.WAITING to state.reason
            is ConnectionState.Refused -> LogEntry.State.REFUSED to state.reason
        }
        log.add(LogEntry.Event.STATE, name.name, reason?.name)
    }

    // Connection

    private suspend fun restartConnection() {
        stopConnection()
        connection = scope.launch { connectLoop() }
    }

    private suspend fun stopConnection() {
        connection?.cancelAndJoin()
        connection = null
        if (_state.value != ConnectionState.Disconnected) setState(ConnectionState.Disconnected)
    }

    /** Connects and reconnects until the user disconnects or the server refuses (see Reconnecting). */
    private suspend fun connectLoop() {
        var failures = 0
        while (true) {
            if (!network.value) {
                setState(ConnectionState.Waiting(ConnectionReason.NO_NETWORK, clock(), null))
                network.first { it }
            }
            val endpoint = endpoint() ?: run {
                setState(ConnectionState.Disconnected)
                return
            }
            setState(ConnectionState.Connecting)
            val ended = runSession(endpoint, onConnected = { failures = 0 })
            if (ended is Ending.Refused) {
                setState(ConnectionState.Refused(ended.reason, clock()))
                return
            }
            ended as Ending.Lost
            failures++
            val now = clock()
            val delayMillis = ReconnectDelay.millis(failures, random())
            val reason = if (network.value) ended.reason else ConnectionReason.NO_NETWORK
            setState(ConnectionState.Waiting(reason, now, now + delayMillis))
            // When the network goes away during the delay, the loop waits for it to come back and retries at once.
            withTimeoutOrNull(delayMillis) { network.first { !it } }
        }
    }

    private sealed interface Ending {
        data class Lost(val reason: ConnectionReason) : Ending

        data class Refused(val reason: ConnectionReason) : Ending
    }

    private class EndSession(val ending: Ending) : Exception()

    private var inFlight: QueueMessage? = null

    /** The session while the connection state is Connected. */
    @Volatile
    private var currentSession: MqttSession? = null

    private suspend fun runSession(endpoint: MqttEndpoint, onConnected: () -> Unit): Ending {
        // Messages of an earlier connection must not be answered on this one.
        while (incoming.tryReceive().isSuccess) Unit
        val session = try {
            connector.connect(endpoint, ::onMessage)
        } catch (e: MqttFailure) {
            return ending(e)
        }
        // CONNECT and CONNACK count only for an established connection.
        sent(MqttPacketSize.connect(endpoint.clientId, endpoint.token))
        traffic.count(Direction.RECEIVED, MqttPacketSize.CONNACK)
        return try {
            coroutineScope {
                session.subscribe(DeviceMessages.SUBSCRIPTIONS)
                sent(MqttPacketSize.subscribe(DeviceMessages.SUBSCRIPTIONS))
                traffic.count(Direction.RECEIVED, MqttPacketSize.suback(DeviceMessages.SUBSCRIPTIONS.size))
                launch { countPings() }
                requestCounter = 0
                val shared = requestSharedAttributes(session) ?: throw EndSession(Ending.Lost(ConnectionReason.CONNECTION_LOST))
                applyShared(shared, LogEntry.Event.SHARED_AFTER_CONNECT, complete = true)
                checkBinding(shared[BINDING_ATTRIBUTE])
                onConnected()
                currentSession = session
                setState(ConnectionState.Connected)
                launch { handleIncoming(session) }
                launch { publishClientAttributes(session) }
                launch { deliver(session) }
                throw session.awaitClosed()
            }
        } catch (e: EndSession) {
            e.ending
        } catch (e: MqttFailure) {
            ending(e)
        } finally {
            currentSession = null
            inFlight?.let { message ->
                inFlight = null
                // Only a connection the server closed counts against the message, not one the user ended.
                if (currentCoroutineIsActive()) queue.connectionClosed(message)
            }
            withContext(NonCancellable) { runCatching { session.disconnect() } }
            pendingRequests.values.forEach { it.cancel() }
            pendingRequests.clear()
        }
    }

    private suspend fun currentCoroutineIsActive() = currentCoroutineContext().isActive

    private fun ending(failure: MqttFailure): Ending = when (failure.kind) {
        MqttFailure.Kind.BAD_CREDENTIALS, MqttFailure.Kind.NOT_AUTHORIZED -> Ending.Refused(ConnectionReason.TOKEN_REFUSED)
        MqttFailure.Kind.SERVER_UNAVAILABLE, MqttFailure.Kind.UNREACHABLE -> Ending.Lost(ConnectionReason.SERVER_NOT_REACHABLE)
        MqttFailure.Kind.CERTIFICATE -> Ending.Lost(ConnectionReason.CERTIFICATE_NOT_TRUSTED)
        MqttFailure.Kind.SUBSCRIPTION_REFUSED, MqttFailure.Kind.LOST -> Ending.Lost(ConnectionReason.CONNECTION_LOST)
    }

    /** Compares the binding with this phone; ends the session if the device belongs to another phone. */
    private suspend fun checkBinding(binding: JsonElement?) {
        val value = (binding as? JsonPrimitive)?.takeIf { it.isString }?.content
        when {
            value == installationId -> Unit
            value != null -> refuseBinding()
            binder.bind() -> log.add(LogEntry.Event.BOUND)
            else -> throw EndSession(Ending.Refused(ConnectionReason.NOT_BOUND))
        }
    }

    private fun refuseBinding(): Nothing {
        setTransmitting(false)
        throw EndSession(Ending.Refused(ConnectionReason.BOUND_TO_ANOTHER_PHONE))
    }

    // Incoming messages

    private val incoming = Channel<Pair<String, String>>(Channel.UNLIMITED)
    private val pendingRequests = java.util.concurrent.ConcurrentHashMap<Long, CompletableDeferred<Map<String, JsonElement>>>()
    private var requestCounter = 0L

    private fun onMessage(topic: String, payload: String, qos: Int) {
        traffic.count(Direction.RECEIVED, MqttPacketSize.publish(topic, payload.encodeToByteArray().size, qos))
        if (qos > 0) sent(MqttPacketSize.PUBACK)
        val id = DeviceMessages.requestId(topic, DeviceMessages.ATTRIBUTE_RESPONSE_PREFIX)
        if (id != null) {
            val shared = DeviceMessages.sharedAttributes(payload)
            if (shared == null) {
                log.add(LogEntry.Event.SHARED_UNREADABLE, detail = payload.take(200))
            } else {
                pendingRequests.remove(id)?.complete(shared)
            }
        } else {
            incoming.trySend(topic to payload)
        }
    }

    /** Requests the shared attributes the app uses. Null if no answer arrives in time. */
    private suspend fun requestSharedAttributes(session: MqttSession): Map<String, JsonElement>? {
        val id = ++requestCounter
        val answer = CompletableDeferred<Map<String, JsonElement>>()
        pendingRequests[id] = answer
        publish(session, DeviceMessages.ATTRIBUTE_REQUEST_PREFIX + id, DeviceMessages.attributeRequest(DeviceMessages.REQUESTED_SHARED_KEYS))
        return withTimeoutOrNull(DeviceMessages.REQUEST_TIMEOUT_MILLIS) { answer.await() }.also { pendingRequests.remove(id) }
    }

    private suspend fun handleIncoming(session: MqttSession) = coroutineScope {
        for ((topic, payload) in incoming) {
            if (topic == DeviceMessages.ATTRIBUTES) {
                val shared = DeviceMessages.sharedAttributes(payload)
                if (shared == null) {
                    log.add(LogEntry.Event.SHARED_UNREADABLE, detail = payload.take(200))
                    continue
                }
                applyShared(shared, LogEntry.Event.SHARED_CHANGED, complete = false)
                val binding = shared[BINDING_ATTRIBUTE]
                if (binding != null && binding != JsonNull && binding != JsonPrimitive(installationId)) refuseBinding()
                continue
            }
            val id = DeviceMessages.requestId(topic, DeviceMessages.RPC_REQUEST_PREFIX) ?: continue
            val command = DeviceMessages.command(payload)
            val answer = if (command == null) {
                log.add(LogEntry.Event.COMMAND_UNREADABLE, detail = payload.take(200))
                JsonObject(mapOf("error" to JsonPrimitive(Commands.INVALID_PARAMS)))
            } else {
                carryOut(command)
            }
            launch { publish(session, DeviceMessages.RPC_RESPONSE_PREFIX + id, JsonCodec.compact(answer)) }
        }
    }

    private fun applyShared(shared: Map<String, JsonElement>, event: LogEntry.Event, complete: Boolean) {
        // The log can be passed on, so it says only whether the binding belongs to this phone.
        val logged = shared.mapValues { (key, value) ->
            when {
                key != BINDING_ATTRIBUTE || value == JsonNull -> value
                value == JsonPrimitive(installationId) -> JsonPrimitive("this phone")
                else -> JsonPrimitive("another phone")
            }
        }
        log.add(event, detail = JsonCodec.compact(JsonObject(logged)))
        var ignored: Map<String, JsonElement> = emptyMap()
        changeSettings { current ->
            SharedAttributes.apply(current, shared, complete).also { ignored = it.ignored }.settings
        }
        for ((key, value) in ignored) log.add(LogEntry.Event.VALUE_IGNORED, key, value.toString())
    }

    private fun carryOut(command: DeviceMessages.Command): JsonObject {
        var result: CommandResult? = null
        changeSettings { current ->
            Commands.carryOut(command, current, reportedSensors(current)).also { result = it }.settings
        }
        val done = result!!
        if (done.sendNow) sendNow.trySend(Unit)
        log.add(LogEntry.Event.COMMAND, command.method, "${JsonCodec.compact(command.params)} → ${JsonCodec.compact(done.answer)}")
        return done.answer
    }

    // Data volume

    @Volatile
    private var lastSent = 0L

    private fun sent(bytes: Int) {
        lastSent = clock()
        traffic.count(Direction.SENT, bytes)
    }

    /** Publishes with QoS 1 and counts the PUBLISH sent and the PUBACK received. */
    private suspend fun publish(session: MqttSession, topic: String, payload: String) {
        sent(MqttPacketSize.publish(topic, payload.encodeToByteArray().size, qos = 1))
        session.publish(topic, payload)
        traffic.count(Direction.RECEIVED, MqttPacketSize.PUBACK)
    }

    /**
     * The client sends a PINGREQ after the keep-alive time without a sent packet. The libraries do not report it, so
     * the app counts a PINGREQ and a PINGRESP for every full keep-alive time without a sent packet.
     */
    private suspend fun countPings() {
        val keepAlive = MqttConnector.KEEP_ALIVE_SECONDS * 1000L
        while (true) {
            val due = lastSent + keepAlive
            val wait = due - clock()
            if (wait > 0) {
                delay(wait)
            } else {
                lastSent = due
                traffic.count(Direction.SENT, MqttPacketSize.PINGREQ)
                traffic.count(Direction.RECEIVED, MqttPacketSize.PINGRESP)
            }
        }
    }

    // Outgoing messages

    /** Publishes the client attributes after the connect and again whenever one of them changes. */
    private suspend fun publishClientAttributes(session: MqttSession) {
        settings.map(::clientAttributes).distinctUntilChanged().collect { attributes ->
            publish(session, DeviceMessages.ATTRIBUTES, DeviceMessages.clientAttributes(attributes))
        }
    }

    private fun clientAttributes(settings: DeviceSettings): Map<String, TelemetryValue> = staticAttributes + mapOf(
        "sensorsAvailable" to TelemetryValue.Text(Catalog.items.map { it.key }.filter { it in offered }.joinToString(",")),
        "sensors" to TelemetryValue.Text(reportedSensors(settings)),
        "sendRate" to TelemetryValue.Number(settings.sendRate.toDouble()),
        "transmitting" to TelemetryValue.Bool(settings.transmitting),
    )

    /** Delivers the queue, one unacknowledged message at a time (see `docs/spec/offline-queue.md`, Delivering). */
    private suspend fun deliver(session: MqttSession) {
        while (true) {
            val message = queue.next()
            if (message == null) {
                queue.status.first { it.count > 0 }
                continue
            }
            inFlight = message
            publish(session, Telemetry.TOPIC, message.payload)
            inFlight = null
            queue.acknowledged(message)
        }
    }

    // Transmission

    /** Samples the selected sensors at the send rate while transmission is on, and on the command `sendNow`. */
    private suspend fun transmit() = coroutineScope {
        launch {
            for (unused in sendNow) sampleAll()
        }
        var filter = SendFilter()
        var lastSensors: String? = null
        var tick = 0L
        settings.map { Triple(it.transmitting, it.sendRate, it.sendMode) }.distinctUntilChanged().collectLatest { (on, rate, mode) ->
            if (!on) {
                lastSensors = null
                _live.value = LiveState()
                return@collectLatest
            }
            if (lastSensors == null) {
                filter = SendFilter(mode)
                tick = 0
                _live.value = LiveState(since = clock())
            }
            filter.mode = mode
            var next = clock()
            var previous = next
            while (true) {
                val current = settings.value
                if (lastSensors != null && current.sensors != lastSensors) filter.selectionChanged()
                lastSensors = current.sensors
                val ts = clock()
                if (ts - previous > Readings.maxAgeMillis(rate)) {
                    log.add(LogEntry.Event.PAUSED, ((ts - previous) / 1000).toString())
                }
                previous = ts
                val measured = measure(current.selection.items(offered), ts, ++tick)
                val sample = filter.sample(ts, measured)
                sample?.let(queue::append)
                _live.update { it.copy(samples = it.samples + if (sample == null) 0 else 1, values = rounded(measured)) }
                next += rate * 1000L
                // After a pause the ticks start again from now instead of catching up.
                if (next < clock()) next = clock() + rate * 1000L
                delay((next - clock()).coerceAtLeast(0))
            }
        }
    }

    /** One sample of all selected values at once, also while transmission is off. */
    private fun sampleAll() {
        val current = settings.value
        val ts = clock()
        val measured = measure(current.selection.items(offered), ts, tick = null)
        val values = rounded(measured)
        if (values.isNotEmpty()) queue.append(Sample(ts, values))
    }

    private fun rounded(measured: Map<String, TelemetryValue>) =
        measured.filterValues { it.isSendable }.mapValues { (key, value) -> SendFilter.round(value, key) }
}
