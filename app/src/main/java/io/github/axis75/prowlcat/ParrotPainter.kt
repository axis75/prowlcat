package io.github.axis75.prowlcat

import android.graphics.Canvas
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.sin

/**
 * Green parrot, drawn side-on, with a long blue tail that hangs below its perch.
 * WALK is a side-step waddle, JUMP is flight, FALL is a flutter.
 * Specials: 0 dance, 1 talk, 2 hang upside down, 3 preen.
 */
class ParrotPainter(dp: Float, brain: PetBrain, rng: kotlin.random.Random = kotlin.random.Random.Default) : PetPainter(dp, brain, rng) {
    private val pGreen = fill(Color.rgb(0x45, 0xB5, 0x4C))
    private val pDarkGreen = fill(Color.rgb(0x2F, 0x94, 0x40))
    private val pBelly = fill(Color.rgb(0xB5, 0xE3, 0x6A))
    private val pBlue = fill(Color.rgb(0x3D, 0x7D, 0xD8))
    private val pRed = fill(Color.rgb(0xE8, 0x4C, 0x3D))
    private val pBeak = fill(Color.rgb(0xF3, 0xDF, 0xA2))
    private val pBeakDark = fill(Color.rgb(0x4A, 0x4A, 0x4A))
    private val pFeet = stroke(Color.rgb(0x8A, 0x8A, 0x8A), 1.4f)

    override fun drawPose(c: Canvas, pose: Pose, t: Float) {
        when (pose) {
            Pose.WALK -> { c.translate(0f, -abs(sin(t * 8f)) * 1.5f); c.rotate(sin(t * 8f) * 8f, 0f, 0f); drawPerched(c, t, Eyes.OPEN) }
            Pose.CROUCH -> { c.scale(1.05f, 0.9f); drawPerched(c, t, Eyes.WIDE) }
            Pose.STALK, Pose.PIN, Pose.CHASE, Pose.CARRY -> drawPerched(c, t, Eyes.OPEN)   // (not used by the parrot)
            Pose.KNOCK -> { val e = knockExt(t); drawPerched(c, t, Eyes.OPEN, headDx = e * 3f, headDy = e * 4f, headRot = e * 25f + knockLook(t)) }
            Pose.RUN, Pose.JUMP -> drawFlying(c, t, flap = 16f, lean = 65f)
            Pose.FALL -> drawFlying(c, t, flap = 24f, lean = 25f)
            Pose.SIT -> {
                val p = t % 6f
                drawPerched(c, t, Eyes.OPEN, headRot = if (p in 3f..3.8f) sin((p - 3f) / 0.8f * Math.PI.toFloat() * 2f) * 10f else 0f)
            }
            Pose.SLEEP -> drawSleeping(c, t)
            Pose.SPECIAL -> when (brain.special) {
                0 -> drawDance(c, t)
                1 -> drawTalk(c, t)
                2 -> drawHang(c, t)
                else -> drawPerched(c, t, Eyes.HAPPY, preen = true)
            }
        }
    }

    private fun feet(c: Canvas) {
        for (i in 0..1) {
            val fx = if (i == 0) -2f else 3f
            c.drawLine(fx, -3f, fx - 1.6f, 0f, pFeet); c.drawLine(fx, -3f, fx + 1.8f, 0f, pFeet)
        }
    }

    private fun tail(c: Canvas, swing: Float = 0f) {
        path.reset()
        path.moveTo(-4f, -9f); path.lineTo(-12f + swing, 13f); path.lineTo(-7.5f + swing, 14f); path.lineTo(0f, -7f); path.close()
        fillPath(c, path, pBlue)
        path.reset(); path.moveTo(-3f, -8f); path.lineTo(-9.5f + swing, 12f); path.lineTo(-1f, -7f); path.close()
        c.drawPath(path, pGreen)
    }

    private fun body(c: Canvas) {
        c.save(); c.rotate(-15f, 0f, -12f)
        oval(c, -8f, -26f, 8f, 0f, pGreen)
        oval(c, -1.5f, -21f, 7f, -3f, pBelly, outline = false)
        c.restore()
    }

