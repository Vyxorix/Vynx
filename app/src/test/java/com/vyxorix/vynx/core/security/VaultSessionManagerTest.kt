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
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import javax.crypto.Cipher

class VaultSessionManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val noOpBiometricManager = object : BiometricKeyManager {
        override fun createEncryptCipher(): Cipher = throw UnsupportedOperationException()
        override fun createDecryptCipher(iv: ByteArray): Cipher = throw UnsupportedOperationException()
        override fun deleteKey() = Unit
    }

    @Test
    fun lifecycleSetupLockUnlockChangeCredentialAndLockoutWorkSafely() {
        var now = 1_000L
        val store = FileSecurityMetadataStore(tempFolder.newFile("vault_meta.json").apply { delete() })
        val manager = VaultSessionManager(
            metadataStore = store,
            biometricKeyManager = noOpBiometricManager,
            timeProvider = TimeProvider { now },
            pbkdf2Iterations = 10_000
        )

        assertEquals(VaultLockState.UNCONFIGURED, manager.lockState.value)
        assertTrue(runCatching { manager.requireUnlockedDek() }.exceptionOrNull() is VaultLockedException)

        val cred = "123456".toCharArray()
        assertEquals(UnlockOutcome.Unlocked, manager.setupCredential(cred))
        // Setup wipes the caller char array
        assertTrue(cred.all { it == '\u0000' })
        assertEquals(VaultLockState.UNLOCKED, manager.lockState.value)
        val originalDekBytes = manager.requireUnlockedDek().encoded

        // Background lock locks Vault cleanly unless suppressed once for SAF picker
        manager.suppressNextBackgroundAutoLock()
        manager.onAppBackgrounded(autoLockOnBackground = true)
        assertTrue(manager.isUnlocked)

        manager.onAppBackgrounded(autoLockOnBackground = true)
        assertFalse(manager.isUnlocked)
        assertEquals(VaultLockState.LOCKED, manager.lockState.value)
        assertTrue(runCatching { manager.requireUnlockedDek() }.exceptionOrNull() is VaultLockedException)

        // Progressive lockout after 5 failures
        repeat(4) { attempt ->
            val bad = manager.unlockWithPassword("wrong".toCharArray())
            assertTrue(bad is UnlockOutcome.InvalidCredential)
            assertEquals(4 - attempt, (bad as UnlockOutcome.InvalidCredential).attemptsRemainingBeforeLockout)
        }
        val lockedOut = manager.unlockWithPassword("wrong".toCharArray())
        assertTrue(lockedOut is UnlockOutcome.LockedOut)

        // Even correct password is blocked during active lockout cooldown
        val duringCooldown = manager.unlockWithPassword("123456".toCharArray())
        assertTrue(duringCooldown is UnlockOutcome.LockedOut)

        // After cooldown expires, correct password unlocks the exact same DEK
        now += 31_000L
        assertEquals(UnlockOutcome.Unlocked, manager.unlockWithPassword("123456".toCharArray()))
        assertArrayEquals(originalDekBytes, manager.requireUnlockedDek().encoded)

        // Change credential preserves DEK and invalidates old password
        assertEquals(
            UnlockOutcome.Unlocked,
            manager.changeCredential("123456".toCharArray(), "new-pass-99".toCharArray())
        )
        manager.lock()
        assertTrue(manager.unlockWithPassword("123456".toCharArray()) is UnlockOutcome.InvalidCredential)
        assertEquals(UnlockOutcome.Unlocked, manager.unlockWithPassword("new-pass-99".toCharArray()))
        assertArrayEquals(originalDekBytes, manager.requireUnlockedDek().encoded)

        // Inactivity timeout locks Vault cleanly
        manager.recordUserActivity()
        now += 61_000L
        manager.checkInactivityTimeout(timeoutSeconds = 60)
        assertEquals(VaultLockState.LOCKED, manager.lockState.value)
        assertFalse(manager.vaultDoorUnlocked.value)
    }

    @Test
    fun appLockUnlockDoesNotBypassVaultDoorAndClosingVaultRelocksDoor() {
        val manager = VaultSessionManager(
            metadataStore = FileSecurityMetadataStore(tempFolder.newFile("vault_door_meta.json").apply { delete() }),
            biometricKeyManager = noOpBiometricManager,
            timeProvider = TimeProvider { 10_000L },
            pbkdf2Iterations = 10_000
        )

        assertEquals(UnlockOutcome.Unlocked, manager.setupCredential("123456".toCharArray(), forVaultDoor = false))
        assertEquals(VaultLockState.UNLOCKED, manager.lockState.value)
        assertFalse(manager.vaultDoorUnlocked.value)

        // Explicit Vault Door authentication unlocks Vault surface
        assertEquals(UnlockOutcome.Unlocked, manager.unlockWithPassword("123456".toCharArray(), forVaultDoor = true))
        assertTrue(manager.vaultDoorUnlocked.value)

        // Leaving Vault with App Lock enabled keeps app session unlocked while re-locking Vault door
        manager.closeVaultDoor(keepAppSessionUnlocked = true)
        assertEquals(VaultLockState.UNLOCKED, manager.lockState.value)
        assertFalse(manager.vaultDoorUnlocked.value)

        // Leaving Vault with App Lock disabled wipes session key completely
        assertEquals(UnlockOutcome.Unlocked, manager.unlockWithPassword("123456".toCharArray(), forVaultDoor = true))
        manager.closeVaultDoor(keepAppSessionUnlocked = false)
        assertEquals(VaultLockState.LOCKED, manager.lockState.value)
        assertFalse(manager.vaultDoorUnlocked.value)
    }
}
