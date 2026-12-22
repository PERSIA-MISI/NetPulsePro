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
import androidx.compose.ui.graphics.drawscope.Stroke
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

val LocalGlassPalette = compositionLocalOf { crystalGlassDarkPalette() }

// تم ۱ شب: شیشه ای شفاف (آبی عمیق کیهانی با شیشه یخی)
private fun crystalGlassDarkPalette() = GlassPalette(
    bgTop = Color(0xFF0A1220),
    bgMid = Color(0xFF132238),
    bgBottom = Color(0xFF0B1526),
    orbOne = Color(0x9938BDF8),
    orbTwo = Color(0x8093C5FD),
    orbThree = Color(0x70E2E8F0),
    glassSurface = Color(0x16FFFFFF),
    glassSurfaceStrong = Color(0x28FFFFFF),
    glassHighlight = Color(0x3CFFFFFF),
    glassRimTop = Color(0xDDFFFFFF),
    glassBorder = Color(0x6693C5FD),
    badgeBacking = Color(0xC809111E),
    primary = Color(0xFF38BDF8),
    secondary = Color(0xFF93C5FD),
    success = Color(0xFF22C55E),
    warning = Color(0xFFFBBF24),
    danger = Color(0xFFF87171),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFFCBD5E1),
    isDark = true,
    isPureDark = false
)

// تم ۱ روز: شیشه ای شفاف آسمانی (کاملاً رنگی، شفاف و با طراوت)
private fun crystalGlassLightPalette() = GlassPalette(
    bgTop = Color(0xFFCCE7FF),
    bgMid = Color(0xFFE6F4FF),
    bgBottom = Color(0xFFD5E6FF),
    orbOne = Color(0x990EA5E9),
    orbTwo = Color(0x8838BDF8),
    orbThree = Color(0x886366F1),
    glassSurface = Color(0x66FFFFFF),
    glassSurfaceStrong = Color(0x99FFFFFF),
    glassHighlight = Color(0xE0FFFFFF),
    glassRimTop = Color(0xFFFFFFFF),
    glassBorder = Color(0x9938BDF8),
    badgeBacking = Color(0xE6FFFFFF),
    primary = Color(0xFF0284C7),
    secondary = Color(0xFF4F46E5),
    success = Color(0xFF15803D),
    warning = Color(0xFFD97706),
    danger = Color(0xFFDC2626),
    textPrimary = Color(0xFF0C1E35),
    textSecondary = Color(0xFF334E68),
    isDark = false,
    isPureDark = false
)

// تم ۲ شب: دارک شیشه ای (پس زمینه مشکی خالص OLED با شیشه دودی و لبه نقره ای)
private fun pureDarkGlassPalette() = GlassPalette(
    bgTop = Color(0xFF000000),
    bgMid = Color(0xFF06070B),
    bgBottom = Color(0xFF000000),
    orbOne = Color(0x3894A3B8),
    orbTwo = Color(0x2E64748B),
    orbThree = Color(0x30CBD5E1),
    glassSurface = Color(0x10FFFFFF),
    glassSurfaceStrong = Color(0x1EFFFFFF),
    glassHighlight = Color(0x28FFFFFF),
    glassRimTop = Color(0x99FFFFFF),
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

// تم ۲ روز: شیشه ای مرواریدی-یاقوتی (جایگزین حالت سیاه و سفید قبلی با رنگ های زنده و شیک)
private fun pearlSapphireLightPalette() = GlassPalette(
    bgTop = Color(0xFFDCE6FA),
    bgMid = Color(0xFFEEF4FF),
    bgBottom = Color(0xFFD6EEF5),
    orbOne = Color(0x882563EB),
    orbTwo = Color(0x880891B2),
    orbThree = Color(0x777C3AED),
    glassSurface = Color(0x6EFFFFFF),
    glassSurfaceStrong = Color(0xA6FFFFFF),
    glassHighlight = Color(0xEBFFFFFF),
    glassRimTop = Color(0xFFFFFFFF),
    glassBorder = Color(0x9960A5FA),
    badgeBacking = Color(0xF0FFFFFF),
    primary = Color(0xFF1D4ED8),
    secondary = Color(0xFF0891B2),
    success = Color(0xFF059669),
    warning = Color(0xFFD97706),
    danger = Color(0xFFDC2626),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF334155),
    isDark = false,
    isPureDark = false
)

