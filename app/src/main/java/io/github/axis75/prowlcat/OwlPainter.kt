package io.github.axis75.prowlcat

import android.graphics.Canvas
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.sin

/**
 * Round little owl, drawn front-on. WALK is a hop, JUMP is flight, FALL is a flutter down.
 * Specials: 0 hoot, 1 big quizzical head tilts, 2 wing stretch.
 */
class OwlPainter(dp: Float, brain: PetBrain, rng: kotlin.random.Random = kotlin.random.Random.Default) : PetPainter(dp, brain, rng) {
    private val pBody = fill(Color.rgb(0x9A, 0x75, 0x52))
    private val pWing = fill(Color.rgb(0x7A, 0x5A, 0x3E))
    private val pFace = fill(Color.rgb(0xEA, 0xD8, 0xB4))
    private val pBelly = fill(Color.rgb(0xD8, 0xC0, 0x9A))
    private val pChevron = stroke(Color.rgb(0x8A, 0x6A, 0x4A), 0.9f)
    private val pBeak = fill(Color.rgb(0xE8, 0xA3, 0x3D))
    private val pFeet = stroke(Color.rgb(0xD8, 0x8F, 0x2A), 1.3f)
    private val pIris = fill(Color.rgb(0xF7, 0xC9, 0x48))
    private val pFeather = stroke(Color.rgb(0x5E, 0x44, 0x2E), 0.8f)
    private val hooPaint = android.graphics.Paint(notePaint).apply { color = Color.rgb(0x6A, 0x5A, 0x8A); textSize = 7f }

    override fun drawPose(c: Canvas, pose: Pose, t: Float) {
        when (pose) {
            Pose.WALK -> { c.translate(0f, -abs(sin(t * 8f)) * 5f); drawOwl(c, Eyes.OPEN) }
            Pose.CROUCH -> { c.scale(1.06f, 0.88f); drawOwl(c, Eyes.WIDE, wingAngle = 15f) }
            Pose.KNOCK, Pose.STALK, Pose.PIN, Pose.CHASE, Pose.CARRY -> drawOwl(c, Eyes.OPEN)   // (not used by the owl)
            Pose.RUN, Pose.JUMP -> drawOwl(c, Eyes.OPEN, wingAngle = sin(t * 16f) * 45f - 15f, flying = true)
            Pose.FALL -> drawOwl(c, Eyes.WIDE, wingAngle = sin(t * 22f) * 40f - 10f, flying = true)
            Pose.SIT -> {
                val p = t % 10f
                val look = if (p in 6f..8.5f) sin((p - 6f) / 2.5f * Math.PI.toFloat() * 2f) * 3.5f else 0f
                drawOwl(c, Eyes.OPEN, faceShift = look, tilt = if (p in 2f..3.5f) 12f * sin((p - 2f) / 1.5f * Math.PI.toFloat()) else 0f)
            }
            Pose.SLEEP -> {
                c.scale(1.08f, 0.96f)
                drawOwl(c, Eyes.SLEEPY, tuftDroop = 4f)
                floatText(c, "z", 12f, -34f, t, 3f, zPaint, rise = 14f)
            }
            Pose.SPECIAL -> when (brain.special) {
                0 -> {
                    val on = (t % 1.4f) < 0.6f
                    if (on) c.scale(1.05f, 1.04f)
                    drawOwl(c, Eyes.OPEN, beakOpen = on)
                    floatText(c, "hoo", 6f, -38f, t, 1.4f, hooPaint)
                }
                1 -> {
                    val p = (t % 3.2f) / 3.2f
                    drawOwl(c, Eyes.WIDE, tilt = 40f * sin(p * 2f * Math.PI.toFloat()), faceShift = 1.5f * sin(p * 4f * Math.PI.toFloat()))
                }
                else -> {
                    val side = if (((t / 2f).toInt() % 2) == 0) 1f else -1f
                    val ext = sin(((t % 2f) / 2f) * Math.PI.toFloat())
                    drawOwl(c, Eyes.HAPPY, stretchSide = side, stretch = ext)
                }
            }
        }
    }

    /** One wing hinged at the shoulder; angle < 0 is raised. */
    private fun wing(c: Canvas, side: Float, angle: Float, len: Float = 1f) {
        c.save()
        c.translate(side * 9f, -20f)
        c.scale(side * len, 1f)
        c.rotate(angle)
        path.reset()
        path.moveTo(0f, -1f)
        path.cubicTo(6f, -7f, 16f, -6f, 22f, -1f)
        path.cubicTo(16f, 2.5f, 8f, 6f, 0f, 5f)
        path.close()
        fillPath(c, path, pWing)
        c.drawLine(13f, -1.5f, 19f, -0.5f, pFeather); c.drawLine(11f, 1.2f, 17f, 1.3f, pFeather)
        c.restore()
    }

