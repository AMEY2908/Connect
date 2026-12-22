package com.example.whatsAppClone.homescreen

import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import com.example.whatsAppClone.assist.AssistSheet
import com.example.whatsAppClone.assist.MessageSearch
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.whatsAppClone.workspace.*
import androidx.compose.material.icons.automirrored.filled.Send
import com.example.whatsAppClone.viewmodels.displayText
import androidx.compose.material.icons.filled.Block
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.foundation.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.animateFloatAsState
import java.time.*
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(
    navHostController: NavHostController,
    receiverPhoneNumber: String,
    baseViewModel: BaseViewModel = hiltViewModel()
) {
    // receiverPhoneNumber is a Firebase UID in the existing route, not a phone number.
    val me = Firebase.auth.currentUser?.uid.orEmpty()
    val drafts = LocalContext.current.getSharedPreferences("chat_drafts", android.content.Context.MODE_PRIVATE)
    val draftKey = "${me.length}:$me:$receiverPhoneNumber"
    fun persistDraft(text: String) {
        if (me.isEmpty()) return
        if (text.isEmpty()) drafts.edit().remove(draftKey).apply()
        else drafts.edit().putString(draftKey, text).apply()
    }
    var messageText by rememberSaveable(me, receiverPhoneNumber) {
        mutableStateOf(drafts.getString(draftKey, "").orEmpty())
    }
    var originalDraft by rememberSaveable(me, receiverPhoneNumber) { mutableStateOf("") }
    var toolsOpen by remember(me, receiverPhoneNumber) { mutableStateOf(false) }
    var searching by remember(me, receiverPhoneNumber) { mutableStateOf(false) }
    var unreadIds by remember(me, receiverPhoneNumber) { mutableStateOf(emptySet<String>()) }
    var typedAt by remember { mutableLongStateOf(0L) }
    var messages by remember(me, receiverPhoneNumber) { mutableStateOf(listOf<Message>()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var moreRemote by remember { mutableStateOf(false) }
    var connected by remember { mutableStateOf(false) }
    var limit by remember { mutableIntStateOf(50) }
    var stars by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var replyId by rememberSaveable(me, receiverPhoneNumber) { mutableStateOf("") }
    var editId by rememberSaveable(me, receiverPhoneNumber) { mutableStateOf("") }
    var confirming by remember { mutableStateOf(false) }
    LaunchedEffect(messageText, editId) {
        if (editId.isBlank() && drafts.getString(draftKey, "").orEmpty() != messageText) {
            if (messageText.isNotEmpty()) delay(350)
            persistDraft(messageText)
        }
    }
    DisposableEffect(draftKey) {
        onDispose { persistDraft(if (editId.isBlank()) messageText else originalDraft) }
    }
    val clipboard = LocalClipboardManager.current
    val byId = remember(messages) { messages.associateBy { it.id } }
    val visible = remember(messages,stars) { if(stars) messages.filter { it.starred } else messages }
    val chosen = remember(visible,selected) { visible.filter { it.id in selected } }
    val one = chosen.singleOrNull()
    fun clearMode() {
        if(editId.isNotEmpty()) messageText = originalDraft
        replyId=""
        editId=""
    }
    fun reply(item:Message) {
        clearMode()
        replyId=item.id
        stars=false
        selected=emptySet()
    }
    fun action(kind:String,value:String="",items:List<Message> = chosen) {
        val composer=kind=="send" || kind=="edit"
        if(composer) sending=true
        baseViewModel.act(me,receiverPhoneNumber,kind,items,value,replyId) { error ->
            sending=false
            if(error!=null) scope.launch { snackbar.showSnackbar(error) }
            else {
                selected=emptySet()
                if(composer) {
                    if (kind == "send") persistDraft("")
                    messageText=""
                    clearMode()
                    stars=false
                    scope.launch { listState.animateScrollToItem(0) }
                }
            }
        }
    }
    BackHandler(selected.isNotEmpty() || stars || editId!="" || replyId!="") {
        when {
            selected.isNotEmpty() -> selected=emptySet()
            stars -> stars=false
            else -> clearMode()
        }
    }
    LaunchedEffect(visible) { selected=selected.intersect(visible.map { it.id }.toSet()) }
    DisposableEffect(me, receiverPhoneNumber, limit, stars) {
        val stop = baseViewModel.observeMessages(me, receiverPhoneNumber,limit,stars,
            onPage = { moreRemote=it },
            onMessages = { rows ->
                if (!stars && limit == 50) {
                    unreadIds = (unreadIds + rows.filter { it.senderUid != me && it.readAt == 0L && !it.deleted }
                        .map { it.id }).toList().takeLast(50).toSet()
                }
                messages = rows
                loading = false
                loadError = null
            },
            onError = { error -> loading = false; loadError = error })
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
        val stopConnection=baseViewModel.observeConnection { connected=it }
        val stopTyping = baseViewModel.observeTyping(me, receiverPhoneNumber) { typingAt = it }
        val stopPeer = baseViewModel.observePeer(receiverPhoneNumber) { peer = it }
        val stopPresence = baseViewModel.observePresence(receiverPhoneNumber) { presence = it }
        val stopOffset = baseViewModel.observeServerOffset { offset = it }
        onDispose {
            stopConnection(); stopTyping(); stopPeer(); stopPresence(); stopOffset()
            baseViewModel.setTyping(me, receiverPhoneNumber, false)
        }
    }
    LaunchedEffect(typedAt, connected, foreground, me, receiverPhoneNumber, toolsOpen, searching, sending) {
        if(!connected) return@LaunchedEffect
        val typing = foreground && !toolsOpen && !searching && !sending && messageText.isNotBlank() &&
            typedAt > 0 && android.os.SystemClock.elapsedRealtime() - typedAt < 2000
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

    LaunchedEffect(visible, foreground, me, receiverPhoneNumber, toolsOpen, searching) {
        if (foreground && messages.isNotEmpty() && !toolsOpen && !searching) {
            baseViewModel.markRead(me, receiverPhoneNumber, visible)
        }
    }
    val zone=ZoneId.systemDefault()
    val today=LocalDate.now(zone)
    val clock=remember { DateTimeFormatter.ofPattern("HH:mm") }
    val calendar=remember { DateTimeFormatter.ofPattern("d MMM yyyy") }
    val reversed=remember(visible) { visible.asReversed() }
    if(confirming) AlertDialog(
        onDismissRequest={ confirming=false },
        title={ Text("Delete ${chosen.size} selected?") },
        text={ Text("Delete for me hides messages on this device. Deleting for everyone replaces the text for both people.") },
        confirmButton={
            Column {
                if(chosen.isNotEmpty() && chosen.all { it.senderUid==me && !it.deleted && it.status.isEmpty() })
                    TextButton(onClick={ confirming=false; action("delete") }) { Text("Delete for everyone") }
                TextButton(onClick={ confirming=false; action("hide") }) { Text("Delete for me") }
            }
        },
        dismissButton={ TextButton(onClick={ confirming=false }) { Text("Cancel") } }
    )
    var workspaceDraft by rememberSaveable(me, receiverPhoneNumber, stateSaver = draftSaver) {
        mutableStateOf<WorkspaceItem?>(null)
    }
    workspaceDraft?.let { draft ->
        WorkspaceEditor(draft, dismiss = { workspaceDraft = null }, saved = {
            workspaceDraft = null
            if (draft.kind == Kind.SEND) {
                messageText = ""
                persistDraft("")
                clearMode()
            } else selected = emptySet()
            scope.launch {
                snackbar.showSnackbar(if (draft.kind == Kind.SEND) "Scheduled · Manage in Workspace" else "Task saved to Workspace")
            }
        })
    }
    if (searching) MessageSearch(me, receiverPhoneNumber, peer?.name.orEmpty().ifBlank { "Chat" },
        dismiss = { searching = false }, reply = { searching = false; reply(it) })
    if (toolsOpen) AssistSheet(me, messages, chosen, unreadIds, messageText,
        close = { toolsOpen = false },
        insert = { text ->
            toolsOpen = false
            selected = emptySet()
            messageText = text.take(4000)
        },
        createTask = { body, due, id ->
            toolsOpen = false
            workspaceDraft = WorkspaceItem(me, Kind.TASK, body.take(4000),
                if (id.isBlank()) "" else receiverPhoneNumber, peer?.name.orEmpty(), id, due = due)
        })
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column {
                Row(Modifier.fillMaxWidth().pointerInput(navHostController) {
                    var drag = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { drag = 0f },
                        onDragEnd = { if (drag > 72.dp.toPx()) navHostController.popBackStack() }
                    ) { change, amount ->
                        change.consume()
                        drag = (drag + amount).coerceAtLeast(0f)
                    }
                }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { navHostController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to chats")
                    }
                    val photo = peer?.profileImage
                    val loaded by produceState<android.graphics.Bitmap?>(null, photo) {
                        value = null
                        if (!photo.isNullOrBlank()) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                            baseViewModel.base64ToBitmap(photo)
                        }
                    }
                    val bitmap = loaded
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
                            !connected -> "Offline · changes will queue"
                            peerTyping -> "typing…"
                            presence?.online == true -> "online"
                            presence?.lastSeen != null -> "last seen " + SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
                                .format(Date(presence!!.lastSeen!!))
                            presence != null -> "offline"
                            else -> "Status unavailable"
                        }
                        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = { searching = true }, enabled = !sending) {
                        Icon(Icons.Default.Search, "Search messages by keyword or date")
                    }
                    IconToggleButton(checked = stars, onCheckedChange = { stars = it; selected = emptySet() }) {
                        Icon(if (stars) Icons.Default.Star else Icons.Outlined.StarBorder,
                            if (stars) "Show all messages" else "Show starred messages")
                    }
                }
                HorizontalDivider()
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            loadError?.let { Text(it,Modifier.padding(12.dp),color=MaterialTheme.colorScheme.error) }
            if(chosen.isNotEmpty()) {
                Surface(tonalElevation=4.dp) {
                    Column(Modifier.fillMaxWidth().padding(horizontal=8.dp)) {
                        Row(Modifier.horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically) {
                            TextButton(onClick={ selected=emptySet() }) { Text("✕  ${chosen.size}") }
                            if (!sending && chosen.all { !it.deleted && it.status.isBlank() }) {
                                TextButton(onClick = { toolsOpen = true }) { Text("Tools") }
                            }
                            if(one!=null && !one.deleted && one.status=="") {
                                TextButton(onClick = {
                                    workspaceDraft = WorkspaceItem(me, Kind.TASK, one.message, receiverPhoneNumber,
                                        peer?.name.orEmpty(), one.id)
                                }) { Text("Create task") }
                                TextButton(onClick={ reply(one) }) { Text("Reply") }
                                if(one.senderUid==me) TextButton(onClick={
                                    clearMode()
                                    originalDraft = messageText
                                    editId=one.id
                                    messageText=one.message
                                    selected=emptySet()
                                    stars=false
                                }) { Text("Edit") }
                            }
                            TextButton(onClick={
                                clipboard.setText(AnnotatedString(chosen.joinToString("\n") { it.displayText(me) }))
                                selected=emptySet()
                                scope.launch { snackbar.showSnackbar("Copied") }
                            }) { Text("Copy") }
                            if(chosen.none { it.deleted }) {
                                val all=chosen.all { it.starred }
                                TextButton(onClick={ action(if(all) "unstar" else "star") }) {
                                    Text(if(all) "Unstar" else "Star")
                                }
                            }
                            if(chosen.all { it.status=="" }) TextButton(onClick={ confirming=true }) { Text("Delete") }
                        }
                        if(one!=null && !one.deleted && one.status=="") {
                            Row(Modifier.horizontalScroll(rememberScrollState())) {
                                listOf("👍","❤️","😂","😮","😢","🙏").forEach { emoji ->
                                    val active=one.reactions[me]==emoji
                                    TextButton(onClick={ action("react",if(active) "" else emoji) }) {
                                        Text(if(active) "✓$emoji" else emoji,fontSize=20.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            val canLoad=!stars && (messages.size>=limit || moreRemote)
            if(!loading && visible.isEmpty()) Text(if(stars) "No saved messages on this device" else "Say hello to start the conversation.",
                Modifier.padding(16.dp))
            LazyColumn(state=listState,reverseLayout=true,
                modifier=Modifier.weight(1f).fillMaxWidth().padding(horizontal=10.dp),
                contentPadding=PaddingValues(vertical=12.dp)) {
                itemsIndexed(reversed,key={ _,item -> item.id }) { index,message ->
                    Column {
                        val moment=Instant.ofEpochMilli(message.timeStamp).atZone(zone)
                        val day=moment.toLocalDate()
                        val previous=reversed.getOrNull(index+1)?.let { Instant.ofEpochMilli(it.timeStamp).atZone(zone).toLocalDate() }
                        if(day!=previous) Box(Modifier.fillMaxWidth().padding(vertical=10.dp),contentAlignment=Alignment.Center) {
                            Surface(shape=CircleShape,tonalElevation=2.dp) {
                                Text(when(day) {
                                    today -> "Today"
                                    today.minusDays(1) -> "Yesterday"
                                    else -> calendar.format(day)
                                },Modifier.padding(horizontal=14.dp,vertical=5.dp),style=MaterialTheme.typography.labelMedium)
                            }
                        }
                        var drag by remember { mutableFloatStateOf(0f) }
                        val shift by animateFloatAsState(drag,label="Reply swipe")
                        val marked=message.id in selected
                        val swipe=selected.isEmpty() && !message.deleted && message.status==""
                        val latestReply by rememberUpdatedState { reply(message) }
                        fun toggle() { selected=if(marked) selected-message.id else selected+message.id }
                        val mine = message.senderUid == me
                        Row(Modifier.fillMaxWidth().background(if(marked) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                            .offset { IntOffset(shift.roundToInt(),0) }
                            .pointerInput(message.id,swipe) {
                                if(swipe) detectHorizontalDragGestures(
                                    onDragEnd={ if(drag>=56.dp.toPx()) latestReply(); drag=0f },
                                    onDragCancel={ drag=0f }
                                ) { change,amount ->
                                    change.consume()
                                    drag=(drag+amount).coerceIn(0f,88.dp.toPx())
                                }
                            }.combinedClickable(onClick={ if(selected.isNotEmpty()) toggle() },onLongClick={ toggle() }),
                            horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = when {
                                    message.deleted -> MaterialTheme.colorScheme.surface
                                    mine -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                                border = if(message.deleted) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                                modifier = Modifier.padding(vertical = 4.dp).widthIn(max = 310.dp)
                            ) {
                                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    if(message.replyTo.isNotEmpty()) {
                                        val source=byId[message.replyTo]
                                        Surface(shape=RoundedCornerShape(10.dp),color=MaterialTheme.colorScheme.surface) {
                                            Text("↪ " + (source?.displayText(me) ?: "Original unavailable"),Modifier.padding(8.dp),
                                                maxLines=2,style=MaterialTheme.typography.bodySmall)
                                        }
                                        Spacer(Modifier.height(6.dp))
                                    }
                                    if (message.deleted) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Block, null, Modifier.size(16.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Spacer(Modifier.width(6.dp))
                                            Text(message.displayText(me), fontStyle = FontStyle.Italic,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    } else Text(message.message, color = if (mine) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurface)
                                    if(message.reactions.isNotEmpty()) Text(message.reactions.values.joinToString(" "))
                                    if(message.status=="Failed") Row {
                                        TextButton(onClick={ action("retry",items=listOf(message)) }) { Text("Retry") }
                                        TextButton(onClick={ action("discard",items=listOf(message)) }) { Text("Discard") }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                                        if(message.starred) Text("★  ")
                                        if(message.edited) Text("Edited  ",style=MaterialTheme.typography.labelSmall)
                                        if(message.status!="") Text(message.status+"  ",style=MaterialTheme.typography.labelSmall)
                                        Text(clock.format(moment),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (mine && !message.deleted && message.status=="") {
                                            Spacer(Modifier.width(5.dp))
                                            val state = message.receiptState()
                                            val icon = if (state == ReceiptState.SENT) Icons.Default.Check else Icons.Default.DoneAll
                                            val label = when (state) {
                                                ReceiptState.SENT -> "Sent"
                                                ReceiptState.DELIVERED -> "Delivered"
                                                ReceiptState.READ -> "Read"
                                            }
                                            Icon(icon, contentDescription = label, modifier = Modifier.size(17.dp),
                                                tint = if (message.receiptState() == ReceiptState.READ) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if(canLoad) item {
                    Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
                        TextButton(onClick={ moreRemote=false; limit+=50 }) { Text("Load earlier messages") }
                    }
                }
            }
            if(replyId!="" || editId!="") Row(Modifier.fillMaxWidth().padding(horizontal=14.dp),
                verticalAlignment=Alignment.CenterVertically) {
                Text(if(editId!="") "Editing message" else "↪ "+(byId[replyId]?.displayText(me) ?: "Original unavailable"),
                    Modifier.weight(1f),maxLines=2,color=MaterialTheme.colorScheme.primary)
                TextButton(onClick={ clearMode() }) { Text("Cancel") }
            }
            Row(Modifier.fillMaxWidth().imePadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { toolsOpen = true },
                    enabled = !sending && chosen.none { it.deleted || it.status.isNotBlank() }) {
                    Icon(Icons.Default.AutoAwesome, "Chat tools", tint = MaterialTheme.colorScheme.primary)
                }
                TextField(
                    value = messageText, enabled = !sending,
                    onValueChange = { messageText = it.take(4000); typedAt = android.os.SystemClock.elapsedRealtime() },
                    placeholder = { Text("Message") },
                    modifier = Modifier.weight(1f), maxLines = 4,
                    shape = RoundedCornerShape(26.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    )
                )
                Spacer(Modifier.width(8.dp))
                val active = !sending && messageText.isNotBlank()
                val schedule: (() -> Unit)? = if (editId.isEmpty()) ({
                    baseViewModel.setTyping(me, receiverPhoneNumber, false)
                    workspaceDraft = WorkspaceItem(
                        me, Kind.SEND, messageText.trim(), receiverPhoneNumber,
                        peer?.name.orEmpty(), replyId, due = System.currentTimeMillis() + 1800000L
                    )
                }) else null
                val palette = MaterialTheme.colorScheme
                Box(
                    modifier = Modifier.size(48.dp).clip(CircleShape)
                        .background(if (active) palette.primary else palette.surfaceVariant)
                        .combinedClickable(
                            enabled = active,
                            onLongClickLabel = if (schedule != null) "Schedule message" else null,
                            onLongClick = schedule,
                            onClick = {
                                baseViewModel.setTyping(me, receiverPhoneNumber, false)
                                if(editId=="") action("send",messageText)
                                else byId[editId]?.let { action("edit",messageText,listOf(it)) }
                                    ?: scope.launch { snackbar.showSnackbar("Load the original message first") }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, if (editId.isEmpty()) "Send message" else "Save edit",
                        tint = if (active) palette.onPrimary else palette.onSurfaceVariant)
                }
            }
        }
    }
}
