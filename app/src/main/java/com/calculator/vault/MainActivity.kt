package com.calculator.vault

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.calculator.vault.data.ScreenRoute
import com.calculator.vault.ui.screens.*
import com.calculator.vault.ui.theme.CalcVaultTheme
import com.calculator.vault.viewmodel.CommunityController
import com.calculator.vault.viewmodel.VaultViewModel

class MainActivity : ComponentActivity() {
    private val vaultVm: VaultViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val state by vaultVm.state.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()
            val context = LocalContext.current
            val snackbarHostState = remember { SnackbarHostState() }

            val community = remember(vaultVm.repo) {
                CommunityController(
                    repo = vaultVm.repo,
                    scope = scope,
                    onToast = { msg -> vaultVm.showToast(msg) }
                )
            }
            val commState by community.state.collectAsStateWithLifecycle()

            LaunchedEffect(state.isUnlocked) {
                if (state.isUnlocked) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            LaunchedEffect(state.isUnlocked, state.account?.phoneHash) {
                val hash = state.account?.phoneHash
                if (state.isUnlocked && !hash.isNullOrBlank()) {
                    community.start(hash)
                } else {
                    community.stop()
                }
            }

            LaunchedEffect(state.activeWorkspaceTab, state.conversations.size, state.isUnlocked) {
                val hash = state.account?.phoneHash
                if (state.isUnlocked && state.activeWorkspaceTab == "calls" && !hash.isNullOrBlank()) {
                    community.refreshCalls(state.conversations, hash)
                }
            }

            LaunchedEffect(state.toastMessage) {
                val msg = state.toastMessage ?: return@LaunchedEffect
                snackbarHostState.showSnackbar(msg)
                vaultVm.clearToast()
            }

            var showCreateGroup by remember { mutableStateOf(false) }
            var showJoinGroup by remember { mutableStateOf(false) }
            var showCreateChannel by remember { mutableStateOf(false) }

            val isDark = if (!state.isUnlocked) true else state.uiSettings.theme != "light"

            CalcVaultTheme(darkTheme = isDark, isRtl = true) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background
                    ) { _ ->
                        when (val route = state.route) {
                            is ScreenRoute.Calculator -> CalculatorScreen(
                                history = state.calcHistory,
                                triggerMode = state.calcPrefs.triggerMode,
                                isVerifying = state.isVerifying,
                                onAddHistory = vaultVm::addCalcHistory,
                                onClearHistory = vaultVm::clearCalcHistory,
                                onAttemptUnlock = vaultVm::attemptUnlock
                            )

                            is ScreenRoute.Workspace -> {
                                val acc = state.account
                                val id = state.identity
                                if (acc == null || id == null || !state.hasUnlockedKey || vaultVm.privateKey == null) {
                                    ActivationScreen(
                                        isBusy = state.isActivating,
                                        needsUnlockOnly = (acc != null && state.needsUnlockPinForAccount),
                                        existingAccountName = acc?.displayName,
                                        onCheckPhone = vaultVm::checkPhoneAccount,
                                        onActivate = { e164, name, code, existing, onErr ->
                                            vaultVm.activatePhoneAccount(e164, name, code, existing, onSuccess = {}, onError = onErr)
                                        },
                                        onUnlockExistingKey = vaultVm::unlockExistingAccountKey,
                                        onLock = vaultVm::lockVault
                                    )
                                } else {
                                    VaultWorkspaceScreen(
                                        vaultState = state,
                                        communityState = commState,
                                        resolvePeerName = vaultVm::resolvePeerDisplayName,
                                        onTabSelected = vaultVm::setWorkspaceTab,
                                        onOpenDirectChat = vaultVm::openDirectChat,
                                        onOpenGroupChat = { gid ->
                                            community.observeGroup(gid)
                                            vaultVm.openGroupChat(gid)
                                        },
                                        onOpenChannel = { cid ->
                                            community.observeChannel(cid)
                                            vaultVm.openChannel(cid)
                                        },
                                        onOpenSelfNotes = vaultVm::openSelfNotes,
                                        onOpenSettings = vaultVm::openSettings,
                                        onLockVault = vaultVm::lockVault,
                                        onStartChatByPhone = { dial, local, alias, onErr, onDone ->
                                            vaultVm.startChatWithPhone(dial, local, alias, onErr) { onDone() }
                                        },
                                        onTogglePinned = vaultVm::toggleConvPinned,
                                        onToggleArchived = vaultVm::toggleConvArchived,
                                        onToggleMuted = vaultVm::toggleConvMuted,
                                        onCreateGroupClick = { showCreateGroup = true },
                                        onJoinGroupClick = { showJoinGroup = true },
                                        onCreateChannelClick = { showCreateChannel = true },
                                        statusTabContent = {
                                            StatusTabScreen(
                                                myAccount = acc,
                                                statuses = commState.statuses,
                                                seenStatusIds = state.seenStatusIds,
                                                channels = commState.channels,
                                                isBusy = commState.isBusy,
                                                onMarkSeen = vaultVm::markStatusSeen,
                                                onPublishText = { txt, color, onDone ->
                                                    community.publishTextStatus(
                                                        author = acc,
                                                        text = txt,
                                                        bgColor = color,
                                                        privacyMode = "contacts",
                                                        allowedHashes = state.savedContacts.map { it.phoneHash },
                                                        onDone = onDone
                                                    )
                                                },
                                                onPublishImage = { uri, cap, onDone ->
                                                    community.publishImageStatus(
                                                        context = context,
                                                        uri = uri,
                                                        author = acc,
                                                        caption = cap,
                                                        privacyMode = "contacts",
                                                        allowedHashes = state.savedContacts.map { it.phoneHash },
                                                        onDone = onDone
                                                    )
                                                },
                                                onDeleteStatus = community::deleteStatus,
                                                onOpenChannel = { cid ->
                                                    community.observeChannel(cid)
                                                    vaultVm.openChannel(cid)
                                                },
                                                onToggleFollowChannel = { ch ->
                                                    community.toggleFollowChannel(ch, acc.phoneHash)
                                                },
                                                onCreateChannelClick = { showCreateChannel = true }
                                            )
                                        },
                                        callsTabContent = {
                                            CallsHistoryScreen(
                                                calls = commState.callHistory,
                                                isLoading = commState.isLoadingCalls,
                                                onRefresh = { community.refreshCalls(state.conversations, acc.phoneHash) },
                                                onOpenChat = vaultVm::openDirectChat
                                            )
                                        },
                                        contactsTabContent = {
                                            ContactsTabScreen(
                                                contacts = state.savedContacts,
                                                onStartChatByPhone = { dial, local, alias, onErr, onDone ->
                                                    vaultVm.startChatWithPhone(dial, local, alias, onErr) { onDone() }
                                                },
                                                onOpenContactChat = { c ->
                                                    vaultVm.startChatWithExistingContact(c.phoneHash, c.displayName, c.publicKeySpki, c.keyFingerprint)
                                                },
                                                onUpdateAlias = vaultVm::updateContactAlias,
                                                onToggleFavorite = vaultVm::toggleContactFavorite,
                                                onRemoveContact = vaultVm::removeContact
                                            )
                                        }
                                    )
                                }
                            }

                            is ScreenRoute.DirectChat -> {
                                val conv = state.conversations.find { it.id == route.convId }
                                val acc = state.account
                                val id = state.identity
                                val pk = vaultVm.privateKey
                                if (conv != null && acc != null && id != null && pk != null) {
                                    DirectChatScreen(
                                        conv = conv,
                                        peerName = vaultVm.resolvePeerDisplayName(conv),
                                        myIdentity = id,
                                        myAccount = acc,
                                        myPrivateKey = pk,
                                        repo = vaultVm.repo,
                                        uiSettings = state.uiSettings,
                                        wallpaperConfig = state.chatWallpapers[conv.id] ?: state.globalWallpaper,
                                        starredMsgIds = state.starredMsgIds,
                                        onToggleStarred = vaultVm::toggleStarredMsg,
                                        onSetWallpaper = { cfg, global ->
                                            vaultVm.setWallpaper(cfg, if (global) null else conv.id)
                                        },
                                        onPreviewUpdated = { prev -> vaultVm.saveLastPreview(conv.id, prev) },
                                        onMarkedSeen = { ms -> vaultVm.markConvSeenLocal(conv.id, ms) },
                                        onToast = vaultVm::showToast,
                                        onBack = vaultVm::navigateToWorkspace
                                    )
                                } else {
                                    LaunchedEffect(Unit) { vaultVm.navigateToWorkspace() }
                                }
                            }

                            is ScreenRoute.GroupChat -> {
                                val group = commState.groups.find { it.id == route.groupId }
                                val acc = state.account
                                if (group != null && acc != null) {
                                    GroupChatScreen(
                                        group = group,
                                        messages = commState.selectedGroupMessages,
                                        myAccount = acc,
                                        wallpaperConfig = state.globalWallpaper,
                                        onSendText = { txt, reply, onSent ->
                                            community.sendGroupText(group.id, acc, txt, reply, onSent)
                                        },
                                        onSendImage = { uri, cap, onSent ->
                                            community.sendGroupImage(context, uri, group.id, acc, cap, onSent = onSent)
                                        },
                                        onToggleReaction = { msg, emoji ->
                                            community.toggleGroupReaction(group.id, msg, acc.phoneHash, emoji)
                                        },
                                        onLeaveGroup = {
                                            community.leaveGroup(group.id, acc) {
                                                community.clearObservedGroup()
                                                vaultVm.navigateToWorkspace()
                                            }
                                        },
                                        onToast = vaultVm::showToast,
                                        onBack = {
                                            community.clearObservedGroup()
                                            vaultVm.navigateToWorkspace()
                                        }
                                    )
                                } else {
                                    LaunchedEffect(Unit) { vaultVm.navigateToWorkspace() }
                                }
                            }

                            is ScreenRoute.ChannelView -> {
                                val channel = commState.channels.find { it.id == route.channelId }
                                val acc = state.account
                                if (channel != null && acc != null) {
                                    ChannelScreen(
                                        channel = channel,
                                        posts = commState.selectedChannelPosts,
                                        myAccount = acc,
                                        onToggleFollow = { community.toggleFollowChannel(channel, acc.phoneHash) },
                                        onPublishText = { txt, onSent ->
                                            community.publishChannelTextPost(channel.id, acc, txt, onSent)
                                        },
                                        onPublishImage = { uri, cap, onSent ->
                                            community.publishChannelImagePost(context, uri, channel.id, acc, cap, onSent)
                                        },
                                        onToggleReaction = { post, emoji ->
                                            community.toggleChannelPostReaction(channel.id, post, acc.phoneHash, emoji)
                                        },
                                        onBack = {
                                            community.clearObservedChannel()
                                            vaultVm.navigateToWorkspace()
                                        }
                                    )
                                } else {
                                    LaunchedEffect(Unit) { vaultVm.navigateToWorkspace() }
                                }
                            }

                            is ScreenRoute.Settings -> VaultSettingsScreen(
                                state = state,
                                storageStats = vaultVm.prefs.getStorageStats(state.identity?.phoneHash),
                                onUpdateName = vaultVm::updateDisplayName,
                                onUpdateBio = vaultVm::updateBio,
                                onUpdateAvatar = vaultVm::updateAvatarFromUri,
                                onUpdatePrivacy = vaultVm::updatePrivacySettings,
                                onUpdateUiSettings = vaultVm::updateUiSettings,
                                onUpdateCalcBehavior = vaultVm::updateCalcBehavior,
                                onChangeSecretCode = vaultVm::changeSecretCode,
                                onSetGlobalWallpaper = { vaultVm.setWallpaper(it, null) },
                                onRevokeSession = vaultVm::revokeSession,
                                onDeleteSession = vaultVm::deleteSession,
                                onClearHistory = vaultVm::clearCalcHistory,
                                onClearContacts = vaultVm::clearLocalContacts,
                                onSwitchNumber = vaultVm::switchNumber,
                                onLockVault = vaultVm::lockVault,
                                onBack = vaultVm::navigateToWorkspace
                            )
                        }
                    }

