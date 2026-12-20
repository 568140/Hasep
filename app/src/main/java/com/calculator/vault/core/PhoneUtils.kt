package com.calculator.vault.core

import java.nio.charset.StandardCharsets
import java.security.MessageDigest

data class CountryCodeOption(
    val code: String,
    val dial: String,
    val label: String
)

object PhoneUtils {
    val COUNTRY_CODES = listOf(
        CountryCodeOption("SA", "+966", "السعودية (+966)"),
        CountryCodeOption("EG", "+20", "مصر (+20)"),
        CountryCodeOption("AE", "+971", "الإمارات (+971)"),
        CountryCodeOption("JO", "+962", "الأردن (+962)"),
        CountryCodeOption("KW", "+965", "الكويت (+965)"),
        CountryCodeOption("QA", "+974", "قطر (+974)"),
        CountryCodeOption("BH", "+973", "البحرين (+973)"),
        CountryCodeOption("OM", "+968", "عُمان (+968)"),
        CountryCodeOption("IQ", "+964", "العراق (+964)"),
        CountryCodeOption("YE", "+967", "اليمن (+967)"),
        CountryCodeOption("SY", "+963", "سوريا (+963)"),
        CountryCodeOption("LB", "+961", "لبنان (+961)"),
        CountryCodeOption("PS", "+970", "فلسطين (+970)"),
        CountryCodeOption("MA", "+212", "المغرب (+212)"),
        CountryCodeOption("DZ", "+213", "الجزائر (+213)"),
        CountryCodeOption("TN", "+216", "تونس (+216)"),
        CountryCodeOption("LY", "+218", "ليبيا (+218)"),
        CountryCodeOption("SD", "+249", "السودان (+249)"),
        CountryCodeOption("TR", "+90", "تركيا (+90)"),
        CountryCodeOption("GB", "+44", "بريطانيا (+44)"),
        CountryCodeOption("US", "+1", "أمريكا/كندا (+1)")
    )

    private val ARABIC_DIGITS = mapOf(
        '٠' to '0', '١' to '1', '٢' to '2', '٣' to '3', '٤' to '4',
        '٥' to '5', '٦' to '6', '٧' to '7', '٨' to '8', '٩' to '9',
        '۰' to '0', '۱' to '1', '۲' to '2', '۳' to '3', '۴' to '4',
        '۵' to '5', '۶' to '6', '۷' to '7', '۸' to '8', '۹' to '9'
    )

    private val e164Regex = Regex("^\\+[1-9][0-9]{6,14}$")

    fun toAsciiDigits(raw: String): String = buildString {
        raw.forEach { append(ARABIC_DIGITS[it] ?: it) }
    }

    fun normalizePhoneE164(dialCode: String, localInput: String): String? {
        val cleanedLocal = toAsciiDigits(localInput).replace(Regex("[^\\d+]"), "")
        if (cleanedLocal.isEmpty()) return null

        val full = when {
            cleanedLocal.startsWith("+") -> cleanedLocal
            cleanedLocal.startsWith("00") -> "+" + cleanedLocal.drop(2)
            else -> {
                val cleanDial = "+" + toAsciiDigits(dialCode).replace(Regex("\\D"), "")
                val strippedLocal = cleanedLocal.trimStart('0')
                if (strippedLocal.isEmpty()) return null
                cleanDial + strippedLocal
            }
        }
        return if (e164Regex.matches(full)) full else null
    }

    fun formatPhoneDisplay(e164: String): String {
        val match = COUNTRY_CODES.find { e164.startsWith(it.dial) } ?: return e164
        val rest = e164.removePrefix(match.dial)
        val grouped = rest.chunked(3).joinToString(" ")
        return "${match.dial} $grouped"
    }

    fun hashPhoneNumber(e164Phone: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("cv_phone_v1:$e164Phone".toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
