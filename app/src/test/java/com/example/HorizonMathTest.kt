package com.example

import com.example.data.LockMode
import com.example.sensor.HorizonMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HorizonMathTest {

    @Test
    fun normalizeAngleDeg_wrapsAroundProperly() {
        assertEquals(0f, HorizonMath.normalizeAngleDeg(0f), 0.001f)
        assertEquals(-170f, HorizonMath.normalizeAngleDeg(190f), 0.001f)
        assertEquals(170f, HorizonMath.normalizeAngleDeg(-190f), 0.001f)
        assertEquals(0f, HorizonMath.normalizeAngleDeg(360f), 0.001f)
    }

    @Test
    fun shortestAngleDeltaDeg_crossesBoundaryWithoutSnap() {
        assertEquals(20f, HorizonMath.shortestAngleDeltaDeg(170f, -170f), 0.001f)
        assertEquals(-20f, HorizonMath.shortestAngleDeltaDeg(-170f, 170f), 0.001f)
    }

    @Test
    fun computeEffectiveRollDeg_respectsLockModes() {
        assertEquals(65f, HorizonMath.computeEffectiveRollDeg(65f, LockMode.LOCK_360), 0.001f)
        assertEquals(45f, HorizonMath.computeEffectiveRollDeg(65f, LockMode.LOCK_45), 0.001f)
        assertEquals(-45f, HorizonMath.computeEffectiveRollDeg(-80f, LockMode.LOCK_45), 0.001f)
        assertEquals(0f, HorizonMath.computeEffectiveRollDeg(65f, LockMode.GUIDE_ONLY), 0.001f)
    }

    @Test
    fun computeHorizonScale_isOneAtZeroAndIncreasesWithTilt() {
        assertEquals(1f, HorizonMath.computeHorizonScale(1080f, 1920f, 0f, 2.5f), 0.001f)
        val tilted = HorizonMath.computeHorizonScale(1080f, 1920f, 25f, 2.5f)
        assertTrue(tilted > 1.3f && tilted <= 2.5f)
        val ninety = HorizonMath.computeHorizonScale(1080f, 1920f, 90f, 3.0f)
        assertEquals(1920f / 1080f, ninety, 0.01f)
    }
}
