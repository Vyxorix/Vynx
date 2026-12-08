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

package com.vyxorix.vynx.core.backup

import com.vyxorix.vynx.core.security.VaultCryptoEngine
import com.vyxorix.vynx.domain.model.BackupPassphraseRequiredException
import com.vyxorix.vynx.domain.model.BackupValidationException
import com.vyxorix.vynx.domain.model.ContentType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupArchiveEngineTest {

    private fun sampleBundleInput(
        encrypted: Boolean = true,
        vaultJson: String? = null
    ): BackupBundleInput {
        val attachmentBytes = "hello-attachment-binary".toByteArray()
        val sha = VaultCryptoEngine.sha256Hex(attachmentBytes)
        return BackupBundleInput(
            appVersion = "0.1.0",
            schemaVersion = 6,
            createdAt = 1_700_000_000_000L,
            encrypted = encrypted,
            collections = listOf(
                BackupCollectionRecord(
                    id = "col-1",
                    name = "Work",
                    description = "Notes",
                    parentId = null,
                    createdAt = 100L,
                    updatedAt = 200L,
                    sortOrder = 0,
                    pinned = true,
                    favorite = false
                )
            ),
            tags = listOf(
                BackupTagRecord(id = "tag-1", name = "kotlin", createdAt = 100L)
            ),
            database = BackupDatabasePayload(
                items = listOf(
                    BackupContentItemRecord(
                        id = "item-1",
                        title = "Architecture Note",
                        contentType = ContentType.NOTE,
                        textContent = "Offline-first design",
                        collectionId = "col-1",
                        createdAt = 100L,
                        updatedAt = 200L,
                        lastAccessedAt = 200L,
                        pinned = true,
                        favorite = false,
                        archived = false
                    )
                ),
                itemTagCrossRefs = listOf(BackupItemTagRecord("item-1", "tag-1")),
                attachments = listOf(
                    BackupAttachmentRecord(
                        id = "att-1",
                        itemId = "item-1",
                        blobFileName = "att-1_spec.txt",
                        originalFileName = "spec.txt",
                        mimeType = "text/plain",
                        sizeBytes = attachmentBytes.size.toLong(),
                        checksumSha256 = sha,
                        createdAt = 150L,
                        archivePath = "attachments/att-1_spec.txt"
                    )
                )
            ),
            automations = BackupAutomationsPayload(),
            preferences = BackupPreferencesRecord(),
            securitySummary = BackupSecuritySummary(
                vaultConfiguredOnSource = vaultJson != null,
                includesEncryptedVaultSection = vaultJson != null,
                policyNote = "Protected"
            ),
            attachmentFiles = mapOf("attachments/att-1_spec.txt" to attachmentBytes),
            vaultEnvelopeJson = vaultJson,
            vaultItemCount = if (vaultJson != null) 1 else 0,
            vaultStatusNote = if (vaultJson != null) "Included" else "Excluded"
        )
    }

    @Test
    fun encryptedArchiveRoundTripValidatesManifestAndAttachments() {
        val passphrase = "strong-backup-pass".toCharArray()
        val (bytes, manifest) = BackupArchiveEngine.encodeArchive(
            input = sampleBundleInput(encrypted = true, vaultJson = "{\"formatVersion\":1}"),
            passphrase = passphrase,
            pbkdf2Iterations = 10_000
        )

        assertTrue(BackupArchiveEngine.isEncryptedEnvelope(bytes))
        assertTrue(manifest.encrypted)
        assertTrue(manifest.includesVault)

        val decoded = BackupArchiveEngine.decodeAndValidateArchive(
            rawBytes = bytes,
            passphrase = "strong-backup-pass".toCharArray()
        )
        assertEquals(1, decoded.collections.size)
        assertEquals("Architecture Note", decoded.database.items.single().title)
        assertArrayEquals(
            "hello-attachment-binary".toByteArray(),
            decoded.attachmentFiles["attachments/att-1_spec.txt"]
        )
    }

    @Test(expected = BackupPassphraseRequiredException::class)
    fun encryptedArchiveWithoutPassphraseThrowsPassphraseRequired() {
        val (bytes, _) = BackupArchiveEngine.encodeArchive(
            input = sampleBundleInput(encrypted = true),
            passphrase = "secret-password".toCharArray(),
            pbkdf2Iterations = 10_000
        )
        BackupArchiveEngine.decodeAndValidateArchive(bytes, passphrase = null)
    }

    @Test(expected = BackupValidationException::class)
    fun encryptedArchiveRejectsWrongPassphrase() {
        val (bytes, _) = BackupArchiveEngine.encodeArchive(
            input = sampleBundleInput(encrypted = true),
            passphrase = "right-password".toCharArray(),
            pbkdf2Iterations = 10_000
        )
        BackupArchiveEngine.decodeAndValidateArchive(bytes, passphrase = "wrong-password".toCharArray())
    }

    @Test(expected = BackupValidationException::class)
    fun encryptedArchiveRejectsTamperedCiphertext() {
        val (bytes, _) = BackupArchiveEngine.encodeArchive(
            input = sampleBundleInput(encrypted = true),
            passphrase = "right-password".toCharArray(),
            pbkdf2Iterations = 10_000
        )
        bytes[bytes.lastIndex] = (bytes[bytes.lastIndex].toInt() xor 0xFF).toByte()
        BackupArchiveEngine.decodeAndValidateArchive(bytes, passphrase = "right-password".toCharArray())
    }

    @Test(expected = SecurityException::class)
    fun unencryptedZipRejectsVaultPayload() {
        BackupArchiveEngine.encodeArchive(
            input = sampleBundleInput(encrypted = false, vaultJson = "{}"),
            passphrase = null,
            pbkdf2Iterations = 10_000
        )
    }

    @Test(expected = BackupValidationException::class)
    fun zipSlipPathTraversalArchiveIsRejected() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("../evil.txt"))
            zip.write("bad".toByteArray())
            zip.closeEntry()
        }
        assertFalse(BackupArchiveEngine.isEncryptedEnvelope(out.toByteArray()))
        BackupArchiveEngine.decodeAndValidateArchive(out.toByteArray(), null)
    }
}
