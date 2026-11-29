package com.example.vr180.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** 鏡片中心的垂直定位方式（對應 Cardboard 規格的 vertical_alignment）。 */
enum class VerticalAlignment { BOTTOM, CENTER, TOP }

/**
 * 眼鏡（鏡片）設定檔：屬於「眼鏡」的屬性，全域共用。
 * 距離單位一律為毫米；畸變係數沿用 Cardboard 定義（以 tan 角度為半徑單位）。
 */
data class LensProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val interLensMm: Float,        // 兩鏡片中心距離（軟體上的「眼距」）
    val screenToLensMm: Float,     // 螢幕到鏡片距離，決定畫面比例
    val lensHeightMm: Float,       // 鏡片中心到螢幕下緣（BOTTOM）或上緣（TOP）的距離；CENTER 時為相對螢幕中心的上下偏移（正 = 往上）
    val alignment: VerticalAlignment,
    val k1: Float,
    val k2: Float,
    val halfFovDeg: Float,         // 單眼可視半角，超出部分塗黑
    val offsetXMm: Float = 0f,     // 兩眼畫面一起左右平移（正 = 往右）；手機沒放在眼鏡正中間時用
    val tiltDeg: Float = 0f,       // 手機在眼鏡裡歪斜：兩鏡片中心連線相對螢幕水平的角度（正 = 右眼較高）
) {
    val isPreset: Boolean get() = id.startsWith("preset-")

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name)
        .put("interLensMm", interLensMm.toDouble())
        .put("screenToLensMm", screenToLensMm.toDouble())
        .put("lensHeightMm", lensHeightMm.toDouble())
        .put("alignment", alignment.name)
        .put("k1", k1.toDouble()).put("k2", k2.toDouble())
        .put("halfFovDeg", halfFovDeg.toDouble())
        .put("offsetXMm", offsetXMm.toDouble())
        .put("tiltDeg", tiltDeg.toDouble())

    companion object {
        fun fromJson(o: JSONObject) = LensProfile(
            id = o.optString("id", UUID.randomUUID().toString()),
            name = o.optString("name", "未命名"),
            interLensMm = o.optDouble("interLensMm", 63.0).toFloat(),
            screenToLensMm = o.optDouble("screenToLensMm", 40.0).toFloat(),
            lensHeightMm = o.optDouble("lensHeightMm", 31.0).toFloat(),
            alignment = runCatching { VerticalAlignment.valueOf(o.optString("alignment")) }
                .getOrDefault(VerticalAlignment.BOTTOM),
            k1 = o.optDouble("k1", 0.3).toFloat(),
            k2 = o.optDouble("k2", 0.2).toFloat(),
            halfFovDeg = o.optDouble("halfFovDeg", 50.0).toFloat(),
            offsetXMm = o.optDouble("offsetXMm", 0.0).toFloat(),
            tiltDeg = o.optDouble("tiltDeg", 0.0).toFloat(),
        )

        const val CARDBOARD_DEFAULT_ID = "preset-cardboard-v1"
        const val CARDBOARD_V2_ID = "preset-cardboard-v2"
        const val GENERIC_CENTER_ID = "preset-generic-center"

        /** Cardboard 官方預設值（與 Cardboard SDK 未設定眼鏡時使用的參數相同）。 */
        fun cardboardDefault(): LensProfile = presets().first()

        /**
         * 預設檔僅為起點，請戴上眼鏡後在 VR 校正模式微調。
         * 預設檔使用固定 id 且永遠不會被修改；校正後會另存成新的設定檔。
         * name 只是開發用的英文備註，畫面上的名稱一律用 [displayName] 依語言取得。
         */
        fun presets(): List<LensProfile> = listOf(
            // Cardboard v1 官方參數（tray 35mm，扣掉約 4mm 手機下邊框）
            LensProfile(id = CARDBOARD_DEFAULT_ID, name = "Cardboard defaults", interLensMm = 60f, screenToLensMm = 42f,
                lensHeightMm = 31f, alignment = VerticalAlignment.BOTTOM,
                k1 = 0.441f, k2 = 0.156f, halfFovDeg = 40f),
            LensProfile(id = CARDBOARD_V2_ID, name = "Cardboard v2 (approx.)", interLensMm = 63.9f, screenToLensMm = 39.3f,
                lensHeightMm = 31f, alignment = VerticalAlignment.BOTTOM,
                k1 = 0.34f, k2 = 0.55f, halfFovDeg = 50f),
            LensProfile(id = GENERIC_CENTER_ID, name = "Generic (screen-centered)", interLensMm = 63f, screenToLensMm = 40f,
                lensHeightMm = 0f, alignment = VerticalAlignment.CENTER,
                k1 = 0.30f, k2 = 0.20f, halfFovDeg = 50f),
        )
    }
}

