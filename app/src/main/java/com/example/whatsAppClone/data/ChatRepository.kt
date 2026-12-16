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
        val listener = object: ValueEventListener {
            override fun onDataChange(s: DataSnapshot) {
                result(s.children.filter { it.key != me }.mapNotNull { child ->
                    child.getValue(ChatList::class.java)?.copy(userId = child.key, profileImage = null)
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
        if (auth.currentUser?.uid != me || peer.isBlank() || peer == me || text.isBlank() || text.length > 4000) { result("Invalid message or account"); return }
        val ref = thread(me, peer).push()
        ref.setValue(mapOf("senderUid" to me, "message" to text.trim(), "timeStamp" to ServerValue.TIMESTAMP)).addOnCompleteListener { result(if (it.isSuccessful) null else it.exception?.localizedMessage ?: "Send failed") }
    }
    fun observeMessages(me: String, peer: String, result: (List<Message>) -> Unit, error: (String) -> Unit): () -> Unit {
        if (me.isBlank() || peer.isBlank() || me == peer || auth.currentUser?.uid != me) { error("Invalid account or conversation"); return {} }
        val query = thread(me, peer).orderByChild("timeStamp").limitToLast(100)
        val listener = object: ValueEventListener {
            override fun onDataChange(s: DataSnapshot) { result(s.children.mapNotNull { it.getValue(Message::class.java)?.copy(id = it.key.orEmpty()) }) }
            override fun onCancelled(e: DatabaseError) { error(e.message) }
        }
        query.addValueEventListener(listener)
        return { query.removeEventListener(listener) }
    }
    fun setTyping(me: String, peer: String, typing: Boolean) {
        if (me.isBlank() || peer.isBlank() || me == peer || auth.currentUser?.uid != me) return
        val ref = db.getReference("typingUid").child(me).child(peer)
        if (typing) { ref.onDisconnect().removeValue(); ref.setValue(ServerValue.TIMESTAMP) } else ref.removeValue()
    }
    fun observeTyping(me: String, peer: String, result: (Long?) -> Unit): () -> Unit {
        if (me.isBlank() || peer.isBlank() || auth.currentUser?.uid != me) return {}
        val ref = db.getReference("typingUid").child(peer).child(me)
        val listener = object: ValueEventListener {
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
                result(PeerPresence(s.children.any { it.value == true },
                    s.children.mapNotNull { (it.value as? Number)?.toLong() }.maxOrNull()))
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
