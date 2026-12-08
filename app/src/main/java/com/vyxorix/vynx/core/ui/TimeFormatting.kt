/*
 * Vynx — Private Workspace for Android
 * Copyright (C) 2026 Vyxorix (https://github.com/Vyxorix)
 *
 * This program is free software: you can redistribute it
 * and/or modify it under the terms of the GNU General
 * Public License as published by the Free Software
 * Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * https://github.com/Vyxorix/Vynx
 */

package com.vyxorix.vynx.core.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SAME_YEAR_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())

private val OTHER_YEAR_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())

private val FULL_TIMESTAMP_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, yyyy · HH:mm", Locale.getDefault())

/**
 * Formats an epoch timestamp into a clear full date and time string.
 */
fun formatFullTimestamp(timestampMillis: Long): String {
    if (timestampMillis <= 0L) return ""
    val zoned = Instant.ofEpochMilli(timestampMillis).atZone(ZoneId.systemDefault())
    return FULL_TIMESTAMP_FORMATTER.format(zoned)
}

/**
 * Formats timestamps into concise human-readable labels without allocating Calendar/SimpleDateFormat.
 */
fun formatRelativeTimestamp(
    timestampMillis: Long,
    nowMillis: Long = System.currentTimeMillis()
): String {
    val diff = (nowMillis - timestampMillis).coerceAtLeast(0L)
    val minute = 60_000L
    val hour = 60 * minute
    val day = 24 * hour

    return when {
        diff < minute -> "Just now"
        diff < hour -> "${diff / minute}m ago"
        diff < day -> "${diff / hour}h ago"
        diff < 7 * day -> "${diff / day}d ago"
        else -> {
            val zone = ZoneId.systemDefault()
            val itemDate = Instant.ofEpochMilli(timestampMillis).atZone(zone)
            val nowYear = Instant.ofEpochMilli(nowMillis).atZone(zone).year
            val formatter = if (nowYear == itemDate.year) {
                SAME_YEAR_FORMATTER
            } else {
                OTHER_YEAR_FORMATTER
            }
            formatter.format(itemDate)
        }
    }
}