                    val accForDialogs = state.account
                    if (showCreateGroup && accForDialogs != null) {
                        CreateGroupDialog(
                            contacts = state.savedContacts,
                            onDismiss = { showCreateGroup = false },
                            onCreate = { name, desc, members ->
                                community.createGroup(name, desc, accForDialogs, members) { gid ->
                                    community.observeGroup(gid)
                                    vaultVm.openGroupChat(gid)
                                }
                            }
                        )
                    }
                    if (showJoinGroup && accForDialogs != null) {
                        JoinGroupDialog(
                            onDismiss = { showJoinGroup = false },
                            onJoin = { code, onErr ->
                                community.joinGroupByCode(code, accForDialogs, onJoined = { gid ->
                                    showJoinGroup = false
                                    community.observeGroup(gid)
                                    vaultVm.openGroupChat(gid)
                                }, onError = onErr)
                            }
                        )
                    }
                    if (showCreateChannel && accForDialogs != null) {
                        CreateChannelDialog(
                            onDismiss = { showCreateChannel = false },
                            onCreate = { name, desc ->
                                community.createChannel(name, desc, accForDialogs) { cid ->
                                    community.observeChannel(cid)
                                    vaultVm.openChannel(cid)
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        vaultVm.onAppBackgrounded()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        vaultVm.recordInteraction()
    }
}
