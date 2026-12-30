package com.example.whatsAppClone.data

import android.content.Context
import com.example.whatsAppClone.homescreen.ChatList
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DirectoryState(val loading: Boolean = true, val users: List<ChatList> = emptyList(), val error: String? = null)

data class PeerPresence(val online: Boolean = false, val lastSeen: Long? = null)

// One live copy of profiles and presence for the signed-in account, shared by every screen.
// Keeping the listeners attached means opening a chat never downloads a profile again.
object PeopleStore {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val db by lazy { FirebaseDatabase.getInstance() }
    private val auth by lazy { FirebaseAuth.getInstance() }
    private lateinit var app: Context

    private val _directory = MutableStateFlow(DirectoryState())
    val directory = _directory.asStateFlow()
    private val _mine = MutableStateFlow<ChatList?>(null)
    val mine = _mine.asStateFlow()
    private val _presence = MutableStateFlow<Map<String, PeerPresence>>(emptyMap())
    val presence = _presence.asStateFlow()

    // Null until the first connection attempt settles, so a normal start never flashes "Offline".
    private val _connected = MutableStateFlow<Boolean?>(null)
    val connected = _connected.asStateFlow()

    private var owner: String? = null
    private var session: Job? = null
    private var shrunk = false
    private var stopUsers: (() -> Unit)? = null
    private val stopPresence = mutableMapOf<String, () -> Unit>()

    fun start(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        watchConnection()
        auth.addAuthStateListener { if (it.currentUser?.uid != owner) refresh() }
    }

    fun refresh() {
        stopUsers?.invoke(); stopUsers = null
        session?.cancel()
        val me = auth.currentUser?.uid
        if (me == null || me != owner) {
            stopPresence.values.forEach { it() }
            stopPresence.clear()
            _presence.value = emptyMap()
            _mine.value = null
            _directory.value = DirectoryState()
            shrunk = false
        }
        owner = me
        if (me == null) { _directory.value = DirectoryState(false, error = "Sign in again"); return }
        if (_directory.value.error != null) _directory.value = DirectoryState()
        session = scope.launch { watchUsers(me) }
    }

    private suspend fun watchUsers(me: String): Unit = coroutineScope {
        val dao = MessageStore.get(app).dao()
        val saved = dao.contacts(me)
        if (saved.isNotEmpty() && _directory.value.loading) _directory.value = DirectoryState(false,
            saved.map { ChatList(name = it.name, userId = it.peer, status = it.status, profileImage = it.photo.ifEmpty { null }) }
                .sortedBy { it.name.orEmpty().lowercase() })

        val ref = db.getReference("users")
        var parsing: Job? = null
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                parsing?.cancel()
                parsing = launch {
                    val all = withContext(Dispatchers.Default) {
                        snapshot.children.mapNotNull { child ->
                            runCatching { child.getValue(ChatList::class.java) }.getOrNull()?.copy(userId = child.key)
                        }
                    }
                    val (own, others) = all.partition { it.userId == me }
                    _mine.value = own.firstOrNull()
                    val users = others.sortedBy { it.name.orEmpty().lowercase() }
                    _directory.value = DirectoryState(false, users)
                    watchPresence(users.mapNotNull { it.userId }.toSet())
                    own.firstOrNull()?.profileImage?.let { shrinkOwnPhoto(me, it) }
                    dao.contacts(users.map { user ->
                        Contact(me, user.userId!!, user.name.orEmpty(), user.status.orEmpty(),
                            user.profileImage?.takeIf { it.length <= PHOTO_LIMIT }.orEmpty())
                    })
                }
            }
            override fun onCancelled(error: DatabaseError) {
                if (owner == me && auth.currentUser?.uid == me)
                    _directory.value = DirectoryState(false, _directory.value.users, error.message)
            }
        }
        ref.addValueEventListener(listener)
        stopUsers = { ref.removeEventListener(listener) }
        watchPresence(saved.map { it.peer }.toSet())
        awaitCancellation()
    }

    // Versions up to 1.4.1 uploaded full-resolution photos. Replace our own copy once.
    private fun shrinkOwnPhoto(me: String, photo: String) {
        if (shrunk || photo.length <= PHOTO_LIMIT) return
        shrunk = true
        scope.launch {
            val small = withContext(Dispatchers.Default) { decodePhoto(photo)?.let(::encodePhoto) } ?: return@launch
            if (auth.currentUser?.uid == me && _mine.value?.profileImage == photo)
                db.getReference("users").child(me).child("profileImage").setValue(small)
        }
    }

    private fun watchPresence(ids: Set<String>) {
        (stopPresence.keys - ids).forEach { id ->
            stopPresence.remove(id)?.invoke()
            _presence.value -= id
        }
        (ids - stopPresence.keys).forEach { id ->
            val ref = db.getReference("presence").child(id).child("sessions")
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    _presence.value += id to PeerPresence(
                        snapshot.children.any { it.value == true },
                        snapshot.children.mapNotNull { (it.value as? Number)?.toLong() }.maxOrNull()
                    )
                }
                override fun onCancelled(error: DatabaseError) {
                    stopPresence.remove(id)
                    _presence.value -= id
                }
            }
            stopPresence[id] = { ref.removeEventListener(listener) }
            ref.addValueEventListener(listener)
        }
    }

    private fun watchConnection() {
        var pending: Job? = null
        db.getReference(".info/connected").addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                pending?.cancel()
                if (snapshot.value == true) _connected.value = true
                // Short drops are normal when the network changes.
                else pending = scope.launch { delay(3000); _connected.value = false }
            }
            override fun onCancelled(error: DatabaseError) = Unit
        })
    }
}
