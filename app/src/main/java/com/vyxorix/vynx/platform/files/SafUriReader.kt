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

package com.vyxorix.vynx.platform.files

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream

/**
 * Safely resolves display name, MIME type, and size-bounded bytes from a user-selected document URI.
 */
object SafUriReader {

    const val DEFAULT_MAX_BYTES: Int = 16 * 1024 * 1024

    data class DocumentPayload(
        val fileName: String,
        val mimeType: String,
        val bytes: ByteArray
    )

    fun readBounded(
        context: Context,
        uri: Uri,
        maxBytes: Int = DEFAULT_MAX_BYTES
    ): DocumentPayload {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri) ?: "application/octet-stream"
        if (mimeType.lowercase().startsWith("video/")) {
            throw IllegalArgumentException("Video files are not supported in Vynx v1.")
        }

        var displayName = "attachment"
        var declaredSize: Long? = null
        runCatching {
            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                        cursor.getString(nameIndex)?.takeIf { it.isNotBlank() }?.let {
                            displayName = it
                        }
                    }
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                        declaredSize = cursor.getLong(sizeIndex)
                    }
                }
            }
        }

        declaredSize?.let { knownSize ->
            if (knownSize > maxBytes.toLong()) {
                throw IllegalArgumentException("Selected file exceeds 16 MB limit.")
            }
        }

        val bytes = resolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) {
                    throw IllegalArgumentException("Selected file exceeds 16 MB limit.")
                }
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        } ?: throw IllegalStateException("Unable to read selected file.")

        return DocumentPayload(
            fileName = displayName,
            mimeType = mimeType,
            bytes = bytes
        )
    }
}
