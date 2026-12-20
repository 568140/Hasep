package com.calculator.vault.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.calculator.vault.core.E2eeCrypto
import com.calculator.vault.core.ImageUtils
import com.calculator.vault.core.PhoneUtils
import com.calculator.vault.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.PrivateKey
import java.util.UUID

data class VaultUiState(
    val route: ScreenRoute = ScreenRoute.Calculator,
    val isUnlocked: Boolean = false,
    val isVerifying: Boolean = false,
    val isActivating: Boolean = false,
    val calcPrefs: LocalCalculatorPrefs = LocalCalculatorPrefs(),
    val calcHistory: List<MathEntry> = emptyList(),
    val uiSettings: AppUiSettings = AppUiSettings(),
    val identity: LocalIdentity? = null,
    val account: PhoneAccountDoc? = null,
    val hasUnlockedKey: Boolean = false,
    val needsUnlockPinForAccount: Boolean = false,
    val conversations: List<ThreadRecord> = emptyList(),
    val deviceSessions: List<DeviceSessionDoc> = emptyList(),
    val currentSessionId: String = "",
    val savedContacts: List<SavedContact> = emptyList(),
    val pinnedIds: Set<String> = emptySet(),
    val archivedIds: Set<String> = emptySet(),
    val mutedIds: Set<String> = emptySet(),
    val starredMsgIds: Set<String> = emptySet(),
    val seenStatusIds: Set<String> = emptySet(),
    val lastSeenMap: Map<String, Long> = emptyMap(),
    val lastPreviewsMap: Map<String, CachedLastPreview> = emptyMap(),
    val globalWallpaper: ChatWallpaperConfig = ChatWallpaperConfig(),
    val chatWallpapers: Map<String, ChatWallpaperConfig> = emptyMap(),
    val toastMessage: String? = null,
    val activeWorkspaceTab: String = "chats"
)

class VaultViewModel(application: Application) : AndroidViewModel(application) {
    val prefs = LocalPrefs(application.applicationContext)
    val repo = FirestoreRepository()

    private val _state = MutableStateFlow(VaultUiState())
    val state: StateFlow<VaultUiState> = _state.asStateFlow()

    @Volatile
    var privateKey: PrivateKey? = null
        private set

    private var lastUnlockedCode: String? = null
    private var lastInteractionAtMs: Long = System.currentTimeMillis()
    private var conversationsJob: Job? = null
    private var sessionsJob: Job? = null
    private var presenceJob: Job? = null
    private var autoLockJob: Job? = null

    init {
        val calcPrefs = prefs.readCalcPrefs()
        val sessionId = prefs.getOrCreateDeviceSessionId()
        val history = prefs.readCalcHistory()
        val activeHash = calcPrefs.activePhoneHash
        val activePhone = calcPrefs.activePhoneNumber
        val activeName = calcPrefs.activeDisplayName

        val identity = if (!activeHash.isNullOrBlank() && !activePhone.isNullOrBlank()) {
            LocalIdentity(activePhone, activeHash, activeName ?: "مستخدم")
        } else null

        _state.value = VaultUiState(
            calcPrefs = calcPrefs,
            calcHistory = history,
            currentSessionId = sessionId,
            identity = identity,
            uiSettings = prefs.readUiSettings(activeHash),
            savedContacts = prefs.readSavedContacts(activeHash),
            pinnedIds = prefs.readPinnedIds(activeHash),
            archivedIds = prefs.readArchivedIds(activeHash),
            mutedIds = prefs.readMutedIds(activeHash),
            starredMsgIds = prefs.readStarredMsgIds(activeHash),
            seenStatusIds = prefs.readSeenStatusIds(activeHash),
            lastSeenMap = prefs.readLastSeenMap(activeHash),
            lastPreviewsMap = prefs.readLastPreviewsMap(activeHash),
            globalWallpaper = prefs.readGlobalWallpaper(activeHash),
            chatWallpapers = prefs.readChatWallpapers(activeHash)
        )
    }

    fun recordInteraction() {
        lastInteractionAtMs = System.currentTimeMillis()
    }

    fun clearToast() {
        _state.update { it.copy(toastMessage = null) }
    }

    fun showToast(message: String) {
        _state.update { it.copy(toastMessage = message) }
    }

    fun setWorkspaceTab(tab: String) {
        recordInteraction()
        _state.update { it.copy(activeWorkspaceTab = tab) }
    }

    // --- Calculator ---

