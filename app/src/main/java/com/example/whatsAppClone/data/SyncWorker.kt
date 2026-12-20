package com.example.whatsAppClone.data

import android.content.Context
import androidx.room.withTransaction
import androidx.work.*
import com.example.whatsAppClone.viewmodels.Message
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

fun threadRef(me:String,peer:String):DatabaseReference {
    val (a,b)=listOf(me,peer).sorted()
    return FirebaseDatabase.getInstance().getReference("threads").child(a).child(b)
}

fun scheduleSync(context:Context,uid:String) {
    val work=OneTimeWorkRequestBuilder<SyncWorker>()
        .setInputData(workDataOf("owner" to uid))
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .build()
    WorkManager.getInstance(context).enqueueUniqueWork("outbox-$uid",ExistingWorkPolicy.APPEND_OR_REPLACE,work)
}

class SyncWorker(context:Context,params:WorkerParameters): CoroutineWorker(context,params) {
    override suspend fun doWork():Result {
        val uid=inputData.getString("owner") ?: return Result.failure()
        val store=MessageStore.get(applicationContext)
        val dao=store.dao()
        while(FirebaseAuth.getInstance().currentUser?.uid==uid) {
            val job=dao.next(uid) ?: break
            val ref=threadRef(uid,job.peer).child(job.id)
            try {
                val done=withTimeoutOrNull(45000L) {
                    var rejected=false
                    try {
                        when(job.kind) {
                            "send" -> {
                                val payload=mutableMapOf<String,Any>("senderUid" to uid,
                                    "message" to job.value,"timeStamp" to ServerValue.TIMESTAMP)
                                if(job.reply.isNotEmpty()) payload["replyTo"]=job.reply
                                ref.setValue(payload).await()
                            }
                            "edit" -> ref.updateChildren(mapOf("message" to job.value,"edited" to true)).await()
                            "delete" -> ref.updateChildren(mapOf("message" to "Message deleted","deleted" to true)).await()
                            "react" -> ref.child("reactions").child(uid).setValue(job.value.ifEmpty { null }).await()
                            else -> error("Unknown operation")
                        }
                    } catch(e:DatabaseException) {
                        rejected=true
                    }
                    // A retried create can be denied because an earlier attempt already committed.
                    val current=ref.get().await().getValue(Message::class.java)?.copy(id=job.id)
                    val committed=current!=null && when(job.kind) {
                        "send" -> current.senderUid==uid
                        "delete" -> current.deleted
                        "edit" -> current.edited && current.message==job.value
                        "react" -> current.reactions[uid].orEmpty()==job.value
                        else -> false
                    }
                    store.withTransaction {
                        if(current!=null) dao.save(listOf(current.cache(uid,job.peer)))
                        if(rejected && !committed) dao.fail(job.seq) else dao.finish(job.seq)
                    }
                    true
                }
                if(done==null) return Result.retry()
            } catch(e:CancellationException) { throw e }
            catch(e:Exception) {
                if(runAttemptCount<3) return Result.retry()
                dao.fail(job.seq)
            }
        }
        return Result.success()
    }
}
