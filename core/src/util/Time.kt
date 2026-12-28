package com.ranjan.somiq.core.util

expect fun currentTimeMillis(): Long

expect fun formatLocalTime(epochMillis: Long): String

expect fun formatLocalShortDate(epochMillis: Long): String

expect fun localDayKey(epochMillis: Long): Long

fun formatLocalDayLabel(
    epochMillis: Long,
    todayLabel: String,
    yesterdayLabel: String,
): String {
    if (epochMillis <= 0L) return ""
    val nowDay = localDayKey(currentTimeMillis())
    val msgDay = localDayKey(epochMillis)
    return when (nowDay - msgDay) {
        0L -> todayLabel
        1L -> yesterdayLabel
        else -> formatLocalShortDate(epochMillis)
    }
}

/**
 * Parses an ISO-8601 timestamp string (e.g. `2026-12-12T03:05:00Z`, `2026-12-12T03:05:00.123Z`,
 * or `2026-12-12T08:35:00+05:30`) into epoch milliseconds, or `0L` if unparseable.
 */
fun parseIsoToEpochMillis(iso: String): Long {
    val trimmed = iso.trim()
    val tIndex = trimmed.indexOf('T')
    if (tIndex <= 0) return 0L

    val datePart = trimmed.substring(0, tIndex)
    val rest = trimmed.substring(tIndex + 1)

    val dateSegments = datePart.split('-')
    if (dateSegments.size != 3) return 0L
    val year = dateSegments[0].toLongOrNull() ?: return 0L
    val month = dateSegments[1].toLongOrNull() ?: return 0L
    val day = dateSegments[2].toLongOrNull() ?: return 0L
    if (month !in 1..12 || day !in 1..31) return 0L

    var tzOffsetSeconds = 0L
    val timePart = when {
        rest.endsWith("Z", ignoreCase = true) -> rest.dropLast(1)
        else -> {
            val plusIdx = rest.lastIndexOf('+')
            val minusIdx = rest.lastIndexOf('-')
            val tzIdx = maxOf(plusIdx, minusIdx)
            if (tzIdx > 0) {
                val sign = if (rest[tzIdx] == '+') 1L else -1L
                val tzStr = rest.substring(tzIdx + 1)
                val tzParts = tzStr.split(':')
                val tzH = tzParts.getOrNull(0)?.toLongOrNull() ?: 0L
                val tzM = tzParts.getOrNull(1)?.toLongOrNull() ?: 0L
                tzOffsetSeconds = sign * (tzH * 3600L + tzM * 60L)
                rest.substring(0, tzIdx)
            } else {
                rest
            }
        }
    }

    val secAndFrac = timePart.split('.')
    val hms = secAndFrac[0].split(':')
    if (hms.size < 2) return 0L
    val hour = hms[0].toLongOrNull() ?: return 0L
    val minute = hms[1].toLongOrNull() ?: return 0L
    val second = hms.getOrNull(2)?.toLongOrNull() ?: 0L
    val millis = secAndFrac.getOrNull(1)?.take(3)?.padEnd(3, '0')?.toLongOrNull() ?: 0L

    val epochDays = daysFromCivil(year, month, day)
    val epochSeconds = epochDays * 86_400L + hour * 3600L + minute * 60L + second - tzOffsetSeconds
    return epochSeconds * 1000L + millis
}

/**
 * Howard Hinnant's civil-from-days inverse: returns days since 1970-01-01.
 */
private fun daysFromCivil(year: Long, month: Long, day: Long): Long {
    val y = if (month <= 2) year - 1 else year
    val era = if (y >= 0) y / 400 else (y - 399) / 400
    val yoe = y - era * 400
    val m = month + if (month > 2) -3 else 9
    val doy = (153 * m + 2) / 5 + day - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era * 146_097 + doe - 719_468
}