    fun addCalcHistory(expression: String, result: String) {
        val entry = MathEntry(
            id = UUID.randomUUID().toString(),
            expression = expression,
            result = result,
            at = System.currentTimeMillis()
        )
        val next = (listOf(entry) + _state.value.calcHistory).take(30)
        prefs.writeCalcHistory(next)
        _state.update { it.copy(calcHistory = next) }
    }

    fun clearCalcHistory() {
        prefs.clearCalcHistory()
        _state.update { it.copy(calcHistory = emptyList()) }
    }

    fun attemptUnlock(rawExpr: String, onResult: (Boolean) -> Unit) {
        if (_state.value.isVerifying) return
        val normalized = E2eeCrypto.normalizeSecretExpression(rawExpr)
        if (normalized.isEmpty()) {
            onResult(false)
            return
        }
        _state.update { it.copy(isVerifying = true) }
        viewModelScope.launch {
            val prefsNow = _state.value.calcPrefs
            val localIdentity = _state.value.identity

            val matched = withContext(Dispatchers.Default) {
                if (prefsNow.hasCustomCode && !prefsNow.pinHash.isNullOrBlank() && !prefsNow.pinSalt.isNullOrBlank()) {
                    E2eeCrypto.verifySecretCode(
                        normalized,
                        prefsNow.pinHash,
                        prefsNow.pinSalt,
                        prefsNow.pinIterations ?: AppLimits.PBKDF2_ROUNDS
                    )
                } else {
                    E2eeCrypto.matchesFactoryDefaultCode(normalized)
                }
            }

            if (!matched) {
                // Also check remote account PIN if local prefs were cleared but identity exists
                if (localIdentity != null) {
                    val remote = runCatching { repo.fetchPhoneAccountByHash(localIdentity.phoneHash) }.getOrNull()
                    if (remote != null && remote.pinHash.isNotBlank() && remote.pinSalt.isNotBlank()) {
                        val remoteMatch = withContext(Dispatchers.Default) {
                            E2eeCrypto.verifySecretCode(normalized, remote.pinHash, remote.pinSalt, remote.pinIterations)
                        }
                        if (remoteMatch) {
                            val unlockedKey = withContext(Dispatchers.Default) {
                                runCatching {
                                    E2eeCrypto.unwrapPrivateKey(
                                        remote.wrappedPrivateKey,
                                        remote.wrapIv,
                                        remote.wrapSalt,
                                        normalized,
                                        remote.pinIterations
                                    )
                                }.getOrNull()
                            }
                            if (unlockedKey != null) {
                                privateKey = unlockedKey
                                lastUnlockedCode = normalized
                                val syncedPrefs = prefsNow.copy(
                                    hasCustomCode = true,
                                    pinHash = remote.pinHash,
                                    pinSalt = remote.pinSalt,
                                    pinIterations = remote.pinIterations,
                                    triggerMode = remote.triggerMode,
                                    autoLockMinutes = remote.autoLockMinutes
                                )
                                prefs.writeCalcPrefs(syncedPrefs)
                                onUnlockSucceeded(localIdentity, remote, syncedPrefs)
                                onResult(true)
                                return@launch
                            }
                        }
                    }
                }
                _state.update { it.copy(isVerifying = false) }
                onResult(false)
                return@launch
            }

            lastUnlockedCode = normalized
            if (localIdentity != null) {
                val remote = runCatching { repo.fetchPhoneAccountByHash(localIdentity.phoneHash) }.getOrNull()
                if (remote != null) {
                    val key = withContext(Dispatchers.Default) {
                        runCatching {
                            E2eeCrypto.unwrapPrivateKey(
                                remote.wrappedPrivateKey,
                                remote.wrapIv,
                                remote.wrapSalt,
                                normalized,
                                remote.pinIterations
                            )
                        }.getOrNull()
                    }
                    privateKey = key
                    onUnlockSucceeded(localIdentity, remote, prefsNow, needsPin = (key == null))
                } else {
                    // Account missing on server -> allow fresh activation
                    privateKey = null
                    _state.update {
                        it.copy(
                            isVerifying = false,
                            isUnlocked = true,
                            route = ScreenRoute.Workspace,
                            account = null,
                            hasUnlockedKey = false,
                            needsUnlockPinForAccount = false
                        )
                    }
                    startAutoLockTimer()
                }
            } else {
                _state.update {
                    it.copy(
                        isVerifying = false,
                        isUnlocked = true,
                        route = ScreenRoute.Workspace,
                        hasUnlockedKey = false,
                        needsUnlockPinForAccount = false
                    )
                }
                startAutoLockTimer()
            }
            onResult(true)
        }
    }

