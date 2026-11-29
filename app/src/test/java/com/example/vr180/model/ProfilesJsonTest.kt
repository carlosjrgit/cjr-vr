package com.example.vr180.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** 這些 JSON 是已經部署的資料格式（docs/data-formats.md）：來回轉換要一致，缺欄位要回到預設值。 */
class ProfilesJsonTest {
    @Test fun lensRoundTrips() {
        val l = LensProfile.cardboardDefault().copy(id = "mine", name = "我的眼鏡", k1 = 0.33f, tiltDeg = -1.2f)
        assertEquals(l, LensProfile.fromJson(JSONObject(l.toJson().toString())))
    }

    @Test fun sceneRoundTripsAndDefaults() {
        val s = SceneCalib(yawDeg = 12f, pitchDeg = -3.5f, rollDeg = 0.4f, swapEyes = true)
        assertEquals(s, SceneCalib.fromJson(JSONObject(s.toJson().toString())))
        assertEquals(SceneCalib(), SceneCalib.fromJson(JSONObject()))
    }

    @Test fun deviceDefaults() {
        val def = DeviceCalib()
        assertEquals(true, def.dwellEnabled)
        assertEquals(1200L, def.dwellMs)
        assertEquals(false, def.video360Enabled)
        assertEquals(true, def.subtitlesEnabled)
        assertEquals(SubtitleStyle(), def.subtitleStyle)
        assertEquals(def, DeviceCalib.fromJson(JSONObject()))
        // 舊版未含 dwellDefaultV2 的設定檔升級後預設開啟 dwell
        val legacyOff = JSONObject().put("dwellEnabled", false)
        assertEquals(true, DeviceCalib.fromJson(legacyOff).dwellEnabled)
        // 使用者於新版明確關閉 dwell 後，來回序列化必須保留關閉狀態
        val d = DeviceCalib(
            pxPerMm = 17.3f, yawDriftDegPerSec = 0.01f, predictionMs = 30f,
            dwellEnabled = false, dwellMs = 800L, video360Enabled = true, subtitlesEnabled = false,
            subtitleFontSize = 64f, subtitlePosX = 0.25f, subtitlePosY = -0.2f,
        )
        assertEquals(d, DeviceCalib.fromJson(JSONObject(d.toJson().toString())))
    }

    @Test fun cinemaRoundTripsAndDefaults() {
        val def = CinemaCalib()
        assertEquals(0f, def.yawDeg)
        assertEquals(0f, def.pitchDeg)
        assertEquals(def, CinemaCalib.fromJson(JSONObject()))
        val c = CinemaCalib(sizeM = 4.5f, distanceM = 5.0f, offsetXM = -0.4f, offsetYM = 0.3f, enabled = true)
        assertEquals(c, CinemaCalib.fromJson(JSONObject(c.toJson().toString())))
        val oriented = CinemaCalib(
            sizeM = 4.0f, distanceM = 3.5f, offsetXM = 0.2f, offsetYM = -0.1f,
            yawDeg = 45f, pitchDeg = -15f, enabled = true,
        )
        assertEquals(oriented, CinemaCalib.fromJson(JSONObject(oriented.toJson().toString())))
        // 舊版 JSON 缺少 yawDeg/pitchDeg 時必須回退為 0
        val legacyJson = JSONObject()
            .put("sizeM", 4.5).put("distanceM", 5.0).put("offsetXM", -0.4).put("offsetYM", 0.3).put("enabled", true)
        assertEquals(c, CinemaCalib.fromJson(legacyJson))
    }

    @Test fun connectionRoundTrips() {
        val c = SmbConnection("nas.local", "video", "me", "secret")
        assertEquals(c, SmbConnection.fromJson(JSONObject(c.toJson().toString())))
    }

    @Test fun smbProfilesRoundTrip() {
        val list = listOf(
            SmbProfile("a", "客廳", SmbConnection("192.168.1.20", "video", "me", "pw")),
            SmbProfile("b", conn = SmbConnection("192.168.1.20", "kids")),
        )
        assertEquals(list, SmbProfile.listFromJson(JSONObject(SmbProfile.listToJson(list).toString())))
        assertEquals(emptyList<SmbProfile>(), SmbProfile.listFromJson(JSONObject()))
    }

    @Test fun smbProfileWithoutIdIsSkipped() {
        val o = JSONObject().put("profiles", org.json.JSONArray().put(JSONObject().put("host", "x")))
        assertEquals(emptyList<SmbProfile>(), SmbProfile.listFromJson(o))
    }

    @Test fun oldSingleConnectionMigrates() {
        val old = SmbConnection("nas", "video", "me", "pw")
        assertEquals(listOf(SmbProfile(SmbProfile.MIGRATED_ID, conn = old)), SmbProfile.migrate(old))
        assertEquals(emptyList<SmbProfile>(), SmbProfile.migrate(SmbConnection()))
        assertEquals(emptyList<SmbProfile>(), SmbProfile.migrate(null))
    }

    @Test fun smbProfileLabelFallsBackToPath() {
        assertEquals("\\\\nas\\video", SmbProfile("a", conn = SmbConnection("nas", "video")).label)
        assertEquals("客廳", SmbProfile("a", "客廳", SmbConnection("nas", "video")).label)
    }
}
