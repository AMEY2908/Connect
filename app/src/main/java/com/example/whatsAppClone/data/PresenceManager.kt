package com.example.whatsAppClone.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*

// One foreground session per device. Multiple devices can be online independently.
object PresenceManager {
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseDatabase.getInstance()
    private var active = false
    private var uid: String? = null
    private var session: DatabaseReference? = null
    private var generation = 0
    private val sessionKey = java.util.UUID.randomUUID().toString()
    private val connected = db.getReference(".info/connected")
    private var listener: ValueEventListener? = null
    private val authListener = FirebaseAuth.AuthStateListener { reconcile() }

    fun start() {
        if (active) return
        active = true
        auth.addAuthStateListener(authListener)
        reconcile()
    }
    fun stop() {
        active = false
        auth.removeAuthStateListener(authListener)
        clear()
    }
    private fun clear() {
        generation++
        listener?.let { connected.removeEventListener(it) }
        listener = null
        session?.setValue(ServerValue.TIMESTAMP)
        session = null
        uid = null
    }
    private fun reconcile() {
        val next = auth.currentUser?.uid
        if (!active || next == uid) return
        clear()
        if (next == null) return
        uid = next
        val token = generation
        val sessions = db.getReference("presence").child(next).child("sessions")
        listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (token != generation || snapshot.getValue(Boolean::class.java) != true) return
                val ref = sessions.child(sessionKey)
                session = ref
                ref.onDisconnect().setValue(ServerValue.TIMESTAMP).addOnSuccessListener {
                    if (token == generation && session == ref) ref.setValue(true)
                        .addOnSuccessListener { if (token == generation) dropOldSessions(sessions) }
                }
            }
            override fun onCancelled(error: DatabaseError) = Unit
        }.also { connected.addValueEventListener(it) }
    }

    // Every app start used to leave a "last seen" entry behind. Only the newest is needed.
    private fun dropOldSessions(sessions: DatabaseReference) {
        sessions.get().addOnSuccessListener { all ->
            all.children.filter { it.key != sessionKey && it.value is Number }.forEach { it.ref.removeValue() }
        }
    }
}