    private fun onUnlockSucceeded(
        identity: LocalIdentity,
        remote: PhoneAccountDoc,
        calcPrefs: LocalCalculatorPrefs,
        needsPin: Boolean = false
    ) {
        lastInteractionAtMs = System.currentTimeMillis()
        val updatedIdentity = identity.copy(displayName = remote.displayName)
        val nextPrefs = calcPrefs.copy(activeDisplayName = remote.displayName)
        prefs.writeCalcPrefs(nextPrefs)
        reloadAccountScopedPrefs(identity.phoneHash)
        _state.update {
            it.copy(
                isVerifying = false,
                isUnlocked = true,
                route = ScreenRoute.Workspace,
                calcPrefs = nextPrefs,
                identity = updatedIdentity,
                account = remote,
                hasUnlockedKey = privateKey != null,
                needsUnlockPinForAccount = needsPin
            )
        }
        if (privateKey != null) {
            startAccountObservers(identity.phoneHash)
        }
        startAutoLockTimer()
    }

    private fun reloadAccountScopedPrefs(phoneHash: String) {
        _state.update {
            it.copy(
                uiSettings = prefs.readUiSettings(phoneHash),
                savedContacts = prefs.readSavedContacts(phoneHash),
                pinnedIds = prefs.readPinnedIds(phoneHash),
                archivedIds = prefs.readArchivedIds(phoneHash),
                mutedIds = prefs.readMutedIds(phoneHash),
                starredMsgIds = prefs.readStarredMsgIds(phoneHash),
                seenStatusIds = prefs.readSeenStatusIds(phoneHash),
                lastSeenMap = prefs.readLastSeenMap(phoneHash),
                lastPreviewsMap = prefs.readLastPreviewsMap(phoneHash),
                globalWallpaper = prefs.readGlobalWallpaper(phoneHash),
                chatWallpapers = prefs.readChatWallpapers(phoneHash)
            )
        }
    }

    // --- Activation ---

    suspend fun checkPhoneAccount(dialCode: String, localPhone: String): Triple<String, String, PhoneAccountDoc?> {
        val e164 = PhoneUtils.normalizePhoneE164(dialCode, localPhone)
            ?: error("رقم الهاتف غير صالح. يرجى التأكد من الرقم ورمز الدولة.")
        val (hash, doc) = repo.lookupPhoneByE164(e164)
        return Triple(e164, hash, doc)
    }

