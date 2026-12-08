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
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cryptographic primitives for VYNX App Lock, Private Vault storage, and Encrypted Backups.
 *
 * ## Threat Model & Key Lifecycle Summary
 * - **Confidentiality & Integrity:** All Vault payloads, private attachments, and exported Vault
 *   archives use standard `AES/GCM/NoPadding` (256-bit keys, 96-bit random IV per encryption,
 *   128-bit GCM authentication tag, and Additional Authenticated Data binding).
 * - **Password/PIN Verification & KEK Derivation:** Passwords/PINs are never stored in plaintext.
 *   Separate random 16-byte salts derive (1) an authentication verifier hash via
 *   `PBKDF2WithHmacSHA256` (`120,000` iterations, compared in constant time with
 *   [MessageDigest.isEqual]) and (2) a password-based Key Encryption Key (`PasswordKEK`) that
 *   AES-GCM wraps the random 256-bit Vault Data Encryption Key (`DEK`).
 * - **Biometric Integration:** When enabled, a hardware-backed `AndroidKeyStore` AES-256-GCM key
 *   (`setUserAuthenticationRequired(true)`) wraps a second copy of `DEK` unlocked via
 *   `BiometricPrompt.CryptoObject`. Biometric authentication alone is never treated as encryption.
 * - **Memory Lifecycle:** The unwrapped `DEK` lives only in RAM inside [VaultSessionManager] while
 *   unlocked and is zero-filled (`Arrays.fill(..., 0)`) on lock, backgrounding, or inactivity timeout.
 * - **Recovery Limitation:** VYNX has zero network permissions or cloud accounts. If the user
 *   forgets their password/PIN and loses device data or has no exported encrypted backup +
 *   passphrase, encrypted Vault data is permanently unrecoverable.
 */
object VaultCryptoEngine {

    private const val AES_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    const val DEFAULT_PBKDF2_ITERATIONS: Int = 120_000
    private const val KEY_SIZE_BITS: Int = 256
    private const val SALT_BYTES: Int = 16
    private const val GCM_IV_BYTES: Int = 12
    private const val GCM_TAG_BITS: Int = 128
    private val BACKUP_AAD: ByteArray = "VYNX_VAULT_BACKUP_V1".toByteArray(Charsets.UTF_8)

    private val secureRandom = SecureRandom()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun generateRandomBytes(length: Int): ByteArray =
        ByteArray(length).also { secureRandom.nextBytes(it) }

    fun generateRandomSalt(): ByteArray = generateRandomBytes(SALT_BYTES)

    fun generateDataEncryptionKeyBytes(): ByteArray {
        val generator = KeyGenerator.getInstance("AES")
        generator.init(KEY_SIZE_BITS, secureRandom)
        return generator.generateKey().encoded
    }

    fun secretKeyFromBytes(rawKey: ByteArray): SecretKey {
        require(rawKey.size == 32) { "AES-256 key must be 32 bytes." }
        return SecretKeySpec(rawKey, "AES")
    }

