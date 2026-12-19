package com.optimeas.opticloudsensor

import android.content.res.Resources
import android.os.Build
import com.optimeas.opticloudsensor.core.connection.ConnectionReason
import com.optimeas.opticloudsensor.core.connection.LogEntry
import com.optimeas.opticloudsensor.core.connection.LogEntry.Event
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The most characters of a report; Android limits what one app can hand to another. */
private const val REPORT_LIMIT = 100_000

/**
 * The diagnosis as text to pass on, for example to support: the app and the phone, the device and the settings, the
 * offline queue, and the log. It holds no access token and no password.
 */
fun diagnosisReport(state: DiagnosisState, resources: Resources): String = buildString {
    fun line(label: Int, value: String) = appendLine(resources.getString(label) + ": " + value)
    appendLine("optiCLOUD Sensor ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
    appendLine("${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
    appendLine(dateTime(System.currentTimeMillis()))
    appendLine()
    state.app.device?.let { line(R.string.settings_device, "${it.device.name} · ${it.project.name} · ${it.tenant.name}") }
    line(R.string.settings_server, state.app.address.text)
    val reason = state.connection.problem?.let { " (${it.name})" }.orEmpty()
    line(R.string.settings_connection, resources.getString(state.connection.title) + reason)
    val settings = state.settings
    line(
        R.string.settings_transmission,
        listOf(
            resources.getString(if (settings.transmitting) R.string.yes else R.string.no),
            resources.getString(R.string.every_seconds, settings.sendRate),
            resources.getString(settings.sendMode.title),
        ).joinToString(),
    )
    line(R.string.sensors_title, state.reportedSensors)
    line(R.string.diagnosis_samples, state.queue.count.toString())
    line(R.string.diagnosis_discarded, state.queue.discarded.count.toString())
    appendLine()
    appendLine(resources.getString(R.string.diagnosis_log))
    for (entry in state.log) {
        if (length > REPORT_LIMIT) {
            appendLine("…")
            break
        }
        appendLine("${entry.time()}  ${entry.title(resources)}")
        entry.detailText(resources)?.lines()?.forEach { appendLine("          $it") }
    }
}

// Made for each use, because the language of the phone can change while the app runs.
private fun ZonedDateTime.text(withDate: Boolean): String = format(
    if (withDate) {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT, FormatStyle.MEDIUM)
    } else {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.MEDIUM)
    },
)

private fun moment(ts: Long): ZonedDateTime = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault())

fun dateTime(ts: Long): String = moment(ts).text(withDate = true)

/** The time of the entry, with the date for an entry of an earlier day. */
fun LogEntry.time(): String = moment(ts).let { it.text(withDate = it.toLocalDate() != LocalDate.now()) }

fun LogEntry.title(resources: Resources): String = when (event) {
    Event.APP_STARTED -> resources.getString(R.string.log_app_started)
    Event.FOREGROUND -> resources.getString(R.string.log_foreground)
    Event.BACKGROUND -> resources.getString(R.string.log_background)
    Event.PAUSED -> resources.getString(R.string.log_paused)
    Event.STATE -> resources.getString(
        when (LogEntry.State.entries.firstOrNull { it.name == subject }) {
            LogEntry.State.CONNECTING -> R.string.state_connecting
            LogEntry.State.CONNECTED -> R.string.state_connected
            LogEntry.State.WAITING -> R.string.state_waiting
            LogEntry.State.REFUSED -> R.string.state_refused
            LogEntry.State.DISCONNECTED, null -> R.string.state_disconnected
        },
    )
    Event.BOUND -> resources.getString(R.string.log_bound)
    Event.SHARED_READ -> resources.getString(R.string.log_shared_read)
    Event.SHARED_AFTER_CONNECT -> resources.getString(R.string.log_shared_after_connect)
    Event.SHARED_CHANGED -> resources.getString(R.string.log_shared_changed)
    Event.SHARED_UNREADABLE -> resources.getString(R.string.log_shared_unreadable)
    Event.VALUE_IGNORED -> resources.getString(R.string.log_value_ignored, subject)
    Event.COMMAND -> resources.getString(R.string.log_command, subject)
    Event.COMMAND_UNREADABLE -> resources.getString(R.string.log_command_unreadable)
    Event.TELEMETRY_SENT -> resources.getString(R.string.log_telemetry_sent, subject)
    Event.ATTRIBUTE_SENT -> resources.getString(R.string.log_attribute_sent, subject)
    Event.ATTRIBUTE_NOT_SENT -> resources.getString(R.string.log_attribute_not_sent, subject)
}

fun LogEntry.detailText(resources: Resources): String? = when (event) {
    Event.STATE -> ConnectionReason.entries.firstOrNull { it.name == detail }?.let { resources.getString(it.explanation) }
    Event.PAUSED -> resources.getString(R.string.log_paused_detail, subject)
    else -> detail
}
