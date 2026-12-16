package br.com.argos.audit.domain

import java.text.Normalizer

const val DAY_MS = 86_400_000L

enum class State { ON, OFF, DECLARED, UNKNOWN }
enum class Source { SYSTEM, STORE, REPORTED_STORE, LOCAL_FILE, OTHER, UNKNOWN }
enum class NameFlag { NONE, MIXED, LOOKALIKE }
enum class Level { LOW, MEDIUM, HIGH, CRITICAL }
enum class Signal(val points: Int) {
    LOCAL_FILE(2), INSTALLER_OTHER(1), INSTALLER_UNKNOWN(1), INSTALLER_UNVERIFIED_STORE(1), ACCESSIBILITY(2), ADMIN(2),
    OVERLAY_ON(2), OVERLAY_DECLARED(1), INSTALL_APPS_ON(2), INSTALL_APPS_DECLARED(1),
    BOOT(1), CAMERA_OR_MIC(1), MIXED_NAME(1), LOOKALIKE_NAME(2)
}
enum class Combination(val points: Int) {
    ACCESSIBILITY_AND_ADMIN(3), EXTERNAL_AND_ACCESSIBILITY(1), EXTERNAL_AND_ACCESSIBILITY_AND_OVERLAY(4)
}

data class Evidence(
    val source: Source = Source.SYSTEM,
    val accessibility: State = State.UNKNOWN,
    val admin: State = State.UNKNOWN,
    val overlay: State = State.UNKNOWN,
    val installApps: State = State.UNKNOWN,
    val bootRequested: Boolean = false,
    val cameraOrMicGranted: Boolean = false,
    val name: NameFlag = NameFlag.NONE,
)

data class PermissionEntry(val name: String, val granted: Boolean?, val dangerous: Boolean)
data class AuditedApp(
    val name: String,
    val id: String,
    val installer: String?,
    val installedAt: Long,
    val updatedAt: Long,
    val permissions: List<PermissionEntry>,
    val evidence: Evidence,
    val isSystem: Boolean = evidence.source == Source.SYSTEM,
) {
    val risk = assess(evidence)
}

data class Risk(val score: Int, val level: Level, val signals: List<Signal>, val combinations: List<Combination>)

fun assess(data: Evidence): Risk {
    val external = data.source != Source.SYSTEM && data.source != Source.STORE
    val signals = buildList {
        when (data.source) {
            Source.LOCAL_FILE -> add(Signal.LOCAL_FILE)
            Source.OTHER -> add(Signal.INSTALLER_OTHER)
            Source.UNKNOWN -> add(Signal.INSTALLER_UNKNOWN)
            Source.REPORTED_STORE -> add(Signal.INSTALLER_UNVERIFIED_STORE)
            else -> Unit
        }
        if (data.accessibility == State.ON) add(Signal.ACCESSIBILITY)
        if (data.admin == State.ON) add(Signal.ADMIN)
        if (data.overlay == State.ON) add(Signal.OVERLAY_ON)
        if (data.overlay == State.DECLARED) add(Signal.OVERLAY_DECLARED)
        if (data.installApps == State.ON) add(Signal.INSTALL_APPS_ON)
        if (data.installApps == State.DECLARED) add(Signal.INSTALL_APPS_DECLARED)
        if (data.bootRequested) add(Signal.BOOT)
        if (data.cameraOrMicGranted) add(Signal.CAMERA_OR_MIC)
        if (data.name == NameFlag.MIXED) add(Signal.MIXED_NAME)
        if (data.name == NameFlag.LOOKALIKE) add(Signal.LOOKALIKE_NAME)
    }
    val combinations = buildList {
        if (data.accessibility == State.ON && data.admin == State.ON) add(Combination.ACCESSIBILITY_AND_ADMIN)
        if (external && data.accessibility == State.ON) {
            add(if (data.overlay == State.ON) Combination.EXTERNAL_AND_ACCESSIBILITY_AND_OVERLAY
                else Combination.EXTERNAL_AND_ACCESSIBILITY)
        }
    }
    val score = signals.sumOf { it.points } + combinations.sumOf { it.points }
    val level = when {
        Combination.EXTERNAL_AND_ACCESSIBILITY_AND_OVERLAY in combinations ||
            (data.source == Source.LOCAL_FILE && Combination.ACCESSIBILITY_AND_ADMIN in combinations) -> Level.CRITICAL
        Combination.ACCESSIBILITY_AND_ADMIN in combinations ||
            (score >= 7 && (data.accessibility == State.ON || data.admin == State.ON)) -> Level.HIGH
        score >= 3 -> Level.MEDIUM
        else -> Level.LOW
    }
    return Risk(score, level, signals, combinations)
}

fun isRecent(time: Long, now: Long): Boolean = time > 0 && time <= now && now - time <= DAY_MS

private val lookalikes = "АВЕКМНОРСТУХІЈЅаеорсухіјѕӏԁΑΒΕΖΗΙΚΜΝΟΡΤΥΧαεικορτυχ"

fun nameFlag(label: String): NameFlag {
    val letters = Normalizer.normalize(label, Normalizer.Form.NFKC).filter(Char::isLetter)
    val hasLatin = letters.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.LATIN }
    val hasGreekOrCyrillic = letters.any {
        Character.UnicodeScript.of(it.code) in listOf(Character.UnicodeScript.CYRILLIC, Character.UnicodeScript.GREEK)
    }
    val resemblesLatin = letters.any { it in lookalikes }
    if (hasLatin && hasGreekOrCyrillic) return if (resemblesLatin) NameFlag.LOOKALIKE else NameFlag.MIXED
    if (letters.length >= 3 && letters.all { it in lookalikes }) return NameFlag.LOOKALIKE
    return NameFlag.NONE
}
