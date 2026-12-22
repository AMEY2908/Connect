package com.example.whatsAppClone.data

import com.example.whatsAppClone.homescreen.ChatList
import com.example.whatsAppClone.viewmodels.Message
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import javax.inject.Inject

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class ChatRepository @Inject constructor(@ApplicationContext private val context: Context) {
    private val dao=MessageStore.get(context).dao()
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private val db = FirebaseDatabase.getInstance()
    private val auth = FirebaseAuth.getInstance()

    fun observeUsers(me: String, result: (List<ChatList>) -> Unit, error: (String) -> Unit): () -> Unit {
        val ref = db.getReference("users")
        var live=false
        val initial=scope.launch {
            val saved=dao.contacts(me)
            if(!live && saved.isNotEmpty() && auth.currentUser?.uid==me)
                result(saved.map { ChatList(name=it.name,userId=it.peer) })
        }
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                live=true
                val contacts=snapshot.children.filter { it.key != me }.mapNotNull { child ->
                    child.getValue(ChatList::class.java)?.copy(userId = child.key)
                }.sortedBy { it.name.orEmpty().lowercase() }
                result(contacts)
                scope.launch { dao.contacts(contacts.map { Contact(me,it.userId!!,it.name.orEmpty()) }) }
            }
            override fun onCancelled(e: DatabaseError) { error(e.message) }
        }
        ref.addValueEventListener(listener)
        return { initial.cancel(); ref.removeEventListener(listener) }
    }

    private fun thread(me:String,peer:String)=threadRef(me,peer)

    fun applyAction(me:String,peer:String,kind:String,items:List<Message>,value:String,
                    reply:String,done:(String?)->Unit) {
        scope.launch {
            try {
                require(me.isNotBlank() && me==auth.currentUser?.uid && peer.isNotBlank() && peer!=me)
                if(kind=="send" || kind=="edit") require(value.isNotBlank() && value.length<=4000)
                if(kind=="edit" || kind=="delete") require(items.all { it.senderUid==me && !it.deleted })
                when(kind) {
                    "star","unstar","hide" -> dao.flags(items.map {
                        Flag(me,peer,it.id,kind=="hide",kind=="star")
                    })
                    "retry" -> dao.retry(me,peer,items.single().id)
                    "discard" -> dao.discard(me,peer,items.single().id)
                    "send" -> dao.enqueue(listOf(Pending(me,peer,thread(me,peer).push().key!!,kind,value.trim(),reply)))
                    "edit","delete","react" -> dao.enqueue(items.map { Pending(me,peer,it.id,kind,value.trim()) })
                    else -> error("Invalid action")
                }
                if(kind in listOf("send","retry","edit","delete","react")) scheduleSync(context,me)
                done(null)
            } catch(e:Exception) { done(e.localizedMessage ?: "Could not save change") }
        }
    }

    fun observeMessages(me:String,peer:String,result:(List<Message>)->Unit,error:(String)->Unit,
                        size:Int=100,stars:Boolean=false,onPage:(Boolean)->Unit={}):()->Unit {
        if(me.isBlank() || peer.isBlank() || me==peer || auth.currentUser?.uid!=me) {
            error("Invalid account or conversation"); return {}
        }
        val job=scope.launch {
            combine(dao.recent(me,peer,if(stars) -1 else size),dao.flags(me,peer),dao.pending(me,peer)) {
                rows,flags,jobs -> mergeMessages(rows.map { it.decode() },flags,jobs)
            }.flowOn(Dispatchers.Default).distinctUntilChanged().collect { if(auth.currentUser?.uid==me) result(it) }
        }
        var previous:Job?=null
        var lastPage = emptyMap<String, Cached>()
        val query=thread(me,peer).orderByChild("timeStamp").limitToLast(size)
        val listener=object:ValueEventListener {
            override fun onDataChange(snapshot:DataSnapshot) {
                onPage(snapshot.childrenCount>=size.toLong())
                val prior=previous
                previous=scope.launch(Dispatchers.Default) {
                    prior?.join()
                    val rows=snapshot.children.mapNotNull { child ->
                        child.getValue(Message::class.java)?.copy(id=child.key!!)?.cache(me,peer)
                    }
                    val changed = rows.filter { lastPage[it.id] != it }
                    if (changed.isNotEmpty()) dao.save(changed)
                    lastPage = rows.associateBy { it.id }
                }
            }
            override fun onCancelled(e:DatabaseError) { error(e.message) }
        }
        query.addValueEventListener(listener)
        return { job.cancel(); query.removeEventListener(listener) }
    }

    // Every preview reflects real messages; no fabricated demo conversations.
    // Optimised for small personal directories; a production-scale app should maintain
    // a per-user inbox index instead of keeping one listener per registered user.
    fun observePreviews(
        me: String,
        users: List<ChatList>,
        result: (List<ConversationPreview>) -> Unit,
        error: (String) -> Unit
    ): () -> Unit {
        if (auth.currentUser?.uid != me) return {}
        val history = mutableMapOf<String, List<Message>>()
        val stops = mutableListOf<() -> Unit>()
        fun publish() {
            result(users.map { user ->
                val messages = history[user.userId].orEmpty()
                ConversationPreview(
                    user = user,
                    lastMessage = messages.lastOrNull(),
                    unreadCount = messages.count { !it.deleted && it.senderUid != me && it.readAt == 0L }
                )
            }.sortedWith(compareByDescending<ConversationPreview> { it.lastMessage?.timeStamp ?: 0L }
                .thenBy { it.user.name.orEmpty().lowercase() }))
        }
        publish()
        users.forEach { user ->
            val peer = user.userId ?: return@forEach
            stops.add(observeMessages(me, peer, { messages ->
                history[peer] = messages
                markDelivered(me, peer, messages)
                publish()
            }, error))
        }
        return { stops.forEach { it() } }
    }

    // Delivery means a recipient client observed the message. Reading requires the
    // recipient to have the conversation open in the foreground.
    fun markDelivered(me: String, peer: String, messages: List<Message>) {
        if (auth.currentUser?.uid != me || me == peer) return
        messages.filter { it.id.isNotBlank() && it.senderUid == peer && it.deliveredAt == 0L }
            .forEach { thread(me, peer).child(it.id).child("deliveredAt").setValue(ServerValue.TIMESTAMP) }
    }

    fun markRead(me: String, peer: String, messages: List<Message>) {
        if (auth.currentUser?.uid != me || me == peer) return
        messages.filter { it.id.isNotBlank() && it.senderUid == peer }.forEach { message ->
            val messageRef = thread(me, peer).child(message.id)
            if (message.deliveredAt == 0L) messageRef.child("deliveredAt").setValue(ServerValue.TIMESTAMP)
            if (message.readAt == 0L) messageRef.child("readAt").setValue(ServerValue.TIMESTAMP)
        }
    }

    fun setTyping(me: String, peer: String, typing: Boolean) {
        if (me.isBlank() || peer.isBlank() || me == peer || auth.currentUser?.uid != me) return
        val ref = db.getReference("typingUid").child(me).child(peer)
        if (typing) {
            ref.onDisconnect().removeValue()
            ref.setValue(ServerValue.TIMESTAMP)
        } else ref.removeValue()
    }

    fun observeTyping(me: String, peer: String, result: (Long?) -> Unit): () -> Unit {
        if (me.isBlank() || peer.isBlank() || auth.currentUser?.uid != me) return {}
        val ref = db.getReference("typingUid").child(peer).child(me)
        val listener = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) { result(s.getValue(Long::class.java)) }
            override fun onCancelled(e: DatabaseError) { result(null) }
        }
        ref.addValueEventListener(listener)
        return { ref.removeEventListener(listener) }
    }

    fun observePeer(peer: String, result: (ChatList?) -> Unit): () -> Unit {
        if (peer.isBlank() || auth.currentUser == null) return {}
        val ref = db.getReference("users").child(peer)
        val listener = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) { result(s.getValue(ChatList::class.java)) }
            override fun onCancelled(e: DatabaseError) { result(null) }
        }
        ref.addValueEventListener(listener)
        return { ref.removeEventListener(listener) }
    }

    fun observePresence(peer: String, result: (PeerPresence?) -> Unit): () -> Unit {
        if (peer.isBlank()) return {}
        val ref = db.getReference("presence").child(peer).child("sessions")
        val listener = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) {
                result(PeerPresence(
                    s.children.any { it.value == true },
                    s.children.mapNotNull { (it.value as? Number)?.toLong() }.maxOrNull()
                ))
            }
            override fun onCancelled(e: DatabaseError) { result(null) }
        }
        ref.addValueEventListener(listener)
        return { ref.removeEventListener(listener) }
    }

    fun observeConnection(result:(Boolean)->Unit):()->Unit {
        val ref=db.getReference(".info/connected")
        val listener=object:ValueEventListener {
            override fun onDataChange(snapshot:DataSnapshot) { result(snapshot.value==true) }
            override fun onCancelled(error:DatabaseError) { result(false) }
        }
        ref.addValueEventListener(listener)
        return { ref.removeEventListener(listener) }
    }

    fun observeServerOffset(result: (Long) -> Unit): () -> Unit {
        val ref = db.getReference(".info/serverTimeOffset")
        val listener = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) { result(s.getValue(Long::class.java) ?: 0L) }
            override fun onCancelled(e: DatabaseError) = Unit
        }
        ref.addValueEventListener(listener)
        return { ref.removeEventListener(listener) }
    }
}
