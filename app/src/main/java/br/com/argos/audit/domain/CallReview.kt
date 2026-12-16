package br.com.argos.audit.domain

enum class SpecialAccess(val key: String, val state: (Evidence) -> State) {
    ACCESSIBILITY("special:accessibility", Evidence::accessibility),
    DEVICE_ADMIN("special:device-admin", Evidence::admin);

    companion object {
        fun fromKey(key: String): SpecialAccess? = entries.firstOrNull { it.key == key }
    }
}

fun observedSpecialAccesses(evidence: Evidence): Map<String, Boolean> = buildMap {
    SpecialAccess.entries.forEach { access ->
        when (access.state(evidence)) {
            State.ON -> put(access.key, true)
            State.OFF -> put(access.key, false)
            State.DECLARED, State.UNKNOWN -> Unit
        }
    }
}

data class CallReview(
    val baseline: GrantSnapshot? = null,
    val changes: List<GrantChange> = emptyList(),
    private val retained: List<GrantChange> = emptyList(),
) {
    fun accept(current: GrantSnapshot): CallReview {
        val special = current.copy(apps = current.apps.mapValues { (_, accesses) ->
            accesses.filterKeys { SpecialAccess.fromKey(it) != null }
        })
        val initial = baseline ?: return CallReview(baseline = special)
        val firstObserved = retained.filter(special::canRetain).associateBy { it.app to it.permission }.toMutableMap()
        for (change in observedGrants(initial, special)) {
            firstObserved.putIfAbsent(change.app to change.permission, change)
        }
        val remembered = firstObserved.values.sortedByDescending { it.observedAt }
        return copy(changes = remembered.filter(special::isActive), retained = remembered)
    }
}
