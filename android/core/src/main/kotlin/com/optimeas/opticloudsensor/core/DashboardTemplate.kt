package com.optimeas.opticloudsensor.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The dashboard for a new device, built from the template (see `docs/spec/onboarding.md`, Dashboard from the template). */
object DashboardTemplate {
    const val DEVICE_ID = "\${deviceId}"
    const val TITLE_PREFIX = "optiCLOUD Sensor – "

    /** A widget type, as `bundleAlias` and `typeAlias` of a widget. */
    data class WidgetType(val bundleAlias: String, val typeAlias: String) {
        override fun toString() = "$bundleAlias/$typeAlias"
    }

    /** The widget types of [template], whose defaults the app reads, each once. */
    fun widgetTypes(template: JsonObject): Set<WidgetType> = widgets(template).values.mapNotNull { widget ->
        val bundle = (widget.jsonObject["bundleAlias"] as? JsonPrimitive)?.content ?: return@mapNotNull null
        val type = (widget.jsonObject["typeAlias"] as? JsonPrimitive)?.content ?: return@mapNotNull null
        WidgetType(bundle, type)
    }.toSet()

    /**
     * The body of `POST /api/dashboard`. [defaults] holds the `defaultConfig` of every widget type of [widgetTypes],
     * as an object or as a text holding an object in JSON.
     */
    fun build(template: JsonObject, deviceId: String, deviceName: String, defaults: Map<WidgetType, JsonElement>): JsonObject {
        val filled = Json.parseToJsonElement(template.toString().replace(DEVICE_ID, deviceId)).jsonObject
        val parsedDefaults = defaults.mapValues { (_, value) ->
            if (value is JsonPrimitive && value.isString) Json.parseToJsonElement(value.content).jsonObject else value.jsonObject
        }
        val configuration = filled["configuration"]?.jsonObject
        val widgets = configuration?.get("widgets")?.jsonObject
        val builtWidgets = widgets?.let {
            JsonObject(
                it.mapValues { (_, widget) ->
                    val w = widget.jsonObject
                    val type = WidgetType(w.getValue("bundleAlias").jsonPrimitive.content, w.getValue("typeAlias").jsonPrimitive.content)
                    val d = parsedDefaults[type] ?: error("no defaults for the widget type $type")
                    JsonObject(w + ("config" to merge(d, w["config"]?.jsonObject ?: JsonObject(emptyMap()))))
                },
            )
        }
        val title = JsonPrimitive(TITLE_PREFIX + deviceName)
        return JsonObject(
            filled + mapOf("title" to title, "name" to title) +
                (configuration?.let { mapOf("configuration" to JsonObject(it + ("widgets" to builtWidgets!!))) } ?: emptyMap()),
        )
    }

    /** The configuration of a widget from the defaults [d] and the configuration [t] in the template. */
    fun merge(d: JsonObject, t: JsonObject): JsonObject {
        val result = d.toMutableMap()
        for ((key, value) in t) {
            val defaultSettings = d[key] as? JsonObject
            result[key] = if (key == "settings" && value is JsonObject && defaultSettings != null) {
                JsonObject(defaultSettings + value)
            } else {
                value
            }
        }
        return JsonObject(result)
    }

    private fun widgets(template: JsonObject): JsonObject =
        template["configuration"]?.jsonObject?.get("widgets")?.jsonObject ?: JsonObject(emptyMap())
}