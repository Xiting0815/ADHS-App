package de.stressapp.ui

import android.view.inputmethod.EditorInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** Die vier Bereiche, in der Reihenfolge der Knöpfe und beim Wischen. */
internal enum class TabItem(val screen: Screen.Tab, val label: String, val icon: ImageVector, val selected: ImageVector) {
    HOME(Screen.Home, "Heute", Icons.Home, Icons.HomeFilled),
    DIARY(Screen.Diary, "Tagebuch", Icons.Diary, Icons.Diary),
    SKILLS(Screen.Skills, "Skills", Icons.Skills, Icons.Skills),
    WEEK(Screen.Week, "Woche", Icons.Week, Icons.WeekFilled),
}

@Composable
fun App(vm: AppViewModel) {
    val screen by vm.screen.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val canGoBack by vm.canGoBack.collectAsStateWithLifecycle()
    // Liegt hier oben, damit die Bereiche nach einem Ablauf noch an derselben Stelle stehen.
    val pager = rememberPagerState { TabItem.entries.size }
    val scrolls = TabItem.entries.map { rememberScrollState() }

    BackHandler(canGoBack) { vm.back() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.keepDraft() }
    // Uhrzeit und offene Nachfrage auf der Startseite aktuell halten.
    LaunchedEffect(screen) { while (screen is Screen.Tab) { delay(60_000); vm.refresh() } }

    PrivateKeyboard {
        Surface(color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize()) {
                AnimatedContent(screen, label = "Bildschirm", contentKey = ::contentKey, transitionSpec = { change(initialState, targetState) }) {
                    if (it is Screen.Tab) Tabs(it, state, vm, pager, scrolls) else Overlay(it, state, vm)
                }
                Messages(vm, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = if (screen is Screen.Tab && screen != Screen.Diary) 88.dp else 156.dp))
            }
        }
    }
}

/** Gleicher Schlüssel heißt: derselbe Bildschirm, nur mit neuem Inhalt. Sonst beginnt er oben. */
private fun contentKey(screen: Screen): Any = when (screen) {
    is Screen.Tab -> "tabs"
    is Screen.AfterChain -> "nach ${screen.runId} ${screen.after != null}"
    else -> screen
}

private fun change(from: Screen, to: Screen) = when {
    from is Screen.Player || to is Screen.Player || from == Screen.Loading -> EnterTransition.None togetherWith ExitTransition.None
    from is Screen.Tab -> (slideInVertically(tween(220)) { it / 8 } + fadeIn(tween(180))) togetherWith fadeOut(tween(120))
    to is Screen.Tab -> fadeIn(tween(180)) togetherWith (slideOutVertically(tween(180)) { it / 8 } + fadeOut(tween(150)))
    else -> fadeIn(tween(180)) togetherWith fadeOut(tween(100))
}

@Composable
private fun Tabs(screen: Screen.Tab, state: UiState, vm: AppViewModel, pager: PagerState, scrolls: List<ScrollState>) = Column {
    val index = TabItem.entries.indexOfFirst { it.screen == screen }
    val current by rememberUpdatedState(index)
    val scope = rememberCoroutineScope()
    // Kommt man aus einem Ablauf zurück, steht der richtige Bereich sofort da, ohne Wischbewegung.
    remember(pager) { index.also { if (pager.currentPage != it) pager.requestScrollToPage(it) } }
    LaunchedEffect(index) { if (pager.settledPage != index) pager.animateScrollToPage(index) }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.drop(1).collect { if (it != current) vm.selectTab(TabItem.entries[it].screen) }
    }
    HorizontalPager(pager, Modifier.weight(1f)) { page ->
        when (TabItem.entries[page]) {
            TabItem.HOME -> HomeScreen(state, vm, scrolls[page])
            TabItem.DIARY -> DiaryScreen(state, vm, scrolls[page])
            TabItem.SKILLS -> SkillsScreen(state, vm, scrolls[page])
            TabItem.WEEK -> WeekScreen(state, vm, scrolls[page])
        }
    }
    Lines()
    NavigationBar(containerColor = MaterialTheme.colorScheme.background) {
        TabItem.entries.forEachIndexed { i, tab ->
            val open = tab == TabItem.DIARY && state.eveningDue
            NavigationBarItem(
                selected = i == index,
                // Noch ein Tipp auf den offenen Bereich führt nach ganz oben.
                onClick = { if (i == index) scope.launch { scrolls[i].animateScrollTo(0) } else vm.selectTab(tab.screen) },
                modifier = if (open) Modifier.semantics { contentDescription = "Abendkarte offen" } else Modifier,
                icon = {
                    Box {
                        Icon(if (i == index) tab.selected else tab.icon, null)
                        if (open) Box(Modifier.align(Alignment.TopEnd).offset(5.dp, (-3).dp).size(10.dp).background(LocalPalette.current.high, CircleShape))
                    }
                },
                label = { CappedFont(1.3f) { Text(tab.label, maxLines = 1) } },
            )
        }
    }
}

