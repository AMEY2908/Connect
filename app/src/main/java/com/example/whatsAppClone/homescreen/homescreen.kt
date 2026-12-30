package com.example.whatsAppClone.homescreen

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.ui.graphics.graphicsLayer
import com.example.whatsAppClone.data.PinnedChat
import kotlin.math.abs
import androidx.activity.compose.LocalActivity
import com.example.whatsAppClone.workspace.WorkspaceScreen
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.graphics.Brush
import com.example.whatsAppClone.ui.theme.LocalTitleAccent
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import com.example.whatsAppClone.ui.theme.LocalDisplay
import com.example.whatsAppClone.viewmodels.displayText
import com.example.whatsAppClone.data.MessageStore
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.platform.LocalFocusManager
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.example.whatsAppClone.data.ConversationPreview
import com.example.whatsAppClone.navigation.Routes
import com.example.whatsAppClone.viewmodels.BaseViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val homeTitles = listOf("Connect", "Workspace", "Starred", "People")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Homescreen(navHostController: NavHostController, homeBaseViewModel: BaseViewModel) {
    val state by homeBaseViewModel.directory.collectAsState()
    var search by rememberSaveable { mutableStateOf("") }
    val previews = homeBaseViewModel.previews
    val presence by homeBaseViewModel.presence.collectAsState()
    val connected by homeBaseViewModel.connected.collectAsState()
    val me = homeBaseViewModel.currentUid()
    var unread by rememberSaveable { mutableStateOf(false) }
    val activity = LocalActivity.current
    val initialPage = remember {
        if (activity?.intent?.getBooleanExtra("openWorkspace", false) == true) 1 else 0
    }
    LaunchedEffect(activity) { activity?.intent?.removeExtra("openWorkspace") }
    val pager = rememberPagerState(initialPage = initialPage, pageCount = { homeTitles.size })
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val tab = pager.currentPage
    val chatListState = rememberLazyListState()

    // Keep the search query, but dismiss its keyboard when leaving Chats.
    LaunchedEffect(tab) {
        focus.clearFocus()
    }

    val ids = remember(state.users) { state.users.mapNotNull { it.userId }.sorted() }
    DisposableEffect(me, ids) {
        if (me.isBlank() || ids.isEmpty()) onDispose {}
        else {
            val stop = homeBaseViewModel.observePreviews(me, state.users,
                callback = { homeBaseViewModel.previews = it }, onError = { /* Directory error remains visible in state. */ })
            onDispose { stop() }
        }
    }
    var showNewChat by rememberSaveable { mutableStateOf(false) }
    val contacts = remember(state.users) { state.users.associateBy { it.userId } }
    val currentRows = remember(previews, contacts) {
        previews.map { row -> contacts[row.user.userId]?.let { row.copy(user = it) } ?: row }
    }
    val tools = MessageStore.get(LocalContext.current).tools()
    val pins by remember(me) { tools.pins(me) }.collectAsState(initial = emptyList())
    val pinSet = remember(pins) { pins.toSet() }
    val previewsEnabled = LocalDisplay.current.previews
    var failedPin by remember { mutableStateOf(false) }
    val viewRows = remember(currentRows, search, unread, pinSet, previewsEnabled) {
        currentRows.filter { row ->
            val text = row.lastMessage?.takeUnless { it.deleted }?.message
            val match = row.user.matchesSearch(search.trim()) ||
                (previewsEnabled && text?.contains(search.trim(), ignoreCase = true) == true)
            match && (!unread || row.unreadCount > 0)
        }.sortedByDescending { it.user.userId in pinSet }
    }
    fun online(uid: String?) = connected == true && presence[uid]?.online == true
    fun openChat(uid: String) {
        focus.clearFocus()
        showNewChat = false
        navHostController.navigate(Routes.ChatScreen.createRoutes(uid))
    }

    if (showNewChat) {
        BackHandler { showNewChat = false }
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("New chat") },
                    navigationIcon = {
                        IconButton(onClick = { showNewChat = false }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to chats")
                        }
                    }
                )
            }
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                ContactDirectory(state.users, homeBaseViewModel, ::online, ::openChat)
            }
        }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { AnimatedContent(homeTitles[tab], label = "Page title") { title ->
                    Text(title, style = if (title != "Connect") MaterialTheme.typography.headlineSmall
                        else MaterialTheme.typography.headlineMedium.copy(brush = Brush.linearGradient(LocalTitleAccent.current)))
                } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                actions = {
                    IconButton(onClick = { navHostController.navigate(Routes.UserProfileScreen) }) {
                        Icon(Icons.Default.Person, contentDescription = "Profile")
                    }
                    IconButton(onClick = { navHostController.navigate(Routes.SettingScreen) }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                }
            )
        },
        bottomBar = {
            BottomNavigation(selectedItem = tab) { destination ->
                if (destination != pager.currentPage || pager.isScrollInProgress) {
                    scope.launch { pager.animateScrollToPage(destination, animationSpec = tween(280)) }
                }
            }
        }
    ) { padding ->
        HorizontalPager(
            state = pager,
            beyondViewportPageCount = 1,
            modifier = Modifier.padding(padding).fillMaxSize()
        ) { page ->
            val pageStyle = Modifier.fillMaxSize().graphicsLayer {
                val offset = abs(pager.getOffsetDistanceInPages(page)).coerceAtMost(1f)
                alpha = 1f - 0.18f * offset
                scaleY = 1f - 0.025f * offset
            }
            Box(pageStyle) {
                if (page == 3) {
                    ContactDirectory(state.users, homeBaseViewModel, ::online, ::openChat)
                    return@Box
                }
                if (page == 1) {
                    key(me) { WorkspaceScreen(me, ::openChat) }
                    return@Box
                }
                if (page == 2) {
                    StarredPage(me, currentRows, ::openChat)
                    return@Box
                }
                Box(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                        if (failedPin) Text("Could not update pins. Try again.", color = MaterialTheme.colorScheme.error)
                        SearchField(search, "People or latest message") { search = it }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(!unread, { unread = false }, { Text("All") })
                            val count = currentRows.count { it.unreadCount > 0 }
                            FilterChip(unread, { unread = true }, { Text(if (count == 0) "Unread" else "Unread · $count") })
                        }
                        when {
                            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                            state.error != null -> Column(Modifier.padding(16.dp)) {
                                Text("Unable to load chats: ${state.error}")
                                Button(onClick = { homeBaseViewModel.refresh() }) { Text("Retry") }
                            }
                            state.users.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("No other users yet. Register another account to chat.")
                            }
                            viewRows.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(when { search.isNotBlank() -> "No matching chats"; unread -> "No unread chats"; else -> "Loading chats…" })
                            }
                            else -> LazyColumn(state = chatListState, contentPadding = PaddingValues(bottom = 96.dp)) {
                                val active = state.users.filter { online(it.userId) }
                                if (active.isNotEmpty() && search.isBlank() && !unread) item("online") { OnlineStrip(active, ::openChat) }
                                items(viewRows, key = { it.user.userId.orEmpty() }) { row ->
                                    val uid = row.user.userId.orEmpty()
                                    val pinned = uid in pinSet
                                    ConversationRow(row, me, online(uid), Modifier.animateItem(), pinned, togglePin = {
                                        scope.launch {
                                            val chat = PinnedChat(me, uid)
                                            try {
                                                if (pinned) tools.unpin(chat) else tools.pin(chat)
                                                failedPin = false
                                            } catch (e: android.database.SQLException) { failedPin = true }
                                        }
                                    }) {
                                        row.user.userId?.let(::openChat)
                                    }
                                }
                            }
                        }
                    }
                    FloatingActionButton(
                        onClick = { focus.clearFocus(); showNewChat = true },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                        containerColor = MaterialTheme.colorScheme.primary
                    ) {
                        Icon(Icons.Default.AddComment, "New chat", tint = MaterialTheme.colorScheme.onPrimary)
                    }
                }
            }
        }
    }
}

