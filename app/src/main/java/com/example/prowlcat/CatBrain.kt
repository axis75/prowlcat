package com.example.prowlcat

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

enum class Pose { SIT, WALK, RUN, CROUCH, JUMP, FALL, SLEEP, KNEAD, BAT, KNOCK }

/** Poses in which the cat is standing on a ledge (and should ride along with it / fall if it vanishes). */
private val GROUNDED = setOf(Pose.SIT, Pose.WALK, Pose.RUN, Pose.CROUCH, Pose.SLEEP, Pose.KNEAD, Pose.BAT, Pose.KNOCK)

enum class PropState { RESTING, FALLING, LANDED }

/** Something small for the cat to push off a ledge. (x, y) = bottom centre. kind picks the drawing. */
class Prop(val kind: Int, var x: Float, var y: Float) {
    var vx = 0f; var vy = 0f; var rot = 0f; var vrot = 0f
    var state = PropState.RESTING
    var age = 0f          // seconds in the current state
    val alpha get() = if (state == PropState.LANDED) (1f - (age - 1.5f)).coerceIn(0f, 1f) else 1f
}

/**
 * Behaviour + physics. Positions are in overlay pixels; (x, y) is the point between the cat's feet.
 */
class CatBrain(private val dp: Float) {
    var x = 200f; var y = 0f
    var facing = 1f
    var pose = Pose.FALL; private set
    var poseTime = 0f; private set
    var vy = 0f; private set
    var prop: Prop? = null; private set

    val halfWidth = 22 * dp
    private val walkSpeed = 55 * dp
    private val runSpeed = 210 * dp
    private val gravity = 2200 * dp
    private val maxJumpDx = 260 * dp
    private val maxJumpUp = 450 * dp
    private val maxJumpDown = 600 * dp
    private val snapTol = 48 * dp
    private val pawReach = 24 * dp      // distance from cat centre to the prop it is pushing

    private var ledges: List<Ledge> = emptyList()
    private var ledge: Ledge? = null
    private var timer = 1f
    private var walkTarget = 0f
    private var afterWalk: (() -> Unit)? = null
    private var screenW = 1000f
    private var screenH = 0f

    // jump parameters
    private var sx = 0f; private var sy = 0f; private var tx = 0f; private var ty = 0f
    private var jDur = 0.5f; private var jH = 0f

    // knock-off state
    private var knockDir = 1f
    private var knockEdge = 0f
    private var lastTap = -1

    private fun setPose(p: Pose, t: Float = 0f) { pose = p; poseTime = 0f; timer = t }

    /** Called whenever the screen content is re-scanned. Keeps a grounded cat attached to its ledge. */
    fun updateLedges(newLedges: List<Ledge>, width: Float, height: Float) {
        ledges = newLedges
        screenW = width
        screenH = height
        if (pose in GROUNDED) {
            val l = findLedgeNear(x, y, snapTol)
            if (l == null) { ledge = null; vy = 0f; afterWalk = null; setPose(Pose.FALL) }
            else {
                ledge = l; y = l.y
                walkTarget = walkTarget.coerceIn(l.x1 + halfWidth, max(l.x1 + halfWidth, l.x2 - halfWidth))
                    .coerceIn(halfWidth, max(halfWidth, screenW - halfWidth))
            }
        }
        prop?.let { p ->
            if (p.state == PropState.RESTING) {
                val l = ledges.filter { it.covers(p.x) && abs(it.y - p.y) <= snapTol }.minByOrNull { abs(it.y - p.y) }
                if (l == null) { p.state = PropState.FALLING; p.age = 0f } else p.y = l.y
            }
        }
    }

    private fun findLedgeNear(px: Float, py: Float, tol: Float): Ledge? =
        ledges.filter { it.covers(px, -halfWidth * 0.3f) && abs(it.y - py) <= tol }
            .minByOrNull { abs(it.y - py) }

