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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
    val glowOne: Color,
    val glowTwo: Color,
    val glassSurface: Color,
    val glassSurfaceStrong: Color,
    val glassHighlight: Color,
    val glassRimTop: Color,
    val glassBorder: Color,
    val badgeBacking: Color,
    val primary: Color,
    val secondary: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val isDark: Boolean,
    val isPureDark: Boolean
)

val LocalGlassPalette = compositionLocalOf { pinkGlassDarkPalette() }

// تم ۱: شیشه ای صورتی (حالت شب - رز تیره مخملی با شیشه صورتی شفاف و درخشان)
private fun pinkGlassDarkPalette() = GlassPalette(
    bgTop = Color(0xFF190714),
    bgMid = Color(0xFF2D0D24),
    bgBottom = Color(0xFF140511),
    glowOne = Color(0x66F472B6),
    glowTwo = Color(0x52EC4899),
    glassSurface = Color(0x18FFE4F2),
    glassSurfaceStrong = Color(0x2CFFE4F2),
    glassHighlight = Color(0x3DFFF0F8),
    glassRimTop = Color(0xE0FFD6EB),
    glassBorder = Color(0x78F472B6),
    badgeBacking = Color(0xCC1E0817),
    primary = Color(0xFFF472B6),
    secondary = Color(0xFFF9A8D4),
    success = Color(0xFF34D399),
    warning = Color(0xFFFBBF24),
    danger = Color(0xFFFB7185),
    textPrimary = Color(0xFFFFF5FA),
    textSecondary = Color(0xFFFBCFE8),
    isDark = true,
    isPureDark = false
)

// تم ۱: شیشه ای صورتی (حالت روز - صورتی پاستلی شفاف و مدرن با خوانایی بالا)
private fun pinkGlassLightPalette() = GlassPalette(
    bgTop = Color(0xFFFBCFE8),
    bgMid = Color(0xFFFCE7F3),
    bgBottom = Color(0xFFFFE4E6),
    glowOne = Color(0x66F472B6),
    glowTwo = Color(0x55FB7185),
    glassSurface = Color(0x78FFFFFF),
    glassSurfaceStrong = Color(0xADFFFFFF),
    glassHighlight = Color(0xEBFFFFFF),
    glassRimTop = Color(0xFFFFFFFF),
    glassBorder = Color(0xB8EC4899),
    badgeBacking = Color(0xEBFFFFFF),
    primary = Color(0xFFDB2777),
    secondary = Color(0xFFBE185D),
    success = Color(0xFF15803D),
    warning = Color(0xFFD97706),
    danger = Color(0xFFE11D48),
    textPrimary = Color(0xFF2E0B1D),
    textSecondary = Color(0xFF6B2147),
    isDark = false,
    isPureDark = false
)

// تم ۲: دارک شیشه ای (حالت شب - مشکی خالص با شیشه دودی نقره ای)
private fun pureDarkGlassPalette() = GlassPalette(
    bgTop = Color(0xFF000000),
    bgMid = Color(0xFF06080D),
    bgBottom = Color(0xFF000000),
    glowOne = Color(0x2838BDF8),
    glowTwo = Color(0x2064748B),
    glassSurface = Color(0x10FFFFFF),
    glassSurfaceStrong = Color(0x1EFFFFFF),
    glassHighlight = Color(0x26FFFFFF),
    glassRimTop = Color(0x90FFFFFF),
    glassBorder = Color(0x44CBD5E1),
    badgeBacking = Color(0xE6050608),
    primary = Color(0xFF38BDF8),
    secondary = Color(0xFFCBD5E1),
    success = Color(0xFF22C55E),
    warning = Color(0xFFFBBF24),
    danger = Color(0xFFF87171),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFF9CA3AF),
    isDark = true,
    isPureDark = true
)

// تم ۲: نسخه روشن (حالت روز - کریستال آبی-فیروزه ای ملایم)
private fun pureCrystalDayPalette() = GlassPalette(
    bgTop = Color(0xFFD1FAE5),
    bgMid = Color(0xFFE0F2FE),
    bgBottom = Color(0xFFCCFBF1),
    glowOne = Color(0x5514B8A6),
    glowTwo = Color(0x500EA5E9),
    glassSurface = Color(0x78FFFFFF),
    glassSurfaceStrong = Color(0xB0FFFFFF),
    glassHighlight = Color(0xEBFFFFFF),
    glassRimTop = Color(0xFFFFFFFF),
    glassBorder = Color(0xA60D9488),
    badgeBacking = Color(0xE6FFFFFF),
    primary = Color(0xFF0F766E),
    secondary = Color(0xFF0369A1),
    success = Color(0xFF15803D),
    warning = Color(0xFFD97706),
    danger = Color(0xFFDC2626),
    textPrimary = Color(0xFF062825),
    textSecondary = Color(0xFF334155),
    isDark = false,
    isPureDark = false
)