    fun activatePhoneAccount(
        e164: String,
        displayName: String,
        secretCodeInput: String,
        existingAccount: PhoneAccountDoc?,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (_state.value.isActivating) return
        _state.update { it.copy(isActivating = true) }
        viewModelScope.launch {
            runCatching {
                val phoneHash = PhoneUtils.hashPhoneNumber(e164)
                val codeToUse = E2eeCrypto.normalizeSecretExpression(
                    secretCodeInput.ifBlank { lastUnlockedCode.orEmpty() }
                )
                if (!E2eeCrypto.isValidSecretExpression(codeToUse)) {
                    error("أدخل رمز سري حسابي مكوّن من 3 إلى 32 رمزاً (أرقام أو عمليات).")
                }

                if (existingAccount != null) {
                    val ok = withContext(Dispatchers.Default) {
                        E2eeCrypto.verifySecretCode(
                            codeToUse,
                            existingAccount.pinHash,
                            existingAccount.pinSalt,
                            existingAccount.pinIterations
                        )
                    }
                    if (!ok) error("الرمز السري لا يطابق هذا الرقم.")
                    val key = withContext(Dispatchers.Default) {
                        E2eeCrypto.unwrapPrivateKey(
                            existingAccount.wrappedPrivateKey,
                            existingAccount.wrapIv,
                            existingAccount.wrapSalt,
                            codeToUse,
                            existingAccount.pinIterations
                        )
                    }
                    privateKey = key
                    val nextPrefs = _state.value.calcPrefs.copy(
                        hasCustomCode = true,
                        pinHash = existingAccount.pinHash,
                        pinSalt = existingAccount.pinSalt,
                        pinIterations = existingAccount.pinIterations,
                        triggerMode = existingAccount.triggerMode,
                        autoLockMinutes = existingAccount.autoLockMinutes,
                        activePhoneNumber = e164,
                        activePhoneHash = phoneHash,
                        activeDisplayName = existingAccount.displayName
                    )
                    prefs.writeCalcPrefs(nextPrefs)
                    val id = LocalIdentity(e164, phoneHash, existingAccount.displayName)
                    reloadAccountScopedPrefs(phoneHash)
                    _state.update {
                        it.copy(
                            isActivating = false,
                            calcPrefs = nextPrefs,
                            identity = id,
                            account = existingAccount,
                            hasUnlockedKey = true,
                            needsUnlockPinForAccount = false
                        )
                    }
                    startAccountObservers(phoneHash)
                } else {
                    val cleanName = repo.sanitizeDisplayName(displayName)
                    val (pair, pinHash, wrapped) = withContext(Dispatchers.Default) {
                        val kp = E2eeCrypto.generateIdentityKeyPair()
                        val ph = E2eeCrypto.hashSecretCode(codeToUse, null, AppLimits.PBKDF2_ROUNDS)
                        val wk = E2eeCrypto.wrapPrivateKey(kp.privateKey, codeToUse, AppLimits.PBKDF2_ROUNDS)
                        Triple(kp, ph, wk)
                    }
                    val created = repo.createPhoneAccount(
                        phoneHash = phoneHash,
                        displayName = cleanName,
                        publicKeySpki = pair.publicKeySpki,
                        keyFingerprint = pair.keyFingerprint,
                        pinHash = pinHash.hash,
                        pinSalt = pinHash.salt,
                        pinIterations = pinHash.iterations,
                        wrappedPrivateKey = wrapped.wrappedPrivateKey,
                        wrapIv = wrapped.wrapIv,
                        wrapSalt = wrapped.wrapSalt,
                        triggerMode = _state.value.calcPrefs.triggerMode,
                        autoLockMinutes = _state.value.calcPrefs.autoLockMinutes
                    )
                    privateKey = pair.privateKey
                    val nextPrefs = _state.value.calcPrefs.copy(
                        hasCustomCode = true,
                        pinHash = pinHash.hash,
                        pinSalt = pinHash.salt,
                        pinIterations = pinHash.iterations,
                        activePhoneNumber = e164,
                        activePhoneHash = phoneHash,
                        activeDisplayName = cleanName
                    )
                    prefs.writeCalcPrefs(nextPrefs)
                    val id = LocalIdentity(e164, phoneHash, cleanName)
                    reloadAccountScopedPrefs(phoneHash)
                    _state.update {
                        it.copy(
                            isActivating = false,
                            calcPrefs = nextPrefs,
                            identity = id,
                            account = created,
                            hasUnlockedKey = true,
                            needsUnlockPinForAccount = false
                        )
                    }
                    startAccountObservers(phoneHash)
                }
            }.onSuccess {
                onSuccess()
            }.onFailure { err ->
                _state.update { it.copy(isActivating = false) }
                onError(err.message ?: "حدث خطأ أثناء تفعيل الرقم.")
            }
        }
    }

    fun unlockExistingAccountKey(secretCode: String, onError: (String) -> Unit) {
        val acc = _state.value.account ?: return
        val normalized = E2eeCrypto.normalizeSecretExpression(secretCode)
        viewModelScope.launch {
            runCatching {
                val key = withContext(Dispatchers.Default) {
                    E2eeCrypto.unwrapPrivateKey(
                        acc.wrappedPrivateKey,
                        acc.wrapIv,
                        acc.wrapSalt,
                        normalized,
                        acc.pinIterations
                    )
                }
                privateKey = key
                _state.update {
                    it.copy(hasUnlockedKey = true, needsUnlockPinForAccount = false)
                }
                startAccountObservers(acc.phoneHash)
                showToast("تم فك تشفير المفاتيح بنجاح")
            }.onFailure {
                onError("الرمز السري غير صحيح")
            }
        }
    }

    // --- Observers & Presence ---

    private fun startAccountObservers(phoneHash: String) {
        conversationsJob?.cancel()
        sessionsJob?.cancel()
        presenceJob?.cancel()

        conversationsJob = viewModelScope.launch {
            repo.observeConversations(phoneHash).collect { list ->
                _state.update { it.copy(conversations = list) }
            }
        }

        sessionsJob = viewModelScope.launch {
            repo.observeDeviceSessions(phoneHash).collect { sessions ->
                _state.update { it.copy(deviceSessions = sessions) }
            }
        }

        presenceJob = viewModelScope.launch {
            val sid = _state.value.currentSessionId
            repo.upsertDeviceSession(phoneHash, sid, repo.detectDeviceLabel())
            while (true) {
                repo.updatePhonePresence(phoneHash, true)
                delay(45_000L)
            }
        }
    }

