package io.github.axis75.prowlcat

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.view.Choreographer
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import kotlin.math.abs

/**
 * Runs the animation loop and owns the overlay windows:
 *  - pet window: small, moves only when the pet nears its edge;
 *  - prop window: small, exists only while something is being knocked off;
 *  - hit window: invisible touch target over the pet, moved at most 10x/s;
 *  - debug window: full screen, exists only while "show ledges" is on, redrawn only after scans.
 *
 * Frame rate adapts to what the pet is doing (see [targetFps]).
 */
class PetEngine(
    private val ctx: Context,
    private val wm: WindowManager,
    private val dp: Float,
    species: Species,
    private val onTap: () -> Unit,
    private val onLongPress: () -> Unit,
) : Choreographer.FrameCallback {
    val brain = PetBrain(dp, species)
    private val painter = PetPainter.forSpecies(dp, brain)

    private val petWin = SpriteWindow(ctx, wm, (240 * dp).toInt(), (230 * dp).toInt(), anchorY = 0.58f,
        // room below the feet too: tails hang over ledges and the parrot hangs upside down
        marginX = (44 * dp).toInt(), marginTop = (64 * dp).toInt(), marginBottom = (50 * dp).toInt()) { c -> painter.drawPet(c) }
    private val propWin = SpriteWindow(ctx, wm, (120 * dp).toInt(), (140 * dp).toInt(), anchorY = 0.6f,
        marginX = (18 * dp).toInt(), marginTop = (24 * dp).toInt(), marginBottom = (8 * dp).toInt()) { c -> brain.prop?.let { painter.drawProp(c, it) } }

    private var debugView: SpriteView? = null
    private var ledges: List<Ledge> = emptyList()
    private var debugText = ""

    private var hitView: View? = null
    private val hitLp = overlayParams((64 * dp).toInt(), (58 * dp).toInt(), touchable = true)
    private var hitMovedAt = 0L

    private var running = false
    val isRunning get() = running

    /** Diagnostics: frames drawn, and window-manager calls made to move windows. */
    var frames = 0L; private set
    /** Frames drawn in the last full second. */
    var recentFps = 0; private set
    private var fpsWindowStart = 0L
    private var fpsWindowFrames = 0
    var hitMoves = 0L; private set
    val petMoves get() = petWin.moves
    val propMoves get() = propWin.moves
    /** Share of pet-window frames where the pet was close enough to the pane edge to risk clipping. */
    val avgHandoffMs get() = if (petWin.handoffs == 0) 0L else petWin.handoffMsTotal / petWin.handoffs
    val tightShare get() = if (petWin.frames == 0) 0.0 else petWin.tightFrames.toDouble() / petWin.frames
    private var lastNs = 0L
    private val choreographer = Choreographer.getInstance()

    /** Cat window geometry for the scanner's calibration (read from the scan thread). */
    fun petWindowPanes(): List<PaneInfo> = petWin.panes()

    // ---------- lifecycle ----------

    @SuppressLint("ClickableViewAccessibility")
    fun attach() {
        petWin.attach(brain.x, brain.y)
        val gestures = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapUp(e: MotionEvent): Boolean { onTap(); return true }
            override fun onLongPress(e: MotionEvent) { onLongPress() }
        })
        val h = View(ctx).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setOnTouchListener { _, ev -> gestures.onTouchEvent(ev) }
        }
        positionHit(force = true)
        wm.addView(h, hitLp)
        hitView = h
    }

    fun detach() {
        stop()
        petWin.detach(); propWin.detach()
        hitView?.let { runCatching { wm.removeView(it) } }; hitView = null
        setShowLedges(false)
    }

    val hitTarget: View? get() = hitView

    fun start() { if (!running) { running = true; lastNs = 0; choreographer.postFrameCallback(this) } }
    fun stop() { running = false; choreographer.removeFrameCallback(this) }

    // ---------- data from the scanner ----------

    fun setLedges(l: List<Ledge>, w: Float, h: Float, debug: String) {
        ledges = l; debugText = debug
        brain.updateLedges(l, w, h)
        debugView?.invalidate()
    }

    fun setShowLedges(on: Boolean) {
        if (on && debugView == null) {
            val v = SpriteView(ctx) { c -> painter.drawLedges(c, ledges, debugText, c.height) }
            wm.addView(v, overlayParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, false))
            debugView = v
        } else if (!on) {
            debugView?.let { runCatching { wm.removeView(it) } }; debugView = null
        }
    }

    // ---------- frame loop ----------

    /** Fast motion gets 60 fps, other movement 30, sitting/sleeping (most of the time) 12. */
    private fun targetFps(): Int {
        val ps = brain.prop?.state
        if (ps == PropState.FALLING || ps == PropState.ROLLING) return 60
        return when (brain.pose) {
            Pose.JUMP, Pose.FALL, Pose.RUN, Pose.CHASE -> 60
            Pose.WALK, Pose.CROUCH, Pose.KNOCK, Pose.SPECIAL, Pose.STALK, Pose.PIN, Pose.CARRY -> 30
            Pose.SIT, Pose.SLEEP -> 12
        }
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        val dt = if (lastNs == 0L) 0f else ((frameTimeNanos - lastNs) / 1e9f).coerceAtMost(0.1f)
        lastNs = frameTimeNanos
        brain.update(dt)
        painter.tick(dt)
        frames++
        fpsWindowFrames++
        if (frameTimeNanos - fpsWindowStart >= 1_000_000_000L) {
            recentFps = fpsWindowFrames; fpsWindowFrames = 0; fpsWindowStart = frameTimeNanos
        }

        petWin.follow(brain.x, brain.y)
        val p = brain.prop
        if (p != null && p.state != PropState.HELD) { if (!propWin.attached) propWin.attach(p.x, p.y); propWin.follow(p.x, p.y) }
        else if (propWin.attached) propWin.detach()
        positionHit(force = false)

        val fps = targetFps()
        if (fps >= 60) choreographer.postFrameCallback(this)
        // Delay, then wait for the next vsync. The small margin keeps us from missing a vsync and halving the rate.
        else choreographer.postFrameCallbackDelayed(this, (1000L / fps - 6).coerceAtLeast(0))
    }

    /** Keep the touch target over the pet, but only touch the window manager when needed (≤10 Hz). */
    private fun positionHit(force: Boolean) {
        val now = SystemClock.uptimeMillis()
        if (!force && now - hitMovedAt < 100) return
        val nx = (brain.x - hitLp.width / 2f).toInt()
        val ny = (brain.y - hitLp.height + 4 * dp).toInt()
        if (force || abs(nx - hitLp.x) >= 4 * dp || abs(ny - hitLp.y) >= 4 * dp) {
            hitLp.x = nx; hitLp.y = ny; hitMovedAt = now
            if (!force) hitMoves++
            hitView?.let { runCatching { wm.updateViewLayout(it, hitLp) } }
        }
    }
}
