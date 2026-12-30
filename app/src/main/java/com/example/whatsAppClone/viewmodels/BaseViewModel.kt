package com.example.whatsAppClone.viewmodels

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.example.whatsAppClone.data.ChatRepository
import com.example.whatsAppClone.data.ConversationPreview
import com.example.whatsAppClone.data.PeopleStore
import com.example.whatsAppClone.homescreen.ChatList
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class BaseViewModel @Inject constructor(private val repository: ChatRepository) : ViewModel() {
    private val auth = FirebaseAuth.getInstance()
    val directory = PeopleStore.directory
    val presence = PeopleStore.presence
    val connected = PeopleStore.connected

    // Survives navigation, so returning to Chats shows the list immediately.
    var previews by mutableStateOf<List<ConversationPreview>>(emptyList())

    fun refresh() = PeopleStore.refresh()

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
    fun observeServerOffset(callback: (Long) -> Unit) = repository.observeServerOffset(callback)
    fun base64ToBitmap(value: String): Bitmap? = runCatching {
        val bytes = Base64.decode(value, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
}
