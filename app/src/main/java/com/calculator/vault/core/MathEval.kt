package com.calculator.vault.core

import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.abs

sealed class EvalResult {
    data class Ok(val value: String) : EvalResult()
    data class Error(val message: String) : EvalResult()
}

private sealed class Token {
    data class Num(val value: Double) : Token()
    data class Op(val symbol: Char) : Token()
}

object MathEval {
    private val validPattern = Regex("^[0-9+\\-*/.%]+$")
    private val trailingOps = Regex("[+\\-*/]+$")
    private val signMatch = Regex("^(.*?)(\\(?-?[0-9.]+%?)$")

    fun evaluateBasicExpression(rawExpr: String): EvalResult {
        val cleaned = rawExpr.trim()
            .replace('÷', '/')
            .replace('×', '*')
            .replace('−', '-')
            .replace(Regex("\\s+"), "")

        if (cleaned.isEmpty()) return EvalResult.Ok("0")

        val sanitized = cleaned.replace(trailingOps, "")
        if (sanitized.isEmpty()) return EvalResult.Ok("0")

        if (!validPattern.matches(sanitized)) return EvalResult.Error("خطأ")

        val tokens = mutableListOf<Token>()
        var i = 0
        while (i < sanitized.length) {
            val ch = sanitized[i]
            if (ch == '+' || ch == '-' || ch == '*' || ch == '/') {
                val prev = tokens.lastOrNull()
                if (ch == '-' && (prev == null || prev is Token.Op)) {
                    val sb = StringBuilder("-")
                    i++
                    while (i < sanitized.length && (sanitized[i].isDigit() || sanitized[i] == '.')) {
                        sb.append(sanitized[i])
                        i++
                    }
                    val numStr = sb.toString()
                    if (numStr == "-" || numStr == "-.") return EvalResult.Error("خطأ")
                    var parsed = numStr.toDoubleOrNull() ?: return EvalResult.Error("خطأ")
                    if (i < sanitized.length && sanitized[i] == '%') {
                        parsed /= 100.0
                        i++
                    }
                    if (!parsed.isFinite()) return EvalResult.Error("خطأ")
                    tokens.add(Token.Num(parsed))
                    continue
                }
                tokens.add(Token.Op(ch))
                i++
                continue
            }

            if (ch.isDigit() || ch == '.') {
                val sb = StringBuilder()
                var dotCount = 0
                while (i < sanitized.length && (sanitized[i].isDigit() || sanitized[i] == '.')) {
                    if (sanitized[i] == '.') dotCount++
                    if (dotCount > 1) return EvalResult.Error("خطأ")
                    sb.append(sanitized[i])
                    i++
                }
                var parsed = sb.toString().toDoubleOrNull() ?: return EvalResult.Error("خطأ")
                if (!parsed.isFinite()) return EvalResult.Error("خطأ")
                if (i < sanitized.length && sanitized[i] == '%') {
                    parsed /= 100.0
                    i++
                }
                tokens.add(Token.Num(parsed))
                continue
            }

            return EvalResult.Error("خطأ")
        }

        if (tokens.isEmpty()) return EvalResult.Ok("0")

        // First pass: * and /
        val additive = mutableListOf<Token>()
        var idx = 0
        while (idx < tokens.size) {
            val token = tokens[idx]
            if (token is Token.Op && (token.symbol == '*' || token.symbol == '/')) {
                val left = additive.removeLastOrNull() as? Token.Num ?: return EvalResult.Error("خطأ")
                val right = tokens.getOrNull(idx + 1) as? Token.Num ?: return EvalResult.Error("خطأ")
                if (token.symbol == '/' && right.value == 0.0) {
                    return EvalResult.Error("لا يمكن القسمة على 0")
                }
                val combined = if (token.symbol == '*') left.value * right.value else left.value / right.value
                if (!combined.isFinite()) return EvalResult.Error("خطأ")
                additive.add(Token.Num(combined))
                idx += 2
            } else {
                additive.add(token)
                idx += 1
            }
        }

        // Second pass: + and -
        var acc = (additive.firstOrNull() as? Token.Num)?.value ?: return EvalResult.Error("خطأ")
        var j = 1
        while (j < additive.size) {
            val op = additive[j] as? Token.Op ?: return EvalResult.Error("خطأ")
            val rhs = additive.getOrNull(j + 1) as? Token.Num ?: return EvalResult.Error("خطأ")
            acc = if (op.symbol == '+') acc + rhs.value else acc - rhs.value
            j += 2
        }

        if (!acc.isFinite()) return EvalResult.Error("خطأ")
        return EvalResult.Ok(formatCalcNumber(acc))
    }

    fun formatCalcNumber(value: Double): String {
        if (value == 0.0) return "0"
        val magnitude = abs(value)
        if (magnitude >= 1e12 || (magnitude > 0.0 && magnitude < 1e-8)) {
            return String.format(java.util.Locale.US, "%.6e", value)
                .replace(Regex("\\.?0+e"), "e")
        }
        val rounded = BigDecimal.valueOf(value)
            .round(MathContext(12))
            .stripTrailingZeros()
        return rounded.toPlainString()
    }

    fun toggleLastNumberSign(expr: String): String {
        if (expr.isEmpty() || expr == "0") return expr
        val match = signMatch.matchEntire(expr) ?: return expr
        val prefix = match.groupValues[1]
        val last = match.groupValues[2]
        return if (last.startsWith("-")) prefix + last.drop(1) else "$prefix-$last"
    }
}
