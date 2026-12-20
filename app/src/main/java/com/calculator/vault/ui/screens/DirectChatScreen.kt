package com.calculator.vault.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calculator.vault.data.*
import com.calculator.vault.ui.components.*
import com.calculator.vault.ui.theme.IbmPlexMono
import com.calculator.vault.ui.theme.LocalVaultPalette
import com.calculator.vault.viewmodel.ChatController
import java.security.PrivateKey

private val QUICK_REACTIONS = listOf("❤️", "😂", "😮", "😢", "🙏", "👍")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DirectChatScreen(
    conv: ThreadRecord,
    peerName: String,
    myIdentity: LocalIdentity,
    myAccount: PhoneAccountDoc,
    myPrivateKey: PrivateKey,
    repo: FirestoreRepository,
    uiSettings: AppUiSettings,
    wallpaperConfig: ChatWallpaperConfig,
    starredMsgIds: Set<String>,
    onToggleStarred: (String) -> Unit,
    onSetWallpaper: (ChatWallpaperConfig, Boolean) -> Unit,
    onPreviewUpdated: (CachedLastPreview) -> Unit,
    onMarkedSeen: (Long) -> Unit,
    onToast: (String) -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalVaultPalette.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val controller = remember(conv.id, myIdentity.phoneHash) {
        ChatController(
            conv = conv,
            myIdentity = myIdentity,
            myAccount = myAccount,
            myPrivateKey = myPrivateKey,
            repo = repo,
            sendReadReceipts = uiSettings.sendReadReceipts,
            scope = scope,
            onPreviewUpdated = onPreviewUpdated,
            onMarkedSeen = onMarkedSeen,
            onToast = onToast
        )
    }

    DisposableEffect(controller) {
        controller.start()
        onDispose { controller.stop() }
    }

    val chatState by controller.state.collectAsState()
    var inputText by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<PlainMessage?>(null) }
    var editTarget by remember { mutableStateOf<PlainMessage?>(null) }
    var actionTarget by remember { mutableStateOf<PlainMessage?>(null) }
    var cipherInspectTarget by remember { mutableStateOf<PlainMessage?>(null) }
    var showEmojiSheet by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var showWallpaperDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val blockedByMe = conv.blockedBy.contains(myIdentity.phoneHash)
    val peerHash = if (conv.aPhoneHash == myIdentity.phoneHash) conv.bPhoneHash else conv.aPhoneHash
    val blockedByPeer = !conv.isSelf && conv.blockedBy.contains(peerHash)
    val peerTypingAt = if (conv.aPhoneHash == myIdentity.phoneHash) conv.bTypingAtMs else conv.aTypingAtMs
    val peerIsTyping = !conv.isSelf && peerTypingAt > 0L && (System.currentTimeMillis() - peerTypingAt) < 6000L
    val peerLastReadAt = if (conv.aPhoneHash == myIdentity.phoneHash) conv.bLastReadAtMs else conv.aLastReadAtMs

    val fontSp = when (uiSettings.fontSize) {
        "sm" -> 13.sp
        "lg" -> 17.sp
        else -> 15.sp
    }

    val listState = rememberLazyListState()
    val displayedMessages = remember(chatState.messages, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) chatState.messages
        else chatState.messages.filter { it.text.lowercase().contains(q) || (it.caption?.lowercase()?.contains(q) == true) }
    }

    LaunchedEffect(displayedMessages.size) {
        if (displayedMessages.isNotEmpty() && searchQuery.isEmpty()) {
            listState.animateScrollToItem(displayedMessages.lastIndex)
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val quote = replyTarget?.toQuote(myIdentity.phoneHash, myAccount.displayName, peerName)
            controller.sendImage(context, uri, inputText.trim(), quote) {
                inputText = ""
                replyTarget = null
            }
        }
    }

    BackHandler {
        when {
            showSearch -> { showSearch = false; searchQuery = "" }
            else -> onBack()
        }
    }

    val pinnedMsgs = remember(conv.pinnedMessageIds, chatState.messages) {
        conv.pinnedMessageIds.mapNotNull { id -> chatState.messages.find { it.id == id } }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        containerColor = palette.bg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(color = palette.header, tonalElevation = 0.dp) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 58.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_btn")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = palette.text)
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { showInfoDialog = true }
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AvatarCircle(
                                name = peerName,
                                avatarDataUrl = chatState.peerAccount?.avatarDataUrl,
                                size = 40.dp,
                                onlineIndicator = !conv.isSelf && chatState.peerAccount?.isOnline == true
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(peerName, color = palette.text, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = when {
                                        conv.isSelf -> "ملاحظات شخصية مشفرة"
                                        peerIsTyping -> "يكتب الآن..."
                                        chatState.peerAccount?.isOnline == true -> "متصل الآن"
                                        else -> "🔒 مشفّر من طرف إلى طرف"
                                    },
                                    color = if (peerIsTyping || chatState.peerAccount?.isOnline == true) palette.accentText else palette.textSec,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }
                        }
                        IconButton(onClick = { showSearch = !showSearch; if (!showSearch) searchQuery = "" }) {
                            Icon(Icons.Filled.Search, contentDescription = "بحث داخل الدردشة", tint = palette.textSec)
                        }
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "المزيد", tint = palette.textSec)
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                                modifier = Modifier.background(palette.elevated)
                            ) {
                                DropdownMenuItem(
                                    text = { Text("معلومات التشفير والأمان", color = palette.text) },
                                    leadingIcon = { Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = palette.accentText) },
                                    onClick = { showMenu = false; showInfoDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("خلفية الدردشة", color = palette.text) },
                                    leadingIcon = { Icon(Icons.Filled.Wallpaper, contentDescription = null, tint = palette.textSec) },
                                    onClick = { showMenu = false; showWallpaperDialog = true }
                                )
                                if (!conv.isSelf) {
                                    DropdownMenuItem(
                                        text = { Text(if (blockedByMe) "رفع الحظر" else "حظر المستخدم", color = palette.danger) },
                                        leadingIcon = { Icon(Icons.Filled.Block, contentDescription = null, tint = palette.danger) },
                                        onClick = { showMenu = false; controller.toggleBlock(blockedByMe) }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("مسح جميع الرسائل", color = palette.danger) },
                                    leadingIcon = { Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = palette.danger) },
                                    onClick = { showMenu = false; showClearConfirm = true }
                                )
                            }
                        }
                    }
                    if (showSearch) {
                        SearchBarField(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            placeholder = "ابحث في رسائل هذه الدردشة...",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            testTag = "chat_search_input"
                        )
                    }
                    if (pinnedMsgs.isNotEmpty()) {
                        val firstPin = pinnedMsgs.first()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(palette.panel)
                                .clickable {
                                    val idx = displayedMessages.indexOfFirst { it.id == firstPin.id }
                                    if (idx >= 0) {
                                        // Scroll hint handled subtly
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.PushPin, contentDescription = "مثبتة", tint = palette.accentText, modifier = Modifier.size(16.dp))
                            Text(
                                firstPin.text.ifBlank { "رسالة مثبتة" },
                                color = palette.text,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text("${pinnedMsgs.size}", color = palette.accentText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        bottomBar = {
            Surface(color = palette.header, tonalElevation = 0.dp) {
                Column(modifier = Modifier.fillMaxWidth().imePadding()) {
                    if (blockedByMe || blockedByPeer) {
                        Text(
                            if (blockedByMe) "لقد قمت بحظر هذا المستخدم. ارفع الحظر للمراسلة." else "لا يمكنك إرسال رسائل في هذه المحادثة.",
                            color = palette.danger,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(14.dp)
                        )
                    } else {
                        if (replyTarget != null || editTarget != null) {
                            val label = if (editTarget != null) "تعديل الرسالة" else "رد على رسالة"
                            val preview = (editTarget?.text ?: replyTarget?.text.orEmpty()).ifBlank { "وسائط" }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(palette.panel)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(34.dp)
                                        .background(palette.accent, RoundedCornerShape(2.dp))
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(label, color = palette.accentText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(preview, color = palette.textSec, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { replyTarget = null; editTarget = null; inputText = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "إلغاء", tint = palette.textSec)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = { showEmojiSheet = true },
                                modifier = Modifier.testTag("chat_emoji_btn")
                            ) {
                                Icon(Icons.Filled.EmojiEmotions, contentDescription = "إيموجي وملصقات", tint = palette.textSec)
                            }
                            IconButton(
                                onClick = {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                modifier = Modifier.testTag("chat_photo_btn")
                            ) {
                                Icon(Icons.Filled.Image, contentDescription = "إرفاق صورة", tint = palette.textSec)
                            }
                            OutlinedTextField(
                                value = inputText,
                                onValueChange = {
                                    inputText = it
                                    if (it.isNotEmpty() && editTarget == null) controller.sendTypingPulse(true)
                                },
                                placeholder = { Text("رسالة مشفرة...", color = palette.textMuted) },
                                maxLines = 4,
                                shape = RoundedCornerShape(24.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = palette.input,
                                    unfocusedContainerColor = palette.input,
                                    focusedBorderColor = Color.Transparent,
                                    unfocusedBorderColor = Color.Transparent,
                                    focusedTextColor = palette.text,
                                    unfocusedTextColor = palette.text
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("chat_message_input")
                            )
                            IconButton(
                                onClick = {
                                    val txt = inputText.trim()
                                    if (txt.isEmpty()) return@IconButton
                                    val editing = editTarget
                                    if (editing != null) {
                                        controller.editMessage(editing.id, txt, editing.replyTo)
                                        editTarget = null
                                        inputText = ""
                                    } else {
                                        val quote = replyTarget?.toQuote(myIdentity.phoneHash, myAccount.displayName, peerName)
                                        controller.sendText(txt, quote) {
                                            inputText = ""
                                            replyTarget = null
                                        }
                                    }
                                },
                                enabled = inputText.isNotBlank() && !chatState.isSending,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(if (inputText.isNotBlank()) palette.accent else palette.input)
                                    .testTag("chat_send_btn")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "إرسال",
                                    tint = if (inputText.isNotBlank()) Color.White else palette.textMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        WallpaperBackground(
            config = wallpaperConfig,
            modifier = Modifier.fillMaxSize().padding(innerPadding)
        ) {
            when {
                chatState.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = palette.accent)
                }
                chatState.error != null -> EmptyStateView(
                    icon = Icons.Filled.ErrorOutline,
                    title = "خطأ في التشفير",
                    subtitle = chatState.error!!,
                    modifier = Modifier.fillMaxSize()
                )
                displayedMessages.isEmpty() -> EmptyStateView(
                    icon = Icons.Filled.Lock,
                    title = "محادثة مشفّرة بالكامل",
                    subtitle = "أرسل أول رسالة، تُشفّر على جهازك قبل وصولها للسحابة.",
                    modifier = Modifier.fillMaxSize()
                )
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                    contentPadding = PaddingValues(vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(displayedMessages, key = { it.id }) { msg ->
                        val isMe = msg.senderHash == myIdentity.phoneHash
                        val isRead = !conv.isSelf && isMe && msg.createdAtMs > 0L && peerLastReadAt >= msg.createdAtMs
                        val isStarred = starredMsgIds.contains(msg.id)
                        val isPinned = conv.pinnedMessageIds.contains(msg.id)

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = if (isMe) Alignment.End else Alignment.Start
                        ) {
                            val bubbleColor = if (isMe) palette.bubbleOut else palette.bubbleIn
                            val bubbleText = if (isMe) palette.bubbleOutText else palette.bubbleInText
                            Surface(
                                shape = RoundedCornerShape(
                                    topStart = 14.dp,
                                    topEnd = 14.dp,
                                    bottomStart = if (isMe) 14.dp else 4.dp,
                                    bottomEnd = if (isMe) 4.dp else 14.dp
                                ),
                                color = if (msg.msgType == "sticker" && !msg.deletedForEveryone) Color.Transparent else bubbleColor,
                                modifier = Modifier
                                    .widthIn(max = 310.dp)
                                    .combinedClickable(
                                        onClick = { if (!msg.deletedForEveryone) actionTarget = msg },
                                        onLongClick = { if (!msg.deletedForEveryone) actionTarget = msg }
                                    )
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                    if (msg.replyTo != null && !msg.deletedForEveryone) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(palette.quoteBg)
                                                .padding(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(3.dp)
                                                    .height(30.dp)
                                                    .background(palette.accent, RoundedCornerShape(2.dp))
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Column {
                                                Text(msg.replyTo.senderName, color = palette.accentText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                Text(msg.replyTo.preview, color = palette.textSec, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        Spacer(Modifier.height(4.dp))
                                    }

                                    when {
                                        msg.deletedForEveryone -> Text(
                                            "🚫 تم حذف هذه الرسالة",
                                            color = palette.textMuted,
                                            fontStyle = FontStyle.Italic,
                                            fontSize = 13.sp
                                        )
                                        msg.msgType == "sticker" -> {
                                            val bg = TimeFormatters.parseHexColor(msg.stickerBg ?: "#005C4B", palette.accent)
                                            Column(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(Brush.verticalGradient(listOf(bg, bg.copy(alpha = 0.72f))))
                                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Text(msg.stickerEmoji ?: "✨", fontSize = 44.sp)
                                                if (!msg.stickerLabel.isNullOrBlank()) {
                                                    Text(msg.stickerLabel, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                }
                                            }
                                        }
                                        msg.msgType == "image" && !msg.mediaBase64.isNullOrBlank() -> {
                                            Base64ImageView(
                                                base64OrDataUrl = msg.mediaBase64,
                                                contentDescription = msg.caption ?: "صورة مشفرة",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 120.dp, max = 260.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                            )
                                            if (!msg.caption.isNullOrBlank()) {
                                                Spacer(Modifier.height(5.dp))
                                                Text(msg.caption, color = bubbleText, fontSize = fontSp)
                                            }
                                        }
                                        else -> Text(msg.text, color = bubbleText, fontSize = fontSp)
                                    }

                                    Spacer(Modifier.height(3.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.align(Alignment.End)
                                    ) {
                                        if (uiSettings.showCipherInspectButton && !msg.deletedForEveryone) {
                                            Icon(
                                                Icons.Filled.Code,
                                                contentDescription = "عرض التشفير",
                                                tint = palette.textMuted,
                                                modifier = Modifier
                                                    .size(14.dp)
                                                    .clickable { cipherInspectTarget = msg }
                                            )
                                        }
                                        if (isPinned) {
                                            Icon(Icons.Filled.PushPin, contentDescription = "مثبتة", tint = palette.textMuted, modifier = Modifier.size(12.dp))
                                        }
                                        if (isStarred) {
                                            Icon(Icons.Filled.Star, contentDescription = "مميزة", tint = Color(0xFFF59E0B), modifier = Modifier.size(12.dp))
                                        }
                                        if (msg.edited && !msg.deletedForEveryone) {
                                            Text("معدّلة", color = palette.textMuted, fontSize = 10.sp)
                                        }
                                        Text(
                                            TimeFormatters.formatMessageTime(msg.createdAtMs),
                                            color = palette.textMuted,
                                            fontSize = 10.sp
                                        )
                                        if (isMe) {
                                            Icon(
                                                imageVector = when {
                                                    msg.pending -> Icons.Filled.Schedule
                                                    isRead -> Icons.Filled.DoneAll
                                                    else -> Icons.Filled.Done
                                                },
                                                contentDescription = if (isRead) "مقروءة" else "مرسلة",
                                                tint = if (isRead) palette.tickRead else palette.textMuted,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (msg.decryptedReactions.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.padding(top = 2.dp, start = 6.dp, end = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    msg.decryptedReactions.values.groupingBy { it }.eachCount().forEach { (emoji, count) ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = palette.elevated
                                        ) {
                                            Text(
                                                if (count > 1) "$emoji $count" else emoji,
                                                fontSize = 12.sp,
                                                color = palette.text,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEmojiSheet) {
        EmojiStickerSheet(
            onDismiss = { showEmojiSheet = false },
            onEmojiSelected = { inputText += it },
            onStickerSelected = { st ->
                val quote = replyTarget?.toQuote(myIdentity.phoneHash, myAccount.displayName, peerName)
                controller.sendSticker(st.emoji, st.label, st.bgHex, quote) { replyTarget = null }
            }
        )
    }

    actionTarget?.let { target ->
        val isMine = target.senderHash == myIdentity.phoneHash
        val now = System.currentTimeMillis()
        val canEdit = isMine && target.msgType == "text" && !target.deletedForEveryone &&
            (target.createdAtMs == 0L || now - target.createdAtMs < AppLimits.EDIT_WINDOW_MS)
        val canDeleteAll = isMine && !target.deletedForEveryone &&
            (target.createdAtMs == 0L || now - target.createdAtMs < AppLimits.DELETE_FOR_EVERYONE_WINDOW_MS)

        AlertDialog(
            onDismissRequest = { actionTarget = null },
            containerColor = palette.panel,
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    QUICK_REACTIONS.forEach { emoji ->
                        Text(
                            emoji,
                            fontSize = 24.sp,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    controller.toggleReaction(target, emoji)
                                    actionTarget = null
                                }
                                .padding(6.dp)
                        )
                    }
                }
            },
            text = {
                Column {
                    ListItem(
                        headlineContent = { Text("رد", color = palette.text) },
                        leadingContent = { Icon(Icons.Filled.Reply, contentDescription = null, tint = palette.accentText) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { replyTarget = target; actionTarget = null }
                    )
                    if (target.text.isNotBlank()) {
                        ListItem(
                            headlineContent = { Text("نسخ النص", color = palette.text) },
                            leadingContent = { Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = palette.textSec) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable {
                                clipboard.setText(AnnotatedString(target.text))
                                onToast("تم النسخ")
                                actionTarget = null
                            }
                        )
                    }
                    ListItem(
                        headlineContent = { Text(if (conv.pinnedMessageIds.contains(target.id)) "إلغاء التثبيت" else "تثبيت الرسالة", color = palette.text) },
                        leadingContent = { Icon(Icons.Filled.PushPin, contentDescription = null, tint = palette.textSec) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable {
                            controller.togglePin(conv.pinnedMessageIds, target.id)
                            actionTarget = null
                        }
                    )
                    ListItem(
                        headlineContent = { Text(if (starredMsgIds.contains(target.id)) "إزالة النجمة" else "تمييز بنجمة", color = palette.text) },
                        leadingContent = { Icon(Icons.Filled.Star, contentDescription = null, tint = Color(0xFFF59E0B)) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { onToggleStarred(target.id); actionTarget = null }
                    )
                    if (canEdit) {
                        ListItem(
                            headlineContent = { Text("تعديل", color = palette.text) },
                            leadingContent = { Icon(Icons.Filled.Edit, contentDescription = null, tint = palette.accentText) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable {
                                editTarget = target
                                inputText = target.text
                                actionTarget = null
                            }
                        )
                    }
                    ListItem(
                        headlineContent = { Text("حذف لديّ", color = palette.danger) },
                        leadingContent = { Icon(Icons.Filled.Delete, contentDescription = null, tint = palette.danger) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { controller.deleteForMe(target.id); actionTarget = null }
                    )
                    if (canDeleteAll) {
                        ListItem(
                            headlineContent = { Text("حذف لدى الجميع", color = palette.danger) },
                            leadingContent = { Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = palette.danger) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { controller.deleteForEveryone(target.id); actionTarget = null }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { actionTarget = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("إغلاق", color = palette.textSec)
                }
            }
        )
    }

    cipherInspectTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { cipherInspectTarget = null },
            containerColor = palette.panel,
            title = { Text("النص المشفّر (AES-GCM)", color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("IV:", color = palette.accentText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(target.iv, color = palette.textSec, fontFamily = IbmPlexMono, fontSize = 11.sp)
                    Text("Ciphertext:", color = palette.accentText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(target.ciphertext.take(280), color = palette.textSec, fontFamily = IbmPlexMono, fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { cipherInspectTarget = null }) { Text("حسناً", color = palette.accentText) }
            }
        )
    }

    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            containerColor = palette.panel,
            title = { Text("معلومات المحادثة والأمان", color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    AvatarCircle(name = peerName, avatarDataUrl = chatState.peerAccount?.avatarDataUrl, size = 64.dp)
                    Text(peerName, color = palette.text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    chatState.peerAccount?.bio?.takeIf { it.isNotBlank() }?.let {
                        Text(it, color = palette.textSec, fontSize = 13.sp)
                    }
                    HorizontalDivider(color = palette.border)
                    Text("رقم الأمان (Safety Number)", color = palette.accentText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Surface(shape = RoundedCornerShape(10.dp), color = palette.elevated) {
                        Text(
                            chatState.safetyNumber.ifBlank { "..." },
                            color = palette.text,
                            fontFamily = IbmPlexMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                    Text(
                        "التشفير: ECDH P-256 + HKDF-SHA256 + AES-GCM-256",
                        color = palette.textMuted,
                        fontSize = 11.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) { Text("إغلاق", color = palette.accentText) }
            }
        )
    }

    if (showWallpaperDialog) {
        WallpaperPickerDialog(
            current = wallpaperConfig,
            allowScopeChoice = true,
            onDismiss = { showWallpaperDialog = false },
            onApply = { cfg, global -> onSetWallpaper(cfg, global) }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = palette.panel,
            title = { Text("مسح جميع الرسائل؟", color = palette.text, fontWeight = FontWeight.Bold) },
            text = { Text("سيتم حذف الرسائل من قاعدة البيانات السحابية ولا يمكن التراجع.", color = palette.textSec) },
            confirmButton = {
                Button(
                    onClick = { controller.clearAllMessages(); showClearConfirm = false },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.danger, contentColor = Color.White)
                ) { Text("مسح") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("إلغاء", color = palette.textSec) }
            }
        )
    }
}

private fun PlainMessage.toQuote(myHash: String, myName: String, peerName: String): ReplyQuote = ReplyQuote(
    id = id,
    senderHash = senderHash,
    senderName = if (senderHash == myHash) myName else peerName,
    msgType = msgType,
    preview = when (msgType) {
        "image" -> if (!caption.isNullOrBlank()) "صورة: $caption" else "صورة"
        "sticker" -> "ملصق ${stickerEmoji.orEmpty()}"
        else -> text
    }.take(100)
)
