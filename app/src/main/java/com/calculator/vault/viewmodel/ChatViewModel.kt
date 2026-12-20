package com.calculator.vault.viewmodel

import android.content.Context
import android.net.Uri
import com.calculator.vault.core.E2eeCrypto
import com.calculator.vault.core.ImageUtils
import com.calculator.vault.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import java.security.PrivateKey
import javax.crypto.SecretKey

data class ChatUiState(
    val messages: List<PlainMessage> = emptyList(),
    val peerAccount: PhoneAccountDoc? = null,
    val safetyNumber: String = "",
    val isLoading: Boolean = true,
    val isSending: Boolean = false,
    val error: String? = null
)

class ChatController(
    private val conv: ThreadRecord,
    private val myIdentity: LocalIdentity,
    private val myAccount: PhoneAccountDoc,
    private val myPrivateKey: PrivateKey,
    private val repo: FirestoreRepository,
    private val sendReadReceipts: Boolean,
    private val scope: CoroutineScope,
    private val onPreviewUpdated: (CachedLastPreview) -> Unit,
    private val onMarkedSeen: (Long) -> Unit,
    private val onToast: (String) -> Unit
) {
    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private val peerHash = if (conv.isSelf) myIdentity.phoneHash
    else if (conv.aPhoneHash == myIdentity.phoneHash) conv.bPhoneHash else conv.aPhoneHash

    private val peerPublicKeySpki = if (conv.isSelf) myAccount.publicKeySpki
    else if (conv.aPhoneHash == myIdentity.phoneHash) conv.bPublicKey else conv.aPublicKey

    private var aesKey: SecretKey? = null
    private var messagesJob: Job? = null
    private var typingJob: Job? = null

    fun start() {
        scope.launch {
            runCatching {
                val derived = withContext(Dispatchers.Default) {
                    val key = E2eeCrypto.deriveConversationKey(myPrivateKey, peerPublicKeySpki, conv.id)
                    val safety = E2eeCrypto.computeSafetyNumber(myAccount.publicKeySpki, peerPublicKeySpki)
                    key to safety
                }
                aesKey = derived.first
                _state.update { it.copy(safetyNumber = derived.second) }

                if (!conv.isSelf) {
                    launch {
                        val peer = runCatching { repo.fetchPhoneAccountByHash(peerHash) }.getOrNull()
                        _state.update { it.copy(peerAccount = peer) }
                    }
                }

                messagesJob?.cancel()
                messagesJob = launch {
                    repo.observeMessages(conv.id).collect { cipherList ->
                        val key = aesKey ?: return@collect
                        val decrypted = withContext(Dispatchers.Default) {
                            cipherList
                                .filterNot { it.deletedFor.contains(myIdentity.phoneHash) }
                                .map { decryptCipherMessage(key, it) }
                        }
                        _state.update { it.copy(messages = decrypted, isLoading = false, error = null) }

                        val latest = decrypted.lastOrNull()
                        if (latest != null) {
                            val previewText = when {
                                latest.deletedForEveryone -> "تم حذف هذه الرسالة"
                                latest.msgType == "image" -> if (!latest.caption.isNullOrBlank()) "صورة: ${latest.caption}" else "صورة"
                                latest.msgType == "sticker" -> "ملصق ${latest.stickerEmoji.orEmpty()}"
                                else -> latest.text
                            }.take(90)
                            val atMs = if (latest.createdAtMs > 0L) latest.createdAtMs else System.currentTimeMillis()
                            onPreviewUpdated(
                                CachedLastPreview(
                                    text = previewText,
                                    senderHash = latest.senderHash,
                                    msgType = latest.msgType,
                                    atMs = atMs,
                                    isDeleted = latest.deletedForEveryone
                                )
                            )
                            onMarkedSeen(atMs)
                        }
                        if (sendReadReceipts && !conv.isSelf) {
                            repo.markConversationRead(conv, myIdentity.phoneHash)
                        }
                    }
                }
            }.onFailure { err ->
                _state.update { it.copy(isLoading = false, error = err.message ?: "تعذّر تهيئة مفتاح التشفير.") }
            }
        }
    }

    private fun decryptCipherMessage(key: SecretKey, cm: CipherMessage): PlainMessage {
        val decReactions = cm.reactions.mapNotNull { (userHash, packed) ->
            val emoji = E2eeCrypto.unpackEncryptedReaction(key, packed)
            if (emoji != null) userHash to emoji else null
        }.toMap()

        if (cm.deletedForEveryone) {
            return PlainMessage(
                id = cm.id,
                senderHash = cm.senderHash,
                msgType = "text",
                text = "",
                deletedForEveryone = true,
                deletedFor = cm.deletedFor,
                decryptedReactions = emptyMap(),
                ciphertext = cm.ciphertext,
                iv = cm.iv,
                createdAtMs = cm.createdAtMs,
                pending = cm.pending
            )
        }

        val rawJson = runCatching { E2eeCrypto.decryptMessageText(key, cm.ciphertext, cm.iv) }.getOrNull()
            ?: return PlainMessage(
                id = cm.id,
                senderHash = cm.senderHash,
                msgType = cm.msgType,
                text = "تعذّر فك تشفير الرسالة",
                decryptedReactions = decReactions,
                ciphertext = cm.ciphertext,
                iv = cm.iv,
                createdAtMs = cm.createdAtMs,
                pending = cm.pending,
                failedToDecrypt = true
            )

        return runCatching {
            val obj = JSONObject(rawJson)
            val type = obj.optString("type", cm.msgType)
            val reply = obj.optJSONObject("replyTo")?.let { r ->
                ReplyQuote(
                    id = r.optString("id"),
                    senderHash = r.optString("senderHash"),
                    senderName = r.optString("senderName"),
                    msgType = r.optString("msgType", "text"),
                    preview = r.optString("preview")
                )
            }
            val deleted = obj.optBoolean("deleted", false)
            PlainMessage(
                id = cm.id,
                senderHash = cm.senderHash,
                msgType = type,
                text = when (type) {
                    "text" -> obj.optString("text", "")
                    "image" -> obj.optString("caption", "")
                    "sticker" -> obj.optString("label", "")
                    else -> obj.optString("text", obj.optString("caption", "[محتوى]"))
                },
                caption = obj.optString("caption").takeIf { it.isNotEmpty() },
                mediaBase64 = if (type == "image") obj.optString("data").takeIf { it.isNotEmpty() } else null,
                mediaMime = obj.optString("mime").takeIf { it.isNotEmpty() },
                stickerEmoji = obj.optString("emoji").takeIf { it.isNotEmpty() },
                stickerLabel = obj.optString("label").takeIf { it.isNotEmpty() },
                stickerBg = obj.optString("bg").takeIf { it.isNotEmpty() },
                replyTo = reply,
                forwarded = obj.optBoolean("forwarded", false),
                edited = obj.optBoolean("edited", false) || cm.editedAtMs != null,
                editedAtMs = cm.editedAtMs,
                deletedForEveryone = deleted || cm.deletedForEveryone,
                deletedFor = cm.deletedFor,
                decryptedReactions = decReactions,
                ciphertext = cm.ciphertext,
                iv = cm.iv,
                createdAtMs = cm.createdAtMs,
                pending = cm.pending
            )
        }.getOrElse {
            PlainMessage(
                id = cm.id,
                senderHash = cm.senderHash,
                msgType = "text",
                text = rawJson,
                decryptedReactions = decReactions,
                ciphertext = cm.ciphertext,
                iv = cm.iv,
                createdAtMs = cm.createdAtMs,
                pending = cm.pending
            )
        }
    }

    private fun JSONObject.putReply(replyTo: ReplyQuote?) {
        if (replyTo != null) {
            put(
                "replyTo",
                JSONObject().apply {
                    put("id", replyTo.id)
                    put("senderHash", replyTo.senderHash)
                    put("senderName", replyTo.senderName)
                    put("msgType", replyTo.msgType)
                    put("preview", replyTo.preview.take(120))
                }
            )
        }
    }

    fun sendTypingPulse(active: Boolean) {
        if (conv.isSelf) return
        typingJob?.cancel()
        typingJob = scope.launch {
            repo.setTyping(conv, myIdentity.phoneHash, active)
            if (active) {
                delay(4000L)
                repo.setTyping(conv, myIdentity.phoneHash, false)
            }
        }
    }

    fun sendText(text: String, replyTo: ReplyQuote? = null, onSent: () -> Unit = {}) {
        val clean = text.trim().take(AppLimits.MAX_PLAINTEXT_LENGTH)
        val key = aesKey ?: return
        if (clean.isEmpty()) return
        _state.update { it.copy(isSending = true) }
        scope.launch {
            runCatching {
                val payload = JSONObject().apply {
                    put("v", 1)
                    put("type", "text")
                    put("text", clean)
                    putReply(replyTo)
                }.toString()
                val env = withContext(Dispatchers.Default) { E2eeCrypto.encryptMessageText(key, payload) }
                repo.sendEncryptedMessage(conv.id, myIdentity.phoneHash, env.ciphertext, env.iv, "text")
                sendTypingPulse(false)
            }.onSuccess { onSent() }
                .onFailure { onToast("تعذّر إرسال الرسالة") }
            _state.update { it.copy(isSending = false) }
        }
    }

    fun sendSticker(emoji: String, label: String, bg: String, replyTo: ReplyQuote? = null, onSent: () -> Unit = {}) {
        val key = aesKey ?: return
        scope.launch {
            runCatching {
                val payload = JSONObject().apply {
                    put("v", 1)
                    put("type", "sticker")
                    put("kind", "emoji_art")
                    put("emoji", emoji)
                    put("label", label)
                    put("bg", bg)
                    putReply(replyTo)
                }.toString()
                val env = withContext(Dispatchers.Default) { E2eeCrypto.encryptMessageText(key, payload) }
                repo.sendEncryptedMessage(conv.id, myIdentity.phoneHash, env.ciphertext, env.iv, "sticker")
            }.onSuccess { onSent() }
                .onFailure { onToast("تعذّر إرسال الملصق") }
        }
    }

    fun sendImage(context: Context, uri: Uri, caption: String, replyTo: ReplyQuote? = null, onSent: () -> Unit = {}) {
        val key = aesKey ?: return
        _state.update { it.copy(isSending = true) }
        scope.launch {
            runCatching {
                val compressed = withContext(Dispatchers.IO) {
                    ImageUtils.compressUriToBase64(context, uri, maxDimensionPx = 880, maxBytes = 250_000)
                } ?: error("تعذّر قراءة الصورة")
                val payload = JSONObject().apply {
                    put("v", 1)
                    put("type", "image")
                    put("mime", compressed.mime)
                    put("data", compressed.base64)
                    put("width", compressed.width)
                    put("height", compressed.height)
                    put("sizeBytes", compressed.sizeBytes)
                    if (caption.isNotBlank()) put("caption", caption.trim().take(400))
                    putReply(replyTo)
                }.toString()
                val env = withContext(Dispatchers.Default) { E2eeCrypto.encryptMessageText(key, payload) }
                require(env.ciphertext.length <= AppLimits.MAX_CIPHERTEXT_LENGTH) { "حجم الصورة كبير جداً للتشفير" }
                repo.sendEncryptedMessage(conv.id, myIdentity.phoneHash, env.ciphertext, env.iv, "image")
            }.onSuccess { onSent() }
                .onFailure { onToast(it.message ?: "تعذّر إرسال الصورة") }
            _state.update { it.copy(isSending = false) }
        }
    }

    fun editMessage(msgId: String, newText: String, replyTo: ReplyQuote?) {
        val clean = newText.trim().take(AppLimits.MAX_PLAINTEXT_LENGTH)
        val key = aesKey ?: return
        if (clean.isEmpty()) return
        scope.launch {
            runCatching {
                val payload = JSONObject().apply {
                    put("v", 1)
                    put("type", "text")
                    put("text", clean)
                    put("edited", true)
                    putReply(replyTo)
                }.toString()
                val env = withContext(Dispatchers.Default) { E2eeCrypto.encryptMessageText(key, payload) }
                repo.editEncryptedMessage(conv.id, msgId, env.ciphertext, env.iv)
                onToast("تم تعديل الرسالة")
            }.onFailure { onToast("تعذّر تعديل الرسالة") }
        }
    }

    fun deleteForEveryone(msgId: String) {
        val key = aesKey ?: return
        scope.launch {
            runCatching {
                val payload = JSONObject().apply {
                    put("v", 1)
                    put("type", "text")
                    put("text", "")
                    put("deleted", true)
                }.toString()
                val env = withContext(Dispatchers.Default) { E2eeCrypto.encryptMessageText(key, payload) }
                repo.deleteMessageForEveryone(conv.id, msgId, env.ciphertext, env.iv)
                onToast("تم حذف الرسالة لدى الجميع")
            }.onFailure { onToast("تعذّر حذف الرسالة") }
        }
    }

    fun deleteForMe(msgId: String) {
        scope.launch {
            runCatching { repo.deleteMessageForMe(conv.id, msgId, myIdentity.phoneHash) }
                .onSuccess { onToast("تم حذف الرسالة من جهازك") }
                .onFailure { onToast("تعذّر الحذف") }
        }
    }

    fun toggleReaction(msg: PlainMessage, emoji: String) {
        val key = aesKey ?: return
        scope.launch {
            runCatching {
                val current = msg.decryptedReactions[myIdentity.phoneHash]
                val packed = if (current == emoji) null else withContext(Dispatchers.Default) {
                    E2eeCrypto.packEncryptedReaction(key, emoji)
                }
                repo.setReaction(conv.id, msg.id, myIdentity.phoneHash, packed)
            }.onFailure { onToast("تعذّر إرسال التفاعل") }
        }
    }

    fun togglePin(currentPinned: List<String>, msgId: String) {
        val next = if (currentPinned.contains(msgId)) {
            currentPinned.filterNot { it == msgId }
        } else {
            (listOf(msgId) + currentPinned).take(AppLimits.MAX_PINNED_MESSAGES)
        }
        scope.launch {
            runCatching { repo.updatePinnedMessages(conv.id, next) }
                .onSuccess {
                    onToast(if (next.contains(msgId)) "تم تثبيت الرسالة" else "تم إلغاء تثبيت الرسالة")
                }
                .onFailure { onToast("تعذّر تحديث التثبيت") }
        }
    }

    fun toggleBlock(currentlyBlockedByMe: Boolean) {
        scope.launch {
            runCatching { repo.setConversationBlocked(conv.id, myIdentity.phoneHash, !currentlyBlockedByMe) }
                .onSuccess {
                    onToast(if (!currentlyBlockedByMe) "تم حظر جهة الاتصال" else "تم رفع الحظر")
                }
                .onFailure { onToast("تعذّر تحديث الحظر") }
        }
    }

    fun clearAllMessages() {
        scope.launch {
            runCatching { repo.clearConversationMessages(conv.id) }
                .onSuccess { onToast("تم مسح الرسائل") }
                .onFailure { onToast("تعذّر مسح الرسائل") }
        }
    }

    fun stop() {
        messagesJob?.cancel()
        typingJob?.cancel()
    }
}
