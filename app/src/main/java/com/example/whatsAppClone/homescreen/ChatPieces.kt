package com.example.whatsAppClone.homescreen

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.example.whatsAppClone.ui.theme.LocalAccent
import com.example.whatsAppClone.viewmodels.Message
import com.example.whatsAppClone.viewmodels.ReceiptState
import com.example.whatsAppClone.viewmodels.displayText
import com.example.whatsAppClone.viewmodels.receiptState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val GROUP_WINDOW = 5 * 60_000L

// Messages sent close together by one person read as a single thought.
internal fun Message.joins(other: Message?, zone: ZoneId): Boolean =
    other != null && other.senderUid == senderUid && kotlin.math.abs(other.timeStamp - timeStamp) <= GROUP_WINDOW &&
        Instant.ofEpochMilli(other.timeStamp).atZone(zone).toLocalDate() == Instant.ofEpochMilli(timeStamp).atZone(zone).toLocalDate()

internal fun lastSeenLabel(at: Long, now: Long, zone: ZoneId): String {
    val seen = Instant.ofEpochMilli(at).atZone(zone)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val time = DateTimeFormatter.ofPattern("HH:mm").format(seen)
    return when (seen.toLocalDate()) {
        today -> if (now - at < 60_000L) "last seen just now" else "last seen today at $time"
        today.minusDays(1) -> "last seen yesterday at $time"
        else -> "last seen " + DateTimeFormatter.ofPattern("d MMM, HH:mm").format(seen)
    }
}

internal fun dayLabel(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> DateTimeFormatter.ofPattern("d MMM yyyy").format(day)
}

