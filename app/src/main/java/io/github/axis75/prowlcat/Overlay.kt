package io.github.axis75.prowlcat

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager

/**
 * Accessibility-overlay window params. All our windows use the same flags and TOP|START gravity, so
 * lp.x / lp.y share one coordinate space ("overlay space"); the pet's position is kept in that space.
 */
fun overlayParams(w: Int, h: Int, touchable: Boolean) = WindowManager.LayoutParams(
    w, h,
    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
    (if (touchable) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) or
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
    PixelFormat.TRANSLUCENT
).apply {
    gravity = Gravity.TOP or Gravity.START
    if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    if (Build.VERSION.SDK_INT >= 30) fitInsetsTypes = 0
}

@SuppressLint("ViewConstructor")
class SpriteView(ctx: Context, private val drawFn: (Canvas) -> Unit) : View(ctx) {
    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
    override fun onDraw(c: Canvas) = drawFn(c)
}

/** Geometry of one pane, for the scanner's origin calibration (read from the scan thread). */
class PaneInfo(val width: Int, val height: Int, val lpX: Int, val lpY: Int, val movedAt: Long)

/**
 * A small, non-touchable "window" that a sprite is drawn into, made of **two** overlay windows (panes).
 *
 * Why two: moving a window is applied by the window manager separately from the app's next drawn frame,
 * so for a frame or so the new picture can appear at the old position (or vice versa). That showed up as
 * ghost flashes of the pet behind where it was. So a pane that has the sprite in it is never moved:
 *  1. when the sprite nears the edge of the active pane, the empty spare pane is moved ahead of it;
 *  2. once the spare has arrived (its on-screen location changed, or after [SETTLE_MAX_MS]), the sprite is
 *     drawn in the spare and it becomes the active pane;
 *  3. the old pane keeps its last frame for one more frame, then is cleared. Both panes are correctly
 *     placed by then, so the overlap is in the same spot and invisible.
 *  4. The idle pane has window alpha 0, so the compositor can skip it; it's made opaque (while still empty)
 *     when it's moved for the next handoff.
 *
 * The draw callback receives a canvas already translated so it can draw in overlay coordinates.
 */
