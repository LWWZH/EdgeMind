package com.lwwzh.edgemind.core.data

import android.content.Context
import com.lwwzh.edgemind.R
import com.lwwzh.edgemind.core.localizedString
import com.lwwzh.edgemind.core.model.AttachmentKind
import com.lwwzh.edgemind.core.model.AttachmentRef
import com.lwwzh.edgemind.core.model.ChatMessage
import com.lwwzh.edgemind.core.model.Role
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class ChatSession(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val modelPath: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val messages: List<ChatMessage> = emptyList(),
)

/**
 * Chat history persistence as a single JSON document in internal storage.
 *
 * Deliberately dependency-light for v1 (no annotation-processing database);
 * the [ChatSession] model maps cleanly onto Room tables later if history grows.
 */
class ChatRepository(context: Context) {

    private val appContext: Context = context.applicationContext

    private val file: File = File(appContext.filesDir, "chats.json")

    private val _sessions = MutableStateFlow<List<ChatSession>>(emptyList())
    val sessions: StateFlow<List<ChatSession>> = _sessions.asStateFlow()

    suspend fun load() {
        withContext(Dispatchers.IO) {
            if (!file.isFile) {
                _sessions.value = emptyList()
                return@withContext
            }
            runCatching {
                val root = JSONObject(file.readText())
                val array = root.optJSONArray("sessions") ?: JSONArray()
                val loaded = (0 until array.length()).map { i ->
                    val obj = array.getJSONObject(i)
                    val msgs = obj.optJSONArray("messages") ?: JSONArray()
                    ChatSession(
                        id = obj.getString("id"),
                        title = obj.optString("title", appContext.localizedString(R.string.chat_new_chat)),
                        modelPath = obj.optString("modelPath").ifBlank { null },
                        createdAtMillis = obj.optLong("createdAt", 0L),
                        updatedAtMillis = obj.optLong("updatedAt", 0L),
                        messages = (0 until msgs.length()).map { j ->
                            val m = msgs.getJSONObject(j)
                            ChatMessage(
                                role = Role.fromWire(m.optString("role", "user")),
                                content = m.optString("content", ""),
                                timestampMillis = m.optLong("ts", 0L),
                                attachments = parseAttachments(m.optJSONArray("attachments")),
                                tokensPerSecond = if (m.has("tps") && !m.isNull("tps")) m.optDouble("tps").toFloat() else null,
                                generatedTokens = if (m.has("tokens") && !m.isNull("tokens")) m.optInt("tokens") else null,
                            )
                        },
                    )
                }
                _sessions.value = loaded.sortedByDescending { it.updatedAtMillis }
            }.onFailure {
                _sessions.value = emptyList()
            }
        }
    }

    private fun parseAttachments(array: JSONArray?): List<AttachmentRef> {
        if (array == null) return emptyList()
        return (0 until array.length()).map { i ->
            val a = array.getJSONObject(i)
            AttachmentRef(
                id = a.optString("id"),
                fileName = a.optString("name", "attachment"),
                mimeType = a.optString("mime", "application/octet-stream"),
                kind = AttachmentKind.fromWire(a.optString("kind", "file")),
                path = a.optString("path"),
                sizeBytes = a.optLong("size", 0L),
                extractedText = if (a.has("text") && !a.isNull("text")) a.optString("text") else null,
            )
        }
    }

    suspend fun createSession(modelPath: String?): ChatSession {
        val session = ChatSession(title = appContext.localizedString(R.string.chat_new_chat), modelPath = modelPath)
        updateSessions { listOf(session) + it }
        return session
    }

    suspend fun saveSession(session: ChatSession) {
        updateSessions { list ->
            val updated = session.copy(updatedAtMillis = System.currentTimeMillis())
            (listOf(updated) + list.filter { it.id != updated.id })
                .sortedByDescending { it.updatedAtMillis }
        }
    }

    suspend fun deleteSession(id: String) {
        updateSessions { list -> list.filter { it.id != id } }
    }

    suspend fun clearMessages(id: String) {
        val target = _sessions.value.firstOrNull { it.id == id } ?: return
        saveSession(target.copy(messages = emptyList(), title = appContext.localizedString(R.string.chat_new_chat)))
    }

    private suspend fun updateSessions(transform: (List<ChatSession>) -> List<ChatSession>) {
        val next = transform(_sessions.value)
        _sessions.value = next
        withContext(Dispatchers.IO) {
            runCatching {
                val array = JSONArray()
                next.forEach { session ->
                    val obj = JSONObject()
                    obj.put("id", session.id)
                    obj.put("title", session.title)
                    obj.put("modelPath", session.modelPath ?: "")
                    obj.put("createdAt", session.createdAtMillis)
                    obj.put("updatedAt", session.updatedAtMillis)
                    val msgs = JSONArray()
                    session.messages.forEach { msg ->
                        val m = JSONObject()
                        m.put("role", msg.role.wire)
                        m.put("content", msg.content)
                        m.put("ts", msg.timestampMillis)
                        if (msg.tokensPerSecond != null) m.put("tps", msg.tokensPerSecond.toDouble())
                        if (msg.generatedTokens != null) m.put("tokens", msg.generatedTokens)
                        if (msg.attachments.isNotEmpty()) {
                            val atts = JSONArray()
                            msg.attachments.forEach { att ->
                                val a = JSONObject()
                                a.put("id", att.id)
                                a.put("name", att.fileName)
                                a.put("mime", att.mimeType)
                                a.put("kind", att.kind.wire)
                                a.put("path", att.path)
                                a.put("size", att.sizeBytes)
                                if (att.extractedText != null) a.put("text", att.extractedText)
                                atts.put(a)
                            }
                            m.put("attachments", atts)
                        }
                        msgs.put(m)
                    }
                    obj.put("messages", msgs)
                    array.put(obj)
                }
                val root = JSONObject()
                root.put("sessions", array)
                val tmp = File(file.parentFile, "chats.json.tmp")
                tmp.writeText(root.toString())
                if (!tmp.renameTo(file)) {
                    file.writeText(root.toString())
                    tmp.delete()
                }
            }
        }
    }
}
