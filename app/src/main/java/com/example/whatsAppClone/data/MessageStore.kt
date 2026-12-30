package com.example.whatsAppClone.data

import android.content.Context
import com.example.whatsAppClone.workspace.*
import androidx.room.*
import com.example.whatsAppClone.viewmodels.Message
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Entity(primaryKeys = ["owner", "peer", "id"], indices = [Index("owner","peer","stamp")])
data class Cached(val owner:String, val peer:String, val id:String, val stamp:Long, val body:String) {
    fun decode() = Json.decodeFromString<Message>(body)
}

fun Message.cache(owner:String, peer:String) = Cached(owner,peer,id,timeStamp,Json.encodeToString(this))

@Entity(primaryKeys = ["owner","peer","id"])
data class Flag(val owner:String, val peer:String, val id:String, val hidden:Boolean, val starred:Boolean)

@Entity(primaryKeys = ["owner","peer"])
data class Contact(
    val owner:String, val peer:String, val name:String,
    @ColumnInfo(defaultValue="") val status:String = "",
    @ColumnInfo(defaultValue="") val photo:String = ""
)

val CONTACT_MIGRATION = object : androidx.room.migration.Migration(3, 4) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Contact ADD COLUMN status TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE Contact ADD COLUMN photo TEXT NOT NULL DEFAULT ''")
    }
}

@Entity
data class Pending(
    val owner:String, val peer:String, val id:String, val kind:String, val value:String = "",
    val reply:String = "", val stamp:Long = System.currentTimeMillis(),
    val failed:Boolean = false, @PrimaryKey(autoGenerate=true) val seq:Long = 0
)

@Dao
interface ChatDao {
    @Query("""SELECT c.* FROM Cached c INNER JOIN Flag f
        ON c.owner=f.owner AND c.peer=f.peer AND c.id=f.id
        WHERE c.owner=:owner AND f.starred=1 AND f.hidden=0 ORDER BY c.stamp DESC, c.id DESC""")
    fun savedMessages(owner:String):Flow<List<Cached>>

    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun save(rows:List<Cached>)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun contacts(rows:List<Contact>)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun flags(rows:List<Flag>)
    @Insert suspend fun enqueue(rows:List<Pending>)
    @Query("SELECT * FROM Contact WHERE owner=:uid") suspend fun contacts(uid:String):List<Contact>
    @Query("SELECT * FROM Cached WHERE owner=:uid AND peer=:peer AND id NOT IN (SELECT id FROM Flag WHERE owner=:uid AND peer=:peer AND hidden=1) ORDER BY stamp DESC,id DESC LIMIT :size")
    fun recent(uid:String,peer:String,size:Int):Flow<List<Cached>>
    @Query("SELECT * FROM Flag WHERE owner=:uid AND peer=:peer") fun flags(uid:String,peer:String):Flow<List<Flag>>
    @Query("SELECT * FROM Pending WHERE owner=:uid AND peer=:peer ORDER BY seq")
    fun pending(uid:String,peer:String):Flow<List<Pending>>
    @Query("SELECT * FROM Pending WHERE owner=:uid AND failed=0 ORDER BY seq LIMIT 1")
    suspend fun next(uid:String):Pending?
    @Query("DELETE FROM Pending WHERE seq=:seq") suspend fun finish(seq:Long)
    @Query("UPDATE Pending SET failed=1 WHERE seq=:seq") suspend fun fail(seq:Long)
    @Query("UPDATE Pending SET failed=0 WHERE owner=:uid AND peer=:peer AND id=:id")
    suspend fun retry(uid:String,peer:String,id:String)
    @Query("DELETE FROM Pending WHERE owner=:uid AND peer=:peer AND id=:id AND failed=1")
    suspend fun discard(uid:String,peer:String,id:String)
}

@Database(entities=[Cached::class,Flag::class,Contact::class,Pending::class,WorkspaceItem::class,PinnedChat::class],version=4,exportSchema=false)
abstract class MessageStore : RoomDatabase() {
    abstract fun dao():ChatDao
    abstract fun workspace(): WorkspaceDao
    abstract fun tools(): ConversationTools
    companion object {
        @Volatile private var instance:MessageStore? = null
        fun get(context:Context) = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext,MessageStore::class.java,"connect.db")
                .addMigrations(WORKSPACE_MIGRATION, CHAT_TOOLS_MIGRATION, CONTACT_MIGRATION).build().also { instance=it }
        }
    }
}

// Overlay unacknowledged operations by stable Firebase key, including local Firebase echoes.
fun mergeMessages(rows:List<Message>, flags:List<Flag>, jobs:List<Pending>):List<Message> {
    val byId=rows.associateBy { it.id }.toMutableMap()
    val settings=flags.associateBy { it.id }
    for (job in jobs) {
        val old=byId[job.id] ?: if(job.kind=="send")
            Message(job.owner,job.value,job.stamp,id=job.id,replyTo=job.reply) else continue
        val updated=when(job.kind) {
            "edit" -> old.copy(message=job.value,edited=true)
            "delete" -> old.copy(message="Message deleted",deleted=true)
            "react" -> old.copy(reactions=if(job.value.isEmpty()) old.reactions-job.owner
                else old.reactions+(job.owner to job.value))
            else -> old
        }
        byId[job.id]=updated.copy(status=if(job.failed || old.status=="Failed") "Failed" else "Queued")
    }
    return byId.values.filter { settings[it.id]?.hidden != true }.map {
        if(it.deleted) it.copy(message="Message deleted",replyTo="",reactions=emptyMap(),edited=false)
        else it.copy(starred=settings[it.id]?.starred==true)
    }.sortedWith(compareBy<Message>{it.timeStamp}.thenBy{it.id})
}
