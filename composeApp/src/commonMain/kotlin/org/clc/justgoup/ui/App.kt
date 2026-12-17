package org.clc.justgoup.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.clc.justgoup.ui.theme.BoulderTheme
import org.clc.justgoup.ui.theme.ThemeMode
import androidx.compose.ui.tooling.preview.Preview
import org.clc.justgoup.climbingSession.BoulderSessionStorage
import org.koin.compose.koinInject

@Composable
@Preview
fun App() {
    var themeMode by remember { mutableStateOf(ThemeMode.SYSTEM) }
    val sessionStorage = koinInject<BoulderSessionStorage>()

    LaunchedEffect(sessionStorage) {
        sessionStorage.start()
    }

    BoulderTheme(themeMode = themeMode) {
        AppNavHost(
            currentTheme = themeMode,
            onChangeTheme = { mode -> themeMode = mode }
        )
    }
}
