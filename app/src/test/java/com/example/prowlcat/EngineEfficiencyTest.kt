package com.example.prowlcat

import android.view.WindowManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowLooper
import java.time.Duration

/** Runs the real engine (windows + adaptive frame loop) for 30 simulated minutes on a 120 Hz "display". */
@RunWith(RobolectricTestRunner::class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [34])
class EngineEfficiencyTest {
    @Test fun frameAndWindowBudget() {
        ShadowChoreographer.setFrameDelay(Duration.ofNanos(8_333_333))   // 120 Hz vsync
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val wm = ctx.getSystemService(WindowManager::class.java)
        val dp = 2.75f; val w = 1080f; val h = 2400f
        val ledges = listOf(Ledge(300f, 0f, w), Ledge(900f, 100f, 700f), Ledge(1400f, 400f, 1000f), Ledge(h, 0f, w))
        val e = CatEngine(ctx, wm, dp, onTap = {}, onLongPress = {})
        e.brain.x = 500f
        e.attach()
        e.setLedges(ledges, w, h, "")
        e.start()
        val minutes = 30L
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMinutes(minutes))
        val secs = minutes * 60
        val fps = e.frames.toDouble() / secs
        println("EFFICIENCY over ${minutes}min: frames=${e.frames} avgFps=${"%.1f".format(fps)} " +
            "catWindowMoves/min=${e.catMoves / minutes} propWindowMoves/min=${e.propMoves / minutes} hitMoves/min=${e.hitMoves / minutes}")
        // the old design drew every vsync: 120 fps here, plus ~1 window move every 2 frames while walking
        assertTrue("avg fps too high: $fps", fps < 35)
    }
}
