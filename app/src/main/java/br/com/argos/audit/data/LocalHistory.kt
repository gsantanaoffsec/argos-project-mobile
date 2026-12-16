package br.com.argos.audit.data

import android.content.Context
import androidx.core.content.edit
import br.com.argos.audit.domain.*
import org.json.JSONArray
import org.json.JSONObject

class LocalHistory(context: Context) {
    private val prefs = context.getSharedPreferences("permission_observations", Context.MODE_PRIVATE)

    data class Update(val changes: List<GrantChange>, val snapshot: GrantSnapshot, internal val contents: String)

    fun prepare(apps: List<AuditedApp>, started: Long, completed: Long): Update {
        val stored = runCatching { JSONObject(prefs.getString("history_v2", "{}").orEmpty()) }.getOrDefault(JSONObject())
        val observed = stored.optJSONObject("apps")
        val previous = observed?.let { data ->
            GrantSnapshot(stored.optLong("at"), data.keys().asSequence().associateWith { id ->
                val permissions = data.optJSONObject(id) ?: JSONObject()
                permissions.keys().asSequence().associateWith { permissions.optBoolean(it) }
            }, stored.optLong("completedAt"))
        }
        val rows = stored.optJSONArray("changes") ?: JSONArray()
        val changes = (0 until rows.length()).mapNotNull { index -> rows.optJSONObject(index)?.let {
            GrantChange(it.optString("app"), it.optString("permission"), it.optLong("after"), it.optLong("observedAt"))
        } }
        val current = GrantSnapshot(started, apps.associate { app ->
            app.snapshotKey to app.permissions.mapNotNull { permission ->
                permission.granted?.takeIf { permission.dangerous }?.let { permission.name to it }
            }.toMap() + observedSpecialAccesses(app.evidence)
        }, completed)
        val updated = mergeGrants(previous, current, changes)
        val changesJson = JSONArray()
        updated.forEach {
            changesJson.put(JSONObject().put("app", it.app).put("permission", it.permission)
                .put("after", it.after).put("observedAt", it.observedAt))
        }
        val data = JSONObject().put("at", started).put("completedAt", completed)
            .put("apps", JSONObject(current.apps)).put("changes", changesJson)
        return Update(updated, current, data.toString())
    }

    fun save(update: Update) {
        prefs.edit { remove("history"); putString("history_v2", update.contents) }
    }
}

// Include installation time so a reinstall does not inherit the previous app's history.
val AuditedApp.snapshotKey: String get() = "$id:$installedAt"
