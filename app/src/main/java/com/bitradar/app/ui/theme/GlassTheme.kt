package com.bitradar.app.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bitradar.app.data.ThemeStyle

data class GlassPalette(
    val bgTop: Color,
    val bgMid: Color,
    val bgBottom: Color,
    val orbOne: Color,
    val orbTwo: Color,
    val glassSurface: Color,
    val glassSurfaceStrong: Color,
    val glassHighlight: Color,
    val glassBorder: Color,
    val primary: Color,
    val secondary: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val isDark: Boolean
)

val LocalGlassPalette = compositionLocalOf { neonDarkPalette() }

private fun neonDarkPalette() = GlassPalette(
    bgTop = Color(0xFF060B1E),
    bgMid = Color(0xFF0D1838),
    bgBottom = Color(0xFF17123B),
    orbOne = Color(0x3022D3EE),
    orbTwo = Color(0x2EA855F7),
    glassSurface = Color(0x20FFFFFF),
    glassSurfaceStrong = Color(0x30FFFFFF),
    glassHighlight = Color(0x2EFFFFFF),
    glassBorder = Color(0x4538BDF8),
    primary = Color(0xFF22D3EE),
    secondary = Color(0xFFC084FC),
    success = Color(0xFF34D399),
    warning = Color(0xFFFBBF24),
    danger = Color(0xFFFB7185),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFFCBD5E1),
    isDark = true
)

private fun neonLightPalette() = GlassPalette(
    bgTop = Color(0xFFE0F2FE),
    bgMid = Color(0xFFEDE9FE),
    bgBottom = Color(0xFFF0F9FF),
    orbOne = Color(0x4038BDF8),
    orbTwo = Color(0x38A855F7),
    glassSurface = Color(0xA8FFFFFF),
    glassSurfaceStrong = Color(0xD8FFFFFF),
    glassHighlight = Color(0xEEFFFFFF),
    glassBorder = Color(0x8038BDF8),
    primary = Color(0xFF0284C7),
    secondary = Color(0xFF7C3AED),
    success = Color(0xFF059669),
    warning = Color(0xFFD97706),
    danger = Color(0xFFE11D48),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    isDark = false
)

private fun crystalDarkPalette() = GlassPalette(
    bgTop = Color(0xFF090D12),
    bgMid = Color(0xFF111923),
    bgBottom = Color(0xFF0C151A),
    orbOne = Color(0x2834D399),
    orbTwo = Color(0x2660A5FA),
    glassSurface = Color(0x1CFFFFFF),
    glassSurfaceStrong = Color(0x2AFFFFFF),
    glassHighlight = Color(0x26FFFFFF),
    glassBorder = Color(0x4094A3B8),
    primary = Color(0xFF34D399),
    secondary = Color(0xFF60A5FA),
    success = Color(0xFF2DD4BF),
    warning = Color(0xFFF59E0B),
    danger = Color(0xFFF87171),
    textPrimary = Color(0xFFF1F5F9),
    textSecondary = Color(0xFF94A3B8),
    isDark = true
)

private fun crystalLightPalette() = GlassPalette(
    bgTop = Color(0xFFF1F5F9),
    bgMid = Color(0xFFE2E8F0),
    bgBottom = Color(0xFFECFDF5),
    orbOne = Color(0x3610B981),
    orbTwo = Color(0x303B82F6),
    glassSurface = Color(0xB8FFFFFF),
    glassSurfaceStrong = Color(0xE0FFFFFF),
    glassHighlight = Color(0xF5FFFFFF),
    glassBorder = Color(0x8894A3B8),
    primary = Color(0xFF0D9488),
    secondary = Color(0xFF2563EB),
    success = Color(0xFF059669),
    warning = Color(0xFFD97706),
    danger = Color(0xFFDC2626),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    isDark = false
)

fun resolveGlassPalette(style: ThemeStyle, isDark: Boolean): GlassPalette {
    return when (style) {
        ThemeStyle.NEON_GLASS -> if (isDark) neonDarkPalette() else neonLightPalette()
        ThemeStyle.CRYSTAL_MINIMAL -> if (isDark) crystalDarkPalette() else crystalLightPalette()
    }
}