fun resolveGlassPalette(style: ThemeStyle, isDark: Boolean): GlassPalette {
    return when (style) {
        ThemeStyle.NEON_GLASS -> if (isDark) crystalGlassDarkPalette() else crystalGlassLightPalette()
        ThemeStyle.CRYSTAL_MINIMAL -> if (isDark) pureDarkGlassPalette() else pearlSapphireLightPalette()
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
            val orbAlpha = when {
                p.isPureDark -> 0.28f
                p.isDark -> 0.55f
                else -> 0.42f
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(p.orbOne.copy(alpha = orbAlpha), Color.Transparent),
                    center = Offset(size.width * 0.16f, size.height * 0.14f),
                    radius = size.width * 0.58f
                ),
                radius = size.width * 0.58f,
                center = Offset(size.width * 0.16f, size.height * 0.14f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(p.orbTwo.copy(alpha = orbAlpha * 0.85f), Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.50f),
                    radius = size.width * 0.56f
                ),
                radius = size.width * 0.56f,
                center = Offset(size.width * 0.88f, size.height * 0.50f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(p.orbThree.copy(alpha = orbAlpha * 0.72f), Color.Transparent),
                    center = Offset(size.width * 0.22f, size.height * 0.82f),
                    radius = size.width * 0.54f
                ),
                radius = size.width * 0.54f,
                center = Offset(size.width * 0.22f, size.height * 0.82f)
            )

            val ringAlpha = if (p.isPureDark) 0.12f else 0.22f
            drawCircle(
                color = p.orbOne.copy(alpha = ringAlpha),
                radius = size.width * 0.38f,
                center = Offset(size.width * 0.82f, size.height * 0.20f),
                style = Stroke(width = 1.6.dp.toPx())
            )
            drawCircle(
                color = p.orbThree.copy(alpha = ringAlpha),
                radius = size.width * 0.34f,
                center = Offset(size.width * 0.14f, size.height * 0.72f),
                style = Stroke(width = 1.6.dp.toPx())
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
                        if (p.isPureDark) Color(0x08FFFFFF) else p.glassSurface.copy(alpha = if (p.isDark) 0.08f else 0.55f)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(800f, 900f)
                )
            )
            .drawBehind {
                val sheen = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(size.width * 0.65f, 0f)
                    lineTo(size.width * 0.28f, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(
                    path = sheen,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (p.isDark) (if (p.isPureDark) 0.09f else 0.16f) else 0.50f),
                            Color.Transparent
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(size.width * 0.55f, size.height * 0.75f)
                    )
                )
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = if (p.isDark) 0.55f else 0.98f),
                            Color.Transparent
                        )
                    ),
                    start = Offset(size.width * 0.10f, 1.5f),
                    end = Offset(size.width * 0.90f, 1.5f),
                    strokeWidth = 2.0f
                )
            }
            .border(
                width = 1.2.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        p.glassRimTop.copy(alpha = if (p.isPureDark) 0.55f else 0.90f),
                        rimAccent.copy(alpha = 0.50f),
                        Color.White.copy(alpha = if (p.isDark) 0.08f else 0.45f),
                        rimAccent.copy(alpha = 0.65f)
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
    val topBg = when {
        isDanger -> p.danger.copy(alpha = if (p.isDark) 0.36f else 0.22f)
        isPrimary -> p.primary.copy(alpha = if (p.isDark) 0.34f else 0.24f)
        else -> p.glassHighlight
    }
    val bottomBg = when {
        isDanger -> p.danger.copy(alpha = if (p.isDark) 0.14f else 0.10f)
        isPrimary -> p.primary.copy(alpha = if (p.isDark) 0.14f else 0.10f)
        else -> p.glassSurface
    }
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            p.glassRimTop.copy(alpha = 0.80f),
            when {
                isDanger -> p.danger.copy(alpha = 0.85f)
                isPrimary -> p.primary.copy(alpha = 0.85f)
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
                            Color.White.copy(alpha = if (p.isDark) 0.18f else 0.55f),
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
                when {
                    isDanger -> if (p.isDark) Color.White else p.danger
                    isPrimary -> if (p.isDark) Color.White else p.primary
                    else -> p.textPrimary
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
                p.primary.copy(alpha = if (p.isDark) 0.42f else 0.26f),
                p.primary.copy(alpha = if (p.isDark) 0.20f else 0.14f)
            )
        )
    } else {
        Brush.verticalGradient(listOf(p.glassSurfaceStrong, p.glassSurface))
    }
    val borderBrush = if (selected) {
        Brush.linearGradient(listOf(p.glassRimTop, p.primary))
    } else {
        Brush.linearGradient(listOf(p.glassRimTop.copy(alpha = 0.55f), p.glassBorder.copy(alpha = 0.45f)))
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (p.isDark) 0.14f else 0.48f),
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
                p.textPrimary.copy(alpha = 0.90f)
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
            .background(color.copy(alpha = 0.16f))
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