    private fun startAutoLockTimer() {
        autoLockJob?.cancel()
        autoLockJob = viewModelScope.launch {
            while (_state.value.isUnlocked) {
                delay(15_000L)
                val minutes = _state.value.calcPrefs.autoLockMinutes
                if (minutes > 0) {
                    val elapsed = System.currentTimeMillis() - lastInteractionAtMs
                    if (elapsed >= minutes * 60_000L) {
                        lockVault()
                    }
                }
            }
        }
    }

    fun onAppBackgrounded() {
        if (_state.value.isUnlocked && _state.value.uiSettings.lockOnHide) {
            lockVault()
        }
    }

    fun lockVault() {
        val hash = _state.value.identity?.phoneHash
        if (hash != null) {
            viewModelScope.launch { repo.updatePhonePresence(hash, false) }
        }
        conversationsJob?.cancel()
        sessionsJob?.cancel()
        presenceJob?.cancel()
        autoLockJob?.cancel()
        privateKey = null
        lastUnlockedCode = null
        _state.update {
            it.copy(
                isUnlocked = false,
                hasUnlockedKey = false,
                route = ScreenRoute.Calculator,
                conversations = emptyList(),
                deviceSessions = emptyList()
            )
        }
    }

    fun switchNumber() {
        val hash = _state.value.identity?.phoneHash
        if (hash != null) {
            viewModelScope.launch { repo.updatePhonePresence(hash, false) }
        }
        conversationsJob?.cancel()
        sessionsJob?.cancel()
        presenceJob?.cancel()
        privateKey = null
        val cleared = _state.value.calcPrefs.copy(
            activePhoneHash = null,
            activePhoneNumber = null,
            activeDisplayName = null
        )
        prefs.writeCalcPrefs(cleared)
        _state.update {
            it.copy(
                calcPrefs = cleared,
                identity = null,
                account = null,
                hasUnlockedKey = false,
                needsUnlockPinForAccount = false,
                conversations = emptyList(),
                deviceSessions = emptyList(),
                route = ScreenRoute.Workspace
            )
        }
    }

    // --- Navigation ---

    fun openDirectChat(convId: String) {
        recordInteraction()
        _state.update { it.copy(route = ScreenRoute.DirectChat(convId)) }
    }

    fun openGroupChat(groupId: String) {
        recordInteraction()
        _state.update { it.copy(route = ScreenRoute.GroupChat(groupId)) }
    }

    fun openChannel(channelId: String) {
        recordInteraction()
        _state.update { it.copy(route = ScreenRoute.ChannelView(channelId)) }
    }

    fun openSettings() {
        recordInteraction()
        _state.update { it.copy(route = ScreenRoute.Settings) }
    }

    fun navigateToWorkspace() {
        recordInteraction()
        _state.update { it.copy(route = ScreenRoute.Workspace) }
    }

    // --- Profile & Settings ---

    fun updateDisplayName(newName: String) {
        val acc = _state.value.account ?: return
        viewModelScope.launch {
            runCatching {
                val clean = repo.updateDisplayNameEverywhere(acc.phoneHash, newName, _state.value.conversations)
                val updatedAcc = acc.copy(displayName = clean)
                val updatedId = _state.value.identity?.copy(displayName = clean)
                val nextPrefs = _state.value.calcPrefs.copy(activeDisplayName = clean)
                prefs.writeCalcPrefs(nextPrefs)
                _state.update { it.copy(account = updatedAcc, identity = updatedId, calcPrefs = nextPrefs) }
                showToast("تم تحديث الاسم")
            }.onFailure { showToast("تعذّر تحديث الاسم") }
        }
    }

    fun updateBio(newBio: String) {
        val acc = _state.value.account ?: return
        viewModelScope.launch {
            runCatching {
                repo.updatePhoneProfile(acc.phoneHash, bio = newBio)
                _state.update { it.copy(account = acc.copy(bio = newBio.trim().take(AppLimits.MAX_BIO_LENGTH))) }
                showToast("تم تحديث النبذة")
            }.onFailure { showToast("تعذّر تحديث النبذة") }
        }
    }

