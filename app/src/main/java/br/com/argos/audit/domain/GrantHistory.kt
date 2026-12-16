package br.com.argos.audit.domain

data class GrantSnapshot(val at: Long, val apps: Map<String, Map<String, Boolean>>, val completedAt: Long = at)
data class GrantChange(val app: String, val permission: String, val after: Long, val observedAt: Long)

fun GrantSnapshot.isActive(change: GrantChange): Boolean = apps[change.app]?.get(change.permission) == true

internal fun GrantSnapshot.canRetain(change: GrantChange): Boolean {
    val accesses = apps[change.app] ?: return false
    return when (accesses[change.permission]) {
        true -> true
        false -> false
        null -> SpecialAccess.fromKey(change.permission) != null
    }
}

fun mergeGrants(previous: GrantSnapshot?, current: GrantSnapshot, saved: List<GrantChange>): List<GrantChange> {
    val changes = saved.filter {
        isRecent(it.after, current.completedAt) && current.canRetain(it)
    }.associateBy { it.app to it.permission }.toMutableMap()
    if (previous != null && isRecent(previous.at, current.completedAt)) {
        for (change in observedGrants(previous, current)) changes[change.app to change.permission] = change
    }
    return changes.values.sortedByDescending { it.observedAt }
}

internal fun observedGrants(previous: GrantSnapshot, current: GrantSnapshot): List<GrantChange> {
    if (previous.completedAt > current.at || previous.at >= current.completedAt) return emptyList()
    return buildList {
        current.apps.forEach { (app, permissions) ->
            permissions.forEach { (permission, granted) ->
                if (granted && previous.apps[app]?.get(permission) == false) {
                    add(GrantChange(app, permission, previous.at, current.completedAt))
                }
            }
        }
    }
}