    fun update(dt: Float) {
        poseTime += dt
        when (pose) {
            Pose.SIT, Pose.SLEEP, Pose.BAT -> { timer -= dt; if (timer <= 0) decide() }
            Pose.KNEAD -> {
                timer -= dt
                if (timer <= 0) { if (Random.nextFloat() < 0.5f) setPose(Pose.SLEEP, Random.nextFloat() * 8 + 8) else decide() }
            }
            Pose.WALK, Pose.RUN -> {
                val d = walkTarget - x
                facing = if (d >= 0) 1f else -1f
                val step = (if (pose == Pose.RUN) runSpeed else walkSpeed) * dt
                if (abs(d) <= step) {
                    x = walkTarget
                    val next = afterWalk; afterWalk = null
                    if (next != null) next() else setPose(Pose.SIT, Random.nextFloat() * 3 + 2)
                } else x += step * facing
            }
            Pose.KNOCK -> updateKnock()
            Pose.CROUCH -> { timer -= dt; if (timer <= 0) setPose(Pose.JUMP) }
            Pose.JUMP -> {
                val p = min(1f, poseTime / jDur)
                x = sx + (tx - sx) * p
                y = sy + (ty - sy) * p - jH * 4 * p * (1 - p)
                if (p >= 1f) land(findLedgeNear(tx, ty, snapTol))
            }
            Pose.FALL -> {
                vy += gravity * dt
                val ny = y + vy * dt
                val hit = ledges.filter { it.covers(x, -halfWidth * 0.3f) && it.y >= y - 1 && it.y <= ny }
                    .minByOrNull { it.y }
                when {
                    hit != null -> land(hit)
                    screenH > 0 && ny >= screenH -> land(Ledge(screenH, 0f, screenW))   // safety floor
                    else -> y = ny
                }
            }
        }
        x = x.coerceIn(halfWidth, max(halfWidth, screenW - halfWidth))
        updateProp(dt)
    }

    private fun land(l: Ledge?) {
        if (l == null) { vy = 0f; ledge = null; setPose(Pose.FALL); return }
        ledge = l; y = l.y; vy = 0f
        setPose(Pose.SIT, Random.nextFloat() * 2 + 1.5f)
    }

    private fun walkTo(target: Float, run: Boolean, then: (() -> Unit)? = null) {
        walkTarget = target.coerceIn(halfWidth, max(halfWidth, screenW - halfWidth)); afterWalk = then
        setPose(if (run) Pose.RUN else Pose.WALK)
    }

    private fun decide() {
        val l = ledge ?: run { setPose(Pose.FALL); return }
        val lo = l.x1 + halfWidth; val hi = l.x2 - halfWidth
        val r = Random.nextFloat()
        when {
            r < 0.28f && tryJump() -> {}
            r < 0.45f && hi - lo > halfWidth -> walkTo(lo + Random.nextFloat() * (hi - lo), run = false)
            r < 0.52f && hi - lo > halfWidth * 4 -> {
                // zoomies: dash to the far end, sometimes dash back again
                val far = if (x - lo > hi - x) lo else hi
                val back = if (far == lo) hi else lo
                walkTo(far, run = true) {
                    if (Random.nextFloat() < 0.5f) walkTo(back, run = true) else setPose(Pose.SIT, 2f)
                }
            }
            r < 0.62f && tryKnock(l) -> {}
            r < 0.70f -> setPose(Pose.BAT, Random.nextFloat() * 2 + 2.5f)
            r < 0.77f -> setPose(Pose.KNEAD, Random.nextFloat() * 4 + 4)
            r < 0.88f -> setPose(Pose.SLEEP, Random.nextFloat() * 8 + 6)
            else -> setPose(Pose.SIT, Random.nextFloat() * 3 + 1)
        }
    }

    /** The cat was tapped: walk, run or jump, roughly a third each. Ignored while airborne. */
    fun poke() {
        if (pose !in GROUNDED || pose == Pose.CROUCH) return
        val l = ledge ?: return
        afterWalk = null
        prop?.let { if (it.state == PropState.RESTING) prop = null }   // abandon any knock-off in progress
        val lo = max(l.x1 + halfWidth, halfWidth)
        val hi = min(l.x2 - halfWidth, screenW - halfWidth)
        val roomy = hi - lo > halfWidth
        when (Random.nextInt(3)) {
            0 -> if (roomy) walkTo(farPoint(lo, hi), run = false) else if (!tryJump()) setPose(Pose.SIT, 2f)
            1 -> if (roomy) walkTo(if (x - lo > hi - x) lo else hi, run = true) { setPose(Pose.SIT, 2f) }
                 else if (!tryJump()) setPose(Pose.SIT, 2f)
            else -> if (!tryJump()) { if (roomy) walkTo(if (x - lo > hi - x) lo else hi, run = true) else setPose(Pose.SIT, 2f) }
        }
    }

    /** A random point on [lo, hi], preferring one well away from where the cat is now. */
    private fun farPoint(lo: Float, hi: Float): Float {
        repeat(4) { val t = lo + Random.nextFloat() * (hi - lo); if (abs(t - x) > 40 * dp) return t }
        return if (x - lo > hi - x) lo else hi
    }

    // ---------- knocking things off ledges ----------

