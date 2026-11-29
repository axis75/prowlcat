package com.example.prowlcat

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.random.Random

/**
 * Renders the frames for the README animations (assembled into GIFs by tools/make_gifs.py).
 * Only runs on request:  ./gradlew testDebugUnitTest --tests '*ReadmeGifRender*' -PrenderGifs
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ReadmeGifRender {
    private val outRoot = File(System.getProperty("gifFramesDir") ?: "build/readme-frames")

    // ---------- a mock phone screen whose element tops are the ledges ----------
    private val sw = 360; private val sh = 600
    private val dp = 1.8f
    private val fps = 20
    private val cards = listOf(
        RectF(16f, 170f, 344f, 250f),     // wide card
        RectF(190f, 300f, 344f, 430f),    // right card
        RectF(16f, 330f, 176f, 430f),     // left card
        RectF(110f, 482f, 250f, 516f),    // button
    )
    private val navTop = 552f
    private val ledges = cards.map { Ledge(it.top, it.left, it.right) } +
        listOf(Ledge(navTop, 0f, sw.toFloat()), Ledge(22f, 0f, sw.toFloat()), Ledge(sh.toFloat(), 0f, sw.toFloat()))

    private val bg = Paint().apply { color = Color.rgb(0xF4, 0xF1, 0xEC) }
    private val status = Paint().apply { color = Color.rgb(0x20, 0x21, 0x24) }
    private val appBar = Paint().apply { color = Color.rgb(0x3D, 0x5A, 0x80) }
    private val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(28, 0, 0, 0) }
    private val textBar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0xD9, 0xD4, 0xCC) }
    private val textBarDark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0x9A, 0x94, 0x8C) }
    private val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0xE0, 0x7A, 0x5F) }
    private val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 19f; isFakeBoldText = true }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 11f }
    private val btnText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 14f; isFakeBoldText = true; textAlign = Paint.Align.CENTER }
    private val navLine = Paint().apply { color = Color.rgb(0xE2, 0xDE, 0xD8) }
    private val navIcon = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0xB5, 0xAE, 0xA4) }

    private fun drawScreen(c: Canvas) {
        c.drawRect(0f, 0f, sw.toFloat(), sh.toFloat(), bg)
        c.drawRect(0f, 0f, sw.toFloat(), 22f, status)
        c.drawText("9:41", 12f, 15f, small)
        c.drawRect(0f, 22f, sw.toFloat(), 70f, appBar)
        c.drawText("Notes", 18f, 53f, title)
        for ((i, r) in cards.withIndex()) {
            if (i == 3) {
                c.drawRoundRect(r, 17f, 17f, accent); c.drawText("Save", r.centerX(), r.centerY() + 5f, btnText)
                continue
            }
            c.drawRoundRect(RectF(r.left, r.top + 2f, r.right, r.bottom + 3f), 12f, 12f, shadow)
            c.drawRoundRect(r, 12f, 12f, white)
            c.drawRoundRect(RectF(r.left + 14f, r.top + 16f, r.left + 14f + (r.width() - 28f) * 0.6f, r.top + 26f), 5f, 5f, textBarDark)
            var y = r.top + 38f
            while (y < r.bottom - 14f) {
                c.drawRoundRect(RectF(r.left + 14f, y, r.right - 14f - ((y * 7) % 40), y + 7f), 3.5f, 3.5f, textBar); y += 16f
            }
        }
        c.drawRect(0f, navTop, sw.toFloat(), sh.toFloat(), white)
        c.drawRect(0f, navTop, sw.toFloat(), navTop + 1f, navLine)
        for (i in 0..2) c.drawCircle(sw * (i + 1) / 4f, navTop + 24f, 9f, navIcon)
    }

    // ---------- per-species scene, auto-picking the liveliest 10 s ----------

    private class FrameInfo(val pose: Pose, val special: Int, val propFalling: Boolean)

    private fun simulate(sp: Species, seed: Int, frames: Int, onFrame: (Int, PetBrain, PetPainter) -> Unit) {
        val brain = PetBrain(dp, sp, Random(seed))
        val painter = PetPainter.forSpecies(dp, brain, Random(seed + 1))
        brain.x = sw / 2f; brain.y = sh / 2f                     // spawns mid-screen, like the app
        brain.updateLedges(ledges, sw.toFloat(), sh.toFloat())
        val sub = 3; val dt = 1f / (fps * sub)
        for (f in 0 until frames) {
            repeat(sub) { brain.update(dt); painter.tick(dt) }
            onFrame(f, brain, painter)
        }
    }

    @Test fun speciesScenes() {
        assumeTrue(System.getProperty("renderGifs") == "true")
        val total = 300 * fps; val window = 10 * fps
        for ((i, sp) in Species.ALL.withIndex()) {
            // try several seeds and keep the liveliest 10 s window of any of them
            var seed = 0; var best = 0; var bestScore = -1e9
            for (k in 0 until 6) {
                val sd = 11 + i * 7 + k * 101
                val info = ArrayList<FrameInfo>(total)
                simulate(sp, sd, total) { _, b, _ -> info += FrameInfo(b.pose, b.special, b.prop?.state == PropState.FALLING) }
                // score each window: variety of poses/specials, jumps, knock-offs, pounces, catches; long naps are dull
                var start = 2 * fps
                while (start + window <= total) {
                    val w = info.subList(start, start + window)
                    val kinds = w.map { if (it.pose == Pose.SPECIAL) "s${it.special}" else it.pose.name }.toSet()
                    val score = kinds.size * 2.0 +
                        (if (w.any { it.pose == Pose.JUMP }) 3 else 0) +
                        (if (w.any { it.propFalling }) 4 else 0) +
                        (if (w.any { it.pose == Pose.PIN }) 8 else 0) +        // a pounce that lands
                        (if (w.any { it.pose == Pose.CARRY }) 8 else 0) +      // a caught ball
                        w.filter { it.pose == Pose.SPECIAL }.map { it.special }.toSet().size * 2.0 -
                        w.count { it.pose == Pose.SLEEP } / 25.0 - w.count { it.pose == Pose.SIT } / 40.0
                    if (score > bestScore) { bestScore = score; best = start; seed = sd }
                    start += fps / 2
                }
            }
            val dir = File(outRoot, sp.id).apply { deleteRecursively(); mkdirs() }
            val bmp = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
            simulate(sp, seed, best + window) { f, b, painter ->
                if (f < best) return@simulate
                drawScreen(c)
                b.prop?.let { painter.drawProp(c, it) }
                painter.drawPet(c)
                File(dir, "f%04d.png".format(f - best)).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            println("GIF ${sp.id}: seed $seed, window ${best / fps}s-${(best + window) / fps}s, score $bestScore")
        }
    }

    // ---------- lineup: every pet cycling through its party pieces ----------

    @Test fun lineup() {
        assumeTrue(System.getProperty("renderGifs") == "true")
        val d = 2.2f; val cellW = 190; val h = 300; val floorY = 160f; val seg = 2.4f; val lfps = 15
        val segFrames = (seg * lfps).toInt()
        val show = mapOf(
            "cat" to listOf(Pose.SIT to 0, Pose.SPECIAL to 0, Pose.SPECIAL to 1, Pose.KNOCK to 0, Pose.SLEEP to 0),
            "dog" to listOf(Pose.SPECIAL to 0, Pose.SPECIAL to 1, Pose.SPECIAL to 2, Pose.SPECIAL to 3, Pose.SLEEP to 0),
            "otter" to listOf(Pose.SIT to 0, Pose.SPECIAL to 0, Pose.SPECIAL to 1, Pose.SPECIAL to 2, Pose.SLEEP to 0),
            "owl" to listOf(Pose.SIT to 0, Pose.SPECIAL to 0, Pose.SPECIAL to 1, Pose.SPECIAL to 2, Pose.SLEEP to 0),
            "parrot" to listOf(Pose.SPECIAL to 0, Pose.SPECIAL to 1, Pose.SPECIAL to 2, Pose.SPECIAL to 3, Pose.SLEEP to 0),
        )
        val bmp = Bitmap.createBitmap(cellW * Species.ALL.size, h, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        val shelf = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0xD9, 0xCF, 0xC0) }
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0x8A, 0x80, 0x74); textSize = 13f; textAlign = Paint.Align.CENTER }
        val pets = Species.ALL.mapIndexed { i, sp ->
            val b = PetBrain(d, sp, Random(5 + i)); Triple(sp, b, PetPainter.forSpecies(d, b, Random(50 + i)))
        }
        val dir = File(outRoot, "lineup").apply { deleteRecursively(); mkdirs() }
        val frames = show.values.first().size * segFrames
        for (f in 0 until frames) {
            val t = f.toFloat() / lfps
            c.drawColor(Color.rgb(0xF4, 0xF1, 0xEC))
            for ((i, triple) in pets.withIndex()) {
                val (sp, b, painter) = triple
                val ox = i * cellW
                c.drawRoundRect(RectF(ox + 14f, floorY, ox + cellW - 14f, floorY + 10f), 5f, 5f, shelf)
                val k = (f / segFrames) % show.getValue(sp.id).size   // integer maths: no rounding at boundaries
                val (pose, s) = show.getValue(sp.id)[k]
                b.x = ox + cellW / 2f - (if (pose == Pose.KNOCK) 12f else 0f); b.y = floorY; b.facing = 1f
                b.debugSetPose(pose, (f % segFrames).toFloat() / lfps, s, seed = 3 + i)
                b.debugSetProp(if (pose == Pose.KNOCK) Prop(sp.knockProps[0], b.x + (sp.halfWidthDp + 2) * d, floorY) else null)
                painter.tick(1f / lfps)
                b.prop?.let { painter.drawProp(c, it) }
                painter.drawPet(c)
                c.drawText(sp.label, ox + cellW / 2f, h - 12f, label)   // below anything that hangs off the shelf
            }
            File(dir, "f%04d.png".format(f)).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        println("GIF lineup: $frames frames")
    }
}
