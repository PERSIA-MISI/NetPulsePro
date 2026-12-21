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

// تم ۱: شیشه ای نئونی شفاف (پس زمینه کیهانی با هاله های زنده فیروزه ای و سرخابی)
private fun neonDarkPalette() = GlassPalette(
    bgTop = Color(0xFF030512),
    bgMid = Color(0xFF0A0D2B),
    bgBottom = Color(0xFF1A0736),
    orbOne = Color(0xDD00E5FF),
    orbTwo = Color(0xDDF026B8),
    orbThree = Color(0xCC6366F1),
    glassSurface = Color(0x0DFFFFFF),
    glassSurfaceStrong = Color(0x1EFFFFFF),
    glassHighlight = Color(0x2EFFFFFF),
    glassRimTop = Color(0xCCFFFFFF),
    glassBorder = Color(0x7038BDF8),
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
    bgTop = Color(0xFF93C5FD),
    bgMid = Color(0xFFD8B4FE),
    bgBottom = Color(0xFFF9A8D4),
    orbOne = Color(0xDD0284C7),
    orbTwo = Color(0xDDEC4899),
    orbThree = Color(0xCC6366F1),
    glassSurface = Color(0x36FFFFFF),
    glassSurfaceStrong = Color(0x66FFFFFF),
    glassHighlight = Color(0xB8FFFFFF),
    glassRimTop = Color(0xFFFFFFFF),
    glassBorder = Color(0xDDFFFFFF),
    primary = Color(0xFF0369A1),
    secondary = Color(0xFF7E22CE),
    success = Color(0xFF047857),
    warning = Color(0xFFB45309),
    danger = Color(0xFFBE123C),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF1E293B),
    isDark = false
)