    fun deriveKeyBytes(
        secretChars: CharArray,
        salt: ByteArray,
        iterations: Int = DEFAULT_PBKDF2_ITERATIONS
    ): ByteArray {
        require(secretChars.isNotEmpty()) { "Credential cannot be empty." }
        require(salt.size >= 16) { "Salt must be at least 16 bytes." }
        require(iterations >= 10_000) { "KDF iteration count too low." }
        val spec = PBEKeySpec(secretChars, salt, iterations, KEY_SIZE_BITS)
        return try {
            SecretKeyFactory.getInstance(KDF_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean = MessageDigest.isEqual(a, b)

    /**
     * Encrypts [plaintext] using [key] with a fresh 12-byte IV, returning `[IV || ciphertext || tag]`.
     */
    fun encryptAesGcm(
        key: SecretKey,
        plaintext: ByteArray,
        associatedData: ByteArray? = null
    ): ByteArray {
        val iv = generateRandomBytes(GCM_IV_BYTES)
        val cipher = Cipher.getInstance(AES_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        if (associatedData != null && associatedData.isNotEmpty()) {
            cipher.updateAAD(associatedData)
        }
        val ciphertext = cipher.doFinal(plaintext)
        return ByteArray(iv.size + ciphertext.size).apply {
            System.arraycopy(iv, 0, this, 0, iv.size)
            System.arraycopy(ciphertext, 0, this, iv.size, ciphertext.size)
        }
    }

    /**
     * Decrypts `[IV || ciphertext || tag]` using [key], verifying the 128-bit GCM authentication tag.
     */
    fun decryptAesGcm(
        key: SecretKey,
        packedCiphertext: ByteArray,
        associatedData: ByteArray? = null
    ): ByteArray {
        if (packedCiphertext.size <= GCM_IV_BYTES + (GCM_TAG_BITS / 8)) {
            throw GeneralSecurityException("Ciphertext payload is truncated or malformed.")
        }
        val iv = packedCiphertext.copyOfRange(0, GCM_IV_BYTES)
        val body = packedCiphertext.copyOfRange(GCM_IV_BYTES, packedCiphertext.size)
        val cipher = Cipher.getInstance(AES_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        if (associatedData != null && associatedData.isNotEmpty()) {
            cipher.updateAAD(associatedData)
        }
        return cipher.doFinal(body)
    }

    fun sha256Bytes(data: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(data)

    fun sha256Hex(data: ByteArray): String =
        sha256Bytes(data).joinToString("") { "%02x".format(it.toInt() and 0xFF) }

    /**
     * Encrypts a serialized Vault backup JSON string into an authenticated portable envelope.
     */
    fun encryptBackupEnvelope(
        passphrase: CharArray,
        bundleJson: String,
        iterations: Int = DEFAULT_PBKDF2_ITERATIONS
    ): String {
        val salt = generateRandomSalt()
        val keyBytes = deriveKeyBytes(passphrase, salt, iterations)
        return try {
            val backupKey = secretKeyFromBytes(keyBytes)
            val encrypted = encryptAesGcm(
                key = backupKey,
                plaintext = bundleJson.toByteArray(Charsets.UTF_8),
                associatedData = BACKUP_AAD
            )
            val envelope = VaultBackupEnvelope(
                formatVersion = 1,
                kdfAlgorithm = KDF_ALGORITHM,
                iterations = iterations,
                saltBase64 = Base64.getEncoder().encodeToString(salt),
                ciphertextBase64 = Base64.getEncoder().encodeToString(encrypted)
            )
            json.encodeToString(VaultBackupEnvelope.serializer(), envelope)
        } finally {
            keyBytes.wipe()
        }
    }

    /**
     * Validates and decrypts a portable `.vynxvault` backup envelope.
     */
    fun decryptBackupEnvelope(
        passphrase: CharArray,
        envelopeJson: String
    ): String {
        val envelope = runCatching {
            json.decodeFromString(VaultBackupEnvelope.serializer(), envelopeJson)
        }.getOrElse {
            throw GeneralSecurityException("Unrecognized or corrupted backup file format.")
        }
        if (envelope.formatVersion != 1 || envelope.kdfAlgorithm != KDF_ALGORITHM) {
            throw GeneralSecurityException("Unsupported backup format version (${envelope.formatVersion}).")
        }
        val salt = runCatching { Base64.getDecoder().decode(envelope.saltBase64) }
            .getOrElse { throw GeneralSecurityException("Backup salt metadata is corrupted.") }
        val packed = runCatching { Base64.getDecoder().decode(envelope.ciphertextBase64) }
            .getOrElse { throw GeneralSecurityException("Backup payload is corrupted.") }

        val keyBytes = deriveKeyBytes(passphrase, salt, envelope.iterations)
        return try {
            val backupKey = secretKeyFromBytes(keyBytes)
            val decryptedBytes = decryptAesGcm(
                key = backupKey,
                packedCiphertext = packed,
                associatedData = BACKUP_AAD
            )
            decryptedBytes.toString(Charsets.UTF_8)
        } finally {
            keyBytes.wipe()
        }
    }
}

@Serializable
data class VaultBackupEnvelope(
    val formatVersion: Int,
    val kdfAlgorithm: String,
    val iterations: Int,
    val saltBase64: String,
    val ciphertextBase64: String
)

fun ByteArray.wipe() {
    fill(0)
}
