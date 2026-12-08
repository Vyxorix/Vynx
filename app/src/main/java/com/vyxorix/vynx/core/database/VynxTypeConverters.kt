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

package com.vyxorix.vynx.core.database

import androidx.room.TypeConverter
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.domain.model.ProtectionScope

/**
 * Room type converters for VYNX domain enums.
 */
class VynxTypeConverters {

    @TypeConverter
    fun fromContentType(value: ContentType): String = value.name

    @TypeConverter
    fun toContentType(raw: String): ContentType =
        runCatching { ContentType.valueOf(raw) }.getOrDefault(ContentType.TEXT)

    @TypeConverter
    fun fromProtectionScope(value: ProtectionScope): String = value.name

    @TypeConverter
    fun toProtectionScope(raw: String): ProtectionScope =
        // Fail closed to VAULT if an unknown protection scope is encountered.
        runCatching { ProtectionScope.valueOf(raw) }.getOrDefault(ProtectionScope.VAULT)

    @TypeConverter
    fun fromNoteFormat(value: NoteFormat): String = value.name

    @TypeConverter
    fun toNoteFormat(raw: String): NoteFormat =
        runCatching { NoteFormat.valueOf(raw) }.getOrDefault(NoteFormat.PLAIN)
}
