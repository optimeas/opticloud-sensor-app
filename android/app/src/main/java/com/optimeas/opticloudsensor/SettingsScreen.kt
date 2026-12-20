package com.optimeas.opticloudsensor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import com.optimeas.opticloudsensor.core.Catalog
import com.optimeas.opticloudsensor.core.SendMode
import com.optimeas.opticloudsensor.core.api.AccountDeletion
import com.optimeas.opticloudsensor.core.connection.ConnectionState
import com.optimeas.opticloudsensor.core.connection.DeviceSettings
import com.optimeas.opticloudsensor.storage.AppState
import com.optimeas.opticloudsensor.storage.DataVolumeSummary

/** What the tab Settings shows. */
data class SettingsScreenState(
    val app: AppState,
    val connection: ConnectionState,
    val settings: DeviceSettings,
    val offered: Set<String>,
    /** Selected items whose permission is missing. */
    val missingPermissions: Set<String>,
    /** Samples that wait to be sent; they are discarded when the user picks another device. */
    val waitingSamples: Long,
    val dataVolume: DataVolumeSummary,
)

interface SettingsActions {
    fun connect()

    fun disconnect()

    fun setSendRate(seconds: Int)

    fun setSendMode(mode: SendMode)

    fun openSensors()

    fun requestPermissions(items: Set<String>)

    fun openDataVolume()

    fun chooseDevice()

    fun signOut()

    /** What deleting the account removes; throws when the server cannot tell. */
    suspend fun accountDeletion(): AccountDeletion

    /** Deletes the account. The app then has no device any more and leaves this screen. */
    suspend fun deleteAccount(password: String)

    fun openAbout()
}

private enum class Dialog { SEND_RATE, SEND_MODE, CHANGE_DEVICE, DELETE_ACCOUNT }

