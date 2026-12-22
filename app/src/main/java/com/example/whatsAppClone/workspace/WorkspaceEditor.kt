package com.example.whatsAppClone.workspace

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.*
import java.time.format.DateTimeFormatter

internal val draftSaver = Saver<WorkspaceItem?, String>(
    save = { it?.let { item -> Json.encodeToString(item) } },
    restore = { Json.decodeFromString<WorkspaceItem>(it) }
)

internal fun Long.localDateTime(): LocalDateTime =
    Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDateTime()

internal fun LocalDateTime.millis(): Long =
    withSecond(0).withNano(0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

internal fun Long.whenLabel(): String =
    localDateTime().format(DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm"))

internal val priorities = listOf("Low", "Normal", "High")
private val reminders = listOf(-1 to "Off", 0 to "At deadline", 15 to "15 min", 30 to "30 min", 60 to "1 hour")

@Composable
fun WorkspaceEditor(
    original: WorkspaceItem,
    dismiss: () -> Unit,
    saved: () -> Unit,
    openSource: ((WorkspaceItem) -> Unit)? = null
) {
    val context = LocalContext.current
    var draft by rememberSaveable(original.id, stateSaver = Saver<WorkspaceItem, String>(
        save = { Json.encodeToString(it) }, restore = { Json.decodeFromString<WorkspaceItem>(it) }
    )) { mutableStateOf(original) }
    var error by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    val send = draft.kind == Kind.SEND
    val task = draft.kind == Kind.TASK
    val creating = original.revision == 0
    val title = when {
        send -> if (creating) "Schedule message" else "Edit scheduled message"
        task -> if (creating) "New task" else "Edit task"
        else -> if (creating) "New note" else "Edit note"
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        error = if (granted && context.canRemind()) "" else "Notifications are off. Enable them in settings or choose Off."
    }

    fun chooseTime() {
        val initial = if (draft.due > 0) draft.due.localDateTime() else LocalDateTime.now().plusHours(1)
        DatePickerDialog(context, { _, year, month, day ->
            TimePickerDialog(context, { _, hour, minute ->
                val chosen = LocalDateTime.of(year, month + 1, day, hour, minute)
                draft = draft.copy(due = chosen.millis())
                error = ""
            }, initial.hour, initial.minute, android.text.format.DateFormat.is24HourFormat(context)).show()
        }, initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
    }

    fun submit(remove: Boolean) {
        if (busy) return
        val now = System.currentTimeMillis()
        if (!remove) {
            error = when {
                draft.body.isBlank() -> "Enter some text first."
                send && (draft.due <= now || draft.peer.isBlank()) -> "Choose a future send time."
                task && (creating || draft.due != original.due) && draft.due in 1L..now -> "Choose a future deadline."
                task && !draft.done && draft.lead >= 0 && (draft.trigger() ?: 0) <= now ->
                    "Choose a later reminder or switch it off."
                task && draft.trigger() != null && !context.canRemind() ->
                    "Notifications are off. Enable them or choose Off to save without a reminder."
                else -> ""
            }
            if (error.isNotBlank()) return
        }
        busy = true
        persist(context, draft.copy(body = draft.body.trim()), remove) { failure ->
            busy = false
            if (failure != null) error = failure
            else if (remove) dismiss() else saved()
        }
    }

    Dialog(onDismissRequest = { if (!busy) dismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.imePadding().padding(16.dp).widthIn(max = 500.dp).fillMaxWidth(),
            shape = RoundedCornerShape(26.dp), tonalElevation = 3.dp
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    if (!creating) IconButton(onClick = { confirming = true }, enabled = !busy) {
                        Icon(Icons.Default.DeleteOutline, if (send) "Cancel scheduled message" else "Delete")
                    }
                }
                if (draft.peer.isNotEmpty()) {
                    val label = draft.contact.ifBlank { "Conversation" }
                    Text(if (send) "To $label" else "From chat · $label",
                        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                    if (task && openSource != null) {
                        TextButton(onClick = { openSource(original) }) { Text("View original message") }
                    }
                }
                OutlinedTextField(
                    value = draft.body,
                    onValueChange = { draft = draft.copy(body = it.take(if (task || send) 4000 else 12000)); error = "" },
                    label = { Text(when { send -> "Message"; task -> "Task"; else -> "Note" }) },
                    minLines = if (task) 2 else 4, maxLines = 7, enabled = !busy,
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()
                )
                if (task) {
                    Text("Priority", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        priorities.forEachIndexed { index, text ->
                            FilterChip(draft.priority == index, { draft = draft.copy(priority = index) }, { Text(text) })
                        }
                    }
                }
                if (send) {
                    val now = LocalDateTime.now()
                    val tonight = now.toLocalDate().atTime(20, 0)
                    val tomorrow = now.toLocalDate().plusDays(1).atTime(9, 0)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("In 30 min" to now.plusMinutes(30), "Tonight 20:00" to tonight,
                            "Tomorrow 09:00" to tomorrow).filter { it.second.isAfter(now) }.forEach { (title, time) ->
                            AssistChip(onClick = {
                                draft = draft.copy(due = if (title == "In 30 min") System.currentTimeMillis() + 1800000L else time.millis())
                                error = ""
                            }, label = { Text(title) })
                        }
                    }
                }
                if (task || send) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { chooseTime() }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Event, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(when {
                                draft.due > 0 -> draft.due.whenLabel()
                                send -> "Choose send time"
                                else -> "Add deadline"
                            })
                        }
                        if (task && draft.due > 0) IconButton(onClick = {
                            draft = draft.copy(due = 0, lead = -1); error = ""
                        }) { Icon(Icons.Default.Close, "Remove deadline") }
                    }
                }
                if (task && draft.due == 0L && !draft.done) {
                    com.example.whatsAppClone.assist.TaskDates(draft.body, !busy) { time ->
                        draft = draft.copy(due = time)
                        error = ""
                    }
                }
                if (task && draft.due > 0 && !draft.done) {
                    Text("Remind me before the deadline", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        reminders.forEach { (minutes, label) ->
                            FilterChip(draft.lead == minutes, {
                                draft = draft.copy(lead = minutes)
                                error = ""
                                if (minutes >= 0 && Build.VERSION.SDK_INT >= 33 && !context.canRemind()) {
                                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }, { Text(label) })
                        }
                    }
                    if (draft.lead >= 0 && !context.canRemind()) {
                        TextButton(onClick = {
                            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                        }) { Text("Notification settings") }
                    }
                }
                Text(when {
                    send -> "Sends from this phone when online and signed in. Android may delay delivery."
                    task && draft.peer.isNotEmpty() -> "This private copy stays on this phone even if the message is deleted."
                    else -> "Saved on this device for your account."
                }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = dismiss, enabled = !busy) { Text("Close") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { submit(false) }, enabled = !busy && draft.body.isNotBlank()) {
                        Text(if (send && creating) "Schedule" else "Save")
                    }
                }
            }
        }
    }
    if (confirming) AlertDialog(
        onDismissRequest = { confirming = false },
        title = { Text(if (send) "Cancel scheduled message?" else "Delete this item?") },
        text = { Text(if (send) "This stops the message if it has not entered the send queue." else "This removes your local copy.") },
        confirmButton = { TextButton(onClick = { confirming = false; submit(true) }) {
            Text(if (send) "Cancel delivery" else "Delete", color = MaterialTheme.colorScheme.error)
        } },
        dismissButton = { TextButton(onClick = { confirming = false }) { Text("Keep") } }
    )
}
