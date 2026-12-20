package com.calculator.vault.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calculator.vault.data.*
import com.calculator.vault.ui.components.AvatarCircle
import com.calculator.vault.ui.components.Base64ImageView
import com.calculator.vault.ui.components.TimeFormatters
import com.calculator.vault.ui.components.WallpaperBackground
import com.calculator.vault.ui.theme.LocalVaultPalette

@Composable
fun CreateGroupDialog(
    contacts: List<SavedContact>,
    onDismiss: () -> Unit,
    onCreate: (name: String, desc: String, members: List<Pair<String, String>>) -> Unit
) {
    val palette = LocalVaultPalette.current
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    val selected = remember { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.panel,
        title = { Text("إنشاء مجموعة جديدة", color = palette.text, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم المجموعة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("وصف مختصر (اختياري)") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                if (contacts.isNotEmpty()) {
                    Text("إضافة أعضاء من جهات الاتصال:", color = palette.textSec, fontSize = 12.sp)
                    LazyColumn(modifier = Modifier.heightIn(max = 160.dp)) {
                        items(contacts, key = { it.phoneHash }) { c ->
                            val isChecked = selected.contains(c.phoneHash)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (isChecked) selected.remove(c.phoneHash) else selected.add(c.phoneHash)
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = isChecked, onCheckedChange = {
                                    if (it) selected.add(c.phoneHash) else selected.remove(c.phoneHash)
                                })
                                Text(c.displayName, color = palette.text)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val members = contacts.filter { selected.contains(it.phoneHash) }.map { it.phoneHash to it.displayName }
                    onCreate(name, desc, members)
                    onDismiss()
                },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.White)
            ) { Text("إنشاء") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = palette.textSec) } }
    )
}

@Composable
fun JoinGroupDialog(
    onDismiss: () -> Unit,
    onJoin: (code: String, onError: (String) -> Unit) -> Unit
) {
    val palette = LocalVaultPalette.current
    var code by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.panel,
        title = { Text("الانضمام لمجموعة", color = palette.text, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it; err = null },
                    label = { Text("رمز الدعوة") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                err?.let { Text(it, color = palette.danger, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            Button(
                onClick = { onJoin(code) { err = it } },
                enabled = code.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.White)
            ) { Text("انضمام") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = palette.textSec) } }
    )
}

@Composable
fun CreateChannelDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, desc: String) -> Unit
) {
    val palette = LocalVaultPalette.current
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.panel,
        title = { Text("إنشاء قناة جديدة", color = palette.text, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم القناة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("وصف القناة") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, desc); onDismiss() },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.White)
            ) { Text("إنشاء") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = palette.textSec) } }
    )
}

@Composable
fun GroupChatScreen(
    group: GroupDoc,
    messages: List<GroupMessageDoc>,
    myAccount: PhoneAccountDoc,
    wallpaperConfig: ChatWallpaperConfig,
    onSendText: (String, ReplyQuote?, () -> Unit) -> Unit,
    onSendImage: (android.net.Uri, String, () -> Unit) -> Unit,
    onToggleReaction: (GroupMessageDoc, String) -> Unit,
    onLeaveGroup: () -> Unit,
    onToast: (String) -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalVaultPalette.current
    val clipboard = LocalClipboardManager.current
    var input by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<GroupMessageDoc?>(null) }
    var showInfo by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val isAdmin = group.adminHashes.contains(myAccount.phoneHash)
    val canSend = !group.onlyAdminsSend || isAdmin

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onSendImage(uri, input.trim()) { input = ""; replyTarget = null }
    }

    BackHandler(onBack = onBack)

    Scaffold(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        containerColor = palette.bg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(color = palette.header) {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = palette.text)
                    }
                    Row(
                        modifier = Modifier.weight(1f).clickable { showInfo = true }.padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AvatarCircle(name = group.name, size = 40.dp, icon = Icons.Filled.Groups)
                        Column {
                            Text(group.name, color = palette.text, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${group.memberHashes.size} عضو", color = palette.textSec, fontSize = 12.sp)
                        }
                    }
                    IconButton(onClick = { showInfo = true }) {
                        Icon(Icons.Filled.Info, contentDescription = "معلومات المجموعة", tint = palette.textSec)
                    }
                }
            }
        },
        bottomBar = {
            Surface(color = palette.header) {
                Column(modifier = Modifier.fillMaxWidth().imePadding()) {
                    if (!canSend) {
                        Text("الإرسال متاح للمشرفين فقط", color = palette.textSec, fontSize = 13.sp, modifier = Modifier.padding(14.dp))
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(6.dp),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }) {
                                Icon(Icons.Filled.Image, contentDescription = "صورة", tint = palette.textSec)
                            }
                            OutlinedTextField(
                                value = input,
                                onValueChange = { input = it },
                                placeholder = { Text("رسالة للمجموعة...") },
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
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    val quote = replyTarget?.let {
                                        ReplyQuote(it.id, it.senderHash, it.senderName, it.msgType, it.text.take(80))
                                    }
                                    onSendText(input, quote) { input = ""; replyTarget = null }
                                },
                                enabled = input.isNotBlank(),
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(if (input.isNotBlank()) palette.accent else palette.input)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال", tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        WallpaperBackground(config = wallpaperConfig, modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                contentPadding = PaddingValues(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    if (msg.msgType == "system") {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Surface(color = palette.dayBg, shape = RoundedCornerShape(10.dp)) {
                                Text(msg.text, color = palette.textSec, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                            }
                        }
                    } else {
                        val isMe = msg.senderHash == myAccount.phoneHash
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = if (isMe) Alignment.End else Alignment.Start
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isMe) palette.bubbleOut else palette.bubbleIn,
                                modifier = Modifier
                                    .widthIn(max = 310.dp)
                                    .clickable { onToggleReaction(msg, "❤️") }
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                    if (!isMe) {
                                        Text(msg.senderName, color = palette.accentText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                    if (msg.msgType == "image" && !msg.mediaData.isNullOrBlank()) {
                                        Base64ImageView(
                                            base64OrDataUrl = msg.mediaData,
                                            contentDescription = "صورة",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp).clip(RoundedCornerShape(8.dp))
                                        )
                                        Spacer(Modifier.height(4.dp))
                                    }
                                    if (msg.text.isNotBlank()) {
                                        Text(msg.text, color = if (isMe) palette.bubbleOutText else palette.bubbleInText, fontSize = 14.sp)
                                    }
                                    Text(
                                        TimeFormatters.formatMessageTime(msg.createdAtMs),
                                        color = palette.textMuted,
                                        fontSize = 10.sp,
                                        modifier = Modifier.align(Alignment.End)
                                    )
                                }
                            }
                            if (msg.reactions.isNotEmpty()) {
                                Text(
                                    msg.reactions.values.groupingBy { it }.eachCount().entries.joinToString(" ") { "${it.key} ${it.value}" },
                                    fontSize = 11.sp,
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

    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            containerColor = palette.panel,
            title = { Text(group.name, color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (group.description.isNotBlank()) Text(group.description, color = palette.textSec, fontSize = 13.sp)
                    if (group.inviteCode.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("رمز الدعوة: ${group.inviteCode}", color = palette.accentText, fontSize = 13.sp)
                            IconButton(onClick = {
                                clipboard.setText(AnnotatedString(group.inviteCode))
                                onToast("تم نسخ رمز الدعوة")
                            }) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "نسخ", tint = palette.accentText)
                            }
                        }
                    }
                    Text("الأعضاء (${group.memberHashes.size}):", color = palette.text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    group.membersMap.values.take(10).forEach { memberName ->
                        Text("• $memberName", color = palette.textSec, fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { onLeaveGroup(); showInfo = false }) {
                    Text("مغادرة المجموعة", color = palette.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showInfo = false }) { Text("إغلاق", color = palette.textSec) }
            }
        )
    }
}

