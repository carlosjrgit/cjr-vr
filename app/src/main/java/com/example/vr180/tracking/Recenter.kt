package com.example.vr180.tracking

import com.example.vr180.render.M3
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * 根據當下視線（reticle 方向）建立「同時對齊 yaw 與 pitch、但維持水平不歪斜」的參考矩陣。
 * 當視線接近正上方或正下方（|pitch| > 75°）時，直接沿用完整方向 g，避免極點萬向節死鎖。
 */
fun reticleReference(g: FloatArray): FloatArray {
    val fx = -g[2]
    val fy = -g[5]
    val fz = -g[8]
    val pitch = asin(fy.coerceIn(-1f, 1f))
    if (abs(pitch) > POLE_PITCH_RAD) return g.copyOf()
    val yaw = atan2(-fx, -fz)
    return M3.mul(M3.rotY(yaw), M3.rotX(pitch))
}

/**
 * 重新置中後的頭部方向（世界 ← 螢幕）。
 *
 * 不論 full 為 true（全方向，含側躺 roll）或 false（依 reticle 對齊 yaw + pitch 並保持水平），
 * 皆先在真實世界垂直軸套用漂移補償 drift，再相對參考方向 ref 還原。
 */
fun recenteredHead(g: FloatArray, ref: FloatArray, yaw0: Float, drift: Float, full: Boolean): FloatArray =
    M3.mul(M3.transpose(ref), M3.mul(M3.rotY(drift), g))

/**
 * 視窗化低通濾波的水平漂移抑制器（針對 400 Hz 的 GAME_ROTATION_VECTOR 雜訊與殘餘陀螺儀零偏）。
 *
 * 解決舊版逐筆微分的兩個問題：
 * 1. 400 Hz 逐筆微分（dt ≈ 2.5 ms）會把感測器微幅雜訊放大 400 倍，導致靜止偵測幾乎無法觸發。
 * 2. 短暫慢速凝視微調（例如 Dwell click 瞄準按鈕）若過快寫入偏置，移動頭部時反而會把選單推著滑走。
 *
 * 作法：
 * - 以 0.20 秒視窗計算真實世界角速度（雜訊降低 ~100 倍），並檢查水平漂移速率是否穩定。
 * - 連續靜止 ≥ 0.40 秒且水平速率平穩時，才鎖定抵銷靜止微漂；
 * - 連續平穩靜止 ≥ 1.20 秒後，才以慢速時間常數（4 秒）收斂長期零偏 yawBiasRadPerSec，
 *   避免人類短暫慢速瞄準被誤學成感測器偏置。
 * - 真實轉頭（經 40 ms 低通濾波後的角速度超過門檻）立刻解除靜止鎖定，不影響 1:1 追蹤。
 */
internal class YawDriftStabilizer {
    private var prevG: FloatArray? = null
    private var winStartG: FloatArray? = null
    private var winElapsedSec = 0f

    // 40 ms 低通濾波角速度分量（對有號分量濾波，讓 400 Hz 零均值雜訊抵銷，再取向量長度）
    private var filtRx = 0f
    private var filtYawRate = 0f
    private var filtRz = 0f

    // 視窗級穩定狀態
    private var prevWinYawRate = 0f
    private var hasPrevWin = false
    private var steadyStillSec = 0f
    private var stationaryLocked = false

    var yawBiasRadPerSec = 0f
        private set
    var correctionRad = 0f
        private set

    fun reset(currentG: FloatArray? = null) {
        val copy = currentG?.copyOf()
        prevG = copy
        winStartG = copy?.copyOf()
        winElapsedSec = 0f
        filtRx = 0f
        filtYawRate = 0f
        filtRz = 0f
        prevWinYawRate = 0f
        hasPrevWin = false
        steadyStillSec = 0f
        stationaryLocked = false
        yawBiasRadPerSec = 0f
        correctionRad = 0f
    }

