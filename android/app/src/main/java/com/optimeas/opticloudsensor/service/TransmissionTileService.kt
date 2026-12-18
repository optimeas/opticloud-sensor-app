package com.optimeas.opticloudsensor.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.optimeas.opticloudsensor.MainActivity
import com.optimeas.opticloudsensor.R
import com.optimeas.opticloudsensor.SensorApplication

/**
 * The control in Quick Settings that switches transmission on and off (see `docs/spec/connection.md`, Status outside
 * the app). Switching off works at once. Switching on opens the app, because Android starts the foreground service
 * only while the app is visible.
 */
class TransmissionTileService : TileService() {
    private val app get() = (application as SensorApplication).appModel

    override fun onStartListening() {
        super.onStartListening()
        update()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        if (app.state.value.device == null) return
        if (app.connection.settings.value.transmitting) {
            app.connection.setTransmitting(false)
            update()
            return
        }
        val intent = Intent(this, MainActivity::class.java)
            .setAction(MainActivity.ACTION_START_TRANSMISSION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun update() {
        val tile = qsTile ?: return
        val on = app.connection.settings.value.transmitting
        tile.state = when {
            app.state.value.device == null -> Tile.STATE_UNAVAILABLE
            on -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.label = getString(R.string.tile_label)
        tile.subtitle = getString(if (on) R.string.tile_on else R.string.tile_off)
        tile.updateTile()
    }
}
