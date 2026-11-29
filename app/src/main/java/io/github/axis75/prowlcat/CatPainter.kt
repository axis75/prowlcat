package io.github.axis75.prowlcat

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** The ginger tabby from V1. */
class CatPainter(dp: Float, brain: PetBrain, rng: kotlin.random.Random = kotlin.random.Random.Default) : PetPainter(dp, brain, rng) {
    private val cFur = Color.rgb(0xF4, 0xA8, 0x5E)
    private val cStripe = Color.rgb(0xD8, 0x7F, 0x3A)
    private val pFur = fill(cFur)
    private val pStripe = stroke(cStripe, 1.6f)
    private val pTailLine = stroke(cLine, 8.5f)
    private val pTailFur = stroke(cFur, 5.5f)
    private val pLegLine = stroke(cLine, 7.5f)
    private val pLegFur = stroke(cFur, 4.6f)

    override fun drawPose(c: Canvas, pose: Pose, t: Float) {
        when (pose) {
            Pose.WALK -> drawStanding(c, walkPhase = t * 9f)
            Pose.CROUCH -> drawStanding(c, crouch = 4f, wiggle = sin(t * 40f) * 1.6f)
            Pose.KNOCK -> drawKnock(c, t)
            Pose.RUN -> drawRun(c, t * 22f)
            Pose.JUMP -> { val p = brain.jumpProgress(); c.rotate(-20f + 40f * p, 0f, -12f); drawStretched(c) }
            Pose.FALL -> drawStretched(c)
            Pose.SIT -> drawSitting(c, t)
            Pose.SLEEP -> drawSleeping(c, t)
            Pose.SPECIAL -> if (brain.special == 0) drawKnead(c, t) else drawBat(c, t)
            Pose.STALK -> drawStanding(c, walkPhase = t * 5f, crouch = 6f, headTilt = 8f)   // low, slow creep
            Pose.PIN -> drawPin(c, t)
            Pose.CHASE -> drawRun(c, t * 22f)       // (dog behaviour; not used by the cat)
            Pose.CARRY -> drawSitting(c, t)
        }
    }

    /** Landed on the toy mouse: front paws stretched out pinning it, tail up and flicking, very pleased. */
    private fun drawPin(c: Canvas, t: Float) {
        val by = -8f
        val sway = sin(t * 6f) * 3f
        path.reset(); path.moveTo(-13f, by - 2f)
        path.cubicTo(-21f, by - 4f, -22f + sway, by - 14f, -18f + sway, by - 20f)
        tail(c, path)
        tailTip(c, -18f + sway, by - 20f, 3.2f)
        leg(c, -9f, by + 3f, -12f, -1.5f)
        oval(c, -15f, by - 7f, 12f, by + 6f, pFur)
        oval(c, -7f, by + 1f, 8f, by + 5.5f, pCream, outline = false)
        c.drawLine(-6f, by - 6.5f, -5f, by - 3f, pStripe)
        c.drawLine(-2f, by - 6.8f, -1.5f, by - 3.2f, pStripe)
        leg(c, -11f, by + 4f, -14f, -1.5f)
        leg(c, 8f, by + 2f, 19f, -1.5f, bean = true)
        leg(c, 10f, by + 3f, 21.5f, -1.2f, bean = true)
        head(c, 13f, by - 8f, Eyes.HAPPY, tilt = 14f)
    }

    // ---------- parts ----------

    private fun leg(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, bean: Boolean = false) {
        c.drawLine(x0, y0, x1, y1, pLegLine); c.drawLine(x0, y0, x1, y1, pLegFur)
        oval(c, x1 - 2.6f, y1 - 2.2f, x1 + 2.6f, y1 + 1.2f, pCream) // little cream sock
        if (bean) c.drawCircle(x1 + 0.3f, y1 - 0.4f, 0.9f, pPink)
    }

    private fun tail(c: Canvas, p: Path) { c.drawPath(p, pTailLine); c.drawPath(p, pTailFur) }

    private fun tailTip(c: Canvas, x: Float, y: Float, r: Float = 3.1f) {
        c.drawCircle(x, y, r, pCream); c.drawCircle(x, y, r, pLine)
    }

