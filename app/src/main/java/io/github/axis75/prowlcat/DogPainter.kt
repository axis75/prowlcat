package io.github.axis75.prowlcat

import android.graphics.Canvas
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Tan puppy with floppy ears, an eye patch and a red collar.
 * Specials: 0 wag + pant, 1 dig, 2 scratch ear, 3 play bow.
 */
class DogPainter(dp: Float, brain: PetBrain, rng: kotlin.random.Random = kotlin.random.Random.Default) : PetPainter(dp, brain, rng) {
    private val cFur = Color.rgb(0xD9, 0xA0, 0x66)
    private val cDark = Color.rgb(0x8C, 0x5A, 0x32)
    private val pFur = fill(cFur)
    private val pDark = fill(cDark)
    private val pNoseBlack = fill(Color.rgb(0x2A, 0x22, 0x20))
    private val pTongue = fill(Color.rgb(0xF2, 0x8A, 0xA0))
    private val pCollar = stroke(Color.rgb(0xE0, 0x47, 0x4C), 2.6f)
    private val pTag = fill(Color.rgb(0xF2, 0xC9, 0x4C))
    private val pLegLine = stroke(cLine, 8.2f)
    private val pLegFur = stroke(cFur, 5.2f)
    private val pTailLine = stroke(cLine, 6.2f)
    private val pTailFur = stroke(cFur, 3.6f)
    private val pDirt = fill(Color.rgb(0x8A, 0x63, 0x3E))
    private val barkPaint = android.graphics.Paint(notePaint).apply { color = Color.rgb(0xC0, 0x5A, 0x2A); textSize = 7f }

    override fun drawPose(c: Canvas, pose: Pose, t: Float) {
        when (pose) {
            Pose.WALK -> drawStanding(c, t, walkPhase = t * 10f, wag = 6f)
            Pose.CROUCH -> drawStanding(c, t, crouch = 4f, wiggle = sin(t * 40f) * 1.6f, wag = 20f)
            Pose.KNOCK -> { val e = knockExt(t); drawStanding(c, t, headDx = 2f + e * 3f, headDy = 6f + e * 2f, wag = 10f, tilt = knockLook(t)) }
            Pose.RUN -> drawRun(c, t * 22f)
            Pose.JUMP -> { c.rotate(-20f + 40f * brain.jumpProgress(), 0f, -12f); drawStretched(c, t) }
            Pose.FALL -> drawStretched(c, t)
            Pose.SIT -> drawSitting(c, t, wag = 3f, tongue = false, eyes = Eyes.OPEN, tilt = idleTilt(t))
            Pose.SLEEP -> drawLying(c, t)
            Pose.SPECIAL -> when (brain.special) {
                0 -> drawSitting(c, t, wag = 18f, tongue = true, eyes = Eyes.HAPPY, tilt = sin(t * 3f) * 6f)
                1 -> drawDig(c, t)
                2 -> drawScratch(c, t)
                else -> drawPlayBow(c, t)
            }
            Pose.CHASE -> drawRun(c, t * 22f)
            Pose.CARRY -> {
                // proud sit, tail going, ball in the mouth
                drawSitting(c, t, wag = 18f, tongue = false, eyes = Eyes.HAPPY, tilt = sin(t * 2.5f) * 5f)
                drawBallLocal(c, 4.6f, -24.5f)
            }
            Pose.STALK -> drawStanding(c, t, walkPhase = t * 5f, crouch = 3f, wag = 2f)   // (cat behaviour)
            Pose.PIN -> drawFrontLow(c, t, drop = 8f, dig = false)
        }
    }

    private fun idleTilt(t: Float) = if ((t % 8f) in 4f..6f) 10f * sin(((t % 8f) - 4f) / 2f * Math.PI.toFloat()) else 0f

    private fun leg(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float) {
        c.drawLine(x0, y0, x1, y1, pLegLine); c.drawLine(x0, y0, x1, y1, pLegFur)
        oval(c, x1 - 2.9f, y1 - 2.3f, x1 + 2.9f, y1 + 1.4f, pCream)
    }

