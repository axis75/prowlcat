package io.github.axis75.prowlcat

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Measures how far each species' ground poses actually draw above the feet and to the sides. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ExtentMeasureTest {
    @Test fun measure() {
        val dp = 4f; val size = 600; val cx = size / 2f; val fy = size * 0.7f
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val px = IntArray(size * size)
        for (sp in Species.ALL) {
            val brain = PetBrain(dp, sp); val painter = PetPainter.forSpecies(dp, brain)
            val poses = mutableListOf(Pose.SIT to 0, Pose.WALK to 0, Pose.RUN to 0, Pose.SLEEP to 0, Pose.CROUCH to 0)
            if (sp.knockProps.isNotEmpty()) poses += Pose.KNOCK to 0
            if (sp.pounces) { poses += Pose.STALK to 0; poses += Pose.PIN to 0 }
            if (sp.chasesBall) { poses += Pose.CHASE to 0; poses += Pose.CARRY to 0 }
            sp.specials.indices.forEach { poses += Pose.SPECIAL to it }
            val lines = mutableListOf<String>()
            var top = 0f; var side = 0f
            for ((pose, s) in poses) {
                if (sp.flies && pose == Pose.RUN) continue   // flyers fly instead
                var pTop = 0f; var pSide = 0f
                var t = 0f
                while (t < 3f) {
                    bmp.eraseColor(Color.TRANSPARENT)
                    brain.x = cx; brain.y = fy; brain.facing = 1f
                    brain.debugSetPose(pose, t, s, seed = 3)
                    painter.drawPet(c)
                    bmp.getPixels(px, 0, size, 0, 0, size, size)
                    for (i in px.indices) if ((px[i] ushr 24) > 40) {
                        val x = i % size; val y = i / size
                        pTop = maxOf(pTop, (fy - y) / dp); pSide = maxOf(pSide, kotlin.math.abs(x - cx) / dp)
                    }
                    t += 0.1f
                }
                // the parrot's speech bubble is allowed to stick out sideways (see Species.PARROT)
                val bubble = sp.id == "parrot" && pose == Pose.SPECIAL && sp.specials[s].name == "talk"
                if (bubble) pSide = 0f
                lines += "  ${pose.name.lowercase()}${if (pose == Pose.SPECIAL) "(" + sp.specials[s].name + ")" else ""}: top=${"%.1f".format(pTop)} side=${"%.1f".format(pSide)}"
                top = maxOf(top, pTop); side = maxOf(side, pSide)
            }
            println("EXTENT ${sp.id}: max top=${"%.1f".format(top)}dp (spec ${sp.topExtentDp}) max side=${"%.1f".format(side)}dp (spec ${sp.sideExtentDp})")
            lines.forEach { println("EXTENT $it") }
            assertTrue("${sp.id} draws ${top}dp above its feet, spec ${sp.topExtentDp}", top <= sp.topExtentDp)
            assertTrue("${sp.id} draws ${side}dp to the side, spec ${sp.sideExtentDp}", side <= sp.sideExtentDp)
        }
    }
}
