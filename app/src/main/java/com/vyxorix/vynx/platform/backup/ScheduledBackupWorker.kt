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

package com.vyxorix.vynx.platform.backup

import android.content.Context
import android.net.Uri
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.vyxorix.vynx.BuildConfig
import com.vyxorix.vynx.VynxApplication
import kotlinx.coroutines.flow.first

/**
 * WorkManager worker executing scheduled offline workspace backups to the user's chosen SAF folder.
 * Respects Android background restrictions and strictly excludes unencrypted Vault contents.
 */
class ScheduledBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as? VynxApplication)?.containerDeferred?.await()
            ?: return Result.failure()
        val now = container.timeProvider.nowMillis()
        val prefs = container.userPreferencesRepository.userPreferences.first()
        val treeUriString = prefs.scheduledBackupTreeUri

        if (treeUriString.isNullOrBlank()) {
            container.userPreferencesRepository.recordLastBackupResult(
                timestampMillis = now,
                status = "Failed: No backup folder configured.",
                succeeded = false
            )
            return Result.failure()
        }

        if (!SafBackupDocumentHelper.hasPersistedTreeReadWritePermission(applicationContext, treeUriString)) {
            container.userPreferencesRepository.recordLastBackupResult(
                timestampMillis = now,
                status = "Failed: Backup folder permission missing or revoked.",
                succeeded = false
            )
            return Result.failure()
        }

        return try {
            val treeUri = Uri.parse(treeUriString)
            val exportResult = SafBackupDocumentHelper.writeVerifiedAutoBackupToTree(
                context = applicationContext,
                treeUri = treeUri,
                timestampMillis = now,
                appVersion = BuildConfig.VERSION_NAME,
                backupRepository = container.backupRepository
            )
            container.userPreferencesRepository.recordLastBackupResult(
                timestampMillis = now,
                status = "Verified auto-backup (${exportResult.itemCount} items, ${exportResult.attachmentCount} attachments; Vault excluded)",
                succeeded = true
            )
            Result.success()
        } catch (t: Throwable) {
            container.userPreferencesRepository.recordLastBackupResult(
                timestampMillis = now,
                status = "Failed: ${t.message ?: "Unable to write and verify backup."}",
                succeeded = false
            )
            Result.failure()
        }
    }
}
