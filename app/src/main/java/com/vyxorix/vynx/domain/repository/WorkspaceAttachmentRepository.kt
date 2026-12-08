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

package com.vyxorix.vynx.domain.repository

import com.vyxorix.vynx.domain.model.WorkspaceAttachment
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.io.InputStream

/**
 * Repository managing private-storage attachments for ordinary workspace items.
 */
interface WorkspaceAttachmentRepository {

    fun observeAttachmentsForItem(itemId: String): Flow<List<WorkspaceAttachment>>

    suspend fun getAttachmentsForItem(itemId: String): List<WorkspaceAttachment>

    suspend fun attachBytesToItem(
        itemId: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): WorkspaceAttachment

    suspend fun attachStreamToItem(
        itemId: String,
        fileName: String,
        mimeType: String,
        inputStream: InputStream
    ): WorkspaceAttachment

    suspend fun saveSharedFileAsNewItem(
        title: String?,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        collectionId: String? = null
    ): String

    suspend fun removeAttachment(attachmentId: String)

    fun resolveAttachmentFile(attachment: WorkspaceAttachment): File
}
