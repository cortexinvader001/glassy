package com.glass.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glass.launcher.assistant.ActionStatus
import com.glass.launcher.assistant.AssistantAction
import com.glass.launcher.assistant.ChatMessage
import com.glass.launcher.assistant.ChatRole
import kotlinx.coroutines.delay

/** Glass input bar + chat card shown when you swipe down on the home screen. */
@Composable
fun AssistantPanel(
    messages: List<ChatMessage>,
    busy: Boolean,
    hasKeys: Boolean,
    searchOpen: Boolean,
    onSend: (String) -> Unit,
    onConfirm: (ChatMessage) -> Unit,
    onDismissActions: (ChatMessage) -> Unit,
    onClear: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var input by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    // Open the keyboard as soon as the bar is fully revealed.
    LaunchedEffect(searchOpen) {
        if (searchOpen) {
            delay(60)
            try { focus.requestFocus() } catch (e: Exception) { /* not attached yet */ }
            keyboard?.show()
        }
    }

    fun submit() {
        if (input.isNotBlank() && !busy) {
            onSend(input)
            input = ""
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp)
            .padding(top = 14.dp),
    ) {
        GlassSurface(
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(27.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(Modifier.padding(start = 18.dp, end = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White.copy(0.85f), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                GlassField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = "Ask anything…",
                    modifier = Modifier.weight(1f),
                    imeAction = ImeAction.Send,
                    onImeAction = { submit() },
                    focusRequester = focus,
                )
                val canSend = input.isNotBlank() && !busy
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (canSend) 0.28f else 0.10f))
                        .clickable(enabled = canSend) { submit() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.ArrowUpward, "Send", tint = Color.White.copy(if (canSend) 1f else 0.5f), modifier = Modifier.size(20.dp))
                }
            }
        }

        if (messages.isNotEmpty() || !hasKeys || busy) {
            Spacer(Modifier.height(12.dp))
            ChatCard(
                messages = messages,
                busy = busy,
                hasKeys = hasKeys,
                onConfirm = onConfirm,
                onDismissActions = onDismissActions,
                onClear = onClear,
                onOpenSettings = onOpenSettings,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}

@Composable
private fun ChatCard(
    messages: List<ChatMessage>,
    busy: Boolean,
    hasKeys: Boolean,
    onConfirm: (ChatMessage) -> Unit,
    onDismissActions: (ChatMessage) -> Unit,
    onClear: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, busy) {
        val last = listState.layoutInfo.totalItemsCount - 1
        if (last >= 0) listState.animateScrollToItem(last)
    }

    GlassSurface(
        modifier = modifier.fillMaxWidth().pointerInput(Unit) { detectTapGestures { } }, // taps inside don't close search
        shape = RoundedCornerShape(30.dp),
        strength = 1.2f,
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!hasKeys) {
                item(key = "no_keys") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassText("Add an API key to turn on the assistant.", size = 14.sp, maxLines = 3)
                        PillButton("Open settings", onClick = onOpenSettings)
                    }
                }
            }
            items(messages, key = { it.id }) { m -> MessageRow(m, onConfirm, onDismissActions) }
            if (busy) {
                item(key = "busy") { MiniText("thinking…", size = 12.sp, color = Color.White.copy(0.7f)) }
            }
            if (messages.isNotEmpty() && !busy) {
                item(key = "clear") {
                    Box(Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClear).padding(vertical = 4.dp)) {
                        MiniText("clear chat", size = 11.sp, color = Color.White.copy(0.55f))
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageRow(m: ChatMessage, onConfirm: (ChatMessage) -> Unit, onDismiss: (ChatMessage) -> Unit) {
    when (m.role) {
        ChatRole.USER -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White.copy(alpha = 0.20f))
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) { GlassText(m.text, size = 14.sp, maxLines = 20) }
        }
        ChatRole.ERROR -> GlassText(m.text, size = 13.sp, color = Color(0xFFFF9E9E), maxLines = 12)
        ChatRole.ASSISTANT -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (m.text.isNotBlank()) GlassText(m.text, size = 15.sp, maxLines = 80)
            m.actions.forEach { ActionRow(it) }
            when (m.status) {
                ActionStatus.AWAITING -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton("Confirm") { onConfirm(m) }
                    PillButton("Dismiss") { onDismiss(m) }
                }
                ActionStatus.DISMISSED -> MiniText("dismissed", size = 11.sp, color = Color.White.copy(0.55f))
                else -> Unit
            }
            m.note?.let { GlassText(it, size = 12.sp, color = Color.White.copy(0.65f), maxLines = 6) }
        }
    }
}

@Composable
private fun ActionRow(action: AssistantAction) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.12f))
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) { GlassText(action.describe(), size = 13.sp, maxLines = 3) }
}
