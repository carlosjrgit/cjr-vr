package com.example.vr180.vrui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.example.vr180.render.M3
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** 選單項目。數值類用 Stepper：控制器左右鍵調整，視線則看著 − / + 再按鍵。 */
sealed class MenuItem {
    data class Button(
        val label: () -> String,
        val enabled: () -> Boolean = { true },
        val action: () -> Unit,
    ) : MenuItem()
    data class Stepper(
        val label: String,
        val value: () -> String,
        val dec: () -> Unit,
        val inc: () -> Unit,
    ) : MenuItem()

    /**
     * 進度列。控制器左右鍵呼叫 step(±1)；看著列上某個位置按確認就跳到那裡（seekTo 收到 0..1）。
     * fraction 小於 0 代表還不知道長度。
     */
    data class Seek(
        val label: () -> String,
        val fraction: () -> Float,
        val step: (dir: Int) -> Unit,
        val seekTo: (Float) -> Unit,
    ) : MenuItem()

    /** 控制列上的圖示按鈕；焦點落在它上面時，label 顯示在圖示下方。停用時畫成灰色、按了沒反應。 */
    data class IconButton(
        val icon: () -> Icon,
        val label: () -> String,
        val enabled: () -> Boolean = { true },
        val action: () -> Unit,
    ) : MenuItem()

    /** 影片庫的縮圖卡片：上方顯示影片縮圖，下方顯示小型片名；支援凝視與 Dwell click。 */
    data class ThumbCard(
        val title: () -> String,
        val thumbnail: () -> Bitmap?,
        val active: () -> Boolean = { false },
        val action: () -> Unit,
    ) : MenuItem()
}

/** 控制列的圖示，用簡單幾何圖形畫，不需要圖示字型或圖檔。 */
enum class Icon {
    PLAY, PAUSE, REPLAY, REWIND, FORWARD, PREV, NEXT, LIBRARY,
    MODE, MODE_2D, MODE_180, MODE_360, SUBTITLES, RECENTER, SETTINGS, HIDE, EXIT,
}

/**
 * PANEL：整面文字面板（設定、校正）。
 * BAR：像一般播放器的底部控制列，只畫在面板下緣，其餘透明，不擋影片。
 */
enum class PageStyle { PANEL, BAR }

class MenuPage(
    /** 每次重畫時讀取：切換影片後主選單的標題要跟著換。 */
    val title: () -> String,
    val hint: () -> String,
    val rows: List<List<MenuItem>>,
    val onBack: () -> Unit,
    val showStatus: Boolean = false,
    val style: PageStyle = PageStyle.PANEL,
    /** 打開這頁時的焦點（依閱讀順序的格子編號）。 */
    val initialFocus: Int = 0,
)

enum class NavAction { UP, DOWN, LEFT, RIGHT, SELECT, BACK }

/**
 * 世界固定的 VR 選單面板。
 * 所有方法都必須在 GL 執行緒呼叫（由 VrRenderer.frameHook 與 glView.queueEvent 驅動）。
 * 面板畫在 Bitmap 上（Android Canvas，可直接用中文字型），再當成貼圖交給著色器。
 */