    /** Big round head; (hx, hy) is its centre. The face is near front-on, nudged slightly forward. */
    private fun head(c: Canvas, hx: Float, hy: Float, eyes: Eyes, tilt: Float = 0f) {
        c.save(); c.rotate(tilt, hx, hy)
        val twitch = if (earTwitchT < 0f) -2.5f else 0f
        // ears: fur + pink inner
        path.reset()
        path.moveTo(hx - 11f, hy - 3f); path.quadTo(hx - 11.5f, hy - 14f, hx - 7.5f, hy - 15.5f); path.quadTo(hx - 3.5f, hy - 11f, hx - 2f, hy - 9f); path.close()
        c.drawPath(path, pFur); c.drawPath(path, pLine)
        path.reset()
        path.moveTo(hx + 3f, hy - 9f); path.quadTo(hx + 7f, hy - 13f + twitch, hx + 9.5f, hy - 15f + twitch); path.quadTo(hx + 12.5f, hy - 9f, hx + 11.5f, hy - 2.5f); path.close()
        c.drawPath(path, pFur); c.drawPath(path, pLine)
        path.reset()
        path.moveTo(hx - 9f, hy - 6f); path.quadTo(hx - 9f, hy - 12f, hx - 7.3f, hy - 12.8f); path.quadTo(hx - 5f, hy - 10f, hx - 4.5f, hy - 8.5f); path.close()
        c.drawPath(path, pPink)
        path.reset()
        path.moveTo(hx + 5f, hy - 8.5f); path.quadTo(hx + 7.5f, hy - 11.5f + twitch, hx + 9f, hy - 12.3f + twitch); path.quadTo(hx + 10.5f, hy - 8f, hx + 10f, hy - 5f); path.close()
        c.drawPath(path, pPink)

        // head shape: wide with chubby cheeks
        oval(c, hx - 12.5f, hy - 10.5f, hx + 12.5f, hy + 9.5f, pFur)
        val fx = hx + 1f   // face centre line
        // tabby stripes on the forehead
        c.drawLine(fx, hy - 10f, fx, hy - 6.8f, pStripe)
        c.drawLine(fx - 3.3f, hy - 9.6f, fx - 2.8f, hy - 7f, pStripe)
        c.drawLine(fx + 3.3f, hy - 9.6f, fx + 2.8f, hy - 7f, pStripe)
        // small cream muzzle, centred under the nose
        oval(c, fx - 4.2f, hy + 2f, fx + 4.2f, hy + 7.8f, pCream, outline = false)

        val ey = hy - 0.5f
        val shut = eyes == Eyes.SLEEPY || (eyes != Eyes.HAPPY && blinkT < 0f)
        for (side in 0..1) {
            val ex = if (side == 0) fx - 5.2f else fx + 5.2f
            when {
                eyes == Eyes.HAPPY -> {        // ^ ^
                    path.reset(); path.moveTo(ex - 2.3f, ey + 0.8f); path.quadTo(ex, ey - 2.6f, ex + 2.3f, ey + 0.8f)
                    c.drawPath(path, pEyeLine)
                }
                shut -> {                       // contented closed eyes: gentle downward curves
                    path.reset(); path.moveTo(ex - 2.3f, ey - 0.6f); path.quadTo(ex, ey + 1.8f, ex + 2.3f, ey - 0.6f)
                    c.drawPath(path, pEyeLine)
                }
                else -> {
                    val w = if (eyes == Eyes.WIDE) 2.9f else 2.4f
                    val h = if (eyes == Eyes.WIDE) 3.5f else 3.0f
                    oval(c, ex - w, ey - h, ex + w, ey + h, pEye, outline = false)
                    c.drawCircle(ex + w * 0.35f, ey - h * 0.4f, w * 0.42f, pShine)
                    c.drawCircle(ex - w * 0.35f, ey + h * 0.45f, w * 0.2f, pShine)
                }
            }
        }
        // blush
        oval(c, fx - 10.2f, hy + 2.3f, fx - 6.2f, hy + 4.6f, pBlush, outline = false)
        oval(c, fx + 6.2f, hy + 2.3f, fx + 10.2f, hy + 4.6f, pBlush, outline = false)
        // nose: tiny rounded triangle
        path.reset(); path.moveTo(fx - 1.4f, hy + 2.6f); path.lineTo(fx + 1.4f, hy + 2.6f); path.lineTo(fx, hy + 4f); path.close()
        c.drawPath(path, pNose)
        // mouth: little "ω" under the nose
        path.reset(); path.moveTo(fx - 2.4f, hy + 4.7f); path.quadTo(fx - 1.2f, hy + 6.3f, fx, hy + 4.4f)
        path.quadTo(fx + 1.2f, hy + 6.3f, fx + 2.4f, hy + 4.7f)
        c.drawPath(path, pMouth)
        // whiskers
        c.drawLine(fx + 6.5f, hy + 4f, fx + 16f, hy + 2.5f, pWhisker)
        c.drawLine(fx + 6.5f, hy + 5.3f, fx + 16f, hy + 6.3f, pWhisker)
        c.drawLine(fx - 6.5f, hy + 4f, fx - 16f, hy + 2.5f, pWhisker)
        c.drawLine(fx - 6.5f, hy + 5.3f, fx - 16f, hy + 6.3f, pWhisker)
        c.restore()
    }

