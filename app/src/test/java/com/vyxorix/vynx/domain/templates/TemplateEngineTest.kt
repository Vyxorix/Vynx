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

package com.vyxorix.vynx.domain.templates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateEngineTest {

    @Test
    fun extractsVariablesInOrderSkippingEscapedAndDuplicates() {
        val template = "Hello {{ name }},\nEscaped: \\{{not_a_var}}\nTopic: {{topic}} and {{ name }} again."
        val vars = TemplateEngine.extractVariables(template)
        assertEquals(listOf("name", "topic"), vars)
    }

    @Test
    fun rendersWithEscapingAndPreventsNestedExpansionOfValues() {
        val template = "Hi {{user}}, literal \\{{braces\\}}, code {{snippet}}"
        val result = TemplateEngine.render(
            template = template,
            values = mapOf(
                "user" to "Alex",
                "snippet" to "{{injected}}"
            )
        ) as TemplateRenderResult.Success

        assertEquals("Hi Alex, literal {{braces}}, code {{injected}}", result.renderedText)
        assertEquals(2, result.substitutedCount)
        assertTrue(result.unresolvedVariables.isEmpty())
    }

    @Test
    fun missingVariablePoliciesBehavePredictably() {
        val template = "Dear {{recipient}}, regarding {{subject}}"
        val partialValues = mapOf("recipient" to "Team")

        val keep = TemplateEngine.render(
            template = template,
            values = partialValues,
            missingPolicy = MissingVariablePolicy.KEEP_PLACEHOLDER
        ) as TemplateRenderResult.Success
        assertEquals("Dear Team, regarding {{subject}}", keep.renderedText)
        assertEquals(listOf("subject"), keep.unresolvedVariables)

        val blank = TemplateEngine.render(
            template = template,
            values = partialValues,
            missingPolicy = MissingVariablePolicy.EMPTY_STRING
        ) as TemplateRenderResult.Success
        assertEquals("Dear Team, regarding ", blank.renderedText)
        assertEquals(listOf("subject"), blank.unresolvedVariables)

        val strict = TemplateEngine.render(
            template = template,
            values = partialValues,
            missingPolicy = MissingVariablePolicy.FAIL_ON_MISSING
        ) as TemplateRenderResult.MissingVariables
        assertEquals(listOf("subject"), strict.missingKeys)
    }
}
