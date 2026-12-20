package com.example.whatsAppClone.workspace

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.whatsAppClone.data.MessageStore
import com.example.whatsAppClone.ui.theme.LocalDisplay
import com.example.whatsAppClone.viewmodels.Message
import com.example.whatsAppClone.viewmodels.displayText
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

@Composable
fun WorkspaceScreen(uid: String, openChat: (String) -> Unit) {
    val context = LocalContext.current
    val dao = remember { MessageStore.get(context).workspace() }
    val records by remember(uid) { dao.observe(uid) }.collectAsState(initial = emptyList())
    var kind by rememberSaveable(uid) { mutableStateOf(Kind.TASK) }
    var editor by rememberSaveable(uid, stateSaver = draftSaver) { mutableStateOf<WorkspaceItem?>(null) }
    var source by remember { mutableStateOf<WorkspaceItem?>(null) }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(15000)
        }
    }
    val counts = totals(records, now)
    val rows = remember(records, kind, filter, now) {
        val match = records.filter { it.kind == kind }
        when (kind) {
            Kind.NOTE -> match
            Kind.SEND -> match.sortedBy { it.due }
            Kind.TASK -> match.filter { task ->
                when (filter) {
                    1 -> !task.done && !task.overdue(now)
                    2 -> task.done
                    3 -> task.overdue(now)
                    else -> true
                }
            }.sortedWith(compareBy<WorkspaceItem> { it.done }
                .thenBy { if (it.due > 0) it.due else Long.MAX_VALUE }.thenByDescending { it.priority })
        }
    }
    val list = rememberLazyListState()
    LaunchedEffect(kind, filter) { list.scrollToItem(0) }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(16.dp, 6.dp, 16.dp, 104.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item("summary") {
                Summary(counts, if (kind == Kind.TASK) filter else -1) {
                    kind = Kind.TASK
                    filter = if (filter == it && filter != 0) 0 else it
                }
            }
            item("sections") {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(Kind.TASK to "Tasks", Kind.NOTE to "Notes", Kind.SEND to "Scheduled").forEach { (type, name) ->
                        FilterChip(kind == type, { kind = type; filter = 0 }, { Text(name) })
                    }
                }
            }
            if (rows.isEmpty()) item("empty") {
                Column(Modifier.fillMaxWidth().padding(vertical = 30.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(when (kind) {
                        Kind.TASK -> Icons.Default.Checklist
                        Kind.NOTE -> Icons.Default.EditNote
                        Kind.SEND -> Icons.Default.Schedule
                    }, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(12.dp))
                    Text(when {
                        kind == Kind.NOTE -> "Capture a thought"
                        kind == Kind.SEND -> "No scheduled messages"
                        filter != 0 -> "No tasks in this view"
                        else -> "Turn a chat into a task"
                    }, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(when {
                        kind == Kind.NOTE -> "Notes stay on this phone, under your account."
                        kind == Kind.SEND -> "Type in a chat and hold Send to choose a delivery time."
                        filter != 0 -> "Tap Tasks to show everything."
                        else -> "Long-press a message and choose Create task, or add one here."
                    }, style = MaterialTheme.typography.bodyMedium,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(rows, key = { it.id }) { item ->
                WorkspaceRow(item, now, edit = { editor = item }, toggle = {
                    // Reopening a task never schedules an expired reminder.
                    val next = item.copy(done = !item.done)
                    persist(context, if ((next.trigger() ?: Long.MAX_VALUE) <= now) next.copy(lead = -1) else next) { error ->
                        if (error != null) scope.launch { snackbar.showSnackbar(error) }
                    }
                })
            }
        }
        if (kind != Kind.SEND) ExtendedFloatingActionButton(
            onClick = { editor = WorkspaceItem(uid, kind) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            icon = { Icon(Icons.Default.Add, null) },
            text = { Text(if (kind == Kind.NOTE) "New note" else "New task") }
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
    editor?.let { item ->
        WorkspaceEditor(item, dismiss = { editor = null }, saved = {
            filter = 0
            editor = null
            scope.launch { list.scrollToItem(0) }
        }, openSource = { source = it })
    }
    source?.let { item ->
        val text by produceState("Loading…", item.id) {
            val raw = dao.source(uid, item.peer, item.sourceId)
            value = raw?.let { Json.decodeFromString<Message>(it).displayText(uid) }
                ?: "This message is hidden or unavailable on this device."
        }
        AlertDialog(onDismissRequest = { source = null },
            title = { Text(item.contact.ifBlank { "Source conversation" }) },
            text = { Text(text, Modifier.verticalScroll(rememberScrollState())) },
            dismissButton = { TextButton(onClick = { source = null }) { Text("Close") } },
            confirmButton = { TextButton(onClick = { source = null; openChat(item.peer) }) { Text("Open chat") } })
    }
}

@Composable
private fun Summary(counts: Totals, filter: Int, select: (Int) -> Unit) {
    val progress by animateFloatAsState(counts.progress, label = "Task progress")
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(24.dp), color = colors.primaryContainer) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(progress = { progress }, modifier = Modifier.size(68.dp),
                        color = colors.onPrimaryContainer, trackColor = colors.onPrimaryContainer.copy(alpha = 0.14f),
                        strokeWidth = 5.dp)
                    Text("${(counts.progress * 100).toInt()}%", style = MaterialTheme.typography.titleMedium)
                }
                Column(Modifier.padding(start = 18.dp)) {
                    Text("Task progress", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text("${counts.completed} of ${counts.total} completed", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Pending" to counts.pending, "Done" to counts.completed, "Overdue" to counts.overdue)
                    .forEachIndexed { index, (name, value) ->
                        Surface(onClick = { select(index + 1) }, modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            color = if (filter == index + 1) colors.surface else colors.surface.copy(alpha = 0.4f),
                            contentColor = colors.onSurface) {
                            Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(value.toString(), style = MaterialTheme.typography.titleMedium,
                                    color = if (index == 2 && value > 0) colors.error else colors.onSurface)
                                Text(name, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
            }
        }
    }
}

@Composable
private fun WorkspaceRow(item: WorkspaceItem, now: Long, edit: () -> Unit, toggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val task = item.kind == Kind.TASK
    val send = item.kind == Kind.SEND
    Surface(onClick = edit, shape = RoundedCornerShape(18.dp), color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f))) {
        Row(Modifier.fillMaxWidth().animateContentSize().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (task) Checkbox(checked = item.done, onCheckedChange = { toggle() })
            else Icon(if (send) Icons.Default.Schedule else Icons.Default.EditNote,
                null, Modifier.padding(horizontal = 10.dp), tint = colors.primary)
            Column(Modifier.weight(1f).padding(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val header = when {
                    send -> "To " + item.contact.ifBlank { "Contact" }
                    task -> priorities[item.priority] + " priority" +
                        if (item.contact.isBlank()) "" else "  ·  " + item.contact
                    else -> item.updated.whenLabel()
                }
                Text(header, style = MaterialTheme.typography.labelMedium, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, color = colors.primary)
                Text(if (send && !LocalDisplay.current.previews) "Message preview hidden" else item.body,
                    maxLines = if (item.kind == Kind.NOTE) 4 else 2, overflow = TextOverflow.Ellipsis,
                    textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None,
                    style = MaterialTheme.typography.bodyLarge)
                if (item.due > 0) {
                    val prefix = when {
                        item.overdue(now) -> "Overdue · "
                        send && item.due <= now -> "Waiting to send · "
                        else -> ""
                    }
                    Text(prefix + item.due.whenLabel(), style = MaterialTheme.typography.bodySmall,
                        color = if (item.overdue(now)) colors.error else colors.onSurfaceVariant)
                }
            }
            if (task && item.trigger() != null) Icon(Icons.Default.NotificationsNone, "Reminder on",
                Modifier.size(18.dp), tint = colors.primary)
            Icon(Icons.Default.ChevronRight, "Edit", tint = colors.onSurfaceVariant)
        }
    }
}
