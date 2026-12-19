package com.optimeas.opticloudsensor

import android.icu.text.NumberFormat
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.optimeas.opticloudsensor.core.Catalog
import com.optimeas.opticloudsensor.core.Item
import com.optimeas.opticloudsensor.core.Kind
import com.optimeas.opticloudsensor.core.TelemetryValue
import com.optimeas.opticloudsensor.core.connection.ConnectionState
import com.optimeas.opticloudsensor.core.connection.DeviceSettings
import com.optimeas.opticloudsensor.core.connection.LiveState
import com.optimeas.opticloudsensor.core.connection.QueueStatus
import com.optimeas.opticloudsensor.core.journal.JournalStatus
import com.optimeas.opticloudsensor.storage.DeviceChoice
import java.util.Date

/** What the tab Live shows. */
data class LiveScreenState(
    val device: DeviceChoice?,
    val connection: ConnectionState,
    val settings: DeviceSettings,
    val live: LiveState,
    val queue: QueueStatus,
    val offered: Set<String>,
    /** Selected items whose permission is missing. */
    val missingPermissions: Set<String>,
    val journal: JournalStatus,
)

interface LiveActions {
    fun setTransmitting(on: Boolean)

    fun requestPermissions(items: Set<String>)

    fun newNote()

    fun openJournal()
}

/** The phone as a sensor: the connection, the button for sending, and the values of the last tick by group. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveScreen(state: LiveScreenState, actions: LiveActions, modifier: Modifier = Modifier) {
    val selected = state.settings.selection.items(state.offered).toSet()
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { DeviceTitle(state.device) }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = actions::newNote,
                icon = { Icon(Pencil, contentDescription = null) },
                text = { Text(stringResource(R.string.live_new_note)) },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            // Room for the floating button below the last value.
            contentPadding = PaddingValues(bottom = 96.dp),
        ) {
            item { StatusCard(state, actions) }
            if (state.journal.waiting > 0 || state.journal.setAside > 0) {
                item {
                    ListItem(
                        modifier = Modifier.clickable(onClick = actions::openJournal),
                        headlineContent = { Text(stringResource(R.string.journal_title)) },
                        supportingContent = { Text(journalSummary(state.journal)) },
                    )
                }
            }
            if (!state.settings.transmitting) {
                item { SectionNote(stringResource(R.string.live_not_sending)) }
            } else {
                for (group in Catalog.groups) {
                    val items = group.items.filter { it.key in selected }
                    if (items.isEmpty()) continue
                    item(key = "group ${group.key}") { SectionTitle(groupName(group)) }
                    items(items, key = { it.key }) { ValueRow(it, state.live.values) }
                    if (group.key == "sound") item { SectionNote(stringResource(R.string.live_sound_note)) }
                }
            }
        }
    }
}

@Composable
private fun DeviceTitle(choice: DeviceChoice?) {
    Column {
        Text(choice?.device?.name ?: stringResource(R.string.app_name), maxLines = 1)
        if (choice != null) {
            Text(
                listOf(choice.tenant.name, choice.project.name).filter(String::isNotEmpty).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/** The connection, the button for sending, and what has been sent. */
@Composable
private fun StatusCard(state: LiveScreenState, actions: LiveActions) {
    val transmitting = state.settings.transmitting
    ElevatedCard(Modifier.fillMaxWidth().padding(16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(state.connection.title),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    color = when (state.connection) {
                        ConnectionState.Connected -> MaterialTheme.colorScheme.primary
                        is ConnectionState.Refused -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Text(
                    stringResource(R.string.every_seconds, state.settings.sendRate),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            connectionProblem(state.connection)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Button(
                onClick = { actions.setTransmitting(!transmitting) },
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                colors = if (transmitting) {
                    ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError)
                } else {
                    ButtonDefaults.buttonColors()
                },
            ) {
                Icon(if (transmitting) Stop else Play, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(if (transmitting) R.string.live_stop else R.string.live_start))
            }
            Row {
                state.live.since?.let {
                    Statistic(DateFormat.getTimeFormat(LocalContext.current).format(Date(it)), R.string.live_since, Modifier.weight(1f))
                    Statistic(number(state.live.samples.toDouble(), 0), R.string.live_samples, Modifier.weight(1f))
                }
                Statistic(number(state.queue.count.toDouble(), 0), R.string.live_waiting, Modifier.weight(1f))
            }
            if (state.missingPermissions.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.permission_missing),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    TextButton(onClick = { actions.requestPermissions(state.missingPermissions) }) {
                        Text(stringResource(R.string.sensors_allow))
                    }
                }
            }
        }
    }
}