@Composable
fun BitRadarTheme(
    themeStyle: ThemeStyle,
    isDark: Boolean,
    isRtl: Boolean,
    content: @Composable () -> Unit
) {
    val palette = resolveGlassPalette(themeStyle, isDark)
    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = palette.primary,
            secondary = palette.secondary,
            background = palette.bgTop,
            surface = palette.bgMid,
            onPrimary = Color.Black,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary
        )
    } else {
        lightColorScheme(
            primary = palette.primary,
            secondary = palette.secondary,
            background = palette.bgTop,
            surface = palette.bgMid,
            onPrimary = Color.White,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary
        )
    }

    CompositionLocalProvider(
        LocalGlassPalette provides palette,
        LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}

@Composable
fun GlassBackground(content: @Composable BoxScope.() -> Unit) {
    val p = LocalGlassPalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(p.bgTop, p.bgMid, p.bgBottom)
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(p.orbOne, Color.Transparent),
                    center = Offset(size.width * 0.15f, size.height * 0.14f),
                    radius = size.width * 0.65f
                ),
                radius = size.width * 0.65f,
                center = Offset(size.width * 0.15f, size.height * 0.14f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(p.orbTwo, Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.62f),
                    radius = size.width * 0.72f
                ),
                radius = size.width * 0.72f,
                center = Offset(size.width * 0.88f, size.height * 0.62f)
            )
        }
        content()
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val p = LocalGlassPalette.current
    val shape = RoundedCornerShape(22.dp)
    val borderColor = accentColor?.copy(alpha = 0.55f) ?: p.glassBorder

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(p.glassHighlight, p.glassSurface)
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        borderColor,
                        p.glassBorder.copy(alpha = 0.25f),
                        borderColor.copy(alpha = 0.6f)
                    )
                ),
                shape = shape
            )
            .padding(14.dp),
        content = content
    )
}

@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = false,
    isDanger: Boolean = false,
    enabled: Boolean = true
) {
    val p = LocalGlassPalette.current
    val shape = RoundedCornerShape(16.dp)
    val tint = when {
        isDanger -> p.danger
        isPrimary -> p.primary
        else -> p.textPrimary
    }
    val topBg = when {
        isDanger -> p.danger.copy(alpha = if (p.isDark) 0.34f else 0.22f)
        isPrimary -> p.primary.copy(alpha = if (p.isDark) 0.34f else 0.22f)
        else -> p.glassSurfaceStrong
    }
    val bottomBg = when {
        isDanger -> p.danger.copy(alpha = if (p.isDark) 0.16f else 0.12f)
        isPrimary -> p.secondary.copy(alpha = if (p.isDark) 0.18f else 0.12f)
        else -> p.glassSurface
    }
    val borderCol = when {
        isDanger -> p.danger.copy(alpha = 0.72f)
        isPrimary -> p.primary.copy(alpha = 0.75f)
        else -> p.glassBorder
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(topBg, bottomBg)))
            .border(1.1.dp, borderCol, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (enabled) {
                if (isPrimary || isDanger) {
                    if (p.isDark) Color.White else tint
                } else {
                    p.textPrimary
                }
            } else {
                p.textSecondary.copy(alpha = 0.5f)
            },
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun GlassChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalGlassPalette.current
    val shape = RoundedCornerShape(14.dp)
    val bg = if (selected) {
        Brush.horizontalGradient(
            listOf(
                p.primary.copy(alpha = if (p.isDark) 0.42f else 0.25f),
                p.secondary.copy(alpha = if (p.isDark) 0.30f else 0.18f)
            )
        )
    } else {
        Brush.horizontalGradient(listOf(p.glassSurface, p.glassSurface))
    }
    val borderCol = if (selected) p.primary.copy(alpha = 0.85f) else p.glassBorder.copy(alpha = 0.45f)

    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(1.dp, borderCol, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) {
                if (p.isDark) Color.White else p.primary
            } else {
                p.textSecondary
            },
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 12.sp,
            maxLines = 1
        )
    }
}

@Composable
fun GlassBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .clip(shape)
            .background(color.copy(alpha = 0.20f))
            .border(1.dp, color.copy(alpha = 0.65f), shape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
fun GlassSectionTitle(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val p = LocalGlassPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = p.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = p.textSecondary,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}