fun resolveGlassPalette(style: ThemeStyle, isDark: Boolean): GlassPalette {
    return when (style) {
        ThemeStyle.NEON_GLASS -> if (isDark) pinkGlassDarkPalette() else pinkGlassLightPalette()
        ThemeStyle.CRYSTAL_MINIMAL -> if (isDark) pureDarkGlassPalette() else pureCrystalDayPalette()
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
        // هاله نوری نرم و یکنواخت پشت شیشه بدون هیچ خط یا دایره مزاحم
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(p.glowOne, Color.Transparent),
                    center = Offset(size.width * 0.16f, size.height * 0.14f),
                    radius = size.width * 0.88f
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(p.glowTwo, Color.Transparent),
                    center = Offset(size.width * 0.86f, size.height * 0.78f),
                    radius = size.width * 0.92f
                )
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
    val rimAccent = accentColor ?: p.glassBorder

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        p.glassHighlight,
                        p.glassSurface,
                        if (p.isPureDark) Color(0x08FFFFFF) else p.glassSurface.copy(alpha = 0.22f)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(800f, 900f)
                )
            )
            .drawBehind {
                val sheen = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(size.width * 0.62f, 0f)
                    lineTo(size.width * 0.25f, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(
                    path = sheen,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (p.isDark) (if (p.isPureDark) 0.08f else 0.15f) else 0.38f),
                            Color.Transparent
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(size.width * 0.55f, size.height * 0.72f)
                    )
                )
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = if (p.isDark) 0.52f else 0.95f),
                            Color.Transparent
                        )
                    ),
                    start = Offset(size.width * 0.10f, 1.5f),
                    end = Offset(size.width * 0.90f, 1.5f),
                    strokeWidth = 2.0f
                )
            }
            .border(
                width = 1.15.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        p.glassRimTop.copy(alpha = if (p.isPureDark) 0.55f else 0.85f),
                        rimAccent.copy(alpha = 0.48f),
                        Color.White.copy(alpha = if (p.isDark) 0.09f else 0.35f),
                        rimAccent.copy(alpha = 0.62f)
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
        isDanger -> p.danger.copy(alpha = if (p.isDark) 0.34f else 0.24f)
        isPrimary -> p.primary.copy(alpha = if (p.isDark) 0.34f else 0.24f)
        else -> p.glassHighlight
    }
    val bottomBg = when {
        isDanger -> p.danger.copy(alpha = if (p.isDark) 0.12f else 0.10f)
        isPrimary -> p.primary.copy(alpha = if (p.isDark) 0.14f else 0.10f)
        else -> p.glassSurface
    }
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            p.glassRimTop.copy(alpha = 0.78f),
            when {
                isDanger -> p.danger.copy(alpha = 0.85f)
                isPrimary -> p.primary.copy(alpha = 0.88f)
                else -> p.glassBorder
            }
        )
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(topBg, bottomBg)))
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (p.isDark) 0.16f else 0.48f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = size.height * 0.50f
                    )
                )
            }
            .border(1.2.dp, borderBrush, shape)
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
        Brush.verticalGradient(
            listOf(
                p.primary.copy(alpha = if (p.isDark) 0.42f else 0.28f),
                p.primary.copy(alpha = if (p.isDark) 0.20f else 0.14f)
            )
        )
    } else {
        Brush.verticalGradient(listOf(p.glassSurfaceStrong, p.glassSurface))
    }
    val borderBrush = if (selected) {
        Brush.linearGradient(listOf(p.glassRimTop, p.primary))
    } else {
        Brush.linearGradient(listOf(p.glassRimTop.copy(alpha = 0.52f), p.glassBorder.copy(alpha = 0.42f)))
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (p.isDark) 0.15f else 0.40f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = size.height * 0.45f
                    )
                )
            }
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
                p.textPrimary.copy(alpha = 0.88f)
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
    val p = LocalGlassPalette.current
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .clip(shape)
            .background(p.badgeBacking)
            .background(color.copy(alpha = 0.18f))
            .border(1.1.dp, color.copy(alpha = 0.85f), shape)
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
