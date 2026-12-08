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

package com.vyxorix.vynx.domain.workflows

import com.vyxorix.vynx.domain.tools.WhitespaceCleanMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkflowEngineTest {

    @Test
    fun validationRejectsEmptyAndInvalidSteps() {
        assertTrue(WorkflowEngine.validate(emptyList()) is WorkflowValidationResult.Invalid)

        val badReplace = WorkflowEngine.validate(
            listOf(WorkflowStep.ReplaceText(find = "", replaceWith = "x"))
        )
        assertTrue(badReplace is WorkflowValidationResult.Invalid)

        val badRegex = WorkflowEngine.validate(
            listOf(WorkflowStep.ReplaceText(find = "(unclosed", replaceWith = "x", useRegex = true))
        )
        assertTrue(badRegex is WorkflowValidationResult.Invalid)

        val badWrap = WorkflowEngine.validate(
            listOf(WorkflowStep.AddPrefixSuffix(prefix = "", suffix = ""))
        )
        assertTrue(badWrap is WorkflowValidationResult.Invalid)

        assertTrue(
            WorkflowEngine.validate(
                listOf(
                    WorkflowStep.TrimWhitespace(),
                    WorkflowStep.ChangeCase(TextCaseTarget.UPPER)
                )
            ) is WorkflowValidationResult.Valid
        )
    }

    @Test
    fun stepsExecuteDeterministicallyInOrderWithFullTrace() {
        val steps = listOf(
            WorkflowStep.TrimWhitespace(WhitespaceCleanMode.TRIM_LINES),
            WorkflowStep.ReplaceText(find = "foo", replaceWith = "bar", ignoreCase = true),
            WorkflowStep.ChangeCase(TextCaseTarget.UPPER),
            WorkflowStep.SortLines(descending = false, removeDuplicates = true),
            WorkflowStep.AddPrefixSuffix(prefix = "- ", suffix = "", perLine = true)
        )

        val input = "  zeta foo \n  alpha\n  ZETA FOO  "
        val firstRun = WorkflowEngine.execute(input, steps) as WorkflowExecutionResult.Success
        val secondRun = WorkflowEngine.execute(input, steps) as WorkflowExecutionResult.Success

        assertEquals(firstRun.output, secondRun.output)
        assertEquals("- ALPHA\n- ZETA BAR", firstRun.output)
        assertEquals(5, firstRun.traces.size)
        assertEquals(input, firstRun.originalInput)
    }

    @Test
    fun failurePreservesOriginalInputAndReportsFailedStep() {
        val original = "not valid json payload"
        val steps = listOf(
            WorkflowStep.TrimWhitespace(WhitespaceCleanMode.STANDARD),
            WorkflowStep.FormatJson
        )

        val failure = WorkflowEngine.execute(original, steps) as WorkflowExecutionResult.Failure
        assertEquals(original, failure.originalInput)
        assertEquals(1, failure.failedStepIndex)
        assertEquals("Format JSON", failure.stepTitle)
        assertEquals(1, failure.completedTraces.size)
        assertTrue(failure.errorMessage.contains("Step 2"))
    }

    @Test
    fun serializationRoundTripsAllStepVariants() {
        val allSteps = listOf(
            WorkflowStep.TrimWhitespace(WhitespaceCleanMode.SINGLE_LINE),
            WorkflowStep.ReplaceText("a", "b", ignoreCase = true, useRegex = false),
            WorkflowStep.ChangeCase(TextCaseTarget.TITLE),
            WorkflowStep.FormatJson,
            WorkflowStep.MinifyJson,
            WorkflowStep.UrlCodec(encode = true),
            WorkflowStep.Base64Codec(encode = false),
            WorkflowStep.AddPrefixSuffix("[", "]", perLine = true),
            WorkflowStep.SortLines(descending = true, removeDuplicates = true),
            WorkflowStep.ComputeSha256(uppercase = true)
        )

        val encoded = WorkflowEngine.encodeSteps(allSteps)
        val decoded = WorkflowEngine.decodeSteps(encoded)
        assertEquals(allSteps, decoded)
    }
}
