package io.github.axis75.prowlcat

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
        val minutes = 30L
        for (sp in Species.ALL) {
            val e = PetEngine(ctx, wm, dp, sp, onTap = {}, onLongPress = {})
            e.brain.x = 500f
            e.attach()
            e.setLedges(ledges, w, h, "")
            e.start()
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMinutes(minutes))
            e.detach()
            val fps = e.frames.toDouble() / (minutes * 60)
            println("EFFICIENCY ${sp.id} over ${minutes}min: avgFps=${"%.1f".format(fps)} " +
                "petWindowMoves/min=${e.petMoves / minutes} propWindowMoves/min=${e.propMoves / minutes} hitMoves/min=${e.hitMoves / minutes} tightFrames=${"%.3f".format(e.tightShare * 100)}% avgHandoff=${e.avgHandoffMs}ms")
            // the pre-V1 design drew every vsync: 120 fps here
            assertTrue("${sp.id} avg fps too high: $fps", fps < 40)
            assertTrue("${sp.id} pet too close to pane edge in ${e.tightShare * 100}% of frames", e.tightShare < 0.01)
        }
    }
}
