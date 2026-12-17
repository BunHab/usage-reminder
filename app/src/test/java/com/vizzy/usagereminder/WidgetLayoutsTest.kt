package com.vizzy.usagereminder

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * RemoteViews only allows views annotated with @RemoteView (LinearLayout, FrameLayout, TextView,
 * ImageView, ...). Plain `<View>` spacers/dividers look fine in previews but crash with
 * "Class not allowed to be inflated android.view.View" on the launcher, so guard every widget
 * layout here.
 */
class WidgetLayoutsTest {
    private val allowedTags = setOf("LinearLayout", "FrameLayout", "TextView", "ImageView")

    @Test
    fun widgetLayoutsOnlyUseRemoteViewsAllowedViews() {
        val layoutDir = findLayoutsDir()
        val widgetLayouts = layoutDir
            .listFiles { file -> file.name.startsWith("widget_") && file.name.endsWith(".xml") }
            ?.sortedBy { it.name }
            .orEmpty()
        assertTrue("No widget layouts found in $layoutDir", widgetLayouts.isNotEmpty())

        val tagPattern = Regex("<([A-Za-z][A-Za-z0-9_.]*)")
        val commentPattern = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
        for (file in widgetLayouts) {
            val xml = file.readText().replace(commentPattern, "")
            val tags = tagPattern.findAll(xml)
                .map { it.groupValues[1] }
                .filterNot { it == "xml" }
                .toSet()
            val unsupported = tags - allowedTags
            assertTrue(
                "${file.name} uses views that RemoteViews cannot inflate: $unsupported",
                unsupported.isEmpty(),
            )
        }
    }

    private fun findLayoutsDir(): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val nested = File(dir, "app/src/main/res/layout")
            if (nested.isDirectory) return nested
            val module = File(dir, "src/main/res/layout")
            if (module.isDirectory) return module
            dir = dir.parentFile
        }
        error("Could not locate res/layout from ${File("").absolutePath}")
    }
}