    /** Short tail from (x, y), wagging [wag] radians per second. */
    private fun tail(c: Canvas, x: Float, y: Float, t: Float, wag: Float, up: Boolean = true) {
        val w = sin(t * wag) * 4f
        path.reset(); path.moveTo(x, y)
        if (up) path.quadTo(x - 6f, y - 1f, x - 6f + w, y - 11f) else path.quadTo(x - 6f, y + 1f, x - 11f, y - 3f + w)
        c.drawPath(path, pTailLine); c.drawPath(path, pTailFur)
        if (up) c.drawCircle(x - 6f + w, y - 11f, 1.8f, pCream) else c.drawCircle(x - 11f, y - 3f + w, 1.8f, pCream)
    }

    private fun collar(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float) {
        c.drawLine(x0, y0, x1, y1, pCollar)
        circle(c, (x0 + x1) / 2 + 0.5f, (y0 + y1) / 2 + 2.2f, 1.5f, pTag)
    }

    /** Round head with floppy ears; (hx, hy) is its centre. */
    private fun head(c: Canvas, hx: Float, hy: Float, eyes: Eyes, tilt: Float = 0f, tongue: Boolean = false, earFlap: Float = 0f) {
        c.save(); c.rotate(tilt, hx, hy)
        oval(c, hx - 12f, hy - 10.5f, hx + 12f, hy + 9.5f, pFur)
        val fx = hx + 1f
        oval(c, fx + 1.4f, hy - 6.5f, fx + 9.4f, hy + 1.8f, pDark, outline = false)    // eye patch
        oval(c, fx - 5.6f, hy + 0.6f, fx + 5.6f, hy + 8.6f, pCream, outline = false)    // muzzle
        eyes(c, fx, hy - 2f, eyes)
        oval(c, fx - 2.4f, hy + 1.4f, fx + 2.4f, hy + 4.2f, pNoseBlack, outline = false)
        c.drawCircle(fx - 0.8f, hy + 2.1f, 0.6f, pShine)
        c.drawLine(fx, hy + 4.2f, fx, hy + 5.3f, pMouth)
        omegaMouth(c, fx, hy + 5.3f, 2.6f)
        if (tongue) {
            val bob = sin(brain.poseTime * 14f) * 0.6f
            oval(c, fx - 1.9f, hy + 5.8f, fx + 1.9f, hy + 10.8f + bob, pTongue)
            c.drawLine(fx, hy + 6.5f, fx, hy + 8.8f + bob, pMouth)
        }
        blush(c, fx, hy + 2.6f, gap = 8.6f)
        // floppy ears, drawn over the sides of the head
        for (side in 0..1) {
            val s = if (side == 0) -1f else 1f
            c.save(); c.rotate(-s * (4f + earFlap), hx + s * 8f, hy - 8f)   // positive earFlap swings ears outwards
            path.reset()
            path.moveTo(hx + s * 7f, hy - 9.5f)
            path.cubicTo(hx + s * 14f, hy - 9.5f, hx + s * 15f, hy + 3f, hx + s * 12.5f, hy + 7f)
            path.cubicTo(hx + s * 10.5f, hy + 9f, hx + s * 8f, hy + 4f, hx + s * 7f, hy - 3f)
            path.close()
            fillPath(c, path, pDark)
            c.restore()
        }
        c.restore()
    }

