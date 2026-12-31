package com.yuva.attendance.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val BrandIndigo = Color(0xFF4B3AC4)
val BrandViolet = Color(0xFF7B6EF6)
val BrandAmber = Color(0xFFF5A623)
val BrandEmerald = Color(0xFF16A34A)
val BrandCrimson = Color(0xFFDC2626)
val BrandSky = Color(0xFF0EA5E9)

private val YuvaLightColors = lightColorScheme(
    primary = BrandIndigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6E1FF),
    onPrimaryContainer = Color(0xFF1E1463),
    secondary = BrandViolet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEDE9FE),
    onSecondaryContainer = Color(0xFF281E5C),
    tertiary = BrandAmber,
    onTertiary = Color(0xFF2B1A00),
    background = Color(0xFFF4F3FA),
    onBackground = Color(0xFF1C1732),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1C1732),
    surfaceVariant = Color(0xFFECEAF5),
    onSurfaceVariant = Color(0xFF5A5470),
    outline = Color(0xFFD5D0E6),
    error = BrandCrimson,
    onError = Color.White
)

private val YuvaDarkColors = darkColorScheme(
    primary = Color(0xFF9C90FF),
    onPrimary = Color(0xFF1E1463),
    primaryContainer = Color(0xFF35288C),
    onPrimaryContainer = Color(0xFFE6E1FF),
    secondary = Color(0xFFB3A9FF),
    onSecondary = Color(0xFF21174E),
    secondaryContainer = Color(0xFF2E2656),
    onSecondaryContainer = Color(0xFFEDE9FE),
    tertiary = BrandAmber,
    onTertiary = Color(0xFF2B1A00),
    background = Color(0xFF100E1B),
    onBackground = Color(0xFFF1EFFA),
    surface = Color(0xFF1A1728),
    onSurface = Color(0xFFF1EFFA),
    surfaceVariant = Color(0xFF262238),
    onSurfaceVariant = Color(0xFFB8B2CF),
    outline = Color(0xFF3E3859),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF3A0000)
)

private val YuvaTypography = Typography(
    headlineLarge = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp),
    headlineMedium = TextStyle(fontSize = 23.sp, fontWeight = FontWeight.Bold, lineHeight = 29.sp),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold, lineHeight = 25.sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, lineHeight = 18.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 14.sp)
)

private val YuvaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun YuvaTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) YuvaDarkColors else YuvaLightColors,
        typography = YuvaTypography,
        shapes = YuvaShapes,
        content = content
    )
}