    private fun drawOwl(
        c: Canvas, eyes: Eyes, wingAngle: Float? = null, flying: Boolean = false, faceShift: Float = 0f,
        tilt: Float = 0f, beakOpen: Boolean = false, tuftDroop: Float = 0f, stretchSide: Float = 0f, stretch: Float = 0f,
    ) {
        // feet: three little toes each
        for (i in 0..1) {
            val fxp = if (i == 0) -4f else 4f
            val fy = if (flying) 2f else 0f
            c.drawLine(fxp, -2f + fy, fxp - 1.8f, 0f + fy, pFeet); c.drawLine(fxp, -2f + fy, fxp, 0.4f + fy, pFeet); c.drawLine(fxp, -2f + fy, fxp + 1.8f, 0f + fy, pFeet)
        }
        if (wingAngle != null) { wing(c, -1f, wingAngle); wing(c, 1f, wingAngle) }
        if (stretch > 0f) wing(c, stretchSide, 35f + 30f * stretch, len = 0.8f + 0.3f * stretch)

        // head part (tufts, face) tilts together
        c.save(); c.rotate(tilt, 0f, -20f)
        for (si in 0..1) {
            val s = if (si == 0) -1f else 1f
            path.reset()
            path.moveTo(s * 10.5f, -27f); path.lineTo(s * 12.5f, -37f + tuftDroop); path.lineTo(s * 5.5f, -30.5f); path.close()
            fillPath(c, path, pBody)
        }
        c.restore()

        oval(c, -12.5f, -34f, 12.5f, 0f, pBody)
        oval(c, -8f, -19f, 8f, -1.5f, pBelly, outline = false)
        for (k in 0 until CHEVRONS.size / 2) {
            val vx = CHEVRONS[2 * k]; val vy = CHEVRONS[2 * k + 1]
            path.reset(); path.moveTo(vx - 1.3f, vy); path.lineTo(vx, vy + 1.1f); path.lineTo(vx + 1.3f, vy); c.drawPath(path, pChevron)
        }
        if (wingAngle == null) {
            for (si in 0..1) {
            val s = if (si == 0) -1f else 1f
                if (stretch > 0f && s == stretchSide) continue
                oval(c, if (s < 0) -14f else 6.5f, -23f, if (s < 0) -6.5f else 14f, -4f, pWing)
            }
        }

        c.save(); c.rotate(tilt, 0f, -20f)
        val fs = faceShift
        circle(c, -4.9f + fs, -23f, 6.4f, pFace, outline = false); circle(c, 4.9f + fs, -23f, 6.4f, pFace, outline = false)
        val shut = eyes == Eyes.SLEEPY || (eyes != Eyes.HAPPY && blinking)
        for (si in 0..1) {
            val s = if (si == 0) -1f else 1f
            val ex = s * 4.9f + fs; val ey = -23.5f
            when {
                eyes == Eyes.HAPPY -> { path.reset(); path.moveTo(ex - 2.8f, ey + 1f); path.quadTo(ex, ey - 2.6f, ex + 2.8f, ey + 1f); c.drawPath(path, pEyeLine) }
                shut -> { path.reset(); path.moveTo(ex - 2.8f, ey - 0.5f); path.quadTo(ex, ey + 2.2f, ex + 2.8f, ey - 0.5f); c.drawPath(path, pEyeLine) }
                else -> {
                    circle(c, ex, ey, 4.3f, pIris)
                    c.drawCircle(ex, ey, if (eyes == Eyes.WIDE) 3f else 2.4f, pEye)
                    c.drawCircle(ex + 1.2f, ey - 1.4f, 1f, pShine)
                    c.drawCircle(ex - 1f, ey + 1.2f, 0.45f, pShine)
                }
            }
        }
        blush(c, fs, -19.8f, gap = 8.4f)
        path.reset()
        if (beakOpen) {
            path.moveTo(fs - 1.6f, -20.2f); path.lineTo(fs + 1.6f, -20.2f); path.lineTo(fs, -18.2f); path.close()
            path2.reset(); path2.moveTo(fs - 1.3f, -17.4f); path2.lineTo(fs + 1.3f, -17.4f); path2.lineTo(fs, -15.6f); path2.close()
            fillPath(c, path2, pBeak)
        } else {
            path.moveTo(fs - 1.6f, -20.2f); path.lineTo(fs + 1.6f, -20.2f); path.lineTo(fs, -16.2f); path.close()
        }
        fillPath(c, path, pBeak)
        c.restore()
    }

    companion object {
        /** Belly chevron positions as x, y pairs. */
        private val CHEVRONS = floatArrayOf(-3f, -15f, 3f, -15f, 0f, -11f, -3.5f, -7f, 3.5f, -7f)
    }
}
