package com.example.whatsAppClone.assist

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.whatsAppClone.BuildConfig
import com.example.whatsAppClone.viewmodels.Message
import com.example.whatsAppClone.workspace.whenLabel
import com.google.mlkit.nl.translate.TranslateLanguage
import kotlinx.coroutines.*
import java.util.Locale

private fun languageName(tag: String) =
    if (tag == "und") "Unknown language" else Locale.forLanguageTag(tag).getDisplayName(Locale.getDefault())

@Composable
private fun LanguageMenu(label: String, current: String, enabled: Boolean, choose: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val languages = remember { TranslateLanguage.getAllLanguages().sortedBy(::languageName) }
    Box {
        OutlinedButton(onClick = { open = true }, enabled = enabled) {
            Text("$label · ${languageName(current)}", maxLines = 1)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false },
            modifier = Modifier.heightIn(max = 300.dp)) {
            languages.forEach { tag ->
                DropdownMenuItem(text = { Text(languageName(tag)) }, onClick = { choose(tag); open = false })
            }
        }
    }
}

@Composable
private fun Excerpt(label: String, value: String) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            SelectionContainer { Text(value, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AssistSheet(
    me: String, history: List<Message>, selection: List<Message>, unread: Set<String>,
    draft: String, close: () -> Unit, insert: (String) -> Unit,
    createTask: (String, Long, String) -> Unit
) {
    val app = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val chat = remember { history.eligible() }
    val picked = remember { selection.eligible() }
    val recent = remember { picked.ifEmpty { chat }.takeLast(20) }
    val missed = remember { chat.filter { it.id in unread }.takeLast(20) }
    val valid = remember(history) { stillCurrent(recent + missed, history) }
    if (!valid) {
        AlertDialog(onDismissRequest = close, title = { Text("Conversation changed") },
            text = { Text("Reopen Chat tools to use the latest messages.") },
            confirmButton = { TextButton(onClick = close) { Text("Close") } })
        return
    }
    val single = picked.singleOrNull() ?: if (picked.isEmpty() && draft.isBlank()) chat.lastOrNull() else null
    val source = single?.message ?: if (picked.isEmpty()) draft else transcript(picked, me)
    val reference = remember { single?.timeStamp?.takeIf { it > 0 } ?: System.currentTimeMillis() }
    var cloud by remember { mutableStateOf(false) }
    var language by remember { mutableStateOf("und") }
    var target by remember { mutableStateOf("en") }
    var question by remember { mutableStateOf("") }
    var tool by remember { mutableStateOf(Tool.SUMMARY) }
    var useUnread by remember { mutableStateOf(missed.isNotEmpty() && picked.isEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var issue by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("") }
    var dates by remember { mutableStateOf(emptyList<Long>()) }
    var tasks by remember { mutableStateOf(emptyList<String>()) }
    var confirm by remember { mutableStateOf(false) }
    var replacing by remember { mutableStateOf<String?>(null) }
    var suggestions by remember { mutableStateOf<List<String>?>(null) }
    val scroll = rememberScrollState()
    val writing = tool == Tool.POLISH || tool == Tool.GRAMMAR
    val cloudInput = when {
        writing -> draft
        useUnread && tool == Tool.SUMMARY -> transcript(missed, me)
        else -> transcript(recent, me)
    }
    val instruction = if (tool == Tool.ASK) question.trim() else ""
    fun clearResult() {
        issue = ""; output = ""; tasks = emptyList(); dates = emptyList()
    }
    fun execute(remote: Boolean = false, work: suspend () -> Unit) {
        if (busy) return
        clearResult()
        busy = true
        scope.launch {
            try { withTimeout(if (remote) 40000L else 120000L) { work() } }
            catch (_: TimeoutCancellationException) { issue = "Timed out. Check your connection and retry." }
            catch (cancel: CancellationException) { throw cancel }
            catch (e: AssistIssue) { issue = e.reason }
            catch (_: Exception) {
                issue = if (remote) "Gemini unavailable. Check your connection, quota and Firebase AI setup."
                    else "Could not finish. Check the image or connect to download the language model."
            } finally { busy = false }
            delay(100)
            scroll.animateScrollTo(scroll.maxValue)
        }
    }

    val pickImage = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) execute {
            val text = DeviceAssist.scan(app, uri)
            if (text.isBlank()) throw AssistIssue("No Latin text detected. Try a clearer image.")
            output = text.take(4000)
            if (text.length > 4000) issue = "Showing the first 4,000 characters."
        }
    }
    LaunchedEffect(Unit) {
        if (source.isNotBlank()) launch {
            try {
                val detected = DeviceAssist.language(source)
                if (language == "und") {
                    language = detected
                    if (detected == "en" && target == "en") target = "hi"
                }
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { /* Manual language selection remains available. */ }
        }
        if (picked.isEmpty()) {
            suggestions = try { DeviceAssist.replies(chat, me) }
            catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { emptyList() }
        }
    }
    replacing?.let { replacement ->
        AlertDialog(onDismissRequest = { replacing = null },
            title = { Text("Replace your current draft?") },
            text = { Text("Your unsent text will be replaced. You can edit the result before sending.") },
            confirmButton = { TextButton(onClick = { insert(replacement) }) { Text("Replace draft") } },
            dismissButton = { TextButton(onClick = { replacing = null }) { Text("Keep draft") } })
    }
    fun useText(value: String) {
        if (draft.isBlank()) insert(value) else replacing = value
    }

    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("Send this text to Gemini?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Adults only. Google may use free-tier inputs and outputs to improve products, including human review. Only use non-sensitive sample text you have permission to share.")
                Excerpt(tool.label, cloudInput)
                if (instruction.isNotBlank()) Excerpt("Question", instruction)
                Text("One request. Review the response before using it. Nothing is sent to your contact automatically.")
            }
        },
        confirmButton = {
            TextButton(onClick = {
                confirm = false
                execute(remote = true) {
                    val result = CloudAssist.run(app, me, tool, cloudInput, instruction)
                    if (tool == Tool.TASKS) {
                        tasks = result
                        if (result.isEmpty()) issue = "No clear tasks found."
                    } else output = result.single()
                }
            }) { Text("Send once") }
        }, dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } })

    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Chat tools", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = close) { Text("Close") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(!cloud, { cloud = false; clearResult() }, { Text("On device") }, enabled = !busy)
                FilterChip(cloud, { cloud = true; clearResult() }, { Text("Gemini") }, enabled = !busy)
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Column(Modifier.weight(1f, fill = false).verticalScroll(scroll).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!cloud) {
                    if (picked.isEmpty()) {
                        Text("Quick replies", style = MaterialTheme.typography.titleMedium)
                        val replies = suggestions
                        if (replies == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else if (replies.isEmpty()) Text("Suggestions appear for supported incoming English messages.",
                            style = MaterialTheme.typography.bodySmall)
                        else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            replies.forEach { text ->
                                AssistChip(onClick = { useText(text) }, label = { Text(text) }, enabled = !busy)
                            }
                        }
                    }
                    OutlinedButton(onClick = { pickImage.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
                        enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Scan text from a photo") }
                    Text("Google Play services downloads the scanner on first use. Photos stay on this device.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (source.isNotBlank()) {
                        Excerpt(when {
                            picked.isNotEmpty() -> "Selection"
                            single == null -> "Your draft"
                            else -> "Latest message"
                        }, source.take(350) + if (source.length > 350) "…" else "")
                        Text("Translation", style = MaterialTheme.typography.titleMedium)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LanguageMenu("From", language, !busy) { language = it; clearResult() }
                            LanguageMenu("To", target, !busy) { target = it; clearResult() }
                        }
                        Text("First use may download models over mobile data. Text stays on this device.",
                            style = MaterialTheme.typography.bodySmall)
                        Button(onClick = { execute { output = DeviceAssist.translate(source, language, target) } },
                            enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Translate") }
                        OutlinedButton(onClick = {
                            execute {
                                dates = DeviceAssist.deadlines(source, reference)
                                if (dates.isEmpty()) issue = "No future date detected. Choose one in the task editor."
                            }
                        }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Find dates in English text") }
                        if (dates.isEmpty()) TextButton(enabled = !busy, onClick = {
                            createTask(source, 0L, single?.id.orEmpty())
                        }) { Text("Create task manually") }
                        dates.forEach { due ->
                            FilledTonalButton(onClick = { createTask(source, due, single?.id.orEmpty()) }) {
                                Text("Review task · " + due.whenLabel())
                            }
                        }
                    }
                } else if (!BuildConfig.CONNECT_CLOUD_AI) {
                    Text("Cloud tools are off", style = MaterialTheme.typography.titleMedium)
                    Text("This build keeps chat tools on your device. Summaries, writing help, task extraction and questions require Firebase AI Logic setup.")
                } else {
                    Text("Only share non-sensitive sample text. Review every answer before using it.",
                        style = MaterialTheme.typography.bodyMedium)
                    Tool.entries.forEach { option ->
                        Surface(onClick = { clearResult(); tool = option }, enabled = !busy,
                            shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
                            color = if (tool == option) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Text((if (tool == option) "✓   " else "") + option.label, Modifier.padding(14.dp))
                        }
                    }
                    if (tool == Tool.SUMMARY && picked.isEmpty() && missed.isNotEmpty()) {
                        FilterChip(useUnread, { useUnread = !useUnread; clearResult() },
                            { Text("Only messages received unread") }, enabled = !busy)
                    }
                    if (tool == Tool.ASK) OutlinedTextField(question, { question = it.take(300); clearResult() },
                        modifier = Modifier.fillMaxWidth(), enabled = !busy, label = { Text("Ask about these messages") })
                    Text(when {
                        writing -> if (draft.isBlank()) "Type a draft in chat first." else "Uses only your current draft."
                        cloudInput.isBlank() -> "No eligible messages."
                        else -> "Up to 20 " + (if (picked.isEmpty()) "recent" else "selected") + " messages · 4,000 characters max."
                    }, style = MaterialTheme.typography.bodySmall)
                    Button(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth(),
                        enabled = !busy && cloudInput.isNotBlank() && (tool != Tool.ASK || instruction.isNotBlank())) {
                        Text("Review before sharing")
                    }
                    tasks.forEach { body ->
                        Excerpt("Suggested task", body)
                        TextButton(onClick = { createTask(body, 0L, picked.singleOrNull()?.id.orEmpty()) }) {
                            Text("Review in Workspace")
                        }
                    }
                }
                if (issue.isNotEmpty()) Text(issue, color = MaterialTheme.colorScheme.error)
                if (output.isNotBlank()) {
                    Excerpt(if (cloud) "Gemini · check for mistakes" else "Result", output)
                    Button(onClick = { useText(output) }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (draft.isBlank()) "Use as draft" else "Replace draft")
                    }
                    TextButton(onClick = { createTask(output, 0L, "") }) { Text("Review as task") }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }
}
