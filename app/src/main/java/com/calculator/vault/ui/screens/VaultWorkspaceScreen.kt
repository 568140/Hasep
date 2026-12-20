package com.calculator.vault.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calculator.vault.data.*
import com.calculator.vault.ui.components.AvatarCircle
import com.calculator.vault.ui.components.CountryPhoneInput
import com.calculator.vault.ui.components.EmptyStateView
import com.calculator.vault.ui.components.SearchBarField
import com.calculator.vault.ui.components.TimeFormatters
import com.calculator.vault.ui.theme.LocalVaultPalette
import com.calculator.vault.viewmodel.CommunityUiState
import com.calculator.vault.viewmodel.VaultUiState

private data class WorkspaceTabItem(val id: String, val label: String, val icon: ImageVector)

private val WORKSPACE_TABS = listOf(
    WorkspaceTabItem("chats", "الدردشات", Icons.AutoMirrored.Filled.Chat),
    WorkspaceTabItem("status", "الحالات", Icons.Filled.DonutLarge),
    WorkspaceTabItem("calls", "المكالمات", Icons.Filled.Call),
    WorkspaceTabItem("contacts", "الجهات", Icons.Filled.Contacts)
)

@Composable
fun VaultWorkspaceScreen(
    vaultState: VaultUiState,
    communityState: CommunityUiState,
    resolvePeerName: (ThreadRecord) -> String,
    onTabSelected: (String) -> Unit,
    onOpenDirectChat: (String) -> Unit,
    onOpenGroupChat: (String) -> Unit,
    onOpenChannel: (String) -> Unit,
    onOpenSelfNotes: () -> Unit,
    onOpenSettings: () -> Unit,
    onLockVault: () -> Unit,
    onStartChatByPhone: (dial: String, local: String, alias: String, onError: (String) -> Unit, onDone: () -> Unit) -> Unit,
    onTogglePinned: (String) -> Unit,
    onToggleArchived: (String) -> Unit,
    onToggleMuted: (String) -> Unit,
    onCreateGroupClick: () -> Unit,
    onJoinGroupClick: () -> Unit,
    onCreateChannelClick: () -> Unit,
    statusTabContent: @Composable () -> Unit,
    callsTabContent: @Composable () -> Unit,
    contactsTabContent: @Composable () -> Unit
) {
    val palette = LocalVaultPalette.current
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var chatFilter by remember { mutableStateOf("all") } // all | unread | pinned | groups
    var showArchived by remember { mutableStateOf(false) }
    var showFabMenu by remember { mutableStateOf(false) }
    var showNewChatDialog by remember { mutableStateOf(false) }
    var convActionTarget by remember { mutableStateOf<ThreadRecord?>(null) }

    val activeTab = vaultState.activeWorkspaceTab

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.sidebar)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val useRail = maxWidth >= 700.dp

        val innerScaffold: @Composable (Modifier) -> Unit = { scaffoldMod ->
            Scaffold(
                modifier = scaffoldMod,
                containerColor = palette.sidebar,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    Surface(color = palette.header, tonalElevation = 0.dp) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .heightIn(min = 52.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = when (activeTab) {
                                            "status" -> "الحالات والقنوات"
                                            "calls" -> "سجل المكالمات"
                                            "contacts" -> "جهات الاتصال"
                                            else -> "المحادثات المشفرة"
                                        },
                                        style = MaterialTheme.typography.titleLarge,
                                        color = palette.text
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (activeTab == "chats") {
                                        IconButton(
                                            onClick = {
                                                searchOpen = !searchOpen
                                                if (!searchOpen) searchQuery = ""
                                            },
                                            modifier = Modifier.testTag("workspace_search_toggle")
                                        ) {
                                            Icon(
                                                if (searchOpen) Icons.Filled.Close else Icons.Filled.Search,
                                                contentDescription = "بحث",
                                                tint = palette.textSec
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = onOpenSettings,
                                        modifier = Modifier.testTag("workspace_settings_btn")
                                    ) {
                                        Icon(Icons.Filled.Settings, contentDescription = "الإعدادات", tint = palette.textSec)
                                    }
                                    IconButton(
                                        onClick = onLockVault,
                                        modifier = Modifier.testTag("workspace_lock_btn")
                                    ) {
                                        Icon(Icons.Filled.Lock, contentDescription = "قفل الخزنة", tint = palette.accentText)
                                    }
                                }
                            }
                            if (searchOpen && activeTab == "chats") {
                                SearchBarField(
                                    query = searchQuery,
                                    onQueryChange = { searchQuery = it },
                                    placeholder = "ابحث في الدردشات والمجموعات...",
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    testTag = "workspace_search_input"
                                )
                            }
                        }
                    }
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = palette.header,
                            tonalElevation = 0.dp
                        ) {
                            WORKSPACE_TABS.forEach { tab ->
                                NavigationBarItem(
                                    selected = activeTab == tab.id,
                                    onClick = { onTabSelected(tab.id) },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label, maxLines = 1) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = palette.accentText,
                                        selectedTextColor = palette.accentText,
                                        indicatorColor = palette.accentSoft,
                                        unselectedIconColor = palette.textSec,
                                        unselectedTextColor = palette.textSec
                                    ),
                                    modifier = Modifier.testTag("nav_tab_${tab.id}")
                                )
                            }
                        }
                    }
                },
                floatingActionButton = {
                    if (activeTab == "chats") {
                        Box {
                            FloatingActionButton(
                                onClick = { showFabMenu = true },
                                containerColor = palette.accent,
                                contentColor = Color.White,
                                modifier = Modifier.testTag("workspace_fab")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "محادثة أو مجموعة جديدة")
                            }
                            DropdownMenu(
                                expanded = showFabMenu,
                                onDismissRequest = { showFabMenu = false },
                                modifier = Modifier.background(palette.elevated)
                            ) {
                                DropdownMenuItem(
                                    text = { Text("محادثة جديدة برقم الهاتف", color = palette.text) },
                                    leadingIcon = { Icon(Icons.Filled.PersonAdd, contentDescription = null, tint = palette.accentText) },
                                    onClick = { showFabMenu = false; showNewChatDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("ملاحظاتي المشفرة", color = palette.text) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = null, tint = palette.accentText) },
                                    onClick = { showFabMenu = false; onOpenSelfNotes() }
                                )
                                DropdownMenuItem(
                                    text = { Text("إنشاء مجموعة", color = palette.text) },
                                    leadingIcon = { Icon(Icons.Filled.GroupAdd, contentDescription = null, tint = palette.accentText) },
                                    onClick = { showFabMenu = false; onCreateGroupClick() }
                                )
                                DropdownMenuItem(
                                    text = { Text("انضمام لمجموعة برمز", color = palette.text) },
                                    leadingIcon = { Icon(Icons.Filled.Link, contentDescription = null, tint = palette.accentText) },
                                    onClick = { showFabMenu = false; onJoinGroupClick() }
                                )
                                DropdownMenuItem(
                                    text = { Text("إنشاء قناة", color = palette.text) },
                                    leadingIcon = { Icon(Icons.Filled.Campaign, contentDescription = null, tint = palette.accentText) },
                                    onClick = { showFabMenu = false; onCreateChannelClick() }
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    when (activeTab) {
                        "status" -> statusTabContent()
                        "calls" -> callsTabContent()
                        "contacts" -> contactsTabContent()
                        else -> ChatsListContent(
                            vaultState = vaultState,
                            groups = communityState.groups,
                            channels = communityState.channels,
                            resolvePeerName = resolvePeerName,
                            searchQuery = searchQuery,
                            filter = chatFilter,
                            onFilterChange = { chatFilter = it },
                            showArchived = showArchived,
                            onToggleShowArchived = { showArchived = !showArchived },
                            onOpenDirectChat = onOpenDirectChat,
                            onLongPressConv = { convActionTarget = it },
                            onOpenGroupChat = onOpenGroupChat,
                            onOpenChannel = onOpenChannel,
                            onNewChat = { showNewChatDialog = true }
                        )
                    }
                }
            }
        }

        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = palette.header,
                    contentColor = palette.textSec
                ) {
                    Spacer(Modifier.height(12.dp))
                    WORKSPACE_TABS.forEach { tab ->
                        NavigationRailItem(
                            selected = activeTab == tab.id,
                            onClick = { onTabSelected(tab.id) },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = palette.accentText,
                                selectedTextColor = palette.accentText,
                                indicatorColor = palette.accentSoft,
                                unselectedIconColor = palette.textSec,
                                unselectedTextColor = palette.textSec
                            ),
                            modifier = Modifier.testTag("rail_tab_${tab.id}")
                        )
                    }
                }
                innerScaffold(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            innerScaffold(Modifier.fillMaxSize())
        }
    }

    if (showNewChatDialog) {
        NewChatByPhoneDialog(
            onDismiss = { showNewChatDialog = false },
            onStart = { dial, local, alias, onErr ->
                onStartChatByPhone(dial, local, alias, onErr) {
                    showNewChatDialog = false
                }
            }
        )
    }

    convActionTarget?.let { target ->
        val isPinned = vaultState.pinnedIds.contains(target.id)
        val isArchived = vaultState.archivedIds.contains(target.id)
        val isMuted = vaultState.mutedIds.contains(target.id)
        AlertDialog(
            onDismissRequest = { convActionTarget = null },
            containerColor = palette.panel,
            title = { Text(resolvePeerName(target), color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    ListItem(
                        headlineContent = { Text(if (isPinned) "إلغاء التثبيت" else "تثبيت المحادثة", color = palette.text) },
                        leadingContent = { Icon(Icons.Filled.PushPin, contentDescription = null, tint = palette.accentText) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { onTogglePinned(target.id); convActionTarget = null }
                    )
                    ListItem(
                        headlineContent = { Text(if (isMuted) "إلغاء الكتم" else "كتم الإشعارات", color = palette.text) },
                        leadingContent = { Icon(Icons.Filled.NotificationsOff, contentDescription = null, tint = palette.textSec) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { onToggleMuted(target.id); convActionTarget = null }
                    )
                    ListItem(
                        headlineContent = { Text(if (isArchived) "إخراج من الأرشيف" else "أرشفة المحادثة", color = palette.text) },
                        leadingContent = { Icon(Icons.Filled.Archive, contentDescription = null, tint = palette.textSec) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { onToggleArchived(target.id); convActionTarget = null }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { convActionTarget = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("إغلاق", color = palette.textSec)
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatsListContent(
    vaultState: VaultUiState,
    groups: List<GroupDoc>,
    channels: List<ChannelDoc>,
    resolvePeerName: (ThreadRecord) -> String,
    searchQuery: String,
    filter: String,
    onFilterChange: (String) -> Unit,
    showArchived: Boolean,
    onToggleShowArchived: () -> Unit,
    onOpenDirectChat: (String) -> Unit,
    onLongPressConv: (ThreadRecord) -> Unit,
    onOpenGroupChat: (String) -> Unit,
    onOpenChannel: (String) -> Unit,
    onNewChat: () -> Unit
) {
    val palette = LocalVaultPalette.current
    val myHash = vaultState.identity?.phoneHash ?: ""
    val q = searchQuery.trim().lowercase()

    val archivedCount = vaultState.conversations.count { vaultState.archivedIds.contains(it.id) }

    val filteredConvs = remember(vaultState.conversations, vaultState.archivedIds, vaultState.pinnedIds, vaultState.lastSeenMap, q, filter, showArchived) {
        vaultState.conversations.filter { conv ->
            val archived = vaultState.archivedIds.contains(conv.id)
            if (showArchived != archived) return@filter false
            if (filter == "groups") return@filter false
            if (filter == "pinned" && !vaultState.pinnedIds.contains(conv.id)) return@filter false
            if (filter == "unread") {
                val lastSeen = vaultState.lastSeenMap[conv.id] ?: 0L
                val isUnread = conv.lastSenderHash != myHash && conv.lastMessageAtMs > lastSeen
                if (!isUnread) return@filter false
            }
            if (q.isNotEmpty() && !resolvePeerName(conv).lowercase().contains(q)) return@filter false
            true
        }.sortedWith(
            compareByDescending<ThreadRecord> { vaultState.pinnedIds.contains(it.id) }
                .thenByDescending { it.lastMessageAtMs }
        )
    }

    val filteredGroups = remember(groups, q, filter, showArchived) {
        if (showArchived || (filter != "all" && filter != "groups")) emptyList()
        else groups.filter { q.isEmpty() || it.name.lowercase().contains(q) }
    }

    val myChannels = remember(channels, q, filter, showArchived, myHash) {
        if (showArchived || filter != "all") emptyList()
        else channels.filter {
            (it.ownerHash == myHash || it.followerHashes.contains(myHash)) &&
                (q.isEmpty() || it.name.lowercase().contains(q))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Filter chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "all" to "الكل",
                "unread" to "غير مقروءة",
                "pinned" to "المثبتة",
                "groups" to "المجموعات"
            ).forEach { (id, label) ->
                FilterChip(
                    selected = filter == id,
                    onClick = { onFilterChange(id) },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = palette.chipActiveBg,
                        selectedLabelColor = palette.chipActiveText,
                        containerColor = palette.chipBg,
                        labelColor = palette.textSec
                    ),
                    border = null,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("filter_chip_$id")
                )
            }
        }

        if (archivedCount > 0 || showArchived) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleShowArchived() }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    if (showArchived) Icons.Filled.ArrowForward else Icons.Filled.Archive,
                    contentDescription = "الأرشيف",
                    tint = palette.accentText
                )
                Text(
                    if (showArchived) "العودة للمحادثات النشطة" else "الدردشات المؤرشفة ($archivedCount)",
                    color = palette.text,
                    fontWeight = FontWeight.Medium
                )
            }
            HorizontalDivider(color = palette.border)
        }

        if (filteredConvs.isEmpty() && filteredGroups.isEmpty() && myChannels.isEmpty()) {
            EmptyStateView(
                icon = Icons.Filled.Lock,
                title = if (showArchived) "لا توجد محادثات مؤرشفة" else "ابدأ محادثة مشفرة",
                subtitle = "كل الرسائل في المحادثات الفردية مشفّرة من طرف إلى طرف (ECDH P-256 + AES-GCM).",
                actionLabel = if (!showArchived) "بدء محادثة جديدة" else null,
                onAction = if (!showArchived) onNewChat else null,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(filteredConvs, key = { "conv_${it.id}" }) { conv ->
                    val peerName = resolvePeerName(conv)
                    val preview = vaultState.lastPreviewsMap[conv.id]
                    val lastSeen = vaultState.lastSeenMap[conv.id] ?: 0L
                    val unread = !conv.isSelf && conv.lastSenderHash.isNotEmpty() &&
                        conv.lastSenderHash != myHash && conv.lastMessageAtMs > lastSeen
                    val isPinned = vaultState.pinnedIds.contains(conv.id)
                    val isMuted = vaultState.mutedIds.contains(conv.id)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = { onOpenDirectChat(conv.id) },
                                onLongClick = { onLongPressConv(conv) }
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("chat_row_${conv.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AvatarCircle(
                            name = peerName,
                            size = 50.dp,
                            icon = if (conv.isSelf) Icons.AutoMirrored.Filled.NoteAdd else null,
                            accentBg = if (conv.isSelf) palette.accent else null
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    peerName,
                                    color = palette.text,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    TimeFormatters.formatChatListTime(conv.lastMessageAtMs),
                                    color = if (unread) palette.accentText else palette.textMuted,
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = when {
                                        preview != null && preview.isDeleted -> "تم حذف هذه الرسالة"
                                        preview != null && preview.text.isNotBlank() -> preview.text
                                        conv.isSelf -> "مساحة خاصة مشفرة لملاحظاتك"
                                        else -> "🔒 محادثة مشفّرة من طرف إلى طرف"
                                    },
                                    color = if (unread) palette.text else palette.textSec,
                                    fontWeight = if (unread) FontWeight.Medium else FontWeight.Normal,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isMuted) {
                                        Icon(Icons.Filled.NotificationsOff, contentDescription = "مكتومة", tint = palette.textMuted, modifier = Modifier.size(16.dp))
                                    }
                                    if (isPinned) {
                                        Icon(Icons.Filled.PushPin, contentDescription = "مثبتة", tint = palette.textMuted, modifier = Modifier.size(16.dp))
                                    }
                                    if (unread) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(palette.accent)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = palette.border, modifier = Modifier.padding(start = 76.dp))
                }

                if (filteredGroups.isNotEmpty()) {
                    item(key = "hdr_groups") {
                        Text(
                            "المجموعات",
                            color = palette.accentText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                    items(filteredGroups, key = { "grp_${it.id}" }) { group ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenGroupChat(group.id) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AvatarCircle(name = group.name, size = 48.dp, icon = Icons.Filled.Groups)
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(group.name, color = palette.text, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(TimeFormatters.formatChatListTime(group.lastMessageAtMs), color = palette.textMuted, fontSize = 12.sp)
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    group.lastPreview.ifBlank { "${group.memberHashes.size} عضو" },
                                    color = palette.textSec,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        HorizontalDivider(color = palette.border, modifier = Modifier.padding(start = 74.dp))
                    }
                }

                if (myChannels.isNotEmpty()) {
                    item(key = "hdr_channels") {
                        Text(
                            "القنوات المتابَعة",
                            color = palette.accentText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                    items(myChannels, key = { "ch_${it.id}" }) { ch ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenChannel(ch.id) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AvatarCircle(name = ch.name, size = 48.dp, icon = Icons.Filled.Campaign, accentBg = Color(0xFF0284C7))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(ch.name, color = palette.text, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(TimeFormatters.formatChatListTime(ch.lastPostAtMs), color = palette.textMuted, fontSize = 12.sp)
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    ch.lastPostPreview.ifBlank { "${ch.followerCount} متابع" },
                                    color = palette.textSec,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        HorizontalDivider(color = palette.border, modifier = Modifier.padding(start = 74.dp))
                    }
                }
                item(key = "bottom_space") { Spacer(Modifier.height(84.dp)) }
            }
        }
    }
}

@Composable
fun NewChatByPhoneDialog(
    onDismiss: () -> Unit,
    onStart: (dial: String, local: String, alias: String, onError: (String) -> Unit) -> Unit
) {
    val palette = LocalVaultPalette.current
    var dial by remember { mutableStateOf("+966") }
    var phone by remember { mutableStateOf("") }
    var alias by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.panel,
        title = { Text("محادثة جديدة برقم الهاتف", color = palette.text, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CountryPhoneInput(
                    dialCode = dial,
                    onDialCodeChange = { dial = it; error = null },
                    phoneNumber = phone,
                    onPhoneNumberChange = { phone = it; error = null },
                    testTagPrefix = "new_chat_phone"
                )
                OutlinedTextField(
                    value = alias,
                    onValueChange = { alias = it },
                    label = { Text("اسم مخصص محلي (اختياري)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(error!!, color = palette.danger, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onStart(dial, phone, alias) { error = it } },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.White),
                modifier = Modifier.heightIn(min = 48.dp).testTag("new_chat_submit")
            ) {
                Text("بدء الدردشة")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("إلغاء", color = palette.textSec)
            }
        }
    )
}
