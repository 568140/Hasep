package com.calculator.vault.data

import android.os.Build
import com.calculator.vault.VaultApp
import com.calculator.vault.core.PhoneUtils
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

class FirestoreRepository(
    private val db: FirebaseFirestore = VaultApp.instance.firestore
) {
    private val random = SecureRandom()

    fun generateDocId(prefix: String): String {
        val bytes = ByteArray(8).also { random.nextBytes(it) }
        val hex = bytes.joinToString("") { "%02x".format(it) }
        return "${prefix}_${System.currentTimeMillis()}_$hex".take(128)
    }

    fun buildConversationId(hashA: String, hashB: String): String {
        if (hashA == hashB) return "self_$hashA"
        val sorted = listOf(hashA, hashB).sorted()
        return "${sorted[0]}_${sorted[1]}"
    }

    fun sanitizeDisplayName(raw: String): String {
        val clean = raw.trim().take(AppLimits.MAX_NAME_LENGTH)
        return clean.ifEmpty { "مستخدم" }
    }

    fun detectDeviceLabel(): String =
        "Android · ${Build.MANUFACTURER} ${Build.MODEL}".take(100)

    private fun DocumentSnapshot.toPhoneAccount(): PhoneAccountDoc {
        val psMap = get("privacySettings") as? Map<*, *>
        val ps = ProfilePrivacySettings(
            lastSeen = (psMap?.get("lastSeen") as? String) ?: "everyone",
            avatar = (psMap?.get("avatar") as? String) ?: "everyone",
            bio = (psMap?.get("bio") as? String) ?: "everyone"
        )
        return PhoneAccountDoc(
            phoneHash = getString("phoneHash") ?: id,
            displayName = getString("displayName") ?: "مستخدم",
            publicKeySpki = getString("publicKeySpki") ?: "",
            keyFingerprint = getString("keyFingerprint") ?: "",
            pinHash = getString("pinHash") ?: "",
            pinSalt = getString("pinSalt") ?: "",
            pinIterations = (get("pinIterations") as? Number)?.toInt() ?: AppLimits.PBKDF2_ROUNDS,
            wrappedPrivateKey = getString("wrappedPrivateKey") ?: "",
            wrapIv = getString("wrapIv") ?: "",
            wrapSalt = getString("wrapSalt") ?: "",
            triggerMode = getString("triggerMode") ?: "equals",
            autoLockMinutes = (get("autoLockMinutes") as? Number)?.toInt() ?: 5,
            bio = getString("bio") ?: "",
            avatarDataUrl = getString("avatarDataUrl") ?: "",
            isOnline = getBoolean("isOnline") ?: false,
            lastActiveAtMs = getTimestamp("lastActiveAt")?.toDate()?.time ?: 0L,
            privacySettings = ps,
            createdAtMs = getTimestamp("createdAt")?.toDate()?.time ?: 0L,
            updatedAtMs = getTimestamp("updatedAt")?.toDate()?.time ?: 0L
        )
    }

    private fun DocumentSnapshot.toThreadRecord(): ThreadRecord = ThreadRecord(
        id = getString("id") ?: id,
        members = (get("members") as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
        isSelf = getBoolean("isSelf") ?: false,
        aPhoneHash = getString("aPhoneHash") ?: "",
        aName = getString("aName") ?: "",
        aPublicKey = getString("aPublicKey") ?: "",
        aFingerprint = getString("aFingerprint") ?: "",
        bPhoneHash = getString("bPhoneHash") ?: "",
        bName = getString("bName") ?: "",
        bPublicKey = getString("bPublicKey") ?: "",
        bFingerprint = getString("bFingerprint") ?: "",
        lastSenderHash = getString("lastSenderHash") ?: "",
        lastMessageAtMs = getTimestamp("lastMessageAt")?.toDate()?.time ?: 0L,
        aLastDeliveredAtMs = getTimestamp("aLastDeliveredAt")?.toDate()?.time ?: 0L,
        bLastDeliveredAtMs = getTimestamp("bLastDeliveredAt")?.toDate()?.time ?: 0L,
        aLastReadAtMs = getTimestamp("aLastReadAt")?.toDate()?.time ?: 0L,
        bLastReadAtMs = getTimestamp("bLastReadAt")?.toDate()?.time ?: 0L,
        aTypingAtMs = getTimestamp("aTypingAt")?.toDate()?.time ?: 0L,
        bTypingAtMs = getTimestamp("bTypingAt")?.toDate()?.time ?: 0L,
        aRecordingAtMs = getTimestamp("aRecordingAt")?.toDate()?.time ?: 0L,
        bRecordingAtMs = getTimestamp("bRecordingAt")?.toDate()?.time ?: 0L,
        pinnedMessageIds = (get("pinnedMessageIds") as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
        blockedBy = (get("blockedBy") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
    )

    @Suppress("UNCHECKED_CAST")
    private fun DocumentSnapshot.toCipherMessage(): CipherMessage = CipherMessage(
        id = getString("id") ?: id,
        senderHash = getString("senderHash") ?: "",
        ciphertext = getString("ciphertext") ?: "",
        iv = getString("iv") ?: "",
        msgType = getString("msgType") ?: "text",
        reactions = ((get("reactions") as? Map<*, *>)?.entries
            ?.mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }
            ?.toMap()) ?: emptyMap(),
        editedAtMs = getTimestamp("editedAt")?.toDate()?.time,
        deletedForEveryone = getBoolean("deletedForEveryone") ?: false,
        deletedFor = (get("deletedFor") as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
        createdAtMs = getTimestamp("createdAt")?.toDate()?.time ?: 0L,
        pending = metadata.hasPendingWrites()
    )

    private fun DocumentSnapshot.toStatusDoc(): StatusUpdateDoc = StatusUpdateDoc(
        id = getString("id") ?: id,
        authorHash = getString("authorHash") ?: "",
        authorName = getString("authorName") ?: "مستخدم",
        authorAvatar = getString("authorAvatar"),
        kind = getString("kind") ?: "text",
        text = getString("text"),
        bgColor = getString("bgColor") ?: "#005C4B",
        imageDataUrl = getString("imageDataUrl"),
        caption = getString("caption"),
        privacyMode = getString("privacyMode") ?: "contacts",
        allowedHashes = (get("allowedHashes") as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
        excludedHashes = (get("excludedHashes") as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
        expiresAtMs = getTimestamp("expiresAt")?.toDate()?.time ?: 0L,
        createdAtMs = getTimestamp("createdAt")?.toDate()?.time ?: 0L
    )

    private fun DocumentSnapshot.toGroupDoc(): GroupDoc = GroupDoc(
        id = getString("id") ?: id,
        name = getString("name") ?: "مجموعة",
        description = getString("description") ?: "",
        avatarDataUrl = getString("avatarDataUrl") ?: "",
        adminHashes = (get("adminHashes") as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
        memberHashes = (get("memberHashes") as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
        membersMap = ((get("membersMap") as? Map<*, *>)?.entries
            ?.mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }
            ?.toMap()) ?: emptyMap(),
        onlyAdminsSend = getBoolean("onlyAdminsSend") ?: false,
        onlyAdminsEditInfo = getBoolean("onlyAdminsEditInfo") ?: true,
        onlyAdminsAddMembers = getBoolean("onlyAdminsAddMembers") ?: true,
        inviteCode = getString("inviteCode") ?: "",
        inviteEnabled = getBoolean("inviteEnabled") ?: false,
        lastSenderHash = getString("lastSenderHash") ?: "",
        lastSenderName = getString("lastSenderName") ?: "",
        lastPreview = getString("lastPreview") ?: "",
        lastMessageAtMs = getTimestamp("lastMessageAt")?.toDate()?.time ?: 0L,
        createdByHash = getString("createdByHash") ?: ""
    )

    private fun DocumentSnapshot.toGroupMessage(): GroupMessageDoc {
        val replyMap = get("replyTo") as? Map<*, *>
        val reply = replyMap?.let {
            ReplyQuote(
                id = (it["id"] as? String) ?: "",
                senderHash = (it["senderHash"] as? String) ?: "",
                senderName = (it["senderName"] as? String) ?: "",
                msgType = (it["msgType"] as? String) ?: "text",
                preview = (it["preview"] as? String) ?: ""
            )
        }
        return GroupMessageDoc(
            id = getString("id") ?: id,
            senderHash = getString("senderHash") ?: "",
            senderName = getString("senderName") ?: "مستخدم",
            msgType = getString("msgType") ?: "text",
            text = getString("text") ?: "",
            mediaData = getString("mediaData"),
            replyTo = reply,
            reactions = ((get("reactions") as? Map<*, *>)?.entries
                ?.mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }
                ?.toMap()) ?: emptyMap(),
            editedAtMs = getTimestamp("editedAt")?.toDate()?.time,
            deletedForEveryone = getBoolean("deletedForEveryone") ?: false,
            deletedFor = (get("deletedFor") as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
            createdAtMs = getTimestamp("createdAt")?.toDate()?.time ?: 0L,
            pending = metadata.hasPendingWrites()
        )
    }

    private fun DocumentSnapshot.toChannelDoc(): ChannelDoc = ChannelDoc(
        id = getString("id") ?: id,
        name = getString("name") ?: "قناة",
        description = getString("description") ?: "",
        avatarDataUrl = getString("avatarDataUrl") ?: "",
        ownerHash = getString("ownerHash") ?: "",
        ownerName = getString("ownerName") ?: "مستخدم",
        followerHashes = (get("followerHashes") as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
        followerCount = (get("followerCount") as? Number)?.toInt() ?: 0,
        lastPostPreview = getString("lastPostPreview") ?: "",
        lastPostAtMs = getTimestamp("lastPostAt")?.toDate()?.time ?: 0L
    )

    private fun DocumentSnapshot.toChannelPost(): ChannelPostDoc = ChannelPostDoc(
        id = getString("id") ?: id,
        channelId = getString("channelId") ?: "",
        authorHash = getString("authorHash") ?: "",
        authorName = getString("authorName") ?: "مستخدم",
        kind = getString("kind") ?: "text",
        text = getString("text") ?: "",
        imageDataUrl = getString("imageDataUrl"),
        reactions = ((get("reactions") as? Map<*, *>)?.entries
            ?.mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }
            ?.toMap()) ?: emptyMap(),
        createdAtMs = getTimestamp("createdAt")?.toDate()?.time ?: 0L,
        pending = metadata.hasPendingWrites()
    )

    // --- Phones & Accounts ---

    suspend fun fetchPhoneAccountByHash(phoneHash: String): PhoneAccountDoc? {
        if (!AppLimits.PHONE_HASH_REGEX.matches(phoneHash)) return null
        val snap = db.collection("phones").document(phoneHash).get().await()
        return if (snap.exists()) snap.toPhoneAccount() else null
    }

    suspend fun lookupPhoneByE164(e164: String): Pair<String, PhoneAccountDoc?> {
        require(AppLimits.PHONE_E164_REGEX.matches(e164)) { "صيغة رقم الهاتف غير صحيحة." }
        val hash = PhoneUtils.hashPhoneNumber(e164)
        return hash to fetchPhoneAccountByHash(hash)
    }

    suspend fun createPhoneAccount(
        phoneHash: String,
        displayName: String,
        publicKeySpki: String,
        keyFingerprint: String,
        pinHash: String,
        pinSalt: String,
        pinIterations: Int,
        wrappedPrivateKey: String,
        wrapIv: String,
        wrapSalt: String,
        triggerMode: String,
        autoLockMinutes: Int
    ): PhoneAccountDoc {
        val cleanName = sanitizeDisplayName(displayName)
        val data = hashMapOf<String, Any>(
            "phoneHash" to phoneHash,
            "displayName" to cleanName,
            "publicKeySpki" to publicKeySpki,
            "keyFingerprint" to keyFingerprint,
            "pinHash" to pinHash,
            "pinSalt" to pinSalt,
            "pinIterations" to pinIterations,
            "wrappedPrivateKey" to wrappedPrivateKey,
            "wrapIv" to wrapIv,
            "wrapSalt" to wrapSalt,
            "triggerMode" to triggerMode,
            "autoLockMinutes" to autoLockMinutes,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("phones").document(phoneHash).set(data).await()
        ensureSelfConversation(phoneHash, cleanName, publicKeySpki, keyFingerprint)
        return PhoneAccountDoc(
            phoneHash = phoneHash,
            displayName = cleanName,
            publicKeySpki = publicKeySpki,
            keyFingerprint = keyFingerprint,
            pinHash = pinHash,
            pinSalt = pinSalt,
            pinIterations = pinIterations,
            wrappedPrivateKey = wrappedPrivateKey,
            wrapIv = wrapIv,
            wrapSalt = wrapSalt,
            triggerMode = triggerMode,
            autoLockMinutes = autoLockMinutes
        )
    }

    suspend fun updatePhonePresence(phoneHash: String, isOnline: Boolean) {
        if (!AppLimits.PHONE_HASH_REGEX.matches(phoneHash)) return
        runCatching {
            db.collection("phones").document(phoneHash).update(
                mapOf(
                    "isOnline" to isOnline,
                    "lastActiveAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun updatePhoneProfile(
        phoneHash: String,
        bio: String? = null,
        avatarDataUrl: String? = null,
        privacySettings: ProfilePrivacySettings? = null
    ) {
        val map = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
        if (bio != null) map["bio"] = bio.trim().take(AppLimits.MAX_BIO_LENGTH)
        if (avatarDataUrl != null) {
            require(avatarDataUrl.length <= AppLimits.MAX_AVATAR_DATA_URL_LENGTH) { "حجم الصورة يتجاوز الحد المسموح." }
            map["avatarDataUrl"] = avatarDataUrl
        }
        if (privacySettings != null) {
            map["privacySettings"] = mapOf(
                "lastSeen" to privacySettings.lastSeen,
                "avatar" to privacySettings.avatar,
                "bio" to privacySettings.bio
            )
        }
        db.collection("phones").document(phoneHash).update(map).await()
    }

    suspend fun updatePhoneSecurity(
        phoneHash: String,
        pinHash: String,
        pinSalt: String,
        pinIterations: Int,
        wrappedPrivateKey: String,
        wrapIv: String,
        wrapSalt: String,
        triggerMode: String,
        autoLockMinutes: Int
    ) {
        db.collection("phones").document(phoneHash).update(
            mapOf(
                "pinHash" to pinHash,
                "pinSalt" to pinSalt,
                "pinIterations" to pinIterations,
                "wrappedPrivateKey" to wrappedPrivateKey,
                "wrapIv" to wrapIv,
                "wrapSalt" to wrapSalt,
                "triggerMode" to triggerMode,
                "autoLockMinutes" to autoLockMinutes,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun updatePhonePrefs(phoneHash: String, triggerMode: String, autoLockMinutes: Int) {
        db.collection("phones").document(phoneHash).update(
            mapOf(
                "triggerMode" to triggerMode,
                "autoLockMinutes" to autoLockMinutes,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun updateDisplayNameEverywhere(
        phoneHash: String,
        newName: String,
        conversations: List<ThreadRecord>
    ): String {
        val clean = sanitizeDisplayName(newName)
        db.collection("phones").document(phoneHash).update(
            mapOf("displayName" to clean, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        for (conv in conversations) {
            runCatching {
                val ref = db.collection("conversations").document(conv.id)
                when {
                    conv.isSelf -> ref.update(mapOf("aName" to clean, "bName" to clean, "updatedAt" to FieldValue.serverTimestamp()))
                    conv.aPhoneHash == phoneHash -> ref.update(mapOf("aName" to clean, "updatedAt" to FieldValue.serverTimestamp()))
                    conv.bPhoneHash == phoneHash -> ref.update(mapOf("bName" to clean, "updatedAt" to FieldValue.serverTimestamp()))
                }
            }
        }
        return clean
    }

    suspend fun upsertDeviceSession(phoneHash: String, sessionId: String, label: String) {
        if (!AppLimits.PHONE_HASH_REGEX.matches(phoneHash) || !AppLimits.ID_REGEX.matches(sessionId)) return
        runCatching {
            val ref = db.collection("phones").document(phoneHash).collection("sessions").document(sessionId)
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(mapOf("deviceLabel" to label.take(100), "lastSeenAt" to FieldValue.serverTimestamp())).await()
            } else {
                ref.set(
                    mapOf(
                        "id" to sessionId,
                        "deviceLabel" to label.take(100),
                        "revoked" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "lastSeenAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    fun observeDeviceSessions(phoneHash: String): Flow<List<DeviceSessionDoc>> = callbackFlow {
        val reg = db.collection("phones").document(phoneHash).collection("sessions")
            .limit(20)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents?.map { d ->
                    DeviceSessionDoc(
                        id = d.getString("id") ?: d.id,
                        deviceLabel = d.getString("deviceLabel") ?: "جهاز",
                        revoked = d.getBoolean("revoked") ?: false,
                        lastSeenAtMs = d.getTimestamp("lastSeenAt")?.toDate()?.time ?: 0L
                    )
                }?.sortedByDescending { it.lastSeenAtMs } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun revokeDeviceSession(phoneHash: String, sessionId: String) {
        db.collection("phones").document(phoneHash).collection("sessions").document(sessionId)
            .update(mapOf("revoked" to true, "lastSeenAt" to FieldValue.serverTimestamp())).await()
    }

    suspend fun deleteDeviceSession(phoneHash: String, sessionId: String) {
        db.collection("phones").document(phoneHash).collection("sessions").document(sessionId)
            .delete().await()
    }

    // --- Conversations & E2EE Messages ---

    suspend fun ensureSelfConversation(
        phoneHash: String,
        displayName: String,
        publicKeySpki: String,
        keyFingerprint: String
    ): ThreadRecord {
        val convId = buildConversationId(phoneHash, phoneHash)
        val snap = db.collection("conversations").document(convId).get().await()
        if (snap.exists()) return snap.toThreadRecord()
        val clean = sanitizeDisplayName(displayName)
        val record = hashMapOf<String, Any>(
            "id" to convId,
            "members" to listOf(phoneHash),
            "isSelf" to true,
            "aPhoneHash" to phoneHash,
            "aName" to clean,
            "aPublicKey" to publicKeySpki,
            "aFingerprint" to keyFingerprint,
            "bPhoneHash" to phoneHash,
            "bName" to clean,
            "bPublicKey" to publicKeySpki,
            "bFingerprint" to keyFingerprint,
            "lastSenderHash" to phoneHash,
            "lastMessageAt" to FieldValue.serverTimestamp(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("conversations").document(convId).set(record).await()
        return ThreadRecord(
            id = convId,
            members = listOf(phoneHash),
            isSelf = true,
            aPhoneHash = phoneHash, aName = clean, aPublicKey = publicKeySpki, aFingerprint = keyFingerprint,
            bPhoneHash = phoneHash, bName = clean, bPublicKey = publicKeySpki, bFingerprint = keyFingerprint,
            lastSenderHash = phoneHash
        )
    }

    suspend fun startOrOpenConversation(
        meHash: String, meName: String, mePub: String, meFp: String,
        peerHash: String, peerName: String, peerPub: String, peerFp: String
    ): ThreadRecord {
        if (meHash == peerHash) return ensureSelfConversation(meHash, meName, mePub, meFp)
        val convId = buildConversationId(meHash, peerHash)
        val snap = db.collection("conversations").document(convId).get().await()
        if (snap.exists()) return snap.toThreadRecord()

        val sorted = listOf(
            Triple(meHash, sanitizeDisplayName(meName), Pair(mePub, meFp)),
            Triple(peerHash, sanitizeDisplayName(peerName), Pair(peerPub, peerFp))
        ).sortedBy { it.first }
        val first = sorted[0]
        val second = sorted[1]
        val record = hashMapOf<String, Any>(
            "id" to convId,
            "members" to listOf(first.first, second.first),
            "isSelf" to false,
            "aPhoneHash" to first.first,
            "aName" to first.second,
            "aPublicKey" to first.third.first,
            "aFingerprint" to first.third.second,
            "bPhoneHash" to second.first,
            "bName" to second.second,
            "bPublicKey" to second.third.first,
            "bFingerprint" to second.third.second,
            "lastSenderHash" to meHash,
            "lastMessageAt" to FieldValue.serverTimestamp(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("conversations").document(convId).set(record).await()
        return ThreadRecord(
            id = convId,
            members = listOf(first.first, second.first),
            isSelf = false,
            aPhoneHash = first.first, aName = first.second, aPublicKey = first.third.first, aFingerprint = first.third.second,
            bPhoneHash = second.first, bName = second.second, bPublicKey = second.third.first, bFingerprint = second.third.second,
            lastSenderHash = meHash
        )
    }

    fun observeConversations(myPhoneHash: String): Flow<List<ThreadRecord>> = callbackFlow {
        val reg = db.collection("conversations")
            .whereArrayContains("members", myPhoneHash)
            .limit(40)
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                val items = snap?.documents?.map { it.toThreadRecord() }
                    ?.sortedByDescending { it.lastMessageAtMs } ?: emptyList()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    fun observeMessages(convId: String): Flow<List<CipherMessage>> = callbackFlow {
        val reg = db.collection("conversations").document(convId).collection("messages")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(150)
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                val items = snap?.documents?.map { it.toCipherMessage() }
                    ?.sortedBy { if (it.createdAtMs == 0L && it.pending) Long.MAX_VALUE else it.createdAtMs }
                    ?: emptyList()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    suspend fun sendEncryptedMessage(
        convId: String,
        senderHash: String,
        ciphertext: String,
        iv: String,
        msgType: String = "text"
    ): String {
        val msgId = generateDocId("m")
        val batch = db.batch()
        val msgRef = db.collection("conversations").document(convId).collection("messages").document(msgId)
        batch.set(
            msgRef,
            mapOf(
                "id" to msgId,
                "senderHash" to senderHash,
                "ciphertext" to ciphertext,
                "iv" to iv,
                "msgType" to msgType,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        val convRef = db.collection("conversations").document(convId)
        batch.update(
            convRef,
            mapOf(
                "lastSenderHash" to senderHash,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        return msgId
    }

    suspend fun editEncryptedMessage(convId: String, msgId: String, ciphertext: String, iv: String) {
        db.collection("conversations").document(convId).collection("messages").document(msgId)
            .update(
                mapOf(
                    "ciphertext" to ciphertext,
                    "iv" to iv,
                    "editedAt" to FieldValue.serverTimestamp()
                )
            ).await()
    }

    suspend fun deleteMessageForEveryone(convId: String, msgId: String, ciphertext: String, iv: String) {
        db.collection("conversations").document(convId).collection("messages").document(msgId)
            .update(
                mapOf(
                    "ciphertext" to ciphertext,
                    "iv" to iv,
                    "deletedForEveryone" to true
                )
            ).await()
    }

    suspend fun deleteMessageForMe(convId: String, msgId: String, myPhoneHash: String) {
        db.collection("conversations").document(convId).collection("messages").document(msgId)
            .update("deletedFor", FieldValue.arrayUnion(myPhoneHash)).await()
    }

    suspend fun setReaction(convId: String, msgId: String, senderHash: String, packed: String?) {
        db.collection("conversations").document(convId).collection("messages").document(msgId)
            .update("reactions.$senderHash", packed ?: FieldValue.delete()).await()
    }

    suspend fun markConversationRead(conv: ThreadRecord, myPhoneHash: String) {
        if (conv.isSelf) return
        val field = if (conv.aPhoneHash == myPhoneHash) "aLastReadAt" else if (conv.bPhoneHash == myPhoneHash) "bLastReadAt" else return
        runCatching {
            db.collection("conversations").document(conv.id).update(
                mapOf(field to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }
    }

    suspend fun setTyping(conv: ThreadRecord, myPhoneHash: String, typing: Boolean) {
        if (conv.isSelf) return
        val field = if (conv.aPhoneHash == myPhoneHash) "aTypingAt" else if (conv.bPhoneHash == myPhoneHash) "bTypingAt" else return
        runCatching {
            db.collection("conversations").document(conv.id).update(
                mapOf(field to (if (typing) FieldValue.serverTimestamp() else FieldValue.delete()), "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }
    }

    suspend fun updatePinnedMessages(convId: String, pinnedIds: List<String>) {
        db.collection("conversations").document(convId).update(
            mapOf("pinnedMessageIds" to pinnedIds.take(AppLimits.MAX_PINNED_MESSAGES), "updatedAt" to FieldValue.serverTimestamp())
        ).await()
    }

    suspend fun setConversationBlocked(convId: String, myPhoneHash: String, block: Boolean) {
        db.collection("conversations").document(convId).update(
            mapOf(
                "blockedBy" to (if (block) FieldValue.arrayUnion(myPhoneHash) else FieldValue.arrayRemove(myPhoneHash)),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun clearConversationMessages(convId: String) {
        val snap = db.collection("conversations").document(convId).collection("messages")
            .limit(200).get().await()
        if (snap.isEmpty) return
        val batch = db.batch()
        snap.documents.forEach { batch.delete(it.reference) }
        batch.commit().await()
    }

    // --- Call History ---

    suspend fun fetchCallHistory(conversations: List<ThreadRecord>, myPhoneHash: String): List<CallHistoryItem> {
        val out = mutableListOf<CallHistoryItem>()
        for (conv in conversations.filterNot { it.isSelf }) {
            val peerHash = if (conv.aPhoneHash == myPhoneHash) conv.bPhoneHash else conv.aPhoneHash
            val peerName = if (conv.aPhoneHash == myPhoneHash) conv.bName else conv.aName
            runCatching {
                val snap = db.collection("conversations").document(conv.id).collection("calls")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(20).get().await()
                for (d in snap.documents) {
                    val caller = d.getString("callerHash") ?: ""
                    out.add(
                        CallHistoryItem(
                            id = d.id,
                            convId = conv.id,
                            peerHash = peerHash,
                            peerName = peerName,
                            callType = d.getString("callType") ?: "audio",
                            status = d.getString("status") ?: "ended",
                            isOutgoing = caller == myPhoneHash,
                            durationSec = (d.get("durationSec") as? Number)?.toInt() ?: 0,
                            createdAtMs = d.getTimestamp("createdAt")?.toDate()?.time ?: 0L
                        )
                    )
                }
            }
        }
        return out.sortedByDescending { it.createdAtMs }
    }

    // --- 24h Status Updates ---

    fun observeStatuses(): Flow<List<StatusUpdateDoc>> = callbackFlow {
        val reg = db.collection("statuses")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(80)
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                val now = System.currentTimeMillis()
                val items = snap?.documents?.map { it.toStatusDoc() }
                    ?.filter { st ->
                        val expired = if (st.expiresAtMs > 0L) now >= st.expiresAtMs else if (st.createdAtMs > 0L) now >= st.createdAtMs + AppLimits.STATUS_TTL_MS else false
                        !expired
                    } ?: emptyList()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    suspend fun publishStatus(
        authorHash: String,
        authorName: String,
        authorAvatar: String?,
        kind: String,
        text: String? = null,
        bgColor: String = "#005C4B",
        imageDataUrl: String? = null,
        caption: String? = null,
        privacyMode: String = "contacts",
        allowedHashes: List<String> = emptyList()
    ) {
        val id = generateDocId("st")
        val expires = Timestamp(java.util.Date(System.currentTimeMillis() + AppLimits.STATUS_TTL_MS))
        val map = hashMapOf<String, Any>(
            "id" to id,
            "authorHash" to authorHash,
            "authorName" to sanitizeDisplayName(authorName),
            "kind" to kind,
            "privacyMode" to privacyMode,
            "allowedHashes" to allowedHashes.distinct().take(200),
            "expiresAt" to expires,
            "createdAt" to FieldValue.serverTimestamp()
        )
        if (!authorAvatar.isNullOrBlank() && authorAvatar.length <= AppLimits.MAX_AVATAR_DATA_URL_LENGTH) {
            map["authorAvatar"] = authorAvatar
        }
        if (kind == "text") {
            map["text"] = (text ?: "").trim().take(400)
            map["bgColor"] = bgColor
        } else if (kind == "image" && !imageDataUrl.isNullOrBlank()) {
            map["imageDataUrl"] = imageDataUrl
            if (!caption.isNullOrBlank()) map["caption"] = caption.trim().take(200)
        }
        db.collection("statuses").document(id).set(map).await()
    }

    suspend fun deleteStatus(statusId: String) {
        db.collection("statuses").document(statusId).delete().await()
    }

    // --- Groups ---

    fun observeMyGroups(myPhoneHash: String): Flow<List<GroupDoc>> = callbackFlow {
        val reg = db.collection("groups")
            .whereArrayContains("memberHashes", myPhoneHash)
            .limit(50)
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                val items = snap?.documents?.map { it.toGroupDoc() }
                    ?.sortedByDescending { it.lastMessageAtMs } ?: emptyList()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    suspend fun createGroup(
        name: String,
        description: String,
        creatorHash: String,
        creatorName: String,
        members: List<Pair<String, String>>
    ): GroupDoc {
        val groupId = generateDocId("grp")
        val cleanName = sanitizeDisplayName(name)
        val cleanCreator = sanitizeDisplayName(creatorName)
        val membersMap = linkedMapOf(creatorHash to cleanCreator)
        members.forEach { (h, n) ->
            if (h.isNotBlank() && membersMap.size < 50) membersMap[h] = sanitizeDisplayName(n)
        }
        val memberHashes = membersMap.keys.toList()
        val inviteCode = generateInviteCode()
        val payload = hashMapOf<String, Any>(
            "id" to groupId,
            "name" to cleanName,
            "adminHashes" to listOf(creatorHash),
            "memberHashes" to memberHashes,
            "membersMap" to membersMap,
            "onlyAdminsSend" to false,
            "onlyAdminsEditInfo" to true,
            "onlyAdminsAddMembers" to true,
            "inviteCode" to inviteCode,
            "inviteEnabled" to false,
            "lastSenderHash" to creatorHash,
            "lastSenderName" to cleanCreator,
            "lastPreview" to "أنشأ $cleanCreator المجموعة",
            "lastMessageAt" to FieldValue.serverTimestamp(),
            "createdByHash" to creatorHash,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (description.isNotBlank()) payload["description"] = description.trim().take(200)
        val sysId = generateDocId("gm")
        val batch = db.batch()
        batch.set(db.collection("groups").document(groupId), payload)
        batch.set(
            db.collection("groups").document(groupId).collection("messages").document(sysId),
            mapOf(
                "id" to sysId,
                "senderHash" to creatorHash,
                "senderName" to cleanCreator,
                "msgType" to "system",
                "text" to "أنشأ $cleanCreator مجموعة «$cleanName»",
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        return GroupDoc(
            id = groupId,
            name = cleanName,
            description = description.trim(),
            adminHashes = listOf(creatorHash),
            memberHashes = memberHashes,
            membersMap = membersMap,
            inviteCode = inviteCode,
            lastSenderHash = creatorHash,
            lastSenderName = cleanCreator,
            lastPreview = "أنشأ $cleanCreator المجموعة",
            createdByHash = creatorHash
        )
    }

    fun observeGroupMessages(groupId: String): Flow<List<GroupMessageDoc>> = callbackFlow {
        val reg = db.collection("groups").document(groupId).collection("messages")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(80)
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                val items = snap?.documents?.map { it.toGroupMessage() }
                    ?.sortedBy { if (it.createdAtMs == 0L && it.pending) Long.MAX_VALUE else it.createdAtMs }
                    ?: emptyList()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    suspend fun sendGroupMessage(
        groupId: String,
        senderHash: String,
        senderName: String,
        msgType: String = "text",
        text: String,
        mediaData: String? = null,
        replyTo: ReplyQuote? = null
    ) {
        val msgId = generateDocId("gm")
        val cleanSender = sanitizeDisplayName(senderName)
        val cleanText = text.take(2000)
        val preview = when (msgType) {
            "image" -> if (cleanText.isNotBlank()) "صورة: $cleanText" else "صورة"
            else -> cleanText
        }.take(140).ifEmpty { "رسالة" }

        val msgDoc = hashMapOf<String, Any>(
            "id" to msgId,
            "senderHash" to senderHash,
            "senderName" to cleanSender,
            "msgType" to msgType,
            "text" to cleanText,
            "createdAt" to FieldValue.serverTimestamp()
        )
        if (!mediaData.isNullOrBlank() && mediaData.length <= 680_000) msgDoc["mediaData"] = mediaData
        if (replyTo != null) {
            msgDoc["replyTo"] = mapOf(
                "id" to replyTo.id,
                "senderHash" to replyTo.senderHash,
                "senderName" to replyTo.senderName,
                "msgType" to replyTo.msgType,
                "preview" to replyTo.preview
            )
        }
        val batch = db.batch()
        batch.set(db.collection("groups").document(groupId).collection("messages").document(msgId), msgDoc)
        batch.update(
            db.collection("groups").document(groupId),
            mapOf(
                "lastSenderHash" to senderHash,
                "lastSenderName" to cleanSender,
                "lastPreview" to preview,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
    }

    suspend fun toggleGroupReaction(groupId: String, msgId: String, senderHash: String, emoji: String?) {
        db.collection("groups").document(groupId).collection("messages").document(msgId)
            .update("reactions.$senderHash", emoji ?: FieldValue.delete()).await()
    }

    suspend fun leaveOrRemoveGroupMember(groupId: String, actorHash: String, actorName: String, targetHash: String, targetName: String) {
        val note = if (actorHash == targetHash) "غادر ${sanitizeDisplayName(actorName)} المجموعة" else "أزال ${sanitizeDisplayName(actorName)} ${sanitizeDisplayName(targetName)}"
        val sysId = generateDocId("gm")
        val batch = db.batch()
        batch.update(
            db.collection("groups").document(groupId),
            mapOf(
                "memberHashes" to FieldValue.arrayRemove(targetHash),
                "adminHashes" to FieldValue.arrayRemove(targetHash),
                "membersMap.$targetHash" to FieldValue.delete(),
                "lastPreview" to note,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("groups").document(groupId).collection("messages").document(sysId),
            mapOf("id" to sysId, "senderHash" to actorHash, "senderName" to sanitizeDisplayName(actorName), "msgType" to "system", "text" to note, "createdAt" to FieldValue.serverTimestamp())
        )
        batch.commit().await()
    }

    suspend fun joinGroupByInviteCode(codeRaw: String, userHash: String, userName: String): GroupDoc {
        val code = codeRaw.trim().replace(Regex("[^a-zA-Z0-9_-]"), "")
        val snap = db.collection("groups").whereEqualTo("inviteCode", code).limit(1).get().await()
        val doc = snap.documents.firstOrNull() ?: error("لم يتم العثور على مجموعة بهذا الرمز.")
        val group = doc.toGroupDoc()
        if (!group.inviteEnabled) error("رابط الدعوة غير مفعّل لهذه المجموعة.")
        if (!group.memberHashes.contains(userHash)) {
            val cleanUser = sanitizeDisplayName(userName)
            val note = "انضم $cleanUser عبر رمز الدعوة"
            val sysId = generateDocId("gm")
            val batch = db.batch()
            batch.update(
                doc.reference,
                mapOf(
                    "memberHashes" to FieldValue.arrayUnion(userHash),
                    "membersMap.$userHash" to cleanUser,
                    "lastSenderHash" to userHash,
                    "lastSenderName" to cleanUser,
                    "lastPreview" to note,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                doc.reference.collection("messages").document(sysId),
                mapOf("id" to sysId, "senderHash" to userHash, "senderName" to cleanUser, "msgType" to "system", "text" to note, "createdAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
        }
        return group
    }

    // --- Channels ---

    fun observeChannels(): Flow<List<ChannelDoc>> = callbackFlow {
        val reg = db.collection("channels")
            .orderBy("lastPostAt", Query.Direction.DESCENDING)
            .limit(50)
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                trySend(snap?.documents?.map { it.toChannelDoc() } ?: emptyList())
            }
        awaitClose { reg.remove() }
    }

    suspend fun createChannel(name: String, description: String, ownerHash: String, ownerName: String): ChannelDoc {
        val id = generateDocId("ch")
        val cleanName = sanitizeDisplayName(name)
        val cleanDesc = description.trim().take(240)
        val cleanOwner = sanitizeDisplayName(ownerName)
        val payload = hashMapOf<String, Any>(
            "id" to id,
            "name" to cleanName,
            "ownerHash" to ownerHash,
            "ownerName" to cleanOwner,
            "followerHashes" to listOf(ownerHash),
            "followerCount" to 1,
            "lastPostPreview" to cleanDesc.ifEmpty { "قناة جديدة" },
            "lastPostAt" to FieldValue.serverTimestamp(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (cleanDesc.isNotEmpty()) payload["description"] = cleanDesc
        db.collection("channels").document(id).set(payload).await()
        return ChannelDoc(id, cleanName, cleanDesc, "", ownerHash, cleanOwner, listOf(ownerHash), 1, cleanDesc.ifEmpty { "قناة جديدة" })
    }

    fun observeChannelPosts(channelId: String): Flow<List<ChannelPostDoc>> = callbackFlow {
        val reg = db.collection("channels").document(channelId).collection("posts")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(80)
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                val items = snap?.documents?.map { it.toChannelPost() }
                    ?.sortedBy { if (it.createdAtMs == 0L && it.pending) Long.MAX_VALUE else it.createdAtMs }
                    ?: emptyList()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    suspend fun publishChannelPost(channelId: String, authorHash: String, authorName: String, kind: String, text: String, imageDataUrl: String? = null) {
        val postId = generateDocId("cp")
        val cleanText = text.trim().take(2000)
        val preview = if (kind == "image") (if (cleanText.isNotEmpty()) "صورة: $cleanText" else "صورة جديدة") else cleanText
        val postMap = hashMapOf<String, Any>(
            "id" to postId,
            "channelId" to channelId,
            "authorHash" to authorHash,
            "authorName" to sanitizeDisplayName(authorName),
            "kind" to kind,
            "text" to cleanText,
            "createdAt" to FieldValue.serverTimestamp()
        )
        if (!imageDataUrl.isNullOrBlank()) postMap["imageDataUrl"] = imageDataUrl
        val batch = db.batch()
        batch.set(db.collection("channels").document(channelId).collection("posts").document(postId), postMap)
        batch.update(
            db.collection("channels").document(channelId),
            mapOf("lastPostPreview" to preview.take(140), "lastPostAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp())
        )
        batch.commit().await()
    }

    suspend fun toggleFollowChannel(channel: ChannelDoc, myPhoneHash: String, follow: Boolean) {
        val set = channel.followerHashes.toMutableSet()
        if (follow) set.add(myPhoneHash) else set.remove(myPhoneHash)
        db.collection("channels").document(channel.id).update(
            mapOf(
                "followerHashes" to (if (follow) FieldValue.arrayUnion(myPhoneHash) else FieldValue.arrayRemove(myPhoneHash)),
                "followerCount" to set.size,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun toggleChannelPostReaction(channelId: String, postId: String, myPhoneHash: String, emoji: String?) {
        db.collection("channels").document(channelId).collection("posts").document(postId)
            .update("reactions.$myPhoneHash", emoji ?: FieldValue.delete()).await()
    }

    private fun generateInviteCode(len: Int = 12): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789"
        return buildString { repeat(len) { append(chars[random.nextInt(chars.length)]) } }
    }
}
