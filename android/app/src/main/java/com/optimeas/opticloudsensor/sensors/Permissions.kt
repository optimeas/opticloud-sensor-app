package com.optimeas.opticloudsensor.sensors

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import com.optimeas.opticloudsensor.core.Catalog

/**
 * The runtime permissions the items need. A sensor that needs a permission is offered; the permission is asked for
 * when the user selects it (see `docs/spec/sensors.md`, Principles).
 */
object Permissions {
    /** Either of these is enough for the location; with the coarse one only, the position is approximate. */
    val LOCATION = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    val STEPS = listOf(Manifest.permission.ACTIVITY_RECOGNITION)
    val MICROPHONE = listOf(Manifest.permission.RECORD_AUDIO)

    /** The permissions to ask for [item], any one of which is enough; empty if it needs none. */
    fun of(item: String): List<String> = when {
        Catalog.group("location")!!.items.any { it.key == item } -> LOCATION
        item == "steps" -> STEPS
        item == "soundLevel" -> MICROPHONE
        else -> emptyList()
    }

    fun granted(context: Context, item: String): Boolean {
        val needed = of(item)
        return needed.isEmpty() || needed.any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    }
}
