package com.calculator.vault.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calculator.vault.data.PhoneAccountDoc
import com.calculator.vault.ui.components.CountryPhoneInput
import com.calculator.vault.ui.theme.LocalVaultPalette
import kotlinx.coroutines.launch

@Composable
fun ActivationScreen(
    isBusy: Boolean,
    needsUnlockOnly: Boolean = false,
    existingAccountName: String? = null,
    onCheckPhone: suspend (dial: String, local: String) -> Triple<String, String, PhoneAccountDoc?>,
    onActivate: (e164: String, displayName: String, secretCode: String, existing: PhoneAccountDoc?, onError: (String) -> Unit) -> Unit,
    onUnlockExistingKey: (secretCode: String, onError: (String) -> Unit) -> Unit,
    onLock: () -> Unit
) {
    val palette = LocalVaultPalette.current
    val scope = rememberCoroutineScope()

    var dialCode by remember { mutableStateOf("+966") }
    var localPhone by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var secretCode by remember { mutableStateOf("") }
    var checkingPhone by remember { mutableStateOf(false) }
    var resolvedE164 by remember { mutableStateOf<String?>(null) }
    var foundAccount by remember { mutableStateOf<PhoneAccountDoc?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = palette.sidebar,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .padding(20.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(palette.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (needsUnlockOnly) Icons.Filled.Lock else Icons.Filled.Shield,
                        contentDescription = "خزنة مشفرة",
                        tint = palette.accentText,
                        modifier = Modifier.size(30.dp)
                    )
                }

                if (needsUnlockOnly) {
                    Text(
                        text = "فك تشفير مفتاح الحساب",
                        style = MaterialTheme.typography.headlineSmall,
                        color = palette.text,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "مرحباً ${existingAccountName ?: ""}. أدخل رمز الحساب السري لفك تغليف مفتاح التشفير الخاص بك.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSec,
                        textAlign = TextAlign.Center
                    )
                    OutlinedTextField(
                        value = secretCode,
                        onValueChange = { secretCode = it; errorMsg = null },
                        label = { Text("الرمز السري الحسابي") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("unlock_key_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                    if (errorMsg != null) {
                        Text(errorMsg!!, color = palette.danger, fontSize = 13.sp, textAlign = TextAlign.Center)
                    }
                    Button(
                        onClick = { onUnlockExistingKey(secretCode) { errorMsg = it } },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("unlock_key_submit")
                    ) {
                        Text("فتح المحادثات")
                    }
                    TextButton(onClick = onLock, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("العودة للحاسبة", color = palette.textSec)
                    }
                } else {
                    Text(
                        text = "تفعيل حساب المراسلة المشفرة",
                        style = MaterialTheme.typography.headlineSmall,
                        color = palette.text,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "يتم حفظ رقم هاتفك كمُعرّف SHA-256 فقط، ومفاتيح التشفير تُغلف محلياً برمزك السري.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSec,
                        textAlign = TextAlign.Center
                    )

                    CountryPhoneInput(
                        dialCode = dialCode,
                        onDialCodeChange = { dialCode = it; resolvedE164 = null; foundAccount = null; errorMsg = null },
                        phoneNumber = localPhone,
                        onPhoneNumberChange = { localPhone = it; resolvedE164 = null; foundAccount = null; errorMsg = null },
                        testTagPrefix = "activate_phone"
                    )

                    if (resolvedE164 == null) {
                        if (errorMsg != null) {
                            Text(errorMsg!!, color = palette.danger, fontSize = 13.sp, textAlign = TextAlign.Center)
                        }
                        Button(
                            onClick = {
                                errorMsg = null
                                checkingPhone = true
                                scope.launch {
                                    runCatching { onCheckPhone(dialCode, localPhone) }
                                        .onSuccess { (e164, _, doc) ->
                                            resolvedE164 = e164
                                            foundAccount = doc
                                            if (doc != null) displayName = doc.displayName
                                        }
                                        .onFailure { errorMsg = it.message ?: "تعذّر التحقق من الرقم" }
                                    checkingPhone = false
                                }
                            },
                            enabled = !checkingPhone && localPhone.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("activate_check_btn")
                        ) {
                            if (checkingPhone) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.PhoneAndroid, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("متابعة")
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.accentSoft,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (foundAccount != null) {
                                    "تم العثور على حساب «${foundAccount!!.displayName}». أدخل رمزك السري لاستعادة مفاتيح التشفير."
                                } else {
                                    "رقم جديد! اختر اسم العرض ورمز فتح خاص بالخزنة لتوليد مفاتيح E2EE."
                                },
                                color = palette.accentText,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(12.dp)
                            )
                        }

                        if (foundAccount == null) {
                            OutlinedTextField(
                                value = displayName,
                                onValueChange = { displayName = it; errorMsg = null },
                                label = { Text("الاسم الظاهر") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("activate_name_input")
                            )
                        }

                        OutlinedTextField(
                            value = secretCode,
                            onValueChange = { secretCode = it; errorMsg = null },
                            label = {
                                Text(
                                    if (foundAccount != null) "الرمز السري للحساب"
                                    else "رمز فتح مخصص (اختياري أو 3+ أرقام)"
                                )
                            },
                            placeholder = { Text("مثال: 2580+ أو 1337") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("activate_code_input")
                        )

                        if (errorMsg != null) {
                            Text(errorMsg!!, color = palette.danger, fontSize = 13.sp, textAlign = TextAlign.Center)
                        }

                        Button(
                            onClick = {
                                errorMsg = null
                                onActivate(
                                    resolvedE164!!,
                                    displayName.ifBlank { "مستخدم" },
                                    secretCode,
                                    foundAccount
                                ) { errorMsg = it }
                            },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("activate_submit_btn")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Text(if (foundAccount != null) "استعادة الحساب" else "إنشاء وتشفير الحساب")
                            }
                        }

                        TextButton(
                            onClick = { resolvedE164 = null; foundAccount = null; errorMsg = null },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("تغيير الرقم", color = palette.textSec)
                        }
                    }

                    TextButton(onClick = onLock, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("قفل والعودة للحاسبة", color = palette.textMuted)
                    }
                }
            }
        }
    }
}
