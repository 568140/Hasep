package com.calculator.vault.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.SecureRandom

class LocalPrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("calc_vault_prefs_v1", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    companion object {
        private const val KEY_CALC_PREFS = "calc_display_prefs_v1"
        private const val KEY_HISTORY = "calc_math_log_v1"
        private const val KEY_DEVICE_SESSION = "calc_device_session_id_v1"
        private const val KEY_UI_SETTINGS = "calc_ui_prefs_v1"
        private const val KEY_SAVED_CONTACTS = "calc_contacts_list_v1"
        private const val KEY_PINNED = "calc_pinned_convs_v1"
        private const val KEY_ARCHIVED = "calc_archived_convs_v1"
        private const val KEY_MUTED = "calc_muted_convs_v1"
        private const val KEY_LAST_SEEN = "calc_seen_map_v1"
        private const val KEY_LAST_PREVIEWS = "calc_last_previews_v1"
        private const val KEY_STARRED = "calc_starred_msgs_v1"
        private const val KEY_GLOBAL_WALLPAPER = "calc_wallpaper_global_v1"
        private const val KEY_CHAT_WALLPAPERS = "calc_wallpaper_chats_v1"
        private const val KEY_SEEN_STATUSES = "calc_seen_statuses_v1"
    }

    private fun scopedKey(base: String, phoneHash: String?): String? {
        val h = phoneHash?.trim()?.lowercase() ?: readCalcPrefs().activePhoneHash?.trim()?.lowercase()
        if (h.isNullOrEmpty() || !AppLimits.PHONE_HASH_REGEX.matches(h)) return null
        return "acct:$h:$base"
    }

    fun getOrCreateDeviceSessionId(): String {
        val existing = prefs.getString(KEY_DEVICE_SESSION, null)
        if (!existing.isNullOrBlank() && AppLimits.ID_REGEX.matches(existing)) return existing
        val bytes = ByteArray(10).also { SecureRandom().nextBytes(it) }
        val created = "dev_" + bytes.joinToString("") { "%02x".format(it) }
        prefs.edit().putString(KEY_DEVICE_SESSION, created).apply()
        return created
    }

    fun readCalcPrefs(): LocalCalculatorPrefs {
        val raw = prefs.getString(KEY_CALC_PREFS, null) ?: return LocalCalculatorPrefs()
        return runCatching { json.decodeFromString<LocalCalculatorPrefs>(raw) }
            .getOrDefault(LocalCalculatorPrefs())
    }

    fun writeCalcPrefs(value: LocalCalculatorPrefs) {
        prefs.edit().putString(KEY_CALC_PREFS, json.encodeToString(value)).apply()
    }

    fun readCalcHistory(): List<MathEntry> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<MathEntry>>(raw) }.getOrDefault(emptyList())
    }

    fun writeCalcHistory(items: List<MathEntry>) {
        prefs.edit().putString(KEY_HISTORY, json.encodeToString(items.take(30))).apply()
    }

    fun clearCalcHistory() {
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    fun readUiSettings(phoneHash: String? = null): AppUiSettings {
        val k = scopedKey(KEY_UI_SETTINGS, phoneHash) ?: return AppUiSettings()
        val raw = prefs.getString(k, null) ?: return AppUiSettings()
        return runCatching { json.decodeFromString<AppUiSettings>(raw) }.getOrDefault(AppUiSettings())
    }

    fun writeUiSettings(settings: AppUiSettings, phoneHash: String? = null) {
        val k = scopedKey(KEY_UI_SETTINGS, phoneHash) ?: return
        prefs.edit().putString(k, json.encodeToString(settings)).apply()
    }

    fun readSavedContacts(phoneHash: String? = null): List<SavedContact> {
        val k = scopedKey(KEY_SAVED_CONTACTS, phoneHash) ?: return emptyList()
        val raw = prefs.getString(k, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<SavedContact>>(raw) }.getOrDefault(emptyList())
    }

    fun writeSavedContacts(items: List<SavedContact>, phoneHash: String? = null) {
        val k = scopedKey(KEY_SAVED_CONTACTS, phoneHash) ?: return
        prefs.edit().putString(k, json.encodeToString(items.take(1000))).apply()
    }

    fun upsertContact(contact: SavedContact, phoneHash: String? = null): List<SavedContact> {
        val existing = readSavedContacts(phoneHash).toMutableList()
        val idx = existing.indexOfFirst { it.phoneHash == contact.phoneHash }
        if (idx >= 0) {
            val prev = existing[idx]
            existing[idx] = contact.copy(
                localName = contact.localName?.takeIf { it.isNotBlank() } ?: prev.localName,
                publicName = contact.publicName?.takeIf { it.isNotBlank() } ?: prev.publicName,
                isFavorite = contact.isFavorite || prev.isFavorite
            )
        } else {
            existing.add(0, contact)
        }
        writeSavedContacts(existing, phoneHash)
        return existing
    }

    fun removeContact(contactHash: String, phoneHash: String? = null): List<SavedContact> {
        val next = readSavedContacts(phoneHash).filterNot { it.phoneHash == contactHash }
        writeSavedContacts(next, phoneHash)
        return next
    }

    fun clearSavedContacts(phoneHash: String? = null) {
        val k = scopedKey(KEY_SAVED_CONTACTS, phoneHash) ?: return
        prefs.edit().remove(k).apply()
    }

    private fun readStringList(base: String, phoneHash: String?): Set<String> {
        val k = scopedKey(base, phoneHash) ?: return emptySet()
        return prefs.getStringSet(k, emptySet())?.toSet() ?: emptySet()
    }

    private fun writeStringList(base: String, values: Set<String>, phoneHash: String?) {
        val k = scopedKey(base, phoneHash) ?: return
        prefs.edit().putStringSet(k, values).apply()
    }

    fun readPinnedIds(phoneHash: String? = null) = readStringList(KEY_PINNED, phoneHash)
    fun togglePinned(id: String, phoneHash: String? = null): Set<String> {
        val set = readPinnedIds(phoneHash).toMutableSet()
        if (!set.add(id)) set.remove(id)
        writeStringList(KEY_PINNED, set, phoneHash)
        return set
    }

    fun readArchivedIds(phoneHash: String? = null) = readStringList(KEY_ARCHIVED, phoneHash)
    fun toggleArchived(id: String, phoneHash: String? = null): Set<String> {
        val set = readArchivedIds(phoneHash).toMutableSet()
        if (!set.add(id)) set.remove(id)
        writeStringList(KEY_ARCHIVED, set, phoneHash)
        return set
    }

    fun readMutedIds(phoneHash: String? = null) = readStringList(KEY_MUTED, phoneHash)
    fun toggleMuted(id: String, phoneHash: String? = null): Set<String> {
        val set = readMutedIds(phoneHash).toMutableSet()
        if (!set.add(id)) set.remove(id)
        writeStringList(KEY_MUTED, set, phoneHash)
        return set
    }

    fun readStarredMsgIds(phoneHash: String? = null) = readStringList(KEY_STARRED, phoneHash)
    fun toggleStarred(msgId: String, phoneHash: String? = null): Set<String> {
        val set = readStarredMsgIds(phoneHash).toMutableSet()
        if (!set.add(msgId)) set.remove(msgId)
        writeStringList(KEY_STARRED, set, phoneHash)
        return set
    }

    fun readSeenStatusIds(phoneHash: String? = null) = readStringList(KEY_SEEN_STATUSES, phoneHash)
    fun markStatusSeen(statusId: String, phoneHash: String? = null): Set<String> {
        val set = readSeenStatusIds(phoneHash).toMutableSet()
        set.add(statusId)
        writeStringList(KEY_SEEN_STATUSES, set, phoneHash)
        return set
    }

    fun readLastSeenMap(phoneHash: String? = null): Map<String, Long> {
        val k = scopedKey(KEY_LAST_SEEN, phoneHash) ?: return emptyMap()
        val raw = prefs.getString(k, null) ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, Long>>(raw) }.getOrDefault(emptyMap())
    }

    fun markConvSeen(convId: String, ms: Long, phoneHash: String? = null): Map<String, Long> {
        val k = scopedKey(KEY_LAST_SEEN, phoneHash) ?: return emptyMap()
        val map = readLastSeenMap(phoneHash).toMutableMap()
        map[convId] = maxOf(map[convId] ?: 0L, ms)
        prefs.edit().putString(k, json.encodeToString(map)).apply()
        return map
    }

    fun readLastPreviewsMap(phoneHash: String? = null): Map<String, CachedLastPreview> {
        val k = scopedKey(KEY_LAST_PREVIEWS, phoneHash) ?: return emptyMap()
        val raw = prefs.getString(k, null) ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, CachedLastPreview>>(raw) }
            .getOrDefault(emptyMap())
    }

    fun saveLastPreview(convId: String, preview: CachedLastPreview, phoneHash: String? = null): Map<String, CachedLastPreview> {
        val k = scopedKey(KEY_LAST_PREVIEWS, phoneHash) ?: return emptyMap()
        val map = readLastPreviewsMap(phoneHash).toMutableMap()
        val prev = map[convId]
        if (prev != null && prev.atMs > preview.atMs && !preview.isDeleted) return map
        map[convId] = preview
        prefs.edit().putString(k, json.encodeToString(map)).apply()
        return map
    }

    fun readGlobalWallpaper(phoneHash: String? = null): ChatWallpaperConfig {
        val k = scopedKey(KEY_GLOBAL_WALLPAPER, phoneHash) ?: return ChatWallpaperConfig()
        val raw = prefs.getString(k, null) ?: return ChatWallpaperConfig()
        return runCatching { json.decodeFromString<ChatWallpaperConfig>(raw) }
            .getOrDefault(ChatWallpaperConfig())
    }

    fun writeGlobalWallpaper(config: ChatWallpaperConfig, phoneHash: String? = null) {
        val k = scopedKey(KEY_GLOBAL_WALLPAPER, phoneHash) ?: return
        prefs.edit().putString(k, json.encodeToString(config)).apply()
    }

    fun readChatWallpapers(phoneHash: String? = null): Map<String, ChatWallpaperConfig> {
        val k = scopedKey(KEY_CHAT_WALLPAPERS, phoneHash) ?: return emptyMap()
        val raw = prefs.getString(k, null) ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, ChatWallpaperConfig>>(raw) }
            .getOrDefault(emptyMap())
    }

    fun writeChatWallpaper(convId: String, config: ChatWallpaperConfig, phoneHash: String? = null) {
        val k = scopedKey(KEY_CHAT_WALLPAPERS, phoneHash) ?: return
        val map = readChatWallpapers(phoneHash).toMutableMap()
        map[convId] = config
        prefs.edit().putString(k, json.encodeToString(map)).apply()
    }

    fun getStorageStats(phoneHash: String? = null): LocalStorageStats = LocalStorageStats(
        savedContactsCount = readSavedContacts(phoneHash).size,
        calcHistoryCount = readCalcHistory().size,
        cachedPreviewsCount = readLastPreviewsMap(phoneHash).size
    )

    fun resolveContactDisplayName(
        localName: String?,
        publicName: String?,
        fallbackName: String?,
        phoneDisplay: String?
    ): String = listOf(localName, publicName, fallbackName, phoneDisplay)
        .firstOrNull { !it.isNullOrBlank() }?.trim() ?: "مستخدم"
}
