package com.glass.launcher.assistant

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.glass.launcher.LauncherApp
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

enum class ChatRole { USER, ASSISTANT, ERROR }
enum class ActionStatus { NONE, AWAITING, DONE, DISMISSED }

data class ChatMessage(
    val id: Long,
    val role: ChatRole,
    val text: String,
    val actions: List<AssistantAction> = emptyList(),
    val status: ActionStatus = ActionStatus.NONE,
    val note: String? = null,
)

class AssistantViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as LauncherApp).container

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    private val _autoActions = MutableSharedFlow<AssistantAction>(extraBufferCapacity = 8)
    /** Navigation-only actions (open app / open settings page) that run without confirmation. */
    val autoActions: SharedFlow<AssistantAction> = _autoActions.asSharedFlow()

    private var nextId = 1L
    private fun append(m: ChatMessage) = _messages.update { it + m }

    fun send(input: String) {
        val text = input.trim()
        if (text.isEmpty() || _busy.value) return
        append(ChatMessage(nextId++, ChatRole.USER, text))
        _busy.value = true
        viewModelScope.launch {
            try {
                val prefs = container.settings.prefs.first()
                val history = _messages.value
                    .filter { it.role != ChatRole.ERROR }
                    .takeLast(12)
                    .map { (if (it.role == ChatRole.USER) "user" else "assistant") to it.text }
                val raw = container.ai.chat(prefs.aiBaseUrl, prefs.aiModel, listOf("system" to systemPrompt()) + history)
                val parsed = AssistantParser.parse(raw)
                val auto = parsed.actions.filter { !it.needsConfirm }
                val pending = parsed.actions.filter { it.needsConfirm }
                append(
                    ChatMessage(
                        id = nextId++,
                        role = ChatRole.ASSISTANT,
                        text = parsed.text,
                        actions = pending,
                        status = if (pending.isEmpty()) ActionStatus.NONE else ActionStatus.AWAITING,
                        note = parsed.warnings.joinToString("\n").ifBlank { null },
                    ),
                )
                auto.forEach { _autoActions.emit(it) }
            } catch (e: AiException) {
                append(ChatMessage(nextId++, ChatRole.ERROR, e.message ?: "Something went wrong."))
            } catch (e: Exception) {
                append(ChatMessage(nextId++, ChatRole.ERROR, "Something went wrong: ${e.message}"))
            } finally {
                _busy.value = false
            }
        }
    }

    fun markResolved(id: Long, done: Boolean, note: String?) {
        _messages.update { list ->
            list.map { if (it.id == id) it.copy(status = if (done) ActionStatus.DONE else ActionStatus.DISMISSED, note = note ?: it.note) else it }
        }
    }

    fun postError(text: String) = append(ChatMessage(nextId++, ChatRole.ERROR, text))

    fun clear() { _messages.value = emptyList() }

    private fun systemPrompt(): String {
        val now = ZonedDateTime.now()
        val stamp = now.format(DateTimeFormatter.ofPattern("EEEE, yyyy-MM-dd HH:mm")) + " (" + now.zone.id + ")"
        return """
You are the assistant built into an Android home-screen launcher. Be concise and friendly.
Current local date and time: $stamp.

Reply with ONE JSON object and nothing else:
{"reply": "<short plain-text answer, no markdown>", "actions": [ ... ]}

"actions" is optional (use [] when the user just asks a question). Allowed actions:
{"type":"open_app","name":"<app name>"}
{"type":"open_setting","page":"wifi|bluetooth|display|sound|battery|location|date|apps|airplane|network|general"}
{"type":"set_alarm","hour":<0-23>,"minute":<0-59>,"label":"<optional>","days":["mon","tue",...]}   (days optional = one-time)
{"type":"set_timer","seconds":<1-86400>,"label":"<optional>"}
{"type":"add_reminder","text":"<what to remind>","at":"yyyy-MM-ddTHH:mm"}   (local time, computed from the current time above)
{"type":"dock_add","name":"<app name>"}
{"type":"dock_remove","name":"<app name>"}
{"type":"launcher_setting","setting":"clock_24h|show_stats","value":true|false}

Rules:
- Only use the actions above. You cannot toggle Wi-Fi/Bluetooth/mobile data directly; use open_setting so the user can switch it.
- If a time or detail is ambiguous, ask a short question in "reply" and give no actions.
- In "reply", say what you are doing in one short sentence (e.g. "Setting an alarm for 6:30 AM.").
- For general questions, answer directly and briefly. If you are unsure or the answer may be out of date, say so.
""".trimIndent()
    }
}
