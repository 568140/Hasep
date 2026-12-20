package com.calculator.vault.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calculator.vault.data.ChatWallpaperConfig
import com.calculator.vault.ui.theme.LocalVaultPalette

private val SOLID_PRESETS = listOf(
    "#0B141A", "#101B24", "#1A1625", "#0E231E", "#221A18", "#18212B", "#EFEAE2", "#E4EFEA"
)

private val GRADIENT_PRESETS = listOf(
    "#0B141A|#0F2F2A",
    "#0F172A|#1E1B4B",
    "#18181B|#3F1D2E",
    "#0C1F26|#1B4332",
    "#1F2937|#111827",
    "#1E293B|#0F3D3E"
)

@Composable
fun WallpaperPickerDialog(
    current: ChatWallpaperConfig,
    allowScopeChoice: Boolean = false,
    onDismiss: () -> Unit,
    onApply: (config: ChatWallpaperConfig, applyGlobal: Boolean) -> Unit
) {
    val palette = LocalVaultPalette.current
    var selected by remember { mutableStateOf(current) }
    var applyGlobal by remember { mutableStateOf(!allowScopeChoice) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.panel,
        titleContentColor = palette.text,
        title = { Text("خلفية الدردشة", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("الافتراضي", color = palette.textSec, fontSize = 12.sp)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.elevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .border(
                            width = if (selected.mode == "default") 2.dp else 1.dp,
                            color = if (selected.mode == "default") palette.accent else palette.border,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { selected = ChatWallpaperConfig("default", "", 0f) }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("النمط الافتراضي الهادئ", color = palette.text, fontSize = 13.sp)
                    }
                }

                Text("ألوان ثابتة", color = palette.textSec, fontSize = 12.sp)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(104.dp)
                ) {
                    items(SOLID_PRESETS) { hex ->
                        val isSel = selected.mode == "solid" && selected.value == hex
                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(TimeFormatters.parseHexColor(hex, palette.bg))
                                .border(
                                    if (isSel) 2.5.dp else 1.dp,
                                    if (isSel) palette.accent else palette.border,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { selected = ChatWallpaperConfig("solid", hex, 0f) }
                        )
                    }
                }

                Text("تدرجات لونية", color = palette.textSec, fontSize = 12.sp)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(104.dp)
                ) {
                    items(GRADIENT_PRESETS) { spec ->
                        val parts = spec.split("|")
                        val c1 = TimeFormatters.parseHexColor(parts[0], palette.bg)
                        val c2 = TimeFormatters.parseHexColor(parts[1], palette.sidebar)
                        val isSel = selected.mode == "gradient" && selected.value == spec
                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Brush.verticalGradient(listOf(c1, c2)))
                                .border(
                                    if (isSel) 2.5.dp else 1.dp,
                                    if (isSel) palette.accent else palette.border,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { selected = ChatWallpaperConfig("gradient", spec, 0f) }
                        )
                    }
                }

                if (allowScopeChoice) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !applyGlobal,
                            onClick = { applyGlobal = false },
                            label = { Text("هذه الدردشة") },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = applyGlobal,
                            onClick = { applyGlobal = true },
                            label = { Text("كل الدردشات") },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onApply(selected, applyGlobal)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.White),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("تطبيق")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("إلغاء", color = palette.textSec)
            }
        }
    )
}
