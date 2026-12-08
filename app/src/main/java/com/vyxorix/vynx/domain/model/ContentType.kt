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
 * Built-in v1 content types supported by VYNX.
 * Video is intentionally excluded from v1 scope.
 */
enum class ContentType {
    TEXT,
    NOTE,
    CODE_SNIPPET,
    MARKDOWN,
    CLIPBOARD,
    URL,
    IMAGE,
    DOCUMENT,
    FILE,
    TEMPLATE,
    WORKFLOW
}
