package io.github.axis75.prowlcat

import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/** A horizontal surface the pet can stand on: y is the surface, x1..x2 its extent (overlay coords). */
data class Ledge(val y: Float, val x1: Float, val x2: Float) {
    val width get() = x2 - x1
    fun covers(x: Float, margin: Float = 0f) = x >= x1 - margin && x <= x2 + margin
}

/**
 * Turns the accessibility window/node tree into a list of ledges.
 *
 * Each visible node's top edge is a candidate ledge. Windows are processed top-most first so that
 * edges hidden behind a higher window (e.g. app content under the keyboard) are clipped away.
 */
class LedgeScanner(private val dp: Float) {
    private val minWidth = 40 * dp
    private val minHeight = 10 * dp
    private val mergeTol = 3 * dp
    private val maxNodes = 2500
    /** Nodes visited by the last scan (diagnostics). */
    @Volatile var lastNodeCount = 0; private set

    fun scan(
        windows: List<AccessibilityWindowInfo>,
        offsetX: Int, offsetY: Int,
        viewW: Int, viewH: Int,
    ): List<Ledge> {
        val raw = ArrayList<Ledge>()
        val covered = ArrayList<Rect>() // bounds of windows above the one being processed
        val r = Rect()
        val wr = Rect()
        var visited = 0

        for (w in windows.sortedByDescending { it.layer }) {
            if (w.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue
            w.getBoundsInScreen(wr)
            val root = w.root
            if (root != null) {
                var count = 0
                val stack = ArrayDeque<AccessibilityNodeInfo>()
                stack.addLast(root)
                while (stack.isNotEmpty()) {
                    val n = stack.removeLast()
                    if (count++ < maxNodes && n.isVisibleToUser) {
                        visited++
                        n.getBoundsInScreen(r)
                        if (r.intersect(wr) && r.width() >= minWidth && r.height() >= minHeight) {
                            if (covered.none { r.top >= it.top && r.top < it.bottom && it.right > r.left && it.left < r.right }) {
                                // fast path (the common case): nothing above overlaps this edge, no clipping needed
                                raw += Ledge((r.top - offsetY).toFloat(), (r.left - offsetX).toFloat(), (r.right - offsetX).toFloat())
                            } else for ((a, b) in subtractCovered(r.top, r.left, r.right, covered)) {
                                if (b - a >= minWidth) raw += Ledge(
                                    (r.top - offsetY).toFloat(),
                                    (a - offsetX).toFloat(), (b - offsetX).toFloat()
                                )
                            }
                        }
                        for (i in 0 until n.childCount) n.getChild(i)?.let { stack.addLast(it) }
                    }
                    recycle(n)
                }
            }
            covered += Rect(wr)
        }

        lastNodeCount = visited
        // Ledges right at the very top of the screen aren't useful perches.
        val usable = raw.filter { it.y > 4 * dp && it.y < viewH - 4 * dp }
        val merged = merge(usable)
        // The bottom of the screen is always a floor.
        return merged + Ledge(viewH.toFloat(), 0f, viewW.toFloat())
    }

    /** Horizontal interval [l,r) at row y, minus the parts covered by any rect in [covered]. */
    private fun subtractCovered(y: Int, l: Int, r: Int, covered: List<Rect>): List<Pair<Int, Int>> {
        var parts = listOf(l to r)
        for (c in covered) {
            if (y < c.top || y >= c.bottom) continue
            parts = parts.flatMap { (a, b) ->
                buildList {
                    if (c.left > a) add(a to minOf(b, c.left))
                    if (c.right < b) add(maxOf(a, c.right) to b)
                }.filter { it.second > it.first }
            }
            if (parts.isEmpty()) break
        }
        return parts
    }

    /** Merge ledges at (nearly) the same height whose spans overlap or touch. */
    private fun merge(ledges: List<Ledge>): List<Ledge> {
        val out = ArrayList<Ledge>()
        for (l in ledges.sortedWith(compareBy({ it.y }, { it.x1 }))) {
            val i = out.indexOfLast { kotlin.math.abs(it.y - l.y) <= mergeTol && l.x1 <= it.x2 + 1 }
            if (i >= 0) {
                val m = out[i]
                out[i] = Ledge(minOf(m.y, l.y), minOf(m.x1, l.x1), maxOf(m.x2, l.x2))
            } else out += l
        }
        return out
    }

    @Suppress("DEPRECATION")
    private fun recycle(n: AccessibilityNodeInfo) {
        if (Build.VERSION.SDK_INT < 33) n.recycle()
    }
}
