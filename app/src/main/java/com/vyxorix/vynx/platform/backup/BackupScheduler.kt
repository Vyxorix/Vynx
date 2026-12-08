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
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * Configures periodic and immediate local workspace backups using Android WorkManager.
 */
object BackupScheduler {

    private const val UNIQUE_PERIODIC_BACKUP_WORK = "vynx_scheduled_local_backup"
    private const val UNIQUE_IMMEDIATE_BACKUP_WORK = "vynx_immediate_local_backup"

    fun syncSchedule(
        context: Context,
        enabled: Boolean,
        frequencyHours: Int,
        requireBatteryNotLow: Boolean
    ) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (!enabled) {
            workManager.cancelUniqueWork(UNIQUE_PERIODIC_BACKUP_WORK)
            return
        }

        val intervalHours = frequencyHours.coerceAtLeast(12).toLong()
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(requireBatteryNotLow)
            .build()

        val request = PeriodicWorkRequestBuilder<ScheduledBackupWorker>(
            intervalHours,
            TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_BACKUP_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun triggerImmediateBackup(context: Context) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        val request = OneTimeWorkRequestBuilder<ScheduledBackupWorker>().build()
        workManager.enqueueUniqueWork(
            UNIQUE_IMMEDIATE_BACKUP_WORK,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
