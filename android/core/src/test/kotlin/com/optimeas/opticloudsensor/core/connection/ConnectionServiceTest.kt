package com.optimeas.opticloudsensor.core.connection

import com.optimeas.opticloudsensor.core.DataVolume.Direction
import com.optimeas.opticloudsensor.core.MqttPacketSize
import com.optimeas.opticloudsensor.core.TelemetryValue
import com.optimeas.opticloudsensor.core.TestSignal
import com.optimeas.opticloudsensor.core.TrafficCounter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive

private const val INSTALLATION = "11111111-2222-3333-4444-555555555555"

/** A broker that answers the attribute request with [shared] and records what the app publishes. */
private class FakeBroker(var shared: String = """{"shared":{"sensorAppInstallation":"$INSTALLATION"}}""") : MqttConnector {
    val published = mutableListOf<Pair<String, String>>()
    val subscribed = mutableListOf<String>()
    var attempts = 0
    var failWith: MqttFailure.Kind? = null
    var acknowledge = true
    var session: Session? = null

    inner class Session(val onMessage: (String, String, Int) -> Unit) : MqttSession {
        /** A message from the server with QoS 1. */
        fun receive(topic: String, payload: String) = onMessage(topic, payload, 1)

        val closed = CompletableDeferred<MqttFailure>()
        var disconnected = false

        override suspend fun subscribe(filters: List<String>) {
            subscribed += filters
        }

        override suspend fun publish(topic: String, payload: String) {
            if (closed.isCompleted) throw closed.await()
            published += topic to payload
            if (topic.startsWith(DeviceMessages.ATTRIBUTE_REQUEST_PREFIX)) {
                receive(DeviceMessages.ATTRIBUTE_RESPONSE_PREFIX + topic.substringAfterLast('/'), shared)
            }
            if (!acknowledge && topic == "v2/json/devices/me/telemetry") throw closed.await()
        }

        override suspend fun awaitClosed() = closed.await()

        override suspend fun disconnect() {
            disconnected = true
        }

        fun lose() = closed.complete(MqttFailure(MqttFailure.Kind.LOST))
    }

    override suspend fun connect(endpoint: MqttEndpoint, onMessage: (String, String, Int) -> Unit): MqttSession {
        attempts++
        failWith?.let { throw MqttFailure(it) }
        return Session(onMessage).also { session = it }
    }

    fun topics() = published.map { it.first }
}

private class Store(var value: DeviceSettings = DeviceSettings()) : SettingsStore {
    override fun load() = value

    override fun save(settings: DeviceSettings) {
        value = settings
    }
}

private object Battery : SensorSource {
    override val offered = setOf("batteryLevel", "charging")

    var level = 0.5

