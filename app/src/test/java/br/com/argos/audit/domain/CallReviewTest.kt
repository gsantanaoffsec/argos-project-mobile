package br.com.argos.audit.domain

import org.junit.Assert.*
import org.junit.Test

class CallReviewTest {
    private val app = AuditedApp("Fixture", "test.app", null, 20, 20, emptyList(), Evidence())

    @Test fun `snapshot keeps only known special access states`() {
        assertEquals(
            mapOf(SpecialAccess.ACCESSIBILITY.key to false),
            observedSpecialAccesses(app.evidence.copy(accessibility = State.OFF, admin = State.UNKNOWN)),
        )
        assertTrue(observedSpecialAccesses(app.evidence.copy(accessibility = State.DECLARED)).isEmpty())
    }

    @Test fun `session compares to its first completed scan and keeps the first observed interval`() {
        val off = snapshot(100, 110, 20, State.OFF, State.OFF)
        val accessibility = snapshot(200, 210, 20, State.ON, State.OFF)
        val both = snapshot(300, 310, 20, State.ON, State.ON)
        val initial = CallReview().accept(off)
        assertTrue(initial.changes.isEmpty())
        val afterSettings = initial.accept(accessibility)
        assertEquals(listOf(GrantChange("test.app:20", SpecialAccess.ACCESSIBILITY.key, 100, 210)), afterSettings.changes)
        val finished = afterSettings.accept(both)
        assertEquals(setOf(
            GrantChange("test.app:20", SpecialAccess.ACCESSIBILITY.key, 100, 210),
            GrantChange("test.app:20", SpecialAccess.DEVICE_ADMIN.key, 100, 310),
        ), finished.changes.toSet())
        assertTrue(CallReview().accept(both).changes.isEmpty())
    }

    @Test fun `already enabled unknown and reinstalled accesses are not new session changes`() {
        val initial = CallReview().accept(snapshot(100, 110, 20, State.ON, State.UNKNOWN))
        assertTrue(initial.accept(snapshot(200, 210, 20, State.ON, State.ON)).changes.isEmpty())
        val disabled = CallReview().accept(snapshot(100, 110, 20, State.OFF, State.OFF))
        assertTrue(disabled.accept(snapshot(200, 210, 21, State.ON, State.ON)).changes.isEmpty())
    }

    @Test fun `revoked special access is no longer shown as active and runtime grants stay separate`() {
        val baseline = snapshot(100, 110, 20, State.OFF, State.OFF)
        val on = snapshot(200, 210, 20, State.ON, State.OFF)
        val off = snapshot(300, 310, 20, State.OFF, State.OFF)
        assertTrue(CallReview().accept(baseline).accept(on).accept(off).changes.isEmpty())
        val before = baseline.copy(apps = mapOf("test.app:20" to mapOf("android.permission.CAMERA" to false)))
        val after = on.copy(apps = mapOf("test.app:20" to mapOf("android.permission.CAMERA" to true)))
        assertTrue(CallReview().accept(before).accept(after).changes.isEmpty())
        assertEquals(listOf("android.permission.CAMERA"), mergeGrants(before, after, emptyList()).map { it.permission })
    }

    @Test fun `special grants also appear in the existing recent history without inventing unknown grants`() {
        val before = snapshot(100, 110, 20, State.OFF, State.UNKNOWN)
        val after = snapshot(200, 210, 20, State.ON, State.ON)
        assertEquals(
            listOf(GrantChange("test.app:20", SpecialAccess.ACCESSIBILITY.key, 100, 210)),
            mergeGrants(before, after, emptyList()),
        )
    }

    @Test fun `a temporarily unknown state does not erase a confirmed activation`() {
        val off = snapshot(100, 110, 20, State.OFF, State.OFF)
        val on = snapshot(200, 210, 20, State.ON, State.OFF)
        val unknown = snapshot(300, 310, 20, State.UNKNOWN, State.OFF)
        val verifiedAgain = snapshot(400, 410, 20, State.ON, State.OFF)
        val first = listOf(GrantChange("test.app:20", SpecialAccess.ACCESSIBILITY.key, 100, 210))
        val active = CallReview().accept(off).accept(on)
        assertTrue(active.accept(unknown).changes.isEmpty())
        assertEquals(first, active.accept(unknown).accept(verifiedAgain).changes)
        assertEquals(first, mergeGrants(on, unknown, first))
        assertEquals(first, mergeGrants(unknown, verifiedAgain, mergeGrants(on, unknown, first)))
        assertTrue(mergeGrants(on, unknown.copy(apps = emptyMap()), first).isEmpty())
        assertTrue(mergeGrants(on, snapshot(300, 310, 20, State.OFF, State.OFF), first).isEmpty())
    }

    private fun snapshot(started: Long, completed: Long, installed: Long, accessibility: State, admin: State) =
        GrantSnapshot(started, mapOf("test.app:$installed" to observedSpecialAccesses(
            app.evidence.copy(accessibility = accessibility, admin = admin),
        )), completed)
}
