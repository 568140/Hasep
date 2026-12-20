package com.calculator.vault.data

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

object AppLimits {
    const val MAX_NAME_LENGTH = 64
    const val MAX_BIO_LENGTH = 180
    const val MAX_AVATAR_DATA_URL_LENGTH = 180_000
    const val PBKDF2_ROUNDS = 210_000
    const val MAX_CIPHERTEXT_LENGTH = 750_000
    const val MAX_PLAINTEXT_LENGTH = 2_000
    const val MAX_PINNED_MESSAGES = 5
    const val EDIT_WINDOW_MS = 60 * 60 * 1000L
    const val DELETE_FOR_EVERYONE_WINDOW_MS = 60 * 60 * 1000L
    const val STATUS_TTL_MS = 24 * 60 * 60 * 1000L
    val PHONE_HASH_REGEX = Regex("^[a-f0-9]{64}$")
    val PHONE_E164_REGEX = Regex("^\\+[1-9][0-9]{6,14}$")
    val ID_REGEX = Regex("^[a-zA-Z0-9_-]+$")
}

@Serializable
data class MathEntry(
    val id: String,
    val expression: String,
    val result: String,
    val at: Long
)

@Serializable
data class LocalCalculatorPrefs(
    val hasCustomCode: Boolean = false,
    val pinHash: String? = null,
    val pinSalt: String? = null,
    val pinIterations: Int? = null,
    val triggerMode: String = "equals", // "equals" | "double_equals"
    val autoLockMinutes: Int = 5,
    val activePhoneNumber: String? = null,
    val activePhoneHash: String? = null,
    val activeDisplayName: String? = null
)

@Serializable
data class AppUiSettings(
    val lockOnHide: Boolean = false,
    val sendReadReceipts: Boolean = true,
    val hidePhoneInList: Boolean = false,
    val sendOnEnter: Boolean = true,
    val fontSize: String = "md", // "sm" | "md" | "lg"
    val showCipherInspectButton: Boolean = false,
    val enableSounds: Boolean = true,
    val showSafetyNumberInCall: Boolean = true,
    val theme: String = "dark", // "dark" | "light"
    val language: String = "ar", // "ar" | "en"
    val hideNotificationPreview: Boolean = true
)

@Serializable
data class ProfilePrivacySettings(
    val lastSeen: String = "everyone", // "everyone" | "contacts" | "nobody"
    val avatar: String = "everyone",
    val bio: String = "everyone"
)

@Serializable
data class ChatWallpaperConfig(
    val mode: String = "default", // "default" | "solid" | "gradient"
    val value: String = "",
    val dim: Float = 0.25f
)

@Keep
data class PhoneAccountDoc(
    val phoneHash: String = "",
    val displayName: String = "",
    val publicKeySpki: String = "",
    val keyFingerprint: String = "",
    val pinHash: String = "",
    val pinSalt: String = "",
    val pinIterations: Int = AppLimits.PBKDF2_ROUNDS,
    val wrappedPrivateKey: String = "",
    val wrapIv: String = "",
    val wrapSalt: String = "",
    val triggerMode: String = "equals",
    val autoLockMinutes: Int = 5,
    val bio: String = "",
    val avatarDataUrl: String = "",
    val isOnline: Boolean = false,
    val lastActiveAtMs: Long = 0L,
    val privacySettings: ProfilePrivacySettings = ProfilePrivacySettings(),
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
)

@Keep
data class DeviceSessionDoc(
    val id: String = "",
    val deviceLabel: String = "",
    val revoked: Boolean = false,
    val lastSeenAtMs: Long = 0L
)

data class LocalIdentity(
    val phoneNumber: String,
    val phoneHash: String,
    val displayName: String
)

@Serializable
data class SavedContact(
    val phoneHash: String,
    val e164: String,
    val displayName: String,
    val localName: String? = null,
    val publicName: String? = null,
    val isFavorite: Boolean = false,
    val publicKeySpki: String = "",
    val keyFingerprint: String = "",
    val savedAt: Long = System.currentTimeMillis()
)

@Keep
data class ThreadRecord(
    val id: String = "",
    val members: List<String> = emptyList(),
    val isSelf: Boolean = false,
    val aPhoneHash: String = "",
    val aName: String = "",
    val aPublicKey: String = "",
    val aFingerprint: String = "",
    val bPhoneHash: String = "",
    val bName: String = "",
    val bPublicKey: String = "",
    val bFingerprint: String = "",
    val lastSenderHash: String = "",
    val lastMessageAtMs: Long = 0L,
    val aLastDeliveredAtMs: Long = 0L,
    val bLastDeliveredAtMs: Long = 0L,
    val aLastReadAtMs: Long = 0L,
    val bLastReadAtMs: Long = 0L,
    val aTypingAtMs: Long = 0L,
    val bTypingAtMs: Long = 0L,
    val aRecordingAtMs: Long = 0L,
    val bRecordingAtMs: Long = 0L,
    val pinnedMessageIds: List<String> = emptyList(),
    val blockedBy: List<String> = emptyList()
)

