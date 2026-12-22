package com.example.whatsAppClone.assist

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.whatsAppClone.data.MessageStore
import com.example.whatsAppClone.viewmodels.Message
import kotlinx.coroutines.*
import java.time.*
import java.time.format.DateTimeFormatter

@Composable
internal fun MessageSearch(owner: String, peer: String, name: String, dismiss: () -> Unit, reply: (Message) -> Unit) {
    val context = LocalContext.current
    val tools = MessageStore.get(context).tools()
    var query by remember { mutableStateOf("") }
    var day by remember { mutableStateOf<LocalDate?>(null) }
    var found by remember { mutableStateOf<List<Message>>(emptyList()) }
    var waiting by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf(false) }
    val zone = ZoneId.systemDefault()
    val format = remember { DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm") }
    LaunchedEffect(query, day) {
        found = emptyList()
        failure = false
        waiting = true
        try {
            delay(280)
            val start = day?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: 0L
            val end = day?.plusDays(1)?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: Long.MAX_VALUE
            val term = query.trim()
            found = withContext(Dispatchers.Default) {
                val result = mutableListOf<Message>()
                var offset = 0
                do {
                    ensureActive()
                    val rows = tools.page(owner, peer, start, end, offset)
                    for (row in rows) {
                        val item = row.decode()
                        if (!item.deleted && item.message.contains(term, true)) result.add(item)
                        if (result.size == 50) break
                    }
                    offset += rows.size
                } while (rows.size == 100 && result.size < 50)
                result.distinctBy { it.id }
            }
        } catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { failure = true }
        finally { waiting = false }
    }
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth().padding(12.dp).imePadding().fillMaxHeight(.9f),
            shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(18.dp)) {
                Row {
                    Text("Search · $name", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1)
                    TextButton(onClick = dismiss) { Text("Close") }
                }
                OutlinedTextField(query, { query = it.take(100) }, Modifier.fillMaxWidth(),
                    singleLine = true, label = { Text("Keyword or phrase") })
                Row {
                    TextButton(onClick = {
                        val initial = day ?: LocalDate.now()
                        DatePickerDialog(context, { _, y, m, d -> day = LocalDate.of(y, m + 1, d) },
                            initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
                    }) { Text(day?.toString() ?: "Choose date") }
                    if (day != null) TextButton(onClick = { day = null }) { Text("All dates") }
                }
                if (waiting) LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(when {
                    failure -> "Could not search. Try again."
                    waiting -> "Searching…"
                    found.isEmpty() -> "No matches on this device"
                    else -> "Saved on this device · latest 50 matches"
                }, style = MaterialTheme.typography.labelMedium)
                LazyColumn(Modifier.weight(1f)) {
                    items(found, key = { it.id }) { item ->
                        Column(Modifier.padding(vertical = 10.dp)) {
                            Text((if (item.senderUid == owner) "You" else name) + " · " +
                                format.format(Instant.ofEpochMilli(item.timeStamp).atZone(zone)),
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Text(item.message)
                            TextButton(onClick = { reply(item) }) { Text("Reply") }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
