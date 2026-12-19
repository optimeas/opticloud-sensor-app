package com.optimeas.opticloudsensor

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The license of the app and of the libraries it ships, from `licenses.json`, written by `tools/generate-licenses.py`. */
class Licenses(val app: String, val libraries: List<Library>, val texts: List<String>) {

    /** [texts] are indexes into the texts of all libraries; many of them share one. */
    class Library(val name: String, val url: String, val version: String, val license: String, val notice: String?, val texts: List<Int>)

    companion object {
        fun read(context: Context): Licenses {
            val json = context.assets.open("licenses.json").bufferedReader().use { Json.parseToJsonElement(it.readText()) }.jsonObject
            return Licenses(
                app = json.text("app"),
                libraries = json.getValue("libraries").jsonArray.map { it.jsonObject }.map { library ->
                    Library(
                        name = library.text("name"),
                        url = library.text("url"),
                        version = library.text("version"),
                        license = library.text("license"),
                        notice = library["notice"]?.jsonPrimitive?.contentOrNull,
                        texts = library.getValue("texts").jsonArray.map { it.jsonPrimitive.int },
                    )
                },
                texts = json.getValue("texts").jsonArray.map { it.jsonPrimitive.content },
            )
        }

        private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
    }
}
