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

import com.vyxorix.vynx.core.common.TimeProvider
import com.vyxorix.vynx.domain.model.VaultLockState
import com.vyxorix.vynx.domain.model.VaultLockedException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey

sealed interface UnlockOutcome {
    data object Unlocked : UnlockOutcome
    data class InvalidCredential(val attemptsRemainingBeforeLockout: Int) : UnlockOutcome
    data class LockedOut(val retryAfterMillis: Long) : UnlockOutcome
    data object NotConfigured : UnlockOutcome
    data class Error(val message: String) : UnlockOutcome
}

/**
 * Coordinates Vault authentication, progressive brute-force cooldown, in-RAM DEK lifecycle,
 * inactivity locking, and Keystore biometric key wrapping.
 */
class VaultSessionManager(
    private val metadataStore: SecurityMetadataStore,
    private val biometricKeyManager: BiometricKeyManager,
    private val timeProvider: TimeProvider,
    private val pbkdf2Iterations: Int = VaultCryptoEngine.DEFAULT_PBKDF2_ITERATIONS
) {

    private var activeDekBytes: ByteArray? = null
    private var lastActivityMillis: Long = timeProvider.nowMillis()
    private var suppressNextBackgroundLock: Boolean = false

    private val _lockState = MutableStateFlow(computeInitialState())
    val lockState: StateFlow<VaultLockState> = _lockState.asStateFlow()

    private val _vaultDoorUnlocked = MutableStateFlow(false)
    val vaultDoorUnlocked: StateFlow<Boolean> = _vaultDoorUnlocked.asStateFlow()

    val isConfigured: Boolean
        get() = metadataStore.load() != null

    val isUnlocked: Boolean
        @Synchronized get() = activeDekBytes != null

    val hasBiometricKeyWrapped: Boolean
        get() = metadataStore.load()?.let {
            !it.biometricWrappedDekBase64.isNullOrBlank() && !it.biometricIvBase64.isNullOrBlank()
        } == true

    private fun computeInitialState(): VaultLockState =
        if (metadataStore.load() == null) VaultLockState.UNCONFIGURED else VaultLockState.LOCKED

    @Synchronized
    fun recordUserActivity() {
        lastActivityMillis = timeProvider.nowMillis()
    }

    @Synchronized
    fun suppressNextBackgroundAutoLock() {
        suppressNextBackgroundLock = true
    }

    @Synchronized
    fun onAppBackgrounded(autoLockOnBackground: Boolean) {
        if (suppressNextBackgroundLock) {
            suppressNextBackgroundLock = false
            return
        }
        if (autoLockOnBackground && isUnlocked) {
            lock()
        }
    }

    @Synchronized
    fun checkInactivityTimeout(timeoutSeconds: Int) {
        if (!isUnlocked || timeoutSeconds <= 0) return
        val elapsed = timeProvider.nowMillis() - lastActivityMillis
        if (elapsed >= timeoutSeconds * 1_000L) {
            lock()
        }
    }

    @Synchronized
    fun lock() {
        activeDekBytes?.wipe()
        activeDekBytes = null
        _vaultDoorUnlocked.value = false
        _lockState.value = if (metadataStore.load() == null) {
            VaultLockState.UNCONFIGURED
        } else {
            VaultLockState.LOCKED
        }
    }

    @Synchronized
    fun closeVaultDoor(keepAppSessionUnlocked: Boolean) {
        _vaultDoorUnlocked.value = false
        if (!keepAppSessionUnlocked) {
            lock()
        }
    }

    @Synchronized
    fun requireUnlockedDek(): SecretKey {
        val bytes = activeDekBytes ?: throw VaultLockedException()
        return VaultCryptoEngine.secretKeyFromBytes(bytes)
    }

    @Synchronized
    fun setupCredential(credential: CharArray, forVaultDoor: Boolean = true): UnlockOutcome {
        if (credential.size < MIN_CREDENTIAL_LENGTH) {
            credential.fill('\u0000')
            return UnlockOutcome.Error("Use at least $MIN_CREDENTIAL_LENGTH characters or digits.")
        }
        if (metadataStore.load() != null) {
            credential.fill('\u0000')
            return UnlockOutcome.Error("Vault credential is already configured.")
        }

        val dekBytes = VaultCryptoEngine.generateDataEncryptionKeyBytes()
        val authSalt = VaultCryptoEngine.generateRandomSalt()
        val kekSalt = VaultCryptoEngine.generateRandomSalt()
        val authHash = VaultCryptoEngine.deriveKeyBytes(credential, authSalt, pbkdf2Iterations)
        val kekBytes = VaultCryptoEngine.deriveKeyBytes(credential, kekSalt, pbkdf2Iterations)

        return try {
            val wrappedDek = VaultCryptoEngine.encryptAesGcm(
                key = VaultCryptoEngine.secretKeyFromBytes(kekBytes),
                plaintext = dekBytes
            )
            val meta = VaultSecurityMetadata(
                iterations = pbkdf2Iterations,
                authSaltBase64 = Base64.getEncoder().encodeToString(authSalt),
                authHashBase64 = Base64.getEncoder().encodeToString(authHash),
                kekSaltBase64 = Base64.getEncoder().encodeToString(kekSalt),
                passwordWrappedDekBase64 = Base64.getEncoder().encodeToString(wrappedDek)
            )
            metadataStore.save(meta)
            setActiveDek(dekBytes, unlockVaultDoor = forVaultDoor)
            UnlockOutcome.Unlocked
        } finally {
            credential.fill('\u0000')
            kekBytes.wipe()
            authHash.wipe()
        }
    }

    @Synchronized
    fun unlockWithPassword(credential: CharArray, forVaultDoor: Boolean = true): UnlockOutcome {
        val meta = metadataStore.load()
        if (meta == null) {
            credential.fill('\u0000')
            return UnlockOutcome.NotConfigured
        }

        val now = timeProvider.nowMillis()
        if (meta.lockoutUntilMillis > now) {
            credential.fill('\u0000')
            return UnlockOutcome.LockedOut(retryAfterMillis = meta.lockoutUntilMillis - now)
        }

        val authSalt = Base64.getDecoder().decode(meta.authSaltBase64)
        val expectedHash = Base64.getDecoder().decode(meta.authHashBase64)
        val candidateHash = VaultCryptoEngine.deriveKeyBytes(credential, authSalt, meta.iterations)

        val matches = VaultCryptoEngine.constantTimeEquals(expectedHash, candidateHash)
        candidateHash.wipe()

        if (!matches) {
            credential.fill('\u0000')
            val nextFailures = meta.failedAttempts + 1
            val lockoutDuration = calculateLockoutMillis(nextFailures)
            val nextLockoutUntil = if (lockoutDuration > 0L) now + lockoutDuration else 0L
            metadataStore.save(
                meta.copy(
                    failedAttempts = nextFailures,
                    lockoutUntilMillis = nextLockoutUntil
                )
            )
            return if (lockoutDuration > 0L) {
                UnlockOutcome.LockedOut(retryAfterMillis = lockoutDuration)
            } else {
                UnlockOutcome.InvalidCredential(
                    attemptsRemainingBeforeLockout = (MAX_FAILURES_BEFORE_LOCKOUT - nextFailures).coerceAtLeast(1)
                )
            }
        }

        val kekSalt = Base64.getDecoder().decode(meta.kekSaltBase64)
        val wrappedDek = Base64.getDecoder().decode(meta.passwordWrappedDekBase64)
        val kekBytes = VaultCryptoEngine.deriveKeyBytes(credential, kekSalt, meta.iterations)

        return try {
            val dekBytes = VaultCryptoEngine.decryptAesGcm(
                key = VaultCryptoEngine.secretKeyFromBytes(kekBytes),
                packedCiphertext = wrappedDek
            )
            metadataStore.save(meta.copy(failedAttempts = 0, lockoutUntilMillis = 0L))
            setActiveDek(dekBytes, unlockVaultDoor = forVaultDoor)
            UnlockOutcome.Unlocked
        } catch (e: Exception) {
            UnlockOutcome.Error("Unable to decrypt Vault key cleanly.")
        } finally {
            credential.fill('\u0000')
            kekBytes.wipe()
        }
    }

    @Synchronized
    fun changeCredential(currentCredential: CharArray, newCredential: CharArray): UnlockOutcome {
        if (newCredential.size < MIN_CREDENTIAL_LENGTH) {
            currentCredential.fill('\u0000')
            newCredential.fill('\u0000')
            return UnlockOutcome.Error("New password/PIN must be at least $MIN_CREDENTIAL_LENGTH characters.")
        }
        val unlockResult = unlockWithPassword(currentCredential)
        if (unlockResult !is UnlockOutcome.Unlocked) {
            newCredential.fill('\u0000')
            return unlockResult
        }

        val currentDek = activeDekBytes ?: run {
            newCredential.fill('\u0000')
            return UnlockOutcome.Error("Vault session unavailable.")
        }
        val currentMeta = metadataStore.load() ?: run {
            newCredential.fill('\u0000')
            return UnlockOutcome.NotConfigured
        }

        val newAuthSalt = VaultCryptoEngine.generateRandomSalt()
        val newKekSalt = VaultCryptoEngine.generateRandomSalt()
        val newAuthHash = VaultCryptoEngine.deriveKeyBytes(newCredential, newAuthSalt, pbkdf2Iterations)
        val newKekBytes = VaultCryptoEngine.deriveKeyBytes(newCredential, newKekSalt, pbkdf2Iterations)

        return try {
            val newWrappedDek = VaultCryptoEngine.encryptAesGcm(
                key = VaultCryptoEngine.secretKeyFromBytes(newKekBytes),
                plaintext = currentDek
            )
            metadataStore.save(
                currentMeta.copy(
                    iterations = pbkdf2Iterations,
                    authSaltBase64 = Base64.getEncoder().encodeToString(newAuthSalt),
                    authHashBase64 = Base64.getEncoder().encodeToString(newAuthHash),
                    kekSaltBase64 = Base64.getEncoder().encodeToString(newKekSalt),
                    passwordWrappedDekBase64 = Base64.getEncoder().encodeToString(newWrappedDek),
                    failedAttempts = 0,
                    lockoutUntilMillis = 0L
                )
            )
            UnlockOutcome.Unlocked
        } finally {
            newCredential.fill('\u0000')
            newAuthHash.wipe()
            newKekBytes.wipe()
        }
    }

    @Synchronized
    fun prepareBiometricEnrollmentCipher(): Cipher? {
        if (!isUnlocked) return null
        return runCatching { biometricKeyManager.createEncryptCipher() }.getOrNull()
    }

    @Synchronized
    fun completeBiometricEnrollment(authenticatedEncryptCipher: Cipher): Boolean {
        val dek = activeDekBytes ?: return false
        val meta = metadataStore.load() ?: return false
        return runCatching {
            val wrapped = authenticatedEncryptCipher.doFinal(dek)
            val iv = authenticatedEncryptCipher.iv
            metadataStore.save(
                meta.copy(
                    biometricWrappedDekBase64 = Base64.getEncoder().encodeToString(wrapped),
                    biometricIvBase64 = Base64.getEncoder().encodeToString(iv)
                )
            )
            true
        }.getOrDefault(false)
    }

    @Synchronized
    fun prepareBiometricUnlockCipher(): Cipher? {
        val meta = metadataStore.load() ?: return null
        val ivEncoded = meta.biometricIvBase64 ?: return null
        return runCatching {
            val iv = Base64.getDecoder().decode(ivEncoded)
            biometricKeyManager.createDecryptCipher(iv)
        }.getOrElse {
            disableBiometricWrap()
            null
        }
    }

    @Synchronized
    fun completeBiometricUnlock(
        authenticatedDecryptCipher: Cipher,
        forVaultDoor: Boolean = true
    ): UnlockOutcome {
        val meta = metadataStore.load() ?: return UnlockOutcome.NotConfigured
        val wrappedEncoded = meta.biometricWrappedDekBase64 ?: return UnlockOutcome.Error("Biometric unlock not configured.")
        return runCatching {
            val wrapped = Base64.getDecoder().decode(wrappedEncoded)
            val dek = authenticatedDecryptCipher.doFinal(wrapped)
            metadataStore.save(meta.copy(failedAttempts = 0, lockoutUntilMillis = 0L))
            setActiveDek(dek, unlockVaultDoor = forVaultDoor)
            UnlockOutcome.Unlocked
        }.getOrElse {
            disableBiometricWrap()
            UnlockOutcome.Error("Biometric key changed or invalidated. Unlock with your password or PIN.")
        }
    }

    @Synchronized
    fun disableBiometricWrap() {
        biometricKeyManager.deleteKey()
        metadataStore.load()?.let { meta ->
            metadataStore.save(
                meta.copy(
                    biometricWrappedDekBase64 = null,
                    biometricIvBase64 = null
                )
            )
        }
    }

    @Synchronized
    fun lockoutRemainingMillis(): Long {
        val meta = metadataStore.load() ?: return 0L
        return (meta.lockoutUntilMillis - timeProvider.nowMillis()).coerceAtLeast(0L)
    }

    private fun setActiveDek(dekBytes: ByteArray, unlockVaultDoor: Boolean) {
        activeDekBytes?.wipe()
        activeDekBytes = dekBytes.copyOf()
        dekBytes.wipe()
        lastActivityMillis = timeProvider.nowMillis()
        _lockState.value = VaultLockState.UNLOCKED
        if (unlockVaultDoor) {
            _vaultDoorUnlocked.value = true
        }
    }

    private fun calculateLockoutMillis(failures: Int): Long {
        if (failures < MAX_FAILURES_BEFORE_LOCKOUT) return 0L
        val exponent = (failures - MAX_FAILURES_BEFORE_LOCKOUT).coerceAtMost(4)
        return (BASE_LOCKOUT_MILLIS shl exponent).coerceAtMost(MAX_LOCKOUT_MILLIS)
    }

    companion object {
        const val MIN_CREDENTIAL_LENGTH = 4
        const val MAX_FAILURES_BEFORE_LOCKOUT = 5
        private const val BASE_LOCKOUT_MILLIS = 30_000L
        private const val MAX_LOCKOUT_MILLIS = 300_000L
    }
}
