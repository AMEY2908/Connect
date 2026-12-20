package com.example.whatsAppClone.workspace

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.room.withTransaction
import androidx.work.*
import com.example.whatsAppClone.MainActivity
import com.example.whatsAppClone.R
import com.example.whatsAppClone.data.MessageStore
import com.example.whatsAppClone.data.Pending
import com.example.whatsAppClone.data.scheduleSync
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.*
import java.util.concurrent.TimeUnit

private const val CHANNEL = "connect_deadlines"
private val mutations = CoroutineScope(SupervisorJob() + Dispatchers.IO)

private fun WorkspaceItem.workName() = "planner-$id-$revision"
private fun Context.notifier() = getSystemService(NotificationManager::class.java)
fun Context.canRemind(): Boolean {
    if (Build.VERSION.SDK_INT >= 33 &&
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
    return notifier().areNotificationsEnabled() &&
        notifier().getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
}

private fun enqueue(context: Context, item: WorkspaceItem) {
    val at = item.trigger() ?: return
    val request = OneTimeWorkRequestBuilder<WorkspaceWorker>()
        .setInitialDelay((at - System.currentTimeMillis()).coerceAtLeast(0), TimeUnit.MILLISECONDS)
        .setInputData(workDataOf("uid" to item.owner, "id" to item.id, "revision" to item.revision))
    if (item.kind == Kind.SEND) {
        request.setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
    }
    WorkManager.getInstance(context).enqueueUniqueWork(item.workName(), ExistingWorkPolicy.KEEP, request.build())
}

fun restoreWorkspace(context: Context, uid: String) {
    mutations.launch {
        try {
            MessageStore.get(context).workspace().alarms(uid).forEach { enqueue(context, it) }
        } catch (e: Exception) {
            Log.e("Connect", "Unable to restore pending work", e)
        }
    }
}

// The same transaction lock guards edits, cancellation and handoff to the chat queue.
// A stale editor or delayed worker cannot recreate a dispatched message.
fun persist(context: Context, draft: WorkspaceItem, delete: Boolean = false, result: (String?) -> Unit) {
    val app = context.applicationContext
    mutations.launch {
        var saved = false
        val error = try {
            val db = MessageStore.get(app)
            val dao = db.workspace()
            val next = draft.copy(revision = draft.revision + 1, updated = System.currentTimeMillis())
            db.withTransaction {
                check(draft.owner == FirebaseAuth.getInstance().currentUser?.uid) { "Sign in again to make changes." }
                val current = dao.find(draft.owner, draft.id)
                check(current?.revision == draft.revision || (draft.revision == 0 && current == null && !delete)) {
                    "This item changed or was already queued. Close and reopen it."
                }
                when {
                    delete -> dao.remove(draft)
                    current == null -> dao.insert(next)
                    else -> dao.update(next)
                }
            }
            saved = true
            if (draft.revision > 0) {
                WorkManager.getInstance(app).cancelUniqueWork(draft.workName())
                app.notifier().cancel(draft.id, 1)
            }
            if (!delete) enqueue(app, next)
            null
        } catch (e: Exception) {
            if (saved) "Saved locally. Reopen Connect to refresh background jobs."
            else e.message ?: "Could not save changes."
        }
        withContext(Dispatchers.Main) { result(error) }
    }
}

class WorkspaceWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val uid = inputData.getString("uid") ?: return Result.failure()
        val id = inputData.getString("id") ?: return Result.failure()
        val revision = inputData.getInt("revision", -1)
        val app = applicationContext
        val db = MessageStore.get(app)
        val dao = db.workspace()
        return try {
            var early = false
            var dispatch = false
            db.withTransaction {
                if (FirebaseAuth.getInstance().currentUser?.uid != uid) return@withTransaction
                val item = dao.find(uid, id) ?: run {
                    // Recover a process stop after commit but before scheduling sync.
                    dispatch = db.dao().next(uid) != null
                    return@withTransaction
                }
                if (item.revision != revision) return@withTransaction
                val at = item.trigger() ?: return@withTransaction
                if (at > System.currentTimeMillis()) {
                    early = true
                    return@withTransaction
                }
                if (item.kind == Kind.SEND) {
                    db.dao().enqueue(listOf(Pending(uid, item.peer, "scheduled-$id", "send", item.body, item.sourceId)))
                    dao.remove(item)
                    dispatch = true
                } else {
                    if (app.canRemind()) notifyTask(item)
                    dao.update(item.copy(lead = -1, revision = revision + 1))
                }
            }
            if (dispatch) scheduleSync(app, uid)
            if (early) Result.retry() else Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (runAttemptCount < 5) Result.retry() else Result.failure()
        }
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun notifyTask(item: WorkspaceItem) {
        val app = applicationContext
        app.notifier().createNotificationChannel(NotificationChannel(CHANNEL, "Task reminders",
            NotificationManager.IMPORTANCE_DEFAULT))
        val launch = Intent(app, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("openWorkspace", true)
        }
        val tap = PendingIntent.getActivity(app, 0, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = Notification.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_task_reminder)
            .setContentTitle("Connect · Task reminder")
            .setContentText("Open Workspace to review your task.")
            .setContentIntent(tap).setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE).build()
        app.notifier().notify(item.id, 1, notification)
    }
}