// تم ۲: کریستال زمردی-طلایی شفاف (سبز زمردی عمیق با انعکاس طلایی)
private fun crystalDarkPalette() = GlassPalette(
    bgTop = Color(0xFF02110F),
    bgMid = Color(0xFF06231E),
    bgBottom = Color(0xFF1E1404),
    orbOne = Color(0xDD10B981),
    orbTwo = Color(0xDDF59E0B),
    orbThree = Color(0xCC06B6D4),
    glassSurface = Color(0x0CFFFFFF),
    glassSurfaceStrong = Color(0x1CFFFFFF),
    glassHighlight = Color(0x2CFFFBEB),
    glassRimTop = Color(0xCCFEF3C7),
    glassBorder = Color(0x7034D399),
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
    bgTop = Color(0xFF6EE7B7),
    bgMid = Color(0xFFFDE68A),
    bgBottom = Color(0xFF99F6E4),
    orbOne = Color(0xDD059669),
    orbTwo = Color(0xDDD97706),
    orbThree = Color(0xCC0D9488),
    glassSurface = Color(0x38FFFFFF),
    glassSurfaceStrong = Color(0x68FFFFFF),
    glassHighlight = Color(0xBEFFFFFF),
    glassRimTop = Color(0xFFFFFFFF),
    glassBorder = Color(0xDDFFFFFF),
    primary = Color(0xFF065F46),
    secondary = Color(0xFF92400E),
    success = Color(0xFF047857),
    warning = Color(0xFFB45309),
    danger = Color(0xFFB91C1C),
    textPrimary = Color(0xFF052E16),
    textSecondary = Color(0xFF1F2937),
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
        // اشکال نوری واضح، حلقه های درخشان و پرتوهای مورب پشت شیشه برای نمایش واقعی شفافیت کارت ها
        Canvas(modifier = Modifier.fillMaxSize()) {
            // گوی نوری بالا چپ
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(p.orbOne.copy(alpha = 0.65f), p.orbOne.copy(alpha = 0.18f), Color.Transparent),
                    center = Offset(size.width * 0.16f, size.height * 0.14f),
                    radius = size.width * 0.52f
                ),
                radius = size.width * 0.52f,
                center = Offset(size.width * 0.16f, size.height * 0.14f)
            )
            // گوی نوری میانی راست
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(p.orbTwo.copy(alpha = 0.62f), p.orbTwo.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.86f, size.height * 0.44f),
                    radius = size.width * 0.56f
                ),
                radius = size.width * 0.56f,
                center = Offset(size.width * 0.86f, size.height * 0.44f)
            )
            // گوی نوری پایین چپ
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(p.orbThree.copy(alpha = 0.58f), p.orbThree.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(size.width * 0.24f, size.height * 0.78f),
                    radius = size.width * 0.54f
                ),
                radius = size.width * 0.54f,
                center = Offset(size.width * 0.24f, size.height * 0.78f)
            )

            // حلقه های هندسی شفاف پشت کارت ها (باعث می شود شفافیت شیشه ای کارت ها کاملاً به چشم بیاید)
            drawCircle(
                color = p.orbOne.copy(alpha = 0.32f),
                radius = size.width * 0.34f,
                center = Offset(size.width * 0.82f, size.height * 0.18f),
                style = Stroke(width = 3.dp.toPx())
            )
            drawCircle(
                color = p.orbTwo.copy(alpha = 0.28f),
                radius = size.width * 0.28f,
                center = Offset(size.width * 0.15f, size.height * 0.52f),
                style = Stroke(width = 2.5.dp.toPx())
            )
            drawCircle(
                color = p.orbThree.copy(alpha = 0.30f),
                radius = size.width * 0.36f,
                center = Offset(size.width * 0.75f, size.height * 0.82f),
                style = Stroke(width = 2.5.dp.toPx())
            )

            // پرتوهای نوری مورب برای عمق کریستالی
            drawLine(
                brush = Brush.linearGradient(
                    listOf(Color.Transparent, p.orbOne.copy(alpha = 0.28f), Color.Transparent)
                ),
                start = Offset(0f, size.height * 0.28f),
                end = Offset(size.width, size.height * 0.08f),
                strokeWidth = 36.dp.toPx()
            )
            drawLine(
                brush = Brush.linearGradient(
                    listOf(Color.Transparent, p.orbTwo.copy(alpha = 0.24f), Color.Transparent)
                ),
                start = Offset(0f, size.height * 0.72f),
                end = Offset(size.width, size.height * 0.50f),
                strokeWidth = 42.dp.toPx()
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
                        Color.Transparent,
                        (accentColor ?: p.primary).copy(alpha = if (p.isDark) 0.10f else 0.08f)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(900f, 900f)
                )
            )
            .drawBehind {
                // لایه براقیت و انعکاس مورب نور روی شیشه (مثل شیشه واقعی)
                val sheen = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(size.width * 0.72f, 0f)
                    lineTo(size.width * 0.34f, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(
                    path = sheen,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (p.isDark) 0.16f else 0.42f),
                            Color.White.copy(alpha = if (p.isDark) 0.03f else 0.08f),
                            Color.Transparent
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(size.width * 0.6f, size.height * 0.8f)
                    )
                )
                // نوار انعکاس ظریف در لبه بالایی شیشه
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = if (p.isDark) 0.65f else 0.95f),
                            Color.Transparent
                        )
                    ),
                    start = Offset(size.width * 0.12f, 1.5f),
                    end = Offset(size.width * 0.88f, 1.5f),
                    strokeWidth = 2.2f
                )
            }
            .border(
                width = 1.4.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        p.glassRimTop,
                        rimAccent.copy(alpha = 0.45f),
                        Color.White.copy(alpha = if (p.isDark) 0.10f else 0.38f),
                        rimAccent.copy(alpha = 0.78f)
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
        isDanger -> p.danger.copy(alpha = if (p.isDark) 0.36f else 0.28f)
        isPrimary -> p.primary.copy(alpha = if (p.isDark) 0.34f else 0.26f)
        else -> p.glassHighlight
    }
    val bottomBg = when {
        isDanger -> p.danger.copy(alpha = if (p.isDark) 0.10f else 0.08f)
        isPrimary -> p.secondary.copy(alpha = if (p.isDark) 0.14f else 0.10f)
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
            .drawBehind {
                // انعکاس شیشه ای در نیمه بالایی دکمه
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (p.isDark) 0.24f else 0.55f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = size.height * 0.52f
                    )
                )
            }
            .border(1.4.dp, borderBrush, shape)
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
                p.primary.copy(alpha = if (p.isDark) 0.42f else 0.30f),
                p.secondary.copy(alpha = if (p.isDark) 0.28f else 0.18f)
            )
        )
    } else {
        Brush.verticalGradient(listOf(p.glassSurfaceStrong, p.glassSurface))
    }
    val borderBrush = if (selected) {
        Brush.linearGradient(listOf(p.glassRimTop, p.primary))
    } else {
        Brush.linearGradient(listOf(p.glassRimTop.copy(alpha = 0.60f), p.glassBorder.copy(alpha = 0.35f)))
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (p.isDark) 0.18f else 0.45f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = size.height * 0.48f
                    )
                )
            }
            .border(1.2.dp, borderBrush, shape)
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
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .clip(shape)
            .background(color.copy(alpha = 0.20f))
            .border(1.1.dp, color.copy(alpha = 0.78f), shape)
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
