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

// تم ۱: شیشه ای صورتی (حالت شب - رز مخملی عمیق با شیشه صورتی درخشان)
private fun pinkGlassDarkPalette() = GlassPalette(
    bgTop = Color(0xFF1A0613),
    bgMid = Color(0xFF310C25),
    bgBottom = Color(0xFF150410),
    glowOne = Color(0x68F472B6),
    glowTwo = Color(0x52EC4899),
    glassSurface = Color(0x18FFFFFF),
    glassSurfaceStrong = Color(0x2CFFFFFF),
    glassHighlight = Color(0x3CFFE4F2),
    glassRimTop = Color(0xD8FBCFE8),
    glassBorder = Color(0x78F472B6),
    badgeBacking = Color(0xCC1E0716),
    primary = Color(0xFFF472B6),
    secondary = Color(0xFFFB7185),
    success = Color(0xFF22C55E),
    warning = Color(0xFFFBBF24),
    danger = Color(0xFFFB7185),
    textPrimary = Color(0xFFFFF5FA),
    textSecondary = Color(0xFFFBCFE8),
    isDark = true,
    isPureDark = false
)

// تم ۱: شیشه ای صورتی (حالت روز - صورتی پاستلی شفاف و مدرن با کنتراست بالا)
private fun pinkGlassLightPalette() = GlassPalette(
    bgTop = Color(0xFFFCE7F3),
    bgMid = Color(0xFFFBCFE8),
    bgBottom = Color(0xFFFFF1F2),
    glowOne = Color(0x66F472B6),
    glowTwo = Color(0x55FB7185),
    glassSurface = Color(0x78FFFFFF),
    glassSurfaceStrong = Color(0xB2FFFFFF),
    glassHighlight = Color(0xEEFFFFFF),
    glassRimTop = Color(0xFFFFFFFF),
    glassBorder = Color(0xB3EC4899),
    badgeBacking = Color(0xEAFFFFFF),
    primary = Color(0xFFDB2777),
    secondary = Color(0xFFBE185D),
    success = Color(0xFF15803D),
    warning = Color(0xFFD97706),
    danger = Color(0xFFDC2626),
    textPrimary = Color(0xFF2A0819),
    textSecondary = Color(0xFF6B2145),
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
    primary = Color(0xFF38BDF
