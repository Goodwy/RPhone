package dev.goodwy.rphone.controller.util

import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils
import dev.goodwy.rphone.modal.data.ContactPhoneDetail

fun normalizePhoneNumber(number: String): String {
    return PhoneNumberUtils.normalizeNumber(number)
}

fun areNumbersEqual(num1: String?, num2: String?): Boolean {
    if (num1 == null || num2 == null) return false
    return PhoneNumberUtils.compare(num1, num2)
}

fun deduplicateNumbers(numbers: List<String>): List<String> {
    val unique = mutableListOf<String>()
    numbers.forEach { number ->
        val existingIndex = unique.indexOfFirst { areNumbersEqual(it, number) }
        if (existingIndex == -1) {
            unique.add(number)
        } else {
            val existing = unique[existingIndex]
            if (number.contains("+") && !existing.contains("+")) {
                unique[existingIndex] = number
            } else if (number.length > existing.length && (number.contains("+") == existing.contains("+"))) {
                unique[existingIndex] = number
            }
        }
    }
    return unique
}

fun deduplicatePhoneDetails(details: List<ContactPhoneDetail>): List<ContactPhoneDetail> {
    val result = mutableListOf<ContactPhoneDetail>()
    details.forEach { detail ->
        val existingIndex = result.indexOfFirst { areNumbersEqual(it.number, detail.number) }
        if (existingIndex == -1) {
            result.add(detail)
        } else {
            val existing = result[existingIndex]
            val betterNumber = when {
                detail.number.contains("+") && !existing.number.contains("+") -> detail.number
                detail.number.length > existing.number.length &&
                        (detail.number.contains("+") == existing.number.contains("+")) -> detail.number
                else -> existing.number
            }
            result[existingIndex] = existing.copy(
                number = betterNumber,
                isPrimary = existing.isPrimary || detail.isPrimary,
                type = if (existing.type == ContactsContract.CommonDataKinds.Phone.TYPE_OTHER) detail.type else existing.type,
                label = existing.label ?: detail.label
            )
        }
    }
    return result
}

/** Strips everything except digits and a leading '+'. */
fun normalizeNumberDigits(number: String): String =
    number.filter { it.isDigit() || it == '+' }

private const val MIN_TRUSTED_SUFFIX_MATCH_LEN = 7

fun numbersLikelyMatch(a: String, b: String): Boolean {
    if (a.isBlank() || b.isBlank()) return false
    if (a == b) return true
    try {
        if (PhoneNumberUtils.compare(a, b)) return true
    } catch (_: Exception) {}
    val da = normalizeNumberDigits(a).filter { it.isDigit() }
    val db = normalizeNumberDigits(b).filter { it.isDigit() }
    if (da.isEmpty() || db.isEmpty()) return false
    if (da == db) return true
    val shorterLen = minOf(da.length, db.length)
    if (shorterLen < MIN_TRUSTED_SUFFIX_MATCH_LEN) return false
    if (da.endsWith(db) || db.endsWith(da)) return true
    val matchLen = minOf(shorterLen, 10)
    for (len in matchLen downTo MIN_TRUSTED_SUFFIX_MATCH_LEN) {
        if (da.takeLast(len) == db.takeLast(len)) return true
    }
    return false
}

fun String.isPhoneNumber(): Boolean {
    return this.matches("^[0-9+\\-\\)\\( *#]+\$".toRegex())
}

fun String.trimToComparableNumber(): String {
    if (!this.isPhoneNumber()) {
        return this
    }
    val normalizedNumber = normalizePhoneNumber(this)
    val startIndex = 0.coerceAtLeast(normalizedNumber.length - 9)
    return normalizedNumber.substring(startIndex)
}