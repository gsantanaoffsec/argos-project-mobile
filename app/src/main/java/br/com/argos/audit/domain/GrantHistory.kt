package br.com.argos.audit.domain

data class GrantSnapshot(val at: Long, val apps: Map<String, Map<String, Boolean>>, val completedAt: Long = at)
data class GrantChange(val app: String, val permission: String, val after: Long, val observedAt: Long)

fun mergeGrants(previous: GrantSnapshot?, current: GrantSnapshot, saved: List<GrantChange>): List<GrantChange> {
    val changes = saved.filter {
        isRecent(it.after, current.completedAt) && current.apps[it.app]?.get(it.permission) == true
    }.associateBy { it.app to it.permission }.toMutableMap()
    if (previous != null && isRecent(previous.at, current.completedAt) && previous.completedAt <= current.at) {
        current.apps.forEach { (app, permissions) ->
            permissions.forEach { (permission, granted) ->
                if (granted && previous.apps[app]?.get(permission) == false) {
                    changes[app to permission] = GrantChange(app, permission, previous.at, current.completedAt)
                }
            }
        }
    }
    return changes.values.sortedByDescending { it.observedAt }
}