/** Device, connection, transmission, and account (see `docs/spec/configuration.md`), and the way to About. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(state: SettingsScreenState, actions: SettingsActions, modifier: Modifier = Modifier) {
    var dialog by rememberSaveable { mutableStateOf<Dialog?>(null) }
    Scaffold(modifier = modifier, topBar = { TopAppBar(title = { Text(stringResource(R.string.tab_settings)) }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            SectionTitle(stringResource(R.string.settings_device))
            state.app.device?.let { choice ->
                Value(R.string.settings_name, choice.device.name)
                Value(R.string.settings_project, choice.project.name)
                Value(R.string.settings_tenant, choice.tenant.name)
            }
            Value(R.string.settings_server, state.app.address.text)
            Action(R.string.settings_choose_device) {
                if (state.waitingSamples > 0) dialog = Dialog.CHANGE_DEVICE else actions.chooseDevice()
            }
            HorizontalDivider()
            ConnectionSection(state, actions)
            HorizontalDivider()
            TransmissionSection(state, actions) { dialog = it }
            HorizontalDivider()
            SectionTitle(stringResource(R.string.settings_account))
            if (state.app.signedIn) {
                Action(R.string.settings_sign_out, MaterialTheme.colorScheme.error, actions::signOut)
                SectionNote(stringResource(R.string.settings_signed_in_note))
                Action(R.string.delete_account, MaterialTheme.colorScheme.error) { dialog = Dialog.DELETE_ACCOUNT }
            } else {
                Action(R.string.sign_in_title, onClick = actions::chooseDevice)
                SectionNote(stringResource(R.string.settings_signed_out_note))
            }
            HorizontalDivider()
            ListItem(
                modifier = Modifier.clickable(onClick = actions::openAbout),
                headlineContent = { Text(stringResource(R.string.about_title)) },
            )
        }
    }
    when (dialog) {
        Dialog.SEND_RATE -> SendRateDialog(state.settings.sendRate, actions::setSendRate) { dialog = null }
        Dialog.SEND_MODE -> SendModeDialog(state.settings.sendMode, actions::setSendMode) { dialog = null }
        Dialog.CHANGE_DEVICE -> ChangeDeviceDialog(state.waitingSamples.toInt(), actions::chooseDevice) { dialog = null }
        Dialog.DELETE_ACCOUNT -> DeleteAccountDialog(state.app.address, actions) { dialog = null }
        null -> Unit
    }
}

@Composable
private fun ConnectionSection(state: SettingsScreenState, actions: SettingsActions) {
    val connected = state.settings.connected
    SectionTitle(stringResource(R.string.settings_connection))
    ListItem(
        modifier = Modifier.toggleable(connected, role = Role.Switch) { if (it) actions.connect() else actions.disconnect() },
        headlineContent = { Text(stringResource(R.string.settings_connect)) },
        supportingContent = { Text(stringResource(R.string.settings_connect_detail)) },
        trailingContent = { Switch(checked = connected, onCheckedChange = null) },
    )
    val problem = connectionProblem(state.connection)
    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_status)) },
        supportingContent = { Text(listOfNotNull(stringResource(state.connection.title), problem).joinToString(": ")) },
        trailingContent = if (connected && state.connection is ConnectionState.Refused) {
            { TextButton(onClick = actions::connect) { Text(stringResource(R.string.settings_connect_again)) } }
        } else {
            null
        },
    )
}

@Composable
private fun TransmissionSection(state: SettingsScreenState, actions: SettingsActions, open: (Dialog) -> Unit) {
    val settings = state.settings
    val rateManaged = "sendRate" in settings.managed
    val rate = stringResource(R.string.every_seconds, settings.sendRate)
    SectionTitle(stringResource(R.string.settings_transmission))
    ListItem(
        modifier = Modifier.clickable(enabled = !rateManaged) { open(Dialog.SEND_RATE) },
        headlineContent = { Text(stringResource(R.string.settings_send_rate)) },
        supportingContent = { Text(if (rateManaged) managed(rate) else rate) },
    )
    ListItem(
        modifier = Modifier.clickable { open(Dialog.SEND_MODE) },
        headlineContent = { Text(stringResource(R.string.settings_send_mode)) },
        supportingContent = { Text(stringResource(settings.sendMode.title)) },
    )
    SensorsRow(state, actions)
    ListItem(
        modifier = Modifier.clickable(onClick = actions::openDataVolume),
        headlineContent = { Text(stringResource(R.string.settings_data_volume)) },
        supportingContent = {
            Text(stringResource(R.string.settings_data_volume_detail, bytes(state.dataVolume.today.mobile), bytes(state.dataVolume.today.wifi)))
        },
    )
    SectionNote(stringResource(R.string.settings_transmission_note))
}

/** How many of the groups of this phone are selected; opens the selection. */
@Composable
private fun SensorsRow(state: SettingsScreenState, actions: SettingsActions) {
    val groups = Catalog.groups.filter { group -> group.items.any { it.key in state.offered } }
    val selected = state.settings.selection.items(state.offered).toSet()
    val chosen = groups.count { group -> group.items.any { it.key in selected } }
    val summary = pluralStringResource(R.plurals.sensors_selected_of, groups.size, chosen, groups.size)
    ListItem(
        modifier = Modifier.clickable(onClick = actions::openSensors),
        headlineContent = { Text(stringResource(R.string.sensors_title)) },
        supportingContent = {
            Column {
                Text(if ("sensors" in state.settings.managed) managed(summary) else summary)
                if (state.missingPermissions.isNotEmpty()) {
                    Text(stringResource(R.string.permission_missing), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        trailingContent = if (state.missingPermissions.isNotEmpty()) {
            { TextButton(onClick = { actions.requestPermissions(state.missingPermissions) }) { Text(stringResource(R.string.sensors_allow)) } }
        } else {
            null
        },
    )
}

@Composable
private fun managed(value: String) = value + " · " + stringResource(R.string.settings_managed)

@Composable
private fun Value(label: Int, value: String) {
    ListItem(headlineContent = { Text(stringResource(label)) }, supportingContent = { Text(value) })
}

@Composable
private fun Action(label: Int, color: Color = MaterialTheme.colorScheme.primary, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
        headlineContent = { Text(stringResource(label), color = color) },
    )
}

val SendMode.title: Int
    get() = when (this) {
        SendMode.ON_CHANGE -> R.string.send_mode_on_change
        SendMode.EVERY_TICK -> R.string.send_mode_every_tick
    }

@Composable
private fun SendRateDialog(current: Int, set: (Int) -> Unit, close: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(current.toString()) }
    val seconds = text.trim().toIntOrNull()?.takeIf { it in DeviceSettings.SEND_RATES }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.settings_send_rate)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(R.string.settings_send_rate_seconds)) },
                supportingText = { Text(stringResource(R.string.settings_send_rate_range)) },
                isError = seconds == null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                enabled = seconds != null,
                onClick = {
                    seconds?.let(set)
                    close()
                },
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun SendModeDialog(current: SendMode, set: (SendMode) -> Unit, close: () -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.settings_send_mode)) },
        text = {
            Column(Modifier.selectableGroup()) {
                for (mode in SendMode.entries) {
                    ListItem(
                        modifier = Modifier.selectable(selected = mode == current, role = Role.RadioButton) {
                            set(mode)
                            close()
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text(stringResource(mode.title)) },
                        supportingContent = {
                            Text(
                                stringResource(
                                    when (mode) {
                                        SendMode.ON_CHANGE -> R.string.send_mode_on_change_detail
                                        SendMode.EVERY_TICK -> R.string.send_mode_every_tick_detail
                                    },
                                ),
                            )
                        },
                        leadingContent = { RadioButton(selected = mode == current, onClick = null) },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ChangeDeviceDialog(waiting: Int, choose: () -> Unit, close: () -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.change_device_title)) },
        text = { Text(pluralStringResource(R.plurals.change_device_text, waiting, waiting)) },
        confirmButton = {
            TextButton(onClick = {
                close()
                choose()
            }) { Text(stringResource(R.string.change_device_button)) }
        },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } },
    )
}