    private fun drawStanding(
        c: Canvas, t: Float, walkPhase: Float? = null, crouch: Float = 0f, wiggle: Float = 0f,
        headDx: Float = 0f, headDy: Float = 0f, wag: Float = 6f, tilt: Float = 0f, digPhase: Float? = null,
    ) {
        val by = -13f + crouch
        val swing = walkPhase?.let { sin(it) * 3.8f } ?: 0f
        val bob = walkPhase?.let { -abs(sin(it)) * 0.9f } ?: 0f
        leg(c, 8f, by + 3f, 8f - swing, -2f)
        leg(c, -10f + wiggle, by + 3f, -10f + swing + wiggle, -2f)
        tail(c, -15f + wiggle, by - 3f + bob, t, wag)
        oval(c, -17f + wiggle, by - 8f + bob, 13f, by + 7.5f + bob, pFur)
        oval(c, -11.5f + wiggle, by - 7.6f + bob, -1f, by - 2.2f + bob, pDark, outline = false)   // saddle patch
        oval(c, -8f, by + 2.2f + bob, 9f, by + 7f + bob, pCream, outline = false)
        collar(c, 6.5f, by - 6.5f + bob, 11.5f, by - 0.5f + bob)
        if (digPhase != null) {
            val a = max(0f, sin(digPhase)) * 3.5f; val b = max(0f, -sin(digPhase)) * 3.5f
            leg(c, 10f, by + 4f, 15f + cos(digPhase) * 3f, -2f - a)
            leg(c, 8f, by + 4f, 13f - cos(digPhase) * 3f, -2f - b)
        } else leg(c, 10f, by + 4f, 10f + swing, -2f)
        leg(c, -12f + wiggle, by + 4f, -12f - swing + wiggle, -2f)
        head(c, 14f + headDx, by - 11f + crouch * 0.6f + bob + headDy, if (digPhase != null) Eyes.WIDE else Eyes.OPEN, tilt)
    }

    private fun drawRun(c: Canvas, ph: Float) {
        val bob = -abs(sin(ph)) * 2.5f
        val by = -14f + bob
        val stride = sin(ph) * 8.5f
        val lift = max(0f, -cos(ph)) * 4f; val liftB = max(0f, cos(ph)) * 4f
        leg(c, 7f, by + 3f, 8f + stride, -2f - lift)
        leg(c, -10f, by + 3f, -10f - stride, -2f - liftB)
        path.reset(); path.moveTo(-15f, by - 2f); path.quadTo(-21f, by - 3f, -25f, by - 6f + sin(ph) * 1.5f)
        c.drawPath(path, pTailLine); c.drawPath(path, pTailFur)
        oval(c, -18f, by - 7.5f, 14f, by + 6.5f, pFur)
        oval(c, -12f, by - 7f, -2f, by - 2f, pDark, outline = false)
        oval(c, -8f, by + 1.5f, 9f, by + 6f, pCream, outline = false)
        collar(c, 8f, by - 6f, 12.5f, by)
        leg(c, 10f, by + 4f, 11f + stride * 0.8f, -2f - lift * 0.8f)
        leg(c, -12f, by + 4f, -12f - stride * 0.8f, -2f - liftB * 0.8f)
        head(c, 16f, by - 9f, Eyes.HAPPY, tilt = 6f, tongue = true, earFlap = 22f + sin(ph) * 10f)
    }

    private fun drawStretched(c: Canvas, t: Float) {
        val by = -14f
        leg(c, 9f, by + 3f, 17f, by + 8f)
        leg(c, -10f, by + 3f, -18f, by + 8f)
        tail(c, -15f, by - 2f, t, 8f)
        oval(c, -18f, by - 7.5f, 14f, by + 6.5f, pFur)
        oval(c, -12f, by - 7f, -2f, by - 2f, pDark, outline = false)
        oval(c, -8f, by + 1.5f, 9f, by + 6f, pCream, outline = false)
        collar(c, 8f, by - 6f, 12.5f, by)
        leg(c, 11f, by + 4f, 20f, by + 9f)
        leg(c, -12f, by + 4f, -20f, by + 9f)
        head(c, 16f, by - 9f, Eyes.WIDE, earFlap = 28f)
    }

    /** Dogs sit with straight front legs; the tail sweeps the floor. */
    private fun drawSitting(c: Canvas, t: Float, wag: Float, tongue: Boolean, eyes: Eyes, tilt: Float, frontLegs: Boolean = true) {
        tail(c, -10f, -4f, t, wag, up = false)
        oval(c, -13f, -14f, 3f, 0f, pFur)          // haunch
        oval(c, -11f, -3f, -3f, 0.2f, pCream)       // hind paw
        oval(c, -6f, -25f, 9f, -2f, pFur)           // upright body
        oval(c, -0.5f, -21f, 8f, -6f, pCream, outline = false)
        collar(c, -2.5f, -23.5f, 8.5f, -22.5f)
        if (frontLegs) { leg(c, 2.5f, -14f, 2.5f, -2f); leg(c, 6.5f, -14f, 7f, -2f) }
        head(c, 3f, -32f, eyes, tilt, tongue)
    }

