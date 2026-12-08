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

package com.vyxorix.vynx.platform.widget

import com.vyxorix.vynx.core.database.entity.ContentItemEntity
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.domain.model.ProtectionScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VynxWidgetPrivacyTest {

    private fun entity(
        id: String,
        title: String,
        scope: ProtectionScope,
        archived: Boolean = false,
        deletedAt: Long? = null
    ) = ContentItemEntity(
        id = id,
        title = title,
        contentType = ContentType.NOTE,
        textContent = "Body",
        source = "user",
        collectionId = null,
        createdAt = 10L,
        updatedAt = 20L,
        lastAccessedAt = 30L,
        pinned = false,
        favorite = false,
        archived = archived,
        expiresAt = null,
        deletedAt = deletedAt,
        protectionScope = scope,
        contentFormat = NoteFormat.PLAIN,
        languageLabel = null
    )

    @Test
    fun widgetSnapshotNeverIncludesVaultArchivedOrTrashedItems() {
        val snapshot = VynxWidgetSnapshotBuilder.build(
            standardItems = listOf(
                entity("1", "Public Note", ProtectionScope.STANDARD),
                entity("2", "Secret Vault Entry", ProtectionScope.VAULT),
                entity("3", "Archived Entry", ProtectionScope.STANDARD, archived = true),
                entity("4", "Trashed Entry", ProtectionScope.STANDARD, deletedAt = 99L)
            ),
            activeStandardCount = 1,
            appLockEnabled = false
        )

        assertEquals("1 active", snapshot.countLabel)
        assertNull(snapshot.noticeLabel)
        assertEquals(1, snapshot.items.size)
        assertEquals("[Note] Public Note", snapshot.items.single().label)
    }

    @Test
    fun widgetSnapshotMasksItemTitlesWhenAppLockEnabled() {
        val snapshot = VynxWidgetSnapshotBuilder.build(
            standardItems = listOf(entity("1", "Confidential Meeting Notes", ProtectionScope.STANDARD)),
            activeStandardCount = 1,
            appLockEnabled = true
        )

        assertTrue(snapshot.items.isEmpty())
        assertTrue(snapshot.noticeLabel?.contains("App Lock active") == true)
    }
}
