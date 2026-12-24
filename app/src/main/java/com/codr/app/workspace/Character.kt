package com.codr.app.workspace

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * What the app knows about the walking character in play mode. The movement itself happens in
 * world.cpp; this holds the thumbstick's input going in and the position coming out.
 */
class PlayerCharacter(
    /** Part ids the Luau runtime gave the body parts, in shim.luau `bodyLayout` order. */
    val ids: IntArray,
    x: Double, y: Double, z: Double,
) {
    /** Position of the HumanoidRootPart, 3 studs above the feet. */
    val pos = doubleArrayOf(x, y, z)
    @Volatile var health = 100.0
    @Volatile var maxHealth = 100.0
    @Volatile var alive = true

    // input, set from the UI thread, already turned into world directions
    @Volatile var inputX = 0.0
    @Volatile var inputZ = 0.0
    @Volatile var jumpHeld = false
}

/** Turns a joystick vector into a world direction relative to where the camera looks. */
fun cameraRelative(camera: Camera, jx: Float, jy: Float): Pair<Double, Double> {
    val yaw = camera.yaw.toDouble()
    // forward = from camera towards target, flattened
    val fx = -sin(yaw); val fz = -cos(yaw)
    val rx = cos(yaw); val rz = -sin(yaw)
    var x = rx * jx + fx * -jy
    var z = rz * jx + fz * -jy
    val len = sqrt(x * x + z * z)
    if (len > 1) { x /= len; z /= len }
    return x to z
}
