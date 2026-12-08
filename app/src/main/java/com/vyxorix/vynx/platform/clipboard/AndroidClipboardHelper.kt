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

package com.vyxorix.vynx.platform.clipboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent

/**
 * Result of reading the system clipboard in the foreground.
 */
sealed interface ClipboardReadResult {
    data class Success(val text: String) : ClipboardReadResult
    data object Empty : ClipboardReadResult
    data object Unavailable : ClipboardReadResult
}

/**
 * Platform helper wrapping Android [ClipboardManager] and Share Sheet intents.
 */
object AndroidClipboardHelper {

    fun readPrimaryText(context: Context): ClipboardReadResult {
        val manager = context.getSystemService(ClipboardManager::class.java)
            ?: return ClipboardReadResult.Unavailable

        return runCatching {
            if (!manager.hasPrimaryClip()) {
                return ClipboardReadResult.Empty
            }
            val clip = manager.primaryClip ?: return ClipboardReadResult.Unavailable
            if (clip.itemCount == 0) {
                return ClipboardReadResult.Empty
            }
            val coerced = clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
            if (coerced.isBlank()) {
                ClipboardReadResult.Empty
            } else {
                ClipboardReadResult.Success(coerced)
            }
        }.getOrElse {
            ClipboardReadResult.Unavailable
        }
    }

    fun copyText(context: Context, label: String, text: String): Boolean {
        val manager = context.getSystemService(ClipboardManager::class.java) ?: return false
        return runCatching {
            val clipLabel = label.ifBlank { "Vynx" }
            manager.setPrimaryClip(ClipData.newPlainText(clipLabel, text))
            true
        }.getOrDefault(false)
    }

    fun shareText(context: Context, title: String, text: String) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            if (title.isNotBlank()) {
                putExtra(Intent.EXTRA_SUBJECT, title)
            }
        }
        val chooser = Intent.createChooser(sendIntent, "Share text").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
