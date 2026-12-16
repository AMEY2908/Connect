package com.example.whatsAppClone.homescreen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.example.whatsAppClone.data.ConversationPreview
import com.example.whatsAppClone.navigation.Routes
import com.example.whatsAppClone.viewmodels.BaseViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Homescreen(navHostController: NavHostController, homeBaseViewModel: BaseViewModel) {
    val state by homeBaseViewModel.directory.collectAsState()
    var search by rememberSaveable { mutableStateOf("") }
    var onlyUnread by rememberSaveable { mutableStateOf(false) }
    var previews by remember { mutableStateOf<List<ConversationPreview>>(emptyList()) }
    val me = homeBaseViewModel.currentUid()
    var tab by rememberSaveable { mutableStateOf(0) }
    val chatListState = rememberLazyListState()

    DisposableEffect(homeBaseViewModel) {
        homeBaseViewModel.startDirectory()
        onDispose { homeBaseViewModel.stopDirectory() }
    }
    val ids = remember(state.users) { state.users.mapNotNull { it.userId }.sorted() }
    DisposableEffect(me, ids) {
        previews = emptyList()
        if (me.isBlank() || ids.isEmpty()) onDispose {}
        else {
            val stop = homeBaseViewModel.observePreviews(me, state.users,
                callback = { previews = it }, onError = { /* Directory error remains visible in state. */ })
            onDispose { stop() }
        }
    }
    var showNewChat by remember { mutableStateOf(false) }
    val viewRows = previews.filter {
        (it.user.name.orEmpty().contains(search, ignoreCase = true) || it.user.phoneNumber.orEmpty().contains(search)) &&
            (!onlyUnread || it.unreadCount > 0)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(listOf("Connect", "Updates", "Groups", "Calls")[tab], style = MaterialTheme.typography.headlineSmall) },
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
            BottomNavigation(selectedItem = tab) { tab = it }
        },
        floatingActionButton = {
            if (tab == 0) FloatingActionButton(onClick = { showNewChat = true }, containerColor = MaterialTheme.colorScheme.primary) {
                Icon(Icons.Default.AddComment, "New chat", tint = MaterialTheme.colorScheme.onPrimary)
            }
        }
    ) { padding ->
        if (tab != 0) {
            ConnectTabEmpty(tab, Modifier.padding(padding))
        } else Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 16.dp)) {
            Text("Chats", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(search, { search = it }, placeholder = { Text("Search people or chats") },
                singleLine = true, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            FilterChip(selected = onlyUnread, onClick = { onlyUnread = !onlyUnread }, label = { Text("Unread") })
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
                    Text(if (onlyUnread) "No unread chats" else "No matching chats")
                }
                else -> LazyColumn(state = chatListState, contentPadding = PaddingValues(bottom = 96.dp)) {
                    items(viewRows, key = { it.user.userId.orEmpty() }) { row ->
                        ConversationRow(row, homeBaseViewModel) {
                            row.user.userId?.let { navHostController.navigate(Routes.ChatScreen.createRoutes(it)) }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    }
                }
            }
        }
    }
    if (showNewChat) {
        var contactSearch by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewChat = false },
            title = { Text("New chat") },
            text = {
                Column {
                    OutlinedTextField(contactSearch, { contactSearch = it },
                        placeholder = { Text("Find contact") }, singleLine = true)
                    Spacer(Modifier.height(10.dp))
                    LazyColumn(Modifier.heightIn(max = 350.dp)) {
                        items(state.users.filter { it.name.orEmpty().contains(contactSearch, true) ||
                            it.phoneNumber.orEmpty().contains(contactSearch) },
                            key = { it.userId.orEmpty() }) { user ->
                            TextButton(onClick = {
                                showNewChat = false
                                user.userId?.let { navHostController.navigate(Routes.ChatScreen.createRoutes(it)) }
                            }, modifier = Modifier.fillMaxWidth()) {
                                Text(user.name?.takeIf { it.isNotBlank() } ?: "Contact")
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showNewChat = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun ConversationRow(item: ConversationPreview, vm: BaseViewModel, onClick: () -> Unit) {
    val user = item.user
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        val bitmap = remember(user.profileImage) { user.profileImage?.let { vm.base64ToBitmap(it) } }
        if (bitmap != null) {
            Image(bitmap = bitmap.asImageBitmap(), contentDescription = "${user.name} profile",
                modifier = Modifier.size(54.dp).clip(CircleShape), contentScale = ContentScale.Crop)
        } else Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(54.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Text(user.name.orEmpty().take(1).uppercase().ifBlank { "?" },
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    style = MaterialTheme.typography.titleLarge)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(user.name?.takeIf { it.isNotBlank() } ?: "Contact", style = MaterialTheme.typography.titleMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.lastMessage?.message ?: "Start a conversation", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            item.lastMessage?.timeStamp?.takeIf { it > 0L }?.let {
                Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(it)),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            }
            if (item.unreadCount > 0) {
                Spacer(Modifier.height(6.dp))
                Badge(containerColor = MaterialTheme.colorScheme.primary) {
                    Text(if (item.unreadCount > 99) "99+" else item.unreadCount.toString(), color = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
    }
}
