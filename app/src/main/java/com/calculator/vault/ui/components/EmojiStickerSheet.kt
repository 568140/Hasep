package com.calculator.vault.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calculator.vault.ui.theme.LocalVaultPalette

data class StickerPreset(
    val id: String,
    val emoji: String,
    val label: String,
    val bgHex: String
)

val BUILTIN_STICKERS = listOf(
    StickerPreset("s1", "👋", "أهلاً بك", "#005C4B"),
    StickerPreset("s2", "🤝", "تمام!", "#0D47A1"),
    StickerPreset("s3", "❤️", "شكراً لك", "#880E4F"),
    StickerPreset("s4", "🔒", "سرّي وآمن", "#1B5E20"),
    StickerPreset("s5", "😂", "ههههه", "#E65100"),
    StickerPreset("s6", "☕", "صباح الخير", "#4E342E"),
    StickerPreset("s7", "🌙", "مساء النور", "#1A237E"),
    StickerPreset("s8", "🔥", "ممتاز!", "#B71C1C"),
    StickerPreset("s9", "🚀", "جاي الآن", "#004D40"),
    StickerPreset("s10", "🙏", "تسلم", "#4A148C"),
    StickerPreset("s11", "💡", "فكرة حلوة", "#F57F17"),
    StickerPreset("s12", "📞", "نتكلم لاحقاً", "#263238")
)

private val EMOJI_LIST = listOf(
    "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🤣", "😊", "😇", "🙂", "😉", "😍", "🥰", "😘", "😎",
    "🤩", "🥳", "🤔", "🤗", "🤭", "🤫", "🫡", "😴", "😔", "😢", "😭", "😡", "🤯", "😱", "🥺", "🙏",
    "👍", "👎", "👏", "🙌", "🤝", "✌️", "🤞", "🫶", "💪", "👌", "👋", "✋", "❤️", "🧡", "💛", "💚",
    "💙", "💜", "🖤", "🤍", "💔", "💯", "🔥", "✨", "⭐", "🎉", "🎊", "🎁", "☕", "🌹", "🌙", "🔒"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmojiStickerSheet(
    onDismiss: () -> Unit,
    onEmojiSelected: (String) -> Unit,
    onStickerSelected: (StickerPreset) -> Unit
) {
    val palette = LocalVaultPalette.current
    var tab by remember { mutableStateOf(0) } // 0 = emojis, 1 = stickers

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.panel,
        contentColor = palette.text
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    label = { Text("الإيموجي") },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("emoji_tab")
                )
                FilterChip(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    label = { Text("الملصقات") },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("sticker_tab")
                )
            }

            if (tab == 0) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 48.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(EMOJI_LIST) { emoji ->
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onEmojiSelected(emoji) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(emoji, fontSize = 24.sp)
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(BUILTIN_STICKERS, key = { it.id }) { sticker ->
                        val bg = TimeFormatters.parseHexColor(sticker.bgHex, palette.accent)
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.verticalGradient(listOf(bg, bg.copy(alpha = 0.72f)))
                                )
                                .clickable {
                                    onStickerSelected(sticker)
                                    onDismiss()
                                }
                                .padding(vertical = 12.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(sticker.emoji, fontSize = 32.sp)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                sticker.label,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