    private fun foldedWing(c: Canvas) {
        path.reset()
        path.moveTo(-1f, -21f); path.cubicTo(-9f, -20f, -12f, -10f, -10f, -2f); path.cubicTo(-6f, -6f, -1f, -12f, 2f, -16f); path.close()
        fillPath(c, path, pDarkGreen)
        path.reset(); path.moveTo(-10f, -2f); path.lineTo(-11.6f, -8.5f); path.lineTo(-7.2f, -6f); path.close()
        fillPath(c, path, pBlue)
    }

    /**
     * Open wing hinged at the shoulder (local 0,0). At angle 0 it points straight out of the back
     * (body -x); negative angles sweep it back towards the tail, as on a downstroke.
     */
    private fun openWing(c: Canvas, angle: Float, far: Boolean) {
        c.save(); c.rotate(angle)
        path.reset()
        path.moveTo(0f, -3.5f)
        path.cubicTo(-6f, -9f, -15f, -10f, -21f, -6.5f)      // leading edge out to the tip
        path.cubicTo(-23f, -3.5f, -21f, -0.5f, -17.5f, 1f)   // rounded tip
        path.cubicTo(-12f, 4.5f, -6f, 5.5f, 0f, 4f)          // trailing edge back to the body
        path.close()
        fillPath(c, path, if (far) pDarkGreen else pGreen)
        path.reset()                                          // blue flight feathers at the tip
        path.moveTo(-21f, -6.5f); path.cubicTo(-23f, -3.5f, -21f, -0.5f, -17.5f, 1f)
        path.quadTo(-15.5f, -3f, -16f, -7.6f); path.close()
        fillPath(c, path, pBlue)
        c.restore()
    }

    /** Head centred at (hx, hy), facing +x with a hooked beak. */
    private fun head(c: Canvas, hx: Float, hy: Float, eyes: Eyes, rot: Float = 0f, beakOpen: Float = 0f) {
        c.save(); c.rotate(rot, hx, hy)
        // little crest
        path.reset(); path.moveTo(hx - 3f, hy - 7f); path.quadTo(hx - 6f, hy - 12f, hx - 1f, hy - 11f); path.quadTo(hx - 1f, hy - 9f, hx + 1f, hy - 8f); path.close()
        fillPath(c, path, pGreen)
        circle(c, hx, hy, 8.5f, pGreen)
        oval(c, hx, hy - 5f, hx + 7.5f, hy + 3.5f, pRed, outline = false)
        // beak: lower mandible (opens), then the hooked upper one
        c.save(); c.rotate(beakOpen, hx + 6.5f, hy + 2.5f)
        path.reset(); path.moveTo(hx + 6.5f, hy + 2.5f); path.quadTo(hx + 8.8f, hy + 4f, hx + 9.2f, hy + 5.2f); path.lineTo(hx + 6.4f, hy + 4.8f); path.close()
        fillPath(c, path, pBeakDark)
        c.restore()
        path.reset(); path.moveTo(hx + 6.5f, hy - 2.5f)
        path.cubicTo(hx + 11f, hy - 3.5f, hx + 12.5f, hy + 1f, hx + 10f, hy + 4.5f)
        path.quadTo(hx + 9.2f, hy + 2f, hx + 6.5f, hy + 3f); path.close()
        fillPath(c, path, pBeak)
        // eye with a white ring
        val ex = hx + 2.6f; val ey = hy - 1.6f
        val shut = eyes == Eyes.SLEEPY || (eyes != Eyes.HAPPY && blinking)
        circle(c, ex, ey, 3f, pWhite)
        when {
            eyes == Eyes.HAPPY -> { path.reset(); path.moveTo(ex - 1.9f, ey + 0.7f); path.quadTo(ex, ey - 1.8f, ex + 1.9f, ey + 0.7f); c.drawPath(path, pEyeLine) }
            shut -> { path.reset(); path.moveTo(ex - 1.9f, ey - 0.3f); path.quadTo(ex, ey + 1.5f, ex + 1.9f, ey - 0.3f); c.drawPath(path, pEyeLine) }
            else -> { c.drawCircle(ex, ey, if (eyes == Eyes.WIDE) 2f else 1.7f, pEye); c.drawCircle(ex + 0.6f, ey - 0.7f, 0.6f, pShine) }
        }
        oval(c, hx + 1f, hy + 2f, hx + 4.6f, hy + 4f, pBlush, outline = false)
        c.restore()
    }

