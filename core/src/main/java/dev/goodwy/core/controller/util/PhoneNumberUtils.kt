package dev.goodwy.core.controller.util

import android.content.Context
import android.telephony.TelephonyManager
import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil
import java.util.Locale

fun resolveFormatRegion(context: Context): String {
    val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    val candidates = buildList {
        add(tm?.simCountryIso)
        add(tm?.networkCountryIso)
        add(Locale.getDefault().country)
    }
    return candidates
        .firstOrNull { !it.isNullOrBlank() && it.length == 2 && it.all(Char::isLetter) }
        ?.uppercase()
        ?: "US"
}

private val phoneUtil = PhoneNumberUtil.getInstance()

fun formatPhoneNumber(
    raw: String,
    region: String
): String {
    if (raw.isBlank()) return raw
    if (raw.any { it == '*' || it == '#' }) return raw
    if (raw.none { it.isDigit() }) return raw

    return try {
        val parsed = phoneUtil.parseAndKeepRawInput(raw, region)
        if (!phoneUtil.isValidNumber(parsed)) return raw
        phoneUtil.formatInOriginalFormat(parsed, region)
    } catch (_: NumberParseException) {
        raw
    }
}

fun formatPhoneNumberRaw(raw: String, region: String): String {
    if (raw.isEmpty()) return raw
    if (raw.any { it == '*' || it == '#' }) return raw
    return try {
        val f = phoneUtil.getAsYouTypeFormatter(region)
        var out = ""
        for (ch in raw) out = f.inputDigit(ch)
        out
    } catch (_: Exception) { raw }
}