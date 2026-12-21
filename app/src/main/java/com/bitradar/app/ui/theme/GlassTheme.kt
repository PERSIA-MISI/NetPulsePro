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
import androidx.compose.ui.draw.blur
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
    val orbThree: Color,
    val glassSurface: Color,
    val glassSurfaceStrong: Color,
    val glassHighlight: Color,
    val glassRimTop: Color,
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

// تم ۱: شیشه ای نئونی سایبری (آبی عمیق، فیروزه ای درخشان و سرخابی-بنفش)
private fun neonDarkPalette() = GlassPalette(
    bgTop = Color(0xFF040615),
    bgMid = Color(0xFF0D1136),
    bgBottom = Color(0xFF1D0A3A),
    orbOne = Color(0x9900F0FF),
    orbTwo = Color(0x99E11D8C),
    orbThree = Color(0x886366F1),
    glassSurface = Color(0x16FFFFFF),
    glassSurfaceStrong = Color(0x28FFFFFF),
    glassHighlight = Color(0x36FFFFFF),
    glassRimTop = Color(0x88FFFFFF),
    glassBorder = Color(0x6638BDF8),
    primary = Color(0xFF22D3EE),
    secondary = Color(0xFFE879F9),
    success = Color(0xFF10B981),
    warning = Color(0xFFFBBF24),
    danger = Color(0xFFFB7185),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFFCBD5E1),
    isDark = true
)

private fun neonLightPalette() = GlassPalette(
    bgTop = Color(0xFFBAE6FD),
    bgMid = Color(0xFFE9D5FF),
    bgBottom = Color(0xFFFBCFE8),
    orbOne = Color(0xBB38BDF8),
    orbTwo = Color(0xAAF472B6),
    orbThree = Color(0xAA818CF8),
    glassSurface = Color(0x66FFFFFF),
    glassSurfaceStrong = Color(0x99FFFFFF),
    glassHighlight = Color(0xCCFFFFFF),
    glassRimTop = Color(0xFFFFFFFF),
    glassBorder = Color(0xBBFFFFFF),
    primary = Color(0xFF0284C7),
    secondary = Color(0xFF9333EA),
    success = Color(0xFF059669),
    warning = Color(0xFFD97706),
    danger = Color(0xFFE11D48),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF334155),
    isDark = false
)

// تم ۲: کریستال زمردی-طلایی (کاملاً متفاوت از تم اول؛ سبز زمردی و نور کهربایی طلایی)
private fun crystalDarkPalette() = GlassPalette(
    bgTop = Color(0xFF031412),
    bgMid = Color(0xFF082622),
    bgBottom = Color(0xFF1F1607),
    orbOne = Color(0x9910B981),
    orbTwo = Color(0x99F59E0B),
    orbThree = Color(0x8814B8A6),
    glassSurface = Color(0x14FFFFFF),
    glassSurfaceStrong = Color(0x26FFFFFF),
    glassHighlight = Color(0x34FFFBEB),
    glassRimTop = Color(0x90FEF3C7),
    glassBorder = Color(0x6634D399),
    primary = Color(0xFF34D399),
    secondary = Color(0xFFFBBF24),
    success = Color(0xFF10B981),
    warning = Color(0xFFF59E0B),
    danger = Color(0xFFF87171),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFFD1FAE5),
    isDark = true
)

