package com.example.whatsAppClone.homescreen

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

@Composable
fun BottomNavigation(selectedItem: Int, onClick: (Int) -> Unit) {
    val names = listOf("Chats", "Workspace", "Starred", "People")
    val icons = listOf(Icons.AutoMirrored.Filled.Chat, Icons.AutoMirrored.Filled.FactCheck, Icons.Default.Star, Icons.Default.Groups)
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        names.forEachIndexed { index, name ->
            NavigationBarItem(
                selected = selectedItem == index,
                onClick = { onClick(index) },
                icon = { Icon(icons[index], contentDescription = null) },
                label = { Text(name, maxLines = 1, style = MaterialTheme.typography.labelSmall) }
            )
        }
    }
}
