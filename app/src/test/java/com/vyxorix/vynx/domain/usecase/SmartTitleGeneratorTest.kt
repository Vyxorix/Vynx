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

package com.vyxorix.vynx.domain.usecase

import com.vyxorix.vynx.domain.model.ContentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartTitleGeneratorTest {

    @Test
    fun avoidsBareShortClipboardTextAsTitle() {
        val title = SmartTitleGenerator.generate(
            explicitTitle = null,
            content = "2s",
            contentType = ContentType.CLIPBOARD
        )
        assertEquals("Quick clip · \"2s\"", title)
    }

    @Test
    fun formatsUrlJsonCodeAndMarkdownSmartly() {
        assertEquals(
            "Link · github.com/Vyxorix/Vynx",
            SmartTitleGenerator.generate(null, "https://github.com/Vyxorix/Vynx", ContentType.CLIPBOARD)
        )
        assertEquals(
            "JSON · version",
            SmartTitleGenerator.generate(null, """{"version": 2, "ok": true}""", ContentType.CLIPBOARD)
        )
        val codeTitle = SmartTitleGenerator.generate(
            explicitTitle = null,
            content = "fun greet(name: String) = println(name)",
            contentType = ContentType.CODE_SNIPPET,
            languageLabel = "Kotlin"
        )
        assertTrue(codeTitle.startsWith("Kotlin · fun greet"))

        assertEquals(
            "Architecture Notes",
            SmartTitleGenerator.generate(null, "## Architecture Notes\nBody line", ContentType.MARKDOWN)
        )
    }

    @Test
    fun preservesExplicitTitle() {
        assertEquals(
            "Custom Title",
            SmartTitleGenerator.generate("  Custom Title  ", "2s", ContentType.CLIPBOARD)
        )
    }
}