    fun updateAvatarFromUri(context: Context, uri: Uri) {
        val acc = _state.value.account ?: return
        viewModelScope.launch {
            val img = withContext(Dispatchers.IO) {
                ImageUtils.compressUriToBase64(context, uri, maxDimensionPx = 320, maxBytes = 110_000)
            }
            if (img == null || img.dataUrl.length > AppLimits.MAX_AVATAR_DATA_URL_LENGTH) {
                showToast("تعذّر ضغط الصورة أو حجمها كبير جداً")
                return@launch
            }
            runCatching {
                repo.updatePhoneProfile(acc.phoneHash, avatarDataUrl = img.dataUrl)
                _state.update { it.copy(account = acc.copy(avatarDataUrl = img.dataUrl)) }
                showToast("تم تحديث الصورة الشخصية")
            }.onFailure { showToast("تعذّر حفظ الصورة الشخصية") }
        }
    }

    fun updatePrivacySettings(next: ProfilePrivacySettings) {
        val acc = _state.value.account ?: return
        viewModelScope.launch {
            runCatching {
                repo.updatePhoneProfile(acc.phoneHash, privacySettings = next)
                _state.update { it.copy(account = acc.copy(privacySettings = next)) }
                showToast("تم حفظ إعدادات الخصوصية")
            }.onFailure { showToast("تعذّر حفظ الخصوصية") }
        }
    }

    fun updateUiSettings(next: AppUiSettings) {
        val hash = _state.value.identity?.phoneHash
        prefs.writeUiSettings(next, hash)
        _state.update { it.copy(uiSettings = next) }
    }

    fun updateCalcBehavior(triggerMode: String, autoLockMinutes: Int) {
        val nextPrefs = _state.value.calcPrefs.copy(triggerMode = triggerMode, autoLockMinutes = autoLockMinutes)
        prefs.writeCalcPrefs(nextPrefs)
        _state.update { it.copy(calcPrefs = nextPrefs) }
        val acc = _state.value.account
        if (acc != null) {
            viewModelScope.launch {
                runCatching { repo.updatePhonePrefs(acc.phoneHash, triggerMode, autoLockMinutes) }
                _state.update { it.copy(account = acc.copy(triggerMode = triggerMode, autoLockMinutes = autoLockMinutes)) }
            }
        }
        showToast("تم حفظ إعدادات القفل")
    }

    fun changeSecretCode(oldCode: String, newCode: String, onDone: (Boolean, String) -> Unit) {
        val acc = _state.value.account ?: return onDone(false, "لا يوجد حساب مفعل")
        val key = privateKey ?: return onDone(false, "مفتاح التشفير غير مفكوك")
        val oldNorm = E2eeCrypto.normalizeSecretExpression(oldCode)
        val newNorm = E2eeCrypto.normalizeSecretExpression(newCode)
        if (!E2eeCrypto.isValidSecretExpression(newNorm)) {
            onDone(false, "يجب أن يكون الرمز من 3 إلى 32 خانة (أرقام أو عمليات).")
            return
        }
        viewModelScope.launch {
            val verified = withContext(Dispatchers.Default) {
                E2eeCrypto.verifySecretCode(oldNorm, acc.pinHash, acc.pinSalt, acc.pinIterations)
            }
            if (!verified) {
                onDone(false, "الرمز السري الحالي غير صحيح.")
                return@launch
            }
            runCatching {
                val (newPin, newWrap) = withContext(Dispatchers.Default) {
                    val ph = E2eeCrypto.hashSecretCode(newNorm, null, AppLimits.PBKDF2_ROUNDS)
                    val wk = E2eeCrypto.wrapPrivateKey(key, newNorm, AppLimits.PBKDF2_ROUNDS)
                    ph to wk
                }
                repo.updatePhoneSecurity(
                    phoneHash = acc.phoneHash,
                    pinHash = newPin.hash,
                    pinSalt = newPin.salt,
                    pinIterations = newPin.iterations,
                    wrappedPrivateKey = newWrap.wrappedPrivateKey,
                    wrapIv = newWrap.wrapIv,
                    wrapSalt = newWrap.wrapSalt,
                    triggerMode = _state.value.calcPrefs.triggerMode,
                    autoLockMinutes = _state.value.calcPrefs.autoLockMinutes
                )
                val nextPrefs = _state.value.calcPrefs.copy(
                    hasCustomCode = true,
                    pinHash = newPin.hash,
                    pinSalt = newPin.salt,
                    pinIterations = newPin.iterations
                )
                prefs.writeCalcPrefs(nextPrefs)
                lastUnlockedCode = newNorm
                _state.update {
                    it.copy(
                        calcPrefs = nextPrefs,
                        account = acc.copy(
                            pinHash = newPin.hash,
                            pinSalt = newPin.salt,
                            pinIterations = newPin.iterations,
                            wrappedPrivateKey = newWrap.wrappedPrivateKey,
                            wrapIv = newWrap.wrapIv,
                            wrapSalt = newWrap.wrapSalt
                        )
                    )
                }
                onDone(true, "تم تغيير الرمز السري وإعادة تغليف المفاتيح بنجاح.")
            }.onFailure {
                onDone(false, it.message ?: "تعذّر تغيير الرمز السري.")
            }
        }
    }