    // ---------- poses (feet at y = 0) ----------

    /** Standing on four legs. knockExt != null replaces the near front leg with a reaching paw (0..1). */
    private fun drawStanding(
        c: Canvas, walkPhase: Float? = null, crouch: Float = 0f, wiggle: Float = 0f,
        knockExt: Float? = null, headTilt: Float = 0f,
    ) {
        val by = -12f + crouch
        val swing = walkPhase?.let { sin(it) * 3.5f } ?: 0f
        val bob = walkPhase?.let { -kotlin.math.abs(sin(it)) * 0.8f } ?: 0f
        // far legs
        leg(c, 7f, by + 3f, 7f - swing, -1.5f)
        leg(c, -9f + wiggle, by + 3f, -9f + swing + wiggle, -1.5f)
        // tail: upright with a curl, swaying
        val sway = sin(brain.poseTime * 3f) * 3f
        path.reset(); path.moveTo(-13f + wiggle, by - 2f)
        path.cubicTo(-22f, by - 3f, -22f + sway, by - 15f, -18f + sway, by - 21f + crouch)
        tail(c, path)
        tailTip(c, -18f + sway, by - 21f + crouch, 3.2f)
        // chubby body + cream belly + stripes
        oval(c, -15f + wiggle, by - 8f + bob, 12f, by + 7f + bob, pFur)
        oval(c, -7f, by + 1.5f + bob, 8f, by + 6.5f + bob, pCream, outline = false)
        c.drawLine(-6f, by - 7.5f + bob, -5f, by - 3.5f + bob, pStripe)
        c.drawLine(-2f, by - 7.8f + bob, -1.5f, by - 4f + bob, pStripe)
        c.drawLine(-10f + wiggle, by - 6.5f + bob, -9f + wiggle, by - 3f + bob, pStripe)
        // near legs
        if (knockExt == null) leg(c, 9f, by + 4f, 9f + swing, -1.5f)
        else leg(c, 9f, by + 3f, 12f + knockExt * 10f, -2f - knockExt * 4f, bean = true)
        leg(c, -11f + wiggle, by + 4f, -11f - swing + wiggle, -1.5f)
        head(c, 13f, by - 10f + crouch * 0.6f + bob, Eyes.OPEN, headTilt)
    }

    private fun drawKnock(c: Canvas, t: Float) {
        // reach out and push, pull back, then look at the viewer (head tilt) before the next tap
        val p = t % PetBrain.KNOCK_CYCLE
        val reachStart = PetBrain.TAP_AT - 0.2f
        val ext = when {
            p < reachStart -> 0f
            p < PetBrain.TAP_AT -> (p - reachStart) / 0.2f
            p < PetBrain.TAP_AT + 0.25f -> 1f - (p - PetBrain.TAP_AT) / 0.25f
            else -> 0f
        }
        val look = if (p > 0.65f) sin((p - 0.65f) / (PetBrain.KNOCK_CYCLE - 0.65f) * PI.toFloat()) * 14f else 0f
        drawStanding(c, knockExt = ext, headTilt = look)
    }

    private fun drawRun(c: Canvas, ph: Float) {
        val bob = -kotlin.math.abs(sin(ph)) * 2.5f
        val by = -13f + bob
        val stride = sin(ph) * 8f
        val lift = max(0f, -cos(ph)) * 4f
        val liftB = max(0f, cos(ph)) * 4f
        // far legs
        leg(c, 7f, by + 3f, 8f + stride, -1.5f - lift)
        leg(c, -10f, by + 3f, -10f - stride, -1.5f - liftB)
        // tail streams out behind
        path.reset(); path.moveTo(-14f, by); path.cubicTo(-21f, by - 1f, -26f, by - 3f + sin(ph) * 1.5f, -30f, by - 7f)
        tail(c, path)
        tailTip(c, -30f, by - 7f)
        oval(c, -17f, by - 7f, 14f, by + 6f, pFur)
        oval(c, -8f, by + 1f, 8f, by + 5.5f, pCream, outline = false)
        c.drawLine(-5f, by - 6.5f, -4f, by - 3f, pStripe)
        c.drawLine(-1f, by - 6.8f, -0.5f, by - 3.2f, pStripe)
        // near legs (slightly out of phase with the far ones for a gallop)
        leg(c, 10f, by + 4f, 11f + stride * 0.8f, -1.5f - lift * 0.8f)
        leg(c, -12f, by + 4f, -12f - stride * 0.8f, -1.5f - liftB * 0.8f)
        head(c, 15f, by - 8f, Eyes.OPEN, tilt = 6f)
    }

