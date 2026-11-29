package io.github.axis75.prowlcat

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.random.Random

enum class Eyes { OPEN, WIDE, SLEEPY, HAPPY }

/**
 * Base for the species painters: shared palette, helpers (outlined ovals, limbs, cute eyes, floating
 * text, speech bubbles), props and debug ledges. Drawing allocates nothing per frame.
 *
 * Subclasses draw one pose in a local frame: units are dp, +x is "forward", y = 0 is the surface.
 */
abstract class PetPainter(
    protected val dp: Float,
    protected val brain: PetBrain,
    /** Randomness for blinks and ear twitches; seed it for reproducible renders. */
    private val rng: Random = Random.Default,
) {
    protected var blinkT = 3f          // < 0 while blinking
    private var blinkLen = 0.15f       // occasionally a long "slow blink"
    protected var earTwitchT = 5f      // < 0 while an ear is twitching
    protected val blinking get() = blinkT < 0f

    protected fun fill(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c; style = Paint.Style.FILL }
    protected fun stroke(c: Int, w: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = c; style = Paint.Style.STROKE; strokeWidth = w; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }

    // ---- shared palette (widths in dp) ----
    protected val cLine = Color.rgb(0x5C, 0x38, 0x1C)
    protected val cEye = Color.rgb(0x2A, 0x22, 0x20)
    protected val cCream = Color.rgb(0xFF, 0xF3, 0xE0)
    protected val pLine = stroke(cLine, 1.5f)
    protected val pThinLine = stroke(cLine, 1.0f)
    protected val pCream = fill(cCream)
    protected val pPink = fill(Color.rgb(0xF7, 0xA8, 0xB8))
    protected val pNose = fill(Color.rgb(0xE8, 0x6F, 0x8A))
    protected val pEye = fill(cEye)
    protected val pShine = fill(Color.WHITE)
    protected val pWhite = fill(Color.WHITE)
    protected val pBlush = fill(Color.argb(110, 0xF7, 0x8F, 0xA8))
    protected val pEyeLine = stroke(cEye, 1.4f)
    protected val pMouth = stroke(cEye, 0.9f)
    protected val pWhisker = stroke(Color.argb(150, 0x5C, 0x38, 0x1C), 0.7f)
    protected val pSpeed = stroke(Color.argb(120, 0x70, 0x70, 0x70), 1.1f)

    protected val zPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0x70, 0x90, 0xD0); textSize = 9f; isFakeBoldText = true }
    protected val heartPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0xF0, 0x6E, 0x8E); textSize = 8f }
    protected val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0x7A, 0x5C, 0xD6); textSize = 9f; isFakeBoldText = true }
    protected val sayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0x3A, 0x2A, 0x20); textSize = 7f; isFakeBoldText = true; textAlign = Paint.Align.CENTER
    }

    // props
    private val pMug = fill(Color.rgb(0x8E, 0xC5, 0xE8))
    private val pPot = fill(Color.rgb(0xD9, 0x73, 0x4E))
    private val pLeaf = fill(Color.rgb(0x6C, 0xB8, 0x5A))
    private val pYarn = fill(Color.rgb(0xC9, 0x8F, 0xE0))
    private val pYarnLine = stroke(Color.rgb(0x8E, 0x5B, 0xAA), 0.8f)
    private val pHandle = stroke(cLine, 3.6f)
    private val pHandleIn = stroke(Color.rgb(0x8E, 0xC5, 0xE8), 1.6f)
    private val pBall = fill(Color.rgb(0xE8, 0x4A, 0x4A))
    private val pBallStripe = stroke(Color.WHITE, 1.4f)
    private val pBone = fill(Color.rgb(0xF6, 0xEC, 0xD6))
    private val pCracker = fill(Color.rgb(0xE6, 0xB8, 0x6A))
    private val pCrackerDot = fill(Color.rgb(0xB5, 0x84, 0x3C))
    private val pMouse = fill(Color.rgb(0xB8, 0xB8, 0xC2))
    private val pMouseTail = stroke(Color.rgb(0xE8, 0x9A, 0xA8), 0.9f)

    private val ledgePaint = Paint().apply { color = Color.argb(160, 255, 0, 160); strokeWidth = 2 * dp }
    private val debugPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.MAGENTA; textSize = 11 * dp; setShadowLayer(2f, 0f, 0f, Color.WHITE)
    }
    protected val path = Path()
    protected val path2 = Path()
    protected val oval = RectF()

    /** Advance blink / ear-twitch timers. */
    fun tick(dt: Float) {
        blinkT -= dt
        if (blinkT < -blinkLen) {
            blinkT = rng.nextFloat() * 4 + 2
            blinkLen = if (rng.nextFloat() < 0.25f) 0.9f else 0.15f
        }
        earTwitchT -= dt
        if (earTwitchT < -0.25f) earTwitchT = rng.nextFloat() * 6 + 3
    }

    fun drawLedges(c: Canvas, ledges: List<Ledge>, text: String, height: Int) {
        for (l in ledges) c.drawLine(l.x1, l.y, l.x2, l.y, ledgePaint)
        var y = height / 2f
        for (line in text.split('\n')) { c.drawText(line, 8 * dp, y, debugPaint); y += 14 * dp }
    }

    /** Draws the pet with its feet at (brain.x, brain.y) in the canvas' current coordinates. */
    fun drawPet(c: Canvas) {
        val b = brain
        c.save()
        c.translate(b.x, b.y)
        c.scale(b.facing * dp, dp)   // from here on: units are dp, +x is "forward", y=0 is the floor
        drawPose(c, b.pose, b.poseTime)
        c.restore()
    }

    protected abstract fun drawPose(c: Canvas, pose: Pose, t: Float)

    // ---------- helpers ----------

    protected fun oval(c: Canvas, l: Float, t: Float, r: Float, b: Float, p: Paint, outline: Boolean = true) {
        oval.set(l, t, r, b); c.drawOval(oval, p); if (outline) c.drawOval(oval, pLine)
    }

    protected fun circle(c: Canvas, x: Float, y: Float, r: Float, p: Paint, outline: Boolean = true) {
        c.drawCircle(x, y, r, p); if (outline) c.drawCircle(x, y, r, pLine)
    }

    protected fun fillPath(c: Canvas, p: Path, fillPaint: Paint, outline: Boolean = true) {
        c.drawPath(p, fillPaint); if (outline) c.drawPath(p, pLine)
    }

    /** Knock-off reach (0..1) at time t: reach, push at TAP_AT, retract, then rest. */
    protected fun knockExt(t: Float): Float {
        val p = t % PetBrain.KNOCK_CYCLE
        val reachStart = PetBrain.TAP_AT - 0.2f
        return when {
            p < reachStart -> 0f
            p < PetBrain.TAP_AT -> (p - reachStart) / 0.2f
            p < PetBrain.TAP_AT + 0.25f -> 1f - (p - PetBrain.TAP_AT) / 0.25f
            else -> 0f
        }
    }

    /** Head tilt (degrees) towards the viewer between knock-off taps. */
    protected fun knockLook(t: Float): Float {
        val p = t % PetBrain.KNOCK_CYCLE
        return if (p > 0.65f) kotlin.math.sin((p - 0.65f) / (PetBrain.KNOCK_CYCLE - 0.65f) * Math.PI.toFloat()) * 14f else 0f
    }

    /** A pair of big cute eyes centred on fx, at height ey. */
    protected fun eyes(c: Canvas, fx: Float, ey: Float, eyes: Eyes, gap: Float = 5.2f, size: Float = 1f) {
        val shut = eyes == Eyes.SLEEPY || (eyes != Eyes.HAPPY && blinking)
        for (side in 0..1) {
            val ex = if (side == 0) fx - gap else fx + gap
            val hw = 2.3f * size
            when {
                eyes == Eyes.HAPPY -> {        // ^ ^
                    path.reset(); path.moveTo(ex - hw, ey + 0.8f); path.quadTo(ex, ey - 2.6f * size, ex + hw, ey + 0.8f)
                    c.drawPath(path, pEyeLine)
                }
                shut -> {                       // contented closed eyes: gentle downward curves
                    path.reset(); path.moveTo(ex - hw, ey - 0.6f); path.quadTo(ex, ey + 1.8f * size, ex + hw, ey - 0.6f)
                    c.drawPath(path, pEyeLine)
                }
                else -> {
                    val w = (if (eyes == Eyes.WIDE) 2.9f else 2.4f) * size
                    val h = (if (eyes == Eyes.WIDE) 3.5f else 3.0f) * size
                    oval(c, ex - w, ey - h, ex + w, ey + h, pEye, outline = false)
                    c.drawCircle(ex + w * 0.35f, ey - h * 0.4f, w * 0.42f, pShine)
                    c.drawCircle(ex - w * 0.35f, ey + h * 0.45f, w * 0.2f, pShine)
                }
            }
        }
    }

    protected fun blush(c: Canvas, fx: Float, y: Float, gap: Float = 8.2f) {
        oval(c, fx - gap - 2f, y, fx - gap + 2f, y + 2.3f, pBlush, outline = false)
        oval(c, fx + gap - 2f, y, fx + gap + 2f, y + 2.3f, pBlush, outline = false)
    }

    /** Small "ω" mouth centred at (fx, y). */
    protected fun omegaMouth(c: Canvas, fx: Float, y: Float, w: Float = 2.4f) {
        path.reset(); path.moveTo(fx - w, y + 0.3f); path.quadTo(fx - w / 2, y + 1.9f, fx, y)
        path.quadTo(fx + w / 2, y + 1.9f, fx + w, y + 0.3f)
        c.drawPath(path, pMouth)
    }

    /**
     * Text that drifts up and fades every [period] seconds, kept readable when the pet faces left.
     * (x, y) is where it starts, in the pet's local frame.
     */
    protected fun floatText(c: Canvas, s: String, x: Float, y: Float, t: Float, period: Float, p: Paint, rise: Float = 12f) {
        val cycle = (t % period) / period
        val a = p.alpha
        p.alpha = ((1f - cycle) * 255).toInt()
        c.save(); c.scale(brain.facing, 1f)
        c.drawText(s, (x + cycle * 4f) * brain.facing, y - cycle * rise, p)
        c.restore()
        p.alpha = a
    }

    /** Speech bubble whose tail points at (x, y) in the pet's local frame. */
    protected fun speech(c: Canvas, s: String, x: Float, y: Float) {
        c.save(); c.scale(brain.facing, 1f)
        val cx = (x + 10f) * brain.facing
        val w = sayPaint.measureText(s) + 7f
        val top = y - 15f
        oval.set(cx - w / 2, top, cx + w / 2, top + 11f)
        path.reset(); path.moveTo(cx - 2f, top + 10.5f); path.lineTo(x * brain.facing, y); path.lineTo(cx + 2.5f, top + 10.5f); path.close()
        c.drawPath(path, pWhite); c.drawPath(path, pThinLine)
        c.drawRoundRect(oval, 4f, 4f, pWhite); c.drawRoundRect(oval, 4f, 4f, pThinLine)
        c.drawRect(cx - 2.2f, top + 9.6f, cx + 2.7f, top + 11.2f, pWhite)   // hide the seam under the tail
        c.drawText(s, cx, top + 8f, sayPaint)
        c.restore()
    }

    // ---------- props ----------

    fun drawProp(c: Canvas, p: Prop) {
        val a = p.alpha
        if (a <= 0f || p.state == PropState.HELD) return   // a held ball is drawn by the dog
        val layer = if (a < 1f) c.saveLayerAlpha(null, (a * 255).toInt()) else c.save()
        c.translate(p.x, p.y)
        c.scale(dp, dp)
        c.rotate(p.rot, 0f, -5f)
        when (p.kind) {
            Species.PROP_MUG -> {
                c.drawCircle(4.8f, -5.5f, 2.6f, pHandle); c.drawCircle(4.8f, -5.5f, 2.6f, pHandleIn)
                oval.set(-4.8f, -11f, 4.8f, 0f); c.drawRoundRect(oval, 2f, 2f, pMug); c.drawRoundRect(oval, 2f, 2f, pLine)
                c.drawCircle(-0.9f, -5.8f, 1.1f, pNose); c.drawCircle(0.9f, -5.8f, 1.1f, pNose)
                path.reset(); path.moveTo(-1.9f, -5.5f); path.lineTo(0f, -3.4f); path.lineTo(1.9f, -5.5f); path.close(); c.drawPath(path, pNose)
            }
            Species.PROP_PLANT -> {
                oval(c, -4.5f, -15f, -0.5f, -7f, pLeaf); oval(c, 0.5f, -16f, 4.5f, -7f, pLeaf); oval(c, -2f, -18f, 2f, -8f, pLeaf)
                path.reset(); path.moveTo(-5f, -8f); path.lineTo(5f, -8f); path.lineTo(3.8f, 0f); path.lineTo(-3.8f, 0f); path.close()
                fillPath(c, path, pPot)
            }
            Species.PROP_YARN -> {
                c.drawCircle(0f, -5f, 5f, pYarn)
                path.reset(); path.moveTo(-4f, -8f); path.quadTo(0f, -4f, 3.5f, -1.5f); c.drawPath(path, pYarnLine)
                path.reset(); path.moveTo(-4.8f, -4f); path.quadTo(-1f, -2f, 1f, 0f); c.drawPath(path, pYarnLine)
                path.reset(); path.moveTo(-1.5f, -9.8f); path.quadTo(2f, -7f, 4.8f, -5f); c.drawPath(path, pYarnLine)
                c.drawCircle(0f, -5f, 5f, pLine)
                path.reset(); path.moveTo(4f, -2f); path.quadTo(8f, 0f, 10f, -0.3f); c.drawPath(path, pYarnLine)
            }
            Species.PROP_BALL -> drawBallLocal(c, 0f, -4.6f)
            Species.PROP_MOUSE -> {
                // toy mouse, facing p.dir
                c.scale(p.dir, 1f)
                path.reset(); path.moveTo(-5.5f, -2f); path.quadTo(-10f, -6f, -12.5f, -1.5f); c.drawPath(path, pMouseTail)
                oval(c, -6f, -6.4f, 4f, 0f, pMouse)
                path.reset(); path.moveTo(2.5f, -4.8f); path.lineTo(7.4f, -1.6f); path.lineTo(2.5f, -0.4f); path.close()
                fillPath(c, path, pMouse)
                c.drawCircle(7.3f, -1.7f, 0.9f, pNose)
                circle(c, 0.5f, -6.2f, 2.1f, pMouse); c.drawCircle(0.5f, -6.2f, 1.1f, pPink)
                c.drawCircle(3.6f, -3.4f, 0.65f, pEye)
            }
            Species.PROP_BONE -> {
                c.drawRect(-4.5f, -3.4f, 4.5f, -1.4f, pBone)
                boneKnobs(c, pBone)
                c.drawLine(-4f, -3.4f, 4f, -3.4f, pThinLine); c.drawLine(-4f, -1.4f, 4f, -1.4f, pThinLine)
                boneKnobs(c, pThinLine)
                c.drawRect(-4.6f, -3.3f, 4.6f, -1.5f, pBone)
            }
            Species.PROP_CRACKER -> {
                oval.set(-4.5f, -8f, 4.5f, 0f); c.drawRoundRect(oval, 1.2f, 1.2f, pCracker); c.drawRoundRect(oval, 1.2f, 1.2f, pLine)
                for (i in 0..5) c.drawCircle(-2f + (i % 3) * 2f, if (i < 3) -5.6f else -2.6f, 0.55f, pCrackerDot)
            }
        }
        c.restoreToCount(layer)
    }

    /** The red ball, centred at (cx, cy) in the current units (dp inside a pet or prop frame). */
    protected fun drawBallLocal(c: Canvas, cx: Float, cy: Float) {
        c.drawCircle(cx, cy, 4.6f, pBall)
        path.reset(); path.moveTo(cx - 4.3f, cy - 1.4f); path.quadTo(cx, cy + 1.4f, cx + 4.3f, cy - 1.4f); c.drawPath(path, pBallStripe)
        c.drawCircle(cx, cy, 4.6f, pLine)
        c.drawCircle(cx - 1.6f, cy - 2.2f, 1f, pShine)
    }

    private fun boneKnobs(c: Canvas, p: Paint) {
        for (i in 0..3) c.drawCircle(if (i < 2) -5.2f else 5.2f, if (i % 2 == 0) -3.8f else -1.2f, 1.7f, p)
    }

    companion object {
        fun forSpecies(dp: Float, brain: PetBrain, rng: Random = Random.Default): PetPainter = when (brain.species.id) {
            "dog" -> DogPainter(dp, brain, rng)
            "otter" -> OtterPainter(dp, brain, rng)
            "owl" -> OwlPainter(dp, brain, rng)
            "parrot" -> ParrotPainter(dp, brain, rng)
            else -> CatPainter(dp, brain, rng)
        }
    }
}
