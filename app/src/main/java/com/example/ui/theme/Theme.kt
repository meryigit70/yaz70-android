package com.example.ui.theme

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

private val Yaz70LightColorScheme =
  lightColorScheme(
    primary = CloudBluePrimary,
    onPrimary = Color.White,
    primaryContainer = CloudBlueContainer,
    onPrimaryContainer = CloudBlueOnContainer,
    secondary = SkyAccent,
    onSecondary = Color.White,
    secondaryContainer = SkyAccentContainer,
    onSecondaryContainer = SkyAccentOnContainer,
    background = IceBackground,
    onBackground = InkNavy,
    surface = PureWhiteSurface,
    onSurface = InkNavy,
    surfaceVariant = SoftBlueSurfaceVariant,
    onSurfaceVariant = SlateBlueText,
    outline = IceOutline,
    outlineVariant = Color(0xFFE3EEF9),
  )

private val Yaz70DarkColorScheme =
  darkColorScheme(
    primary = DarkCloudBluePrimary,
    onPrimary = DarkCloudBlueOnPrimary,
    primaryContainer = DarkCloudBlueContainer,
    onPrimaryContainer = DarkCloudBlueOnContainer,
    secondary = Color(0xFF6DD2FF),
    onSecondary = Color(0xFF003549),
    secondaryContainer = Color(0xFF004D69),
    onSecondaryContainer = Color(0xFFC2ECFF),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = Color(0xFF1F3350),
  )

@Composable
fun Yaz70Theme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }
      darkTheme -> Yaz70DarkColorScheme
      else -> Yaz70LightColorScheme
    }

  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
