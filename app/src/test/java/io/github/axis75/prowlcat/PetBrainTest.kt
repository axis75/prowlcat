package io.github.axis75.prowlcat

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PetBrainTest {
    private val dp = 2.75f
    private val w = 1080f; private val h = 2400f
    private val ledges = listOf(
        Ledge(300f, 0f, w), Ledge(900f, 100f, 700f), Ledge(1400f, 400f, 1000f), Ledge(h, 0f, w)
    )
    private val groundedForTest = setOf(Pose.SIT, Pose.SLEEP, Pose.WALK, Pose.RUN, Pose.KNOCK, Pose.SPECIAL,
        Pose.STALK, Pose.PIN, Pose.CHASE, Pose.CARRY)

    @Test fun everySpeciesRoamsAndUsesItsRepertoire() {
        for (sp in Species.ALL) {
            val b = PetBrain(dp, sp, Random(42)); b.x = 500f; b.y = 0f
            b.updateLedges(ledges, w, h)
            val poses = HashMap<Pose, Int>(); val visited = HashSet<Float>(); val specials = HashSet<Int>(); var propFell = false
            repeat(60 * 1800) { // 30 simulated minutes at 60fps
                b.update(1 / 60f)
                poses.merge(b.pose, 1, Int::plus)
                if (b.pose == Pose.SPECIAL) specials += b.special
                b.prop?.let { if (it.state != PropState.RESTING) propFell = true }
                assertTrue("${sp.id}: y out of range: ${b.y}", b.y <= h + 1 && b.y > -3000)
                if (b.pose in groundedForTest) {
                    assertTrue("${sp.id}: grounded off-ledge at ${b.x},${b.y}", ledges.any { it.y == b.y })
                    visited += b.y
                }
            }
            println("${sp.id}: poses=$poses visited=$visited specials=$specials propFell=$propFell")
            assertTrue("${sp.id} visited only $visited", visited.size >= 3)
            for (p in listOf(Pose.WALK, Pose.JUMP, Pose.SIT, Pose.SLEEP, Pose.SPECIAL))
                assertTrue("${sp.id} never used $p", (poses[p] ?: 0) > 0)
            assertTrue("${sp.id} skipped specials: $specials", specials.size == sp.specials.size)
            assertTrue("${sp.id}: knock-off never happened", sp.knockProps.isEmpty() || propFell)
            if (sp.pounces) for (p in listOf(Pose.STALK, Pose.PIN)) assertTrue("${sp.id} never used $p", (poses[p] ?: 0) > 0)
            if (sp.chasesBall) for (p in listOf(Pose.CHASE, Pose.CARRY)) assertTrue("${sp.id} never used $p", (poses[p] ?: 0) > 0)
        }
    }

    @Test fun fallsWhenLedgeDisappears() {
        for (sp in Species.ALL) {
            val b = PetBrain(dp, sp); b.x = 500f; b.y = 0f
            b.updateLedges(ledges, w, h)
            var n = 0
            while (b.pose != Pose.SIT && n++ < 600) b.update(1 / 60f)   // land
            assertTrue("${sp.id} y=${b.y}", b.y == 300f)
            b.debugSetPose(Pose.SIT, 0f)                                   // stay put
            b.updateLedges(ledges.drop(1), w, h) // top ledge scrolled away
            repeat(600) { b.update(1 / 60f) }
            assertTrue("${sp.id}: expected to land lower, y=${b.y}", b.y > 300f)
        }
    }

    @Test fun pokeMixForEverySpecies() {
        for (sp in Species.ALL) {
            val counts = HashMap<Pose, Int>()
            repeat(600) {
                val b = PetBrain(dp, sp); b.x = 500f; b.y = 0f
                b.updateLedges(ledges, w, h)
                var n = 0
                while (b.pose != Pose.SIT && n++ < 600) b.update(1 / 60f)   // land on the 300 ledge
                b.poke(); b.update(1 / 60f)
                counts.merge(b.pose, 1, Int::plus)
            }
            println("${sp.id}: poke results=$counts")
            // walkers: WALK / RUN / CROUCH(jump) ~1/3 each. Flyers: WALK ~1/3, CROUCH (flight) ~2/3.
            val walk = counts[Pose.WALK] ?: 0
            assertTrue("${sp.id} walk share off: $counts", walk in 140..260)
            if (sp.flies) assertTrue("${sp.id}: $counts", (counts[Pose.CROUCH] ?: 0) in 340..460)
            else for (p in listOf(Pose.RUN, Pose.CROUCH)) assertTrue("${sp.id} $p share off: $counts", (counts[p] ?: 0) in 140..260)
        }
    }

    @Test fun neverStuckOffScreenOrAtEdge() {
        for (sp in Species.ALL) {
            val wide = listOf(Ledge(500f, -300f, w + 300f), Ledge(h, 0f, w))
            val b = PetBrain(dp, sp); b.x = 500f; b.y = 0f
            b.updateLedges(wide, w, h)
            var lastPose = b.pose; var samePoseFrames = 0; var worst = 0
            repeat(60 * 900) { i ->
                if (i == 60 * 300) b.updateLedges(listOf(Ledge(1000f, 0f, 2400f)), 2400f, 1080f) // landscape
                b.update(1 / 60f)
                if (b.pose == lastPose && (b.pose == Pose.WALK || b.pose == Pose.RUN || b.pose == Pose.FALL)) samePoseFrames++ else samePoseFrames = 0
                lastPose = b.pose; worst = maxOf(worst, samePoseFrames)
            }
            assertTrue("${sp.id} stuck moving for ${worst / 60}s", worst < 60 * 40)
            assertTrue("${sp.id} off screen at y=${b.y}", b.y <= 1080f)
        }
    }

    @Test fun spawnsInTheMiddleAndNeverSettlesTooHigh() {
        for (sp in Species.ALL) {
            // a ledge right under the status bar that's too high to fit on, plus normal ones
            val high = Ledge(30f * dp, 0f, w)
            val ls = listOf(high, Ledge(1500f, 200f, 900f), Ledge(h, 0f, w))
            val b = PetBrain(dp, sp); b.x = w / 2; b.y = h / 2          // spawn point used by the service
            b.updateLedges(ls, w, h)
            var n = 0
            while (b.pose != Pose.SIT && n++ < 600) b.update(1 / 60f)
            assertTrue("${sp.id} first landed at ${b.y}", b.y == 1500f)  // nearest ledge below the middle
            val minY = sp.topExtentDp * dp; val side = sp.sideExtentDp * dp
            repeat(60 * 900) {
                b.update(1 / 60f)
                if (b.pose in groundedForTest) {
                    assertTrue("${sp.id} settled with its top off screen at y=${b.y}", b.y >= minY)
                    assertTrue("${sp.id} settled off the side at x=${b.x}", b.x >= side - 1 && b.x <= w - side + 1)
                }
            }
        }
    }

    /** Settle a pet sitting on a ledge, then return it. */
    private fun settled(sp: Species, ls: List<Ledge>, x: Float, seed: Int = 7): PetBrain {
        val b = PetBrain(dp, sp, Random(seed)); b.x = x; b.y = 0f
        b.updateLedges(ls, w, h)
        var n = 0
        while (b.pose != Pose.SIT && n++ < 900) b.update(1 / 60f)
        b.debugSetPose(Pose.SIT, 0f)
        return b
    }

    /** Run until [pose] (or give up after [seconds]); returns the frames it took, or -1. */
    private fun runUntil(b: PetBrain, pose: Pose, seconds: Float): Int {
        repeat((seconds * 60).toInt()) { i -> b.update(1 / 60f); if (b.pose == pose) return i }
        return -1
    }

    @Test fun catPouncesAndPinsTheMouse() {
        val ls = listOf(Ledge(1000f, 0f, w), Ledge(h, 0f, w))
        val b = settled(Species.CAT, ls, 300f)
        assertTrue("pounce didn't start", b.debugPounce())
        val mouse = b.prop!!
        assertTrue("never stalked", runUntil(b, Pose.STALK, 1f) >= 0 || b.pose == Pose.STALK)
        assertTrue("never pinned", runUntil(b, Pose.PIN, 15f) >= 0)
        val paws = b.x + b.facing * 20 * dp          // front paws reach ~19-21.5 dp ahead
        assertTrue("paws ${paws} not on mouse ${mouse.x}", kotlin.math.abs(paws - mouse.x) < 8 * dp)
        assertTrue("still on the ledge", b.y == 1000f)
        assertTrue("didn't sit after", runUntil(b, Pose.SIT, 3f) >= 0)
        repeat(90) { b.update(1 / 60f) }
        assertTrue("mouse should have faded", b.prop == null)
    }

    @Test fun dogCatchesBallOnTheSameLedge() {
        val ls = listOf(Ledge(1000f, 0f, w), Ledge(h, 0f, w))
        val b = settled(Species.DOG, ls, 200f)
        assertTrue(b.debugChase())
        assertTrue("never carried the ball", runUntil(b, Pose.CARRY, 15f) >= 0)
        assertTrue(b.prop?.state == PropState.HELD)
        assertTrue("dropped and moved on", runUntil(b, Pose.SIT, 5f) >= 0)
    }

    @Test fun dogFollowsBallDownToALowerLedge() {
        // short upper ledge: the ball rolls off its right end onto the wide ledge below
        val ls = listOf(Ledge(1000f, 0f, 500f), Ledge(1300f, 0f, w), Ledge(h, 0f, w))
        val b = settled(Species.DOG, ls, 150f)
        assertTrue(b.debugChase())
        var sawFall = false; var caught = -1
        for (i in 0 until 60 * 20) {
            b.update(1 / 60f)
            if (b.prop?.state == PropState.FALLING) sawFall = true
            if (b.pose == Pose.CARRY) { caught = i; break }
        }
        assertTrue("ball never went over the edge", sawFall)
        assertTrue("dog never caught it", caught >= 0)
        assertTrue("dog should be on the lower ledge, y=${b.y}", b.y == 1300f)
    }

    @Test fun dogGivesUpWhenTheBallFallsOutOfReach() {
        // only the floor below, further down than a dog can jump (500 dp)
        val ls = listOf(Ledge(800f, 0f, 500f), Ledge(h, 0f, w))
        val b = settled(Species.DOG, ls, 150f)
        assertTrue(b.debugChase())
        var gaveUp = false
        for (i in 0 until 60 * 20) {
            b.update(1 / 60f)
            if (b.pose == Pose.SIT && b.y == 800f) { gaveUp = true; break }
        }
        assertTrue("dog should give up at the edge", gaveUp)
        repeat(60 * 3) { b.update(1 / 60f) }
        assertTrue("ball should fade away", b.prop == null)
    }
}
