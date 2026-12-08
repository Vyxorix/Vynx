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

package com.vyxorix.vynx.platform.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.vyxorix.vynx.VynxApplication
import com.vyxorix.vynx.MainActivity
import com.vyxorix.vynx.R
import com.vyxorix.vynx.core.database.entity.ContentItemEntity
import com.vyxorix.vynx.domain.model.VynxQuickAction
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.ProtectionScope
import com.vyxorix.vynx.platform.integration.VynxIntents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class WidgetItemDisplay(
    val id: String,
    val label: String,
    val contentType: ContentType,
    val collectionId: String?
)

data class WidgetDisplaySnapshot(
    val countLabel: String,
    val noticeLabel: String?,
    val items: List<WidgetItemDisplay>
)

/**
 * Pure privacy-enforcing snapshot builder for the Home screen widget.
 * Strictly filters out VAULT items and hides titles whenever App Lock is active.
 */
object VynxWidgetSnapshotBuilder {

    fun build(
        standardItems: List<ContentItemEntity>,
        activeStandardCount: Int,
        appLockEnabled: Boolean
    ): WidgetDisplaySnapshot {
        val filteredStandard = standardItems
            .filter {
                it.protectionScope == ProtectionScope.STANDARD &&
                    it.deletedAt == null &&
                    !it.archived
            }
            .take(3)

        val countLabel = "$activeStandardCount active"

        if (appLockEnabled) {
            return WidgetDisplaySnapshot(
                countLabel = countLabel,
                noticeLabel = "App Lock active · tap to open workspace",
                items = emptyList()
            )
        }

        if (filteredStandard.isEmpty()) {
            return WidgetDisplaySnapshot(
                countLabel = countLabel,
                noticeLabel = "No active workspace items yet · tap Capture or New Note",
                items = emptyList()
            )
        }

        val mapped = filteredStandard.map { item ->
            val typeTag = when (item.contentType) {
                ContentType.CLIPBOARD -> "Clip"
                ContentType.CODE_SNIPPET -> item.languageLabel ?: "Code"
                ContentType.URL -> "URL"
                ContentType.IMAGE -> "Image"
                ContentType.DOCUMENT -> "Doc"
                ContentType.FILE -> "File"
                else -> "Note"
            }
            WidgetItemDisplay(
                id = item.id,
                label = "[$typeTag] ${item.title}",
                contentType = item.contentType,
                collectionId = item.collectionId
            )
        }
        return WidgetDisplaySnapshot(
            countLabel = countLabel,
            noticeLabel = null,
            items = mapped
        )
    }
}

/**
 * Home-screen overview & quick-action widget for Vynx.
 * Operates strictly within Android AppWidget limits and NEVER exposes Private Vault contents.
 */
class VynxWorkspaceWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val snapshot = loadSnapshot(context.applicationContext)
                for (appWidgetId in appWidgetIds) {
                    val views = buildRemoteViews(context, snapshot)
                    appWidgetManager.updateAppWidget(appWidgetId, views)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun loadSnapshot(appContext: Context): WidgetDisplaySnapshot {
        val app = appContext as? VynxApplication
            ?: return WidgetDisplaySnapshot("0 active", "Open Vynx", emptyList())
        val container = app.containerDeferred.await()
        val prefs = container.userPreferencesRepository.userPreferences.first()
        val dao = container.database.contentItemDao()
        val count = dao.getActiveStandardCountSnapshot()
        val items = if (prefs.appLockEnabled) {
            emptyList()
        } else {
            dao.getWidgetStandardItemsSnapshot(limit = 3)
        }
        return VynxWidgetSnapshotBuilder.build(
            standardItems = items,
            activeStandardCount = count,
            appLockEnabled = prefs.appLockEnabled
        )
    }

    companion object {
        fun buildRemoteViews(
            context: Context,
            snapshot: WidgetDisplaySnapshot
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_vynx_workspace)
            views.setTextViewText(R.id.widget_count, snapshot.countLabel)

            val launchHomeIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            views.setOnClickPendingIntent(
                R.id.widget_header,
                PendingIntent.getActivity(
                    context,
                    100,
                    launchHomeIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            views.setOnClickPendingIntent(
                R.id.widget_action_capture,
                PendingIntent.getActivity(
                    context,
                    101,
                    VynxIntents.quickActionIntent(context, VynxQuickAction.QUICK_CAPTURE),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            views.setOnClickPendingIntent(
                R.id.widget_action_note,
                PendingIntent.getActivity(
                    context,
                    102,
                    VynxIntents.quickActionIntent(context, VynxQuickAction.NEW_NOTE),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            views.setOnClickPendingIntent(
                R.id.widget_action_search,
                PendingIntent.getActivity(
                    context,
                    103,
                    VynxIntents.quickActionIntent(context, VynxQuickAction.OPEN_SEARCH),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )

            if (snapshot.noticeLabel != null) {
                views.setViewVisibility(R.id.widget_empty_or_locked, View.VISIBLE)
                views.setTextViewText(R.id.widget_empty_or_locked, snapshot.noticeLabel)
            } else {
                views.setViewVisibility(R.id.widget_empty_or_locked, View.GONE)
            }

            val rowIds = listOf(R.id.widget_item_1, R.id.widget_item_2, R.id.widget_item_3)
            rowIds.forEachIndexed { index, viewId ->
                val item = snapshot.items.getOrNull(index)
                if (item == null) {
                    views.setViewVisibility(viewId, View.GONE)
                } else {
                    views.setViewVisibility(viewId, View.VISIBLE)
                    views.setTextViewText(viewId, item.label)
                    views.setOnClickPendingIntent(
                        viewId,
                        PendingIntent.getActivity(
                            context,
                            200 + index,
                            VynxIntents.openItemIntent(
                                context = context,
                                itemId = item.id,
                                contentTypeName = item.contentType.name,
                                collectionId = item.collectionId
                            ),
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                    )
                }
            }
            return views
        }
    }
}

/**
 * Triggers a lightweight refresh on all placed Vynx widgets whenever standard workspace data changes.
 */
object VynxWidgetUpdater {
    fun refresh(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext) ?: return
        val component = ComponentName(appContext, VynxWorkspaceWidgetProvider::class.java)
        val ids = manager.getAppWidgetIds(component)
        if (ids.isEmpty()) return
        val updateIntent = Intent(appContext, VynxWorkspaceWidgetProvider::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
        }
        appContext.sendBroadcast(updateIntent)
    }
}
