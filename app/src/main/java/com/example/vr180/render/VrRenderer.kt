package com.example.vr180.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.Surface
import com.example.vr180.model.CinemaCalib
import com.example.vr180.model.LensProfile
import com.example.vr180.model.SceneCalib
import com.example.vr180.model.SubtitleStyle
import com.example.vr180.model.VerticalAlignment
import com.example.vr180.tracking.HeadTracker
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * 硬體解碼器 → SurfaceTexture（OES 外部貼圖，零複製）→ 這裡的著色器 → 螢幕。
 * 所有參數都以 @Volatile 不可變物件交換；選單邏輯在 GL 執行緒的 [frameHook] 中執行。
 */
class VrRenderer(
    private val tracker: HeadTracker,
    private val onVideoSurface: (Surface) -> Unit,
) : GLSurfaceView.Renderer {

    enum class Mode(val id: Int) { VIDEO(0), GRID(1), NONIUS(2), CENTER(3), CINEMA(4), VIDEO_360(5) }

    @Volatile var lens: LensProfile = LensProfile.cardboardDefault()
    @Volatile var scene: SceneCalib = SceneCalib()
    @Volatile var cinema: CinemaCalib = CinemaCalib()
    @Volatile var videoAspect: Float = 16f / 9f
    @Volatile var pxPerMm: Float = 16f
    @Volatile var mode: Mode = Mode.VIDEO
    @Volatile var guide: Boolean = false
    @Volatile var hasVideo: Boolean = false
    @Volatile var subtitleText: String = ""
    @Volatile var subtitleStyle: SubtitleStyle = SubtitleStyle()

    /**
     * 切換影片時暫停取用新畫面，貼圖停在上一支的最後一格。舊解碼器關掉到新影片第一幀之間，
     * 有些解碼器會送出空白或黑色的畫面；不取用就不會閃黑。新影片第一幀出來時由播放器解除。
     */
    @Volatile var holdVideoFrame: Boolean = false

    /**
     * 切換影片時把畫面平滑調暗（true），新影片出來後平滑恢復（false）。兩支影片亮暗差很多時，
     * 眼睛不會被突然的亮度變化刺到。
     */
    @Volatile var dimVideo: Boolean = false
    private var videoGain = 1f
    private var lastFrameNanos = 0L

    /** 每幀在 GL 執行緒呼叫，傳入頭部矩陣；選單在這裡做視線判定與重繪。 */
    var frameHook: ((head: FloatArray) -> Unit)? = null

    // 選單面板（僅限 GL 執行緒存取）
    var uiOn = false
    var uiF = floatArrayOf(0f, 0f, -1f)
    var uiR = floatArrayOf(1f, 0f, 0f)
    var uiU = floatArrayOf(0f, 1f, 0f)
    var uiHalf = floatArrayOf(0.5f, 0.42f)

    private var program = 0
    private var videoTex = 0
    private var uiTex = 0
    private var subtitleTexId = 0
    private var subtitleTexW = 0
    private var subtitleTexH = 0
    private var subtitleBitmap: Bitmap? = null
    private var subtitleCanvas: Canvas? = null
    private var lastDrawnSubtitleText = ""
    private var lastDrawnSubtitleFontSize = -1f
    private val subtitleFillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = SubtitleStyle.DEFAULT_FONT_SIZE
        style = Paint.Style.FILL
    }
    private val subtitleStrokePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = SubtitleStyle.DEFAULT_FONT_SIZE
        style = Paint.Style.STROKE
        strokeWidth = 6f
        strokeJoin = Paint.Join.ROUND
    }
    private var surfaceTexture: SurfaceTexture? = null
    private var surface: Surface? = null
    @Volatile private var frameAvailable = false
    private val texMatrix = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    private var width = 1
    private var height = 1

    /** 螢幕高度（橫放時的短邊）毫米。GL 畫面還沒建立時是 0。 */
    val screenHeightMm: Float get() = if (height > 1 && pxPerMm > 0f) height / pxPerMm else 0f
    private val loc = HashMap<String, Int>()

    private val quad = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        .apply { put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); position(0) }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        releaseSurface()
        program = buildProgram(Shaders.VERTEX, Shaders.FRAGMENT)
        listOf(
            "uVideo", "uUi", "uTexMatrix", "uWorldFromEye", "uContentFromEye", "uLensCenter",
            "uPxPerTan", "uK", "uMaxTan", "uVideoOffset", "uEye", "uMode", "uHasVideo", "uGuide",
            "uUiOn", "uUiF", "uUiR", "uUiU", "uUiHalf", "uVideoGain",
            "uEyeOffset", "uCinemaCenter", "uCinemaHalf",
            "uCinemaNormal", "uCinemaRight", "uCinemaUp",
            "uSubsOn", "uSubsTex", "uSubsOrigin", "uSubsSize", "uSubsSpace",
        ).forEach { loc[it] = GLES30.glGetUniformLocation(program, it) }

        val ids = IntArray(3)
        GLES30.glGenTextures(3, ids, 0)
        videoTex = ids[0]; uiTex = ids[1]; subtitleTexId = ids[2]

        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, videoTex)
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, uiTex)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        // 先放一個 1x1 透明貼圖
        uiTexW = 0; uiTexH = 0
        uploadUi(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888))

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, subtitleTexId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        subtitleTexW = 0; subtitleTexH = 0; lastDrawnSubtitleText = ""; lastDrawnSubtitleFontSize = -1f
        drawSubtitleToBitmap("", subtitleStyle.fontSize)
        uploadSubtitle()

        val st = SurfaceTexture(videoTex).apply { setOnFrameAvailableListener { frameAvailable = true } }
        surfaceTexture = st
        surface = Surface(st).also(onVideoSurface)
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w; height = h
    }

    private var uiTexW = 0
    private var uiTexH = 0

    /** 只能在 GL 執行緒呼叫。尺寸沒變時只更新內容（texSubImage2D），不重新配置 4.8 MB 的貼圖空間。 */
    fun uploadUi(bmp: Bitmap) {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, uiTex)
        if (bmp.width == uiTexW && bmp.height == uiTexH) {
            GLUtils.texSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, bmp)
        } else {
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
            uiTexW = bmp.width; uiTexH = bmp.height
        }
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (frameAvailable && !holdVideoFrame) {
            frameAvailable = false
            surfaceTexture?.updateTexImage()
            surfaceTexture?.getTransformMatrix(texMatrix)
        }
        // 感測器時間戳跟 elapsedRealtimeNanos 同一個時間基準（含深度睡眠），用 nanoTime 會讓樣本年齡永遠算成 0
        frameHook?.invoke(tracker.headMatrix(SystemClock.elapsedRealtimeNanos()))
        // 選單重畫、上傳貼圖可能花好幾 ms：畫面用的頭部方向在那之後重新取，不拿舊的去畫
        val now = SystemClock.elapsedRealtimeNanos()
        val head = tracker.headMatrix(now)
        updateVideoGain(now)

        val l = lens; val s = scene; val c = cinema; val m = mode
        val aspect = videoAspect.coerceIn(0.25f, 4f)
        val halfW = c.sizeM * 0.5f
        val halfH = halfW / aspect
        val pxmm = pxPerMm
        val halfSep = l.interLensMm / 2f * pxmm
        val cy = when (l.alignment) {
            VerticalAlignment.BOTTOM -> l.lensHeightMm * pxmm
            VerticalAlignment.TOP -> height - l.lensHeightMm * pxmm
            VerticalAlignment.CENTER -> height / 2f + l.lensHeightMm * pxmm
        }
        val offX = l.offsetXMm * pxmm
        // 手機歪斜時只有鏡片中心的位置會變：兩中心沿著傾斜的連線分開。
        // 不需要旋轉畫面本身——陀螺儀量的就是手機方向，畫面已經對世界保持水平。
        val tilt = rad(l.tiltDeg)
        val sepX = halfSep * cos(tilt)
        val sepY = halfSep * sin(tilt)

        // 場景校正：內容 ← 世界 = Rs⁻¹；單眼修正（垂直落差、匯聚）各分一半給兩眼
        val rs = M3.mul(M3.rotY(rad(s.yawDeg)), M3.rotX(rad(s.pitchDeg)), M3.rotZ(rad(s.rollDeg)))
        val contentFromWorld = M3.transpose(rs)

        GLES30.glClearColor(0f, 0f, 0f, 1f)
        GLES30.glViewport(0, 0, width, height)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        GLES30.glUseProgram(program)

        val curSub = subtitleText
        val subStyle = subtitleStyle
        if (curSub != lastDrawnSubtitleText || subStyle.fontSize != lastDrawnSubtitleFontSize) {
            lastDrawnSubtitleText = curSub
            lastDrawnSubtitleFontSize = subStyle.fontSize
            drawSubtitleToBitmap(curSub, subStyle.fontSize)
            uploadSubtitle()
        }

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, videoTex)
        GLES30.glUniform1i(loc["uVideo"]!!, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, uiTex)
        GLES30.glUniform1i(loc["uUi"]!!, 1)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, subtitleTexId)
        GLES30.glUniform1i(loc["uSubsTex"]!!, 2)

        GLES30.glUniformMatrix4fv(loc["uTexMatrix"]!!, 1, false, texMatrix, 0)
        GLES30.glUniformMatrix3fv(loc["uWorldFromEye"]!!, 1, true, head, 0)
        GLES30.glUniform1f(loc["uPxPerTan"]!!, l.screenToLensMm * pxmm)
        GLES30.glUniform2f(loc["uK"]!!, l.k1, l.k2)
        GLES30.glUniform1f(loc["uMaxTan"]!!, tan(rad(l.halfFovDeg)))
        GLES30.glUniform1i(loc["uMode"]!!, m.id)
        GLES30.glUniform1i(loc["uHasVideo"]!!, if (hasVideo) 1 else 0)
        GLES30.glUniform1f(loc["uVideoGain"]!!, videoGain)
        GLES30.glUniform1i(loc["uGuide"]!!, if (guide) 1 else 0)
        GLES30.glUniform1i(loc["uUiOn"]!!, if (uiOn) 1 else 0)
        GLES30.glUniform3fv(loc["uUiF"]!!, 1, uiF, 0)
        GLES30.glUniform3fv(loc["uUiR"]!!, 1, uiR, 0)
        GLES30.glUniform3fv(loc["uUiU"]!!, 1, uiU, 0)
        GLES30.glUniform2fv(loc["uUiHalf"]!!, 1, uiHalf, 0)
        val cyaw = rad(c.yawDeg)
        val cpitch = rad(c.pitchDeg)
        val cRot = M3.mul(M3.rotY(cyaw), M3.rotX(cpitch))
        val worldCenter = M3.apply(cRot, c.offsetXM, c.offsetYM, -c.distanceM)
        val worldNormal = M3.apply(cRot, 0f, 0f, 1f)
        val worldRight = M3.apply(cRot, 1f, 0f, 0f)
        val worldUp = M3.apply(cRot, 0f, 1f, 0f)
        GLES30.glUniform3fv(loc["uCinemaCenter"]!!, 1, worldCenter, 0)
        GLES30.glUniform3fv(loc["uCinemaNormal"]!!, 1, worldNormal, 0)
        GLES30.glUniform3fv(loc["uCinemaRight"]!!, 1, worldRight, 0)
        GLES30.glUniform3fv(loc["uCinemaUp"]!!, 1, worldUp, 0)
        GLES30.glUniform2f(loc["uCinemaHalf"]!!, halfW, halfH)
        val showSubs = curSub.isNotBlank() && (m == Mode.VIDEO || m == Mode.VIDEO_360 || m == Mode.CINEMA)
        GLES30.glUniform1i(loc["uSubsOn"]!!, if (showSubs) 1 else 0)
        if (m == Mode.CINEMA) {
            val subsW = c.sizeM * 0.90f
            val subsH = subsW * (SUB_BMP_H.toFloat() / SUB_BMP_W.toFloat())
            val offRight = subStyle.posX * halfW
            val offUp = subStyle.posY * halfH
            GLES30.glUniform3f(
                loc["uSubsOrigin"]!!,
                worldCenter[0] + worldRight[0] * offRight + worldUp[0] * offUp,
                worldCenter[1] + worldRight[1] * offRight + worldUp[1] * offUp,
                worldCenter[2] + worldRight[2] * offRight + worldUp[2] * offUp,
            )
            GLES30.glUniform2f(loc["uSubsSize"]!!, subsW, subsH)
            GLES30.glUniform1i(loc["uSubsSpace"]!!, 1)
        } else {
            GLES30.glUniform3f(loc["uSubsOrigin"]!!, subStyle.posX * 0.75f, subStyle.posY * 0.75f, 0f)
            GLES30.glUniform2f(loc["uSubsSize"]!!, 0.80f, 0.40f)
            GLES30.glUniform1i(loc["uSubsSpace"]!!, 0)
        }

        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 0, quad)

        for (eye in 0..1) {
            val sign = if (eye == 0) 1f else -1f
            val adj = M3.mul(
                M3.rotY(rad(sign * s.convergenceDeg / 2f)),
                M3.rotX(rad(sign * s.eyeVerticalDeg / 2f)),
            )
            val contentFromEye = M3.mul(adj, contentFromWorld, head)
            val side = if (eye == 0) -1f else 1f
            val cx = width / 2f + offX + side * sepX
            val cyEye = cy + side * sepY
            val useRightHalf = (eye == 1) != s.swapEyes

            GLES30.glViewport(eye * width / 2, 0, width / 2, height)
            GLES30.glUniform1i(loc["uEye"]!!, eye)
            GLES30.glUniform3f(loc["uEyeOffset"]!!, side * (l.interLensMm * 0.0005f), 0f, 0f)
            GLES30.glUniform2f(loc["uLensCenter"]!!, cx, cyEye)
            GLES30.glUniform1f(loc["uVideoOffset"]!!, if (useRightHalf) 0.5f else 0f)
            GLES30.glUniformMatrix3fv(loc["uContentFromEye"]!!, 1, true, contentFromEye, 0)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        }
    }

    /** 調暗約 0.25 秒到 35%，恢復約 0.4 秒；依實際經過時間計算，跟畫面更新率無關。 */
    private fun updateVideoGain(now: Long) {
        val dt = if (lastFrameNanos == 0L) 0f else ((now - lastFrameNanos) * 1e-9f).coerceIn(0f, 0.1f)
        lastFrameNanos = now
        videoGain = if (dimVideo) (videoGain - dt * (1f - DIM_GAIN) / 0.25f).coerceAtLeast(DIM_GAIN)
            else (videoGain + dt * (1f - DIM_GAIN) / 0.4f).coerceAtMost(1f)
    }

    fun release() = releaseSurface()

    private fun releaseSurface() {
        surface?.release(); surface = null
        surfaceTexture?.release(); surfaceTexture = null
    }

    private fun rad(deg: Float) = Math.toRadians(deg.toDouble()).toFloat()

    private fun buildProgram(vs: String, fs: String): Int {
        fun compile(type: Int, src: String): Int {
            val sh = GLES30.glCreateShader(type)
            GLES30.glShaderSource(sh, src)
            GLES30.glCompileShader(sh)
            val ok = IntArray(1)
            GLES30.glGetShaderiv(sh, GLES30.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { "Shader compile failed: " + GLES30.glGetShaderInfoLog(sh) }
            return sh
        }
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, compile(GLES30.GL_VERTEX_SHADER, vs))
        GLES30.glAttachShader(p, compile(GLES30.GL_FRAGMENT_SHADER, fs))
        GLES30.glLinkProgram(p)
        val ok = IntArray(1)
        GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { "Shader link failed: " + GLES30.glGetProgramInfoLog(p) }
        return p
    }

    private fun drawSubtitleToBitmap(text: String, fontSize: Float) {
        val bmp = subtitleBitmap ?: Bitmap.createBitmap(SUB_BMP_W, SUB_BMP_H, Bitmap.Config.ARGB_8888).also {
            subtitleBitmap = it
            subtitleCanvas = Canvas(it)
        }
        val canvas = subtitleCanvas ?: return
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        if (text.isBlank()) return
        val sz = fontSize.coerceIn(SubtitleStyle.MIN_FONT_SIZE, SubtitleStyle.MAX_FONT_SIZE)
        subtitleFillPaint.textSize = sz
        subtitleStrokePaint.textSize = sz
        subtitleStrokePaint.strokeWidth = (sz * 0.13f).coerceAtLeast(4f)
        val maxW = bmp.width - 64
        val strokeLayout = StaticLayout.Builder.obtain(text, 0, text.length, subtitleStrokePaint, maxW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(8)
            .build()
        val fillLayout = StaticLayout.Builder.obtain(text, 0, text.length, subtitleFillPaint, maxW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(8)
            .build()
        val top = ((bmp.height - fillLayout.height) * 0.5f).coerceAtLeast(8f)
        canvas.save()
        canvas.translate(32f, top)
        strokeLayout.draw(canvas)
        fillLayout.draw(canvas)
        canvas.restore()
    }

    private fun uploadSubtitle() {
        val bmp = subtitleBitmap ?: return
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, subtitleTexId)
        if (bmp.width == subtitleTexW && bmp.height == subtitleTexH) {
            GLUtils.texSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, bmp)
        } else {
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
            subtitleTexW = bmp.width
            subtitleTexH = bmp.height
        }
    }

    private companion object {
        const val DIM_GAIN = 0.35f   // 切換影片時調暗到的亮度
        const val SUB_BMP_W = 1024
        const val SUB_BMP_H = 512
    }
}
