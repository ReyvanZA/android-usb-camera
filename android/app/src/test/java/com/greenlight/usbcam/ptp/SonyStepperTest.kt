package com.greenlight.usbcam.ptp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SonyStepperTest {
    private class FakeCamera(
        var value: Int,
        val min: Int = 0,
        val max: Int = 60,
        val lagMs: Long = 0,
        val perStepMs: Long = 0,
        val inverted: Boolean = false,
        val skip: Set<Int> = emptySet(),
        val deaf: Boolean = false,
        val jumps: Boolean = true,
        val blind: Boolean = false,
    ) {
        var clock = 0L
        var commands = 0
        private var goal = value
        private var movingFrom = 0L

        fun step(n: Int) {
            commands++
            settleTo(clock)
            if (deaf) return
            val count = if (jumps) n else Integer.signum(n)
            var next = (value + if (inverted) -count else count).coerceIn(min, max)
            val dir = Integer.signum(next - value)
            while (next in skip && next + dir in min..max) next += dir
            goal = next
            movingFrom = clock + lagMs
        }

        private fun settleTo(t: Long) {
            if (goal == value || t < movingFrom) return
            if (perStepMs == 0L) { value = goal; return }
            val done = ((t - movingFrom) / perStepMs).toInt() + 1
            val dir = Integer.signum(goal - value)
            repeat(done) { if (value != goal) value += dir }
            movingFrom += done * perStepMs
        }

        fun read(): Double? { settleTo(clock); return if (blind) null else value.toDouble() }

        fun stepper() = SonyStepper(::step, ::read, sleep = { clock += it }, now = { clock })
    }

    @Test fun reachesTheTargetInOneJump() {
        val cam = FakeCamera(10)
        assertEquals(SonyStepper.Result.REACHED, cam.stepper().moveTo(25.0))
        assertEquals(25, cam.value)
        assertEquals(1, cam.commands)
    }

    @Test fun waitsForASlowCameraInsteadOfSendingMoreSteps() {
        val cam = FakeCamera(10, lagMs = 700)
        assertEquals(SonyStepper.Result.REACHED, cam.stepper().moveTo(11.0))
        assertEquals(11, cam.value)
        assertEquals(1, cam.commands)
    }

    @Test fun letsALongJumpFinishBeforeJudgingIt() {
        val cam = FakeCamera(0, lagMs = 300, perStepMs = 150)
        assertEquals(SonyStepper.Result.REACHED, cam.stepper().moveTo(40.0))
        assertEquals(40, cam.value)
        assertEquals(1, cam.commands)
    }

    @Test fun fallsBackToSingleStepsWhenTheCameraIgnoresTheCount() {
        val cam = FakeCamera(10, jumps = false)
        assertEquals(SonyStepper.Result.REACHED, cam.stepper().moveTo(14.0))
        assertEquals(14, cam.value)
        assertEquals(4, cam.commands)
    }

    @Test fun movesDown() {
        val cam = FakeCamera(30)
        assertEquals(SonyStepper.Result.REACHED, cam.stepper().moveTo(12.0))
        assertEquals(12, cam.value)
    }

    @Test fun reversesOnceWhenTheCameraStepsTheOtherWay() {
        val cam = FakeCamera(20, inverted = true, jumps = false)
        assertEquals(SonyStepper.Result.REACHED, cam.stepper().moveTo(23.0))
        assertEquals(23, cam.value)
    }

    @Test fun stopsAtTheNearestValueWhenTheTargetIsSkipped() {
        val cam = FakeCamera(10, skip = setOf(13), jumps = false)
        assertEquals(SonyStepper.Result.NEAREST, cam.stepper().moveTo(13.0))
        assertEquals(14, cam.value)
    }

    @Test fun reportsACameraThatDoesNotMove() {
        val cam = FakeCamera(10, deaf = true)
        assertEquals(SonyStepper.Result.STUCK, cam.stepper().moveTo(20.0))
        assertEquals(1, cam.commands)
        assertTrue(cam.clock >= SonyStepper.CHANGE_WAIT_MS)
    }

    @Test fun stopsAtTheEndOfTheRange() {
        val cam = FakeCamera(55, max = 57)
        assertEquals(SonyStepper.Result.STUCK, cam.stepper().moveTo(60.0))
        assertEquals(57, cam.value)
        assertTrue(cam.commands <= 3)
    }

    @Test fun doesNothingWhenAlreadyThere() {
        val cam = FakeCamera(10)
        assertEquals(SonyStepper.Result.REACHED, cam.stepper().moveTo(10.2))
        assertEquals(0, cam.commands)
    }

    @Test fun givesUpWhenTheValueCannotBeRead() {
        assertEquals(SonyStepper.Result.UNKNOWN, FakeCamera(10, blind = true).stepper().moveTo(12.0))
    }

    @Test fun stepByteCarriesASignedCount() {
        assertEquals(1.toByte(), SonyStepper.stepByte(1))
        assertEquals(0xFF.toByte(), SonyStepper.stepByte(-1))
        assertEquals(0xFB.toByte(), SonyStepper.stepByte(-5))
        assertEquals(100.toByte(), SonyStepper.stepByte(500))
    }
}
