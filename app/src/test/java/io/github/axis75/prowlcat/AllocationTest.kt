package io.github.axis75.prowlcat

import android.graphics.Bitmap
import android.graphics.Canvas
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.random.Random

/** Bytes allocated per frame by the brain and by the painters (JVM measurement; relative numbers matter). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AllocationTest {
    // Android's compile-time class library lacks java.lang.management; the tests run on a full JVM, so use reflection.
    private val mx = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)
    private val getAllocated = Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType)
    private fun allocated() = getAllocated.invoke(mx, Thread.currentThread().id) as Long

    @Test fun bytesPerFrame() {
        val dp = 2.75f; val w = 1080f; val h = 2400f
        val ledges = listOf(Ledge(300f, 0f, w), Ledge(900f, 100f, 700f), Ledge(1400f, 400f, 1000f), Ledge(h, 0f, w))
        val bmp = Bitmap.createBitmap(800, 800, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        for (sp in Species.ALL) {
            val b = PetBrain(dp, sp, Random(1)); b.x = 500f; b.y = 0f
            b.updateLedges(ledges, w, h)
            repeat(600) { b.update(1 / 60f) }                       // warm-up
            val frames = 60 * 600
            var falling = 0
            val a0 = allocated()
            repeat(frames) { b.update(1 / 60f); if (b.pose == Pose.FALL || b.prop?.state == PropState.FALLING) falling++ }
            val brainBytes = (allocated() - a0).toDouble() / frames

            // painter: every pose and special, cycling pose on every draw. Note: the parrot shows ~400 B/draw here
            // only because switching text effects every draw thrashes Robolectric's small text-layout cache;
            // drawn pose-by-pose (as in the app), every parrot pose measures 0-9 B/draw.
            val pb = PetBrain(dp, sp, Random(2)); val painter = PetPainter.forSpecies(dp, pb, Random(3))
            val poses = Pose.values().filter { it != Pose.KNOCK || sp.knockProps.isNotEmpty() }
            repeat(50) { for (p in poses) { pb.x = 400f; pb.y = 500f; pb.debugSetPose(p, 0.3f); painter.drawPet(c) } }  // warm-up
            var draws = 0
            val p0 = allocated()
            repeat(300) { i ->
                for (p in poses) {
                    val sCount = if (p == Pose.SPECIAL) sp.specials.size else 1
                    for (s in 0 until sCount) { pb.debugSetPose(p, i * 0.05f, s, seed = 1); painter.drawPet(c); draws++ }
                }
            }
            val drawBytes = (allocated() - p0).toDouble() / draws
            println("ALLOC ${sp.id}: brain ${"%.1f".format(brainBytes)} B/frame (falling in $falling of $frames frames)  painter ${"%.0f".format(drawBytes)} B/draw")
        }
    }
}
