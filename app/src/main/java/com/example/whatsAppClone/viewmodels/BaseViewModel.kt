package com.example.whatsAppClone.viewmodels

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.lifecycle.ViewModel
import com.example.whatsAppClone.data.ChatRepository
import com.example.whatsAppClone.data.ConversationPreview
import com.example.whatsAppClone.data.PeerPresence
import com.example.whatsAppClone.homescreen.ChatList
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

data class DirectoryState(val loading: Boolean = true, val users: List<ChatList> = emptyList(), val error: String? = null)

@HiltViewModel
class BaseViewModel @Inject constructor(private val repository: ChatRepository) : ViewModel() {
    private val auth = FirebaseAuth.getInstance()
    private val _directory = MutableStateFlow(DirectoryState())
    val directory = _directory.asStateFlow()
    private var stop: (() -> Unit)? = null
    private var watching = false
    private val authListener = FirebaseAuth.AuthStateListener { refresh() }

    fun startDirectory() { if (!watching) { watching = true; auth.addAuthStateListener(authListener) } }
    fun refresh() {
        stop?.invoke(); stop = null
        _directory.value = DirectoryState()
        val me = auth.currentUser?.uid
        if (me == null) { _directory.value = DirectoryState(false, error = "Sign in again"); return }
        stop = repository.observeUsers(me, { _directory.value = DirectoryState(false, it) }, {
            _directory.value = DirectoryState(false, error = it)
        })
    }
    fun stopDirectory() {
        if (watching) auth.removeAuthStateListener(authListener)
        watching = false
        stop?.invoke(); stop = null
    }
    override fun onCleared() { stopDirectory(); super.onCleared() }

    fun currentUid(): String = auth.currentUser?.uid.orEmpty()
    fun observePreviews(me: String, users: List<ChatList>, callback: (List<ConversationPreview>) -> Unit, onError: (String) -> Unit) =
        repository.observePreviews(me, users, callback, onError)
    fun markDelivered(me: String, peer: String, messages: List<Message>) = repository.markDelivered(me, peer, messages)
    fun markRead(me: String, peer: String, messages: List<Message>) = repository.markRead(me, peer, messages)
    fun act(me:String,peer:String,kind:String,items:List<Message>,value:String,reply:String,done:(String?)->Unit) =
        repository.applyAction(me,peer,kind,items,value,reply,done)
    fun observeMessages(me:String,peer:String,size:Int,stars:Boolean,onPage:(Boolean)->Unit,onMessages:(List<Message>)->Unit,onError:(String)->Unit) =
        repository.observeMessages(me,peer,onMessages,onError,size,stars,onPage)
    fun setTyping(me: String, peer: String, typing: Boolean) = repository.setTyping(me, peer, typing)
    fun observeTyping(me: String, peer: String, callback: (Long?) -> Unit) = repository.observeTyping(me, peer, callback)
    fun observePeer(peer: String, callback: (ChatList?) -> Unit) = repository.observePeer(peer, callback)
    fun observePresence(peer: String, callback: (PeerPresence?) -> Unit) = repository.observePresence(peer, callback)
    fun observeConnection(callback:(Boolean)->Unit) = repository.observeConnection(callback)
    fun observeServerOffset(callback: (Long) -> Unit) = repository.observeServerOffset(callback)
    fun base64ToBitmap(value: String): Bitmap? = runCatching {
        val bytes = Base64.decode(value, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
}
