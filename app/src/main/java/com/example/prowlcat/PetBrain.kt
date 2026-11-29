package com.example.prowlcat

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Generic poses. SPECIAL plays species action number [PetBrain.special] (see [Species.specials]).
 * For flyers, JUMP is a flight between two points and FALL is a flutter down.
 */
enum class Pose { SIT, WALK, RUN, CROUCH, JUMP, FALL, SLEEP, KNOCK, SPECIAL }

/** Poses in which the pet is standing on a ledge (and should ride along with it / fall if it vanishes). */
private val GROUNDED = setOf(Pose.SIT, Pose.WALK, Pose.RUN, Pose.CROUCH, Pose.SLEEP, Pose.KNOCK, Pose.SPECIAL)

enum class PropState { RESTING, FALLING, LANDED }

/** Something small for the pet to push off a ledge. (x, y) = bottom centre. kind picks the drawing. */
class Prop(val kind: Int, var x: Float, var y: Float) {
    var vx = 0f; var vy = 0f; var rot = 0f; var vrot = 0f
    var state = PropState.RESTING
    var age = 0f          // seconds in the current state
    val alpha get() = if (state == PropState.LANDED) (1f - (age - 1.5f)).coerceIn(0f, 1f) else 1f
}

/**
 * Behaviour + physics, driven by a [Species] profile. Positions are in overlay pixels;
 * (x, y) is the point between the pet's feet.
 */
