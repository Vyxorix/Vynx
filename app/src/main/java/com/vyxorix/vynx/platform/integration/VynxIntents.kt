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

package com.vyxorix.vynx.platform.integration

import android.content.Context
import android.content.Intent
import com.vyxorix.vynx.MainActivity
import com.vyxorix.vynx.domain.model.VynxQuickAction

/**
 * Shared intent action constants and helpers for VYNX shortcuts, widgets, and item deep links.
 */
object VynxIntents {
    const val ACTION_QUICK_CAPTURE = "com.vyxorix.vynx.action.QUICK_CAPTURE"
    const val ACTION_NEW_NOTE = "com.vyxorix.vynx.action.NEW_NOTE"
    const val ACTION_OPEN_SEARCH = "com.vyxorix.vynx.action.OPEN_SEARCH"
    const val ACTION_OPEN_TOOLS = "com.vyxorix.vynx.action.OPEN_TOOLS"
    const val ACTION_OPEN_BACKUP = "com.vyxorix.vynx.action.OPEN_BACKUP"
    const val ACTION_OPEN_ITEM = "com.vyxorix.vynx.action.OPEN_ITEM"

    const val EXTRA_ITEM_ID = "extra_item_id"
    const val EXTRA_CONTENT_TYPE = "extra_content_type"
    const val EXTRA_COLLECTION_ID = "extra_collection_id"

    fun quickActionIntent(context: Context, action: VynxQuickAction): Intent {
        val intentAction = when (action) {
            VynxQuickAction.QUICK_CAPTURE -> ACTION_QUICK_CAPTURE
            VynxQuickAction.NEW_NOTE -> ACTION_NEW_NOTE
            VynxQuickAction.OPEN_SEARCH -> ACTION_OPEN_SEARCH
            VynxQuickAction.OPEN_TOOLS -> ACTION_OPEN_TOOLS
            VynxQuickAction.OPEN_BACKUP -> ACTION_OPEN_BACKUP
        }
        return Intent(context, MainActivity::class.java).apply {
            this.action = intentAction
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
    }

    fun openItemIntent(
        context: Context,
        itemId: String,
        contentTypeName: String,
        collectionId: String?
    ): Intent = Intent(context, MainActivity::class.java).apply {
        action = ACTION_OPEN_ITEM
        putExtra(EXTRA_ITEM_ID, itemId)
        putExtra(EXTRA_CONTENT_TYPE, contentTypeName)
        if (collectionId != null) {
            putExtra(EXTRA_COLLECTION_ID, collectionId)
        }
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
}
