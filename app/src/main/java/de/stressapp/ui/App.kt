package de.stressapp.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

private enum class TabItem(val screen: Screen.Tab, val label: String, val icon: ImageVector) {
    TODAY(Screen.Home, "Heute", Icons.Today),
    SKILLS(Screen.Skills, "Skills", Icons.Skills),
    OPTIONS(Screen.Options, "Einstellungen", Icons.Options),
}

@Composable
fun App(vm: AppViewModel) {
    val screen by vm.screen.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val canGoBack by vm.canGoBack.collectAsStateWithLifecycle()
    BackHandler(canGoBack) { vm.back() }
    // Uhrzeit und offene Nachfrage auf der Startseite aktuell halten.
    LaunchedEffect(screen) { while (screen is Screen.Tab) { delay(60_000); vm.refresh() } }

    Surface(color = MaterialTheme.colorScheme.background) {
        // Jeder Bildschirm beginnt oben, auch wenn der vorige gescrollt war.
        key(screen::class, (screen as? Screen.Chain)?.skillId) { Content(screen, state, vm) }
    }
}

/** Drei Beschriftungen teilen sich die Breite, deshalb wachsen sie nur bis zum 1,3-Fachen mit. */
@Composable
private fun TabLabel(text: String) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.3f))) { Text(text, maxLines = 1) }
}

@Composable
private fun Content(screen: Screen, state: UiState, vm: AppViewModel) = when (screen) {
    Screen.Loading -> Box(Modifier)
    Screen.Welcome -> WelcomeScreen(state, vm::finishWelcome)
    is Screen.Tab -> Column {
        val insets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        Box(Modifier.weight(1f)) {
            when (screen) {
                Screen.Home -> HomeScreen(state, vm, insets)
                Screen.Skills -> SkillsScreen(state, vm, insets)
                Screen.Options -> OptionsScreen(state, vm, insets)
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        NavigationBar(containerColor = MaterialTheme.colorScheme.background) {
            TabItem.entries.forEach { tab ->
                NavigationBarItem(
                    selected = tab.screen == screen, onClick = { vm.selectTab(tab.screen) },
                    icon = { Icon(tab.icon, null) }, label = { TabLabel(tab.label) },
                )
            }
        }
    }
    is Screen.Saved -> SavedScreen(screen, state, vm)
    is Screen.ChangeStress -> ChangeStressScreen(vm)
    is Screen.Suggest -> SuggestScreen(screen, state, vm)
    is Screen.Chain -> ChainScreen(screen, vm)
    is Screen.Caution -> CautionScreen(screen, vm)
    is Screen.Player -> ExerciseTheme { PlayerScreen(screen, state.settings.sound, vm) }
    is Screen.AfterChain -> AfterChainScreen(screen, vm)
    is Screen.Waiting -> WaitingScreen(screen, vm)
    is Screen.After -> AfterScreen(screen, vm)
    is Screen.Practiced -> PracticedScreen(screen, vm)
    is Screen.Closing -> ClosingScreen(screen, state, vm)
    is Screen.ModuleList -> ModuleScreen(screen, state, vm)
    is Screen.SkillDetail -> SkillScreen(screen, state, vm)
    Screen.ChainView -> ChainViewScreen(state, vm)
    Screen.ChainEdit -> ChainEditScreen(state, vm)
    Screen.LanguageTest -> LanguageTestScreen(vm::back)
}
