package com.example.vr180.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.vr180.R

/**
 * Componentes flat/geométricos do CJR VR seguindo os tokens:
 * radius 4dp, borda 1dp, sem sombras/gradientes, escala de espaçamento 4dp.
 */

@Composable
fun CjrDivider(
    modifier: Modifier = Modifier,
    strong: Boolean = false,
) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 1.dp,
        color = if (strong) CjrColors.BorderStrong else CjrColors.BorderSubtle,
    )
}

@Composable
fun CjrSurfaceCard(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    containerColor: Color = if (selected) CjrColors.SurfaceActive else CjrColors.SurfaceElevated,
    borderColor: Color = if (selected) CjrColors.Accent else CjrColors.BorderSubtle,
    contentPadding: PaddingValues = PaddingValues(CjrSpacing.Lg),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(CjrRadius.Default),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

/** Primary Button: ação principal com Accent #FFAC2B. */
@Composable
fun CjrPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 40.dp),
        shape = RoundedCornerShape(CjrRadius.Default),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        contentPadding = PaddingValues(horizontal = CjrSpacing.Lg, vertical = CjrSpacing.Sm),
        colors = ButtonDefaults.buttonColors(
            containerColor = CjrColors.Accent,
            contentColor = CjrColors.OnAccent,
            disabledContainerColor = CjrColors.SurfaceDisabled,
            disabledContentColor = CjrColors.TextDisabled,
        ),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(CjrSpacing.Sm))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Secondary Button: superfície elevada + borda discreta de 1dp. */
@Composable
fun CjrSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 40.dp),
        shape = RoundedCornerShape(CjrRadius.Default),
        border = BorderStroke(1.dp, if (enabled) CjrColors.BorderSubtle else CjrColors.SurfaceDisabled),
        contentPadding = PaddingValues(horizontal = CjrSpacing.Lg, vertical = CjrSpacing.Sm),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = CjrColors.SurfaceElevated,
            contentColor = CjrColors.TextPrimary,
            disabledContainerColor = CjrColors.SurfaceDisabled,
            disabledContentColor = CjrColors.TextDisabled,
        ),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(CjrSpacing.Sm))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Ghost Button: sem fundo permanente, ideal para ações secundárias e toolbars. */
@Composable
fun CjrGhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = CjrColors.TextPrimary,
    icon: ImageVector? = null,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 40.dp),
        shape = RoundedCornerShape(CjrRadius.Default),
        contentPadding = PaddingValues(horizontal = CjrSpacing.Md, vertical = CjrSpacing.Sm),
        colors = ButtonDefaults.textButtonColors(
            contentColor = contentColor,
            disabledContentColor = CjrColors.TextDisabled,
        ),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(CjrSpacing.Sm))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Icon Button compacto com área de toque acessível. */
@Composable
fun CjrIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = CjrColors.TextPrimary,
    iconSize: Dp = 20.dp,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(40.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else CjrColors.TextDisabled,
            modifier = Modifier.size(iconSize),
        )
    }
}

/** Chip geométrico 4dp para filtros e opções (evita pílulas arredondadas). */
@Composable
fun CjrChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingIcon: ImageVector? = null,
) {
    val shape = RoundedCornerShape(CjrRadius.Default)
    val bg = if (selected) CjrColors.SurfaceActive else CjrColors.Surface
    val border = if (selected) CjrColors.Accent else CjrColors.BorderSubtle
    val fg = if (selected) CjrColors.Accent else CjrColors.TextSecondary

    Row(
        modifier = modifier
            .heightIn(min = 36.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = CjrSpacing.Md, vertical = CjrSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CjrSpacing.Xs),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailingIcon != null) {
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

/** Badge técnico compacto (2dp radius, fonte monoespaçada). */
@Composable
fun CjrBadge(
    text: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
) {
    val shape = RoundedCornerShape(CjrRadius.Small)
    val bg = if (accent) CjrColors.AccentSubtle else CjrColors.SurfaceActive
    val border = if (accent) CjrColors.Accent else CjrColors.BorderSubtle
    val fg = if (accent) CjrColors.Accent else CjrColors.TextSecondary

    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            style = CjrFonts.MonoCaption,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Input padronizado: Surface, borda 1dp, foco em Accent #FFAC2B, radius 4dp. */
@Composable
fun CjrTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isError: Boolean = false,
    monospace: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        isError = isError,
        singleLine = true,
        label = { Text(label, style = MaterialTheme.typography.bodySmall) },
        textStyle = if (monospace) CjrFonts.MonoBody else MaterialTheme.typography.bodyMedium,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        shape = RoundedCornerShape(CjrRadius.Default),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = CjrColors.Surface,
            unfocusedContainerColor = CjrColors.Surface,
            disabledContainerColor = CjrColors.SurfaceDisabled,
            errorContainerColor = CjrColors.Surface,
            focusedBorderColor = CjrColors.Accent,
            unfocusedBorderColor = CjrColors.BorderSubtle,
            disabledBorderColor = CjrColors.SurfaceDisabled,
            errorBorderColor = CjrColors.Error,
            focusedLabelColor = CjrColors.Accent,
            unfocusedLabelColor = CjrColors.TextSecondary,
            disabledLabelColor = CjrColors.TextDisabled,
            errorLabelColor = CjrColors.Error,
            cursorColor = CjrColors.Accent,
            focusedTextColor = CjrColors.TextPrimary,
            unfocusedTextColor = CjrColors.TextPrimary,
            disabledTextColor = CjrColors.TextDisabled,
        ),
    )
}

/** Banner de erro acessível: cor + ícone + mensagem. */
@Composable
fun CjrStatusBanner(
    message: String,
    modifier: Modifier = Modifier,
    isError: Boolean = true,
) {
    val shape = RoundedCornerShape(CjrRadius.Default)
    val bg = if (isError) CjrColors.ErrorContainer else CjrColors.SuccessContainer
    val border = if (isError) CjrColors.Error else CjrColors.Success
    val icon = if (isError) PhosphorIcons.WarningCircle else PhosphorIcons.CheckCircle

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .padding(CjrSpacing.Md),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(CjrSpacing.Sm),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = border,
            modifier = Modifier.size(18.dp).padding(top = 1.dp),
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = CjrColors.TextPrimary,
        )
    }
}

/**
 * Emblema CJR VR sobre fundo escuro dedicado (#222121) com borda discreta de 1dp,
 * garantindo contraste nítido das cores branco, cinza e laranja (#FFAC2B) do logo.
 */
@Composable
fun CjrLogoMark(
    size: Dp,
    modifier: Modifier = Modifier,
    padding: Dp = 4.dp,
    accentBorder: Boolean = false,
) {
    val shape = RoundedCornerShape(CjrRadius.Default)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(CjrColors.LogoBacking)
            .border(1.dp, if (accentBorder) CjrColors.Accent else CjrColors.BorderSubtle, shape)
            .padding(padding),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(id = R.drawable.cjr_vr_logo),
            contentDescription = "CJR VR",
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size - padding * 2),
        )
    }
}

@Composable
fun CjrSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(CjrSpacing.Xs)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = CjrColors.TextPrimary,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = CjrColors.TextSecondary,
            )
        }
    }
}