@Composable
private fun Statistic(value: String, label: Int, modifier: Modifier) {
    Column(modifier.semantics(mergeDescendants = true) { }) {
        Text(value, style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The value of an item as it was sent; below an aggregated value, its range since the tick before. */
@Composable
private fun ValueRow(item: Item, values: Map<String, TelemetryValue>) {
    val shown = item.valueKeys.mapNotNull { values[it] }
    if (item.key == "dataVolume" && shown.size == 4) {
        DataVolumeRow(item, shown.map { bytes(((it as? TelemetryValue.Number)?.value ?: 0.0).toLong()) })
        return
    }
    val range = if (item.kind == Kind.AGGREGATED && item.valueKeys.size == 1) {
        listOf("Min", "Max").mapNotNull { values[item.valueKeys[0] + it] }
    } else {
        emptyList()
    }
    ListItem(
        headlineContent = { Text(itemName(item.key)) },
        supportingContent = if (range.size == 2) {
            { Text(range.map { valueText(it, item) }.joinToString(" – ") + unitSuffix(item)) }
        } else {
            null
        },
        trailingContent = {
            Text(
                if (shown.isEmpty()) "–" else shown.map { valueText(it, item) }.joinToString("  ") + unitSuffix(item),
                style = MaterialTheme.typography.bodyLarge,
            )
        },
    )
}

/** Four values at once: mobile network and Wi-Fi, today and this month. */
@Composable
private fun DataVolumeRow(item: Item, volumes: List<String>) {
    ListItem(
        headlineContent = { Text(itemName(item.key)) },
        supportingContent = {
            Column {
                Text(stringResource(R.string.live_volume_today, volumes[0], volumes[1]))
                Text(stringResource(R.string.live_volume_month, volumes[2], volumes[3]))
            }
        },
    )
}

private fun unitSuffix(item: Item) = when (item.unit) {
    "" -> ""
    // No space before the sign of an angle.
    "°" -> "°"
    else -> " " + item.unit
}

/** A value in the language of the phone, with the decimals of its resolution. */
@Composable
private fun valueText(value: TelemetryValue, item: Item): String = when (value) {
    is TelemetryValue.Bool -> stringResource(if (value.value) R.string.yes else R.string.no)
    is TelemetryValue.Text -> word(item.key, value.value)?.let { stringResource(it) } ?: value.value
    is TelemetryValue.Number ->
        if (item.key == "batteryLevel") {
            NumberFormat.getPercentInstance().format(value.value)
        } else {
            number(value.value, (-(item.resolution?.exponent ?: 0)).coerceAtLeast(0))
        }
}

private fun number(value: Double, decimals: Int): String = NumberFormat.getNumberInstance().apply {
    minimumFractionDigits = decimals
    maximumFractionDigits = decimals
}.format(value)

/** The word for a text value; optiCLOUD gets the value as written in the catalog. */
private fun word(item: String, value: String): Int? = when ("$item $value") {
    "network wifi" -> R.string.data_volume_wifi
    "network cellular" -> R.string.data_volume_mobile
    "network other" -> R.string.value_network_other
    "network none" -> R.string.value_network_none
    "thermalState nominal" -> R.string.value_thermal_nominal
    "thermalState fair" -> R.string.value_thermal_fair
    "thermalState serious" -> R.string.value_thermal_serious
    "thermalState critical" -> R.string.value_thermal_critical
    else -> null
}