    fun revokeSession(sessionId: String) {
        val hash = _state.value.identity?.phoneHash ?: return
        viewModelScope.launch {
            runCatching { repo.revokeDeviceSession(hash, sessionId) }
                .onSuccess { showToast("تم إلغاء الجلسة") }
        }
    }

    fun deleteSession(sessionId: String) {
        val hash = _state.value.identity?.phoneHash ?: return
        viewModelScope.launch {
            runCatching { repo.deleteDeviceSession(hash, sessionId) }
                .onSuccess { showToast("تم حذف الجلسة") }
        }
    }

    fun setWallpaper(config: ChatWallpaperConfig, convId: String? = null) {
        val hash = _state.value.identity?.phoneHash
        if (convId == null) {
            prefs.writeGlobalWallpaper(config, hash)
            _state.update { it.copy(globalWallpaper = config) }
            showToast("تم تطبيق الخلفية على جميع الدردشات")
        } else {
            prefs.writeChatWallpaper(convId, config, hash)
            _state.update { it.copy(chatWallpapers = prefs.readChatWallpapers(hash)) }
            showToast("تم تطبيق الخلفية على هذه الدردشة")
        }
    }

    // --- Contacts & Conversations ---

    fun startChatWithPhone(
        dialCode: String,
        localPhone: String,
        customAlias: String,
        onError: (String) -> Unit,
        onOpened: (String) -> Unit
    ) {
        val acc = _state.value.account ?: return
        val e164 = PhoneUtils.normalizePhoneE164(dialCode, localPhone)
            ?: return onError("رقم الهاتف غير صالح.")
        viewModelScope.launch {
            runCatching {
                val (peerHash, peer) = repo.lookupPhoneByE164(e164)
                if (peer == null) error("هذا الرقم غير مسجل في التطبيق بعد.")
                val saved = SavedContact(
                    phoneHash = peerHash,
                    e164 = e164,
                    displayName = customAlias.trim().ifEmpty { peer.displayName },
                    localName = customAlias.trim().takeIf { it.isNotEmpty() },
                    publicName = peer.displayName,
                    publicKeySpki = peer.publicKeySpki,
                    keyFingerprint = peer.keyFingerprint
                )
                val updatedContacts = prefs.upsertContact(saved, acc.phoneHash)
                val conv = repo.startOrOpenConversation(
                    meHash = acc.phoneHash,
                    meName = acc.displayName,
                    mePub = acc.publicKeySpki,
                    meFp = acc.keyFingerprint,
                    peerHash = peer.phoneHash,
                    peerName = peer.displayName,
                    peerPub = peer.publicKeySpki,
                    peerFp = peer.keyFingerprint
                )
                _state.update { it.copy(savedContacts = updatedContacts) }
                onOpened(conv.id)
                openDirectChat(conv.id)
            }.onFailure { onError(it.message ?: "تعذّر بدء المحادثة.") }
        }
    }

    fun startChatWithExistingContact(contactHash: String, fallbackName: String = "", fallbackPub: String = "", fallbackFp: String = "") {
        val acc = _state.value.account ?: return
        viewModelScope.launch {
            runCatching {
                val peer = repo.fetchPhoneAccountByHash(contactHash)
                val conv = repo.startOrOpenConversation(
                    meHash = acc.phoneHash,
                    meName = acc.displayName,
                    mePub = acc.publicKeySpki,
                    meFp = acc.keyFingerprint,
                    peerHash = contactHash,
                    peerName = peer?.displayName ?: fallbackName.ifEmpty { "مستخدم" },
                    peerPub = peer?.publicKeySpki ?: fallbackPub,
                    peerFp = peer?.keyFingerprint ?: fallbackFp
                )
                openDirectChat(conv.id)
            }.onFailure { showToast("تعذّر فتح المحادثة") }
        }
    }