class PetBrain(
    private val dp: Float,
    val species: Species = Species.CAT,
    /** Source of randomness; seed it for reproducible runs (tests, README animations). */
    private val rng: Random = Random.Default,
) {
    var x = 200f; var y = 0f
    var facing = 1f
    var pose = Pose.FALL; private set
    var poseTime = 0f; private set
    var vy = 0f; private set
    var prop: Prop? = null; private set
    /** Which species special is playing (valid while pose == SPECIAL). */
    var special = 0; private set
    /** Random number picked when a special starts, e.g. which phrase a parrot says. */
    var specialSeed = 0; private set

    val halfWidth = species.halfWidthDp * dp
    private val walkSpeed = species.walkSpeedDp * dp
    private val runSpeed = species.runSpeedDp * dp
    private val gravity = 2200 * dp
    private val maxJumpDx = species.jumpDxDp * dp
    private val maxJumpUp = species.jumpUpDp * dp
    private val maxJumpDown = species.jumpDownDp * dp
    private val snapTol = 48 * dp
    /** Keep the centre this far from the screen's sides so the whole drawing stays visible. */
    private val edge = max(halfWidth, species.sideExtentDp * dp)
    /** Ledges higher than this can't be stood on: the pet wouldn't fit below the top of the screen. */
    private val minLedgeY = (species.topExtentDp + 2f) * dp
    private val pawReach = (species.halfWidthDp + 2f) * dp   // distance from centre to the prop being pushed

    private var ledges: List<Ledge> = emptyList()
    private var ledge: Ledge? = null
    private var timer = 1f
    private var walkTarget = 0f
    private var afterWalk: (() -> Unit)? = null
    private var screenW = 1000f
    private var screenH = 0f

    // jump / flight parameters
    private var sx = 0f; private var sy = 0f; private var tx = 0f; private var ty = 0f
    private var jDur = 0.5f; private var jH = 0f

    // knock-off state
    private var knockDir = 1f
    private var knockEdge = 0f
    private var lastTap = -1

    private fun setPose(p: Pose, t: Float = 0f) { pose = p; poseTime = 0f; timer = t }

    /** Called whenever the screen content is re-scanned. Keeps a grounded pet attached to its ledge. */
    fun updateLedges(newLedges: List<Ledge>, width: Float, height: Float) {
        ledges = newLedges.filter { it.y >= minLedgeY }   // (the floor always passes)
        screenW = width
        screenH = height
        if (pose in GROUNDED) {
            val l = findLedgeNear(x, y, snapTol)
            if (l == null) { ledge = null; vy = 0f; afterWalk = null; setPose(Pose.FALL) }
            else {
                ledge = l; y = l.y
                walkTarget = walkTarget.coerceIn(l.x1 + halfWidth, max(l.x1 + halfWidth, l.x2 - halfWidth))
                    .coerceIn(edge, max(edge, screenW - edge))
            }
        }
        prop?.let { p ->
            if (p.state == PropState.RESTING) {
                val l = nearestLedge(p.x, p.y, snapTol, 0f)
                if (l == null) { p.state = PropState.FALLING; p.age = 0f } else p.y = l.y
            }
        }
    }

    private fun findLedgeNear(px: Float, py: Float, tol: Float): Ledge? = nearestLedge(px, py, tol, -halfWidth * 0.3f)

    // The two lookups below run every frame while something is falling, so they're plain loops (no allocation).

    /** Ledge covering px (with margin) whose y is nearest py, within tol. */
    private fun nearestLedge(px: Float, py: Float, tol: Float, margin: Float): Ledge? {
        var best: Ledge? = null; var bestD = Float.MAX_VALUE
        for (i in ledges.indices) {
            val l = ledges[i]
            val d = abs(l.y - py)
            if (d <= tol && d < bestD && l.covers(px, margin)) { best = l; bestD = d }
        }
        return best
    }

    /** Highest ledge covering px (with margin) that lies between y0 - 1 and y1: the one a faller lands on. */
    private fun firstLedgeCrossed(px: Float, y0: Float, y1: Float, margin: Float): Ledge? {
        var best: Ledge? = null
        for (i in ledges.indices) {
            val l = ledges[i]
            if (l.y >= y0 - 1 && l.y <= y1 && (best == null || l.y < best.y) && l.covers(px, margin)) best = l
        }
        return best
    }

    fun update(dt: Float) {
        poseTime += dt
        when (pose) {
            Pose.SIT, Pose.SLEEP -> { timer -= dt; if (timer <= 0) decide() }
            Pose.SPECIAL -> {
                timer -= dt
                if (timer <= 0) {
                    val s = species.specials[special]
                    if (rng.nextFloat() < s.sleepAfter) setPose(Pose.SLEEP, rnd(species.sleepMin, species.sleepMax)) else decide()
                }
            }
            Pose.WALK, Pose.RUN -> {
                val d = walkTarget - x
                facing = if (d >= 0) 1f else -1f
                val step = (if (pose == Pose.RUN) runSpeed else walkSpeed) * dt
                if (abs(d) <= step) {
                    x = walkTarget
                    val next = afterWalk; afterWalk = null
                    if (next != null) next() else setPose(Pose.SIT, rnd(2f, 5f))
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
                vy = min(vy + gravity * species.fallGravityScale * dt, species.maxFallSpeedDp * dp)
                val ny = y + vy * dt
                val hit = firstLedgeCrossed(x, y, ny, -halfWidth * 0.3f)
                when {
                    hit != null -> land(hit)
                    screenH > 0 && ny >= screenH -> land(Ledge(screenH, 0f, screenW))   // safety floor
                    else -> y = ny
                }
            }
        }
        x = x.coerceIn(edge, max(edge, screenW - edge))
        updateProp(dt)
    }

    private fun rnd(a: Float, b: Float) = a + rng.nextFloat() * (b - a)

    private fun land(l: Ledge?) {
        if (l == null) { vy = 0f; ledge = null; setPose(Pose.FALL); return }
        ledge = l; y = l.y; vy = 0f
        setPose(Pose.SIT, rnd(1.5f, 3.5f))
    }

    private fun walkTo(target: Float, run: Boolean, then: (() -> Unit)? = null) {
        walkTarget = target.coerceIn(edge, max(edge, screenW - edge)); afterWalk = then
        setPose(if (run) Pose.RUN else Pose.WALK)
    }

    private fun startSpecial(i: Int) {
        val s = species.specials[i]
        special = i; specialSeed = rng.nextInt(1 shl 16)
        setPose(Pose.SPECIAL, rnd(s.minDur, s.maxDur))
    }

    /** Weighted random choice of the next action. Impossible choices fall back to sitting. */
    private fun decide() {
        val l = ledge ?: run { setPose(Pose.FALL); return }
        val sp = species
        val weights = floatArrayOf(sp.wJump, sp.wWalk, sp.wRun, sp.wKnock, sp.wSleep, sp.wSit) +
            sp.specials.map { it.weight }.toFloatArray()
        var r = rng.nextFloat() * weights.sum()
        var choice = weights.lastIndex
        for (i in weights.indices) { r -= weights[i]; if (r < 0) { choice = i; break } }

        val lo = max(l.x1 + halfWidth, edge)
        val hi = min(l.x2 - halfWidth, screenW - edge)
        val ok = when (choice) {
            0 -> tryJump()
            1 -> (hi - lo > halfWidth).also { if (it) walkTo(rnd(lo, hi), run = false) }
            2 -> if (sp.flies) flyAlong(l) else (hi - lo > halfWidth * 4).also { if (it) zoomies(lo, hi) }
            3 -> tryKnock(l)
            4 -> { setPose(Pose.SLEEP, rnd(sp.sleepMin, sp.sleepMax)); true }
            5 -> { setPose(Pose.SIT, rnd(1f, 4f)); true }
            else -> { startSpecial(choice - 6); true }
        }
        if (!ok) setPose(Pose.SIT, rnd(1f, 3f))
    }

    /** Dash to the far end of the ledge, and sometimes straight back. */
    private fun zoomies(lo: Float, hi: Float) {
        val far = if (x - lo > hi - x) lo else hi
        val back = if (far == lo) hi else lo
        walkTo(far, run = true) { if (rng.nextFloat() < 0.5f) walkTo(back, run = true) else setPose(Pose.SIT, 2f) }
    }

    /** The pet was tapped: walk, run (flyers: fly along the ledge) or jump/fly, roughly a third each. */
    fun poke() {
        if (pose !in GROUNDED || pose == Pose.CROUCH) return
        val l = ledge ?: return
        afterWalk = null
        prop?.let { if (it.state == PropState.RESTING) prop = null }   // abandon any knock-off in progress
        val lo = max(l.x1 + halfWidth, edge)
        val hi = min(l.x2 - halfWidth, screenW - edge)
        val roomy = hi - lo > halfWidth
        val fallback = { if (!tryJump()) setPose(Pose.SIT, 2f) }
        when (rng.nextInt(3)) {
            0 -> if (roomy) walkTo(farPoint(lo, hi), run = false) else fallback()
            1 -> when {
                species.flies -> if (!flyAlong(l)) fallback()
                roomy -> walkTo(if (x - lo > hi - x) lo else hi, run = true) { setPose(Pose.SIT, 2f) }
                else -> fallback()
            }
            else -> if (!tryJump()) {
                if (species.flies && flyAlong(l)) Unit
                else if (roomy) walkTo(if (x - lo > hi - x) lo else hi, run = !species.flies) else setPose(Pose.SIT, 2f)
            }
        }
    }

    /** A random point on [lo, hi], preferring one well away from where the pet is now. */
    private fun farPoint(lo: Float, hi: Float): Float {
        repeat(4) { val t = rnd(lo, hi); if (abs(t - x) > 40 * dp) return t }
        return if (x - lo > hi - x) lo else hi
    }

    // ---------- knocking things off ledges ----------

    private fun tryKnock(l: Ledge): Boolean {
        if (species.knockProps.isEmpty() || prop != null || l.width < halfWidth * 4) return false
        // Pick an edge the prop can actually fall off (not the screen edge).
        val edges = listOf(1f to l.x2, -1f to l.x1).filter { (_, e) -> e > 12 * dp && e < screenW - 12 * dp }
        val (d, e) = edges.randomOrNull(rng) ?: return false
        knockDir = d; knockEdge = e
        val p = Prop(species.knockProps.random(rng), e - d * 7 * dp, l.y)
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
        val tap = if (poseTime < TAP_AT) -1 else ((poseTime - TAP_AT) / KNOCK_CYCLE).toInt()
        if (tap > lastTap) {
            lastTap = tap
            p.x += knockDir * rnd(1f, 3.5f) * dp
            x = p.x - knockDir * pawReach
            if (knockDir * (p.x - knockEdge) > 0f) {
                // over it goes
                p.state = PropState.FALLING; p.age = 0f
                p.vx = knockDir * 45 * dp; p.vy = -60 * dp; p.vrot = knockDir * rnd(250f, 450f)
                setPose(Pose.SIT, rnd(2.5f, 4.5f))   // sit and admire the result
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
                val hit = if (p.vy > 0) firstLedgeCrossed(p.x, p.y, ny, 0f) else null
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

    // ---------- jumping / flying ----------

    private fun tryJump(): Boolean {
        val cur = ledge
        val candidates = ledges.filter { l ->
            l != cur && l.width >= halfWidth * 2 &&
                (l.y - y) in -maxJumpUp..maxJumpDown && abs(l.y - y) > 12 * dp &&
                gapTo(l) <= maxJumpDx
        }
        // Nothing in range: if stuck low down, make a big leap to the nearest ledge above instead.
        val target = candidates.randomOrNull(rng)
            ?: ledges.filter { it.y < y - 12 * dp && it.width >= halfWidth * 2 && gapTo(it) <= maxJumpDx }
                .maxByOrNull { it.y }
            ?: return false
        val lo = maxOf(target.x1 + halfWidth, x - maxJumpDx, edge)
        val hi = minOf(target.x2 - halfWidth, x + maxJumpDx, screenW - edge)
        startArc(if (hi > lo) rnd(lo, hi) else (target.x1 + target.x2) / 2, target.y)
        return true
    }

    /** Flyers: hop through the air to the far part of the current ledge. */
    private fun flyAlong(l: Ledge): Boolean {
        val lo = max(l.x1 + halfWidth, edge)
        val hi = min(l.x2 - halfWidth, screenW - edge)
        if (hi - lo < 60 * dp) return false
        val t = farPoint(lo, hi)
        if (abs(t - x) < 40 * dp) return false
        startArc(t, l.y)
        return true
    }

    private fun startArc(toX: Float, toY: Float) {
        sx = x; sy = y; tx = toX; ty = toY
        val rise = max(0f, sy - ty)
        val dist = kotlin.math.hypot(tx - sx, ty - sy)
        if (species.flies) {
            jH = 25 * dp + rise * 0.35f
            jDur = 0.5f + dist / (450 * dp)
        } else {
            jH = 35 * dp + rise * 0.6f
            jDur = 0.35f + dist / (900 * dp)
        }
        facing = if (tx >= sx) 1f else -1f
        ledge = null
        setPose(Pose.CROUCH, species.crouchTime)
    }

    private fun gapTo(l: Ledge): Float = when {
        x < l.x1 -> l.x1 - x
        x > l.x2 -> x - l.x2
        else -> 0f
    }

    /** For previews/tests only. */
    fun debugSetPose(p: Pose, t: Float, special: Int = 0, seed: Int = 0) {
        pose = p; poseTime = t; timer = 1e9f; this.special = special; specialSeed = seed
    }
    fun debugSetProp(p: Prop?) { prop = p }

    /** Progress through the current jump/flight. */
    fun jumpProgress(): Float = if (pose == Pose.JUMP) min(1f, poseTime / jDur) else 0f

    companion object {
        /** Knock-off animation: one paw tap every KNOCK_CYCLE seconds; the push lands at TAP_AT into each cycle. */
        const val KNOCK_CYCLE = 1.3f
        const val TAP_AT = 0.3f
    }
}
