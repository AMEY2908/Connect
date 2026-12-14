package com.example.whatsAppClone.homescreen
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.example.whatsAppClone.navigation.Routes
import com.example.whatsAppClone.viewmodels.BaseViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Homescreen(navHostController: NavHostController, homeBaseViewModel: BaseViewModel) {
    val state by homeBaseViewModel.directory.collectAsState()
    var search by remember { mutableStateOf("") }
    DisposableEffect(homeBaseViewModel) { homeBaseViewModel.startDirectory(); onDispose { homeBaseViewModel.stopDirectory() } }
    Scaffold(topBar = { TopAppBar(title = { Text("Connect") }, actions = { TextButton(onClick = { navHostController.navigate(Routes.SettingScreen) }) { Text("Settings") } }) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 16.dp)) {
            Text("Chats", style = MaterialTheme.typography.headlineMedium)
            Text("Select a registered user to start or reopen a conversation.", style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(search, { search = it }, label = { Text("Search by name or phone") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
            when {
                state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                state.error != null -> Column(Modifier.padding(16.dp)) { Text("Unable to load users: ${state.error}"); Button(onClick = { homeBaseViewModel.refresh() }) { Text("Retry") } }
                else -> {
                    val users = state.users.filter { it.name.orEmpty().contains(search, true) || it.phoneNumber.orEmpty().contains(search) }
                    if (users.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(if (search.isBlank()) "No other users yet. Register a second account." else "No matching users") }
                    else LazyColumn { items(users, key = { it.userId.orEmpty() }) { user ->
                        Row(Modifier.fillMaxWidth().clickable { user.userId?.let { navHostController.navigate(Routes.ChatScreen.createRoutes(it)) } }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(48.dp)) { Box(contentAlignment = Alignment.Center) { Text(user.name.orEmpty().take(1).uppercase().ifBlank { "?" }) } }
                            Column(Modifier.padding(start = 12.dp).weight(1f)) { Text(user.name.orEmpty().ifBlank { "User" }, style = MaterialTheme.typography.titleMedium); Text("Open conversation", style = MaterialTheme.typography.bodySmall) }
                        }
                        HorizontalDivider()
                    } }
                }
            }
        }
    }
}