/** 字幕外觀設定（字體大小與畫面位置），套用於 VR180 / 360° / Cinema 2D。 */
data class SubtitleStyle(
    val fontSize: Float = DEFAULT_FONT_SIZE,
    val posX: Float = DEFAULT_POS_X,
    val posY: Float = DEFAULT_POS_Y,
) {
    companion object {
        const val DEFAULT_FONT_SIZE = 48f
        const val MIN_FONT_SIZE = 24f
        const val MAX_FONT_SIZE = 84f
        const val DEFAULT_POS_X = 0f
        const val DEFAULT_POS_Y = -0.65f
    }
}

/** 手機本身的校正：螢幕實際尺寸、陀螺儀漂移、延遲預測。 */
data class DeviceCalib(
    val pxPerMm: Float = 0f,            // 0 = 尚未校正，改用系統回報的 DPI
    val yawDriftDegPerSec: Float = 0f,  // 靜置量測到的水平漂移速率
    val predictionMs: Float = 25f,      // 頭部方向往前預測的時間
    val fullRecenter: Boolean = false,  // 置中方式：false = 只轉水平，true = 全方向（躺著看）
    val dwellEnabled: Boolean = true,   // 凝視點擊：預設開啟（使用者可在設定中關閉）
    val dwellMs: Long = 1200L,          // 凝視觸發時間（毫秒）
    val video360Enabled: Boolean = false, // 360° 單眼模式：預設關閉
    val subtitlesEnabled: Boolean = true, // SRT 字幕開關：預設開啟
    val subtitleFontSize: Float = SubtitleStyle.DEFAULT_FONT_SIZE,
    val subtitlePosX: Float = SubtitleStyle.DEFAULT_POS_X,
    val subtitlePosY: Float = SubtitleStyle.DEFAULT_POS_Y,
) {
    val subtitleStyle: SubtitleStyle
        get() = SubtitleStyle(subtitleFontSize, subtitlePosX, subtitlePosY)

    fun withSubtitleStyle(style: SubtitleStyle) = copy(
        subtitleFontSize = style.fontSize,
        subtitlePosX = style.posX,
        subtitlePosY = style.posY,
    )

    fun toJson(): JSONObject = JSONObject()
        .put("pxPerMm", pxPerMm.toDouble())
        .put("yawDriftDegPerSec", yawDriftDegPerSec.toDouble())
        .put("predictionMs", predictionMs.toDouble())
        .put("fullRecenter", fullRecenter)
        .put("dwellEnabled", dwellEnabled)
        .put("dwellDefaultV2", true)
        .put("dwellMs", dwellMs)
        .put("video360Enabled", video360Enabled)
        .put("subtitlesEnabled", subtitlesEnabled)
        .put("subtitleFontSize", subtitleFontSize.toDouble())
        .put("subtitlePosX", subtitlePosX.toDouble())
        .put("subtitlePosY", subtitlePosY.toDouble())

    companion object {
        fun fromJson(o: JSONObject) = DeviceCalib(
            pxPerMm = o.optDouble("pxPerMm", 0.0).toFloat(),
            yawDriftDegPerSec = o.optDouble("yawDriftDegPerSec", 0.0).toFloat(),
            predictionMs = o.optDouble("predictionMs", 25.0).toFloat(),
            fullRecenter = o.optBoolean("fullRecenter", false),
            // 舊版 device.json（尚未有 dwellDefaultV2）預設為關閉；升級後改為預設開啟，使用者主動關閉後才會保留 false
            dwellEnabled = if (o.optBoolean("dwellDefaultV2", false)) o.optBoolean("dwellEnabled", true) else true,
            dwellMs = o.optLong("dwellMs", 1200L),
            video360Enabled = o.optBoolean("video360Enabled", false),
            subtitlesEnabled = o.optBoolean("subtitlesEnabled", true),
            subtitleFontSize = o.optDouble("subtitleFontSize", SubtitleStyle.DEFAULT_FONT_SIZE.toDouble()).toFloat(),
            subtitlePosX = o.optDouble("subtitlePosX", SubtitleStyle.DEFAULT_POS_X.toDouble()).toFloat(),
            subtitlePosY = o.optDouble("subtitlePosY", SubtitleStyle.DEFAULT_POS_Y.toDouble()).toFloat(),
        )
    }
}

