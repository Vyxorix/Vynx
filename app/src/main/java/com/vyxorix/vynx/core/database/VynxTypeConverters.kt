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
