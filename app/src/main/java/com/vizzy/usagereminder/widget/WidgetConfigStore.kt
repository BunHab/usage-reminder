package com.vizzy.usagereminder.widget

import android.content.Context
import androidx.core.content.edit

/**
 * Persists per-widget configuration. Every widget shares one provider; this is what lets a
 * single widget entry in the launcher picker cover 5-hour, weekly, both, and compact variants.
 */
class WidgetConfigStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(appWidgetId: Int): WidgetConfig = WidgetConfig(
        window = WidgetWindow.fromKey(prefs.getString(windowKey(appWidgetId), null)),
        ringCenter = CompactRingCenter.fromKey(prefs.getString(centerKey(appWidgetId), null)),
    )

    fun save(appWidgetId: Int, config: WidgetConfig) {
        prefs.edit {
            putString(windowKey(appWidgetId), config.window.key)
            putString(centerKey(appWidgetId), config.ringCenter.key)
        }
    }

    fun delete(appWidgetId: Int) {
        prefs.edit {
            remove(windowKey(appWidgetId))
            remove(centerKey(appWidgetId))
        }
    }

    private fun windowKey(appWidgetId: Int): String = "window_$appWidgetId"

    private fun centerKey(appWidgetId: Int): String = "ring_center_$appWidgetId"

    private companion object {
        const val PREFS_NAME = "widget_config"
    }
}
