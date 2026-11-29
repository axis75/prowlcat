package io.github.axis75.prowlcat

import android.graphics.Canvas
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * River otter: long, low body, thick tapering tail, sits up like a sentry and sleeps on its back.
 * RUN is a belly slide. Specials: 0 juggle a pebble, 1 groom face, 2 crack a shell on its tummy.
 */
class OtterPainter(dp: Float, brain: PetBrain, rng: kotlin.random.Random = kotlin.random.Random.Default) : PetPainter(dp, brain, rng) {
    private val cFur = Color.rgb(0x8E, 0x5F, 0x3D)
    private val cDark = Color.rgb(0x6A, 0x43, 0x29)
    private val pFur = fill(cFur)
    private val pDark = fill(cDark)
    private val pFace = fill(Color.rgb(0xF1, 0xDC, 0xC0))
    private val pNoseDark = fill(Color.rgb(0x3A, 0x2A, 0x22))
    private val pLegLine = stroke(cLine, 7f)
    private val pLegFur = stroke(cFur, 4.2f)
    private val pPebble = fill(Color.rgb(0x9A, 0xA0, 0xA6))
    private val pShell = fill(Color.rgb(0xF4, 0xC7, 0xB8))
    private val pShellLine = stroke(Color.rgb(0xC8, 0x8E, 0x7E), 0.7f)
    private val tokPaint = android.graphics.Paint(notePaint).apply { color = Color.rgb(0x80, 0x80, 0x80); textSize = 6f }

    override fun drawPose(c: Canvas, pose: Pose, t: Float) {
        when (pose) {
            Pose.WALK -> drawStanding(c, walkPhase = t * 11f)
            Pose.CROUCH, Pose.KNOCK -> drawStanding(c, crouch = 3f)
            Pose.RUN -> drawSlide(c, t)
            Pose.JUMP -> { c.rotate(-25f + 50f * brain.jumpProgress(), 0f, -8f); drawDive(c) }
            Pose.FALL -> drawDive(c)
            Pose.SIT -> drawSentry(c, t, look = if ((t % 7f) in 3f..5f) 9f * sin(((t % 7f) - 3f) / 2f * Math.PI.toFloat()) else 0f)
            Pose.SLEEP -> drawOnBack(c, t, sleeping = true)
            Pose.SPECIAL -> when (brain.special) {
                0 -> drawJuggle(c, t)
                1 -> drawGroom(c, t)
                else -> drawOnBack(c, t, sleeping = false)
            }
            // cat / dog behaviours; not used by the otter
            Pose.STALK -> drawStanding(c, walkPhase = t * 6f, crouch = 2f)
            Pose.PIN -> drawStanding(c, crouch = 3f)
            Pose.CHASE -> drawSlide(c, t)
            Pose.CARRY -> drawSentry(c, t, 0f)
        }
    }

    private fun leg(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float) {
        c.drawLine(x0, y0, x1, y1, pLegLine); c.drawLine(x0, y0, x1, y1, pLegFur)
        oval(c, x1 - 2.6f, y1 - 2f, x1 + 2.6f, y1 + 1.2f, pDark)
    }

    /** Thick tail tapering from a base at (x, y) to a tip at (tx, ty). */
    private fun tail(c: Canvas, x: Float, y: Float, tx: Float, ty: Float, thick: Float = 4f) {
        path.reset()
        path.moveTo(x, y - thick)
        path.quadTo((x + tx) / 2, y - thick * 0.6f + (ty - y) * 0.3f, tx, ty)
        path.quadTo((x + tx) / 2, y + thick * 0.9f + (ty - y) * 0.6f, x, y + thick)
        path.close()
        fillPath(c, path, pFur)
    }

