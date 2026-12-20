package com.calculator.vault.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calculator.vault.core.PhoneUtils
import com.calculator.vault.data.*
import com.calculator.vault.ui.components.AvatarCircle
import com.calculator.vault.ui.components.TimeFormatters
import com.calculator.vault.ui.components.WallpaperPickerDialog
import com.calculator.vault.ui.theme.IbmPlexMono
import com.calculator.vault.ui.theme.LocalVaultPalette
import com.calculator.vault.viewmodel.VaultUiState

@Composable
fun VaultSettingsScreen(
    state: VaultUiState,
    storageStats: LocalStorageStats,
    onUpdateName: (String) -> Unit,
    onUpdateBio: (String) -> Unit,
    onUpdateAvatar: (android.content.Context, android.net.Uri) -> Unit,
    onUpdatePrivacy: (ProfilePrivacySettings) -> Unit,
    onUpdateUiSettings: (AppUiSettings) -> Unit,
    onUpdateCalcBehavior: (triggerMode: String, autoLockMinutes: Int) -> Unit,
    onChangeSecretCode: (oldCode: String, newCode: String, onDone: (Boolean, String) -> Unit) -> Unit,
    onSetGlobalWallpaper: (ChatWallpaperConfig) -> Unit,
    onRevokeSession: (String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onClearHistory: () -> Unit,
    onClearContacts: () -> Unit,
    onSwitchNumber: () -> Unit,
    onLockVault: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalVaultPalette.current
    val context = LocalContext.current
    var section by remember { mutableStateOf("menu") } // menu | profile | privacy | passcode | devices | chats | storage | about
    var showWallpaper by remember { mutableStateOf(false) }

    BackHandler {
        if (section != "menu") section = "menu" else onBack()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        containerColor = palette.sidebar,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(color = palette.header) {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { if (section != "menu") section = "menu" else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = palette.text)
                    }
                    Text(
                        text = when (section) {
                            "profile" -> "الملف الشخصي"
                            "privacy" -> "الخصوصية"
                            "passcode" -> "الرمز السري والقفل"
                            "devices" -> "الأجهزة المرتبطة"
                            "chats" -> "المظهر والدردشات"
                            "storage" -> "التخزين والبيانات"
                            "about" -> "حول التطبيق"
                            else -> "الإعدادات"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.text
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (section) {
                "menu" -> {
                    state.account?.let { acc ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = palette.panel,
                            modifier = Modifier.fillMaxWidth().clickable { section = "profile" }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AvatarCircle(name = acc.displayName, avatarDataUrl = acc.avatarDataUrl, size = 56.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(acc.displayName, color = palette.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    Text(
                                        state.identity?.phoneNumber?.let { PhoneUtils.formatPhoneDisplay(it) } ?: "",
                                        color = palette.textSec,
                                        fontSize = 13.sp
                                    )
                                    if (acc.bio.isNotBlank()) Text(acc.bio, color = palette.textMuted, fontSize = 12.sp)
                                }
                                Icon(Icons.Filled.Edit, contentDescription = "تعديل", tint = palette.accentText)
                            }
                        }
                    }

                    SettingsMenuItem(Icons.Filled.Lock, "الرمز السري والقفل", "تغيير رمز الآلة الحاسبة والقفل التلقائي") { section = "passcode" }
                    SettingsMenuItem(Icons.Filled.PrivacyTip, "الخصوصية", "آخر ظهور، الصورة، إيصالات القراءة، الحماية") { section = "privacy" }
                    SettingsMenuItem(Icons.Filled.Palette, "المظهر والدردشات", "الوضع الداكن/الفاتح، الخط، الخلفية") { section = "chats" }
                    SettingsMenuItem(Icons.Filled.Devices, "الأجهزة المرتبطة", "${state.deviceSessions.size} جلسة مسجلة") { section = "devices" }
                    SettingsMenuItem(Icons.Filled.Storage, "التخزين والبيانات", "السجل المحلي وجهات الاتصال") { section = "storage" }
                    SettingsMenuItem(Icons.Filled.Info, "حول التطبيق", "التشفير والبصمة الرقمية") { section = "about" }

                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onLockVault,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_lock_btn")
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = palette.accentText)
                        Spacer(Modifier.width(8.dp))
                        Text("قفل والعودة للحاسبة", color = palette.accentText)
                    }
                    TextButton(
                        onClick = onSwitchNumber,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text("تبديل رقم الهاتف", color = palette.danger)
                    }
                }

                "profile" -> {
                    val acc = state.account ?: return@Column
                    var name by remember(acc.displayName) { mutableStateOf(acc.displayName) }
                    var bio by remember(acc.bio) { mutableStateOf(acc.bio) }
                    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                        if (uri != null) onUpdateAvatar(context, uri)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        AvatarCircle(name = acc.displayName, avatarDataUrl = acc.avatarDataUrl, size = 86.dp)
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                            Text("تغيير الصورة الشخصية", color = palette.accentText)
                        }
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("الاسم الظاهر") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("النبذة") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = { onUpdateName(name); onUpdateBio(bio) },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text("حفظ التعديلات") }
                }

                "passcode" -> {
                    var oldCode by remember { mutableStateOf("") }
                    var newCode by remember { mutableStateOf("") }
                    var statusText by remember { mutableStateOf<String?>(null) }
                    var isError by remember { mutableStateOf(false) }

                    var triggerMode by remember(state.calcPrefs.triggerMode) { mutableStateOf(state.calcPrefs.triggerMode) }
                    var autoLock by remember(state.calcPrefs.autoLockMinutes) { mutableStateOf(state.calcPrefs.autoLockMinutes) }

                    Text("طريقة فتح الخزنة", color = palette.accentText, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = triggerMode == "equals", onClick = { triggerMode = "equals" }, label = { Text("ضغطة واحدة (=)") }, modifier = Modifier.heightIn(min = 48.dp))
                        FilterChip(selected = triggerMode == "double_equals", onClick = { triggerMode = "double_equals" }, label = { Text("ضغطتان (==)") }, modifier = Modifier.heightIn(min = 48.dp))
                    }

                    Text("القفل التلقائي عند الخمول (دقائق)", color = palette.accentText, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 5, 15, 0).forEach { m ->
                            FilterChip(
                                selected = autoLock == m,
                                onClick = { autoLock = m },
                                label = { Text(if (m == 0) "أبداً" else "$m د") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    Button(
                        onClick = { onUpdateCalcBehavior(triggerMode, autoLock) },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text("حفظ إعدادات القفل") }

                    HorizontalDivider(color = palette.border)
                    Text("تغيير الرمز السري الحسابي", color = palette.accentText, fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = oldCode, onValueChange = { oldCode = it }, label = { Text("الرمز الحالي") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = newCode, onValueChange = { newCode = it }, label = { Text("الرمز الجديد (3+ أرقام أو عمليات)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    statusText?.let { Text(it, color = if (isError) palette.danger else palette.accentText, fontSize = 13.sp) }
                    Button(
                        onClick = {
                            onChangeSecretCode(oldCode, newCode) { ok, msg ->
                                isError = !ok
                                statusText = msg
                                if (ok) { oldCode = ""; newCode = "" }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text("تحديث الرمز وإعادة التغليف") }
                }

                "privacy" -> {
                    val ui = state.uiSettings
                    val acc = state.account
                    SettingsToggleRow("القفل فور إخفاء التطبيق", ui.lockOnHide) {
                        onUpdateUiSettings(ui.copy(lockOnHide = it))
                    }
                    SettingsToggleRow("إرسال إيصالات القراءة", ui.sendReadReceipts) {
                        onUpdateUiSettings(ui.copy(sendReadReceipts = it))
                    }
                    SettingsToggleRow("إظهار زر فحص النص المشفر", ui.showCipherInspectButton) {
                        onUpdateUiSettings(ui.copy(showCipherInspectButton = it))
                    }
                    if (acc != null) {
                        HorizontalDivider(color = palette.border)
                        Text("من يرى آخر ظهور", color = palette.accentText, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("everyone" to "الجميع", "contacts" to "جهاتي", "nobody" to "لا أحد").forEach { (id, lbl) ->
                                FilterChip(
                                    selected = acc.privacySettings.lastSeen == id,
                                    onClick = { onUpdatePrivacy(acc.privacySettings.copy(lastSeen = id)) },
                                    label = { Text(lbl) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }

                "chats" -> {
                    val ui = state.uiSettings
                    Text("السمة", color = palette.accentText, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = ui.theme == "dark", onClick = { onUpdateUiSettings(ui.copy(theme = "dark")) }, label = { Text("داكن") }, modifier = Modifier.heightIn(min = 48.dp))
                        FilterChip(selected = ui.theme == "light", onClick = { onUpdateUiSettings(ui.copy(theme = "light")) }, label = { Text("فاتح") }, modifier = Modifier.heightIn(min = 48.dp))
                    }
                    Text("حجم الخط في المحادثات", color = palette.accentText, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = ui.fontSize == "sm", onClick = { onUpdateUiSettings(ui.copy(fontSize = "sm")) }, label = { Text("صغير") }, modifier = Modifier.heightIn(min = 48.dp))
                        FilterChip(selected = ui.fontSize == "md", onClick = { onUpdateUiSettings(ui.copy(fontSize = "md")) }, label = { Text("متوسط") }, modifier = Modifier.heightIn(min = 48.dp))
                        FilterChip(selected = ui.fontSize == "lg", onClick = { onUpdateUiSettings(ui.copy(fontSize = "lg")) }, label = { Text("كبير") }, modifier = Modifier.heightIn(min = 48.dp))
                    }
                    SettingsMenuItem(Icons.Filled.Wallpaper, "خلفية الدردشات الافتراضية", "اختيار لون أو تدرج لوني") { showWallpaper = true }
                }

                "devices" -> {
                    state.deviceSessions.forEach { s ->
                        val isCurrent = s.id == state.currentSessionId
                        Surface(shape = RoundedCornerShape(12.dp), color = palette.panel, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(s.deviceLabel + if (isCurrent) " (هذا الجهاز)" else "", color = palette.text, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        (if (s.revoked) "ملغاة · " else "نشطة · ") + TimeFormatters.formatChatListTime(s.lastSeenAtMs),
                                        color = if (s.revoked) palette.danger else palette.textSec,
                                        fontSize = 12.sp
                                    )
                                }
                                if (!isCurrent) {
                                    Row {
                                        if (!s.revoked) {
                                            TextButton(onClick = { onRevokeSession(s.id) }) { Text("إلغاء", color = palette.danger) }
                                        }
                                        IconButton(onClick = { onDeleteSession(s.id) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = palette.danger)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                "storage" -> {
                    Text("جهات الاتصال المحفوظة محلياً: ${storageStats.savedContactsCount}", color = palette.text)
                    Text("سجل عمليات الحاسبة: ${storageStats.calcHistoryCount}", color = palette.text)
                    Text("معاينات آخر الرسائل المخزنة: ${storageStats.cachedPreviewsCount}", color = palette.text)
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onClearHistory, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text("مسح سجل الآلة الحاسبة", color = palette.danger)
                    }
                    OutlinedButton(onClick = onClearContacts, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text("مسح جهات الاتصال المحلية", color = palette.danger)
                    }
                }

                "about" -> {
                    Text("آلة حاسبة — خزنة محادثات مشفّرة", color = palette.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        "التطبيق مبني أصلياً لنظام أندرويد (Kotlin + Jetpack Compose) ويحافظ على توافق كامل مع خوارزميات التشفير: ECDH P-256، HKDF-SHA256، PBKDF2-HMAC-SHA256 (210,000 دورة)، وAES-GCM-256.",
                        color = palette.textSec,
                        fontSize = 13.sp
                    )
                    state.account?.keyFingerprint?.let { fp ->
                        Spacer(Modifier.height(8.dp))
                        Text("بصمة مفتاحك العام:", color = palette.accentText, fontWeight = FontWeight.SemiBold)
                        Surface(shape = RoundedCornerShape(10.dp), color = palette.panel) {
                            Text(fp, color = palette.text, fontFamily = IbmPlexMono, fontSize = 15.sp, modifier = Modifier.padding(12.dp))
                        }
                    }
                }
            }
        }
    }

    if (showWallpaper) {
        WallpaperPickerDialog(
            current = state.globalWallpaper,
            allowScopeChoice = false,
            onDismiss = { showWallpaper = false },
            onApply = { cfg, _ -> onSetGlobalWallpaper(cfg) }
        )
    }
}

@Composable
private fun SettingsMenuItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val palette = LocalVaultPalette.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.panel,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = palette.accentText, modifier = Modifier.size(24.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = palette.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(subtitle, color = palette.textSec, fontSize = 12.sp)
            }
            Icon(Icons.Filled.ChevronLeft, contentDescription = null, tint = palette.textMuted)
        }
    }
}

@Composable
private fun SettingsToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val palette = LocalVaultPalette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, color = palette.text, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = palette.accent)
        )
    }
}