    private fun drawPerched(
        c: Canvas, t: Float, eyes: Eyes, headDx: Float = 0f, headDy: Float = 0f, headRot: Float = 0f,
        beakOpen: Float = 0f, preen: Boolean = false,
    ) {
        tail(c, swing = sin(t * 1.5f) * 0.8f)
        feet(c)
        body(c)
        if (preen) {
            // head turned back, nibbling the wing
            val nib = sin(t * 10f) * 1f
            foldedWing(c)
            c.save(); c.scale(-1f, 1f, -1f, -27f)
            head(c, -1f + nib * 0.3f, -27f + nib, eyes, rot = 35f)
            c.restore()
        } else {
            foldedWing(c)
            head(c, 3.5f + headDx, -29f + headDy, eyes, headRot, beakOpen)
        }
    }

    private fun drawFlying(c: Canvas, t: Float, flap: Float, lean: Float) {
        val a = -(15f + 55f * (0.5f + 0.5f * sin(t * flap)))   // up (-15°) to swept back (-70°)
        c.save(); c.rotate(lean, 0f, -14f)
        c.save(); c.translate(-1f, -20f); openWing(c, a + 12f, far = true); c.restore()
        tail(c)
        body(c)
        c.save(); c.rotate(-lean * 0.8f, 3.5f, -29f); head(c, 3.5f, -29f, Eyes.OPEN); c.restore()
        c.save(); c.translate(1f, -19f); openWing(c, a, far = false); c.restore()
        c.restore()
    }

    private fun drawSleeping(c: Canvas, t: Float) {
        val breathe = sin(t * 2f) * 0.6f
        c.save(); c.scale(1.06f + breathe * 0.02f, 1f, 0f, 0f)
        tail(c)
        feet(c)
        body(c)
        // head turned round and tucked into the back feathers
        c.save(); c.scale(-1f, 1f, 0f, -24f)
        head(c, 1f, -25f, Eyes.SLEEPY, rot = 25f)
        c.restore()
        foldedWing(c)
        c.restore()
        floatText(c, "z", 8f, -36f, t, 3f, zPaint, rise = 14f)
    }

    private fun drawDance(c: Canvas, t: Float) {
        val beat = t * 6f
        c.save()
        c.rotate(sin(t * 3f) * 8f, 0f, 0f)
        c.translate(0f, -abs(sin(beat)) * 3f)
        drawPerched(c, t, Eyes.HAPPY, headDx = sin(beat) * 2.5f, headDy = -abs(sin(beat)) * 1f)
        c.restore()
        floatText(c, "♪", 12f, -40f, t, 1.6f, notePaint)
        floatText(c, "♫", -12f, -36f, t + 0.8f, 1.6f, notePaint)
    }

    private fun drawTalk(c: Canvas, t: Float) {
        val talking = (t % 1.6f) < 1.1f
        val open = if (talking && sin(t * 16f) > 0f) 22f else 0f
        drawPerched(c, t, Eyes.OPEN, beakOpen = open, headRot = if (talking) sin(t * 5f) * 4f else 0f)
        speech(c, PHRASES[brain.specialSeed % PHRASES.size], 14f, -38f)
    }

    /** Hanging upside down from the ledge by its feet, gently swinging. */
    private fun drawHang(c: Canvas, t: Float) {
        c.save()
        c.rotate(sin(t * 2f) * 10f, 0f, 0f)
        c.scale(1f, -1f)
        tail(c, swing = sin(t * 2f) * 1.5f)
        feet(c)
        body(c)
        foldedWing(c)
        head(c, 3.5f, -29f, Eyes.HAPPY, rot = -15f)
        c.restore()
    }

    companion object {
        val PHRASES = listOf("Hello!", "Pretty bird!", "Cracker?", "Whatcha doing?", "Hi hi hi!", "Love you!", "Peekaboo!")
    }
}
