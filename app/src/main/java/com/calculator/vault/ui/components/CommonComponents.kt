package com.calculator.vault.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calculator.vault.core.ImageUtils
import com.calculator.vault.core.PhoneUtils
import com.calculator.vault.data.ChatWallpaperConfig
import com.calculator.vault.ui.theme.LocalVaultPalette
import java.text.SimpleDateFormat
import java.util.*

object TimeFormatters {
    private val timeFmt = SimpleDateFormat("HH:mm", Locale.US)
    private val dateFmt = SimpleDateFormat("dd/MM/yyyy", Locale.US)

    fun formatMessageTime(ms: Long): String {
        if (ms <= 0L) return ""
        return timeFmt.format(Date(ms))
    }

    fun formatChatListTime(ms: Long): String {
        if (ms <= 0L) return ""
        val calNow = Calendar.getInstance()
        val calMsg = Calendar.getInstance().apply { timeInMillis = ms }
        return when {
            calNow.get(Calendar.YEAR) == calMsg.get(Calendar.YEAR) &&
                calNow.get(Calendar.DAY_OF_YEAR) == calMsg.get(Calendar.DAY_OF_YEAR) -> timeFmt.format(Date(ms))
            calNow.get(Calendar.YEAR) == calMsg.get(Calendar.YEAR) &&
                calNow.get(Calendar.DAY_OF_YEAR) - calMsg.get(Calendar.DAY_OF_YEAR) == 1 -> "أمس"
            else -> dateFmt.format(Date(ms))
        }
    }

    fun formatDuration(sec: Int): String {
        val m = sec / 60
        val s = sec % 60
        return "%d:%02d".format(m, s)
    }

    fun parseHexColor(hex: String, fallback: Color): Color = runCatching {
        Color(android.graphics.Color.parseColor(hex))
    }.getOrDefault(fallback)
}

@Composable
fun AvatarCircle(
    name: String,
    avatarDataUrl: String? = null,
    size: Dp = 44.dp,
    accentBg: Color? = null,
    icon: ImageVector? = null,
    onlineIndicator: Boolean = false
) {
    val palette = LocalVaultPalette.current
    val bitmap: Bitmap? = remember(avatarDataUrl) { ImageUtils.decodeDataUrlOrBase64(avatarDataUrl) }
    val bgColor = accentBg ?: remember(name) {
        val hues = listOf(
            Color(0xFF00A884), Color(0xFF0284C7), Color(0xFF7C3AED),
            Color(0xFFD97706), Color(0xFFE11D48), Color(0xFF0D9488)
        )
        hues[kotlin.math.abs(name.hashCode()) % hues.size]
    }
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "؟"

    Box(modifier = Modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(if (bitmap != null) palette.elevated else bgColor.copy(alpha = 0.22f))
                .border(1.dp, bgColor.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            when {
                bitmap != null -> Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "صورة $name",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                icon != null -> Icon(
                    imageVector = icon,
                    contentDescription = name,
                    tint = bgColor,
                    modifier = Modifier.size(size * 0.52f)
                )
                else -> Text(
                    text = initial,
                    color = bgColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = (size.value * 0.4f).sp
                )
            }
        }
        if (onlineIndicator) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(palette.accent)
                    .border(2.dp, palette.sidebar, CircleShape)
            )
        }
    }
}

@Composable
fun SearchBarField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    testTag: String = "search_input"
) {
    val palette = LocalVaultPalette.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(placeholder, color = palette.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "بحث", tint = palette.textSec) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.testTag("${testTag}_clear")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "مسح البحث", tint = palette.textSec)
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(24.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = palette.input,
            unfocusedContainerColor = palette.input,
            focusedBorderColor = palette.accent.copy(alpha = 0.6f),
            unfocusedBorderColor = Color.Transparent,
            focusedTextColor = palette.text,
            unfocusedTextColor = palette.text
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag)
    )
}

@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalVaultPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(palette.accentSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = palette.accentText, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = palette.text, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = palette.textSec, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun CountryPhoneInput(
    dialCode: String,
    onDialCodeChange: (String) -> Unit,
    phoneNumber: String,
    onPhoneNumberChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "phone"
) {
    val palette = LocalVaultPalette.current
    var menuExpanded by remember { mutableStateOf(false) }
    val selectedOption = remember(dialCode) {
        PhoneUtils.COUNTRY_CODES.find { it.dial == dialCode } ?: PhoneUtils.COUNTRY_CODES.first()
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.input,
                    modifier = Modifier
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { menuExpanded = true }
                        .testTag("${testTagPrefix}_country_selector")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(selectedOption.code, color = palette.accentText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(selectedOption.dial, color = palette.text, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = "اختر الدولة", tint = palette.textSec)
                    }
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    modifier = Modifier.background(palette.elevated)
                ) {
                    PhoneUtils.COUNTRY_CODES.forEach { opt ->
                        DropdownMenuItem(
                            text = { Text(opt.label, color = palette.text) },
                            onClick = {
                                onDialCodeChange(opt.dial)
                                menuExpanded = false
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = phoneNumber,
                onValueChange = onPhoneNumberChange,
                placeholder = { Text("501234567", color = palette.textMuted) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.input,
                    unfocusedContainerColor = palette.input,
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.border,
                    focusedTextColor = palette.text,
                    unfocusedTextColor = palette.text
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("${testTagPrefix}_number_input")
            )
        }
    }
}

@Composable
fun WallpaperBackground(
    config: ChatWallpaperConfig,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalVaultPalette.current
    val baseModifier = when (config.mode) {
        "solid" -> modifier.background(TimeFormatters.parseHexColor(config.value, palette.bg))
        "gradient" -> {
            val parts = config.value.split("|")
            val c1 = TimeFormatters.parseHexColor(parts.getOrElse(0) { "#0B141A" }, palette.bg)
            val c2 = TimeFormatters.parseHexColor(parts.getOrElse(1) { "#102A28" }, palette.sidebar)
            modifier.background(Brush.verticalGradient(listOf(c1, c2)))
        }
        else -> modifier.background(palette.bg)
    }

    Box(modifier = baseModifier) {
        if (config.mode == "default") {
            val dotColor = if (palette.isDark) Color(0x0DFFFFFF) else Color(0x0A0B141A)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 34.dp.toPx()
                var y = 0f
                var row = 0
                while (y < size.height) {
                    var x = if (row % 2 == 0) 0f else step / 2f
                    while (x < size.width) {
                        drawCircle(color = dotColor, radius = 1.6.dp.toPx(), center = Offset(x, y))
                        x += step
                    }
                    y += step
                    row++
                }
            }
        }
        if (config.mode != "default" && config.dim > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = config.dim.coerceIn(0f, 0.7f)))
            )
        }
        content()
    }
}

@Composable
fun Base64ImageView(
    base64OrDataUrl: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val bitmap = remember(base64OrDataUrl) { ImageUtils.decodeDataUrlOrBase64(base64OrDataUrl) }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(LocalVaultPalette.current.elevated),
            contentAlignment = Alignment.Center
        ) {
            Text("صورة غير متاحة", color = LocalVaultPalette.current.textMuted, fontSize = 12.sp)
        }
    }
}
