package io.github.axis75.prowlcat

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Renders every pose of every species to PNGs (one sheet per species) for visual checking. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PetRenderPreview {
    @Test fun renderAllSpecies() {
        val dir = File(System.getProperty("previewDir") ?: "build/previews").also { it.mkdirs() }
        for (sp in Species.ALL) {
            val frames = mutableListOf(
                Triple(Pose.SIT, 1f, 0), Triple(Pose.WALK, 0.1f, 0), Triple(Pose.WALK, 0.25f, 0), Triple(Pose.RUN, 0.07f, 0),
                Triple(Pose.CROUCH, 0.1f, 0), Triple(Pose.JUMP, 0.13f, 0), Triple(Pose.FALL, 0.05f, 0), Triple(Pose.SLEEP, 0.5f, 0),
            )
            if (sp.flies) { frames += Triple(Pose.JUMP, 0.0f, 0); frames += Triple(Pose.JUMP, 0.1f, 0); frames += Triple(Pose.JUMP, 0.2f, 0) }
            if (sp.knockProps.isNotEmpty()) frames += Triple(Pose.KNOCK, 0.3f, 0)
            if (sp.pounces) { frames += Triple(Pose.STALK, 0.2f, 0); frames += Triple(Pose.PIN, 0.3f, 0) }
            if (sp.chasesBall) { frames += Triple(Pose.CHASE, 0.1f, 0); frames += Triple(Pose.CARRY, 0.4f, 0) }
            sp.specials.indices.forEach { i -> frames += Triple(Pose.SPECIAL, 0.3f, i); frames += Triple(Pose.SPECIAL, 1.1f, i) }
            render(sp, frames, File(dir, "preview-${sp.id}.png"))
        }
    }

    private fun render(sp: Species, frames: List<Triple<Pose, Float, Int>>, out: File) {
        val dp = 4f
        val cell = (80 * dp).toInt()
        val cols = 4; val rows = (frames.size + cols - 1) / cols
        val bmp = Bitmap.createBitmap(cell * cols, cell * rows, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        val floor = Paint().apply { color = Color.rgb(120, 120, 220); strokeWidth = 2f }
        val label = Paint().apply { color = Color.GRAY; textSize = 22f }
        val brain = PetBrain(dp, sp); val painter = PetPainter.forSpecies(dp, brain)
        frames.forEachIndexed { i, (p, t, s) ->
            val ox = (i % cols) * cell; val oy = (i / cols) * cell
            val fy = oy + cell * 0.68f
            val knock = p == Pose.KNOCK
            c.drawLine(ox + 10f, fy, if (knock) ox + cell / 2f + (sp.halfWidthDp + 12) * dp else ox + cell - 10f, fy, floor)
            brain.x = ox + cell / 2f; brain.y = fy; brain.facing = 1f
            brain.debugSetPose(p, t, s, seed = i)
            brain.debugSetProp(when {
                knock -> Prop(sp.knockProps[0], brain.x + (sp.halfWidthDp + 2) * dp, fy)
                p == Pose.STALK -> Prop(Species.PROP_MOUSE, brain.x + 42 * dp, fy).also { it.dir = -1f }
                p == Pose.PIN -> Prop(Species.PROP_MOUSE, brain.x + 20 * dp, fy).also { it.dir = -1f }
                p == Pose.CHASE -> Prop(Species.PROP_BALL, brain.x + 34 * dp, fy).also { it.rot = 40f }
                p == Pose.CARRY -> Prop(Species.PROP_BALL, brain.x, fy).also { it.state = PropState.HELD }
                else -> null
            })
            brain.prop?.let { painter.drawProp(c, it) }
            painter.drawPet(c)
            c.drawText(if (p == Pose.SPECIAL) sp.specials[s].name else p.name.lowercase(), ox + 8f, oy + 26f, label)
        }
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("wrote ${out.absolutePath}")
    }
}