@Composable
internal fun DayPill(text: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
        Text(text, Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
            .padding(horizontal = 12.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// A quiet dot grid keeps the conversation area from looking like an empty page.
@Composable
internal fun Modifier.chatBackdrop(): Modifier {
    val dot = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.09f)
    return drawBehind {
        val step = 22.dp.toPx()
        val radius = 1.1.dp.toPx()
        var y = step / 2
        while (y < size.height) {
            var x = step / 2
            while (x < size.width) { drawCircle(dot, radius, Offset(x, y)); x += step }
            y += step
        }
    }
}

@Composable
internal fun MessageBubble(
    message: Message, me: String, quoted: String?, first: Boolean, last: Boolean, time: String,
    retry: () -> Unit, discard: () -> Unit
) {
    val mine = message.senderUid == me
    val colors = MaterialTheme.colorScheme
    val accent = LocalAccent.current
    val screen = with(LocalDensity.current) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    var top by remember { mutableFloatStateOf(0f) }
    val near = 6.dp
    val far = 20.dp
    val shape = if (mine) RoundedCornerShape(far, if (first) far else near, if (last) far else near, far)
        else RoundedCornerShape(if (first) far else near, far, far, if (last) far else near)
    val filled = mine && !message.deleted
    val textColor = if (filled) Color.White else colors.onSurface
    val quiet = if (filled) Color.White.copy(alpha = 0.78f) else colors.onSurfaceVariant
    val fill = when {
        message.deleted -> Modifier.background(colors.background).border(1.dp, colors.outlineVariant, shape)
        // Paint every bubble from one screen-tall gradient, so the colour shifts as the chat scrolls.
        mine -> Modifier.onGloballyPositioned { top = it.positionInRoot().y }.drawBehind {
            drawRect(Brush.verticalGradient(accent, startY = -top, endY = screen - top))
        }
        else -> Modifier.background(colors.surfaceContainerHigh)
    }
    Column(Modifier.widthIn(max = 300.dp).clip(shape).then(fill).padding(horizontal = 12.dp, vertical = 8.dp)) {
        if (quoted != null) {
            Row(Modifier.height(IntrinsicSize.Min).clip(RoundedCornerShape(10.dp))
                .background(if (filled) Color.White.copy(alpha = 0.16f) else colors.surface)) {
                Box(Modifier.width(3.dp).fillMaxHeight().background(if (filled) Color.White else colors.primary))
                Text(quoted, Modifier.padding(horizontal = 9.dp, vertical = 6.dp), maxLines = 2,
                    color = quiet, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(6.dp))
        }
        val short = !message.deleted && message.message.length <= 24 && '\n' !in message.message
        if (short) Row(verticalAlignment = Alignment.Bottom) {
            Text(message.message, Modifier.weight(1f, fill = false), color = textColor, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.width(10.dp))
            Meta(message, mine, time, quiet)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (message.deleted) Icon(Icons.Default.Block, null, Modifier.padding(end = 6.dp).size(16.dp), tint = quiet)
                Text(message.displayText(me), color = if (message.deleted) quiet else textColor,
                    fontStyle = if (message.deleted) FontStyle.Italic else FontStyle.Normal,
                    style = if (message.deleted) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge)
            }
            Row(Modifier.align(Alignment.End).padding(top = 3.dp)) { Meta(message, mine, time, quiet) }
        }
        if (message.reactions.isNotEmpty()) Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            message.reactions.values.groupingBy { it }.eachCount().forEach { (emoji, count) ->
                Text(if (count > 1) "$emoji $count" else emoji, Modifier
                    .background(if (filled) Color.White.copy(alpha = 0.2f) else colors.surface, CircleShape)
                    .padding(horizontal = 8.dp, vertical = 3.dp), color = textColor, style = MaterialTheme.typography.labelMedium)
            }
        }
        if (message.status == "Failed") Row {
            val tint = ButtonDefaults.textButtonColors(contentColor = textColor)
            TextButton(onClick = retry, colors = tint) { Text("Retry") }
            TextButton(onClick = discard, colors = tint) { Text("Discard") }
        }
    }
}

@Composable
private fun Meta(message: Message, mine: Boolean, time: String, color: Color) {
    val style = MaterialTheme.typography.labelSmall
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (message.starred) Icon(Icons.Default.Star, "Starred", Modifier.size(12.dp), tint = color)
        if (message.edited) Text("Edited", style = style, color = color)
        if (message.status.isNotEmpty()) Text(message.status, style = style, color = color)
        Text(time, style = style, color = color)
        if (mine && !message.deleted && message.status.isEmpty()) {
            val state = message.receiptState()
            // Colour alone is hard to see on a coloured bubble, so read ticks are also fully opaque.
            Icon(if (state == ReceiptState.SENT) Icons.Default.Check else Icons.Default.DoneAll,
                when (state) {
                    ReceiptState.SENT -> "Sent"
                    ReceiptState.DELIVERED -> "Delivered"
                    ReceiptState.READ -> "Read"
                }, Modifier.size(16.dp), tint = if (state == ReceiptState.READ) Color(0xFF9CF5E6) else Color.White.copy(alpha = 0.6f))
        }
    }
}

@Composable
internal fun TypingBubble(name: String) {
    val pulse = rememberInfiniteTransition(label = "Typing")
    Row(Modifier.padding(start = 12.dp, bottom = 6.dp).semantics { contentDescription = "$name is typing" }
        .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(20.dp))
        .padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(3) { index ->
            val lift by pulse.animateFloat(0f, 1f, infiniteRepeatable(
                keyframes { durationMillis = 1100; 0f at 0; 1f at 220; 0f at 480; 0f at 1100 },
                initialStartOffset = StartOffset(index * 150)), label = "Dot")
            Box(Modifier.size(7.dp).graphicsLayer { translationY = -4.dp.toPx() * lift; alpha = 0.45f + 0.55f * lift }
                .background(MaterialTheme.colorScheme.primary, CircleShape))
        }
    }
}

@Composable
internal fun JumpToLatest(unseen: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    BadgedBox(modifier = modifier, badge = {
        if (unseen > 0) Badge(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
            Text(if (unseen > 99) "99+" else unseen.toString())
        }
    }) {
        Surface(onClick = onClick, shape = CircleShape, color = MaterialTheme.colorScheme.surface, shadowElevation = 4.dp) {
            Icon(Icons.Default.KeyboardArrowDown, "Go to latest message", Modifier.padding(9.dp),
                tint = MaterialTheme.colorScheme.primary)
        }
    }
}
