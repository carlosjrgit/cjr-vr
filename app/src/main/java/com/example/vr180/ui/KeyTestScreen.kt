package com.example.vr180.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.vr180.R
import com.example.vr180.data.ProfileStore
import com.example.vr180.input.ControllerChoice
import com.example.vr180.input.InputLog
import com.example.vr180.ui.theme.CjrChip
import com.example.vr180.ui.theme.CjrColors
import com.example.vr180.ui.theme.CjrDivider
import com.example.vr180.ui.theme.CjrFonts
import com.example.vr180.ui.theme.CjrRadius
import com.example.vr180.ui.theme.CjrSecondaryButton
import com.example.vr180.ui.theme.CjrSpacing
import com.example.vr180.ui.theme.CjrSurfaceCard
import com.example.vr180.ui.theme.PhosphorIcons

/** 控制器按鍵測試：選按鍵配置，並顯示控制器實際送出的訊號與 App 會把它當成什麼動作。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeyTestScreen(store: ProfileStore) {
    var choice by remember { mutableStateOf(store.loadControllerChoice()) }
    val context = LocalContext.current
    DisposableEffect(Unit) {
        InputLog.resources = context.resources
        InputLog.clear()
        InputLog.choice = choice
        InputLog.active = true
        onDispose { InputLog.active = false; InputLog.resources = null }
    }
    val device = InputLog.lastDevice
    val profile = choice.resolve(device)
    val logShape = RoundedCornerShape(CjrRadius.Default)

    Column(
        modifier = Modifier.fillMaxSize().padding(CjrSpacing.Lg),
        verticalArrangement = Arrangement.spacedBy(CjrSpacing.Md),
    ) {
        Text(
            text = stringResource(R.string.ui_keytest_layout),
            style = MaterialTheme.typography.titleMedium,
            color = CjrColors.TextPrimary,
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CjrSpacing.Sm),
            verticalArrangement = Arrangement.spacedBy(CjrSpacing.Sm),
        ) {
            ControllerChoice.entries.forEach { c ->
                CjrChip(
                    label = stringResource(c.labelRes),
                    selected = c == choice,
                    onClick = {
                        choice = c
                        InputLog.choice = c
                        store.saveControllerChoice(c)
                    },
                )
            }
        }

        CjrSurfaceCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(CjrSpacing.Md),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(CjrSpacing.Xs)) {
                val profileName = stringResource(profile.labelRes)
                Text(
                    text = when {
                        choice != ControllerChoice.AUTO -> stringResource(R.string.ui_keytest_using_manual, profileName)
                        device == null -> stringResource(R.string.ui_keytest_using_auto_pending, profileName)
                        else -> stringResource(R.string.ui_keytest_using_auto, profileName, device)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = CjrColors.Accent,
                )
                CjrDivider(Modifier.padding(vertical = CjrSpacing.Xs))
                profile.legend(context).forEach { (key, action) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(CjrSpacing.Sm),
                    ) {
                        Text(
                            text = key,
                            style = CjrFonts.MonoCaption,
                            color = CjrColors.TextPrimary,
                            modifier = Modifier.weight(0.42f),
                        )
                        Text(
                            text = action,
                            style = MaterialTheme.typography.bodySmall,
                            color = CjrColors.TextSecondary,
                            modifier = Modifier.weight(0.58f),
                        )
                    }
                }
            }
        }

        Text(
            text = stringResource(R.string.ui_keytest_hint),
            style = MaterialTheme.typography.bodySmall,
            color = CjrColors.TextSecondary,
        )

        CjrSecondaryButton(
            text = stringResource(R.string.ui_keytest_clear),
            icon = PhosphorIcons.Trash,
            onClick = { InputLog.clear() },
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .heightIn(min = 100.dp)
                .clip(logShape)
                .background(CjrColors.Surface)
                .border(1.dp, CjrColors.BorderSubtle, logShape)
                .padding(CjrSpacing.Md),
        ) {
            if (InputLog.lines.isEmpty()) {
                Text(
                    text = stringResource(R.string.ui_keytest_empty),
                    style = CjrFonts.MonoSmall,
                    color = CjrColors.TextDisabled,
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(CjrSpacing.Sm),
                ) {
                    items(InputLog.lines) { line ->
                        Text(
                            text = line,
                            style = CjrFonts.MonoSmall,
                            color = CjrColors.TextPrimary,
                        )
                    }
                }
            }
        }
    }
}