    private fun head(c: Canvas, hx: Float, hy: Float, eyes: Eyes, tilt: Float = 0f) {
        c.save(); c.rotate(tilt, hx, hy)
        circle(c, hx - 9.5f, hy - 6.5f, 3f, pFur); circle(c, hx + 9.5f, hy - 6.5f, 3f, pFur)
        circle(c, hx - 9.5f, hy - 6.5f, 1.5f, pDark, outline = false); circle(c, hx + 9.5f, hy - 6.5f, 1.5f, pDark, outline = false)
        oval(c, hx - 11.5f, hy - 9.5f, hx + 11.5f, hy + 9f, pFur)
        val fx = hx + 0.5f
        oval(c, fx - 8.2f, hy - 1.5f, fx + 8.2f, hy + 8.8f, pFace, outline = false)    // pale muzzle and cheeks
        eyes(c, fx, hy - 3f, eyes, gap = 5.4f, size = 0.85f)
        oval(c, fx - 2.8f, hy + 0.4f, fx + 2.8f, hy + 3.3f, pNoseDark, outline = false)
        c.drawCircle(fx - 1f, hy + 1.1f, 0.55f, pShine)
        omegaMouth(c, fx, hy + 4.4f, 2.2f)
        blush(c, fx, hy + 2.4f, gap = 7.8f)
        for (i in 0..1) {
            val s = if (i == 0) -1f else 1f
            c.drawLine(fx + s * 4.5f, hy + 3.5f, fx + s * 14f, hy + 1.5f, pWhisker)
            c.drawLine(fx + s * 4.5f, hy + 4.5f, fx + s * 14.5f, hy + 4.5f, pWhisker)
            c.drawLine(fx + s * 4.5f, hy + 5.5f, fx + s * 13.5f, hy + 7.5f, pWhisker)
        }
        c.restore()
    }

    private fun drawStanding(c: Canvas, walkPhase: Float? = null, crouch: Float = 0f) {
        val by = -9f + crouch
        val swing = walkPhase?.let { sin(it) * 3f } ?: 0f
        c.save()
        walkPhase?.let { c.rotate(sin(it) * 3f, 0f, by) }      // waddle
        leg(c, 8f, by + 2f, 8f - swing, -1.6f)
        leg(c, -12f, by + 2f, -12f + swing, -1.6f)
        tail(c, -18f, by + 1f, -36f, by + 7f + crouch * 0.3f)
        oval(c, -21f, by - 7f, 15f, by + 6.5f, pFur)
        oval(c, -12f, by + 1.2f, 10f, by + 6f, pFace, outline = false)
        leg(c, 10f, by + 3f, 10f + swing, -1.6f)
        leg(c, -14f, by + 3f, -14f - swing, -1.6f)
        head(c, 17f, by - 6f, Eyes.OPEN)
        c.restore()
    }

    /** Belly slide: flat out, front paws tucked, speed lines behind. */
    private fun drawSlide(c: Canvas, t: Float) {
        for (i in 0..2) {
            val y = -8f + i * 3.5f; val j = ((t * 9f + i * 0.37f) % 1f) * 4f
            c.drawLine(-46f + j, y, -39f + j, y, pSpeed)
        }
        tail(c, -21f, -5f, -40f, -3f, thick = 3.6f)
        leg(c, -18f, -4f, -27f, -2.5f)
        oval(c, -23f, -11f, 17f, 0f, pFur)
        oval(c, 3f, -3.6f, 10f, 0.2f, pDark)
        head(c, 19f, -9f, Eyes.HAPPY, tilt = -6f)
    }

    private fun drawDive(c: Canvas) {
        val by = -11f
        leg(c, 9f, by + 2f, 18f, by + 3f)
        leg(c, -12f, by + 2f, -22f, by + 4f)
        tail(c, -19f, by, -38f, by - 1f)
        oval(c, -21f, by - 6.5f, 15f, by + 6.5f, pFur)
        oval(c, -12f, by + 1f, 10f, by + 6f, pFace, outline = false)
        head(c, 18f, by - 5f, Eyes.WIDE)
    }

    /** Sitting up on the hind legs, front paws held together on the chest. */
    private fun drawSentryBody(c: Canvas) {
        tail(c, -5f, -3f, -25f, -1f, thick = 3.8f)
        oval(c, -9f, -31f, 9f, 0f, pFur)
        oval(c, -5.5f, -27f, 6.5f, -3f, pFace, outline = false)
        oval(c, -8f, -2.6f, -1f, 0.6f, pDark); oval(c, 1.5f, -2.6f, 8.5f, 0.6f, pDark)   // hind feet
    }

    private fun drawSentry(c: Canvas, t: Float, look: Float) {
        drawSentryBody(c)
        oval(c, -1.5f, -22f, 3f, -18.6f, pDark); oval(c, 2.2f, -21.6f, 6.7f, -18.2f, pDark)
        head(c, 0.5f, -37f, Eyes.OPEN, tilt = look)
    }

