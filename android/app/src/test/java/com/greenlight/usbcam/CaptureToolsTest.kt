package com.greenlight.usbcam

import android.view.KeyEvent
import android.view.Surface
import com.greenlight.usbcam.remote.Program
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureToolsTest {
    private fun shotTimes(program: Program, takes: Long, until: Long, ok: (Int) -> Boolean = { true }): Pair<List<Long>, ShotSeries> {
        val series = ShotSeries(program, 0)
        val times = mutableListOf<Long>()
        var doneAt = -1L
        var now = 0L
        while (now <= until && series.step(now) != ShotSeries.Step.Done) {
            if (doneAt == now) { series.shotFinished(ok(times.size)); doneAt = -1 }
            if (series.step(now) == ShotSeries.Step.Shoot) { times += now; series.shotStarted(now); doneAt = now + takes }
            now += 100
        }
        return times to series
    }

    @Test fun selfTimerWaitsThenTakesOnePhoto() {
        val series = ShotSeries(Program(delayS = 10), 0)
        assertEquals(ShotSeries.Step.Wait(10), series.step(0))
        assertEquals(ShotSeries.Step.Wait(1), series.step(9_500))
        val (times, done) = shotTimes(Program(delayS = 10), 500, 60_000)
        assertEquals(listOf(10_000L), times)
        assertEquals(1, done.saved)
    }

    @Test fun intervalIsMeasuredFromStartToStart() =
        assertEquals(listOf(0L, 5_000L, 10_000L, 15_000L), shotTimes(Program(frames = 4, intervalS = 5.0), 1_000, 60_000).first)

    @Test fun slowPhotosNeverOverlapOrCatchUpInABurst() =
        assertEquals(listOf(0L, 3_000L, 6_000L), shotTimes(Program(frames = 3, intervalS = 1.0), 3_000, 60_000).first)

    @Test fun zeroFramesKeepsGoing() =
        assertEquals(11, shotTimes(Program(frames = 0, intervalS = 1.0), 200, 10_000).first.size)

    @Test fun threeFailuresInARowEndTheSeries() {
        val (times, series) = shotTimes(Program(frames = 100, intervalS = 1.0), 200, 200_000) { it <= 2 }
        assertEquals(5, times.size)
        assertEquals(2, series.saved)
    }

    private fun picture(level: Int, block: Int = 0) = IntArray(160 * 90) { if (it < block) level + 100 else level }

    @Test fun movementIsSeenAndLightChangesAreNot() {
        val detector = MotionDetector(1)
        assertFalse(detector.moving(picture(80)))
        assertFalse(detector.moving(picture(80)))
        assertFalse(detector.moving(picture(120)))
        assertTrue(detector.moving(picture(120, block = 1000)))
        detector.reset()
        assertFalse(detector.moving(picture(80)))
    }

    @Test fun sensitivityDecidesHowMuchMustMove() {
        fun sees(sensitivity: Int, pixels: Int) = MotionDetector(sensitivity).run { moving(picture(80)); moving(picture(80, pixels)) }
        assertTrue(sees(2, 100))
        assertFalse(sees(1, 100))
        assertTrue(sees(1, 400))
        assertFalse(sees(0, 400))
        assertTrue(sees(0, 1000))
    }

    @Test fun motionPhotosKeepTheirDistance() {
        val rule = MotionRule(video = false, gapMs = 5_000, armedAt = 0)
        assertEquals(MotionRule.Action.NONE, rule.next(true, 1_000, false, false))
        assertEquals(MotionRule.Action.PHOTO, rule.next(true, 2_500, false, false))
        assertEquals(MotionRule.Action.NONE, rule.next(true, 4_000, false, false))
        assertEquals(MotionRule.Action.NONE, rule.next(true, 8_000, true, false))
        assertEquals(MotionRule.Action.NONE, rule.next(false, 8_250, false, false))
        assertEquals(MotionRule.Action.PHOTO, rule.next(true, 8_500, false, false))
    }

    @Test fun motionVideoStopsAfterStillness() {
        val rule = MotionRule(video = true, gapMs = 5_000, armedAt = 0)
        assertEquals(MotionRule.Action.START_VIDEO, rule.next(true, 3_000, false, false))
        assertEquals(MotionRule.Action.NONE, rule.next(true, 3_250, false, false))
        assertEquals(MotionRule.Action.NONE, rule.next(true, 6_000, false, true))
        assertEquals(MotionRule.Action.NONE, rule.next(false, 10_000, false, true))
        assertEquals(MotionRule.Action.STOP_VIDEO, rule.next(false, 11_000, false, true))
        assertEquals(MotionRule.Action.NONE, rule.next(true, 11_250, false, true))
        assertEquals(MotionRule.Action.START_VIDEO, rule.next(true, 12_000, false, false))
    }

    @Test fun motionLeavesAVideoStartedByHandAlone() {
        val rule = MotionRule(video = true, gapMs = 1_000, armedAt = 0)
        assertEquals(MotionRule.Action.NONE, rule.next(true, 3_000, false, true))
        assertEquals(MotionRule.Action.NONE, rule.next(false, 9_000, false, true))
        assertFalse(rule.ownsVideo)
    }

    @Test fun volumeKeysFollowTheSetting() {
        assertEquals(ShutterKeys.Press.PHOTO, ShutterKeys.meaning(KeyEvent.KEYCODE_VOLUME_UP, "photo", false))
        assertEquals(ShutterKeys.Press.VIDEO, ShutterKeys.meaning(KeyEvent.KEYCODE_VOLUME_DOWN, "video", false))
        assertEquals(ShutterKeys.Press.NONE, ShutterKeys.meaning(KeyEvent.KEYCODE_VOLUME_UP, "off", true))
        assertEquals(ShutterKeys.Press.PHOTO, ShutterKeys.meaning(KeyEvent.KEYCODE_CAMERA, "off", false))
        assertEquals(ShutterKeys.Press.PHOTO, ShutterKeys.meaning(KeyEvent.KEYCODE_ENTER, "photo", true))
        assertEquals(ShutterKeys.Press.NONE, ShutterKeys.meaning(KeyEvent.KEYCODE_ENTER, "photo", false))
        assertEquals(ShutterKeys.Press.NONE, ShutterKeys.meaning(KeyEvent.KEYCODE_BACK, "photo", true))
    }

    @Test fun levelReadsZeroUprightInEveryScreenRotation() {
        assertEquals(0f, LevelSensor.tilt(0f, 9.8f, 0f, Surface.ROTATION_0)!!, 0.05f)
        assertEquals(0f, LevelSensor.tilt(9.8f, 0f, 0f, Surface.ROTATION_90)!!, 0.05f)
        assertEquals(0f, LevelSensor.tilt(0f, -9.8f, 0f, Surface.ROTATION_180)!!, 0.05f)
        assertEquals(0f, LevelSensor.tilt(-9.8f, 0f, 0f, Surface.ROTATION_270)!!, 0.05f)
        assertEquals(10f, LevelSensor.tilt(-1.702f, 9.651f, 0f, Surface.ROTATION_0)!!, 0.1f)
        assertNull(LevelSensor.tilt(0.1f, 0.1f, 9.8f, Surface.ROTATION_0))
    }

    @Test fun peakingMarksEdgesAndZebraMarksBrightAreas() {
        val w = 32; val h = 16
        val edge = IntArray(w * h) { if (it % w < 16) 40 else 200 }
        val out = IntArray(w * h)
        FocusAid.paint(edge, w, h, FocusAid.peakLimit(1), FocusAid.zebraLimit(0), out)
        assertEquals(FocusAid.PEAK_COLOUR, out[5 * w + 15])
        assertEquals(0, out[5 * w + 5])
        assertEquals(2 * (h - 2), out.count { it != 0 })
        FocusAid.paint(IntArray(w * h) { 250 }, w, h, FocusAid.peakLimit(0), FocusAid.zebraLimit(95), out)
        assertEquals(w * h / 2, out.count { it == FocusAid.ZEBRA_COLOUR })
        FocusAid.paint(IntArray(w * h) { 230 }, w, h, FocusAid.peakLimit(0), FocusAid.zebraLimit(95), out)
        assertTrue(out.all { it == 0 })
    }

    @Test fun frameSizesKeepTheShape() {
        assertEquals(1280 to 720, FrameTap.size(1280, 16f / 9f))
        assertEquals(960 to 720, FrameTap.size(960, 4f / 3f))
        assertEquals(480 to 960, FrameTap.size(960, 0.5f))
    }

    @Test fun smallWindowShapeStaysWithinAndroidLimits() {
        assertEquals(1920 to 1080, PreviewGeometry.windowShape(1920, 1080, 0))
        assertEquals(1080 to 1920, PreviewGeometry.windowShape(1920, 1080, 90))
        assertEquals(235 to 100, PreviewGeometry.windowShape(3000, 1000, 180))
        assertEquals(100 to 235, PreviewGeometry.windowShape(3000, 1000, 270))
    }

    @Test fun newerOrSharperPositionsWin() {
        assertTrue(LocationTagger.better(0, 50f, 120_000, 5f))
        assertTrue(LocationTagger.better(0, 5f, 1_000, 50f))
        assertFalse(LocationTagger.better(0, 50f, 1_000, 5f))
        assertFalse(LocationTagger.better(300_000, 5f, 1_000, 50f))
    }
}
