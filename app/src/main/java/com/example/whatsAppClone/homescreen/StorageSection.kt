package com.example.whatsAppClone.homescreen

import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.os.storage.StorageManager
import android.provider.Settings
import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateRemoteModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

private data class Usage(val app: Long, val data: Long, val cache: Long)

private fun readUsage(context: Context): Usage? = runCatching {
    val volume = context.getSystemService(StorageManager::class.java).getUuidForPath(context.dataDir)
    val stats = context.getSystemService(StorageStatsManager::class.java)
        .queryStatsForPackage(volume, context.packageName, Process.myUserHandle())
    // Android counts cached bytes inside dataBytes.
    Usage(stats.appBytes, (stats.dataBytes - stats.cacheBytes).coerceAtLeast(0), stats.cacheBytes)
}.getOrNull()

private fun TranslateRemoteModel.label(): String =
    Locale.forLanguageTag(language).getDisplayLanguage(Locale.getDefault()).ifBlank { language }

@Composable
internal fun StorageSection() {
    val context = LocalContext.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Storage", style = MaterialTheme.typography.titleMedium)
            Text("Check space on this device and manage offline translations.",
                style = MaterialTheme.typography.bodyMedium)
            if (expanded) StorageDetails(context)
            OutlinedButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                Text(if (expanded) "Hide details" else "Manage storage")
            }
        }
    }
}

@Composable
private fun StorageDetails(context: Context) {
    var usage by remember { mutableStateOf<Usage?>(null) }
    var models by remember { mutableStateOf<List<TranslateRemoteModel>?>(null) }
    var selected by remember { mutableStateOf<TranslateRemoteModel?>(null) }
    var removing by remember { mutableStateOf<TranslateRemoteModel?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(true) }
    var notice by remember { mutableStateOf("") }

    LaunchedEffect(refresh) {
        busy = true
        val target = removing
        notice = ""
        try {
            if (target != null) {
                val removed = withTimeoutOrNull(30000L) {
                    RemoteModelManager.getInstance().deleteDownloadedModel(target).await()
                    true
                }
                notice = if (removed == true) "Removed ${target.label()}." else "Removal pending. Refresh to check."
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            notice = "Could not remove the language. Try again."
        } finally {
            removing = null
        }
        usage = withContext(Dispatchers.IO) { readUsage(context) }
        models = try {
            withTimeoutOrNull(15000L) {
                RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel::class.java)
                    .await().sortedBy { it.label() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) { null }
        busy = false
    }

    HorizontalDivider()
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    val snapshot = usage
    if (snapshot != null) {
        listOf("App" to snapshot.app, "Data" to snapshot.data, "Cache" to snapshot.cache).forEach { (name, bytes) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(name)
                Text(Formatter.formatFileSize(context, bytes), color = MaterialTheme.colorScheme.primary)
            }
        }
    } else if (!busy) Text("See Android settings for storage totals.")
    Text("To free temporary space, choose Storage → Clear cache in Android. Avoid Clear data to keep local chats and drafts.",
        style = MaterialTheme.typography.bodySmall)
    TextButton(onClick = {
        try {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)))
        } catch (_: Exception) { notice = "Open Android Settings → Apps → Connect." }
    }) { Text("Open Android app settings") }
    HorizontalDivider()
    Text("Translation languages", style = MaterialTheme.typography.titleSmall)
    if (!busy) {
        val installed = models
        when {
            installed == null -> Text("Could not load languages. Try refreshing.")
            installed.isEmpty() -> Text("No translation languages downloaded.")
            else -> installed.forEach { model ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(model.label(), modifier = Modifier.weight(1f))
                    TextButton(onClick = { selected = model }) { Text("Remove") }
                }
            }
        }
    }
    if (notice.isNotEmpty()) Text(notice, style = MaterialTheme.typography.bodyMedium)
    TextButton(enabled = !busy, onClick = { refresh++ }) { Text("Refresh usage") }

    selected?.let { model ->
        AlertDialog(onDismissRequest = { selected = null },
            title = { Text("Remove ${model.label()}?") },
            text = { Text("This affects all Connect accounts on this device. Your messages stay intact. Translating with this language again will download it and may use mobile data.") },
            confirmButton = {
                TextButton(onClick = {
                    selected = null
                    busy = true
                    removing = model
                    refresh++
                }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { selected = null }) { Text("Cancel") } })
    }
}
