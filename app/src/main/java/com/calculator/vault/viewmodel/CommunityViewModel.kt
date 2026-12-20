package com.calculator.vault.viewmodel

import android.content.Context
import android.net.Uri
import com.calculator.vault.core.ImageUtils
import com.calculator.vault.data.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CommunityUiState(
    val statuses: List<StatusUpdateDoc> = emptyList(),
    val groups: List<GroupDoc> = emptyList(),
    val channels: List<ChannelDoc> = emptyList(),
    val callHistory: List<CallHistoryItem> = emptyList(),
    val isLoadingCalls: Boolean = false,
    val selectedGroupMessages: List<GroupMessageDoc> = emptyList(),
    val selectedChannelPosts: List<ChannelPostDoc> = emptyList(),
    val isBusy: Boolean = false
)

class CommunityController(
    private val repo: FirestoreRepository,
    private val scope: CoroutineScope,
    private val onToast: (String) -> Unit
) {
    private val _state = MutableStateFlow(CommunityUiState())
    val state: StateFlow<CommunityUiState> = _state.asStateFlow()

    private var baseJob: Job? = null
    private var groupMsgsJob: Job? = null
    private var channelPostsJob: Job? = null

    fun start(myPhoneHash: String) {
        baseJob?.cancel()
        baseJob = scope.launch {
            launch {
                repo.observeStatuses().collect { list ->
                    _state.update { it.copy(statuses = list) }
                }
            }
            launch {
                repo.observeMyGroups(myPhoneHash).collect { list ->
                    _state.update { it.copy(groups = list) }
                }
            }
            launch {
                repo.observeChannels().collect { list ->
                    _state.update { it.copy(channels = list) }
                }
            }
        }
    }

    fun stop() {
        baseJob?.cancel()
        groupMsgsJob?.cancel()
        channelPostsJob?.cancel()
        _state.value = CommunityUiState()
    }

    fun refreshCalls(conversations: List<ThreadRecord>, myPhoneHash: String) {
        scope.launch {
            _state.update { it.copy(isLoadingCalls = true) }
            val items = runCatching { repo.fetchCallHistory(conversations, myPhoneHash) }
                .getOrDefault(emptyList())
            _state.update { it.copy(callHistory = items, isLoadingCalls = false) }
        }
    }

    // --- Statuses ---

    fun publishTextStatus(
        author: PhoneAccountDoc,
        text: String,
        bgColor: String,
        privacyMode: String,
        allowedHashes: List<String>,
        onDone: () -> Unit
    ) {
        if (text.isBlank()) return
        _state.update { it.copy(isBusy = true) }
        scope.launch {
            runCatching {
                repo.publishStatus(
                    authorHash = author.phoneHash,
                    authorName = author.displayName,
                    authorAvatar = author.avatarDataUrl.takeIf { it.isNotBlank() },
                    kind = "text",
                    text = text,
                    bgColor = bgColor,
                    privacyMode = privacyMode,
                    allowedHashes = allowedHashes
                )
                onToast("تم نشر الحالة")
                onDone()
            }.onFailure { onToast("تعذّر نشر الحالة") }
            _state.update { it.copy(isBusy = false) }
        }
    }

    fun publishImageStatus(
        context: Context,
        uri: Uri,
        author: PhoneAccountDoc,
        caption: String,
        privacyMode: String,
        allowedHashes: List<String>,
        onDone: () -> Unit
    ) {
        _state.update { it.copy(isBusy = true) }
        scope.launch {
            runCatching {
                val img = withContext(Dispatchers.IO) {
                    ImageUtils.compressUriToBase64(context, uri, maxDimensionPx = 860, maxBytes = 240_000)
                } ?: error("تعذّر قراءة الصورة")
                repo.publishStatus(
                    authorHash = author.phoneHash,
                    authorName = author.displayName,
                    authorAvatar = author.avatarDataUrl.takeIf { it.isNotBlank() },
                    kind = "image",
                    imageDataUrl = img.dataUrl,
                    caption = caption,
                    privacyMode = privacyMode,
                    allowedHashes = allowedHashes
                )
                onToast("تم نشر صورة الحالة")
                onDone()
            }.onFailure { onToast(it.message ?: "تعذّر نشر الصورة") }
            _state.update { it.copy(isBusy = false) }
        }
    }

    fun deleteStatus(statusId: String) {
        scope.launch {
            runCatching { repo.deleteStatus(statusId) }
                .onSuccess { onToast("تم حذف الحالة") }
                .onFailure { onToast("تعذّر حذف الحالة") }
        }
    }

    // --- Groups ---

    fun observeGroup(groupId: String) {
        groupMsgsJob?.cancel()
        _state.update { it.copy(selectedGroupMessages = emptyList()) }
        groupMsgsJob = scope.launch {
            repo.observeGroupMessages(groupId).collect { list ->
                _state.update { it.copy(selectedGroupMessages = list) }
            }
        }
    }

    fun clearObservedGroup() {
        groupMsgsJob?.cancel()
        _state.update { it.copy(selectedGroupMessages = emptyList()) }
    }

    fun createGroup(
        name: String,
        desc: String,
        creator: PhoneAccountDoc,
        members: List<Pair<String, String>>,
        onCreated: (String) -> Unit
    ) {
        if (name.isBlank()) return
        _state.update { it.copy(isBusy = true) }
        scope.launch {
            runCatching {
                val created = repo.createGroup(name, desc, creator.phoneHash, creator.displayName, members)
                onToast("تم إنشاء المجموعة")
                onCreated(created.id)
            }.onFailure { onToast("تعذّر إنشاء المجموعة") }
            _state.update { it.copy(isBusy = false) }
        }
    }

    fun joinGroupByCode(code: String, user: PhoneAccountDoc, onJoined: (String) -> Unit, onError: (String) -> Unit) {
        if (code.isBlank()) return
        _state.update { it.copy(isBusy = true) }
        scope.launch {
            runCatching {
                val group = repo.joinGroupByInviteCode(code, user.phoneHash, user.displayName)
                onToast("تم الانضمام إلى ${group.name}")
                onJoined(group.id)
            }.onFailure { onError(it.message ?: "تعذّر الانضمام") }
            _state.update { it.copy(isBusy = false) }
        }
    }

    fun sendGroupText(groupId: String, sender: PhoneAccountDoc, text: String, replyTo: ReplyQuote? = null, onSent: () -> Unit = {}) {
        if (text.isBlank()) return
        scope.launch {
            runCatching {
                repo.sendGroupMessage(groupId, sender.phoneHash, sender.displayName, "text", text.trim(), replyTo = replyTo)
                onSent()
            }.onFailure { onToast("تعذّر إرسال الرسالة") }
        }
    }

    fun sendGroupImage(context: Context, uri: Uri, groupId: String, sender: PhoneAccountDoc, caption: String, replyTo: ReplyQuote? = null, onSent: () -> Unit = {}) {
        scope.launch {
            runCatching {
                val img = withContext(Dispatchers.IO) {
                    ImageUtils.compressUriToBase64(context, uri, maxDimensionPx = 860, maxBytes = 240_000)
                } ?: error("تعذّر قراءة الصورة")
                repo.sendGroupMessage(groupId, sender.phoneHash, sender.displayName, "image", caption.trim(), mediaData = img.dataUrl, replyTo = replyTo)
                onSent()
            }.onFailure { onToast("تعذّر إرسال الصورة") }
        }
    }

    fun toggleGroupReaction(groupId: String, msg: GroupMessageDoc, myHash: String, emoji: String) {
        val next = if (msg.reactions[myHash] == emoji) null else emoji
        scope.launch {
            runCatching { repo.toggleGroupReaction(groupId, msg.id, myHash, next) }
        }
    }

    fun leaveGroup(groupId: String, actor: PhoneAccountDoc, onLeft: () -> Unit) {
        scope.launch {
            runCatching {
                repo.leaveOrRemoveGroupMember(groupId, actor.phoneHash, actor.displayName, actor.phoneHash, actor.displayName)
                onToast("تمت مغادرة المجموعة")
                onLeft()
            }.onFailure { onToast("تعذّرت مغادرة المجموعة") }
        }
    }

    // --- Channels ---

    fun observeChannel(channelId: String) {
        channelPostsJob?.cancel()
        _state.update { it.copy(selectedChannelPosts = emptyList()) }
        channelPostsJob = scope.launch {
            repo.observeChannelPosts(channelId).collect { list ->
                _state.update { it.copy(selectedChannelPosts = list) }
            }
        }
    }

    fun clearObservedChannel() {
        channelPostsJob?.cancel()
        _state.update { it.copy(selectedChannelPosts = emptyList()) }
    }

    fun createChannel(name: String, desc: String, owner: PhoneAccountDoc, onCreated: (String) -> Unit) {
        if (name.isBlank()) return
        _state.update { it.copy(isBusy = true) }
        scope.launch {
            runCatching {
                val created = repo.createChannel(name, desc, owner.phoneHash, owner.displayName)
                onToast("تم إنشاء القناة")
                onCreated(created.id)
            }.onFailure { onToast("تعذّر إنشاء القناة") }
            _state.update { it.copy(isBusy = false) }
        }
    }

    fun toggleFollowChannel(channel: ChannelDoc, myHash: String) {
        val isFollowing = channel.followerHashes.contains(myHash)
        scope.launch {
            runCatching { repo.toggleFollowChannel(channel, myHash, !isFollowing) }
                .onSuccess { onToast(if (!isFollowing) "تمت متابعة القناة" else "تم إلغاء المتابعة") }
        }
    }

    fun publishChannelTextPost(channelId: String, author: PhoneAccountDoc, text: String, onSent: () -> Unit) {
        if (text.isBlank()) return
        scope.launch {
            runCatching {
                repo.publishChannelPost(channelId, author.phoneHash, author.displayName, "text", text)
                onSent()
            }.onFailure { onToast("تعذّر نشر المنشور") }
        }
    }

    fun publishChannelImagePost(context: Context, uri: Uri, channelId: String, author: PhoneAccountDoc, caption: String, onSent: () -> Unit) {
        scope.launch {
            runCatching {
                val img = withContext(Dispatchers.IO) {
                    ImageUtils.compressUriToBase64(context, uri, maxDimensionPx = 860, maxBytes = 240_000)
                } ?: error("تعذّر قراءة الصورة")
                repo.publishChannelPost(channelId, author.phoneHash, author.displayName, "image", caption, img.dataUrl)
                onSent()
            }.onFailure { onToast("تعذّر نشر الصورة") }
        }
    }

    fun toggleChannelPostReaction(channelId: String, post: ChannelPostDoc, myHash: String, emoji: String) {
        val next = if (post.reactions[myHash] == emoji) null else emoji
        scope.launch {
            runCatching { repo.toggleChannelPostReaction(channelId, post.id, myHash, next) }
        }
    }
}