    /**
     * @param g 目前未經預測的 GL 世界旋轉矩陣
     * @param dtSec 與上一筆樣本的時間差（秒）
     * @param manualDriftRadPerSec 使用者手動校正的水平漂移補償角速度（rad/s）
     */
    fun update(g: FloatArray, dtSec: Float, manualDriftRadPerSec: Float = 0f) {
        val prev = prevG
        prevG = g.copyOf()
        if (prev == null || dtSec !in 1e-4f..0.1f) {
            if (winStartG == null) winStartG = g.copyOf()
            return
        }

        // 1) 逐筆相對旋轉（世界座標）與 40 ms 低通濾波：偵測快速／真實轉頭
        val dw = M3.mul(g, M3.transpose(prev))
        val instRx = (dw[7] - dw[5]) * 0.5f / dtSec
        val instRy = (dw[2] - dw[6]) * 0.5f / dtSec
        val instRz = (dw[3] - dw[1]) * 0.5f / dtSec
        val instResidualYaw = instRy + manualDriftRadPerSec
        val lpfAlpha = dtSec / (FAST_LPF_TAU_SEC + dtSec)
        filtRx += lpfAlpha * (instRx - filtRx)
        filtYawRate += lpfAlpha * (instResidualYaw - filtYawRate)
        filtRz += lpfAlpha * (instRz - filtRz)
        val filtTiltRate = hypot(filtRx, filtRz)

        // 若偵測到明確轉頭或大幅點頭，立刻解除靜止鎖定
        if (abs(filtYawRate) > BREAKOUT_YAW_RATE || filtTiltRate > BREAKOUT_TILT_RATE) {
            stationaryLocked = false
            steadyStillSec = 0f
            hasPrevWin = false
            winStartG = g.copyOf()
            winElapsedSec = 0f
        } else {
            // 2) 0.20 秒視窗角速度評估（濾除 400 Hz 感測器量化雜訊）
            val wStart = winStartG ?: g.copyOf().also { winStartG = it }
            winElapsedSec += dtSec
            if (winElapsedSec >= WINDOW_SEC) {
                val wDw = M3.mul(g, M3.transpose(wStart))
                val wRx = (wDw[7] - wDw[5]) * 0.5f / winElapsedSec
                val wRy = (wDw[2] - wDw[6]) * 0.5f / winElapsedSec
                val wRz = (wDw[3] - wDw[1]) * 0.5f / winElapsedSec

                val winTiltRate = hypot(wRx, wRz)
                val winResidualYaw = wRy + manualDriftRadPerSec
                val steadyRate = !hasPrevWin || abs(winResidualYaw - prevWinYawRate) < MAX_YAW_STEP_BETWEEN_WINDOWS

                if (winTiltRate < MAX_STILL_TILT_RATE && abs(winResidualYaw) < MAX_STILL_YAW_RATE && steadyRate) {
                    steadyStillSec += winElapsedSec
                    if (steadyStillSec >= LOCK_CONFIRM_SEC) {
                        stationaryLocked = true
                    }
                    if (steadyStillSec >= BIAS_LEARN_DELAY_SEC) {
                        val bAlpha = (winElapsedSec / BIAS_TAU_SEC).coerceIn(0f, 1f)
                        yawBiasRadPerSec = (yawBiasRadPerSec + bAlpha * (winResidualYaw - yawBiasRadPerSec))
                            .coerceIn(-MAX_BIAS_RATE, MAX_BIAS_RATE)
                    }
                } else {
                    stationaryLocked = false
                    steadyStillSec = 0f
                }

                prevWinYawRate = winResidualYaw
                hasPrevWin = true
                winStartG = g.copyOf()
                winElapsedSec = 0f
            }
        }

        // 3) 套用補償：靜止鎖定時直接抵銷殘餘微漂；移動時僅扣長期已收斂的零偏
        if (stationaryLocked) {
            correctionRad -= instResidualYaw * dtSec
        } else {
            correctionRad -= yawBiasRadPerSec * dtSec
        }
    }

    private companion object {
        const val FAST_LPF_TAU_SEC = 0.04f               // 40 ms 快速濾波（即時解除轉頭鎖定）
        const val WINDOW_SEC = 0.20f                     // 200 ms 視窗（壓制 400 Hz 感測器雜訊）
        const val MAX_STILL_TILT_RATE = 0.045f           // ~2.6°/s（容許配戴頭顯時的呼吸／心跳微晃）
        const val MAX_STILL_YAW_RATE = 0.045f            // ~2.6°/s（殘餘漂移範圍）
        const val MAX_YAW_STEP_BETWEEN_WINDOWS = 0.012f  // ~0.7°/s（漂移速率須平穩，排除瞄準變速）
        const val BREAKOUT_YAW_RATE = 0.055f             // ~3.1°/s（真實水平轉頭門檻）
        const val BREAKOUT_TILT_RATE = 0.080f            // ~4.6°/s（真實大幅點頭／歪頭門檻）
        const val LOCK_CONFIRM_SEC = 0.40f               // 連續平穩靜止 0.4 秒即鎖定防滑
        const val BIAS_LEARN_DELAY_SEC = 1.20f           // 連續平穩 1.2 秒才開始學習長期零偏
        const val BIAS_TAU_SEC = 4.0f                    // 4 秒慢速收斂，防止誤學人類慢速瞄準
        const val MAX_BIAS_RATE = 0.035f                 // 最大長期零偏補償 ~2.0°/s
    }
}

private const val POLE_PITCH_RAD = 1.31f // ~75°