/** 內容場景校正：屬於「影片」的屬性，每支影片各自儲存（並以 sidecar 存回 NAS）。 */
data class SceneCalib(
    val yawDeg: Float = 0f,           // 影片正前方
    val pitchDeg: Float = 0f,         // 拍攝時攝影機仰俯
    val rollDeg: Float = 0f,          // 地平線傾斜
    val eyeVerticalDeg: Float = 0f,   // 左右眼垂直落差（雙鏡頭沒對齊）
    val convergenceDeg: Float = 0f,   // 左右眼水平位移（深度舒適度）
    val swapEyes: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("version", 1)
        .put("yawDeg", yawDeg.toDouble()).put("pitchDeg", pitchDeg.toDouble())
        .put("rollDeg", rollDeg.toDouble())
        .put("eyeVerticalDeg", eyeVerticalDeg.toDouble())
        .put("convergenceDeg", convergenceDeg.toDouble())
        .put("swapEyes", swapEyes)

    companion object {
        fun fromJson(o: JSONObject) = SceneCalib(
            yawDeg = o.optDouble("yawDeg", 0.0).toFloat(),
            pitchDeg = o.optDouble("pitchDeg", 0.0).toFloat(),
            rollDeg = o.optDouble("rollDeg", 0.0).toFloat(),
            eyeVerticalDeg = o.optDouble("eyeVerticalDeg", 0.0).toFloat(),
            convergenceDeg = o.optDouble("convergenceDeg", 0.0).toFloat(),
            swapEyes = o.optBoolean("swapEyes", false),
        )
    }
}

/** Cinema 2D 虛擬螢幕設定（與 VR180 場景校正獨立）。 */
data class CinemaCalib(
    val sizeM: Float = 3.2f,
    val distanceM: Float = 3.0f,
    val offsetXM: Float = 0f,
    val offsetYM: Float = 0f,
    val yawDeg: Float = 0f,
    val pitchDeg: Float = 0f,
    val enabled: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("sizeM", sizeM.toDouble())
        .put("distanceM", distanceM.toDouble())
        .put("offsetXM", offsetXM.toDouble())
        .put("offsetYM", offsetYM.toDouble())
        .put("yawDeg", yawDeg.toDouble())
        .put("pitchDeg", pitchDeg.toDouble())
        .put("enabled", enabled)

    companion object {
        fun fromJson(o: JSONObject) = CinemaCalib(
            sizeM = o.optDouble("sizeM", 3.2).toFloat(),
            distanceM = o.optDouble("distanceM", 3.0).toFloat(),
            offsetXM = o.optDouble("offsetXM", 0.0).toFloat(),
            offsetYM = o.optDouble("offsetYM", 0.0).toFloat(),
            yawDeg = o.optDouble("yawDeg", 0.0).toFloat(),
            pitchDeg = o.optDouble("pitchDeg", 0.0).toFloat(),
            enabled = o.optBoolean("enabled", false),
        )
    }
}

data class SmbConnection(
    val host: String = "",
    val share: String = "",
    val user: String = "",
    val password: String = "",
    val domain: String = "",
) {
    fun toJson(): JSONObject = JSONObject().put("host", host).put("share", share)
        .put("user", user).put("password", password).put("domain", domain)

    companion object {
        fun fromJson(o: JSONObject) = SmbConnection(
            o.optString("host"), o.optString("share"), o.optString("user"),
            o.optString("password"), o.optString("domain"),
        )
    }
}

/** 首頁的一組 NAS 連線。name 空白時顯示 \\主機\分享。 */
data class SmbProfile(val id: String, val name: String = "", val conn: SmbConnection = SmbConnection()) {
    val label: String get() = name.ifBlank { "\\\\${conn.host}\\${conn.share}" }

    fun toJson(): JSONObject = conn.toJson().put("id", id).put("name", name)

    companion object {
        /** 0.1.16 以前的 connection.json 升級成第一個 profile 時用的 id。 */
        const val MIGRATED_ID = "migrated"

        fun fromJson(o: JSONObject) = SmbProfile(o.optString("id"), o.optString("name"), SmbConnection.fromJson(o))

        fun listToJson(list: List<SmbProfile>): JSONObject =
            JSONObject().put("profiles", JSONArray().apply { list.forEach { put(it.toJson()) } })

        /** 沒有 id 的項目（手動編輯造成）略過，避免之後無法修改或刪除。 */
        fun listFromJson(o: JSONObject): List<SmbProfile> {
            val arr = o.optJSONArray("profiles") ?: return emptyList()
            return (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let(::fromJson)?.takeIf { it.id.isNotBlank() }
            }
        }

        /** 舊版只存一組連線：有填主機才升級成 profile。 */
        fun migrate(old: SmbConnection?): List<SmbProfile> =
            if (old != null && old.host.isNotBlank()) listOf(SmbProfile(MIGRATED_ID, conn = old)) else emptyList()
    }
}
