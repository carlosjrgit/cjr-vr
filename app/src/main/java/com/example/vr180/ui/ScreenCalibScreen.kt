package com.example.vr180.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.vr180.R
import com.example.vr180.data.ProfileStore
import com.example.vr180.ui.theme.CjrColors
import com.example.vr180.ui.theme.CjrFonts
import com.example.vr180.ui.theme.CjrPrimaryButton
import com.example.vr180.ui.theme.CjrRadius
import com.example.vr180.ui.theme.CjrSecondaryButton
import com.example.vr180.ui.theme.CjrSpacing
import com.example.vr180.ui.theme.PhosphorIcons

/** 信用卡／悠遊卡等 ID-1 卡片的國際標準尺寸（ISO/IEC 7810）。 */
private const val CARD_W_MM = 53.98f   // 直放：短邊在左右
private const val CARD_H_MM = 85.60f

/**
 * 螢幕實際尺寸校正。手機回報的 DPI 常常不準，而眼距、鏡片位置都以毫米換算成像素，
 * 所以用一張實體卡片貼在螢幕上比對，直接量出「每毫米幾個像素」。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScreenCalibScreen(store: ProfileStore) {
    val dm = LocalContext.current.resources.displayMetrics
    val systemPxPerMm = (dm.xdpi + dm.ydpi) / 2f / 25.4f
    val device = remember { store.loadDevice() }
    var scale by remember {
        mutableFloatStateOf(if (device.pxPerMm > 0f) device.pxPerMm / systemPxPerMm else 1f)
    }
    var saved by remember { mutableStateOf(false) }
    val pxPerMm = systemPxPerMm * scale
    val frameShape = RoundedCornerShape(CjrRadius.Default)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val compactHeight = maxHeight < 520.dp
        val scrollMod = if (compactHeight) Modifier.verticalScroll(rememberScrollState()) else Modifier

        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(scrollMod)
                .padding(CjrSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(CjrSpacing.Md),
        ) {
            Text(
                text = stringResource(R.string.ui_calib_hint),
                style = MaterialTheme.typography.bodySmall,
                color = CjrColors.TextSecondary,
            )

            Box(
                modifier = (if (compactHeight) Modifier.height(260.dp) else Modifier.weight(1f))
                    .fillMaxWidth()
                    .clip(frameShape)
                    .background(CjrColors.Surface)
                    .border(1.dp, CjrColors.BorderSubtle, frameShape),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = CARD_W_MM * pxPerMm
                    val h = CARD_H_MM * pxPerMm
                    val tl = Offset((size.width - w) / 2f, (size.height - h) / 2f)
                    drawRoundRect(
                        color = CjrColors.Accent,
                        topLeft = tl,
                        size = Size(w, h),
                        cornerRadius = CornerRadius(3.18f * pxPerMm),
                        style = Stroke(2f),
                    )
                    // 十字中線方便對準
                    drawLine(
                        color = CjrColors.Accent.copy(alpha = 0.4f),
                        start = Offset(size.width / 2, tl.y),
                        end = Offset(size.width / 2, tl.y + h),
                    )
                    drawLine(
                        color = CjrColors.Accent.copy(alpha = 0.4f),
                        start = Offset(tl.x, size.height / 2),
                        end = Offset(tl.x + w, size.height / 2),
                    )
                }
            }

            Text(
                text = stringResource(R.string.ui_calib_value, pxPerMm, systemPxPerMm),
                style = CjrFonts.MonoSmall,
                color = CjrColors.TextSecondary,
            )

            Slider(
                value = scale,
                onValueChange = { scale = it; saved = false },
                valueRange = 0.85f..1.15f,
                colors = SliderDefaults.colors(
                    thumbColor = CjrColors.Accent,
                    activeTrackColor = CjrColors.Accent,
                    inactiveTrackColor = CjrColors.SurfaceActive,
                ),
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(CjrSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(CjrSpacing.Sm),
            ) {
                CjrSecondaryButton(
                    text = stringResource(R.string.ui_calib_smaller),
                    icon = PhosphorIcons.Minus,
                    onClick = { scale = (scale - 0.001f).coerceIn(0.85f, 1.15f); saved = false },
                )
                CjrSecondaryButton(
                    text = stringResource(R.string.ui_calib_larger),
                    icon = PhosphorIcons.Plus,
                    onClick = { scale = (scale + 0.001f).coerceIn(0.85f, 1.15f); saved = false },
                )
                CjrPrimaryButton(
                    text = stringResource(if (saved) R.string.ui_saved else R.string.ui_save),
                    icon = if (saved) PhosphorIcons.CheckCircle else null,
                    onClick = {
                        store.saveDevice(store.loadDevice().copy(pxPerMm = pxPerMm))
                        saved = true
                    },
                )
            }
        }
    }
}
