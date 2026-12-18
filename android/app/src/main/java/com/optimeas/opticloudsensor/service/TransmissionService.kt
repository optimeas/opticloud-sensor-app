package com.optimeas.opticloudsensor.service

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.service.quicksettings.TileService
import androidx.core.content.edit
import com.optimeas.opticloudsensor.MainActivity
import com.optimeas.opticloudsensor.R
import com.optimeas.opticloudsensor.SensorApplication
import com.optimeas.opticloudsensor.core.connection.TransmissionStatus
import com.optimeas.opticloudsensor.core.connection.TransmissionStatus.Phase
import com.optimeas.opticloudsensor.storage.AppModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The foreground service that runs while transmission is on (see `docs/spec/connection.md`, Status outside the app).
 * It keeps the process and the CPU awake, so that the app samples and sends also with the screen off, and its
 * notification is the status: the device, the phase, the samples waiting, the time since transmission was switched
 * on, and a button that switches transmission off.
 */
class TransmissionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var app: AppModel
    private lateinit var wakeLock: PowerManager.WakeLock
    private var started = false
    private var locationType = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        app = (application as SensorApplication).appModel
        createChannel(this)
        wakeLock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "opticloudsensor:transmission")
        wakeLock.acquire()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) app.connection.setTransmitting(false)
        enterForeground(notification(status()))
        if (!started) {
            started = true
            observe()
        }
        // After the system ended the process, it starts the service again; the app then goes on sending.
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        scope.cancel()
        if (wakeLock.isHeld) wakeLock.release()
        super.onDestroy()
    }

    private fun observe() {
        scope.launch {
            app.connection.settings.map { it.transmitting }.distinctUntilChanged().collect { on ->
                if (!on) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
        scope.launch {
            // A location permission granted later lets the service use the location in the background as well.
            app.sensors.permitted.map { it.any(LOCATION_ITEMS::contains) }.distinctUntilChanged().collect { permitted ->
                if (permitted != locationType) enterForeground(notification(status()))
            }
        }
        scope.launch {
            val throttle = TransmissionStatus.Throttle()
            combine(app.connection.state, app.queue.status) { state, queue ->
                TransmissionStatus(TransmissionStatus.phase(state), queue.count)
            }.collectLatest { status ->
                val wait = throttle.delay(status, System.currentTimeMillis()) ?: return@collectLatest
                delay(wait)
                getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(status))
                throttle.shown(status, System.currentTimeMillis())
            }
        }
    }

    private fun status() = TransmissionStatus(TransmissionStatus.phase(app.connection.state.value), app.queue.status.value.count)

    private fun enterForeground(notification: Notification) {
        val withLocation = app.sensors.permitted.value.any(LOCATION_ITEMS::contains)
        val base = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        try {
            startForeground(NOTIFICATION_ID, notification, base or if (withLocation) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0)
            locationType = withLocation
        } catch (e: SecurityException) {
            // The location counts for a foreground service only when it starts while the app is visible.
            startForeground(NOTIFICATION_ID, notification, base)
            locationType = false
        }
    }

    private fun notification(status: TransmissionStatus): Notification {
        val text = when (status.phase) {
            Phase.SENDING -> if (status.waiting == 0L) {
                getString(R.string.status_all_delivered)
            } else {
                resources.getQuantityString(R.plurals.status_sending, status.waiting.toInt(), status.waiting.toInt())
            }
            Phase.WAITING -> resources.getQuantityString(R.plurals.status_waiting, status.waiting.toInt(), status.waiting.toInt())
            Phase.REFUSED -> getString(R.string.status_refused)
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, TransmissionService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_status)
            .setContentTitle(app.state.value.device?.device?.name ?: getString(R.string.app_name))
            .setContentText(text)
            .setWhen(since(this) ?: System.currentTimeMillis())
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, getString(R.string.status_stop), stop).build())
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "transmission"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_STOP = "com.optimeas.opticloudsensor.STOP_TRANSMISSION"
        private val LOCATION_ITEMS = setOf("position", "altitude", "speed", "course", "locationAccuracy")

        @Volatile
        private var running = false

        /**
         * Starts the service whenever transmission is on, and keeps the time transmission was switched on. Android
         * allows a foreground service to start only while the app is visible, with few exceptions; when the attempt
         * fails, the app tries again when it comes to the foreground. Until then it sends while its process runs.
         */
        fun follow(context: Context, app: AppModel, foreground: StateFlow<Boolean>) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
            val transmitting = app.connection.settings.map { it.transmitting }.distinctUntilChanged()
            scope.launch {
                combine(transmitting, foreground) { on, visible -> on to visible }.collect { (on, _) ->
                    val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                    if (on) {
                        if (since(context) == null) preferences.edit { putLong(SINCE, System.currentTimeMillis()) }
                        if (!running) start(context)
                    } else {
                        preferences.edit { remove(SINCE) }
                    }
                    TileService.requestListeningState(context, ComponentName(context, TransmissionTileService::class.java))
                }
            }
        }

        private fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, TransmissionService::class.java))
            } catch (e: ForegroundServiceStartNotAllowedException) {
                // Started from the background; the next attempt comes when the app is visible.
            }
        }

        /** The moment transmission was switched on, or null while it is off. */
        fun since(context: Context): Long? = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getLong(SINCE, 0).takeIf { it > 0 }

        private const val PREFERENCES = "transmission"
        private const val SINCE = "since"

        private fun createChannel(context: Context) {
            val channel = NotificationChannel(CHANNEL_ID, context.getString(R.string.status_channel), NotificationManager.IMPORTANCE_LOW)
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
}