    override fun measure(items: List<String>, moment: Moment) = buildMap<String, TelemetryValue> {
        if ("batteryLevel" in items) put("batteryLevel", TelemetryValue.Number(level))
        if ("charging" in items) put("charging", TelemetryValue.Bool(false))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionServiceTest {
    private val network = MutableStateFlow(true)
    private val queue = TelemetryQueue(MemoryQueueStore())
    private var bindCalls = 0
    private var canBind = true

    private fun TestScope.service(broker: FakeBroker, store: Store = Store(), traffic: TrafficCounter = TrafficCounter.NONE) = ConnectionService(
        scope = backgroundScope,
        connector = broker,
        queue = queue,
        settingsStore = store,
        source = Battery,
        binder = { bindCalls++; canBind },
        installationId = INSTALLATION,
        endpoint = { MqttEndpoint("example.com", 8883, "client", "token") },
        network = network,
        staticAttributes = mapOf("os" to TelemetryValue.Text("Android")),
        clock = { testScheduler.currentTime },
        random = { 0.5 },
        traffic = traffic,
    ).also { it.start() }

    @Test
    fun connectsSubscribesChecksTheBindingAndPublishesClientAttributes() = runTest {
        val broker = FakeBroker()
        val service = service(broker)
        service.connect()
        runCurrent()
        assertEquals(ConnectionState.Connected, service.state.value)
        assertEquals(DeviceMessages.SUBSCRIPTIONS, broker.subscribed)
        assertEquals(
            "v2/json/devices/me/attributes/request/1" to """{"sharedKeys":"sendRate,sensors,dashboard,sensorAppInstallation"}""",
            broker.published[0],
        )
        assertEquals(
            "v2/json/devices/me/attributes" to
                """{"os":"Android","sensorsAvailable":"batteryLevel,charging,testCounter,testSine","sensors":"device","sendRate":2,"transmitting":false}""",
            broker.published[1],
        )
        assertTrue(service.settings.value.connected)
    }

    @Test
    fun anotherPhoneRefusesAndSwitchesTransmissionOff() = runTest {
        val broker = FakeBroker("""{"shared":{"sensorAppInstallation":"other"}}""")
        val service = service(broker, Store(DeviceSettings(transmitting = true)))
        service.connect()
        runCurrent()
        assertEquals(ConnectionReason.BOUND_TO_ANOTHER_PHONE, (service.state.value as ConnectionState.Refused).reason)
        assertFalse(service.settings.value.transmitting)
        assertTrue(broker.session!!.disconnected)
        advanceTimeBy(120_000)
        assertEquals(1, broker.attempts)
    }

    @Test
    fun aMissingBindingIsWrittenWhenSignedIn() = runTest {
        val broker = FakeBroker("""{"shared":{}}""")
        val service = service(broker)
        service.connect()
        runCurrent()
        assertEquals(1, bindCalls)
        assertEquals(ConnectionState.Connected, service.state.value)
    }

    @Test
    fun aMissingBindingWithoutSignInRefuses() = runTest {
        canBind = false
        val service = service(FakeBroker("""{}"""))
        service.connect()
        runCurrent()
        assertEquals(ConnectionReason.NOT_BOUND, (service.state.value as ConnectionState.Refused).reason)
    }

    @Test
    fun aLaterChangeOfTheBindingRefuses() = runTest {
        val broker = FakeBroker()
        val service = service(broker)
        service.connect()
        runCurrent()
        broker.session!!.receive("v2/json/devices/me/attributes", """{"shared":{"sensorAppInstallation":"other"}}""")
        runCurrent()
        assertEquals(ConnectionReason.BOUND_TO_ANOTHER_PHONE, (service.state.value as ConnectionState.Refused).reason)
    }

    @Test
    fun aRefusedTokenStopsRetrying() = runTest {
        val broker = FakeBroker().apply { failWith = MqttFailure.Kind.NOT_AUTHORIZED }
        val service = service(broker)
        service.connect()
        advanceTimeBy(300_000)
        assertEquals(ConnectionReason.TOKEN_REFUSED, (service.state.value as ConnectionState.Refused).reason)
        assertEquals(1, broker.attempts)
        // The user can try again.
        broker.failWith = null
        service.connect()
        runCurrent()
        assertEquals(ConnectionState.Connected, service.state.value)
    }

    @Test
    fun retriesWithGrowingDelayAndAtOnceWhenTheNetworkIsBack() = runTest {
        val broker = FakeBroker().apply { failWith = MqttFailure.Kind.UNREACHABLE }
        val service = service(broker)
        service.connect()
        runCurrent()
        assertEquals(ConnectionState.Waiting(ConnectionReason.SERVER_NOT_REACHABLE, 0, 1_000), service.state.value)
        advanceTimeBy(1_001)
        assertEquals(2, broker.attempts)
        assertEquals(ConnectionState.Waiting(ConnectionReason.SERVER_NOT_REACHABLE, 1_000, 3_000), service.state.value)
        network.value = false
        runCurrent()
        assertEquals(ConnectionReason.NO_NETWORK, (service.state.value as ConnectionState.Waiting).reason)
        advanceTimeBy(60_000)
        assertEquals(2, broker.attempts)
        broker.failWith = null
        network.value = true
        runCurrent()
        assertEquals(3, broker.attempts)
        assertEquals(ConnectionState.Connected, service.state.value)
    }

    @Test
    fun aLostConnectionIsRetriedAfterOneSecond() = runTest {
        val broker = FakeBroker()
        val service = service(broker)
        service.connect()
        runCurrent()
        broker.session!!.lose()
        runCurrent()
        assertEquals(ConnectionState.Waiting(ConnectionReason.CONNECTION_LOST, 0, 1_000), service.state.value)
        advanceTimeBy(1_001)
        assertEquals(ConnectionState.Connected, service.state.value)
    }

    @Test
    fun disconnectEndsEverything() = runTest {
        val broker = FakeBroker()
        val service = service(broker)
        service.connect()
        runCurrent()
        service.disconnect()
        runCurrent()
        assertEquals(ConnectionState.Disconnected, service.state.value)
        assertTrue(broker.session!!.disconnected)
        assertFalse(service.settings.value.connected)
    }

    @Test
    fun samplesAtTheSendRateAndDeliversTheQueue() = runTest {
        val broker = FakeBroker()
        val service = service(broker, Store(DeviceSettings(transmitting = true)))
        runCurrent()
        // Not connected: the sample waits in the queue.
        assertEquals(1, queue.status.value.count)
        service.connect()
        runCurrent()
        assertEquals(0, queue.status.value.count)
        assertEquals(
            """[{"ts":0,"values":{"batteryLevel":0.5,"charging":false}}]""",
            broker.published.single { it.first == "v2/json/devices/me/telemetry" }.second,
        )
        // On change: nothing changed, nothing is sent.
        advanceTimeBy(2_001)
        assertEquals(1, broker.topics().count { it == "v2/json/devices/me/telemetry" })
        Battery.level = 0.6
        advanceTimeBy(2_000)
        assertEquals("""[{"ts":4000,"values":{"batteryLevel":0.6}}]""", broker.published.last().second)
        Battery.level = 0.5
    }

    @Test
    fun theTestSignalCountsTicksFromOneAndSendsEveryTick() = runTest {
        val broker = FakeBroker()
        val store = Store(DeviceSettings(transmitting = true, sensors = "test"))
        val service = service(broker, store)
        service.connect()
        runCurrent()
        advanceTimeBy(4_001)
        val telemetry = broker.published.filter { it.first == "v2/json/devices/me/telemetry" }.map { it.second }
        assertEquals(
            listOf(
                """[{"ts":0,"values":{"testCounter":1,"testSine":0}}]""",
                """[{"ts":2000,"values":{"testCounter":2,"testSine":0.208}}]""",
                """[{"ts":4000,"values":{"testCounter":3,"testSine":0.407}}]""",
            ),
            telemetry,
        )
        // Switching transmission on again starts the count at 1; a change of the send rate does not.
        service.setSendRate(1)
        advanceTimeBy(1_000)
        assertTrue(broker.published.last().second.contains("\"testCounter\":4"), broker.published.last().second)
        service.setTransmitting(false)
        runCurrent()
        service.setTransmitting(true)
        runCurrent()
        assertTrue(broker.published.last().second.contains("\"testCounter\":1"), broker.published.last().second)
    }

    @Test
    fun theTestSignalIsAlwaysOffered() = runTest {
        val service = service(FakeBroker())
        assertTrue(service.setSelection(service.settings.value.selection.selected + TestSignal.items))
        assertEquals("device,test", service.reportedSensors())
        assertTrue(service.setSelection(service.settings.value.selection.selected - TestSignal.items))
        assertEquals("device", service.reportedSensors())
    }

    @Test
    fun aMessageThatIsNeverAcknowledgedIsDiscardedAfterThreeConnections() = runTest {
        val broker = FakeBroker().apply { acknowledge = false }
        val service = service(broker, Store(DeviceSettings(transmitting = true)))
        service.connect()
        runCurrent()
        repeat(3) {
            broker.session!!.lose()
            advanceTimeBy(1_001)
        }
        assertEquals(1, queue.status.value.discarded.count)
        service.disconnect()
    }

    @Test
    fun appliesSharedAttributesAndAnswersCommands() = runTest {
        val broker = FakeBroker("""{"shared":{"sensorAppInstallation":"$INSTALLATION","sendRate":10}}""")
        val service = service(broker)
        service.connect()
        runCurrent()
        assertEquals(10, service.settings.value.sendRate)
        assertFalse(service.setSendRate(5))
        broker.session!!.receive("v2/json/devices/me/rpc/request/7", """{"method":"setSendRate","params":{"seconds":5}}""")
        broker.session!!.receive("v2/json/devices/me/rpc/request/8", """{"method":"startTransmission"}""")
        runCurrent()
        assertTrue("v2/json/devices/me/rpc/response/7" to """{"error":"managed setting"}""" in broker.published)
        assertTrue("v2/json/devices/me/rpc/response/8" to """{"transmitting":true}""" in broker.published)
        assertTrue(service.settings.value.transmitting)
        // The changed client attributes are published again.
        assertTrue(broker.published.last { it.first == "v2/json/devices/me/attributes" }.second.contains(""""transmitting":true"""))
        broker.session!!.receive("v2/json/devices/me/attributes", """{"shared":{"sendRate":null}}""")
        runCurrent()
        assertTrue(service.setSendRate(5))
        assertEquals(5, service.settings.value.sendRate)
    }

    @Test
    fun theAttributesOfAChosenDeviceApplyBeforeTheFirstConnection() = runTest {
        val service = service(FakeBroker(), Store(DeviceSettings(managed = setOf("sensors"))))
        service.deviceAttributesRead(mapOf("dashboard" to JsonPrimitive("d9"), "other" to JsonPrimitive(1)))
        assertEquals("d9", service.settings.value.dashboard)
        assertEquals(setOf("dashboard"), service.settings.value.managed)
    }

    @Test
    fun showsTheValuesOfTheLastTickWhileTransmitting() = runTest {
        val service = service(FakeBroker(), Store(DeviceSettings(sensors = "batteryLevel")))
        runCurrent()
        assertEquals(LiveState(), service.live.value)
        Battery.level = 0.8312
        val start = testScheduler.currentTime
        service.setTransmitting(true)
        runCurrent()
        val values = mapOf("batteryLevel" to TelemetryValue.Number(0.83))
        assertEquals(LiveState(start, 1, values), service.live.value)
        // The unchanged value is shown, but no sample goes into the queue.
        advanceTimeBy(2_001)
        assertEquals(LiveState(start, 1, values), service.live.value)
        service.setTransmitting(false)
        runCurrent()
        assertEquals(LiveState(), service.live.value)
        Battery.level = 0.5
    }

    @Test
    fun sendsSingleTestValues() = runTest {
        val broker = FakeBroker()
        val service = service(broker)
        assertFalse(service.sendTestAttribute("testValue", TelemetryValue.Bool(true)))
        service.sendTestTelemetry("testValue", TelemetryValue.Number(1.23456789))
        assertEquals(1, queue.status.value.count)
        service.connect()
        runCurrent()
        assertTrue(service.sendTestAttribute("testValue", TelemetryValue.Bool(true)))
        assertTrue(DeviceMessages.ATTRIBUTES to """{"testValue":true}""" in broker.published)
        assertTrue(broker.published.any { it.first == "v2/json/devices/me/telemetry" && "1.23456789" in it.second })
        service.disconnect()
        runCurrent()
        assertFalse(service.sendTestAttribute("testValue", TelemetryValue.Bool(true)))
    }

    @Test
    fun theLogHidesTheIdentifierOfTheInstallation() = runTest {
        val service = service(FakeBroker())
        service.connect()
        runCurrent()
        val entries = service.log.entries.value
        assertEquals(LogEntry.State.CONNECTED.name, entries.first().subject)
        assertTrue(entries.any { it.detail == """{"sensorAppInstallation":"this phone"}""" })
        assertFalse(entries.any { INSTALLATION in it.toString() })
    }

    @Test
    fun countsTheMqttPacketsOfAConnectionForTheDataVolume() = runTest {
        val sent = mutableListOf<Int>()
        val received = mutableListOf<Int>()
        val broker = FakeBroker()
        val service = service(broker, traffic = { direction, bytes -> if (direction == Direction.SENT) sent += bytes else received += bytes })
        service.connect()
        runCurrent()
        val (request, attributes) = broker.published
        val response = broker.shared
        val responseTopic = DeviceMessages.ATTRIBUTE_RESPONSE_PREFIX + "1"
        assertEquals(
            listOf(
                MqttPacketSize.connect("client", "token"),
                MqttPacketSize.subscribe(DeviceMessages.SUBSCRIPTIONS),
                MqttPacketSize.publish(request.first, request.second.length, 1),
                MqttPacketSize.PUBACK,
                MqttPacketSize.publish(attributes.first, attributes.second.length, 1),
            ).sorted(),
            sent.sorted(),
        )
        assertEquals(
            listOf(
                MqttPacketSize.CONNACK,
                MqttPacketSize.suback(DeviceMessages.SUBSCRIPTIONS.size),
                MqttPacketSize.publish(responseTopic, response.length, 1),
                MqttPacketSize.PUBACK,
                MqttPacketSize.PUBACK,
            ).sorted(),
            received.sorted(),
        )
        // Nothing else is sent: a PINGREQ and a PINGRESP for every full 40 seconds.
        sent.clear()
        received.clear()
        advanceTimeBy(120_001)
        assertEquals(List(3) { MqttPacketSize.PINGREQ }, sent)
        assertEquals(List(3) { MqttPacketSize.PINGRESP }, received)
        service.disconnect()
    }
}