class VrMenu {
    private val bmpW = 1200
    private val bmpH = 1000
    val bitmap: Bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bitmap)

    var visible = false
        private set
    var page: MenuPage? = null
        private set

    // 面板在世界中的位置
    val f = floatArrayOf(0f, 0f, -1f)
    val r = floatArrayOf(1f, 0f, 0f)
    val u = floatArrayOf(0f, 1f, 0f)
    val half = floatArrayOf(tan(Math.toRadians(27.0)).toFloat(), 0f).also { it[1] = it[0] * 1000f / 1200f }

    private data class Cell(val item: MenuItem, val rect: RectF, val row: Int, val col: Int)
    private enum class Zone { NONE, DEC, INC }

    private var cells = listOf<Cell>()
    private var focus = 0
    private var gazeCell: Int? = null
    private var gazeZone = Zone.NONE
    private var gazeSeek = -1f          // 視線在進度列上的位置 0..1，不在進度列上是 -1

    // 面板剛放到視線前方時，面板中心可能剛好落在某一格上（例如主選單的「設定…」）。
    // 先忽略那一格，等視線移到別格才開始搶焦點，打開選單就按確認仍然是原本焦點的項目。
    private var gazeArmed = true
    private var gazeStart: Int? = null
    private var gazeStartSet = false
    private var dirty = true

    // 凝視點擊（dwell click）狀態（僅 GL 執行緒修改）；設定值為 @Volatile 供主執行緒初始化／同步
    private val dwell = DwellTracker()
    private var dwellProgress = 0f
    @Volatile var dwellEnabled = true
    @Volatile var dwellMs = 1200L

    /** 播放狀態等外部文字，任一執行緒都可以設定。 */
    @Volatile var status: String = ""

    private fun resetDwell() {
        dwell.reset()
        dwellProgress = 0f
    }

    fun show(p: MenuPage, head: FloatArray) {
        page = p
        layout()
        focus = p.initialFocus
        barReturn = p.initialFocus
        resetDwell()
        if (!visible) placeInFront(head)
        visible = true
        dirty = true
    }

    /** 換頁但保持面板位置。 */
    fun open(p: MenuPage) {
        page = p
        layout()
        focus = p.initialFocus
        barReturn = p.initialFocus
        resetDwell()
        dirty = true
    }

    fun hide() {
        visible = false
        page = null
        resetDwell()
        dirty = true
    }

    /** 暫時收起面板，保留目前頁面與焦點（校正時看清楚測試圖樣）。 */
    fun conceal() {
        visible = false
        resetDwell()
        dirty = true
    }

    /** conceal() 收起的面板。 */
    val concealed get() = !visible && page != null

    /** 重新顯示 conceal() 收起的面板，放回視線前方。 */
    fun reveal(head: FloatArray, pitchDeg: Float?) {
        if (page == null) return
        resetDwell()
        placeInFront(head, pitchDeg)
        visible = true
        dirty = true
    }

    fun invalidate() { dirty = true }

    /**
     * 把面板放到視線前方。pitchDeg 為 null 時跟著目前視線；
     * 給定角度（例如 -36°）時放在水平前方偏下，讓正中央的校正圖樣不被擋住。
     */
    fun placeInFront(head: FloatArray, pitchDeg: Float? = null) {
        gazeArmed = false
        gazeStartSet = false
        val fw = M3.apply(head, 0f, 0f, -1f)
        // 面板保持直立：右方向取水平面上的向量
        var rx = -fw[2]; var rz = fw[0]
        val n = sqrt(rx * rx + rz * rz)
        if (n < 1e-3f) { rx = 1f; rz = 0f } else { rx /= n; rz /= n }
        val rr = floatArrayOf(rx, 0f, rz)
        val ff = if (pitchDeg == null) fw else {
            val p = Math.toRadians(pitchDeg.toDouble())
            val hx = rz; val hz = -rx            // 水平前方 = up × right
            floatArrayOf((hx * cos(p)).toFloat(), sin(p).toFloat(), (hz * cos(p)).toFloat())
        }
        System.arraycopy(normalize(ff), 0, f, 0, 3)
        System.arraycopy(rr, 0, r, 0, 3)
        System.arraycopy(normalize(cross(rr, f)), 0, u, 0, 3)
    }

    /** 每幀呼叫：視線落在哪個項目上。回傳 true 表示面板需要重新上傳。 */
    fun onFrame(head: FloatArray): Boolean {
        if (visible) {
            val g = M3.apply(head, 0f, 0f, -1f)
            val df = dot(g, f)
            var hit: Int? = null
            var zone = Zone.NONE
            var seek = -1f
            if (df > 0.1f) {
                val px = dot(g, r) / df / half[0]
                val py = dot(g, u) / df / half[1]
                if (abs(px) <= 1f && abs(py) <= 1f) {
                    val bx = (px * 0.5f + 0.5f) * bmpW
                    val by = (0.5f - py * 0.5f) * bmpH
                    val idx = cells.indexOfFirst { it.rect.contains(bx, by) }
                    if (idx >= 0) {
                        hit = idx
                        val c = cells[idx]
                        if (c.item is MenuItem.Seek) {
                            // 量化到 1/200，視線微動時不必每幀重畫
                            seek = (((bx - c.rect.left - seekInset) / (c.rect.width() - 2 * seekInset)).coerceIn(0f, 1f) * 200f).toInt() / 200f
                        }
                        if (c.item is MenuItem.Stepper) {
                            zone = when {
                                bx < c.rect.left + c.rect.width() * 0.22f -> Zone.DEC
                                bx > c.rect.right - c.rect.width() * 0.22f -> Zone.INC
                                else -> Zone.NONE
                            }
                        }
                    }
                }
            }
            if (!gazeArmed) {
                if (!gazeStartSet) { gazeStart = hit; gazeStartSet = true }
                if (hit != gazeStart) gazeArmed = true
                else { hit = null; zone = Zone.NONE; seek = -1f }
            }
            // 視線移到「另一個」項目時才搶走焦點，避免蓋掉控制器的選擇
            if (hit != gazeCell) {
                gazeCell = hit
                if (hit != null) { focus = hit; rememberBarIcon() }
                dirty = true
            }
            if (zone != gazeZone) { gazeZone = zone; dirty = true }
            // 頭部微動會在量化邊界來回跳：差超過 1.5 格才更新，濾掉抖動造成的整張重畫
            if ((seek < 0f) != (gazeSeek < 0f) || abs(seek - gazeSeek) >= 1.5f / 200f) {
                gazeSeek = seek; dirty = true
            }
        }
        val curGaze = if (visible && page != null) gazeCell else null
        val item = curGaze?.let { cells.getOrNull(it)?.item }
        val targetKind = when (item) {
            is MenuItem.Button -> if (item.enabled()) DwellTargetKind.BUTTON else DwellTargetKind.NONE
            is MenuItem.IconButton -> if (item.enabled()) DwellTargetKind.BUTTON else DwellTargetKind.NONE
            is MenuItem.ThumbCard -> DwellTargetKind.BUTTON
            is MenuItem.Stepper -> when (gazeZone) {
                Zone.DEC -> DwellTargetKind.STEPPER_DEC
                Zone.INC -> DwellTargetKind.STEPPER_INC
                Zone.NONE -> DwellTargetKind.NONE
            }
            is MenuItem.Seek -> if (gazeSeek >= 0f && item.fraction() >= 0f) DwellTargetKind.SEEK else DwellTargetKind.NONE
            null -> DwellTargetKind.NONE
        }
        val tick = dwell.tick(
            nowMs = SystemClock.uptimeMillis(),
            enabled = dwellEnabled && visible && page != null,
            dwellMs = dwellMs,
            cell = curGaze,
            kind = targetKind,
            seekFraction = if (targetKind == DwellTargetKind.SEEK) gazeSeek else -1f,
        )
        if (tick.progress != dwellProgress) {
            dwellProgress = tick.progress
            dirty = true
        }
        if (tick.triggered && item != null) {
            when (item) {
                is MenuItem.Button -> if (item.enabled()) item.action()
                is MenuItem.IconButton -> if (item.enabled()) item.action()
                is MenuItem.ThumbCard -> item.action()
                is MenuItem.Stepper -> when (targetKind) {
                    DwellTargetKind.STEPPER_DEC -> item.dec()
                    DwellTargetKind.STEPPER_INC -> item.inc()
                    else -> {}
                }
                is MenuItem.Seek -> if (tick.triggerSeekFraction >= 0f) item.seekTo(tick.triggerSeekFraction)
            }
            dirty = true
        }
        // 面板收起時不畫也不上傳貼圖（播放中每秒都會 invalidate）；dirty 留著，下次顯示時再畫
        if (!dirty || !visible) return false
        draw()
        dirty = false
        return true
    }

    /** 控制器（或 Cardboard 按鈕）輸入。回傳是否已處理。 */
    fun handle(a: NavAction): Boolean {
        val p = page ?: return false
        if (!visible) return false
        if (cells.isEmpty()) return false
        val cur = cells[focus.coerceIn(cells.indices)]
        when (a) {
            // 上下鍵依閱讀順序走到上一格／下一格：同一列有兩個數值項目時（例如 k1、k2），
            // 左右鍵已經拿去調數值，只有這樣右邊那格才走得到
            NavAction.UP, NavAction.DOWN -> {
                val hasThumbGrid = cells.any { it.item is MenuItem.ThumbCard }
                focus = when {
                    p.style == PageStyle.BAR -> barVertical(cur, a == NavAction.UP)
                    hasThumbGrid -> gridVertical(cur, a == NavAction.UP)
                    else -> (focus + if (a == NavAction.UP) -1 else 1).coerceIn(cells.indices)
                }
                gazeZone = Zone.NONE
            }
            NavAction.LEFT, NavAction.RIGHT -> {
                val item = cur.item
                if (item is MenuItem.Stepper) {
                    if (a == NavAction.LEFT) item.dec() else item.inc()
                } else if (item is MenuItem.Seek) {
                    item.step(if (a == NavAction.LEFT) -1 else 1)
                } else {
                    val next = cells.withIndex().filter { it.value.row == cur.row }
                        .firstOrNull { it.value.col == cur.col + if (a == NavAction.LEFT) -1 else 1 }
                    if (next != null) focus = next.index
                }
            }
            NavAction.SELECT -> when (val item = cur.item) {
                is MenuItem.Button -> if (item.enabled()) item.action()
                is MenuItem.IconButton -> if (item.enabled()) item.action()
                is MenuItem.ThumbCard -> item.action()
                // 視線的 − / + 區只對「視線所在的那一格」有效，避免視線在 A、焦點在 B 時調到 B
                is MenuItem.Stepper -> when (if (gazeCell == focus) gazeZone else Zone.NONE) {
                    Zone.DEC -> item.dec()
                    Zone.INC -> item.inc()
                    Zone.NONE -> {}
                }
                // 只有視線正落在進度列上才跳，焦點在進度列但視線在別處時不動
                is MenuItem.Seek -> if (gazeCell == focus && gazeSeek >= 0f) item.seekTo(gazeSeek)
            }
            NavAction.BACK -> p.onBack()
        }
        rememberBarIcon()
        dirty = true
        return true
    }

    /** 控制列上最後一個有焦點的圖示（不論是控制器還是視線移過去的）；打開頁面時是播放鍵。 */
    private var barReturn = -1

    private fun rememberBarIcon() {
        val c = cells.getOrNull(focus) ?: return
        if (page?.style == PageStyle.BAR && c.item is MenuItem.IconButton) barReturn = focus
    }

    /** 控制列的上下鍵：在進度列與兩排圖示列之間移動；從進度列往下時回到最後聚焦的圖示。 */
    private fun barVertical(cur: Cell, up: Boolean): Int {
        val target = cur.row + if (up) -1 else 1
        val row = cells.withIndex().filter { it.value.row == target }
        if (row.isEmpty()) return focus
        if (cur.row == 0 && row.any { it.index == barReturn }) return barReturn
        return row.minBy { abs(it.value.rect.centerX() - cur.rect.centerX()) }.index
    }

    private fun gridVertical(cur: Cell, up: Boolean): Int {
        val target = cur.row + if (up) -1 else 1
        val row = cells.withIndex().filter { it.value.row == target }
        if (row.isEmpty()) return focus
        return row.minBy { abs(it.value.rect.centerX() - cur.rect.centerX()) }.index
    }

    /** 視線是否正落在某個項目上（Cardboard 按鈕據此決定要「選取」還是「關閉選單」）。 */
    fun isGazingAtItem() = visible && gazeCell != null

    /** 目前焦點是否在進度列上（按住左右時要節流）。 */
    fun focusedIsSeek(): Boolean =
        visible && cells.isNotEmpty() && cells[focus.coerceIn(cells.indices)].item is MenuItem.Seek

    /** 目前焦點是否在數值項目上（按住左右時才加速）。 */
    fun focusedIsStepper(): Boolean =
        visible && cells.isNotEmpty() && cells[focus.coerceIn(cells.indices)].item is MenuItem.Stepper

    // ---------------- 版面與繪製 ----------------

    private val pad = 36f
    private val titleH = 84f
    private val hintH = 190f
    private val rowH = 82f
    private val thumbRowH = 266f
    private val gap = 10f
    private val thumbGap = 14f
    private val seekInset = 24f   // 進度列左右內縮，視線換算與繪製共用

    // 控制列：面板下緣的一塊控制區（進度列 + 兩排大圖示，易於凝視與 Dwell click）
    private val barRect = RectF(100f, 470f, 1100f, 990f)
    private val barPad = 24f
    private val barGap = 10f
    private val barSeekTop = barRect.top + 146f
    private val barSeekH = 66f
    private val barRow1Top = barRect.top + 224f
    private val barRow2Top = barRect.top + 322f
    private val barIconH = 88f

    private fun layout() {
        val p = page ?: return
        if (p.style == PageStyle.BAR) { layoutBar(p); return }
        val list = ArrayList<Cell>()
        val hasThumbs = p.rows.any { row -> row.any { it is MenuItem.ThumbCard } }
        var y = pad + titleH + if (hasThumbs) 96f else hintH
        p.rows.forEachIndexed { ri, row ->
            val isThumbRow = row.any { it is MenuItem.ThumbCard }
            val cellGap = if (isThumbRow) thumbGap else gap
            val h = if (isThumbRow) thumbRowH else rowH
            val cols = if (isThumbRow) maxOf(row.size, 3) else row.size
            val w = (bmpW - 2 * pad - cellGap * (cols - 1)) / cols
            row.forEachIndexed { ci, item ->
                val x = pad + ci * (w + cellGap)
                list += Cell(item, RectF(x, y, x + w, y + h - cellGap), ri, ci)
            }
            y += h
        }
        cells = list
    }

    /** 控制列：第 0 列進度列，第 1 列播放與影片庫圖示，第 2 列模式／字幕／系統圖示。 */
    private fun layoutBar(p: MenuPage) {
        val list = ArrayList<Cell>()
        val left = barRect.left + barPad
        val inner = barRect.width() - 2 * barPad
        p.rows.forEachIndexed { ri, row ->
            val top = when (ri) {
                0 -> barSeekTop
                1 -> barRow1Top
                else -> barRow2Top + (ri - 2) * (barIconH + barGap)
            }
            val h = if (ri == 0) barSeekH else barIconH
            val w = (inner - barGap * (row.size - 1)) / row.size
            row.forEachIndexed { ci, item ->
                val x = left + ci * (w + barGap)
                list += Cell(item, RectF(x, top, x + w, top + h), ri, ci)
            }
        }
        cells = list
    }

    // CJR VR Design Tokens: Dark #2E2D2D, Surface #363535, Elevated #3D3C3C, Active #454444, Accent #FFAC2B
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(242, 46, 45, 45) }
    private val panelBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 2f; color = Color.rgb(78, 77, 77)
    }
    private val cellBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(54, 53, 53) }
    private val cellBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1.5f; color = Color.rgb(78, 77, 77)
    }
    private val focusBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(69, 68, 68) }
    private val focusBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 3f; color = Color.rgb(255, 172, 43)
    }
    private val zoneBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 172, 43) }
    private val trackBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(78, 77, 77) }
    private val trackFg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 172, 43) }
    private val seekTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(240, 240, 240); textSize = 30f; textAlign = Paint.Align.CENTER
    }
    private val zoneHintBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(72, 255, 172, 43) }
    private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(240, 240, 240); textSize = 52f; typeface = Typeface.DEFAULT_BOLD
    }
    private val hintPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(189, 189, 189); textSize = 30f
    }
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(240, 240, 240); textSize = 38f; textAlign = Paint.Align.CENTER
    }
    private val disabledTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(102, 102, 102); textSize = 38f; textAlign = Paint.Align.CENTER
    }
    private val barTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(240, 240, 240); textSize = 34f; typeface = Typeface.DEFAULT_BOLD
    }
    private val barStatusPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(189, 189, 189); textSize = 26f
    }
    private val barLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 172, 43); textSize = 30f; textAlign = Paint.Align.CENTER
    }
    private val iconBadgeTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(240, 240, 240); textSize = 26f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER
    }
    private val thumbPlaceholderBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(46, 45, 45) }
    private val thumbActiveBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 4f; color = Color.rgb(255, 172, 43)
    }
    private val thumbTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(240, 240, 240); textSize = 20f
    }
    private val thumbBadgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 172, 43) }
    private val thumbBitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val clipPath = Path()
    private val dwellRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 6f; strokeCap = Paint.Cap.ROUND; color = Color.rgb(255, 172, 43)
    }
    private val dwellRingDarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 6f; strokeCap = Paint.Cap.ROUND; color = Color.rgb(26, 25, 25)
    }
    private val accentTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(26, 25, 25); textSize = 38f; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD
    }
    private val iconFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val iconStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
    }
    private val iconOn = Color.rgb(240, 240, 240)
    private val iconAccent = Color.rgb(255, 172, 43)
    private val iconOnAccent = Color.rgb(26, 25, 25)
    private val iconOff = Color.rgb(102, 102, 102)
    private val path = Path()

    private fun draw() {
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        val p = page ?: return
        if (p.style == PageStyle.BAR) { drawBar(p); return }
        val panelRect = RectF(1f, 1f, bmpW - 1f, bmpH - 1f)
        canvas.drawRoundRect(panelRect, 10f, 10f, bg)
        canvas.drawRoundRect(panelRect, 10f, 10f, panelBorder)
        canvas.drawText(p.title(), pad, pad + 52f, titlePaint)

        // 狀態（含錯誤訊息）放在說明前面：超過 5 行時被截掉的是說明，不是錯誤訊息
        val hasThumbs = p.rows.any { row -> row.any { it is MenuItem.ThumbCard } }
        val hint = listOf(if (p.showStatus) status else "", p.hint())
            .filter { it.isNotBlank() }.joinToString("\n")
        val sl = StaticLayout.Builder.obtain(hint, 0, hint.length, hintPaint, (bmpW - 2 * pad).toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setMaxLines(if (hasThumbs) 2 else 5)
            .setEllipsize(android.text.TextUtils.TruncateAt.END).build()
        canvas.save()
        canvas.translate(pad, pad + titleH)
        sl.draw(canvas)
        canvas.restore()

        cells.forEachIndexed { i, c ->
            val focused = i == focus
            val enabled = when (val item = c.item) {
                is MenuItem.Button -> item.enabled()
                is MenuItem.IconButton -> item.enabled()
                else -> true
            }
            val isFocusedEnabled = focused && enabled
            canvas.drawRoundRect(c.rect, 8f, 8f, if (isFocusedEnabled) focusBg else cellBg)
            canvas.drawRoundRect(c.rect, 8f, 8f, if (isFocusedEnabled) focusBorder else cellBorder)
            val baseline = c.rect.centerY() + 13f
            when (val item = c.item) {
                is MenuItem.Button -> {
                    val tp = if (enabled) textPaint else disabledTextPaint
                    val label = TextUtils.ellipsize(item.label(), tp, c.rect.width() - 36f, TextUtils.TruncateAt.END).toString()
                    canvas.drawText(label, c.rect.centerX(), baseline, tp)
                    if (focused && enabled && gazeCell == i && dwellProgress > 0f) drawDwellRing(c.rect, 0.32f)
                }
                is MenuItem.Stepper -> {
                    val zw = c.rect.width() * 0.22f
                    val left = RectF(c.rect.left, c.rect.top, c.rect.left + zw, c.rect.bottom)
                    val right = RectF(c.rect.right - zw, c.rect.top, c.rect.right, c.rect.bottom)
                    val gazingThis = focused && gazeCell == i
                    if (gazingThis) {
                        // 視線在中間時按鍵不會有作用：把兩側淡淡標出來，提示要看著 − 或 + 才能調整
                        canvas.drawRoundRect(left, 8f, 8f, if (gazeZone == Zone.DEC) zoneBg else zoneHintBg)
                        canvas.drawRoundRect(right, 8f, 8f, if (gazeZone == Zone.INC) zoneBg else zoneHintBg)
                    }
                    canvas.drawText("−", left.centerX(), baseline, if (gazingThis && gazeZone == Zone.DEC) accentTextPaint else textPaint)
                    canvas.drawText("+", right.centerX(), baseline, if (gazingThis && gazeZone == Zone.INC) accentTextPaint else textPaint)
                    canvas.drawText("${item.label}  ${item.value()}", c.rect.centerX(), baseline, textPaint)
                    if (gazingThis && dwellProgress > 0f) {
                        when (gazeZone) {
                            Zone.DEC -> drawDwellRing(left, 0.36f, dwellRingDarkPaint)
                            Zone.INC -> drawDwellRing(right, 0.36f, dwellRingDarkPaint)
                            Zone.NONE -> {}
                        }
                    }
                }
                is MenuItem.Seek -> drawSeek(item, c.rect, i)
                is MenuItem.IconButton -> {
                    drawIconCell(item, c.rect, focused)
                    if (focused && enabled && gazeCell == i && dwellProgress > 0f) drawDwellRing(c.rect, 0.42f)
                }
                is MenuItem.ThumbCard -> drawThumbCard(item, c.rect, focused, gazeCell == i)
            }
        }
    }

    private fun drawThumbCard(item: MenuItem.ThumbCard, rect: RectF, focused: Boolean, gazing: Boolean) {
        val inset = 10f
        val thumbH = rect.height() - 60f
        val thumbRect = RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.top + inset + thumbH)

        // 幾何裁切縮圖區域（小圓角 6px）
        clipPath.reset()
        clipPath.addRoundRect(thumbRect, 6f, 6f, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clipPath)
        val bmp = item.thumbnail()
        if (bmp != null && !bmp.isRecycled && bmp.width > 0 && bmp.height > 0) {
            // 置中裁切（center-crop），保持畫面比例不拉扯
            val dstAspect = thumbRect.width() / thumbRect.height()
            val srcAspect = bmp.width.toFloat() / bmp.height.toFloat()
            val src = if (srcAspect > dstAspect) {
                val w = (bmp.height * dstAspect).toInt().coerceIn(1, bmp.width)
                val x = (bmp.width - w) / 2
                Rect(x, 0, x + w, bmp.height)
            } else {
                val h = (bmp.width / dstAspect).toInt().coerceIn(1, bmp.height)
                val y = (bmp.height - h) / 2
                Rect(0, y, bmp.width, y + h)
            }
            canvas.drawBitmap(bmp, src, thumbRect, thumbBitmapPaint)
        } else {
            canvas.drawRect(thumbRect, thumbPlaceholderBg)
            drawIcon(Icon.PLAY, thumbRect.centerX(), thumbRect.centerY(), 24f, iconOff)
        }
        canvas.restore()

        if (item.active()) {
            canvas.drawRoundRect(rect, 8f, 8f, thumbActiveBorder)
            val badge = RectF(thumbRect.left + 8f, thumbRect.top + 8f, thumbRect.left + 44f, thumbRect.top + 40f)
            canvas.drawRoundRect(badge, 4f, 4f, thumbBadgeBg)
            drawIcon(Icon.PLAY, badge.centerX(), badge.centerY(), 9f, iconOnAccent)
        }

        // 縮圖下方的小型片名（最多 2 行、置中、過長自動省略）
        val title = item.title()
        val textW = (rect.width() - 20f).toInt().coerceAtLeast(1)
        val titleLayout = StaticLayout.Builder.obtain(title, 0, title.length, thumbTitlePaint, textW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(2)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        val textAreaTop = thumbRect.bottom + 4f
        val textAreaH = rect.bottom - textAreaTop - 4f
        val textY = textAreaTop + ((textAreaH - titleLayout.height) * 0.5f).coerceAtLeast(0f)
        canvas.save()
        canvas.translate(rect.left + 10f, textY)
        titleLayout.draw(canvas)
        canvas.restore()

        if (focused && gazing && dwellProgress > 0f) {
            drawDwellRing(thumbRect, 0.28f)
        }
    }

    private fun drawSeek(item: MenuItem.Seek, rect: RectF, i: Int) {
        canvas.drawText(item.label(), rect.centerX(), rect.top + 34f, seekTextPaint)
        val bar = RectF(rect.left + seekInset, rect.bottom - 22f, rect.right - seekInset, rect.bottom - 12f)
        canvas.drawRoundRect(bar, 3f, 3f, trackBg)
        val frac = item.fraction()
        if (frac >= 0f) {
            val done = RectF(bar.left, bar.top, bar.left + bar.width() * frac.coerceIn(0f, 1f), bar.bottom)
            canvas.drawRoundRect(done, 3f, 3f, trackFg)
        }
        if (gazeCell == i && gazeSeek >= 0f) {
            val x = bar.left + bar.width() * gazeSeek
            canvas.drawRect(x - 3f, rect.top + 6f, x + 3f, rect.bottom - 6f, zoneBg)
            if (dwellProgress > 0f && frac >= 0f) {
                val r = 22f
                val cy = rect.centerY()
                canvas.drawArc(RectF(x - r, cy - r, x + r, cy + r), -90f, dwellProgress * 360f, false, dwellRingPaint)
            }
        }
    }

    private fun drawBar(p: MenuPage) {
        canvas.drawRoundRect(barRect, 10f, 10f, bg)
        canvas.drawRoundRect(barRect, 10f, 10f, panelBorder)
        val textW = barRect.width() - 2 * barPad
        val title = TextUtils.ellipsize(p.title(), barTitlePaint, textW, TextUtils.TruncateAt.END).toString()
        canvas.drawText(title, barRect.left + barPad, barRect.top + barPad + 34f, barTitlePaint)

        // 狀態（錯誤訊息排最前面）最多兩行，超過截掉
        val st = if (p.showStatus) status else ""
        if (st.isNotBlank()) {
            val sl = StaticLayout.Builder.obtain(st, 0, st.length, barStatusPaint, textW.toInt())
                .setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).build()
            canvas.save()
            canvas.translate(barRect.left + barPad, barRect.top + barPad + 46f)
            sl.draw(canvas)
            canvas.restore()
        }

        cells.forEachIndexed { i, c ->
            val focused = i == focus
            when (val item = c.item) {
                is MenuItem.Seek -> {
                    canvas.drawRoundRect(c.rect, 8f, 8f, if (focused) focusBg else cellBg)
                    canvas.drawRoundRect(c.rect, 8f, 8f, if (focused) focusBorder else cellBorder)
                    drawSeek(item, c.rect, i)
                }
                is MenuItem.IconButton -> {
                    val activeFocus = focused && item.enabled()
                    canvas.drawRoundRect(c.rect, 8f, 8f, if (activeFocus) focusBg else cellBg)
                    canvas.drawRoundRect(c.rect, 8f, 8f, if (activeFocus) focusBorder else cellBorder)
                    drawIconCell(item, c.rect, activeFocus)
                    if (activeFocus && gazeCell == i && dwellProgress > 0f) drawDwellRing(c.rect, 0.42f)
                }
                is MenuItem.Button -> {
                    val enabled = item.enabled()
                    val activeFocus = focused && enabled
                    val tp = if (enabled) textPaint else disabledTextPaint
                    canvas.drawRoundRect(c.rect, 8f, 8f, if (activeFocus) focusBg else cellBg)
                    canvas.drawRoundRect(c.rect, 8f, 8f, if (activeFocus) focusBorder else cellBorder)
                    val label = TextUtils.ellipsize(item.label(), tp, c.rect.width() - 32f, TextUtils.TruncateAt.END).toString()
                    canvas.drawText(label, c.rect.centerX(), c.rect.centerY() + 13f, tp)
                    if (activeFocus && gazeCell == i && dwellProgress > 0f) drawDwellRing(c.rect, 0.32f)
                }
                is MenuItem.Stepper -> {}
                is MenuItem.ThumbCard -> {}
            }
        }

        // 焦點所在圖示的名稱：鏡片下圖示會糊，有字比較不會按錯
        val fc = cells.getOrNull(focus)
        val fi = fc?.item
        if (fc != null && fi is MenuItem.IconButton) {
            val label = TextUtils.ellipsize(fi.label(), barLabelPaint, textW, TextUtils.TruncateAt.END).toString()
            val half = barLabelPaint.measureText(label) / 2f
            val x = fc.rect.centerX().coerceIn(barRect.left + barPad + half, barRect.right - barPad - half)
            val labelY = (if (p.rows.size > 2) barRow2Top else barRow1Top) + barIconH + 46f
            canvas.drawText(label, x, labelY, barLabelPaint)
        }
    }

    private fun drawDwellRing(rect: RectF, radiusRatio: Float, paint: Paint = dwellRingPaint) {
        val r = minOf(rect.width(), rect.height()) * radiusRatio
        val cx = rect.centerX()
        val cy = rect.centerY()
        canvas.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), -90f, dwellProgress * 360f, false, paint)
    }

    private fun drawIconCell(item: MenuItem.IconButton, rect: RectF, focused: Boolean = false) {
        val color = when {
            !item.enabled() -> iconOff
            focused -> iconAccent
            else -> iconOn
        }
        drawIcon(item.icon(), rect.centerX(), rect.centerY(), 26f, color)
    }

    /** s：圖示半徑（像素）。 */
    private fun drawIcon(icon: Icon, cx: Float, cy: Float, s: Float, color: Int) {
        iconFill.color = color
        iconStroke.color = color
        iconStroke.strokeWidth = s * 0.22f
        iconStroke.strokeCap = Paint.Cap.ROUND
        fun tri(tipX: Float, baseX: Float, h: Float = s * 0.8f) {
            path.reset()
            path.moveTo(baseX, cy - h); path.lineTo(baseX, cy + h); path.lineTo(tipX, cy); path.close()
            canvas.drawPath(path, iconFill)
        }
        when (icon) {
            Icon.PLAY -> tri(cx + s * 0.9f, cx - s * 0.6f, s)
            Icon.PAUSE -> {
                canvas.drawRect(cx - s * 0.75f, cy - s * 0.85f, cx - s * 0.2f, cy + s * 0.85f, iconFill)
                canvas.drawRect(cx + s * 0.2f, cy - s * 0.85f, cx + s * 0.75f, cy + s * 0.85f, iconFill)
            }
            Icon.REWIND -> { tri(cx - s, cx); tri(cx, cx + s) }
            Icon.FORWARD -> { tri(cx + s, cx); tri(cx, cx - s) }
            Icon.PREV -> {
                canvas.drawRect(cx - s * 0.9f, cy - s * 0.8f, cx - s * 0.62f, cy + s * 0.8f, iconFill)
                tri(cx - s * 0.62f, cx + s * 0.8f)
            }
            Icon.NEXT -> {
                canvas.drawRect(cx + s * 0.62f, cy - s * 0.8f, cx + s * 0.9f, cy + s * 0.8f, iconFill)
                tri(cx + s * 0.62f, cx - s * 0.8f)
            }
            Icon.REPLAY -> {
                val r = s * 0.7f
                canvas.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), -60f, 300f, false, iconStroke)
                // 箭頭在弧線起點（右上方）
                val a = Math.toRadians(-60.0)
                val ax = cx + r * cos(a).toFloat()
                val ay = cy + r * sin(a).toFloat()
                path.reset()
                path.moveTo(ax - s * 0.45f, ay - s * 0.2f); path.lineTo(ax + s * 0.2f, ay - s * 0.45f)
                path.lineTo(ax + s * 0.1f, ay + s * 0.3f); path.close()
                canvas.drawPath(path, iconFill)
            }
            Icon.RECENTER -> {
                canvas.drawCircle(cx, cy, s * 0.6f, iconStroke)
                canvas.drawCircle(cx, cy, s * 0.16f, iconFill)
                for ((dx, dy) in listOf(1f to 0f, -1f to 0f, 0f to 1f, 0f to -1f)) {
                    canvas.drawLine(cx + dx * s * 0.6f, cy + dy * s * 0.6f, cx + dx * s, cy + dy * s, iconStroke)
                }
            }
            Icon.LIBRARY -> {
                val left = cx - s * 0.85f
                val right = cx + s * 0.85f
                val dotR = s * 0.14f
                for (dy in listOf(-s * 0.52f, 0f, s * 0.52f)) {
                    canvas.drawCircle(left + dotR, cy + dy, dotR, iconFill)
                    canvas.drawLine(left + s * 0.48f, cy + dy, right, cy + dy, iconStroke)
                }
            }
            Icon.MODE_2D, Icon.MODE_180, Icon.MODE_360 -> {
                val badge = when (icon) {
                    Icon.MODE_2D -> "2D"
                    Icon.MODE_180 -> "180"
                    else -> "360"
                }
                val rw = s * 1.18f
                val rh = s * 0.78f
                canvas.drawRoundRect(RectF(cx - rw, cy - rh, cx + rw, cy + rh), s * 0.22f, s * 0.22f, iconStroke)
                iconBadgeTextPaint.color = color
                iconBadgeTextPaint.textSize = if (badge.length <= 2) s * 0.96f else s * 0.86f
                val fm = iconBadgeTextPaint.fontMetrics
                val baseline = cy - (fm.ascent + fm.descent) * 0.5f
                canvas.drawText(badge, cx, baseline, iconBadgeTextPaint)
            }
            Icon.MODE -> {
                val rw = s * 0.88f
                val rh = s * 0.62f
                canvas.drawRoundRect(RectF(cx - rw, cy - rh, cx + rw, cy + rh), s * 0.16f, s * 0.16f, iconStroke)
                iconStroke.strokeWidth = s * 0.14f
                canvas.drawLine(cx - rw * 0.55f, cy - rh * 0.25f, cx + rw * 0.55f, cy - rh * 0.25f, iconStroke)
                canvas.drawLine(cx - rw * 0.55f, cy + rh * 0.25f, cx + rw * 0.35f, cy + rh * 0.25f, iconStroke)
            }
            Icon.SUBTITLES -> {
                val rw = s * 0.88f
                val rh = s * 0.62f
                canvas.drawRoundRect(RectF(cx - rw, cy - rh, cx + rw, cy + rh), s * 0.16f, s * 0.16f, iconStroke)
                iconStroke.strokeWidth = s * 0.16f
                // 字幕線在方框下半部，與 MODE 圖示區分
                canvas.drawLine(cx - rw * 0.58f, cy + rh * 0.12f, cx + rw * 0.58f, cy + rh * 0.12f, iconStroke)
                canvas.drawLine(cx - rw * 0.42f, cy + rh * 0.46f, cx + rw * 0.42f, cy + rh * 0.46f, iconStroke)
            }
            Icon.SETTINGS -> {
                canvas.drawCircle(cx, cy, s * 0.5f, iconStroke)
                iconStroke.strokeWidth = s * 0.28f
                iconStroke.strokeCap = Paint.Cap.BUTT
                for (k in 0 until 8) {
                    val a = Math.toRadians(k * 45.0)
                    val dx = cos(a).toFloat()
                    val dy = sin(a).toFloat()
                    canvas.drawLine(cx + dx * s * 0.6f, cy + dy * s * 0.6f, cx + dx * s * 0.95f, cy + dy * s * 0.95f, iconStroke)
                }
            }
            Icon.HIDE -> {
                val w = s * 0.85f
                val h = s * 0.52f
                canvas.drawOval(RectF(cx - w, cy - h, cx + w, cy + h), iconStroke)
                canvas.drawCircle(cx, cy, s * 0.22f, iconFill)
                canvas.drawLine(cx - s * 0.8f, cy - s * 0.72f, cx + s * 0.8f, cy + s * 0.72f, iconStroke)
            }
            Icon.EXIT -> {
                val d = s * 0.7f
                canvas.drawLine(cx - d, cy - d, cx + d, cy + d, iconStroke)
                canvas.drawLine(cx - d, cy + d, cx + d, cy - d, iconStroke)
            }
        }
    }

    private fun dot(a: FloatArray, b: FloatArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
    private fun cross(a: FloatArray, b: FloatArray) = floatArrayOf(
        a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
    private fun normalize(a: FloatArray): FloatArray {
        val n = sqrt(dot(a, a)).coerceAtLeast(1e-6f)
        return floatArrayOf(a[0] / n, a[1] / n, a[2] / n)
    }
}
