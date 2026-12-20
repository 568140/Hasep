package com.calculator.vault.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calculator.vault.core.E2eeCrypto
import com.calculator.vault.core.EvalResult
import com.calculator.vault.core.MathEval
import com.calculator.vault.data.MathEntry
import com.calculator.vault.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun CalculatorScreen(
    history: List<MathEntry>,
    triggerMode: String,
    isVerifying: Boolean,
    onAddHistory: (String, String) -> Unit,
    onClearHistory: () -> Unit,
    onAttemptUnlock: (rawExpr: String, onResult: (Boolean) -> Unit) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var expr by remember { mutableStateOf("") }
    var displayResult by remember { mutableStateOf("0") }
    var lastError by remember { mutableStateOf<String?>(null) }
    var showHistory by remember { mutableStateOf(false) }
    var lastEqualAtMs by remember { mutableStateOf(0L) }
    var lastEqualCandidate by remember { mutableStateOf("") }

    BackHandler(enabled = showHistory) {
        showHistory = false
    }

    val livePreview by remember(expr) {
        derivedStateOf {
            if (expr.isBlank() || expr.all { it.isDigit() || it == '.' }) ""
            else when (val res = MathEval.evaluateBasicExpression(expr)) {
                is EvalResult.Ok -> "= ${res.value}"
                is EvalResult.Error -> ""
            }
        }
    }

    fun appendToken(tok: String) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        lastError = null
        val ops = setOf("+", "-", "*", "/", "%")
        if (tok in ops) {
            if (expr.isEmpty()) {
                if (tok == "-") expr = "-"
                else if (displayResult != "0" && displayResult != "خطأ") expr = displayResult + tok
                return
            }
            val lastChar = expr.last().toString()
            if (lastChar in ops && tok != "-") {
                expr = expr.dropLast(1) + tok
                return
            }
        }
        if (tok == ".") {
            val currentSegment = expr.takeLastWhile { it.isDigit() || it == '.' }
            if (currentSegment.contains('.')) return
            if (currentSegment.isEmpty()) {
                expr += "0."
                return
            }
        }
        if (expr.length < 40) expr += tok
    }

    fun handleEquals() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val rawCandidate = expr.ifBlank { displayResult }
        val normalizedCandidate = E2eeCrypto.normalizeSecretExpression(rawCandidate)
        val now = System.currentTimeMillis()
        val shouldTryUnlock = if (triggerMode == "double_equals") {
            val isSecondTap = now - lastEqualAtMs <= 2500L && lastEqualCandidate == normalizedCandidate
            lastEqualAtMs = now
            lastEqualCandidate = normalizedCandidate
            isSecondTap
        } else {
            true
        }

        val evalExpr = expr.ifBlank { return }
        val calcEval = MathEval.evaluateBasicExpression(evalExpr)
        val displayExpr = E2eeCrypto.formatExpressionDisplay(evalExpr)

        if (shouldTryUnlock && normalizedCandidate.isNotEmpty()) {
            onAttemptUnlock(normalizedCandidate) { unlocked ->
                if (!unlocked) {
                    when (calcEval) {
                        is EvalResult.Ok -> {
                            onAddHistory(displayExpr, calcEval.value)
                            displayResult = calcEval.value
                            expr = ""
                            lastError = null
                        }
                        is EvalResult.Error -> {
                            lastError = calcEval.message
                            displayResult = "خطأ"
                        }
                    }
                } else {
                    expr = ""
                    lastError = null
                }
            }
        } else {
            when (calcEval) {
                is EvalResult.Ok -> {
                    onAddHistory(displayExpr, calcEval.value)
                    displayResult = calcEval.value
                    expr = ""
                    lastError = null
                }
                is EvalResult.Error -> {
                    lastError = calcEval.message
                    displayResult = "خطأ"
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CalcOuterBg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 520.dp)
                    .align(Alignment.Center)
                    .background(CalcSurfaceBg)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "آلة حاسبة",
                        color = CalcMuted,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    IconButton(
                        onClick = { showHistory = !showHistory },
                        modifier = Modifier.testTag("calc_history_button")
                    ) {
                        Icon(
                            imageVector = if (showHistory) Icons.Filled.Close else Icons.Filled.History,
                            contentDescription = "سجل الحسابات",
                            tint = CalcInkSecondary
                        )
                    }
                }

                // Display area
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 8.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.Bottom,
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = if (expr.isNotEmpty()) E2eeCrypto.formatExpressionDisplay(expr) else " ",
                        color = CalcMuted,
                        fontFamily = IbmPlexMono,
                        fontSize = 24.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth().testTag("calc_expression_text")
                    )
                    Spacer(Modifier.height(6.dp))
                    val mainText = when {
                        lastError != null -> lastError!!
                        expr.isNotEmpty() -> E2eeCrypto.formatExpressionDisplay(expr)
                        else -> displayResult
                    }
                    val fontSize = when {
                        mainText.length > 16 -> 30.sp
                        mainText.length > 11 -> 38.sp
                        else -> 52.sp
                    }
                    Text(
                        text = mainText,
                        color = if (lastError != null) Color(0xFFF3A161) else CalcInk,
                        fontFamily = IbmPlexMono,
                        fontWeight = FontWeight.Medium,
                        fontSize = fontSize,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth().testTag("calc_display_result")
                    )
                    if (livePreview.isNotEmpty() && lastError == null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = livePreview,
                            color = CalcMuted.copy(alpha = 0.85f),
                            fontFamily = IbmPlexMono,
                            fontSize = 18.sp,
                            textAlign = TextAlign.End
                        )
                    }
                    if (isVerifying) {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            modifier = Modifier.width(120.dp).height(2.dp),
                            color = CalcAccent,
                            trackColor = CalcElevatedBg
                        )
                    }
                }

                // Keypad
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CalcRow {
                        CalcKey("AC", CalcUtilKey, CalcInkSecondary, Modifier.weight(1f).testTag("calc_key_ac")) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            expr = ""
                            displayResult = "0"
                            lastError = null
                        }
                        CalcIconKey(
                            icon = Icons.AutoMirrored.Filled.Backspace,
                            contentDescription = "حذف رقم",
                            bg = CalcUtilKey,
                            tint = CalcInkSecondary,
                            modifier = Modifier.weight(1f).testTag("calc_key_back")
                        ) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (expr.isNotEmpty()) expr = expr.dropLast(1)
                            lastError = null
                        }
                        CalcKey("%", CalcUtilKey, CalcInkSecondary, Modifier.weight(1f).testTag("calc_key_percent")) {
                            appendToken("%")
                        }
                        CalcKey("÷", CalcOpKey, CalcOpText, Modifier.weight(1f).testTag("calc_key_div"), isOp = true) {
                            appendToken("/")
                        }
                    }
                    CalcRow {
                        CalcKey("7", CalcDigitKey, CalcInk, Modifier.weight(1f).testTag("calc_key_7")) { appendToken("7") }
                        CalcKey("8", CalcDigitKey, CalcInk, Modifier.weight(1f).testTag("calc_key_8")) { appendToken("8") }
                        CalcKey("9", CalcDigitKey, CalcInk, Modifier.weight(1f).testTag("calc_key_9")) { appendToken("9") }
                        CalcKey("×", CalcOpKey, CalcOpText, Modifier.weight(1f).testTag("calc_key_mul"), isOp = true) {
                            appendToken("*")
                        }
                    }
                    CalcRow {
                        CalcKey("4", CalcDigitKey, CalcInk, Modifier.weight(1f).testTag("calc_key_4")) { appendToken("4") }
                        CalcKey("5", CalcDigitKey, CalcInk, Modifier.weight(1f).testTag("calc_key_5")) { appendToken("5") }
                        CalcKey("6", CalcDigitKey, CalcInk, Modifier.weight(1f).testTag("calc_key_6")) { appendToken("6") }
                        CalcKey("−", CalcOpKey, CalcOpText, Modifier.weight(1f).testTag("calc_key_sub"), isOp = true) {
                            appendToken("-")
                        }
                    }
                    CalcRow {
                        CalcKey("1", CalcDigitKey, CalcInk, Modifier.weight(1f).testTag("calc_key_1")) { appendToken("1") }
                        CalcKey("2", CalcDigitKey, CalcInk, Modifier.weight(1f).testTag("calc_key_2")) { appendToken("2") }
                        CalcKey("3", CalcDigitKey, CalcInk, Modifier.weight(1f).testTag("calc_key_3")) { appendToken("3") }
                        CalcKey("+", CalcOpKey, CalcOpText, Modifier.weight(1f).testTag("calc_key_add"), isOp = true) {
                            appendToken("+")
                        }
                    }
                    CalcRow {
                        CalcKey("±", CalcDigitKey, CalcInkSecondary, Modifier.weight(1f).testTag("calc_key_sign")) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (expr.isNotEmpty()) expr = MathEval.toggleLastNumberSign(expr)
                            else if (displayResult != "0" && displayResult != "خطأ") {
                                displayResult = MathEval.toggleLastNumberSign(displayResult)
                            }
                        }
                        CalcKey("0", CalcDigitKey, CalcInk, Modifier.weight(1f).testTag("calc_key_0")) { appendToken("0") }
                        CalcKey(".", CalcDigitKey, CalcInk, Modifier.weight(1f).testTag("calc_key_dot")) { appendToken(".") }
                        CalcKey("=", CalcAccent, Color.White, Modifier.weight(1f).testTag("calc_key_eq"), isOp = true) {
                            handleEquals()
                        }
                    }
                }
            }
        }

        // History Overlay Panel
        if (showHistory) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable { showHistory = false }
            ) {
                Surface(
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    color = CalcElevatedBg,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                        .fillMaxHeight(0.58f)
                        .clickable(enabled = false) {}
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("سجل الحسابات", color = CalcInk, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Row {
                                if (history.isNotEmpty()) {
                                    IconButton(onClick = onClearHistory) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "مسح السجل", tint = CalcMuted)
                                    }
                                }
                                IconButton(onClick = { showHistory = false }) {
                                    Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = CalcInkSecondary)
                                }
                            }
                        }
                        HorizontalDivider(color = CalcHairline)
                        Spacer(Modifier.height(8.dp))
                        if (history.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("لا توجد عمليات حسابية بعد", color = CalcMuted)
                            }
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(history, key = { it.id }) { item ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(CalcDigitKey)
                                            .clickable {
                                                expr = item.result
                                                showHistory = false
                                            }
                                            .padding(12.dp),
                                        horizontalAlignment = Alignment.End
                                    ) {
                                        Text(item.expression, color = CalcMuted, fontFamily = IbmPlexMono, fontSize = 14.sp)
                                        Text("= ${item.result}", color = CalcInk, fontFamily = IbmPlexMono, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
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

@Composable
private fun CalcRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
private fun CalcKey(
    label: String,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier,
    isOp: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = bg,
        modifier = modifier
            .heightIn(min = 66.dp)
            .aspectRatio(1.08f, matchHeightConstraintsFirst = false)
            .border(1.dp, CalcHairline, CircleShape)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = fg,
                fontFamily = IbmPlexMono,
                fontWeight = if (isOp) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = if (label.length > 1) 18.sp else 26.sp
            )
        }
    }
}

@Composable
private fun CalcIconKey(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    bg: Color,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = bg,
        modifier = modifier
            .heightIn(min = 66.dp)
            .aspectRatio(1.08f, matchHeightConstraintsFirst = false)
            .border(1.dp, CalcHairline, CircleShape)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(24.dp))
        }
    }
}
