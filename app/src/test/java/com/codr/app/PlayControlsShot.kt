package com.codr.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.codr.app.workspace.HealthBar
import com.codr.app.workspace.Joystick
import com.codr.app.workspace.JumpButton
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The on-screen play controls over a sky-coloured background (the 3D view can't render here). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h400dp-xhdpi")
class PlayControlsShot {
    @Test
    fun controls() {
        captureRoboImage("build/screens/play_controls.png") {
            Box(Modifier.fillMaxSize().background(Color(0xFFBAD1E6))) {
                HealthBar(65.0, 100.0, Modifier.align(Alignment.TopCenter).padding(top = 20.dp))
                Joystick({ _, _ -> }, Modifier.align(Alignment.BottomStart).padding(20.dp))
                JumpButton({}, Modifier.align(Alignment.BottomEnd).padding(28.dp))
            }
        }
    }
}
