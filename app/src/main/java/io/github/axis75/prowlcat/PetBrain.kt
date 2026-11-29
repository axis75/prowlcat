package io.github.axis75.prowlcat

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Generic poses. SPECIAL plays species action number [PetBrain.special] (see [Species.specials]).
 * For flyers, JUMP is a flight between two points and FALL is a flutter down.
 */
enum class Pose {
    SIT, WALK, RUN, CROUCH, JUMP, FALL, SLEEP, KNOCK, SPECIAL,
    /** Cat: creeping low towards a toy mouse. */
    STALK,
    /** Cat: landed on the toy mouse, pinning it. */
    PIN,
    /** Dog: running after a rolling ball. */
    CHASE,
    /** Dog: sitting with the ball in its mouth. */
    CARRY,
}

/** Poses in which the pet is standing on a ledge (and should ride along with it / fall if it vanishes). */
private val GROUNDED = setOf(
    Pose.SIT, Pose.WALK, Pose.RUN, Pose.CROUCH, Pose.SLEEP, Pose.KNOCK, Pose.SPECIAL,
    Pose.STALK, Pose.PIN, Pose.CHASE, Pose.CARRY,
)

/** ROLLING: a chase ball rolling along a ledge. HELD: in the dog's mouth (drawn by the dog, not the prop window). */
enum class PropState { RESTING, FALLING, LANDED, ROLLING, HELD }

/** Something small for the pet to push off a ledge. (x, y) = bottom centre. kind picks the drawing. */
class Prop(val kind: Int, var x: Float, var y: Float) {
    var vx = 0f; var vy = 0f; var rot = 0f; var vrot = 0f
    /** A ball the dog chases: it keeps rolling after landing instead of lying still and fading. */
    var chase = false
    /** Which way the prop faces (the toy mouse), 1 or -1. */
    var dir = 1f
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
    private val stalkSpeed = 22 * dp
    private val ballRadius = 4.6f * dp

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

