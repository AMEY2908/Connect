package com.example.whatsAppClone.workspace

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import java.util.UUID

enum class Kind { TASK, NOTE, SEND }

@kotlinx.serialization.Serializable
@Entity
data class WorkspaceItem(
    val owner: String,
    val kind: Kind,
    val body: String = "",
    val peer: String = "",
    val contact: String = "",
    val sourceId: String = "",
    val due: Long = 0,
    val lead: Int = -1, // Minutes before the deadline. Negative means off.
    val priority: Int = 1,
    val done: Boolean = false,
    val updated: Long = System.currentTimeMillis(),
    val revision: Int = 0,
    @PrimaryKey val id: String = UUID.randomUUID().toString()
) {
    fun trigger(): Long? = when {
        done || due <= 0 -> null
        kind == Kind.SEND -> due
        kind == Kind.TASK && lead >= 0 -> due - lead * 60000L
        else -> null
    }

    fun overdue(now: Long) = kind == Kind.TASK && !done && due in 1L until now
}

data class Totals(val pending: Int, val completed: Int, val overdue: Int) {
    val total get() = pending + completed + overdue
    val progress get() = if (total == 0) 0f else completed.toFloat() / total
}

fun totals(items: List<WorkspaceItem>, now: Long): Totals {
    val tasks = items.filter { it.kind == Kind.TASK }
    val late = tasks.count { it.overdue(now) }
    val complete = tasks.count { it.done }
    return Totals(tasks.size - late - complete, complete, late)
}

val WORKSPACE_MIGRATION = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS WorkspaceItem (
            owner TEXT NOT NULL, kind TEXT NOT NULL, body TEXT NOT NULL,
            peer TEXT NOT NULL, contact TEXT NOT NULL, sourceId TEXT NOT NULL,
            due INTEGER NOT NULL, lead INTEGER NOT NULL, priority INTEGER NOT NULL,
            done INTEGER NOT NULL, updated INTEGER NOT NULL, revision INTEGER NOT NULL,
            id TEXT NOT NULL PRIMARY KEY)""")
    }
}

@Dao
interface WorkspaceDao {
    @Query("""SELECT body FROM Cached WHERE owner=:uid AND peer=:peer AND id=:id
        AND NOT EXISTS(SELECT 1 FROM Flag WHERE owner=:uid AND peer=:peer AND id=:id AND hidden=1)""")
    suspend fun source(uid: String, peer: String, id: String): String?

    @Query("SELECT * FROM WorkspaceItem WHERE owner=:uid ORDER BY updated DESC")
    fun observe(uid: String): Flow<List<WorkspaceItem>>

    @Query("SELECT * FROM WorkspaceItem WHERE owner=:uid AND done=0 AND due>0 AND (kind='SEND' OR lead>=0)")
    suspend fun alarms(uid: String): List<WorkspaceItem>

    @Query("SELECT * FROM WorkspaceItem WHERE owner=:uid AND id=:id")
    suspend fun find(uid: String, id: String): WorkspaceItem?

    @Insert suspend fun insert(item: WorkspaceItem)
    @Update suspend fun update(item: WorkspaceItem)
    @Delete suspend fun remove(item: WorkspaceItem)
}
