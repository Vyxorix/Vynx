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

package com.vyxorix.vynx.core.security

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class VaultSecurityMetadata(
    val version: Int = 1,
    val iterations: Int = VaultCryptoEngine.DEFAULT_PBKDF2_ITERATIONS,
    val authSaltBase64: String,
    val authHashBase64: String,
    val kekSaltBase64: String,
    val passwordWrappedDekBase64: String,
    val biometricWrappedDekBase64: String? = null,
    val biometricIvBase64: String? = null,
    val failedAttempts: Int = 0,
    val lockoutUntilMillis: Long = 0L
)

/**
 * Contract for persisting non-secret cryptographic metadata (salts, verifier hashes, wrapped DEK).
 * Plaintext encryption keys and user passwords are NEVER written here.
 */
interface SecurityMetadataStore {
    fun load(): VaultSecurityMetadata?
    fun save(metadata: VaultSecurityMetadata)
    fun clear()
}

/**
 * Atomic private-storage JSON metadata store under `filesDir/vynx_security/vault_metadata.json`.
 */
class FileSecurityMetadataStore(
    private val metadataFile: File
) : SecurityMetadataStore {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private var loadedFromDisk = false
    private var cachedMetadata: VaultSecurityMetadata? = null

    @Synchronized
    override fun load(): VaultSecurityMetadata? {
        if (loadedFromDisk) return cachedMetadata
        loadedFromDisk = true
        if (!metadataFile.exists()) {
            cachedMetadata = null
            return null
        }
        cachedMetadata = runCatching {
            val raw = metadataFile.readText(Charsets.UTF_8)
            json.decodeFromString(VaultSecurityMetadata.serializer(), raw)
        }.getOrNull()
        return cachedMetadata
    }

    @Synchronized
    override fun save(metadata: VaultSecurityMetadata) {
        val parent = metadataFile.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val encoded = json.encodeToString(VaultSecurityMetadata.serializer(), metadata)
        val tempFile = File(parent, "${metadataFile.name}.tmp")
        tempFile.writeText(encoded, Charsets.UTF_8)
        if (!tempFile.renameTo(metadataFile)) {
            metadataFile.writeText(encoded, Charsets.UTF_8)
            tempFile.delete()
        }
        cachedMetadata = metadata
        loadedFromDisk = true
    }

    @Synchronized
    override fun clear() {
        cachedMetadata = null
        loadedFromDisk = true
        if (metadataFile.exists()) {
            metadataFile.delete()
        }
    }
}