    private fun drawLying(c: Canvas, t: Float) {
        val breathe = sin(t * 2f) * 0.7f
        tail(c, -16f, -4f, t, 1.5f, up = false)
        oval(c, -19f, -12f - breathe, 13f, 0f, pFur)
        oval(c, -13f, -11.5f - breathe, -2f, -6.5f, pDark, outline = false)
        oval(c, 9f, -3.4f, 17f, 0.2f, pCream); oval(c, 12f, -3f, 20f, 0.4f, pCream)   // paws out front
        head(c, 12f, -9.5f, Eyes.SLEEPY, tilt = 8f)
        floatText(c, "z", 16f, -22f, t, 3f, zPaint, rise = 14f)
    }

    private fun drawDig(c: Canvas, t: Float) {
        // dirt flies back between the hind legs
        for (k in 0..3) {
            val p = (t * 2.2f + k / 4f) % 1f
            c.drawCircle(12f - p * 42f, -2f - 14f * 4f * p * (1f - p), 1.3f + (k % 2) * 0.5f, pDirt)
        }
        drawFrontLow(c, t, drop = 4f, dig = true)
    }

    /**
     * Back legs straight, chest lowered by [drop]. dig = front paws scrabbling at the ledge;
     * otherwise a play bow with forearms flat on the ground.
     */
    private fun drawFrontLow(c: Canvas, t: Float, drop: Float, dig: Boolean) {
        val hipY = -15f; val shY = -15f + drop
        val ph = t * 16f
        if (dig) leg(c, 9f, shY + 3f, 13f - cos(ph) * 3f, -2f - max(0f, -sin(ph)) * 3.5f)
        else leg(c, 8f, shY + 4f, 18f, -2f)
        leg(c, -9f, hipY + 3f, -8.5f, -2f)
        tail(c, -15f, hipY - 2f, t, if (dig) 14f else 22f)
        val ang = Math.toDegrees(kotlin.math.atan2(drop.toDouble(), 24.0)).toFloat()
        val cy = (hipY + shY) / 2f
        c.save(); c.rotate(ang, -2f, cy)
        oval(c, -17f, cy - 7.5f, 13f, cy + 7.5f, pFur)
        oval(c, -11.5f, cy - 7f, -1f, cy - 1.8f, pDark, outline = false)
        oval(c, -8f, cy + 2.3f, 9f, cy + 7f, pCream, outline = false)
        collar(c, 6.5f, cy - 6.5f, 11.5f, cy - 0.5f)
        c.restore()
        if (dig) leg(c, 11f, shY + 4f, 15f + cos(ph) * 3f, -2f - max(0f, sin(ph)) * 3.5f)
        else leg(c, 10f, shY + 5f, 20.5f, -2f)
        leg(c, -12f, hipY + 4f, -12f, -2f)
        head(c, 16f, shY - 9f + (if (dig) 2f else 0f), if (dig) Eyes.WIDE else Eyes.HAPPY, tilt = if (dig) 8f else -6f, tongue = !dig)
    }

    private fun drawScratch(c: Canvas, t: Float) {
        // hind leg up behind the body, paw scratching behind the ear
        val j = sin(t * 30f) * 1.4f
        leg(c, -7f, -7f, -12f + j, -27f + j)
        drawSitting(c, t, wag = 4f, tongue = true, eyes = Eyes.HAPPY, tilt = -14f)
    }

    private fun drawPlayBow(c: Canvas, t: Float) {
        drawFrontLow(c, t, drop = 8f, dig = false)
        if ((t % 1.6f) < 0.6f) {
            c.save(); c.scale(brain.facing, 1f)
            c.drawText("woof!", 22f * brain.facing - (if (brain.facing < 0) 18f else 0f), -38f, barkPaint)
            c.restore()
        }
    }
}
