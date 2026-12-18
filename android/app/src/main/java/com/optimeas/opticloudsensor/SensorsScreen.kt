package com.optimeas.opticloudsensor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.optimeas.opticloudsensor.core.Catalog
import com.optimeas.opticloudsensor.core.Group
import com.optimeas.opticloudsensor.core.connection.DeviceSettings
import com.optimeas.opticloudsensor.sensors.Permissions
import com.optimeas.opticloudsensor.signin.BackArrow

/** What the sensor selection shows: the selection, the items the phone offers, and those that are permitted. */
data class SensorsState(val settings: DeviceSettings, val offered: Set<String>, val permitted: Set<String>)

/** What the sensor selection can do. */
interface SensorsActions {
    fun setSelection(selected: Set<String>)

    /** Asks for the permissions of [items]. */
    fun requestPermissions(items: Set<String>)

    fun back()
}

/**
 * The selection of sensors (see `docs/spec/sensors.md`, Selection): the user switches whole groups on and off and
 * can open a group to deselect single items. A permission is asked for when an item that needs it is selected.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SensorsScreen(state: SensorsState, actions: SensorsActions) {
    BackHandler(onBack = actions::back)
    val managed = "sensors" in state.settings.managed
    val selected = state.settings.selection.selected
    var open by rememberSaveable { mutableStateOf<String?>(null) }

    fun select(items: Set<String>) {
        actions.setSelection(items)
        val missing = items.filter { it in state.offered && it !in state.permitted && it !in selected }.toSet()
        if (missing.isNotEmpty()) actions.requestPermissions(missing)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.sensors_title)) },
                navigationIcon = {
                    IconButton(onClick = actions::back) {
                        Icon(BackArrow, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            if (managed) {
                Text(
                    stringResource(R.string.sensors_managed),
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            for (group in Catalog.groups) {
                val items = group.items.map { it.key }.filter { it in state.offered }
                if (items.isEmpty()) continue
                val chosen = items.filter { it in selected }
                val unpermitted = chosen.filter { it !in state.permitted }
                ListItem(
                    modifier = Modifier.clickable { open = if (open == group.key) null else group.key },
                    headlineContent = { Text(groupName(group)) },
                    supportingContent = {
                        Text(
                            if (unpermitted.isNotEmpty()) {
                                stringResource(R.string.sensors_permission_missing)
                            } else {
                                pluralStringResource(R.plurals.sensors_selected_of, items.size, chosen.size, items.size)
                            },
                        )
                    },
                    trailingContent = {
                        Switch(
                            checked = chosen.isNotEmpty(),
                            enabled = !managed,
                            onCheckedChange = { on -> select(if (on) selected + items else selected - items.toSet()) },
                        )
                    },
                )
                if (unpermitted.isNotEmpty()) {
                    TextButton(
                        onClick = { actions.requestPermissions(unpermitted.toSet()) },
                        modifier = Modifier.padding(start = 8.dp),
                    ) { Text(stringResource(R.string.sensors_allow)) }
                }
                if (open == group.key) {
                    for (item in items) {
                        ListItem(
                            modifier = Modifier.padding(start = 16.dp),
                            headlineContent = { Text(itemName(item)) },
                            supportingContent = { Text(item, style = MaterialTheme.typography.bodySmall) },
                            leadingContent = {
                                Checkbox(
                                    checked = item in selected,
                                    enabled = !managed,
                                    onCheckedChange = { on -> select(if (on) selected + item else selected - item) },
                                )
                            },
                        )
                    }
                }
                HorizontalDivider()
            }
            Text(
                stringResource(R.string.sensors_note),
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** The items of [selection] that the phone offers but whose permission is missing. */
fun missingPermissions(settings: DeviceSettings, offered: Set<String>, permitted: Set<String>): Set<String> =
    settings.selection.items(offered).filter { it !in permitted && Permissions.of(it).isNotEmpty() }.toSet()

@Composable
private fun groupName(group: Group): String = stringResource(
    when (group.key) {
        "motion" -> R.string.group_motion
        "environment" -> R.string.group_environment
        "location" -> R.string.group_location
        "activity" -> R.string.group_activity
        "device" -> R.string.group_device
        "sound" -> R.string.group_sound
        "test" -> R.string.group_test
        else -> R.string.group_health
    },
)

@Composable
private fun itemName(item: String): String = when (item) {
    "accel" -> stringResource(R.string.item_accel)
    "accelMagnitude" -> stringResource(R.string.item_accel_magnitude)
    "gyro" -> stringResource(R.string.item_gyro)
    "mag" -> stringResource(R.string.item_mag)
    "orientation" -> stringResource(R.string.item_orientation)
    "pressure" -> stringResource(R.string.item_pressure)
    "light" -> stringResource(R.string.item_light)
    "position" -> stringResource(R.string.item_position)
    "altitude" -> stringResource(R.string.item_altitude)
    "speed" -> stringResource(R.string.item_speed)
    "course" -> stringResource(R.string.item_course)
    "locationAccuracy" -> stringResource(R.string.item_location_accuracy)
    "steps" -> stringResource(R.string.item_steps)
    "batteryLevel" -> stringResource(R.string.item_battery_level)
    "charging" -> stringResource(R.string.item_charging)
    "network" -> stringResource(R.string.item_network)
    "thermalState" -> stringResource(R.string.item_thermal_state)
    "powerSaving" -> stringResource(R.string.item_power_saving)
    "cellularSignal" -> stringResource(R.string.item_cellular_signal)
    "dataVolume" -> stringResource(R.string.item_data_volume)
    "soundLevel" -> stringResource(R.string.item_sound_level)
    "testCounter" -> stringResource(R.string.item_test_counter)
    "testSine" -> stringResource(R.string.item_test_sine)
    else -> item
}
