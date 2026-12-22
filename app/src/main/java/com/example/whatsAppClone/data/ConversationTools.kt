package com.example.whatsAppClone.data

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(primaryKeys = ["owner", "peer"])
data class PinnedChat(val owner: String, val peer: String)

val CHAT_TOOLS_MIGRATION = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS PinnedChat (owner TEXT NOT NULL, peer TEXT NOT NULL, PRIMARY KEY(owner, peer))")
    }
}

@Dao
interface ConversationTools {
    @Query("SELECT peer FROM PinnedChat WHERE owner=:owner")
    fun pins(owner: String): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun pin(chat: PinnedChat)

    @Delete suspend fun unpin(chat: PinnedChat)

    // Limit memory on long conversations. Never return text behind a pending edit or deletion.
    @Query("""SELECT c.* FROM Cached c
        WHERE c.owner=:owner AND c.peer=:peer AND c.stamp>=:start AND c.stamp<:end
        AND NOT EXISTS (SELECT 1 FROM Flag f WHERE f.owner=:owner AND f.peer=:peer AND f.id=c.id AND f.hidden=1)
        AND NOT EXISTS (SELECT 1 FROM Pending p WHERE p.owner=:owner AND p.peer=:peer AND p.id=c.id AND p.kind IN ('delete','edit'))
        ORDER BY c.stamp DESC, c.id DESC LIMIT 100 OFFSET :skip""")
    suspend fun page(owner: String, peer: String, start: Long, end: Long, skip: Int): List<Cached>
}
