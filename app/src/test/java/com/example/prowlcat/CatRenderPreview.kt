package com.example.prowlcat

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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class CatRenderPreview {
    @Test fun renderPoses() {
        val dp = 4f
        val poses = listOf(Pose.SIT to 1f, Pose.SIT to 5f, Pose.WALK to 0.1f, Pose.RUN to 0.05f,
            Pose.RUN to 0.12f, Pose.CROUCH to 0.1f, Pose.JUMP to 0.2f, Pose.SLEEP to 0.5f,
            Pose.KNEAD to 0.3f, Pose.BAT to 0.22f, Pose.KNOCK to 0.3f, Pose.KNOCK to 0.95f)
        val cell = (80 * dp).toInt()
        val bmp = Bitmap.createBitmap(cell * 4, cell * 3, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        val floor = Paint().apply { color = Color.rgb(120, 120, 220); strokeWidth = 2f }
        val brain = CatBrain(dp); val painter = CatPainter(dp, brain)
        poses.forEachIndexed { i, (p, t) ->
            val ox = (i % 4) * cell; val oy = (i / 4) * cell
            val fy = oy + cell * 0.78f
            val knock = p == Pose.KNOCK
            // for the knock-off frames the ledge ends just past the prop
            c.drawLine(ox + 10f, fy, if (knock) ox + cell / 2f + 32 * dp else ox + cell - 10f, fy, floor)
            brain.x = ox + cell / 2f; brain.y = fy; brain.facing = 1f
            brain.debugSetPose(p, t)
            brain.debugSetProp(if (knock) Prop(i % 3, brain.x + 24 * dp, fy) else null)
            brain.prop?.let { painter.drawProp(c, it) }
            painter.drawCat(c)
        }
        val out = File(System.getProperty("previewDir") ?: "build/cat-preview.png")
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("wrote ${out.absolutePath}")
    }
}
