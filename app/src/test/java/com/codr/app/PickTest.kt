package com.codr.app

import com.codr.app.workspace.Scene
import org.junit.Assert.assertEquals
import org.junit.Test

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
