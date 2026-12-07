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