    private fun drawStretched(c: Canvas) {
        val by = -13f
        leg(c, 9f, by + 3f, 17f, by + 8f)
        leg(c, -10f, by + 3f, -18f, by + 8f)
        path.reset(); path.moveTo(-14f, by); path.cubicTo(-22f, by - 1f, -27f, by - 5f, -29f, by - 11f)
        tail(c, path)
        tailTip(c, -29f, by - 11f, 3.2f)
        oval(c, -17f, by - 7f, 14f, by + 6f, pFur)
        oval(c, -8f, by + 1f, 8f, by + 5.5f, pCream, outline = false)
        c.drawLine(-5f, by - 6.5f, -4f, by - 3f, pStripe)
        c.drawLine(-1f, by - 6.8f, -0.5f, by - 3.2f, pStripe)
        leg(c, 11f, by + 4f, 20f, by + 9f)
        leg(c, -12f, by + 4f, -20f, by + 9f)
        head(c, 15f, by - 8f, Eyes.OPEN)
    }

    /** Sitting body without front paws or head (shared by sit / bat / knead). */
    private fun drawSitBody(c: Canvas, t: Float) {
        // tail curls round the front and droops just over the ledge line, tip flicks
        val flick = sin(t * 2.2f) * 2.5f
        path.reset(); path.moveTo(-9f, -3f)
        path.cubicTo(-17f, -1f, -14f, 1.5f, -3f, -1.5f); path.lineTo(7f + flick, -2.5f)
        tail(c, path)
        tailTip(c, 8f + flick, -2.6f, 3.0f)
        oval(c, -12f, -13f, 4f, 0f, pFur)        // haunch
        oval(c, -7f, -23f, 9f, -1f, pFur)        // upright body
        oval(c, 0f, -20f, 8f, -6f, pCream, outline = false)   // fluffy chest
        c.drawLine(-9f, -10f, -7f, -7f, pStripe)
        c.drawLine(-5.5f, -12f, -4f, -9f, pStripe)
    }

    private fun drawSitting(c: Canvas, t: Float) {
        drawSitBody(c, t)
        oval(c, 0.5f, -3.4f, 5.5f, 0.2f, pCream)
        oval(c, 4.5f, -3.4f, 9.5f, 0.2f, pCream)
        // the occasional head tilt
        val tilt = if ((t % 9f) in 4f..6f) 8f * sin(((t % 9f) - 4f) / 2f * PI.toFloat()) else 0f
        head(c, 3f, -28f, Eyes.OPEN, tilt = tilt)
    }

    private fun drawBat(c: Canvas, t: Float) {
        drawSitBody(c, t)
        oval(c, 0.5f, -3.4f, 5.5f, 0.2f, pCream)          // far paw stays down
        // near paw swipes up and forward in quick bursts with little pauses
        val cyc = t % 1.1f
        val s = if (cyc < 0.45f) sin(cyc / 0.45f * PI.toFloat()) else 0f
        val ang = (5f + 50f * s) * PI.toFloat() / 180f    // arcs from forward to up-and-forward
        val sx = 9f; val sy = -16f
        head(c, 3f, -28f, Eyes.WIDE, tilt = -8f)
        leg(c, sx, sy, sx + cos(ang) * 17f, sy - sin(ang) * 17f, bean = true)   // paw in front of the face
    }

    private fun drawKnead(c: Canvas, t: Float) {
        drawSitBody(c, t)
        // making biscuits: front paws press down alternately
        val a = max(0f, sin(t * 5.5f)) * 3.5f
        val b = max(0f, sin(t * 5.5f + PI.toFloat())) * 3.5f
        leg(c, 3f, -12f, 3.5f, -0.8f - a)
        leg(c, 7f, -12f, 8.5f, -0.8f - b)
        head(c, 3f, -28f, Eyes.HAPPY, tilt = sin(t * 1.3f) * 3f)
        floatText(c, "♥", 12f, -38f, t, 2.2f, heartPaint)
    }

    private fun drawSleeping(c: Canvas, t: Float) {
        val breathe = sin(t * 2f) * 0.7f
        // curled-up loaf with the tail wrapped round, drooping over the edge
        oval(c, -16f, -13f - breathe, 13f, 0f, pFur)
        c.drawLine(-9f, -12.5f - breathe, -8f, -8.5f, pStripe)
        c.drawLine(-4.5f, -13f - breathe, -4f, -9f, pStripe)
        c.drawLine(-13f, -10.5f - breathe, -11.5f, -7f, pStripe)
        head(c, 9f, -10.5f, Eyes.SLEEPY, tilt = 6f)
        path.reset(); path.moveTo(-14f, -3f); path.cubicTo(-18f, 1f, -4f, 1.2f, 9f, -1.8f)
        tail(c, path)
        tailTip(c, 10f, -2f, 3.0f)
        floatText(c, "z", 14f, -22f, t, 3f, zPaint, rise = 14f)
    }
}