@Serializable
data class ReplyQuote(
    val id: String = "",
    val senderHash: String = "",
    val senderName: String = "",
    val msgType: String = "text",
    val preview: String = ""
)

@Serializable
data class CachedLastPreview(
    val text: String = "",
    val senderHash: String = "",
    val msgType: String = "text",
    val atMs: Long = 0L,
    val isDeleted: Boolean = false
)

data class CipherMessage(
    val id: String = "",
    val senderHash: String = "",
    val ciphertext: String = "",
    val iv: String = "",
    val msgType: String = "text",
    val reactions: Map<String, String> = emptyMap(),
    val editedAtMs: Long? = null,
    val deletedForEveryone: Boolean = false,
    val deletedFor: List<String> = emptyList(),
    val createdAtMs: Long = 0L,
    val pending: Boolean = false
)

data class PlainMessage(
    val id: String,
    val senderHash: String,
    val msgType: String,
    val text: String,
    val caption: String? = null,
    val mediaBase64: String? = null,
    val mediaMime: String? = null,
    val stickerEmoji: String? = null,
    val stickerLabel: String? = null,
    val stickerBg: String? = null,
    val replyTo: ReplyQuote? = null,
    val forwarded: Boolean = false,
    val edited: Boolean = false,
    val editedAtMs: Long? = null,
    val deletedForEveryone: Boolean = false,
    val deletedFor: List<String> = emptyList(),
    val decryptedReactions: Map<String, String> = emptyMap(),
    val ciphertext: String = "",
    val iv: String = "",
    val createdAtMs: Long = 0L,
    val pending: Boolean = false,
    val failedToDecrypt: Boolean = false
)

data class StatusUpdateDoc(
    val id: String = "",
    val authorHash: String = "",
    val authorName: String = "",
    val authorAvatar: String? = null,
    val kind: String = "text", // "text" | "image"
    val text: String? = null,
    val bgColor: String = "#005C4B",
    val imageDataUrl: String? = null,
    val caption: String? = null,
    val privacyMode: String = "contacts",
    val allowedHashes: List<String> = emptyList(),
    val excludedHashes: List<String> = emptyList(),
    val expiresAtMs: Long = 0L,
    val createdAtMs: Long = 0L
)

data class CallHistoryItem(
    val id: String,
    val convId: String,
    val peerHash: String,
    val peerName: String,
    val callType: String, // "audio" | "video"
    val status: String,   // "ringing" | "accepted" | "rejected" | "ended" | "missed"
    val isOutgoing: Boolean,
    val durationSec: Int = 0,
    val createdAtMs: Long = 0L
)

data class GroupDoc(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val avatarDataUrl: String = "",
    val adminHashes: List<String> = emptyList(),
    val memberHashes: List<String> = emptyList(),
    val membersMap: Map<String, String> = emptyMap(),
    val onlyAdminsSend: Boolean = false,
    val onlyAdminsEditInfo: Boolean = true,
    val onlyAdminsAddMembers: Boolean = true,
    val inviteCode: String = "",
    val inviteEnabled: Boolean = false,
    val lastSenderHash: String = "",
    val lastSenderName: String = "",
    val lastPreview: String = "",
    val lastMessageAtMs: Long = 0L,
    val createdByHash: String = ""
)

data class GroupMessageDoc(
    val id: String = "",
    val senderHash: String = "",
    val senderName: String = "",
    val msgType: String = "text",
    val text: String = "",
    val mediaData: String? = null,
    val replyTo: ReplyQuote? = null,
    val reactions: Map<String, String> = emptyMap(),
    val editedAtMs: Long? = null,
    val deletedForEveryone: Boolean = false,
    val deletedFor: List<String> = emptyList(),
    val createdAtMs: Long = 0L,
    val pending: Boolean = false
)

data class ChannelDoc(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val avatarDataUrl: String = "",
    val ownerHash: String = "",
    val ownerName: String = "",
    val followerHashes: List<String> = emptyList(),
    val followerCount: Int = 0,
    val lastPostPreview: String = "",
    val lastPostAtMs: Long = 0L
)

data class ChannelPostDoc(
    val id: String = "",
    val channelId: String = "",
    val authorHash: String = "",
    val authorName: String = "",
    val kind: String = "text",
    val text: String = "",
    val imageDataUrl: String? = null,
    val reactions: Map<String, String> = emptyMap(),
    val createdAtMs: Long = 0L,
    val pending: Boolean = false
)

data class LocalStorageStats(
    val savedContactsCount: Int,
    val calcHistoryCount: Int,
    val cachedPreviewsCount: Int
)

sealed class ScreenRoute {
    data object Calculator : ScreenRoute()
    data object Workspace : ScreenRoute()
    data class DirectChat(val convId: String) : ScreenRoute()
    data class GroupChat(val groupId: String) : ScreenRoute()
    data class ChannelView(val channelId: String) : ScreenRoute()
    data object Settings : ScreenRoute()
}
