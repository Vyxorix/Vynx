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

package com.vyxorix.vynx.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions

/**
 * SQLite FTS4 full-text index mirroring searchable text columns of [ContentItemEntity].
 *
 * FTS4 with the Unicode61 tokenizer is used instead of FTS5 because vendor SQLite builds
 * on Android API 26-29 do not uniformly ship FTS5, whereas FTS4 is universally supported
 * and automatically kept consistent via SQLite content-sync triggers.
 *
 * Queries MUST always join against [ContentItemEntity] with `protection_scope = 'STANDARD'`
 * so Vault records can never leak into ordinary search.
 */
@Fts4(
    contentEntity = ContentItemEntity::class,
    tokenizer = FtsOptions.TOKENIZER_UNICODE61
)
@Entity(tableName = "content_items_fts")
data class ContentItemFtsEntity(
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "text_content")
    val textContent: String,
    @ColumnInfo(name = "source")
    val source: String?,
    @ColumnInfo(name = "language_label")
    val languageLabel: String?
)
