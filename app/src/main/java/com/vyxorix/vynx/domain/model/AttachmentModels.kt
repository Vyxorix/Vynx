package com.vyxorix.vynx.domain.model

/**
 * Domain model representing a file or image attached to a workspace item.
 */
data class WorkspaceAttachment(
    val id: String,
    val itemId: String,
    val blobFileName: String,
    val originalFileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val checksumSha256: String,
    val createdAt: Long
)
