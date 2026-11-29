package com.example.vr180.tracking

import com.example.vr180.render.M3
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin

class RecenterTest {
    private val eps = 1e-4f

    /** 仰躺：頭往上仰 80°（看天花板），再往左轉 30°。 */
    private val lyingHead = M3.mul(M3.rotY(0.52f), M3.rotX(1.4f))

    private fun forward(m: FloatArray) = M3.apply(m, 0f, 0f, -1f)

    @Test fun fullRecenterMakesCurrentHeadTheFront() {
        val r = recenteredHead(lyingHead, ref = lyingHead, yaw0 = 0f, drift = 0f, full = true)
        assertArrayEquals(M3.identity(), r, eps)
    }

    @Test fun fullRecenterTracksMovementRelativeToReference() {
        // 置中後頭再往右轉 10°：結果應該就是「往右轉 10°」，與躺的姿勢無關
        val turn = M3.rotY(-0.1745f)
        val r = recenteredHead(M3.mul(lyingHead, turn), ref = lyingHead, yaw0 = 0f, drift = 0f, full = true)
        assertArrayEquals(turn, r, eps)
    }

    @Test fun reticleRecenterCentersOnReticleInAllDirections() {
        val directions = listOf(
            M3.mul(M3.rotY(0.52f), M3.rotX(0.785f)),
            M3.mul(M3.rotY(-1.57f), M3.rotX(-0.70f)),
            M3.mul(M3.rotY(3.14f), M3.rotX(0.35f)),
            M3.mul(M3.rotY(1.2f), M3.rotX(1.48f)),
            M3.mul(M3.rotY(0.8f), M3.rotX(0.61f), M3.rotZ(0.17f)),
        )
        for (g in directions) {
            val ref = reticleReference(g)
            val r = recenteredHead(g, ref = ref, yaw0 = 0f, drift = 0f, full = false)
            assertArrayEquals(floatArrayOf(0f, 0f, -1f), forward(r), eps)
        }
        val tilted = M3.mul(M3.rotY(0.8f), M3.rotX(0.61f), M3.rotZ(0.17f))
        val ref = reticleReference(tilted)
        assertEquals(0f, M3.apply(ref, 1f, 0f, 0f)[1], eps)
    }

    @Test fun driftRotatesAroundWorldVertical() {
        val g = M3.identity()
        val r = recenteredHead(g, ref = g, yaw0 = 0f, drift = 0.1f, full = true)
        assertArrayEquals(M3.rotY(0.1f), r, eps)
    }

    @Test fun yawDriftStabilizerCancels400HzNoisyStationarySlideWithoutBlockingRealTurns() {
        val stab = YawDriftStabilizer()
        val dt = 0.0025f // 400 Hz（模擬手機 SENSOR_DELAY_FASTEST 實際取樣率）
        val slowDriftRadPerSec = Math.toRadians(1.2).toFloat() // 1.2°/s 殘餘漂移
        var rawYaw = 0f
        stab.reset(M3.rotY(rawYaw))

        // 模擬 400 Hz 含感測器高頻雜訊（±0.00025 rad 俯仰微抖，逐筆微分高達 0.10 rad/s）靜止 3 秒
        var yawAfterLock = 0f
        for (step in 1..1200) {
            rawYaw += slowDriftRadPerSec * dt
            val jitterPitch = 0.00025f * sin(step * 1.9f)
            val jitterRoll = 0.00025f * sin(step * 2.7f)
            val g = M3.mul(M3.rotY(rawYaw), M3.rotX(jitterPitch), M3.rotZ(jitterRoll))
            stab.update(g, dt)
            if (step == 260) yawAfterLock = rawYaw + stab.correctionRad // 0.65s 時已鎖定
        }
        val finalYaw = rawYaw + stab.correctionRad
        assertTrue(
            "400 Hz noisy stationary drift should be cancelled (delta=${abs(finalYaw - yawAfterLock)})",
            abs(finalYaw - yawAfterLock) < 2e-3f,
        )

        // 模擬真實轉頭：30°/s 持續 0.5 秒（15°），必須 1:1 跟隨不被阻擋
        val realTurnRate = Math.toRadians(30.0).toFloat()
        val startNet = finalYaw
        for (step in 1..200) {
            rawYaw += (realTurnRate + slowDriftRadPerSec) * dt
            stab.update(M3.rotY(rawYaw), dt)
        }
        val deltaNet = (rawYaw + stab.correctionRad) - startNet
        assertEquals(realTurnRate * 0.5f, deltaNet, 0.03f)

        // reset 後補償與偏置歸零
        stab.reset(M3.rotY(rawYaw))
        assertEquals(0f, stab.correctionRad, 1e-6f)
        assertEquals(0f, stab.yawBiasRadPerSec, 1e-6f)
    }

    @Test fun briefSlowDwellAimingDoesNotInduceArtificialBiasSlide() {
        val stab = YawDriftStabilizer()
        val dt = 0.01f // 100 Hz
        var rawYaw = 0f
        stab.reset(M3.rotY(rawYaw))

        // 模擬使用者在浮動選單用 Dwell 瞄準按鈕時，短暫慢速（1.5°/s）平移頭部 0.8 秒
        val aimRate = Math.toRadians(1.5).toFloat()
        for (step in 1..80) {
            rawYaw += aimRate * dt
            stab.update(M3.rotY(rawYaw), dt)
        }
        // 短於 1.2 秒的慢速瞄準絕不能污染長期偏置，避免之後看選單時自己往反方向滑動
        assertEquals(0f, stab.yawBiasRadPerSec, 1e-6f)

        // 接著使用者低頭看下一顆按鈕（pitch 移動，yaw 不動）1 秒：畫面水平位置不得自己滑動
        val yawBeforeNod = rawYaw + stab.correctionRad
        var pitch = 0f
        for (step in 1..100) {
            pitch -= 0.3f * dt
            stab.update(M3.mul(M3.rotY(rawYaw), M3.rotX(pitch)), dt)
        }
        val yawAfterNod = rawYaw + stab.correctionRad
        assertEquals(yawBeforeNod, yawAfterNod, 1e-4f)
    }
}