class SpriteWindow(
    private val ctx: Context,
    private val wm: WindowManager,
    val widthPx: Int, val heightPx: Int,
    /** Where the tracked point sits when a pane is placed, as a fraction of the height from the top. */
    private val anchorY: Float,
    /** Keep the tracked point at least this far (px) from each edge: left/right, top, bottom. */
    private val marginX: Int, private val marginTop: Int, private val marginBottom: Int,
    private val draw: (Canvas) -> Unit,
) {
    private inner class Pane(val index: Int) {
        // Panes differ in height by 1 px so the scanner can tell them apart in getWindows().
        val lp = overlayParams(widthPx, heightPx + index, touchable = false)
        val view = SpriteView(ctx) { c ->
            if (shows(index)) { c.translate(-lp.x.toFloat(), -lp.y.toFloat()); draw(c) }
        }
        @Volatile var snapX = 0
        @Volatile var snapY = 0
        @Volatile var movedAt = 0L
    }

    private val panes = arrayOf(Pane(0), Pane(1))
    private var active = 0
    private var pending = -1          // spare pane on its way to a new position
    private var pendingSince = 0L
    private val pendingLoc0 = IntArray(2)
    private val tmpLoc = IntArray(2)
    private var linger = -1           // previous active pane, still showing its last frame
    private var lastX = 0f; private var lastY = 0f; private var lastT = 0L

    var attached = false; private set
    /** Number of pane moves (window-manager calls), for diagnostics/tests. */
    var moves = 0; private set
    /** Frames where the sprite got within half a margin of its pane's edge (it may be clipped), and total frames. */
    var tightFrames = 0; private set
    var frames = 0; private set
    var handoffs = 0; private set
    var handoffMsTotal = 0L; private set

    private fun shows(i: Int) = i == active || i == linger

    fun panes(): List<PaneInfo> = panes.map { PaneInfo(it.lp.width, it.lp.height, it.snapX, it.snapY, it.movedAt) }

    fun attach(px: Float, py: Float) {
        if (attached) return
        active = 0; pending = -1; linger = -1
        for (p in panes) {
            place(p, px, py)
            p.lp.alpha = if (p.index == active) 1f else 0f   // idle pane: fully transparent, so not composited
            wm.addView(p.view, p.lp)
        }
        lastX = px; lastY = py; lastT = SystemClock.uptimeMillis()
        attached = true
    }

    fun detach() {
        if (!attached) return
        for (p in panes) runCatching { wm.removeView(p.view) }
        attached = false
    }

    /** Called every frame with the tracked point: hands over between panes as needed, then redraws. */
    fun follow(px: Float, py: Float) {
        if (!attached) return
        val now = SystemClock.uptimeMillis()
        val dt = ((now - lastT) / 1000f).coerceAtLeast(0.001f)
        val vx = ((px - lastX) / dt).coerceIn(-3000f, 3000f)
        val vy = ((py - lastY) / dt).coerceIn(-3000f, 3000f)
        lastX = px; lastY = py; lastT = now

        if (linger >= 0) {
            // now clear it, and make it fully transparent so the system skips it until it's needed again
            val l = linger; linger = -1
            panes[l].view.invalidate()
            panes[l].lp.alpha = 0f
            runCatching { wm.updateViewLayout(panes[l].view, panes[l].lp) }
        }

        if (pending >= 0) {
            panes[pending].view.getLocationOnScreen(tmpLoc)
            val moved = tmpLoc[0] != pendingLoc0[0] || tmpLoc[1] != pendingLoc0[1]
            val waited = now - pendingSince
            if ((moved && waited >= SETTLE_MIN_MS) || waited >= SETTLE_MAX_MS) {
                linger = active; active = pending; pending = -1
                handoffs++; handoffMsTotal += waited
            }
        } else if (outside(panes[active], px, py, early = true)) {
            val spare = 1 - active
            panes[spare].view.getLocationOnScreen(pendingLoc0)
            // aim a little ahead so a fast-moving sprite is still inside the spare when it arrives
            // (capped: a fast jump would otherwise overshoot and start the sprite near the new pane's edge)
            val leadX = (vx * LEAD_S).coerceIn(-marginX * 0.6f, marginX * 0.6f)
            val leadY = (vy * LEAD_S).coerceIn(-marginBottom * 0.6f, marginTop * 0.6f)
            place(panes[spare], px + leadX, py + leadY)
            panes[spare].lp.alpha = 1f        // still empty, so becoming opaque now shows nothing
            moves++
            runCatching { wm.updateViewLayout(panes[spare].view, panes[spare].lp) }
            pending = spare; pendingSince = now
        }
        panes[active].view.invalidate()
        frames++
        val a = panes[active].lp
        val rx = px - a.x; val ry = py - a.y
        if (rx < marginX / 2 || rx > widthPx - marginX / 2 || ry < marginTop / 2 || ry > heightPx - marginBottom / 2) tightFrames++
    }

    /** With early = true the trigger zone is wider, so the handoff starts before the sprite reaches the margin. */
    private fun outside(p: Pane, px: Float, py: Float, early: Boolean = false): Boolean {
        val k = if (early) EARLY else 1f
        val rx = px - p.lp.x; val ry = py - p.lp.y
        return rx < marginX * k || rx > widthPx - marginX * k || ry < marginTop * k || ry > heightPx - marginBottom * k
    }

    private fun place(p: Pane, px: Float, py: Float) {
        p.lp.x = (px - widthPx / 2f).toInt()
        p.lp.y = (py - heightPx * anchorY).toInt()
        p.snapX = p.lp.x; p.snapY = p.lp.y
        p.movedAt = SystemClock.uptimeMillis()
    }

    companion object {
        private const val SETTLE_MIN_MS = 16L
        private const val SETTLE_MAX_MS = 120L
        private const val LEAD_S = 0.15f
        private const val EARLY = 1.3f
    }
}