    /** Run when the current jump lands (pounce → pin, chase → keep chasing). Cleared if it lands nowhere. */
    private var onLand: (() -> Unit)? = null
    private var chaseTime = 0f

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
            if (l == null) { ledge = null; vy = 0f; afterWalk = null; onLand = null; setPose(Pose.FALL) }
            else {
                ledge = l; y = l.y
                walkTarget = walkTarget.coerceIn(l.x1 + halfWidth, max(l.x1 + halfWidth, l.x2 - halfWidth))
                    .coerceIn(edge, max(edge, screenW - edge))
            }
        }
        prop?.let { p ->
            if (p.state == PropState.RESTING || p.state == PropState.ROLLING) {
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
            Pose.WALK, Pose.RUN, Pose.STALK -> {
                val d = walkTarget - x
                facing = if (d >= 0) 1f else -1f
                val step = when (pose) { Pose.RUN -> runSpeed; Pose.STALK -> stalkSpeed; else -> walkSpeed } * dt
                if (abs(d) <= step) {
                    x = walkTarget
                    val next = afterWalk; afterWalk = null
                    if (next != null) next() else setPose(Pose.SIT, rnd(2f, 5f))
                } else x += step * facing
            }
            Pose.KNOCK -> updateKnock()
            Pose.PIN -> {
                timer -= dt
                if (timer <= 0) {
                    prop?.let { if (it.kind == Species.PROP_MOUSE) { it.state = PropState.LANDED; it.age = 1.5f } }  // caught: fade
                    setPose(Pose.SIT, rnd(2f, 3.5f))
                }
            }
            Pose.CHASE -> updateChase(dt)
            Pose.CARRY -> {
                timer -= dt
                if (timer <= 0) {
                    prop?.let {   // drop the ball in front, where it fades
                        it.state = PropState.LANDED; it.age = 0.5f; it.vx = 0f
                        it.x = x + facing * (halfWidth + 4 * dp); it.y = y; it.rot = 0f
                    }
                    setPose(Pose.SIT, rnd(2f, 3.5f))
                }
            }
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
        // a ball only stays in the mouth while carrying (e.g. if the ledge vanished, it's dropped)
        prop?.let {
            if (it.state == PropState.HELD && pose != Pose.CARRY) {
                it.state = PropState.FALLING; it.x = x + facing * 16 * dp; it.y = y - 14 * dp; it.vx = 0f; it.vy = 0f; it.age = 0f
            }
        }
        updateProp(dt)
    }

    private fun rnd(a: Float, b: Float) = a + rng.nextFloat() * (b - a)

    private fun land(l: Ledge?) {
        if (l == null) { vy = 0f; ledge = null; onLand = null; setPose(Pose.FALL); return }
        ledge = l; y = l.y; vy = 0f
        val next = onLand; onLand = null
        if (next != null) next() else setPose(Pose.SIT, rnd(1.5f, 3.5f))
    }

    private fun walkTo(target: Float, pose: Pose = Pose.WALK, then: (() -> Unit)? = null) {
        walkTarget = target.coerceIn(edge, max(edge, screenW - edge)); afterWalk = then
        setPose(pose)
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
        val weights = floatArrayOf(sp.wJump, sp.wWalk, sp.wRun, sp.wKnock, sp.wSleep, sp.wSit, sp.wPounce, sp.wChase) +
            sp.specials.map { it.weight }.toFloatArray()
        var r = rng.nextFloat() * weights.sum()
        var choice = weights.lastIndex
        for (i in weights.indices) { r -= weights[i]; if (r < 0) { choice = i; break } }

        val lo = max(l.x1 + halfWidth, edge)
        val hi = min(l.x2 - halfWidth, screenW - edge)
        val ok = when (choice) {
            0 -> tryJump()
            1 -> (hi - lo > halfWidth).also { if (it) walkTo(rnd(lo, hi)) }
            2 -> if (sp.flies) flyAlong(l) else (hi - lo > halfWidth * 4).also { if (it) zoomies(lo, hi) }
            3 -> tryKnock(l)
            4 -> { setPose(Pose.SLEEP, rnd(sp.sleepMin, sp.sleepMax)); true }
            5 -> { setPose(Pose.SIT, rnd(1f, 4f)); true }
            6 -> tryPounce(l)
            7 -> tryChase(l)
            else -> { startSpecial(choice - 8); true }
        }
        if (!ok) setPose(Pose.SIT, rnd(1f, 3f))
    }

    /** Dash to the far end of the ledge, and sometimes straight back. */
    private fun zoomies(lo: Float, hi: Float) {
        val far = if (x - lo > hi - x) lo else hi
        val back = if (far == lo) hi else lo
        walkTo(far, Pose.RUN) { if (rng.nextFloat() < 0.5f) walkTo(back, Pose.RUN) else setPose(Pose.SIT, 2f) }
    }

    /** The pet was tapped: walk, run (flyers: fly along the ledge) or jump/fly, roughly a third each. */
    fun poke() {
        if (pose !in GROUNDED || pose == Pose.CROUCH) return
        val l = ledge ?: return
        afterWalk = null; onLand = null
        prop?.let { if (it.state != PropState.FALLING) prop = null }   // abandon any knock-off / pounce / chase
        val lo = max(l.x1 + halfWidth, edge)
        val hi = min(l.x2 - halfWidth, screenW - edge)
        val roomy = hi - lo > halfWidth
        val fallback = { if (!tryJump()) setPose(Pose.SIT, 2f) }
        when (rng.nextInt(3)) {
            0 -> if (roomy) walkTo(farPoint(lo, hi)) else fallback()
            1 -> when {
                species.flies -> if (!flyAlong(l)) fallback()
                roomy -> walkTo(if (x - lo > hi - x) lo else hi, Pose.RUN) { setPose(Pose.SIT, 2f) }
                else -> fallback()
            }
            else -> if (!tryJump()) {
                if (species.flies && flyAlong(l)) Unit
                else if (roomy) walkTo(if (x - lo > hi - x) lo else hi, if (species.flies) Pose.WALK else Pose.RUN) else setPose(Pose.SIT, 2f)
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
        walkTo(p.x - d * pawReach) {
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
                    else if (p.chase) { p.state = PropState.ROLLING; p.vy = 0f; p.vx *= 0.8f; p.age = 0f }   // keeps rolling
                    else { p.state = PropState.LANDED; p.age = 0f; p.rot = if (abs(p.rot % 180f) > 45f) 90f * knockDir else 0f }
                }
                if (p.y > 10000 * dp) prop = null
            }
            PropState.LANDED -> if (p.age > 2.5f) prop = null
            PropState.ROLLING -> {
                // rolling friction, spin to match, bounce off the screen sides, fall off ledge ends
                val decel = BALL_FRICTION_DP * dp * dt
                p.vx = if (abs(p.vx) <= decel) 0f else p.vx - decel * kotlin.math.sign(p.vx)
                p.x += p.vx * dt
                p.rot += (p.vx * dt / ballRadius) * 57.3f
                val m = 6 * dp
                if (p.x < m || p.x > screenW - m) { p.x = p.x.coerceIn(m, screenW - m); p.vx = -p.vx * 0.5f }
                if (nearestLedge(p.x, p.y, 4 * dp, 0f) == null) { p.state = PropState.FALLING; p.vy = 0f; p.vrot = 0f; p.age = 0f }
                else if (abs(p.vx) < 6 * dp) { p.vx = 0f; p.state = PropState.RESTING; p.age = 0f }
            }
            PropState.HELD -> {}
        }
    }

    // ---------- cat: stalk and pounce on a toy mouse ----------

    private fun tryPounce(l: Ledge): Boolean {
        if (!species.pounces || prop != null) return false
        val lo = max(l.x1 + halfWidth, edge); val hi = min(l.x2 - halfWidth, screenW - edge)
        val d = if (hi - x >= x - lo) 1f else -1f
        val room = if (d > 0) hi - x else x - lo
        if (room < 110 * dp) return false
        val mouseX = x + d * rnd(110 * dp, min(170 * dp, room))
        prop = Prop(Species.PROP_MOUSE, mouseX, l.y).also { it.dir = -d }   // the mouse faces the cat
        val gap = rnd(55f, 75f) * dp
        facing = d
        walkTo(mouseX - d * gap, Pose.STALK) {
            facing = d
            // long butt-wiggle, then a low, quick leap that lands with the front paws on the mouse
            startArc(mouseX - d * pawReach * 0.8f, l.y, crouch = rnd(0.8f, 1.2f), height = 16 * dp, duration = 0.34f)
            onLand = { setPose(Pose.PIN, 0.9f) }
        }
        return true
    }

    // ---------- dog: chase a ball ----------

    private fun tryChase(l: Ledge): Boolean {
        if (!species.chasesBall || prop != null) return false
        val lo = max(l.x1 + halfWidth, edge); val hi = min(l.x2 - halfWidth, screenW - edge)
        val d = if (hi - x >= x - lo) 1f else -1f
        if ((if (d > 0) l.x2 - x else x - l.x1) < 120 * dp) return false
        facing = d
        prop = Prop(Species.PROP_BALL, x + d * (pawReach + 4 * dp), l.y).also {
            it.chase = true; it.state = PropState.ROLLING; it.vx = d * rnd(260f, 340f) * dp
        }
        chaseTime = 0f
        setPose(Pose.CHASE)
        return true
    }

    private fun updateChase(dt: Float) {
        chaseTime += dt
        val b = prop
        val my = ledge
        if (b == null || !b.chase || b.state == PropState.LANDED || my == null || chaseTime > 20f) {
            if (b != null && b.chase && b.state != PropState.HELD) { b.state = PropState.LANDED; b.age = 0f }
            setPose(Pose.SIT, 2.5f); return
        }
        val dir = if (b.x >= x) 1f else -1f
        facing = dir
        val step = runSpeed * dt
        val onMyLedge = (b.state == PropState.ROLLING || b.state == PropState.RESTING) && abs(b.y - y) < 4 * dp && my.covers(b.x)
        if (onMyLedge) {
            val dist = abs(b.x - x)
            // got it, once it has slowed down enough to grab (until then the dog runs alongside)
            if (dist <= pawReach + 6 * dp && abs(b.vx) < runSpeed * 0.35f) {
                b.state = PropState.HELD; b.vx = 0f
                setPose(Pose.CARRY, rnd(2f, 3.5f)); return
            }
            x += dir * min(step, max(0f, dist - pawReach))
            return
        }
        // The ball went over the edge: run to the edge, then follow it down if it's within reach.
        val edgeX = (if (dir > 0) my.x2 - halfWidth * 0.6f else my.x1 + halfWidth * 0.6f).coerceIn(edge, screenW - edge)
        if (abs(edgeX - x) > step) { x += dir * step; return }
        x = edgeX
        if (b.state == PropState.FALLING) return                            // watch it fall
        val bl = nearestLedge(b.x, b.y, 4 * dp, 0f)
        val drop = if (bl != null) bl.y - y else -1f
        if (bl != null && drop in 12 * dp..maxJumpDown && gapTo(bl) <= maxJumpDx) {
            val lo = max(bl.x1 + halfWidth, edge); val hi = min(bl.x2 - halfWidth, screenW - edge)
            val toX = if (hi > lo) (b.x - dir * pawReach).coerceIn(lo, hi) else (bl.x1 + bl.x2) / 2
            startArc(toX, bl.y)
            onLand = { setPose(Pose.CHASE) }
        } else {
            b.state = PropState.LANDED; b.age = 0f                          // out of reach: give up
            setPose(Pose.SIT, 2.5f)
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

    private fun startArc(
        toX: Float, toY: Float,
        crouch: Float = species.crouchTime, height: Float? = null, duration: Float? = null,
    ) {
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
        height?.let { jH = it }
        duration?.let { jDur = it }
        if (abs(tx - sx) > 1f) facing = if (tx >= sx) 1f else -1f
        ledge = null
        setPose(Pose.CROUCH, crouch)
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
    /** Start a pounce / ball chase right now, if this species can and there's room (tests). */
    fun debugPounce(): Boolean = ledge?.let { tryPounce(it) } ?: false
    fun debugChase(): Boolean = ledge?.let { tryChase(it) } ?: false

    /** Progress through the current jump/flight. */
    fun jumpProgress(): Float = if (pose == Pose.JUMP) min(1f, poseTime / jDur) else 0f

    companion object {
        /** Knock-off animation: one paw tap every KNOCK_CYCLE seconds; the push lands at TAP_AT into each cycle. */
        const val KNOCK_CYCLE = 1.3f
        const val TAP_AT = 0.3f
        /** Chase ball rolling friction, dp/s². */
        const val BALL_FRICTION_DP = 80f
    }
}
