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

package com.vyxorix.vynx.domain.model

/**
 * Supported note and snippet formatting modes in VYNX v1.
 */
enum class NoteFormat(val label: String) {
    PLAIN("Plain text"),
    MARKDOWN("Markdown"),
    RICH_TEXT("Rich text"),
    CODE("Code snippet")
}
