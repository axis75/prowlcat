package com.example.prowlcat

import org.junit.Assert.assertTrue
import org.junit.Test

class CatBrainTest {
    private val dp = 2.75f
    private val w = 1080f; private val h = 2400f
    private val ledges = listOf(
        Ledge(300f, 0f, w), Ledge(900f, 100f, 700f), Ledge(1400f, 400f, 1000f), Ledge(h, 0f, w)
    )

    @Test fun fallsLandsAndRoams() {
        val b = CatBrain(dp); b.x = 500f; b.y = 0f
        b.updateLedges(ledges, w, h)
        val poses = HashMap<Pose, Int>(); val visited = HashSet<Float>(); var propsFell = 0
        repeat(60 * 1800) { // 30 simulated minutes at 60fps
            b.update(1 / 60f)
            poses.merge(b.pose, 1, Int::plus)
            assertTrue("y out of range: ${b.y}", b.y <= h + 1 && b.y > -2000)
            b.prop?.let { if (it.state != PropState.RESTING) propsFell++ }
            if (b.pose in setOf(Pose.SIT, Pose.SLEEP, Pose.WALK, Pose.RUN, Pose.KNEAD, Pose.BAT, Pose.KNOCK)) {
                assertTrue("grounded off-ledge at ${b.x},${b.y}", ledges.any { it.y == b.y })
                visited += b.y
            }
        }
        println("poses=$poses visited=$visited propFrames=$propsFell")
        assertTrue("nothing was ever knocked off", propsFell > 0)
        assertTrue(visited.size >= 3)
        assertTrue(poses.keys.containsAll(Pose.values().toList() - Pose.FALL))
    }

    @Test fun fallsWhenLedgeDisappears() {
        val b = CatBrain(dp); b.x = 500f; b.y = 0f
        b.updateLedges(ledges, w, h)
        repeat(120) { b.update(1 / 60f) }
        assertTrue(b.y == 300f)
        b.updateLedges(ledges.drop(1), w, h) // top ledge scrolled away
        repeat(120) { b.update(1 / 60f) }
        assertTrue("expected to land lower, y=${b.y}", b.y > 300f)
    }

    @Test fun pokeMixAndSafety() {
        val counts = HashMap<Pose, Int>()
        repeat(600) {
            val b = CatBrain(dp); b.x = 500f; b.y = 0f
            b.updateLedges(ledges, w, h)
            repeat(120) { b.update(1 / 60f) }          // land on the 300 ledge
            b.poke(); b.update(1 / 60f)
            counts.merge(b.pose, 1, Int::plus)
        }
        println("poke results=$counts")
        // jump shows up as CROUCH (the wind-up)
        for (p in listOf(Pose.WALK, Pose.RUN, Pose.CROUCH)) assertTrue("$p too rare: $counts", (counts[p] ?: 0) in 140..260)
    }

    @Test fun neverStuckOffScreenOrAtEdge() {
        // ledges that run past the screen edges, then a "rotation" that shrinks the screen
        val wide = listOf(Ledge(500f, -300f, w + 300f), Ledge(h, 0f, w))
        val b = CatBrain(dp); b.x = 500f; b.y = 0f
        b.updateLedges(wide, w, h)
        var lastPose = b.pose; var samePoseFrames = 0; var worst = 0
        repeat(60 * 900) { i ->
            if (i == 60 * 300) b.updateLedges(listOf(Ledge(1000f, 0f, 2400f)), 2400f, 1080f) // landscape
            b.update(1 / 60f)
            if (b.pose == lastPose && (b.pose == Pose.WALK || b.pose == Pose.RUN || b.pose == Pose.FALL)) samePoseFrames++ else samePoseFrames = 0
            lastPose = b.pose; worst = maxOf(worst, samePoseFrames)
        }
        assertTrue("stuck moving for ${worst / 60}s", worst < 60 * 40)
        assertTrue("cat off screen at y=${b.y}", b.y <= 1080f)
    }
}
