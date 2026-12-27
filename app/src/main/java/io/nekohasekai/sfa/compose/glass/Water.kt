package io.nekohasekai.sfa.compose.glass

import kotlin.math.*

// Analytical critically damped step from setWater(). A new destination retains
// the current velocity, including on a reversal in the middle of a swipe.
internal class Water(
    index: Int,
) {
    var x = index.toDouble()
    var velocity = 0.0
    var deform = 0.0
    var lift = 0.0
    private var held = false
    private var target = x
    private var distance = 0.0

    fun snap(destination: Double) {
        target = destination
        x = target
        velocity = 0.0
        deform = 0.0
        lift = 0.0
        held = false
        distance = 0.0
    }

    fun advance(
        destination: Double,
        pressed: Boolean,
        seconds: Double,
    ): Boolean {
        if (held != pressed || abs(destination - target) > .01) distance = abs(destination - x)
        held = pressed
        target = destination
        val dt = seconds.coerceIn(0.0, .06)
        val omega = if (held) 57.0 else 15 - 1.1 * (distance - 1).coerceIn(0.0, 2.0)
        val offset = x - target
        val acc = velocity + omega * offset
        val decay = exp(-omega * dt)
        x = target + (offset + acc * dt) * decay
        velocity = (velocity - acc * omega * dt) * decay
        deform += (tanh(velocity / 8) - deform) * -expm1(-dt * 30)
        val rise = if (held) 1.0 else 0.0
        lift += (rise - lift) * -expm1(-dt * 24)
        if (abs(x - target) + abs(velocity) * .03 + abs(deform) * .06 + abs(lift - rise) * .04 > .00035) return true
        x = target
        velocity = 0.0
        deform = 0.0
        lift = rise
        return false
    }
}
