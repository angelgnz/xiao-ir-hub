package com.xiaoir.hub.ui.theme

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

private val LightColors = lightColorScheme(
  primary = Color(0xFF0D6EFD),
  onPrimary = Color.White,
  primaryContainer = Color(0xFFD6E4FF),
  onPrimaryContainer = Color(0xFF001B3E),
  secondary = Color(0xFF334155),
  onSecondary = Color.White,
  background = Color(0xFFF4F6F9),
  surface = Color(0xFFFFFFFF),
  surfaceVariant = Color(0xFFE9EEF5),
  error = Color(0xFFDC2626)
)

private val DarkColors = darkColorScheme(
  primary = Color(0xFF38BDF8),
  onPrimary = Color(0xFF062133),
  primaryContainer = Color(0xFF0B3B59),
  onPrimaryContainer = Color(0xFFD0EEFF),
  secondary = Color(0xFF94A3B8),
  onSecondary = Color(0xFF0F172A),
  background = Color(0xFF0F131A),
  surface = Color(0xFF181E28),
  surfaceVariant = Color(0xFF222A38),
  error = Color(0xFFF87171)
)

@Composable
fun XiaoIrTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit
) {
  val context = LocalContext.current
  val colors = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
      if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    darkTheme -> DarkColors
    else -> LightColors
  }

  MaterialTheme(
    colorScheme = colors,
    content = content
  )
}
