package com.codr.app

import com.codr.app.workspace.Scene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CharacterTest {
    private val ids = doubleArrayOf(100.0, 101.0, 102.0, 103.0, 104.0, 105.0, 106.0)

    /** id, x, y, z, sx, sy, sz, anchored */
    private fun Scene.block(id: Int, x: Double, y: Double, z: Double, sx: Double, sy: Double, sz: Double) {
        update(id, doubleArrayOf(1.0, x, y, z, sx, sy, sz, 1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0,
            0.5, 0.5, 0.5, 0.0, 1.0, 1.0, 1.0))
    }

    private fun scene(): Scene = Scene().apply {
        clear()
        block(1, 0.0, -8.0, 0.0, 512.0, 16.0, 512.0) // baseplate, top at y = 0
    }

    private fun Scene.spawn(x: Double, y: Double, z: Double) = charCommand("spawn", doubleArrayOf(x, y, z) + ids)

    private fun Scene.run(seconds: Double) {
        repeat((seconds * 60).toInt()) { step(1.0 / 60) }
    }

    @Test
    fun landsOnBaseplate() {
        val s = scene()
        s.spawn(0.0, 20.0, 0.0)
        s.run(2.0)
        val c = s.character!!
        assertEquals(3.0, c.pos[1], 0.05)
        assertTrue(c.grounded)
    }

    @Test
    fun jumpHeightMatchesRoblox() {
        val s = scene()
        s.spawn(0.0, 3.0, 0.0)
        s.run(0.2)
        val c = s.character!!
        c.jumpHeld = true
        var top = 0.0
        repeat(60) {
            s.step(1.0 / 60)
            c.jumpHeld = false
            top = maxOf(top, c.pos[1])
        }
        // JumpPower 50 with gravity 196.2 gives about 6.4 studs
        assertEquals(3.0 + 6.37, top, 0.4)
    }

    @Test
    fun wallsBlockAndLedgesStepUp() {
        val s = scene()
        s.block(2, 0.0, 5.0, -10.0, 20.0, 10.0, 2.0) // wall in front (towards -Z)
        s.spawn(0.0, 3.0, 0.0)
        s.run(0.2)
        val c = s.character!!
        c.inputZ = -1.0
        s.run(2.0)
        assertTrue("stopped by the wall, z=${c.pos[2]}", c.pos[2] > -9.0 - 1.01)

        val s2 = scene()
        s2.block(3, 0.0, 0.5, -6.0, 10.0, 1.0, 4.0) // a 1-stud step
        s2.spawn(0.0, 3.0, 0.0)
        s2.run(0.2)
        val c2 = s2.character!!
        c2.inputZ = -1.0
        s2.run(0.5)
        assertEquals("stepped up onto the 1-stud ledge", 4.0, c2.pos[1], 0.1)
    }

    @Test
    fun touchingAKillBrickReportsALeg() {
        val s = scene()
        s.block(5, 0.0, 0.5, -8.0, 4.0, 1.0, 4.0)
        s.spawn(0.0, 3.0, 0.0)
        s.run(0.2)
        s.pollTouches()
        s.character!!.inputZ = -1.0
        s.run(0.6)
        val t = s.pollTouches().toList().chunked(2)
        assertTrue("got $t", t.any { it == listOf(105, 5) })
    }

    @Test
    fun fallingOffTheMapIsReported() {
        val s = Scene().apply { clear() }
        s.spawn(0.0, 10.0, 0.0)
        s.run(3.0)
        val poll = s.charCommand("poll", DoubleArray(0))!!
        assertEquals(1.0, poll[0], 0.0)
        s.charCommand("die", DoubleArray(0))
        assertFalse(s.character!!.alive)
        assertTrue(s.snapshot().none { it.isCharacter })
    }

    @Test
    fun bodyIsDrawnAroundTheCharacter() {
        val s = scene()
        s.spawn(5.0, 3.0, -7.0)
        s.run(0.5)
        val c = s.character!!
        val body = s.snapshot().filter { it.isCharacter }.associateBy { it.id }
        assertEquals(7, body.size)
        val head = body[101]!!
        val torso = body[102]!!
        val leg = body[105]!!
        assertEquals(c.pos[1] + 1.5, head.pos[1], 0.01)
        assertEquals(c.pos[1], torso.pos[1], 0.01)
        assertEquals(c.pos[1] - 2.0, leg.pos[1], 0.2)
        assertEquals(5.0, torso.pos[0], 0.01)
        assertEquals(-7.0, torso.pos[2], 0.01)
        // feet rest on the baseplate (top at y = 0), not inside it
        assertTrue(leg.pos[1] - 1.0 > -0.2)
        // scripts reading a body part's position get the same answer
        assertEquals(head.pos[1], s.position(101)!![1], 0.01)
    }

    @Test
    fun walkingMovesTheBody() {
        val s = scene()
        s.spawn(0.0, 3.0, 0.0)
        s.run(0.3)
        val c = s.character!!
        c.inputX = 1.0
        s.run(1.0)
        // WalkSpeed 16 for one second
        assertEquals(16.0, c.pos[0], 0.6)
        val torso = s.snapshot().first { it.id == 102 }
        assertEquals(c.pos[0], torso.pos[0], 0.01)
    }
}

class PickTest {
    @Test
    fun tappingTheMiddleOfTheScreenHitsWhatTheCameraLooksAt() {
        val s = Scene().apply { clear() }
        // a block where the camera is looking, and the baseplate under it
        s.update(1, doubleArrayOf(1.0, 0.0, -8.0, 0.0, 512.0, 16.0, 512.0, 1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0, 0.5, 0.5, 0.5, 0.0, 1.0, 1.0, 1.0))
        s.update(2, doubleArrayOf(1.0, 0.0, 4.0, 0.0, 4.0, 4.0, 4.0, 1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0, 1.0, 0.0, 0.0, 0.0, 1.0, 1.0, 1.0))
        val cam = com.codr.app.workspace.Camera()
        val o = DoubleArray(3); val d = DoubleArray(3)
        cam.ray(500f, 1000f, 1000, 2000, o, d)
        assertEquals(2, s.pick(o, d))
        // far to the side of the screen misses the block and lands on the baseplate
        cam.ray(0f, 1990f, 1000, 2000, o, d)
        assertEquals(1, s.pick(o, d))
    }
}