@Composable
private fun Overlay(screen: Screen, state: UiState, vm: AppViewModel) = when (screen) {
    Screen.Loading, is Screen.Tab -> Box(Modifier.fillMaxSize())
    Screen.Welcome -> IntroScreen(vm::finishWelcome)

    Screen.EnterStress -> EnterStressScreen(vm)
    is Screen.Question -> QuestionScreen(screen, state, vm)
    is Screen.Compare -> CompareScreen(screen, vm)
    is Screen.Note -> NoteScreen(screen, vm)
    is Screen.Reasons -> ReasonsScreen(screen, state, vm)
    is Screen.Mood -> MoodScreen(screen, vm)
    is Screen.Saved -> SavedScreen(screen, state, vm)
    is Screen.ChangeStress -> ChangeStressScreen(vm)
    is Screen.Suggest -> SuggestScreen(screen, state, vm)
    is Screen.Chain -> ChainScreen(screen, state, vm)
    is Screen.Caution -> CautionScreen(screen, vm)
    is Screen.Ready -> ReadyScreen(screen, vm)
    is Screen.Player -> ExerciseTheme { PlayerScreen(screen, state.settings.sound, vm) }
    is Screen.AfterChain -> AfterChainScreen(screen, state, vm)
    is Screen.Waiting -> WaitingScreen(screen, state, vm)
    is Screen.After -> AfterScreen(screen, state, vm)
    is Screen.Result -> ResultScreen(screen, vm)
    is Screen.Practiced -> PracticedScreen(screen, vm)
    is Screen.Closing -> ClosingScreen(screen, state, vm)

    is Screen.Write -> WriteScreen(screen, vm)
    is Screen.Understood -> UnderstoodScreen(screen, state, vm)
    is Screen.Evening -> EveningScreen(screen, state, vm)
    is Screen.Analysis -> AnalysisScreen(screen, state, vm)
    is Screen.AnalysisSaved -> AnalysisSavedScreen(screen, state, vm)

    is Screen.SkillDetail -> SkillScreen(screen, state, vm)
    Screen.ChainEdit -> ChainEditScreen(state, vm)
    Screen.Box -> BoxScreen(state, vm)
    is Screen.BoxThing -> ThingScreen(screen, state, vm)
    Screen.OwnThing -> OwnThingScreen(vm)
    Screen.LevelInfo -> LevelInfoScreen(state, vm)
    is Screen.EntryView -> EntryScreen(screen, state, vm)
    is Screen.AnalysisView -> AnalysisViewScreen(screen, state, vm)
    is Screen.PatternView -> PatternScreen(screen, state, vm)
    Screen.Options -> OptionsScreen(state, vm)
    Screen.Punctual -> PunctualScreen(state, vm)
    Screen.Intro -> IntroScreen(vm::close)
    Screen.LanguageTest -> LanguageTestScreen(vm::back)
}

@Composable
private fun Messages(vm: AppViewModel, modifier: Modifier) {
    val message by vm.message.collectAsStateWithLifecycle()
    val host = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        val m = message ?: return@LaunchedEffect
        val result = host.showSnackbar(m.text, if (m.undo) "Rückgängig" else null, duration = if (m.undo) SnackbarDuration.Long else SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) vm.undo()
        vm.messageShown()
    }
    SnackbarHost(host, modifier)
}

/** Bittet die Tastatur, aus Tagebuchtexten nichts zu lernen. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PrivateKeyboard(content: @Composable () -> Unit) = InterceptPlatformTextInput({ request, next ->
    next.startInputMethod(PlatformTextInputMethodRequest { info ->
        request.createInputConnection(info).also { info.imeOptions = info.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING }
    })
}, content)
