package io.github.axis75.prowlcat

import android.graphics.Insets
import android.view.WindowInsets
import android.widget.ScrollView
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The settings screen keeps its content clear of the status and navigation bars (Android 15 edge-to-edge). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainActivityInsetsTest {
    @Test fun contentIsPaddedByTheSystemBars() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val scroll = activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0) as ScrollView
        val insets = WindowInsets.Builder()
            .setInsets(WindowInsets.Type.statusBars(), Insets.of(0, 96, 0, 0))
            .setInsets(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, 48))
            .build()
        scroll.dispatchApplyWindowInsets(insets)
        assertEquals("scroll view should start below the status bar", 96, scroll.paddingTop)
        val root = scroll.getChildAt(0)
        val pad = (20 * activity.resources.displayMetrics.density).toInt()
        assertEquals("content end should clear the navigation bar", pad + 48, root.paddingBottom)
        // the first child is our own title, so nothing important sits under a system title bar
        val title = (root as android.view.ViewGroup).getChildAt(0) as android.widget.TextView
        assertEquals("ProwlCat", title.text.toString())
        assertEquals("no system title bar", null, activity.actionBar)
    }
}
