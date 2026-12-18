package com.vizzy.usagereminder.data

import android.content.Context
import org.json.JSONObject

class UsageStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    fun load(): UsageSnapshot = synchronized(lock) { read() }

    fun update(transform: (UsageSnapshot) -> UsageSnapshot): UsageSnapshot = synchronized(lock) {
        val next = transform(read())
        write(next)
        next
    }

    private fun read(): UsageSnapshot {
        val raw = prefs.getString(KEY_SNAPSHOT, null) ?: return UsageSnapshot()
        return try {
            snapshotFromJson(JSONObject(raw))
        } catch (_: Exception) {
            UsageSnapshot()
        }
    }

    private fun write(snapshot: UsageSnapshot) {
        prefs.edit().putString(KEY_SNAPSHOT, snapshotToJson(snapshot).toString()).apply()
    }

    private fun snapshotToJson(s: UsageSnapshot): JSONObject = JSONObject().apply {
        s.planType?.let { put("planType", it) }
        s.email?.let { put("email", it) }
        s.resetCredits?.let { put("resetCredits", it) }
        s.lastUpdatedAtMs?.let { put("lastUpdatedAtMs", it) }
        s.lastError?.let { put("lastError", it) }
        val windowsJson = JSONObject()
        s.windows.forEach { (kind, w) ->
            val o = JSONObject()
            w.usedPercent?.let { o.put("usedPercent", it) }
            w.resetAtMs?.let { o.put("resetAtMs", it) }
            w.notifiedResetAtMs?.let { o.put("notifiedResetAtMs", it) }
            o.put("hitLimit", w.hitLimit)
            o.put("hasUsage", w.hasUsage)
            windowsJson.put(kind.key, o)
        }
        put("windows", windowsJson)
    }

    private fun snapshotFromJson(o: JSONObject): UsageSnapshot {
        val windows = LinkedHashMap<WindowKind, WindowState>()
        val windowsJson = o.optJSONObject("windows")
        if (windowsJson != null) {
            for (kind in WindowKind.entries) {
                val w = windowsJson.optJSONObject(kind.key) ?: continue
                val usedPercent = w.intOrNull("usedPercent")
                val hitLimit = w.optBoolean("hitLimit", false)
                windows[kind] = WindowState(
                    kind = kind,
                    usedPercent = usedPercent,
                    resetAtMs = w.longOrNull("resetAtMs"),
                    notifiedResetAtMs = w.longOrNull("notifiedResetAtMs"),
                    hitLimit = hitLimit,
                    hasUsage = w.optBoolean("hasUsage", (usedPercent ?: 0) > 0 || hitLimit),
                )
            }
        }
        return UsageSnapshot(
            planType = o.optStringOrNull("planType"),
            email = o.optStringOrNull("email"),
            windows = windows,
            resetCredits = o.intOrNull("resetCredits"),
            lastUpdatedAtMs = o.longOrNull("lastUpdatedAtMs"),
            lastError = o.optStringOrNull("lastError"),
        )
    }

    private companion object {
        const val PREFS_NAME = "usage_state"
        const val KEY_SNAPSHOT = "snapshot"
    }
}
