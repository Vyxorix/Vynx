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

package com.vyxorix.vynx.domain.tools

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextToolkitEngineTest {

    @Test
    fun jsonFormatterValidatorAndMinifierHandleValidBoundaryAndInvalidInputs() {
        val raw = """{"name":"VYNX","count":12345678901234567890,"tags":["a","b"]}"""

        val formatted = TextToolkitEngine.formatJson(raw) as ToolkitResult.Success
        assertTrue(formatted.output.contains("\n"))
        assertTrue(formatted.output.contains("12345678901234567890"))
        assertTrue(formatted.summary.orEmpty().contains("3 top-level keys"))

        val minified = TextToolkitEngine.minifyJson(formatted.output) as ToolkitResult.Success
        assertEquals(raw, minified.output)

        val arrayValid = TextToolkitEngine.validateJson("[1, 2, 3]") as ToolkitResult.Success
        assertTrue(arrayValid.summary.orEmpty().contains("3 items"))

        assertTrue(TextToolkitEngine.formatJson("   ") is ToolkitResult.Failure)
        assertTrue(TextToolkitEngine.formatJson("{invalid json}") is ToolkitResult.Failure)
        assertTrue(TextToolkitEngine.minifyJson("""{"a":1,}""") is ToolkitResult.Failure)
        assertTrue(TextToolkitEngine.validateJson("""{"a":1} trailing""") is ToolkitResult.Failure)
    }

    @Test
    fun caseConverterHandlesUpperLowerTitleAndEmptyInput() {
        val upper = TextToolkitEngine.toUpperCase("hello Vynx") as ToolkitResult.Success
        assertEquals("HELLO VYNX", upper.output)

        val lower = TextToolkitEngine.toLowerCase("HELLO VYNX") as ToolkitResult.Success
        assertEquals("hello vynx", lower.output)

        val title = TextToolkitEngine.toTitleCase("the quick brown-fox\njumps_high") as ToolkitResult.Success
        assertEquals("The Quick Brown-Fox\nJumps_High", title.output)

        assertTrue(TextToolkitEngine.toUpperCase("") is ToolkitResult.Failure)
        assertTrue(TextToolkitEngine.toLowerCase("") is ToolkitResult.Failure)
        assertTrue(TextToolkitEngine.toTitleCase("") is ToolkitResult.Failure)
    }

    @Test
    fun whitespaceCleanerHandlesModesAndWhitespaceOnlyBoundary() {
        val messy = "  alpha   beta \r\n\r\n\r\n\t gamma\tdelta  "

        val standard = TextToolkitEngine.cleanWhitespace(messy, WhitespaceCleanMode.STANDARD) as ToolkitResult.Success
        assertEquals("alpha beta\n\ngamma delta", standard.output)

        val singleLine = TextToolkitEngine.cleanWhitespace(messy, WhitespaceCleanMode.SINGLE_LINE) as ToolkitResult.Success
        assertEquals("alpha beta gamma delta", singleLine.output)

        val trimOnly = TextToolkitEngine.cleanWhitespace("  a   b  \n  c  ", WhitespaceCleanMode.TRIM_LINES) as ToolkitResult.Success
        assertEquals("a   b\nc", trimOnly.output)

        val onlySpaces = TextToolkitEngine.cleanWhitespace("   \t\n  ", WhitespaceCleanMode.STANDARD) as ToolkitResult.Success
        assertEquals("", onlySpaces.output)

        assertTrue(TextToolkitEngine.cleanWhitespace("", WhitespaceCleanMode.STANDARD) is ToolkitResult.Failure)
    }

    @Test
    fun wordCounterMeasuresNormalAndBoundaryMetricsAccurately() {
        val empty = TextToolkitEngine.countTextMetrics("")
        assertEquals(TextMetrics(), empty)

        val spacesOnly = TextToolkitEngine.countTextMetrics("   \n  ")
        assertEquals(0, spacesOnly.words)
        assertEquals(0, spacesOnly.sentences)
        assertEquals(2, spacesOnly.lines)
        assertEquals(6, spacesOnly.charactersWithSpaces)
        assertEquals(0, spacesOnly.charactersWithoutSpaces)

        val sample = "Hello Café!\nSecond line."
        val metrics = TextToolkitEngine.countTextMetrics(sample)
        assertEquals(4, metrics.words)
        assertEquals(2, metrics.lines)
        assertEquals(2, metrics.sentences)
        assertEquals(sample.length, metrics.charactersWithSpaces)
        assertEquals(sample.toByteArray(Charsets.UTF_8).size, metrics.utf8Bytes)
    }

    @Test
    fun urlEncodeAndDecodeHandleUtf8AndMalformedInput() {
        val encoded = TextToolkitEngine.urlEncode("hello world & café") as ToolkitResult.Success
        assertEquals("hello%20world%20%26%20caf%C3%A9", encoded.output)

        val decoded = TextToolkitEngine.urlDecode(encoded.output) as ToolkitResult.Success
        assertEquals("hello world & café", decoded.output)

        assertTrue(TextToolkitEngine.urlEncode("") is ToolkitResult.Failure)
        assertTrue(TextToolkitEngine.urlDecode("   ") is ToolkitResult.Failure)
        assertTrue(TextToolkitEngine.urlDecode("bad%ZZescape") is ToolkitResult.Failure)
    }

    @Test
    fun base64EncodeAndDecodeHandleWhitespaceInvalidSyntaxAndNonUtf8Bytes() {
        val original = "VYNX offline ✓"
        val encoded = TextToolkitEngine.base64Encode(original) as ToolkitResult.Success
        val decoded = TextToolkitEngine.base64Decode(" ${encoded.output.take(4)}\n${encoded.output.drop(4)} ") as ToolkitResult.Success
        assertEquals(original, decoded.output)

        assertTrue(TextToolkitEngine.base64Encode("") is ToolkitResult.Failure)
        assertTrue(TextToolkitEngine.base64Decode("   ") is ToolkitResult.Failure)
        assertTrue(TextToolkitEngine.base64Decode("%%%invalid%%%") is ToolkitResult.Failure)
        // Base64 of raw invalid UTF-8 bytes (0xFF, 0xFE)
        assertTrue(TextToolkitEngine.base64Decode("//4=") is ToolkitResult.Failure)
    }

    @Test
    fun sha256MatchesStandardTestVectors() {
        val emptyHash = TextToolkitEngine.sha256Hex("") as ToolkitResult.Success
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            emptyHash.output
        )

        val abcLower = TextToolkitEngine.sha256Hex("abc") as ToolkitResult.Success
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            abcLower.output
        )

        val abcUpper = TextToolkitEngine.sha256Hex("abc", uppercase = true) as ToolkitResult.Success
        assertEquals(
            "BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD",
            abcUpper.output
        )
    }

    @Test
    fun regexTesterHandlesMatchesFlagsInvalidSyntaxAndTruncation() = runTest {
        val valid = TextToolkitEngine.testRegex(
            pattern = "([a-z]+)-(\\d+)",
            input = "Task ITEM-42 and bug fix-7",
            flags = RegexFlags(ignoreCase = true)
        ) as RegexTestResult.Valid

        assertEquals(2, valid.totalMatches)
        assertFalse(valid.truncated)
        assertEquals("ITEM-42", valid.matches[0].matchedText)
        assertEquals(listOf("ITEM", "42"), valid.matches[0].groups)
        assertEquals("fix-7", valid.matches[1].matchedText)

        val noMatches = TextToolkitEngine.testRegex("xyz", "abc") as RegexTestResult.Valid
        assertEquals(0, noMatches.totalMatches)
        assertTrue(noMatches.matches.isEmpty())

        val capped = TextToolkitEngine.testRegex(
            pattern = "a",
            input = "a".repeat(20),
            maxDisplayedMatches = 5,
            maxCountedMatches = 10
        ) as RegexTestResult.Valid
        assertEquals(10, capped.totalMatches)
        assertTrue(capped.truncated)
        assertEquals(5, capped.matches.size)

        assertTrue(TextToolkitEngine.testRegex("", "abc") is RegexTestResult.Invalid)
        assertTrue(TextToolkitEngine.testRegex("(unclosed", "abc") is RegexTestResult.Invalid)
    }
}
