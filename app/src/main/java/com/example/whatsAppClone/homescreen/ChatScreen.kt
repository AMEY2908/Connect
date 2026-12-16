package com.example.whatsAppClone.homescreen

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Send
import androidx.compose.runtime.Composable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.whatsAppClone.data.PeerPresence
import androidx.compose.runtime.DisposableEffect
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.example.whatsAppClone.R
import com.example.whatsAppClone.viewmodels.BaseViewModel
import com.example.whatsAppClone.viewmodels.Message
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun ChatScreen(
    navHostController: NavHostController,
    receiverPhoneNumber: String,
    baseViewModel: BaseViewModel = hiltViewModel()
) {
    val currentUserPhoneNumber = Firebase.auth.currentUser?.uid ?: ""

    var messageText by remember { mutableStateOf("") }
    val messages = remember { mutableStateOf(listOf<Message>()) }
    val listState = rememberLazyListState()

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var sending by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    DisposableEffect(currentUserPhoneNumber, receiverPhoneNumber) {
        messages.value = emptyList()
        val unsubscribe = baseViewModel.observeMessages(
            currentUserPhoneNumber, receiverPhoneNumber,
            onMessages = { messages.value = it; loading = false; loadError = null },
            onError = { error -> loading = false; loadError = error; scope.launch { snackbar.showSnackbar(error) } }
        )
        onDispose { unsubscribe() }
    }

    var peer by remember(receiverPhoneNumber) { mutableStateOf<ChatList?>(null) }
    var typingAt by remember(receiverPhoneNumber) { mutableStateOf<Long?>(null) }
    var peerTyping by remember(receiverPhoneNumber) { mutableStateOf(false) }
    var presence by remember(receiverPhoneNumber) { mutableStateOf<PeerPresence?>(null) }
    var offset by remember { mutableStateOf(0L) }
    val owner = LocalLifecycleOwner.current
    var foreground by remember(owner) { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ ->
            foreground = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            if (!foreground) baseViewModel.setTyping(currentUserPhoneNumber, receiverPhoneNumber, false)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(currentUserPhoneNumber, receiverPhoneNumber) {
        val stop = baseViewModel.observeTyping(currentUserPhoneNumber, receiverPhoneNumber) { typingAt = it }
        val stopPeer = baseViewModel.observePeer(receiverPhoneNumber) { peer = it }
        val stopPresence = baseViewModel.observePresence(receiverPhoneNumber) { presence = it }
        val stopOffset = baseViewModel.observeServerOffset { offset = it }
        onDispose {
            stop(); stopPeer(); stopPresence(); stopOffset()
            baseViewModel.setTyping(currentUserPhoneNumber, receiverPhoneNumber, false)
        }
    }
    LaunchedEffect(messageText, foreground, currentUserPhoneNumber, receiverPhoneNumber) {
        val typing = foreground && messageText.isNotBlank()
        baseViewModel.setTyping(currentUserPhoneNumber, receiverPhoneNumber, typing)
        if (typing) {
            delay(2000)
            baseViewModel.setTyping(currentUserPhoneNumber, receiverPhoneNumber, false)
        }
    }
    LaunchedEffect(typingAt, offset) {
        val remaining = typingAt?.let { 5000L - (System.currentTimeMillis() + offset - it) } ?: 0L
        peerTyping = remaining in 1..5000
        if (peerTyping) { delay(remaining); peerTyping = false }
    }

    LaunchedEffect(messages.value.size) {
        if (messages.value.isNotEmpty()) {
            listState.scrollToItem(messages.value.size - 1)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, top = 16.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { navHostController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                    val image = peer?.profileImage
                    val bitmap = remember(image) { image?.let { baseViewModel.base64ToBitmap(it) } }
                    if (bitmap != null) {
                        Image(bitmap.asImageBitmap(), contentDescription = "Profile photo",
                            modifier = Modifier.size(42.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                    } else {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(42.dp)) {
                            androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                                Text(peer?.name?.trim()?.take(1)?.uppercase() ?: "?", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(peer?.name?.takeIf { it.isNotBlank() } ?: "Contact", fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        val status = when {
                            peerTyping -> "typing…"
                            presence?.online == true -> "online"
                            presence?.lastSeen != null -> "last seen " + SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(presence!!.lastSeen!!))
                            presence != null -> "offline"
                            else -> "Status unavailable"
                        }
                        if (status.isNotEmpty()) Text(status, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
                    }
                }
                HorizontalDivider()
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            if (loading) Text("Loading messages…", modifier = Modifier.padding(16.dp))
            else if (loadError != null) Text(loadError.orEmpty(), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
            else if (messages.value.isEmpty()) Text("No messages yet. Say hello!", modifier = Modifier.padding(16.dp))
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
            ) {
                items(messages.value, key = { it.id }) { message ->
                    val isMine = message.senderUid == currentUserPhoneNumber
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isMine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            Column(Modifier.padding(10.dp)) {
                                Text(message.message, color = if (isMine)
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.timeStamp)),
                                    fontSize = 11.sp,
                                    modifier = Modifier.align(Alignment.End)
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextField(
                    value = messageText,
                    onValueChange = { messageText = it },
                    placeholder = { Text("Message") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = TextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent
                    )
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(enabled = !sending && messageText.isNotBlank(), onClick = {
                    if (messageText.isNotBlank() && currentUserPhoneNumber.isNotBlank()) {
                        sending = true
                        baseViewModel.setTyping(currentUserPhoneNumber, receiverPhoneNumber, false)
                        val draft = messageText
                        baseViewModel.sendMessage(
                            senderPhoneNumber = currentUserPhoneNumber,
                            receiverPhoneNumber = receiverPhoneNumber,
                            messageText = draft,
                            onResult = { error ->
                                sending = false
                                if (error == null) {
                                    if (messageText == draft) messageText = ""
                                } else scope.launch { snackbar.showSnackbar(error) }
                            }
                        )
                    }
                }) {
                    Icon(
                        Icons.Filled.Send,
                        contentDescription = "Send",
                        tint = colorResource(R.color.lightGreen)
                    )
                }
            }
        }
    }
}
