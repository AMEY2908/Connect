package com.example.whatsAppClone.assist

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.example.whatsAppClone.workspace.whenLabel
import kotlinx.coroutines.*

@Composable
internal fun TaskDates(text: String, enabled: Boolean, select: (Long) -> Unit) {
    var working by remember(text) { mutableStateOf(false) }
    var message by remember(text) { mutableStateOf("") }
    var options by remember(text) { mutableStateOf(emptyList<Long>()) }
    if (working) LaunchedEffect(text) {
        try {
            options = withTimeoutOrNull(120000L) { DeviceAssist.deadlines(text, System.currentTimeMillis()) }
                ?: emptyList()
            if (options.isEmpty()) message = "No future date found. Set the deadline manually."
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { message = "Check the model download or choose a deadline manually." }
        finally { working = false }
    }
    Column {
        TextButton(enabled = enabled && !working && text.isNotBlank(),
            onClick = { message = ""; working = true }) {
            Text(if (working) "Checking dates…" else "Suggest dates from task text")
        }
        if (options.isEmpty()) Text(message.ifBlank { "English · First use downloads a model. Relative dates use today." },
            style = MaterialTheme.typography.bodySmall)
        options.forEach { date ->
            AssistChip(onClick = { select(date) }, label = { Text(date.whenLabel()) }, enabled = enabled)
        }
    }
}
