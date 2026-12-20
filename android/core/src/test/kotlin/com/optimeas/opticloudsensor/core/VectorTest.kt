package com.optimeas.opticloudsensor.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Runs every case of every shared test vector file (see `docs/spec/README.md`, Test vectors). */
class VectorTest {
    @Test
    fun telemetry() = Vectors.run("telemetry.json") { case ->
        val samples = case.getValue("samples").samples()
        assertEquals(case.string("topic"), Telemetry.TOPIC)
        val payload = Json.parseToJsonElement(Telemetry.payload(samples))
        assertJsonEquals(case.getValue("payload"), payload)
    }

    @Test
    fun testSignal() = Vectors.run("test-signal.json") { case ->
        val rounded = SendFilter.round(TelemetryValue.Number(TestSignal.sine(case.getValue("ts").jsonPrimitive.long)), "testSine")
        val written = JsonCodec.number((rounded as TelemetryValue.Number).value)
        assertJsonEquals(case.getValue("testSine"), written)
        case["written"]?.let { assertEquals(it.jsonPrimitive.content, written.toString(), "written") }
    }

    @Test
    fun selection() = Vectors.run("selection.json") { case ->
        val offered = case.getValue("offered").jsonArray.map { it.jsonPrimitive.content }.toSet()
        val selection = Selection.parse(case.string("selection"))
        if (!case.getValue("valid").jsonPrimitive.boolean) {
            assertNull(selection, "the selection must be invalid")
            return@run
        }
        assertNotNull(selection, "the selection must be valid")
        assertEquals(case.getValue("items").jsonArray.map { it.jsonPrimitive.content }, selection.items(offered))
        assertEquals(
            case.getValue("reported").jsonArray.map { it.jsonPrimitive.content }.toSet(),
            selection.report(offered).toSet(),
        )
    }

    @Test
    fun rounding() = Vectors.run("rounding.json") { case ->
        val resolution = assertNotNull(Resolution.ofStep(case.getValue("resolution").jsonPrimitive.double))
        assertEquals(resolution, Catalog.resolutionOf(case.string("key")), "resolution in the catalog")
        val rounded = resolution.round(case.getValue("value").jsonPrimitive.double)
        assertJsonEquals(case.getValue("rounded"), JsonCodec.number(rounded))
        case["written"]?.let { assertEquals(it.jsonPrimitive.content, JsonCodec.number(rounded).toString(), "written") }
    }

    @Test
    fun onChange() = Vectors.run("on-change.json") { case ->
        val filter = SendFilter(SendMode.fromKey(case.string("mode"))!!)
        val sent = case.getValue("ticks").jsonArray.mapNotNull { element ->
            val tick = element.jsonObject
            if (tick["selectionChanged"]?.jsonPrimitive?.booleanOrNull == true) filter.selectionChanged()
            val measured = tick.getValue("values").jsonObject.mapValues { (_, value) -> value.telemetryValue() }
            filter.sample(tick.getValue("ts").jsonPrimitive.long, measured)
        }
        assertJsonEquals(case.getValue("sent"), JsonArray(sent.map(JsonCodec::encode)))
    }

    @Test
    fun aggregation() = Vectors.run("aggregation.json") { case ->
        val key = case.string("key")
        val aggregate = Aggregate()
        case["measurements"]?.jsonArray?.forEach { aggregate.add(it.jsonPrimitive.double) }
        case["measurements3"]?.jsonArray?.forEach { triple ->
            val (x, y, z) = triple.jsonArray.map { it.jsonPrimitive.double }
            aggregate.add(Aggregate.magnitude(x, y, z))
        }
        val values = aggregate.values(key, Catalog.resolutionOf(key))
        assertJsonEquals(case.getValue("values"), JsonObject(values.mapValues { (_, value) -> JsonCodec.encode(value) }))
    }

    @Test
    fun queueBatching() = Vectors.run("queue-batching.json") { case ->
        val queue = case.getValue("queue").samples()
        val messages = Telemetry.messages(queue, case.getValue("maxPayloadBytes").jsonPrimitive.int)
        assertJsonEquals(
            case.getValue("messages"),
            JsonArray(messages.map { Json.parseToJsonElement(Telemetry.payload(it)) }),
        )
    }

    @Test
    fun journalNote() = Vectors.run("journal-note.json") { case ->
        val entry = case.getValue("entry").jsonObject
        val claims = case.getValue("claims").jsonObject
        val journalEntry = JournalEntry(
            title = entry.string("title"),
            text = entry.string("text"),
            status = JournalEntry.Status.valueOf(entry.string("status")),
            priority = JournalEntry.Priority.valueOf(entry.string("priority")),
            savedAt = entry.getValue("savedAt").jsonPrimitive.long,
            utcOffsetMinutes = entry.getValue("utcOffsetMinutes").jsonPrimitive.int,
            latitude = (entry["latitude"] as JsonPrimitive?)?.double,
            longitude = (entry["longitude"] as JsonPrimitive?)?.double,
        )
        val body = JournalNote.body(
            entry = journalEntry,
            claims = SessionClaims(
                tenantId = claims.string("tenantId"),
                projectId = claims.string("projectId"),
                authorityDataId = claims.string("authorityDataId"),
            ),
            deviceId = case.string("deviceId"),
        )
        assertJsonEquals(case.getValue("body"), body)
    }

    @Test
    fun soundLevel() = Vectors.run("sound-level.json") { case ->
        val samples = case.getValue("samples").jsonArray.map { it.jsonPrimitive.double.toFloat() }.toFloatArray()
        val expected = case.getValue("level").jsonPrimitive.doubleOrNull
        assertEquals(expected, SoundLevel.level(samples)?.plus(0.0))
    }

