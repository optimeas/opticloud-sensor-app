package com.optimeas.opticloudsensor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.optimeas.opticloudsensor.core.JournalEntry
import com.optimeas.opticloudsensor.core.JournalNote
import com.optimeas.opticloudsensor.core.journal.JournalStatus
import com.optimeas.opticloudsensor.core.journal.QueuedEntry
import com.optimeas.opticloudsensor.signin.BackArrow
import com.optimeas.opticloudsensor.storage.NoteInput
import com.optimeas.opticloudsensor.storage.SaveResult
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.launch

/**
 * The short form of a journal entry (see `docs/spec/journal.md`, Quick note): the cursor is in the text; the title
 * and the details with status and priority are optional, and the details are closed and hold the defaults.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteScreen(save: suspend (NoteInput) -> SaveResult, done: () -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf(JournalEntry.Status.CREATED) }
    var priority by rememberSaveable { mutableStateOf(JournalEntry.Priority.MEDIUM) }
    var details by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<SaveResult?>(null) }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BackHandler(enabled = !saving, onBack = done)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.note_title)) },
                navigationIcon = {
                    IconButton(onClick = done, enabled = !saving) { Icon(BackArrow, contentDescription = stringResource(R.string.cancel)) }
                },
                actions = {
                    TextButton(
                        enabled = text.isNotBlank() && !saving,
                        onClick = {
                            saving = true
                            scope.launch {
                                val result = save(NoteInput(title, text, status, priority))
                                saving = false
                                if (result == SaveResult.SAVED) done() else problem = result
                            }
                        },
                    ) { Text(stringResource(R.string.note_save)) }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState())) {
            if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
            problem?.let {
                Text(
                    stringResource(if (it == SaveResult.FULL) R.string.note_full else R.string.note_not_signed_in),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(16.dp),
                )
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(R.string.note_text)) },
                    minLines = 4,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.note_title_field)) },
                    placeholder = { Text(JournalNote.title("", text)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            ListItem(
                modifier = Modifier.clickable { details = !details },
                headlineContent = { Text(stringResource(R.string.note_details)) },
                supportingContent = {
                    Text(stringResource(R.string.note_details_summary, statusName(status), priorityName(priority)))
                },
                trailingContent = { Text(if (details) "▲" else "▼") },
            )
            AnimatedVisibility(details) {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.note_status), style = MaterialTheme.typography.labelLarge)
                    Choice(JournalEntry.Status.entries, status, { status = it }) { statusName(it) }
                    Text(stringResource(R.string.note_priority), style = MaterialTheme.typography.labelLarge)
                    Choice(JournalEntry.Priority.entries, priority, { priority = it }) { priorityName(it) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> Choice(options: List<T>, selected: T, select: (T) -> Unit, name: @Composable (T) -> String) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { select(option) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
            ) { Text(name(option)) }
        }
    }
}

@Composable
private fun statusName(status: JournalEntry.Status) = stringResource(
    when (status) {
        JournalEntry.Status.CREATED -> R.string.note_status_created
        JournalEntry.Status.ARCHIVED -> R.string.note_status_archived
    },
)

@Composable
private fun priorityName(priority: JournalEntry.Priority) = stringResource(
    when (priority) {
        JournalEntry.Priority.LOW -> R.string.note_priority_low
        JournalEntry.Priority.MEDIUM -> R.string.note_priority_medium
        JournalEntry.Priority.HIGH -> R.string.note_priority_high
    },
)

/** What the list of journal entries can do. */
interface JournalActions {
    fun sendAgain(id: Long)

    fun delete(id: Long)

    fun deliver()

    fun back()
}

/**
 * The journal entries that wait or were set aside (see `docs/spec/offline-queue.md`, Journal entries, Status): each
 * with its title, the moment of saving, and, for an entry set aside, the message of the server.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JournalScreen(status: JournalStatus, entries: List<QueuedEntry>, actions: JournalActions) {
    var deleting by remember { mutableStateOf<QueuedEntry?>(null) }
    BackHandler(onBack = actions::back)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.journal_title)) },
                navigationIcon = {
                    IconButton(onClick = actions::back) { Icon(BackArrow, contentDescription = stringResource(R.string.back)) }
                },
                actions = {
                    if (status.waiting > 0) TextButton(onClick = actions::deliver) { Text(stringResource(R.string.journal_deliver)) }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                Text(
                    journalSummary(status),
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (status.signInNeeded) Hint(stringResource(R.string.journal_sign_in))
                if (status.otherUser > 0) Hint(stringResource(R.string.journal_other_user, status.otherUser))
                HorizontalDivider()
            }
            items(entries, key = { it.id }) { queued ->
                ListItem(
                    headlineContent = { Text(JournalNote.title(queued.entry.title, queued.entry.text)) },
                    supportingContent = {
                        Column {
                            Text(savedAt(queued.entry.savedAt))
                            queued.failure?.let {
                                Text(stringResource(R.string.journal_set_aside, it), color = MaterialTheme.colorScheme.error)
                            }
                        }
                    },
                    trailingContent = {
                        Row {
                            if (queued.failure != null) {
                                TextButton(onClick = { actions.sendAgain(queued.id) }) { Text(stringResource(R.string.journal_send_again)) }
                            }
                            TextButton(onClick = { deleting = queued }) { Text(stringResource(R.string.journal_delete)) }
                        }
                    },
                )
            }
        }
    }
    deleting?.let { queued ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.journal_delete_title)) },
            text = { Text(stringResource(R.string.journal_delete_text, JournalNote.title(queued.entry.title, queued.entry.text))) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    actions.delete(queued.id)
                }) { Text(stringResource(R.string.journal_delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** How many entries wait and how many were set aside. */
@Composable
fun journalSummary(status: JournalStatus): String = when {
    status.waiting == 0 && status.setAside == 0 -> stringResource(R.string.journal_all_delivered)
    status.setAside == 0 -> stringResource(R.string.journal_waiting, status.waiting)
    else -> stringResource(R.string.journal_waiting_set_aside, status.waiting, status.setAside)
}

private val savedAtFormat = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

private fun savedAt(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(savedAtFormat)

/** A pencil for the button of a new note. */
internal val Pencil: ImageVector = ImageVector.Builder("Pencil", 24.dp, 24.dp, 24f, 24f).path(
    fill = SolidColor(Color.Black),
) {
    moveTo(3f, 17.25f)
    verticalLineTo(21f)
    horizontalLineTo(6.75f)
    lineTo(17.81f, 9.94f)
    lineTo(14.06f, 6.19f)
    close()
    moveTo(20.71f, 7.04f)
    curveTo(21.1f, 6.65f, 21.1f, 6.02f, 20.71f, 5.63f)
    lineTo(18.37f, 3.29f)
    curveTo(17.98f, 2.9f, 17.35f, 2.9f, 16.96f, 3.29f)
    lineTo(15.13f, 5.12f)
    lineTo(18.88f, 8.87f)
    close()
}.build()
