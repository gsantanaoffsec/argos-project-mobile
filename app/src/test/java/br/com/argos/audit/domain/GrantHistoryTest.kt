package br.com.argos.audit.domain

import org.junit.Assert.*
import org.junit.Test

class GrantHistoryTest {
    @Test fun `grant interval covers both scans rather than just their completion timestamps`() {
        val old = GrantSnapshot(100, mapOf("test.app" to mapOf("camera" to false)), completedAt = 130)
        val new = GrantSnapshot(200, mapOf("test.app" to mapOf("camera" to true)), completedAt = 220)
        assertEquals(listOf(GrantChange("test.app", "camera", 100, 220)), mergeGrants(old, new, emptyList()))
    }
    @Test fun `first scan and newly visible apps do not imply a new grant`() {
        val now = 180_000_000L
        val current = GrantSnapshot(now, mapOf("test.app" to mapOf("camera" to true)))
        assertTrue(mergeGrants(null, current, emptyList()).isEmpty())
        assertTrue(mergeGrants(GrantSnapshot(now - 10, emptyMap()), current, emptyList()).isEmpty())
    }

    @Test fun `only a known false to true transition within the window is observed`() {
        val now = 180_000_000L
        val current = GrantSnapshot(now, mapOf("test.app" to mapOf("camera" to true, "mic" to true)))
        val previous = GrantSnapshot(now - 10, mapOf("test.app" to mapOf("camera" to false)))
        val result = mergeGrants(previous, current, emptyList())
        assertEquals(listOf(GrantChange("test.app", "camera", now - 10, now)), result)
        assertTrue(mergeGrants(previous.copy(at = now - DAY_MS - 1), current, emptyList()).isEmpty())
        assertTrue(mergeGrants(current, current.copy(at = now + 1, apps = emptyMap()), result).isEmpty())
    }
}