private fun ChatList.matchesSearch(query: String): Boolean =
    query.isBlank() || name.orEmpty().contains(query, ignoreCase = true)

@Composable
private fun SearchField(value: String, hint: String, onChange: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    TextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        shape = RoundedCornerShape(28.dp),
        leadingIcon = { Icon(Icons.Default.Search, null) },
        placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingIcon = if (value.isEmpty()) null else {
            { IconButton(onClick = { onChange("") }) { Icon(Icons.Default.Close, "Clear search") } }
        },
        colors = TextFieldDefaults.colors(
            unfocusedContainerColor = colors.surfaceVariant,
            focusedContainerColor = colors.surfaceVariant,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent
        )
    )
}

@Composable
private fun ContactDirectory(users: List<ChatList>, vm: BaseViewModel, online: (String?) -> Boolean, open: (String) -> Unit) {
    val directory by vm.directory.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    val matches = remember(users, query) {
        users.filter { !it.userId.isNullOrBlank() && it.matchesSearch(query.trim()) }
            .sortedBy { it.name.orEmpty().lowercase() }
    }
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp)) {
        SearchField(query, "Search by name") { query = it }
        when {
            directory.loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
            directory.error != null -> {
                Text("Could not load contacts", Modifier.padding(vertical = 12.dp))
                TextButton(onClick = { vm.refresh() }) { Text("Retry") }
            }
            matches.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (query.isBlank()) "No other people on Connect yet." else "No matching contacts")
            }
            else -> {
                Text(if (query.isBlank()) "People on Connect" else "Search results",
                    Modifier.padding(vertical = 10.dp), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary)
                LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                    items(matches, key = { it.userId.orEmpty() }) { user ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            onClick = { user.userId?.let(open) }
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Avatar(user.name, user.profileImage, 52.dp, online = online(user.userId))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(user.name.orEmpty().ifBlank { "Contact" },
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(user.status.orEmpty().ifBlank { "Start a conversation" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Icon(Icons.Default.AddComment, null, Modifier.padding(start = 8.dp).size(20.dp),
                                    tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun OnlineStrip(people: List<ChatList>, open: (String) -> Unit) {
    Column(Modifier.padding(top = 10.dp, bottom = 6.dp)) {
        Text("Online now", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(people, key = { it.userId.orEmpty() }) { user ->
                Column(Modifier.width(64.dp).clip(RoundedCornerShape(16.dp)).clickable { user.userId?.let(open) },
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Avatar(user.name, user.profileImage, 60.dp, online = true, ring = true)
                    Text(user.name.orEmpty().ifBlank { "Contact" }, Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ConversationRow(
    item: ConversationPreview, me: String, online: Boolean = false, modifier: Modifier = Modifier,
    pinned: Boolean = false, togglePin: (() -> Unit)? = null, onClick: () -> Unit
) {
    val user = item.user
    val colors = MaterialTheme.colorScheme
    val unread = item.unreadCount > 0
    var menu by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .combinedClickable(onClick = onClick, onLongClickLabel = if (togglePin != null) "Chat options" else null,
                onLongClick = togglePin?.let { { menu = true } })
            .padding(vertical = 11.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Avatar(user.name, user.profileImage, 54.dp, online = online)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(user.name?.takeIf { it.isNotBlank() } ?: "Contact", style = MaterialTheme.typography.titleMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                val message = item.lastMessage
                val preview = when {
                    message == null -> "Start a conversation"
                    !LocalDisplay.current.previews -> "Message preview hidden"
                    message.senderUid == me && !message.deleted -> "You: " + message.message
                    else -> message.displayText(me)
                }
                Text(preview, style = MaterialTheme.typography.bodyMedium,
                    fontStyle = if (message?.deleted == true) FontStyle.Italic else FontStyle.Normal,
                    fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (unread) colors.onSurface else colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                item.lastMessage?.timeStamp?.takeIf { it > 0L }?.let {
                    Text(rowTime(it, System.currentTimeMillis(), ZoneId.systemDefault()),
                        color = if (unread) colors.primary else colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.heightIn(min = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (pinned) Icon(Icons.Default.PushPin, "Pinned", Modifier.size(15.dp), tint = colors.onSurfaceVariant)
                    if (unread) Badge(Modifier.padding(start = 6.dp), containerColor = colors.primary) {
                        Text(if (item.unreadCount > 99) "99+" else item.unreadCount.toString(), color = colors.onPrimary)
                    }
                }
            }
        }
        if (togglePin != null) DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(text = { Text(if (pinned) "Unpin chat" else "Pin chat") },
                leadingIcon = { Icon(Icons.Default.PushPin, null) }, onClick = { menu = false; togglePin() })
        }
    }
}

// A bare clock time is misleading once the message is from another day.
internal fun rowTime(at: Long, now: Long, zone: ZoneId): String {
    val sent = Instant.ofEpochMilli(at).atZone(zone)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return when (sent.toLocalDate()) {
        today -> DateTimeFormatter.ofPattern("HH:mm").format(sent)
        today.minusDays(1) -> "Yesterday"
        else -> DateTimeFormatter.ofPattern("d MMM").format(sent)
    }
}

@Composable
private fun StarredPage(
    me: String, previews: List<ConversationPreview>, open: (String) -> Unit
) {
    val context = LocalContext.current
    val saved by remember(me) {
        MessageStore.get(context).dao().savedMessages(me).map { entries ->
            entries.mapNotNull { entry ->
                val message = entry.decode()
                if (message.deleted) null else entry.peer to message
            }
        }.flowOn(Dispatchers.Default)
    }.collectAsState(initial = emptyList())
    val contacts = previews.associateBy { it.user.userId }
    val rows = saved.mapNotNull { (uid, message) ->
        contacts[uid]?.copy(lastMessage = message, unreadCount = 0)
    }
    val hint = "Saved on this device · Tap to open the conversation"
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text(hint, Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (rows.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Long-press a message and tap Star to save it here.")
            }
        } else LazyColumn {
            items(rows, key = { row -> row.user.userId.orEmpty() + ":" + row.lastMessage?.id.orEmpty() }) { row ->
                ConversationRow(row, me) { row.user.userId?.let(open) }
            }
        }
    }
}
