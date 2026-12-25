package com.harputoglu.orhun.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.ripple.LocalRippleTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat
import com.harputoglu.orhun.ui.tv.LocalTvMode
import com.harputoglu.orhun.ui.tv.TvFocusIndication
import com.harputoglu.orhun.ui.tv.TvRippleTheme
import com.harputoglu.orhun.ui.tv.tvDpadKeys
import com.harputoglu.orhun.util.DeviceUtil

private val DarkColorScheme = darkColorScheme(
    primary = OrhunAccent,
    onPrimary = Color(0xFF00201C),
    secondary = OrhunSecondary,
    onSecondary = Color.White,
    tertiary = OrhunPrimary
)

private val LightColorScheme = lightColorScheme(
    primary = OrhunPrimary,
    onPrimary = Color.White,
    secondary = OrhunSecondary,
    onSecondary = Color.White,
    tertiary = OrhunAccent
)

@Composable
fun OrhunTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = true,
    // L'accueil TV a déjà sa propre mise à l'échelle 10-foot : ne pas l'agrandir deux fois.
    scaleForTv: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val view = LocalView.current
    val activity = view.context as? Activity
    if (activity != null && !view.isInEditMode) {
        SideEffect {
            val window = activity.window
            window.statusBarColor = colorScheme.primary.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    // Android TV : textes et commandes agrandis pour la lecture à distance.
    val isTelevision = remember(configuration.uiMode) { DeviceUtil.isAndroidTV(context) }
    val baseDensity = LocalDensity.current
    val tvDensity = remember(baseDensity, isTelevision, scaleForTv) {
        if (isTelevision && scaleForTv) {
            Density(baseDensity.density * 1.20f, baseDensity.fontScale * 1.15f)
        } else {
            baseDensity
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography
    ) {
        // En TV, chaque élément sélectionnable à la télécommande montre un focus net.
        CompositionLocalProvider(
            LocalTvMode provides isTelevision,
            LocalDensity provides tvDensity,
            LocalIndication provides if (isTelevision) TvFocusIndication else LocalIndication.current,
            LocalRippleTheme provides if (isTelevision) TvRippleTheme else LocalRippleTheme.current
        ) {
            if (isTelevision) {
                Box(modifier = Modifier.fillMaxSize().tvDpadKeys()) { content() }
            } else {
                content()
            }
        }
    }
}
