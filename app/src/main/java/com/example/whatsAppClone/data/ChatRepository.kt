package com.example.whatsAppClone.data

import com.example.whatsAppClone.homescreen.ChatList
import com.example.whatsAppClone.viewmodels.Message
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import javax.inject.Inject

class ChatRepository @Inject constructor() {
    private val db = FirebaseDatabase.getInstance()
    private val auth = FirebaseAuth.getInstance()

    fun observeUsers(me: String, result: (List<ChatList>) -> Unit, error: (String) -> Unit): () -> Unit {
        val ref = db.getReference("users")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                result(snapshot.children.filter { it.key != me }.mapNotNull { child ->
                    child.getValue(ChatList::class.java)?.copy(userId = child.key)
                }.sortedBy { it.name.orEmpty().lowercase() })
            }
            override fun onCancelled(e: DatabaseError) { error(e.message) }
        }
        ref.addValueEventListener(listener)
        return { ref.removeEventListener(listener) }
    }

    private fun thread(me: String, peer: String): DatabaseReference {
        val ids = listOf(me, peer).sorted()
        return db.getReference("threads").child(ids[0]).child(ids[1])
    }

    fun sendMessage(me: String, peer: String, text: String, result: (String?) -> Unit) {
        if (auth.currentUser?.uid != me || peer.isBlank() || peer == me || text.isBlank() || text.length > 4000) {
            result("Invalid message or account"); return
        }
        thread(me, peer).push().setValue(mapOf(
            "senderUid" to me, "message" to text.trim(), "timeStamp" to ServerValue.TIMESTAMP
        )).addOnCompleteListener { result(if (it.isSuccessful) null else it.exception?.localizedMessage ?: "Send failed") }
    }

    fun observeMessages(me: String, peer: String, result: (List<Message>) -> Unit, error: (String) -> Unit): () -> Unit {
        if (me.isBlank() || peer.isBlank() || me == peer || auth.currentUser?.uid != me) {
            error("Invalid account or conversation"); return {}
        }
        val query = thread(me, peer).orderByChild("timeStamp").limitToLast(100)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                result(snapshot.children.mapNotNull {
                    it.getValue(Message::class.java)?.copy(id = it.key.orEmpty())
                })
            }
            override fun onCancelled(e: DatabaseError) { error(e.message) }
        }
        query.addValueEventListener(listener)
        return { query.removeEventListener(listener) }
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
                    unreadCount = messages.count { it.senderUid != me && it.readAt == 0L }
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
