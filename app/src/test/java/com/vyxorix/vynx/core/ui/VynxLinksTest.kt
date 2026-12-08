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

package com.vyxorix.vynx.core.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VynxLinksTest {

    @Test
    fun detectsHttpAndHttpsUrlsWithQueriesAndBalancedParens() {
        val text = "Read https://en.wikipedia.org/wiki/Kotlin_(programming_language) and http://localhost:8080/api?v=1#top."
        val links = findDetectedLinks(text)

        assertEquals(2, links.size)
        assertEquals("https://en.wikipedia.org/wiki/Kotlin_(programming_language)", links[0].url)
        assertEquals("http://localhost:8080/api?v=1#top", links[1].url)
        assertEquals("http://localhost:8080/api?v=1#top", links[1].displayText)
    }

    @Test
    fun detectsWwwAndBareDomainsWithNormalizedHttpsScheme() {
        val text = "Visit www.example.com/docs, github.com/Vyxorix/Vynx, and youtu.be/dQw4w9WgXcQ!"
        val links = findDetectedLinks(text)

        assertEquals(3, links.size)
        assertEquals("https://www.example.com/docs", links[0].url)
        assertEquals("https://github.com/Vyxorix/Vynx", links[1].url)
        assertEquals("https://youtu.be/dQw4w9WgXcQ", links[2].url)
    }

    @Test
    fun trimsOuterWrappingParenthesesAndSentencePunctuation() {
        val text = "(https://example.com/path), \"https://vynx.org/help\"!"
        val links = findDetectedLinks(text)

        assertEquals(2, links.size)
        assertEquals("https://example.com/path", links[0].url)
        assertEquals("https://vynx.org/help", links[1].url)
    }

    @Test
    fun ignoresEmailsFilenamesAndCodeIdentifiers() {
        val text = "Contact user@gmail.com or open README.md, MainActivity.kt, script.sh, lib.so, user.id, and v1.0.0."
        val links = findDetectedLinks(text)

        assertTrue("Expected no false-positive links, but found $links", links.isEmpty())
    }

    @Test
    fun normalizeWebUrlRejectsUnsafeSchemes() {
        assertNull(normalizeWebUrl("javascript:alert(1)"))
        assertNull(normalizeWebUrl("file:///data/local/tmp/secret"))
        assertNull(normalizeWebUrl("data:text/html,<h1>hi</h1>"))
        assertNull(normalizeWebUrl("mailto:user@example.com"))
        assertEquals("https://example.com/test", normalizeWebUrl("example.com/test"))
    }
}
