package com.calculator.vault.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calculator.vault.data.CallHistoryItem
import com.calculator.vault.ui.components.AvatarCircle
import com.calculator.vault.ui.components.EmptyStateView
import com.calculator.vault.ui.components.TimeFormatters
import com.calculator.vault.ui.theme.LocalVaultPalette

@Composable
fun CallsHistoryScreen(
    calls: List<CallHistoryItem>,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onOpenChat: (String) -> Unit
) {
    val palette = LocalVaultPalette.current

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            color = palette.elevated,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().padding(12.dp)
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Filled.Info, contentDescription = null, tint = palette.accentText, modifier = Modifier.size(20.dp))
                Text(
                    "يُعرض هنا سجل المكالمات المحفوظة في حسابك. المكالمات الصوتية والمرئية المباشرة عبر WebRTC غير مفعّلة في هذا الإصدار المحلي.",
                    color = palette.textSec,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Filled.Refresh, contentDescription = "تحديث السجل", tint = palette.accentText)
                }
            }
        }

        when {
            isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = palette.accent)
            }
            calls.isEmpty() -> EmptyStateView(
                icon = Icons.Filled.Call,
                title = "لا توجد مكالمات مسجلة",
                subtitle = "ستظهر هنا تفاصيل المكالمات الصوتية والمرئية المسجلة في محادثاتك.",
                actionLabel = "تحديث",
                onAction = onRefresh,
                modifier = Modifier.fillMaxSize()
            )
            else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(calls, key = { "${it.convId}_${it.id}" }) { call ->
                    val isMissed = call.status == "missed" || call.status == "rejected"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AvatarCircle(name = call.peerName, size = 48.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                call.peerName,
                                color = if (isMissed && !call.isOutgoing) palette.danger else palette.text,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (call.isOutgoing) Icons.AutoMirrored.Filled.CallMade else Icons.AutoMirrored.Filled.CallReceived,
                                    contentDescription = if (call.isOutgoing) "صادرة" else "واردة",
                                    tint = if (isMissed) palette.danger else palette.accentText,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = buildString {
                                        append(TimeFormatters.formatChatListTime(call.createdAtMs))
                                        if (call.durationSec > 0) append(" · ${TimeFormatters.formatDuration(call.durationSec)}")
                                        else if (call.status == "missed") append(" · فائتة")
                                    },
                                    color = palette.textSec,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        Icon(
                            imageVector = if (call.callType == "video") Icons.Filled.Videocam else Icons.Filled.Call,
                            contentDescription = if (call.callType == "video") "فيديو" else "صوتية",
                            tint = palette.textMuted,
                            modifier = Modifier.size(20.dp)
                        )
                        IconButton(onClick = { onOpenChat(call.convId) }) {
                            Icon(Icons.Filled.ChatBubbleOutline, contentDescription = "فتح المحادثة", tint = palette.accentText)
                        }
                    }
                    HorizontalDivider(color = palette.border, modifier = Modifier.padding(start = 74.dp))
                }
            }
        }
    }
}
