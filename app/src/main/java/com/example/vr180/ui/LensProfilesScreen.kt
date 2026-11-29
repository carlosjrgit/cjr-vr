package com.example.vr180.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.vr180.R
import com.example.vr180.data.ProfileStore
import com.example.vr180.model.LensProfile
import com.example.vr180.model.VerticalAlignment
import com.example.vr180.model.displayName
import com.example.vr180.ui.theme.CjrColors
import com.example.vr180.ui.theme.CjrFonts
import com.example.vr180.ui.theme.CjrIconButton
import com.example.vr180.ui.theme.CjrPrimaryButton
import com.example.vr180.ui.theme.CjrSpacing
import com.example.vr180.ui.theme.CjrSurfaceCard
import com.example.vr180.ui.theme.PhosphorIcons

@Composable
fun LensProfilesScreen(store: ProfileStore, onDone: () -> Unit) {
    var lenses by remember { mutableStateOf(store.loadLenses()) }
    val context = LocalContext.current

    fun reload() { lenses = store.loadLenses() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(CjrSpacing.Lg),
        verticalArrangement = Arrangement.spacedBy(CjrSpacing.Md),
    ) {
        Text(
            text = stringResource(R.string.ui_lens_intro),
            style = MaterialTheme.typography.bodySmall,
            color = CjrColors.TextSecondary,
        )

        CjrPrimaryButton(
            text = stringResource(R.string.ui_lens_use_default),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                store.activate(LensProfile.CARDBOARD_DEFAULT_ID)
                onDone()
            },
        )

        Text(
            text = stringResource(R.string.ui_lens_profiles),
            style = MaterialTheme.typography.titleMedium,
            color = CjrColors.TextPrimary,
            modifier = Modifier.padding(top = CjrSpacing.Xs),
        )

        lenses.profiles.forEach { p ->
            val selected = p.id == lenses.activeId
            CjrSurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { store.activate(p.id); reload() },
                selected = selected,
                contentPadding = PaddingValues(CjrSpacing.Md),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(CjrSpacing.Sm),
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = { store.activate(p.id); reload() },
                        colors = RadioButtonDefaults.colors(
                            selectedColor = CjrColors.Accent,
                            unselectedColor = CjrColors.BorderStrong,
                        ),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(CjrSpacing.Xs),
                    ) {
                        Text(
                            text = if (p.isPreset) stringResource(R.string.ui_lens_preset_name, p.displayName(context))
                            else p.displayName(context),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (selected) CjrColors.Accent else CjrColors.TextPrimary,
                        )
                        Text(
                            text = stringResource(
                                R.string.ui_lens_detail,
                                p.interLensMm, p.screenToLensMm,
                                if (p.alignment == VerticalAlignment.CENTER) stringResource(R.string.ui_lens_center_centered)
                                else "%.1f mm".format(p.lensHeightMm),
                                p.k1, p.k2,
                            ),
                            style = CjrFonts.MonoSmall,
                            color = CjrColors.TextSecondary,
                        )
                    }
                    if (!p.isPreset) {
                        CjrIconButton(
                            icon = PhosphorIcons.Trash,
                            contentDescription = stringResource(R.string.ui_delete),
                            enabled = !selected,
                            tint = CjrColors.Error,
                            iconSize = 18.dp,
                            onClick = {
                                store.saveLenses(lenses.copy(profiles = lenses.profiles.filter { it.id != p.id }))
                                reload()
                            },
                        )
                    }
                }
            }
        }
    }
}
