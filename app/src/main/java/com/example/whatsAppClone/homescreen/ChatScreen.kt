package com.example.whatsAppClone.homescreen

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavHostController
import com.example.whatsAppClone.data.PeerPresence
import com.example.whatsAppClone.viewmodels.BaseViewModel
import com.example.whatsAppClone.viewmodels.Message
import com.example.whatsAppClone.viewmodels.ReceiptState
import com.example.whatsAppClone.viewmodels.receiptState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatScreen(
    navHostController: NavHostController,
    receiverPhoneNumber: String,
    baseViewModel: BaseViewModel = hiltViewModel()
) {
    // receiverPhoneNumber is a Firebase UID in the existing route, not a phone number.
    val me = Firebase.auth.currentUser?.uid.orEmpty()
    var messageText by remember { mutableStateOf("") }
    var messages by remember(me, receiverPhoneNumber) { mutableStateOf(listOf<Message>()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    DisposableEffect(me, receiverPhoneNumber) {
        val stop = baseViewModel.observeMessages(me, receiverPhoneNumber,
            onMessages = { messages = it; loading = false; loadError = null },
            onError = { error -> loading = false; loadError = error; scope.launch { snackbar.showSnackbar(error) } })
        onDispose { stop() }
    }

    var peer by remember(receiverPhoneNumber) { mutableStateOf<ChatList?>(null) }
    var typingAt by remember(receiverPhoneNumber) { mutableStateOf<Long?>(null) }
    var peerTyping by remember(receiverPhoneNumber) { mutableStateOf(false) }
    var presence by remember(receiverPhoneNumber) { mutableStateOf<PeerPresence?>(null) }
    var offset by remember { mutableStateOf(0L) }
    val owner = LocalLifecycleOwner.current
    var foreground by remember(owner) { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }

    DisposableEffect(owner, me, receiverPhoneNumber) {
        val observer = LifecycleEventObserver { _, _ ->
            foreground = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            if (!foreground) baseViewModel.setTyping(me, receiverPhoneNumber, false)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(me, receiverPhoneNumber) {
        val stopTyping = baseViewModel.observeTyping(me, receiverPhoneNumber) { typingAt = it }
        val stopPeer = baseViewModel.observePeer(receiverPhoneNumber) { peer = it }
        val stopPresence = baseViewModel.observePresence(receiverPhoneNumber) { presence = it }
        val stopOffset = baseViewModel.observeServerOffset { offset = it }
        onDispose {
            stopTyping(); stopPeer(); stopPresence(); stopOffset()
            baseViewModel.setTyping(me, receiverPhoneNumber, false)
        }
    }
    LaunchedEffect(messageText, foreground, me, receiverPhoneNumber) {
        val typing = foreground && messageText.isNotBlank()
        baseViewModel.setTyping(me, receiverPhoneNumber, typing)
        if (typing) {
            delay(2000)
            baseViewModel.setTyping(me, receiverPhoneNumber, false)
        }
    }
    LaunchedEffect(typingAt, offset) {
        val remaining = typingAt?.let { 5000L - (System.currentTimeMillis() + offset - it) } ?: 0L
        peerTyping = remaining in 1..5000
        if (peerTyping) { delay(remaining); peerTyping = false }
    }

    LaunchedEffect(messages, foreground, me, receiverPhoneNumber) {
        if (foreground && messages.isNotEmpty()) {
            baseViewModel.markDelivered(me, receiverPhoneNumber, messages)
            baseViewModel.markRead(me, receiverPhoneNumber, messages)
        }
    }
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.scrollToItem(messages.lastIndex)
    }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column {
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 10.dp, bottom = 10.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { navHostController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to chats")
                    }
                    val bitmap = remember(peer?.profileImage) { peer?.profileImage?.let { baseViewModel.base64ToBitmap(it) } }
                    if (bitmap != null) {
                        Image(bitmap.asImageBitmap(), "Profile photo", Modifier.size(44.dp).clip(CircleShape),
                            contentScale = ContentScale.Crop)
                    } else Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(44.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(peer?.name?.take(1)?.uppercase() ?: "?", fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(peer?.name?.takeIf { it.isNotBlank() } ?: "Contact",
                            style = MaterialTheme.typography.titleLarge, maxLines = 1)
                        val status = when {
                            peerTyping -> "typing…"
                            presence?.online == true -> "online"
                            presence?.lastSeen != null -> "last seen " + SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
                                .format(Date(presence!!.lastSeen!!))
                            presence != null -> "offline"
                            else -> "Status unavailable"
                        }
                        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                HorizontalDivider()
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (loading) Text("Loading messages…", Modifier.padding(16.dp))
            else if (loadError != null) Text(loadError.orEmpty(), color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(16.dp))
            else if (messages.isEmpty()) Text("No messages yet. Say hello!", Modifier.padding(16.dp))
            LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp),
                contentPadding = PaddingValues(vertical = 12.dp)) {
                items(messages, key = { it.id }) { message ->
                    val mine = message.senderUid == me
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.padding(vertical = 4.dp).widthIn(max = 310.dp)
                        ) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(message.message, color = if (mine) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurface)
                                Spacer(Modifier.height(4.dp))
                                Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                                    Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.timeStamp)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (mine) {
                                        Spacer(Modifier.width(5.dp))
                                        val state = message.receiptState()
                                        val icon = if (state == ReceiptState.SENT) Icons.Default.Check else Icons.Default.DoneAll
                                        val label = when (state) {
                                            ReceiptState.SENT -> "Sent"
                                            ReceiptState.DELIVERED -> "Delivered"
                                            ReceiptState.READ -> "Read"
                                        }
                                        Icon(icon, contentDescription = label, modifier = Modifier.size(17.dp),
                                            tint = if (message.receiptState() == ReceiptState.READ) Color(0xFF2563EB) else MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextField(
                    value = messageText,
                    onValueChange = { messageText = it.take(4000) },
                    placeholder = { Text("Message") },
                    modifier = Modifier.weight(1f), singleLine = true,
                    shape = RoundedCornerShape(26.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    )
                )
                Spacer(Modifier.width(8.dp))
                FilledIconButton(enabled = !sending && messageText.isNotBlank(), onClick = {
                    if (me.isNotBlank() && messageText.isNotBlank()) {
                        sending = true
                        baseViewModel.setTyping(me, receiverPhoneNumber, false)
                        val draft = messageText
                        baseViewModel.sendMessage(me, receiverPhoneNumber, draft) { error ->
                            sending = false
                            if (error == null) { if (messageText == draft) messageText = "" }
                            else scope.launch { snackbar.showSnackbar(error) }
                        }
                    }
                }) { Icon(Icons.Default.Send, contentDescription = "Send message") }
            }
        }
    }
}
