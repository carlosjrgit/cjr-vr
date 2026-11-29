package com.example.vr180.ui

import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.vr180.R
import com.example.vr180.ui.theme.CjrBadge
import com.example.vr180.ui.theme.CjrColors
import com.example.vr180.ui.theme.CjrDivider
import com.example.vr180.ui.theme.CjrFonts
import com.example.vr180.ui.theme.CjrLogoMark
import com.example.vr180.ui.theme.CjrSpacing
import com.example.vr180.ui.theme.CjrSurfaceCard

/** Guia Sobre: identidade visual, versão dinâmica do APK, autoria e resumo técnico. */
@Composable
fun AboutScreen() {
    val context = LocalContext.current
    val versionName = remember(context) {
        runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            info.versionName.orEmpty().ifBlank { "1.0.0" }
        }.getOrDefault("1.0.0")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(CjrSpacing.Lg),
        verticalArrangement = Arrangement.spacedBy(CjrSpacing.Lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CjrSurfaceCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = CjrSpacing.Xxl, vertical = CjrSpacing.Xxl),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(CjrSpacing.Sm),
            ) {
                CjrLogoMark(size = 140.dp, padding = 10.dp)
                Spacer(Modifier.height(CjrSpacing.Sm))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    color = CjrColors.TextPrimary,
                    textAlign = TextAlign.Center,
                )
                CjrBadge(
                    text = stringResource(R.string.ui_about_version, versionName),
                    accent = true,
                )
                Spacer(Modifier.height(CjrSpacing.Md))
                CjrDivider()
                Spacer(Modifier.height(CjrSpacing.Md))
                Text(
                    text = stringResource(R.string.ui_about_designed_by),
                    style = MaterialTheme.typography.bodySmall,
                    color = CjrColors.TextSecondary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "CJRDOOM",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = CjrColors.Accent,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(CjrSpacing.Xs))
                Text(
                    text = stringResource(R.string.ui_about_copyright),
                    style = MaterialTheme.typography.bodySmall,
                    color = CjrColors.TextSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }

        CjrSurfaceCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(0.dp),
        ) {
            AboutSpecRow(
                label = stringResource(R.string.ui_about_spec_modes),
                value = "VR180 · 360° · Cinema 2D",
            )
            CjrDivider()
            AboutSpecRow(
                label = stringResource(R.string.ui_about_spec_engine),
                value = "OpenGL ES 3.0 · Media3",
            )
            CjrDivider()
            AboutSpecRow(
                label = stringResource(R.string.ui_about_spec_sources),
                value = "Local (SAF) · NAS (SMB)",
            )
            CjrDivider()
            AboutSpecRow(
                label = stringResource(R.string.ui_about_spec_subtitles),
                value = "SRT (VR Overlay)",
            )
        }
    }
}

@Composable
private fun AboutSpecRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CjrSpacing.Lg, vertical = CjrSpacing.Md),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = CjrColors.TextSecondary,
            modifier = Modifier.weight(1f).padding(end = CjrSpacing.Md),
        )
        Text(
            text = value,
            style = CjrFonts.MonoSmall,
            color = CjrColors.TextPrimary,
            textAlign = TextAlign.End,
        )
    }
}
