package com.example.whatsAppClone.homescreen

import android.util.LruCache
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.whatsAppClone.data.decodePhoto
import com.example.whatsAppClone.ui.theme.LocalAccent
import com.example.whatsAppClone.ui.theme.OnlineGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Decoded photos are reused across screens, so an avatar appears on the first frame.
private val decoded = object : LruCache<String, ImageBitmap>(12 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
}

private val letterColors = listOf(
    Color(0xFF2563EB), Color(0xFF0B7F86), Color(0xFFB4530A), Color(0xFFBE3455), Color(0xFF4D7C0F), Color(0xFF475A9A)
)

@Composable
internal fun Avatar(
    name: String?, photo: String?, size: Dp, modifier: Modifier = Modifier,
    online: Boolean = false, ring: Boolean = false
) {
    val label = name.orEmpty().trim()
    val image = key(photo) {
        produceState(photo?.let { decoded.get(it) }, photo) {
            if (value == null && !photo.isNullOrEmpty())
                value = withContext(Dispatchers.Default) { decodePhoto(photo)?.asImageBitmap() }?.also { decoded.put(photo, it) }
        }.value
    }
    val accent = LocalAccent.current
    val dot by animateFloatAsState(if (online) 1f else 0f, label = "Online")
    Box(modifier.size(size).semantics { if (online) contentDescription = "Online" }) {
        val frame = if (ring) Modifier.border(2.dp, Brush.linearGradient(accent), CircleShape).padding(4.dp) else Modifier
        if (image != null) Image(image, null, Modifier.fillMaxSize().then(frame).clip(CircleShape), contentScale = ContentScale.Crop)
        else {
            val color = letterColors[Math.floorMod(label.hashCode(), letterColors.size)]
            Box(Modifier.fillMaxSize().then(frame).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
                Text(label.take(1).uppercase().ifEmpty { "?" }, color = Color.White,
                    fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.4f).sp)
            }
        }
        Box(Modifier.align(Alignment.BottomEnd).size(size * 0.3f)
            .graphicsLayer { scaleX = dot; scaleY = dot; alpha = dot }
            .background(MaterialTheme.colorScheme.background, CircleShape).padding(2.dp)
            .background(OnlineGreen, CircleShape))
    }
}