    fun openSelfNotes() {
        val acc = _state.value.account ?: return
        viewModelScope.launch {
            runCatching {
                val conv = repo.ensureSelfConversation(acc.phoneHash, acc.displayName, acc.publicKeySpki, acc.keyFingerprint)
                openDirectChat(conv.id)
            }.onFailure { showToast("تعذّر فتح الملاحظات") }
        }
    }

    fun updateContactAlias(contactHash: String, alias: String) {
        val myHash = _state.value.identity?.phoneHash ?: return
        val existing = _state.value.savedContacts.find { it.phoneHash == contactHash } ?: return
        val next = existing.copy(
            localName = alias.trim().takeIf { it.isNotEmpty() },
            displayName = alias.trim().ifEmpty { existing.publicName ?: existing.displayName }
        )
        _state.update { it.copy(savedContacts = prefs.upsertContact(next, myHash)) }
        showToast("تم تحديث الاسم المحلي")
    }

    fun toggleContactFavorite(contactHash: String) {
        val myHash = _state.value.identity?.phoneHash ?: return
        val list = _state.value.savedContacts.map {
            if (it.phoneHash == contactHash) it.copy(isFavorite = !it.isFavorite) else it
        }
        prefs.writeSavedContacts(list, myHash)
        _state.update { it.copy(savedContacts = list) }
    }

    fun removeContact(contactHash: String) {
        val myHash = _state.value.identity?.phoneHash ?: return
        _state.update { it.copy(savedContacts = prefs.removeContact(contactHash, myHash)) }
        showToast("تم حذف جهة الاتصال")
    }

    fun toggleConvPinned(convId: String) {
        val hash = _state.value.identity?.phoneHash
        _state.update { it.copy(pinnedIds = prefs.togglePinned(convId, hash)) }
    }

    fun toggleConvArchived(convId: String) {
        val hash = _state.value.identity?.phoneHash
        _state.update { it.copy(archivedIds = prefs.toggleArchived(convId, hash)) }
    }

    fun toggleConvMuted(convId: String) {
        val hash = _state.value.identity?.phoneHash
        _state.update { it.copy(mutedIds = prefs.toggleMuted(convId, hash)) }
    }

    fun toggleStarredMsg(msgId: String) {
        val hash = _state.value.identity?.phoneHash
        _state.update { it.copy(starredMsgIds = prefs.toggleStarred(msgId, hash)) }
    }

    fun markConvSeenLocal(convId: String, ms: Long) {
        val hash = _state.value.identity?.phoneHash
        _state.update { it.copy(lastSeenMap = prefs.markConvSeen(convId, ms, hash)) }
    }

    fun saveLastPreview(convId: String, preview: CachedLastPreview) {
        val hash = _state.value.identity?.phoneHash
        _state.update { it.copy(lastPreviewsMap = prefs.saveLastPreview(convId, preview, hash)) }
    }

    fun markStatusSeen(statusId: String) {
        val hash = _state.value.identity?.phoneHash
        _state.update { it.copy(seenStatusIds = prefs.markStatusSeen(statusId, hash)) }
    }

    fun clearLocalContacts() {
        val hash = _state.value.identity?.phoneHash
        prefs.clearSavedContacts(hash)
        _state.update { it.copy(savedContacts = emptyList()) }
        showToast("تم مسح جهات الاتصال المحلية")
    }

    fun resolvePeerDisplayName(conv: ThreadRecord): String {
        val myHash = _state.value.identity?.phoneHash ?: ""
        if (conv.isSelf) return "ملاحظاتي المشفرة"
        val peerHash = if (conv.aPhoneHash == myHash) conv.bPhoneHash else conv.aPhoneHash
        val peerFallback = if (conv.aPhoneHash == myHash) conv.bName else conv.aName
        val saved = _state.value.savedContacts.find { it.phoneHash == peerHash }
        return prefs.resolveContactDisplayName(saved?.localName, saved?.publicName, peerFallback, saved?.let { PhoneUtils.formatPhoneDisplay(it.e164) })
    }

    override fun onCleared() {
        super.onCleared()
        privateKey = null
    }
}
