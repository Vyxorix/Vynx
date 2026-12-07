package com.vyxorix.vynx.core.common

/**
 * Clock abstraction enabling deterministic tests for retention and timestamps.
 */
fun interface TimeProvider {
    fun nowMillis(): Long
}

class SystemTimeProvider : TimeProvider {
    override fun nowMillis(): Long = System.currentTimeMillis()
}
