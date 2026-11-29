package com.example.vr180.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.vr180.R
import com.example.vr180.Screen
import com.example.vr180.data.ProfileStore
import com.example.vr180.model.LensProfile
import com.example.vr180.model.displayName
import com.example.vr180.ui.theme.CjrColors
import com.example.vr180.ui.theme.CjrGhostButton
import com.example.vr180.ui.theme.CjrRadius
import com.example.vr180.ui.theme.CjrSecondaryButton
import com.example.vr180.ui.theme.CjrSpacing
import com.example.vr180.ui.theme.CjrSurfaceCard
import com.example.vr180.ui.theme.PhosphorIcons

/** 設定：都是選用的，不做也能直接看片。 */
@Composable
fun SettingsScreen(store: ProfileStore, navigate: (Screen) -> Unit) {
    val context = LocalContext.current
    val device = remember { store.loadDevice() }
    var lens by remember { mutableStateOf(store.loadLenses().active) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(CjrSpacing.Lg),
        verticalArrangement = Arrangement.spacedBy(CjrSpacing.Md),
    ) {
        Text(
            text = stringResource(R.string.ui_home_setup_title),
            style = MaterialTheme.typography.bodySmall,
            color = CjrColors.TextSecondary,
        )

        SetupCard(
            icon = PhosphorIcons.Ruler,
            title = stringResource(R.string.ui_home_calib_title),
            detail = if (device.pxPerMm > 0f) stringResource(R.string.ui_home_calib_done, device.pxPerMm)
            else stringResource(R.string.ui_home_calib_none),
            configured = device.pxPerMm > 0f,
        ) { navigate(Screen.SCREEN_CALIB) }

        // 漂移的預設值是 0；實際量測幾乎不可能剛好是 0.0，所以 0 就代表還沒檢測過
        val drift = if (device.yawDriftDegPerSec == 0f) stringResource(R.string.ui_home_drift_none)
        else stringResource(R.string.ui_home_drift, device.yawDriftDegPerSec * 60f)
        SetupCard(
            icon = PhosphorIcons.Compass,
            title = stringResource(R.string.ui_home_gyro_title),
            detail = stringResource(R.string.ui_home_gyro_detail, drift, device.predictionMs),
            configured = device.yawDriftDegPerSec != 0f,
        ) { navigate(Screen.GYRO) }

        val usingDefault = lens.id == LensProfile.CARDBOARD_DEFAULT_ID
        SetupCard(
            icon = PhosphorIcons.Goggles,
            title = stringResource(R.string.ui_home_lens_title),
            detail = if (usingDefault) stringResource(R.string.ui_home_lens_default)
            else stringResource(R.string.ui_home_lens_in_use, lens.displayName(context)),
            configured = !usingDefault,
            buttonText = stringResource(R.string.ui_home_lens_choose),
            secondaryText = if (usingDefault) null else stringResource(R.string.ui_home_lens_use_default),
            onSecondary = {
                store.activate(LensProfile.CARDBOARD_DEFAULT_ID)
                lens = store.loadLenses().active
            },
        ) { navigate(Screen.LENSES) }

        SetupCard(
            icon = PhosphorIcons.GameController,
            title = stringResource(R.string.ui_home_keytest_title),
            detail = stringResource(R.string.ui_home_keytest_detail),
            configured = false,
        ) { navigate(Screen.KEY_TEST) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupCard(
    icon: ImageVector,
    title: String,
    detail: String,
    configured: Boolean,
    buttonText: String? = null,              // null = 「開啟」
    secondaryText: String? = null,
    onSecondary: () -> Unit = {},
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(CjrRadius.Default)
    CjrSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(CjrSpacing.Md)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(CjrSpacing.Md),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(shape)
                        .background(CjrColors.Surface)
                        .border(1.dp, if (configured) CjrColors.Accent else CjrColors.BorderSubtle, shape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (configured) CjrColors.Accent else CjrColors.TextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(CjrSpacing.Xs),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = CjrColors.TextPrimary,
                    )
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = CjrColors.TextSecondary,
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(CjrSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(CjrSpacing.Sm),
            ) {
                CjrSecondaryButton(
                    text = buttonText ?: stringResource(R.string.ui_open),
                    onClick = onClick,
                )
                secondaryText?.let {
                    CjrGhostButton(
                        text = it,
                        contentColor = CjrColors.Accent,
                        onClick = onSecondary,
                    )
                }
            }
        }
    }
}
