package com.example.prowlcat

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
 * lp.x / lp.y share one coordinate space ("overlay space"); the cat's position is kept in that space.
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

/**
 * A small, non-touchable window that something is drawn into. It is only moved (an IPC to the window
 * manager) when the tracked point gets close to its edge, so most frames just redraw a small buffer.
 *
 * The draw callback receives a canvas already translated so it can draw in overlay coordinates.
 */
class SpriteWindow(
    ctx: Context,
    private val wm: WindowManager,
    val widthPx: Int, val heightPx: Int,
    /** Where the tracked point sits when the window recentres, as a fraction of the height from the top. */
    private val anchorY: Float,
    /** Keep the tracked point at least this far (px) from each edge: left/right, top, bottom. */
    private val marginX: Int, private val marginTop: Int, private val marginBottom: Int,
    draw: (Canvas) -> Unit,
) {
    val lp = overlayParams(widthPx, heightPx, touchable = false)
    private val view = SpriteView(ctx) { c ->
        c.translate(-lp.x.toFloat(), -lp.y.toFloat())
        draw(c)
    }
    var attached = false; private set
    /** Number of window moves (window-manager calls), for diagnostics/tests. */
    var moves = 0; private set

    /** uptimeMillis of the last move, so the scanner only calibrates against a window that is settled. */
    @Volatile var lastMovedAt = 0L; private set
    @Volatile var snapX = 0; private set
    @Volatile var snapY = 0; private set

    fun attach(px: Float, py: Float) {
        if (attached) return
        place(px, py)
        wm.addView(view, lp)
        attached = true
    }

    fun detach() {
        if (!attached) return
        runCatching { wm.removeView(view) }
        attached = false
    }

    /** Recentres the window on (px, py) if the point is near the edge, then redraws. */
    fun follow(px: Float, py: Float) {
        if (!attached) return
        val rx = px - lp.x; val ry = py - lp.y
        if (rx < marginX || rx > widthPx - marginX || ry < marginTop || ry > heightPx - marginBottom) {
            place(px, py)
            moves++
            runCatching { wm.updateViewLayout(view, lp) }
        }
        view.invalidate()
    }

    private fun place(px: Float, py: Float) {
        lp.x = (px - widthPx / 2f).toInt()
        lp.y = (py - heightPx * anchorY).toInt()
        snapX = lp.x; snapY = lp.y
        lastMovedAt = SystemClock.uptimeMillis()
    }
}