    private fun tryKnock(l: Ledge): Boolean {
        if (prop != null || l.width < halfWidth * 4) return false
        // Pick an edge the prop can actually fall off (not the screen edge).
        val edges = listOf(1f to l.x2, -1f to l.x1).filter { (_, e) -> e > 12 * dp && e < screenW - 12 * dp }
        val (d, e) = edges.randomOrNull() ?: return false
        knockDir = d; knockEdge = e
        val p = Prop(Random.nextInt(3), e - d * 7 * dp, l.y)
        prop = p
        walkTo(p.x - d * pawReach, run = false) {
            facing = d; lastTap = -1
            setPose(Pose.KNOCK, 0f)
        }
        return true
    }

    private fun updateKnock() {
        val p = prop
        if (p == null || p.state != PropState.RESTING) { setPose(Pose.SIT, 2.5f); return }
        facing = knockDir
        val tap = ((poseTime - TAP_AT) / KNOCK_CYCLE).toInt().let { if (poseTime < TAP_AT) -1 else it }
        if (tap > lastTap) {
            lastTap = tap
            p.x += knockDir * (1f + Random.nextFloat() * 2.5f) * dp
            x = p.x - knockDir * pawReach
            if (knockDir * (p.x - knockEdge) > 0f) {
                // over it goes
                p.state = PropState.FALLING; p.age = 0f
                p.vx = knockDir * 45 * dp; p.vy = -60 * dp; p.vrot = knockDir * (250f + Random.nextFloat() * 200f)
                setPose(Pose.SIT, Random.nextFloat() * 2 + 2.5f)   // sit and admire the result
            }
        }
    }

    private fun updateProp(dt: Float) {
        val p = prop ?: return
        p.age += dt
        when (p.state) {
            PropState.RESTING -> if (p.age > 40f) prop = null   // abandoned; tidy up
            PropState.FALLING -> {
                p.vy += gravity * dt
                val ny = p.y + p.vy * dt
                p.x += p.vx * dt; p.rot += p.vrot * dt
                val hit = if (p.vy > 0) ledges.filter { it.covers(p.x) && it.y >= p.y - 1 && it.y <= ny }.minByOrNull { it.y } else null
                if (hit == null) p.y = ny
                else {
                    p.y = hit.y
                    if (p.vy > 350 * dp) { p.vy = -p.vy * 0.3f; p.vx *= 0.5f; p.vrot *= 0.5f }
                    else { p.state = PropState.LANDED; p.age = 0f; p.rot = if (abs(p.rot % 180f) > 45f) 90f * knockDir else 0f }
                }
                if (p.y > 10000 * dp) prop = null
            }
            PropState.LANDED -> if (p.age > 2.5f) prop = null
        }
    }

    // ---------- jumping ----------

    private fun tryJump(): Boolean {
        val cur = ledge
        val candidates = ledges.filter { l ->
            l != cur && l.width >= halfWidth * 2 &&
                (l.y - y) in -maxJumpUp..maxJumpDown && abs(l.y - y) > 12 * dp &&
                gapTo(l) <= maxJumpDx
        }
        // Nothing in range: if stuck low down, make a big leap to the nearest ledge above instead.
        val target = candidates.randomOrNull()
            ?: ledges.filter { it.y < y - 12 * dp && it.width >= halfWidth * 2 && gapTo(it) <= maxJumpDx }
                .maxByOrNull { it.y }
            ?: return false
        val lo = max(target.x1 + halfWidth, x - maxJumpDx)
        val hi = min(target.x2 - halfWidth, x + maxJumpDx)
        sx = x; sy = y
        tx = if (hi > lo) lo + Random.nextFloat() * (hi - lo) else (target.x1 + target.x2) / 2
        ty = target.y
        val rise = max(0f, sy - ty)
        jH = 35 * dp + rise * 0.6f
        val dist = kotlin.math.hypot(tx - sx, ty - sy)
        jDur = 0.35f + dist / (900 * dp)
        facing = if (tx >= sx) 1f else -1f
        ledge = null
        setPose(Pose.CROUCH, 0.35f)
        return true
    }

    private fun gapTo(l: Ledge): Float = when {
        x < l.x1 -> l.x1 - x
        x > l.x2 -> x - l.x2
        else -> 0f
    }

    /** For previews/tests only. */
    fun debugSetPose(p: Pose, t: Float) { pose = p; poseTime = t; timer = 1e9f }
    fun debugSetProp(p: Prop?) { prop = p }

    /** Progress through the current jump, used to tilt the sprite. */
    fun jumpProgress(): Float = if (pose == Pose.JUMP) min(1f, poseTime / jDur) else 0f

    companion object {
        /** Knock-off animation: one paw tap every KNOCK_CYCLE seconds; the push lands at TAP_AT into each cycle. */
        const val KNOCK_CYCLE = 1.3f
        const val TAP_AT = 0.3f
    }
}
