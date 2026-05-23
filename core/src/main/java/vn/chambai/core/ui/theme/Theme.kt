package vn.chambai.core.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val BrandPrimary = Color(0xFF0066CC)
private val BrandPrimaryDark = Color(0xFF004C99)
private val BrandAccent = Color(0xFFFF6B35)

private val LightScheme = lightColorScheme(
    primary = BrandPrimary,
    onPrimary = Color.White,
    secondary = BrandAccent,
    onSecondary = Color.White,
    background = Color(0xFFF7F9FC),
    surface = Color.White,
    onSurface = Color(0xFF1A1A1A)
)

private val DarkScheme = darkColorScheme(
    primary = BrandPrimary,
    onPrimary = Color.White,
    secondary = BrandAccent,
    onSecondary = Color.White,
    background = Color(0xFF101012),
    surface = Color(0xFF1A1A1F),
    onSurface = Color(0xFFEAEAEA)
)

@Composable
fun ChamBaiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false, // off — keep brand identity consistent
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }

        darkTheme -> DarkScheme
        else -> LightScheme
    }

    // Status bar styling is handled via enableEdgeToEdge() on the activity.
    // The primary-coloured TopAppBar in each screen draws over the inset
    // area, so we don't need to tint window.statusBarColor manually.
    MaterialTheme(colorScheme = colorScheme, content = content)
}