private fun crystalLightPalette() = GlassPalette(
    bgTop = Color(0xFFA7F3D0),
    bgMid = Color(0xFFFEF3C7),
    bgBottom = Color(0xFFCCFBF1),
    orbOne = Color(0xAA10B981),
    orbTwo = Color(0xAAF59E0B),
    orbThree = Color(0x9914B8A6),
    glassSurface = Color(0x66FFFFFF),
    glassSurfaceStrong = Color(0x99FFFFFF),
    glassHighlight = Color(0xD2FFFFFF),
    glassRimTop = Color(0xFFFFFFFF),
    glassBorder = Color(0xCCFFFFFF),
    primary = Color(0xFF047857),
    secondary = Color(0xFFB45309),
    success = Color(0xFF059669),
    warning = Color(0xFFD97706),
    danger = Color(0xFFDC2626),
    textPrimary = Color(0xFF062019),
    textSecondary = Color(0xFF374151),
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
                Brush.linearGradient(
                    colors = listOf(p.bgTop, p.bgMid, p.bgBottom)
                )
            )
    ) {
        // لایه هاله های نوری زنده پشت شیشه تا شفافیت کارت ها و دکمه ها کاملاً واقعی دیده شود
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .blur(32.dp)
        ) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(p.orbOne, Color.Transparent),
                    center = Offset(size.width * 0.14f, size.height * 0.16f),
                    radius = size.width * 0.72f
                ),
                radius = size.width * 0.72f,
                center = Offset(size.width * 0.14f, size.height * 0.16f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(p.orbTwo, Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.48f),
                    radius = size.width * 0.76f
                ),
                radius = size.width * 0.76f,
                center = Offset(size.width * 0.88f, size.height * 0.48f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(p.orbThree, Color.Transparent),
                    center = Offset(size.width * 0.28f, size.height * 0.84f),
                    radius = size.width * 0.68f
                ),
                radius = size.width * 0.68f,
                center = Offset(size.width * 0.28f, size.height * 0.84f)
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
    val shape = RoundedCornerShape(24.dp)
    val rimAccent = accentColor ?: p.glassBorder

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        p.glassHighlight,
                        p.glassSurface,
                        (accentColor ?: p.primary).copy(alpha = if (p.isDark) 0.10f else 0.08f)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(900f, 900f)
                )
            )
            .border(
                width = 1.25.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        p.glassRimTop,
                        rimAccent.copy(alpha = 0.55f),
                        Color.White.copy(alpha = if (p.isDark) 0.14f else 0.45f),
                        rimAccent.copy(alpha = 0.72f)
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
    val shape = RoundedCornerShape(18.dp)
    val tint = when {
        isDanger -> p.danger
        isPrimary -> p.primary
        else -> p.textPrimary
    }
    val topBg = when {
        isDanger -> p.danger.copy(alpha = if (p.isDark) 0.44f else 0.30f)
        isPrimary -> p.primary.copy(alpha = if (p.isDark) 0.42f else 0.28f)
        else -> p.glassHighlight
    }
    val bottomBg = when {
        isDanger -> p.danger.copy(alpha = if (p.isDark) 0.18f else 0.14f)
        isPrimary -> p.secondary.copy(alpha = if (p.isDark) 0.24f else 0.16f)
        else -> p.glassSurface
    }
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            p.glassRimTop,
            when {
                isDanger -> p.danger.copy(alpha = 0.85f)
                isPrimary -> p.primary.copy(alpha = 0.90f)
                else -> p.glassBorder
            }
        )
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(topBg, bottomBg)))
            .border(1.3.dp, borderBrush, shape)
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
    val shape = RoundedCornerShape(16.dp)
    val bg = if (selected) {
        Brush.linearGradient(
            listOf(
                p.primary.copy(alpha = if (p.isDark) 0.50f else 0.34f),
                p.secondary.copy(alpha = if (p.isDark) 0.36f else 0.22f)
            )
        )
    } else {
        Brush.verticalGradient(listOf(p.glassSurfaceStrong, p.glassSurface))
    }
    val borderBrush = if (selected) {
        Brush.linearGradient(listOf(p.glassRimTop, p.primary))
    } else {
        Brush.linearGradient(listOf(p.glassRimTop.copy(alpha = 0.45f), p.glassBorder.copy(alpha = 0.35f)))
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(1.1.dp, borderBrush, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) {
                if (p.isDark) Color.White else p.primary
            } else {
                p.textPrimary.copy(alpha = 0.85f)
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
            .background(color.copy(alpha = 0.22f))
            .border(1.dp, color.copy(alpha = 0.72f), shape)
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
