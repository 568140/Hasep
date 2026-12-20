package com.calculator.vault.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.calculator.vault.data.ChannelDoc
import com.calculator.vault.data.PhoneAccountDoc
import com.calculator.vault.data.StatusUpdateDoc
import com.calculator.vault.ui.components.AvatarCircle
import com.calculator.vault.ui.components.Base64ImageView
import com.calculator.vault.ui.components.TimeFormatters
import com.calculator.vault.ui.theme.LocalVaultPalette
import kotlinx.coroutines.delay

private val STATUS_COLORS = listOf("#005C4B", "#0D47A1", "#880E4F", "#4A148C", "#BF360C", "#263238")

@Composable
fun StatusTabScreen(
    myAccount: PhoneAccountDoc,
    statuses: List<StatusUpdateDoc>,
    seenStatusIds: Set<String>,
    channels: List<ChannelDoc>,
    isBusy: Boolean,
    onMarkSeen: (String) -> Unit,
    onPublishText: (text: String, bgColor: String, onDone: () -> Unit) -> Unit,
    onPublishImage: (uri: android.net.Uri, caption: String, onDone: () -> Unit) -> Unit,
    onDeleteStatus: (String) -> Unit,
    onOpenChannel: (String) -> Unit,
    onToggleFollowChannel: (ChannelDoc) -> Unit,
    onCreateChannelClick: () -> Unit
) {
    val palette = LocalVaultPalette.current
    val context = LocalContext.current
    var showTextCompose by remember { mutableStateOf(false) }
    var viewingStatus by remember { mutableStateOf<StatusUpdateDoc?>(null) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            onPublishImage(uri, "") {}
        }
    }

    val myStatuses = remember(statuses, myAccount.phoneHash) { statuses.filter { it.authorHash == myAccount.phoneHash } }
    val otherStatuses = remember(statuses, myAccount.phoneHash) { statuses.filter { it.authorHash != myAccount.phoneHash } }
    val recentStatuses = otherStatuses.filter { !seenStatusIds.contains(it.id) }
    val seenStatuses = otherStatuses.filter { seenStatusIds.contains(it.id) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (myStatuses.isNotEmpty()) viewingStatus = myStatuses.first()
                        else showTextCompose = true
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box {
                    AvatarCircle(name = myAccount.displayName, avatarDataUrl = myAccount.avatarDataUrl, size = 54.dp)
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(palette.accent)
                            .border(2.dp, palette.sidebar, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "إضافة حالة", tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("حالتي", color = palette.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text(
                        if (myStatuses.isNotEmpty()) "${myStatuses.size} حالة نشطة (24 ساعة)" else "اضغط لإضافة حالة نصية أو صورة",
                        color = palette.textSec,
                        fontSize = 13.sp
                    )
                }
                IconButton(onClick = { showTextCompose = true }, modifier = Modifier.testTag("status_add_text_btn")) {
                    Icon(Icons.Filled.Edit, contentDescription = "حالة نصية", tint = palette.accentText)
                }
                IconButton(
                    onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.testTag("status_add_image_btn")
                ) {
                    Icon(Icons.Filled.PhotoCamera, contentDescription = "حالة صورة", tint = palette.accentText)
                }
            }
            if (isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp), color = palette.accent)
            HorizontalDivider(color = palette.border)
        }

        if (recentStatuses.isNotEmpty()) {
            item {
                Text(
                    "تحديثات حديثة",
                    color = palette.accentText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
            items(recentStatuses, key = { it.id }) { st ->
                StatusRow(st, seen = false, onClick = {
                    onMarkSeen(st.id)
                    viewingStatus = st
                })
            }
        }

        if (seenStatuses.isNotEmpty()) {
            item {
                Text(
                    "التحديثات المشاهَدة",
                    color = palette.textMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
            items(seenStatuses, key = { it.id }) { st ->
                StatusRow(st, seen = true, onClick = { viewingStatus = st })
            }
        }

        // Channels Section
        item {
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = palette.border)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("القنوات", color = palette.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                TextButton(onClick = onCreateChannelClick, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("إنشاء قناة")
                }
            }
        }

        if (channels.isEmpty()) {
            item {
                Text(
                    "لا توجد قنوات متاحة بعد. أنشئ أول قناة لمشاركة الأخبار.",
                    color = palette.textMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        } else {
            items(channels, key = { "disc_${it.id}" }) { ch ->
                val isFollowing = ch.followerHashes.contains(myAccount.phoneHash)
                val isOwner = ch.ownerHash == myAccount.phoneHash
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
                        Text(ch.name, color = palette.text, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${ch.followerCount} متابع · ${ch.lastPostPreview.ifBlank { ch.description }}",
                            color = palette.textSec,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!isOwner) {
                        OutlinedButton(
                            onClick = { onToggleFollowChannel(ch) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(if (isFollowing) "متابَع" else "متابعة", fontSize = 12.sp)
                        }
                    }
                }
                HorizontalDivider(color = palette.border, modifier = Modifier.padding(start = 74.dp))
            }
        }
    }

    if (showTextCompose) {
        var text by remember { mutableStateOf("") }
        var colorHex by remember { mutableStateOf(STATUS_COLORS.first()) }
        AlertDialog(
            onDismissRequest = { showTextCompose = false },
            containerColor = palette.panel,
            title = { Text("حالة نصية جديدة", color = palette.text, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(TimeFormatters.parseHexColor(colorHex, palette.accent))
                            .padding(14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text.ifBlank { "اكتب حالتك هنا..." },
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }
                    OutlinedTextField(
                        value = text,
                        onValueChange = { if (it.length <= 280) text = it },
                        placeholder = { Text("ماذا يحدث اليوم؟") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(STATUS_COLORS) { hex ->
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(TimeFormatters.parseHexColor(hex, palette.accent))
                                    .border(
                                        if (colorHex == hex) 3.dp else 1.dp,
                                        if (colorHex == hex) Color.White else palette.border,
                                        CircleShape
                                    )
                                    .clickable { colorHex = hex }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { onPublishText(text, colorHex) { showTextCompose = false } },
                    enabled = text.isNotBlank() && !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.White)
                ) { Text("نشر") }
            },
            dismissButton = {
                TextButton(onClick = { showTextCompose = false }) { Text("إلغاء", color = palette.textSec) }
            }
        )
    }

    viewingStatus?.let { st ->
        StatusViewerDialog(
            status = st,
            isMine = st.authorHash == myAccount.phoneHash,
            onDelete = {
                onDeleteStatus(st.id)
                viewingStatus = null
            },
            onDismiss = { viewingStatus = null }
        )
    }
}

@Composable
private fun StatusRow(st: StatusUpdateDoc, seen: Boolean, onClick: () -> Unit) {
    val palette = LocalVaultPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .border(2.5.dp, if (seen) palette.textMuted else palette.accent, CircleShape)
                .padding(3.dp),
            contentAlignment = Alignment.Center
        ) {
            AvatarCircle(name = st.authorName, avatarDataUrl = st.authorAvatar, size = 46.dp)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(st.authorName, color = palette.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(
                "${TimeFormatters.formatChatListTime(st.createdAtMs)} · ${if (st.kind == "image") "صورة" else st.text.orEmpty()}",
                color = palette.textSec,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StatusViewerDialog(
    status: StatusUpdateDoc,
    isMine: Boolean,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var progress by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(status.id) {
        while (progress < 1f) {
            delay(50L)
            progress += 0.01f
        }
        onDismiss()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler(onBack = onDismiss)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (status.kind == "text") TimeFormatters.parseHexColor(status.bgColor, Color(0xFF005C4B))
                    else Color.Black
                )
                .clickable(onClick = onDismiss)
        ) {
            if (status.kind == "image" && !status.imageDataUrl.isNullOrBlank()) {
                Base64ImageView(
                    base64OrDataUrl = status.imageDataUrl,
                    contentDescription = status.caption ?: "صورة الحالة",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    status.text.orEmpty(),
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(28.dp)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(12.dp)
            ) {
                LinearProgressIndicator(
                    progress = { progress },
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.3f),
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp))
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AvatarCircle(name = status.authorName, avatarDataUrl = status.authorAvatar, size = 38.dp)
                        Column {
                            Text(status.authorName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(TimeFormatters.formatMessageTime(status.createdAtMs), color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                        }
                    }
                    Row {
                        if (isMine) {
                            IconButton(onClick = onDelete) {
                                Icon(Icons.Filled.Delete, contentDescription = "حذف الحالة", tint = Color.White)
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = Color.White)
                        }
                    }
                }
            }

            if (!status.caption.isNullOrBlank()) {
                Text(
                    status.caption,
                    color = Color.White,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(16.dp)
                )
            }
        }
    }
}
