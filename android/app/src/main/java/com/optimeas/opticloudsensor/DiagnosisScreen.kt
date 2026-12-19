package com.optimeas.opticloudsensor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.optimeas.opticloudsensor.core.TelemetryValue
import com.optimeas.opticloudsensor.core.connection.ConnectionState
import com.optimeas.opticloudsensor.core.connection.DeviceSettings
import com.optimeas.opticloudsensor.core.connection.LogEntry
import com.optimeas.opticloudsensor.core.connection.QueueStatus
import com.optimeas.opticloudsensor.core.journal.JournalStatus
import com.optimeas.opticloudsensor.storage.AppState

/** What the tab Diagnosis shows. */
data class DiagnosisState(
    val app: AppState,
    val connection: ConnectionState,
    val settings: DeviceSettings,
    val reportedSensors: String,
    val queue: QueueStatus,
    val journal: JournalStatus,
    /** The newest entry first. */
    val log: List<LogEntry>,
)

interface DiagnosisActions {
    fun sendTelemetry(key: String, value: TelemetryValue)

    fun sendAttribute(key: String, value: TelemetryValue)

    fun resetDiscarded()

    fun openJournal()

    fun clearLog()

    /** Passes [report] on to another app. */
    fun share(report: String)
}

/**
 * A place to check every path of communication by hand, and the tool for support (see `docs/project-brief.md`,
 * Test area).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosisScreen(state: DiagnosisState, actions: DiagnosisActions, modifier: Modifier = Modifier) {
    val resources = LocalResources.current
    // Kept here, because the list forgets what scrolls out of sight.
    var key by rememberSaveable { mutableStateOf("testValue") }
    var type by rememberSaveable { mutableStateOf(ValueType.NUMBER) }
    var text by rememberSaveable { mutableStateOf("") }
    var flag by rememberSaveable { mutableStateOf(true) }
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tab_diagnosis)) },
                actions = {
                    IconButton(onClick = { actions.share(diagnosisReport(state, resources)) }) {
                        Icon(Share, contentDescription = stringResource(R.string.diagnosis_export))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).imePadding()) {
            item {
                SectionTitle(stringResource(R.string.diagnosis_send_value))
                KeyField(key) { key = it }
                TypeButtons(type) { type = it }
                ValueField(type, text, { text = it }, flag, { flag = it })
                SendButtons(key, testValue(type, text, flag), state.connection == ConnectionState.Connected, actions)
                SectionNote(stringResource(R.string.diagnosis_send_note))
                HorizontalDivider()
            }
            item {
                QueueSection(state.queue, actions)
                HorizontalDivider()
                ListItem(
                    modifier = Modifier.clickable(onClick = actions::openJournal),
                    headlineContent = { Text(stringResource(R.string.journal_title)) },
                    supportingContent = { Text(journalSummary(state.journal)) },
                )
                HorizontalDivider()
            }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { SectionTitle(stringResource(R.string.diagnosis_log)) }
                    if (state.log.isNotEmpty()) {
                        TextButton(onClick = actions::clearLog) { Text(stringResource(R.string.diagnosis_clear)) }
                    }
                }
                if (state.log.isEmpty()) SectionNote(stringResource(R.string.diagnosis_log_empty))
            }
            items(state.log) { entry ->
                ListItem(
                    overlineContent = { Text(entry.time()) },
                    headlineContent = {
                        Text(
                            entry.title(resources),
                            color = if (entry.event.isProblem) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                    },
                    supportingContent = entry.detailText(resources)?.let { detail ->
                        { SelectionContainer { Text(detail, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) } }
                    },
                )
            }
        }
    }
}

private enum class ValueType(val label: Int) {
    NUMBER(R.string.diagnosis_number),
    TEXT(R.string.diagnosis_text),
    BOOLEAN(R.string.diagnosis_boolean),
}

/** Keys are written in lower camel case. */
private val KEY = Regex("[a-z][A-Za-z0-9]*")

/** The value as entered, or null if it is not one of the type. */
private fun testValue(type: ValueType, text: String, flag: Boolean): TelemetryValue? = when (type) {
    ValueType.NUMBER -> text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }?.let(TelemetryValue::Number)
    ValueType.TEXT -> TelemetryValue.Text(text)
    ValueType.BOOLEAN -> TelemetryValue.Bool(flag)
}

@Composable
private fun KeyField(key: String, change: (String) -> Unit) {
    OutlinedTextField(
        value = key,
        onValueChange = change,
        label = { Text(stringResource(R.string.diagnosis_key)) },
        isError = !KEY.matches(key),
        singleLine = true,
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    )
}

@Composable
private fun TypeButtons(type: ValueType, choose: (ValueType) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        for (entry in ValueType.entries) {
            SegmentedButton(
                selected = entry == type,
                onClick = { choose(entry) },
                shape = SegmentedButtonDefaults.itemShape(entry.ordinal, ValueType.entries.size),
            ) { Text(stringResource(entry.label)) }
        }
    }
}

@Composable
private fun ValueField(type: ValueType, text: String, changeText: (String) -> Unit, flag: Boolean, changeFlag: (Boolean) -> Unit) {
    if (type == ValueType.BOOLEAN) {
        ListItem(
            modifier = Modifier.toggleable(flag, role = Role.Switch, onValueChange = changeFlag),
            headlineContent = { Text(stringResource(R.string.diagnosis_value)) },
            trailingContent = { Switch(checked = flag, onCheckedChange = null) },
        )
    } else {
        OutlinedTextField(
            value = text,
            onValueChange = changeText,
            label = { Text(stringResource(R.string.diagnosis_value)) },
            singleLine = true,
            // The text keyboard also for numbers: the numeric one of some phones has no minus sign.
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
    }
}

@Composable
private fun SendButtons(key: String, value: TelemetryValue?, connected: Boolean, actions: DiagnosisActions) {
    val valid = KEY.matches(key) && value != null
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Button(
            onClick = { value?.let { actions.sendTelemetry(key, it) } },
            enabled = valid,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.diagnosis_send_telemetry)) }
        OutlinedButton(
            onClick = { value?.let { actions.sendAttribute(key, it) } },
            enabled = valid && connected,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.diagnosis_send_attribute)) }
    }
}

/** The offline queue of telemetry (see `docs/spec/offline-queue.md`, Status). */
@Composable
private fun QueueSection(queue: QueueStatus, actions: DiagnosisActions) {
    SectionTitle(stringResource(R.string.diagnosis_queue))
    Value(R.string.diagnosis_samples, queue.count.toString())
    Value(R.string.diagnosis_size, bytes(queue.bytes))
    // Always shown: a row that comes and goes with every sample would make the list jump.
    Value(R.string.diagnosis_oldest, queue.oldestTs?.let(::dateTime) ?: "–")
    Value(R.string.diagnosis_discarded, queue.discarded.count.toString())
    val first = queue.discarded.firstTs
    val last = queue.discarded.lastTs
    if (first != null && last != null) {
        ListItem(
            headlineContent = { Text(stringResource(R.string.diagnosis_discarded_range)) },
            supportingContent = { Text("${dateTime(first)} – ${dateTime(last)}") },
        )
    }
    if (queue.discarded.count > 0) {
        TextButton(onClick = actions::resetDiscarded, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(stringResource(R.string.diagnosis_reset_discarded))
        }
    }
}

@Composable
private fun Value(label: Int, value: String) {
    ListItem(
        headlineContent = { Text(stringResource(label)) },
        trailingContent = { Text(value, style = MaterialTheme.typography.bodyMedium) },
    )
}
