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

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.GeneralSecurityException

class VaultCryptoEngineTest {

    @Test
    fun aesGcmEncryptDecryptVerifiesIntegrityAndAad() {
        val keyBytes = VaultCryptoEngine.generateDataEncryptionKeyBytes()
        val key = VaultCryptoEngine.secretKeyFromBytes(keyBytes)
        val aad = "item-123".toByteArray(Charsets.UTF_8)
        val plaintext = "Confidential Vault secret payload".toByteArray(Charsets.UTF_8)

        val encrypted = VaultCryptoEngine.encryptAesGcm(key, plaintext, aad)
        assertFalse(encrypted.toString(Charsets.UTF_8).contains("Confidential"))

        val decrypted = VaultCryptoEngine.decryptAesGcm(key, encrypted, aad)
        assertArrayEquals(plaintext, decrypted)

        // Wrong AAD must fail GCM tag verification
        val aadFailed = runCatching {
            VaultCryptoEngine.decryptAesGcm(key, encrypted, "wrong-item".toByteArray(Charsets.UTF_8))
        }.exceptionOrNull()
        assertTrue(aadFailed is GeneralSecurityException)

        // Tampered ciphertext must fail GCM tag verification
        val tampered = encrypted.copyOf().apply { this[lastIndex] = (this[lastIndex].toInt() xor 0xFF).toByte() }
        val tamperFailed = runCatching {
            VaultCryptoEngine.decryptAesGcm(key, tampered, aad)
        }.exceptionOrNull()
        assertTrue(tamperFailed is GeneralSecurityException)

        // Wrong key must fail decryption
        val wrongKey = VaultCryptoEngine.secretKeyFromBytes(VaultCryptoEngine.generateDataEncryptionKeyBytes())
        val wrongKeyFailed = runCatching {
            VaultCryptoEngine.decryptAesGcm(wrongKey, encrypted, aad)
        }.exceptionOrNull()
        assertTrue(wrongKeyFailed is GeneralSecurityException)
    }

    @Test
    fun pbkdf2AndBackupEnvelopeValidatePassphraseAndRejectCorruption() {
        val salt = VaultCryptoEngine.generateRandomSalt()
        val derivedA = VaultCryptoEngine.deriveKeyBytes("pass1234".toCharArray(), salt, iterations = 10_000)
        val derivedB = VaultCryptoEngine.deriveKeyBytes("pass1234".toCharArray(), salt, iterations = 10_000)
        val derivedWrong = VaultCryptoEngine.deriveKeyBytes("other123".toCharArray(), salt, iterations = 10_000)

        assertTrue(VaultCryptoEngine.constantTimeEquals(derivedA, derivedB))
        assertFalse(VaultCryptoEngine.constantTimeEquals(derivedA, derivedWrong))

        val bundleJson = """{"items":[{"id":"v1","title":"Secret"}]}"""
        val envelope = VaultCryptoEngine.encryptBackupEnvelope(
            passphrase = "backup-passphrase".toCharArray(),
            bundleJson = bundleJson,
            iterations = 10_000
        )

        val decrypted = VaultCryptoEngine.decryptBackupEnvelope(
            passphrase = "backup-passphrase".toCharArray(),
            envelopeJson = envelope
        )
        assertEquals(bundleJson, decrypted)

        val wrongPassError = runCatching {
            VaultCryptoEngine.decryptBackupEnvelope("wrong-pass".toCharArray(), envelope)
        }.exceptionOrNull()
        assertTrue(wrongPassError is GeneralSecurityException)

        val corruptError = runCatching {
            VaultCryptoEngine.decryptBackupEnvelope("backup-passphrase".toCharArray(), "{not valid")
        }.exceptionOrNull()
        assertTrue(corruptError is GeneralSecurityException)
    }
}