    @Test
    fun locationMovement() = Vectors.run("location-movement.json") { case ->
        val accuracy = case.getValue("accuracy").jsonPrimitive.doubleOrNull
        assertEquals(case.getValue("sent").jsonPrimitive.boolean, LocationMovement.isSent(accuracy))
    }

    @Test
    fun favoriteUrl() = Vectors.run("favorite-url.json") { case ->
        assertEquals(case.getValue("url").jsonPrimitive.contentOrNull, Favorites.url(case.string("address"), case.string("path")))
    }

    @Test
    fun startScreen() = Vectors.run("start-screen.json") { case ->
        val screen = WhatsNew.startScreen(
            lastSeen = case.getValue("lastSeen").jsonPrimitive.contentOrNull,
            version = case.string("version"),
            hasDevice = case.getValue("hasDevice").jsonPrimitive.boolean,
            hasHighlights = case.getValue("hasHighlights").jsonPrimitive.boolean,
        )
        val expected = when (case.getValue("screen").jsonPrimitive.contentOrNull) {
            null -> null
            "welcome" -> WhatsNew.Screen.WELCOME
            "whatsNew" -> WhatsNew.Screen.WHATS_NEW
            else -> error("unknown screen")
        }
        assertEquals(expected, screen)
    }

    @Test
    fun whatsNewVersions() = Vectors.run("whats-new-versions.json") { case ->
        val versions = WhatsNew.versions(
            lastSeen = case.getValue("lastSeen").jsonPrimitive.contentOrNull,
            version = case.string("version"),
            withHighlights = case.getValue("withHighlights").jsonArray.map { it.jsonPrimitive.content },
        )
        assertEquals(case.getValue("versions").jsonArray.map { it.jsonPrimitive.content }, versions)
    }

    @Test
    fun mqttPacketSize() = Vectors.run("mqtt-packet-size.json") { case ->
        val bytes = when (case.string("packet")) {
            "publish" -> MqttPacketSize.publish(case.string("topic"), case.getValue("payloadBytes").jsonPrimitive.int, case.getValue("qos").jsonPrimitive.int)
            "connect" -> MqttPacketSize.connect(case.string("clientId"), case["userName"]?.jsonPrimitive?.contentOrNull)
            "subscribe" -> MqttPacketSize.subscribe(case.getValue("topicFilters").jsonArray.map { it.jsonPrimitive.content })
            "suback" -> MqttPacketSize.suback(case.getValue("count").jsonPrimitive.int)
            "connack" -> MqttPacketSize.CONNACK
            "puback" -> MqttPacketSize.PUBACK
            "pingreq" -> MqttPacketSize.PINGREQ
            "pingresp" -> MqttPacketSize.PINGRESP
            else -> error("unknown packet")
        }
        assertEquals(case.getValue("bytes").jsonPrimitive.int, bytes)
    }

    @Test
    fun orientation() = Vectors.run("orientation.json") { case ->
        fun vector(key: String) = (case[key] as? JsonArray)?.map { it.jsonPrimitive.double }?.toDoubleArray()
        val values = Orientation.values(vector("gravity")!!, vector("magneticField"))!!
        assertJsonEquals(case.getValue("values"), JsonObject(values.mapValues { JsonPrimitive(it.value) }))
    }

    @Test
    fun dataVolume() = Vectors.run("data-volume.json") { case ->
        val volume = DataVolume()
        for (transfer in case.getValue("transfers").jsonArray.map { it.jsonObject }) {
            volume.count(
                LocalDate.parse(transfer.string("day")),
                DataVolume.Network.valueOf(transfer.string("network").uppercase()),
                DataVolume.Direction.valueOf(transfer.string("direction").uppercase()),
                transfer.getValue("bytes").jsonPrimitive.long,
            )
        }
        val now = LocalDate.parse(case.string("now"))
        fun json(t: DataVolume.Totals) = JsonObject(
            mapOf(
                "mobileSent" to JsonPrimitive(t.mobileSent),
                "mobileReceived" to JsonPrimitive(t.mobileReceived),
                "wifiSent" to JsonPrimitive(t.wifiSent),
                "wifiReceived" to JsonPrimitive(t.wifiReceived),
            ),
        )
        assertJsonEquals(case.getValue("today"), json(volume.today(now)), "today")
        assertJsonEquals(case.getValue("week"), json(volume.week(now)), "week")
        assertJsonEquals(case.getValue("month"), json(volume.month(now)), "month")
        assertJsonEquals(case.getValue("telemetry"), JsonObject(volume.telemetry(now).mapValues { JsonPrimitive(it.value) }), "telemetry")
    }

    @Test
    fun dashboardTemplate() = Vectors.run("dashboard-template.json") { case ->
        val template = case.getValue("template").jsonObject
        val types = DashboardTemplate.widgetTypes(template)
        assertEquals(case.getValue("requests").jsonArray.map { it.jsonPrimitive.content }.toSet(), types.map { it.toString() }.toSet(), "requests")
        val defaults = case.getValue("defaults").jsonObject.mapKeys { (key, _) ->
            val (bundle, type) = key.split('/')
            DashboardTemplate.WidgetType(bundle, type)
        }
        val dashboard = DashboardTemplate.build(template, case.string("deviceId"), case.string("deviceName"), defaults)
        assertJsonEquals(case.getValue("dashboard"), dashboard)
    }
}