    private fun drawJuggle(c: Canvas, t: Float) {
        drawSentryBody(c)
        val p = (t * 1.6f) % 1f
        val leftToRight = ((t * 1.6f).toInt() % 2) == 0
        val catchL = if (leftToRight) p > 0.85f else p < 0.15f
        val catchR = if (leftToRight) p < 0.15f else p > 0.85f
        oval(c, -3.5f, -23f - (if (catchL) 1.5f else 0f), 1f, -19.6f, pDark)
        oval(c, 4.5f, -23f - (if (catchR) 1.5f else 0f), 9f, -19.6f, pDark)
        val px = if (leftToRight) -1.2f + 8.4f * p else 7.2f - 8.4f * p
        val py = -24.5f - 28f * 4f * p * (1f - p)   // high enough to clear the face
        head(c, 0.5f, -37f, Eyes.WIDE, tilt = (px - 3f) * 1.2f)
        circle(c, px, py, 2.1f, pPebble)
    }

    private fun drawGroom(c: Canvas, t: Float) {
        drawSentryBody(c)
        head(c, 0.5f, -37f, Eyes.HAPPY, tilt = sin(t * 4.5f) * 4f)
        val a = t * 9f
        oval(c, -7f + cos(a) * 2f, -36f + sin(a) * 2.2f, -2f + cos(a) * 2f, -31.5f + sin(a) * 2.2f, pDark)
        oval(c, 3f - cos(a) * 2f, -36f - sin(a) * 2.2f, 8f - cos(a) * 2f, -31.5f - sin(a) * 2.2f, pDark)
    }

    /** Floating on its back: asleep with paws together, or awake cracking a shell on its tummy. */
    private fun drawOnBack(c: Canvas, t: Float, sleeping: Boolean) {
        val breathe = if (sleeping) sin(t * 2f) * 0.7f else 0f
        tail(c, -19f, -4f, -36f, -2f, thick = 3.6f)
        oval(c, -21f, -9f, -15f, -2f, pDark)                        // hind feet up
        oval(c, -21f, -13f - breathe, 16f, 0f, pFur)
        oval(c, -15f, -13.5f - breathe, 11f, -7f, pFace, outline = false)   // tummy, facing up
        head(c, 17f, -9.5f, if (sleeping) Eyes.SLEEPY else Eyes.OPEN, tilt = if (sleeping) -12f else -25f)
        if (sleeping) {
            oval(c, -3f, -15.5f - breathe, 1.5f, -12f - breathe, pDark); oval(c, 1f, -15.5f - breathe, 5.5f, -12f - breathe, pDark)
            floatText(c, "z", 18f, -24f, t, 3f, zPaint, rise = 14f)
        } else {
            // shell on the tummy, rock in the paws coming down on it
            path.reset(); path.moveTo(-8f, -13f); path.quadTo(-4f, -20f, 0f, -13f); path.close()
            fillPath(c, path, pShell)
            c.drawLine(-4f, -13f, -4f, -17.5f, pShellLine); c.drawLine(-6f, -13.5f, -5f, -16.6f, pShellLine); c.drawLine(-2f, -13.5f, -3f, -16.6f, pShellLine)
            val lift = abs(sin(t * 6f)) * 7f
            // arms from the chest up to the rock
            c.drawLine(6f, -12f, -2f, -20f - lift, pLegLine); c.drawLine(6f, -12f, -2f, -20f - lift, pLegFur)
            c.drawLine(2f, -12f, -6f, -20f - lift, pLegLine); c.drawLine(2f, -12f, -6f, -20f - lift, pLegFur)
            circle(c, -4f, -22f - lift, 2.4f, pPebble)
            oval(c, -9f, -22.5f - lift, -5f, -18.5f - lift, pDark); oval(c, -3f, -22.5f - lift, 1f, -18.5f - lift, pDark)
            if (lift < 1.2f) {
                c.save(); c.scale(brain.facing, 1f)
                c.drawText("tok", (2f * brain.facing) - (if (brain.facing < 0) 9f else 0f), -24f, tokPaint)
                c.restore()
            }
        }
    }
}