@Composable
fun ChannelScreen(
    channel: ChannelDoc,
    posts: List<ChannelPostDoc>,
    myAccount: PhoneAccountDoc,
    onToggleFollow: () -> Unit,
    onPublishText: (String, () -> Unit) -> Unit,
    onPublishImage: (android.net.Uri, String, () -> Unit) -> Unit,
    onToggleReaction: (ChannelPostDoc, String) -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalVaultPalette.current
    val isOwner = channel.ownerHash == myAccount.phoneHash
    val isFollowing = channel.followerHashes.contains(myAccount.phoneHash)
    var input by remember { mutableStateOf("") }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPublishImage(uri, input.trim()) { input = "" }
    }

    BackHandler(onBack = onBack)

    Scaffold(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        containerColor = palette.bg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(color = palette.header) {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = palette.text)
                    }
                    AvatarCircle(name = channel.name, size = 40.dp, icon = Icons.Filled.Campaign, accentBg = Color(0xFF0284C7))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(channel.name, color = palette.text, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${channel.followerCount} متابع", color = palette.textSec, fontSize = 12.sp)
                    }
                    if (!isOwner) {
                        TextButton(onClick = onToggleFollow, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(if (isFollowing) "إلغاء المتابعة" else "متابعة", color = palette.accentText)
                        }
                    }
                }
            }
        },
        bottomBar = {
            if (isOwner) {
                Surface(color = palette.header) {
                    Row(
                        modifier = Modifier.fillMaxWidth().imePadding().padding(6.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) {
                            Icon(Icons.Filled.Image, contentDescription = "صورة", tint = palette.textSec)
                        }
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            placeholder = { Text("انشر تحديثاً في القناة...") },
                            maxLines = 4,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { onPublishText(input) { input = "" } },
                            enabled = input.isNotBlank(),
                            modifier = Modifier.size(48.dp).clip(CircleShape).background(if (input.isNotBlank()) palette.accent else palette.input)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "نشر", tint = Color.White)
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(posts, key = { it.id }) { post ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.panel,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (post.kind == "image" && !post.imageDataUrl.isNullOrBlank()) {
                            Base64ImageView(
                                base64OrDataUrl = post.imageDataUrl,
                                contentDescription = "صورة المنشور",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp).clip(RoundedCornerShape(10.dp))
                            )
                        }
                        if (post.text.isNotBlank()) Text(post.text, color = palette.text, fontSize = 15.sp)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("❤️", "👍", "🔥").forEach { emoji ->
                                    val count = post.reactions.values.count { it == emoji }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (post.reactions[myAccount.phoneHash] == emoji) palette.accentSoft else palette.elevated,
                                        modifier = Modifier.clickable { onToggleReaction(post, emoji) }
                                    ) {
                                        Text(
                                            if (count > 0) "$emoji $count" else emoji,
                                            fontSize = 12.sp,
                                            color = palette.text,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                            Text(TimeFormatters.formatChatListTime(post.createdAtMs), color = palette.textMuted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}
