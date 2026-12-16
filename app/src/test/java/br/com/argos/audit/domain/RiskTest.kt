package br.com.argos.audit.domain

import org.junit.Assert.*
import org.junit.Test

class RiskTest {
    @Test fun `accessibility alone is not high risk`() {
        val result = assess(Evidence(accessibility = State.ON))
        assertEquals(Level.LOW, result.level)
        assertEquals(listOf(Signal.ACCESSIBILITY), result.signals)
    }

    @Test fun `unknown installer and enabled accessibility and overlay are critical`() {
        val result = assess(Evidence(source = Source.UNKNOWN, accessibility = State.ON, overlay = State.ON))
        assertEquals(Level.CRITICAL, result.level)
        assertTrue(result.combinations.isNotEmpty())
        assertTrue(Signal.INSTALLER_UNKNOWN in result.signals)
    }

    @Test fun `overlay declaration is not equivalent to active overlay`() {
        val result = assess(Evidence(source = Source.UNKNOWN, accessibility = State.ON, overlay = State.DECLARED))
        assertNotEquals(Level.CRITICAL, result.level)
        assertTrue(Signal.OVERLAY_DECLARED in result.signals)
    }

    @Test fun `store claim alone does not exclude a critical combination`() {
        val result = assess(Evidence(source = Source.REPORTED_STORE, accessibility = State.ON, overlay = State.ON))
        assertEquals(Level.CRITICAL, result.level)
        assertTrue(Signal.INSTALLER_UNVERIFIED_STORE in result.signals)
    }

    @Test fun `active administrator and accessibility deserve high risk even from a store`() {
        assertEquals(Level.HIGH, assess(Evidence(source = Source.STORE, accessibility = State.ON, admin = State.ON)).level)
    }

    @Test fun `a recent install is not a risk signal and uses an inclusive 24 hour boundary`() {
        val now = 172_800_000L
        assertTrue(isRecent(now - 86_400_000L, now))
        assertFalse(isRecent(now - 86_400_001L, now))
        assertFalse(isRecent(now + 1, now))
        assertFalse(isRecent(0, now))
        assertEquals(0, assess(Evidence()).score)
    }

    @Test fun `detects cross script lookalikes without flagging common bilingual labels`() {
        assertEquals(NameFlag.LOOKALIKE, nameFlag("Аuto Clicker")) // Cyrillic А
        assertEquals(NameFlag.LOOKALIKE, nameFlag("РауРаӏ")) // Cyrillic only
        assertEquals(NameFlag.MIXED, nameFlag("Argos Ж"))
        assertEquals(NameFlag.NONE, nameFlag("Câmera 便利"))
        assertEquals(NameFlag.NONE, nameFlag("Радио"))
    }
}
