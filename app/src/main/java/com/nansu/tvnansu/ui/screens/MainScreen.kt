package com.nansu.tvnansu.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.nansu.tvnansu.data.SyncState
import com.nansu.tvnansu.ui.Fmt
import com.nansu.tvnansu.ui.LocalEdge
import com.nansu.tvnansu.ui.LocalRepository
import com.nansu.tvnansu.ui.LocalTopInset
import com.nansu.tvnansu.ui.components.AmbientBackdrop
import com.nansu.tvnansu.ui.components.Glass
import com.nansu.tvnansu.ui.components.LineIcon
import com.nansu.tvnansu.ui.components.LivePreviewHub
import com.nansu.tvnansu.ui.components.LogoFull
import com.nansu.tvnansu.ui.components.NavIcon
import com.nansu.tvnansu.ui.components.PillShape
import com.nansu.tvnansu.ui.components.ProfileAvatar
import com.nansu.tvnansu.ui.components.Spinner
import com.nansu.tvnansu.ui.components.ThumbnailTour
import com.nansu.tvnansu.ui.components.glass
import com.nansu.tvnansu.ui.nav.Dest
import com.nansu.tvnansu.ui.nav.LocalNavigator
import com.nansu.tvnansu.ui.theme.Palette
import com.nansu.tvnansu.ui.theme.Type
import com.nansu.tvnansu.ui.toast
import kotlinx.coroutines.delay

/** Sections of the top bar. The last two show as icons. */
enum class MainTab(val label: String, val icon: NavIcon, val iconOnly: Boolean = false) {
    HOME("Inicio", NavIcon.HOME),
    LIVE("Canales", NavIcon.LIVE),
    MOVIES("Películas", NavIcon.MOVIES),
    SERIES("Series", NavIcon.SERIES),
    SEARCH("Buscar", NavIcon.SEARCH, iconOnly = true),
    SETTINGS("Ajustes", NavIcon.SETTINGS, iconOnly = true),
}

/** Lets a screen inside Main jump to another section (e.g. Home → Canales). */
val LocalSelectTab = staticCompositionLocalOf<(MainTab) -> Unit> { {} }

/** Screens set it to true when they scroll down, so the top bar slides away. */
val LocalHeaderHidden = staticCompositionLocalOf<MutableState<Boolean>> { mutableStateOf(false) }

/** Artwork washed, blurred, behind the whole section (set by the screen in view). */
val LocalAmbient = staticCompositionLocalOf<MutableState<String?>> { mutableStateOf(null) }

private val CONTENT_EDGE = 56.dp
private val TOP_INSET = 84.dp

@Composable
fun MainScreen() {
    val context = LocalContext.current
    val repo = LocalRepository.current
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var focusedTab by remember { mutableIntStateOf(tabIndex) }
    var barHasFocus by remember { mutableStateOf(false) }
    var lastBack by remember { mutableLongStateOf(0L) }
    var initialFocusDone by rememberSaveable { mutableStateOf(false) }
    var pendingContentFocus by remember { mutableIntStateOf(0) }
    val tabRequesters = remember { MainTab.entries.map { FocusRequester() } }
    val contentRequester = remember { FocusRequester() }
    val tabHolder = rememberSaveableStateHolder()
    val reduceMotion = repo.prefs.reduceMotion
    val headerHidden = remember { mutableStateOf(false) }
    val ambient = remember { mutableStateOf<String?>(null) }

    // Change section once the user rests on a tab (or presses OK), so moving
    // across the bar doesn't load every screen on the way.
    LaunchedEffect(focusedTab) {
        if (focusedTab != tabIndex) {
            delay(420)
            tabIndex = focusedTab
        }
    }
    LaunchedEffect(tabIndex) {
        headerHidden.value = false
        ambient.value = null
    }

    // Live previews stop while the bar has focus.
    LaunchedEffect(barHasFocus) { LivePreviewHub.paused.value = barHasFocus }

    // Puts focus inside the section. Asking the content group first restores the last
    // card used there; when the group can't take it (nothing composed yet, or nothing
    // saved), focus goes to the current tab and moves down from it, like the remote would.
    var contentHasFocus by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    suspend fun focusContent(): Boolean {
        val req = runCatching { contentRequester.requestFocus() }
        delay(80)
        android.util.Log.d("NansuFocus", "group request ${req.exceptionOrNull()?.message ?: "ok"} -> content=$contentHasFocus bar=$barHasFocus")
        if (contentHasFocus) return true
        runCatching { tabRequesters[tabIndex].requestFocus() }
        delay(40)
        val moved = focusManager.moveFocus(FocusDirection.Down)
        delay(80)
        android.util.Log.d("NansuFocus", "moveDown=$moved -> content=$contentHasFocus bar=$barHasFocus")
        return contentHasFocus
    }

    // First launch: start inside Home's content, waiting for it to load if needed.
    LaunchedEffect(Unit) {
        if (!initialFocusDone) {
            delay(250)
            for (attempt in 0 until 12) {
                if (focusContent()) break
                delay(300)
            }
            initialFocusDone = true
        }
    }

    LaunchedEffect(pendingContentFocus) {
        if (pendingContentFocus == 0) return@LaunchedEffect
        delay(200)
        for (attempt in 0 until 6) {
            if (focusContent()) break
            delay(250)
        }
    }

    fun selectTab(t: MainTab) {
        focusedTab = t.ordinal
        tabIndex = t.ordinal
        pendingContentFocus++
    }

    BackHandler {
        when {
            !barHasFocus -> runCatching { tabRequesters[tabIndex].requestFocus() }
            tabIndex != 0 -> {
                focusedTab = 0
                tabIndex = 0
                runCatching { tabRequesters[0].requestFocus() }
            }
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBack < 2000) {
                    (context as? Activity)?.finish()
                } else {
                    lastBack = now
                    context.toast("Pulsa atrás otra vez para salir")
                }
            }
        }
    }

    val selectTabFn = remember { { t: MainTab -> selectTab(t) } }
    val tab = MainTab.entries[tabIndex]
    Box(Modifier.fillMaxSize()) {
        AmbientBackdrop(ambient.value)

        Box(Modifier.align(Alignment.BottomStart).padding(start = 4.dp, bottom = 4.dp)) {
            ThumbnailTour(
                enabled = repo.prefs.livePreview && repo.prefs.autoThumbs,
                candidates = { repo.thumbnailCandidates(repo.activeId.value) },
            )
        }

        CompositionLocalProvider(
            LocalEdge provides CONTENT_EDGE,
            LocalTopInset provides TOP_INSET,
            LocalSelectTab provides selectTabFn,
            LocalHeaderHidden provides headerHidden,
            LocalAmbient provides ambient,
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .onFocusChanged { contentHasFocus = it.hasFocus }
                    .focusRequester(contentRequester)
                    .focusRestorer()
                    .focusGroup()
            ) {
                tabHolder.SaveableStateProvider(tab.name) {
                    when (tab) {
                        MainTab.HOME -> HomeScreen()
                        MainTab.LIVE -> LiveScreen()
                        MainTab.MOVIES -> BrowseScreen(isSeries = false)
                        MainTab.SERIES -> BrowseScreen(isSeries = true)
                        MainTab.SEARCH -> SearchScreen()
                        MainTab.SETTINGS -> SettingsScreen()
                    }
                }
            }
        }

        // The bar hides while the screen is scrolled, and comes back as soon as it has focus.
        val hidden = headerHidden.value && !barHasFocus
        val shift by animateFloatAsState(if (hidden) 1f else 0f, tween(if (reduceMotion) 0 else 260), label = "bar")
        Box(
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = 1f - shift
                    translationY = -shift * 56.dp.toPx()
                }
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to Palette.Bg.copy(alpha = 0.78f),
                            0.55f to Palette.Bg.copy(alpha = 0.35f),
                            1f to Color.Transparent,
                        )
                    )
            )
            TopBar(
                current = tabIndex,
                requesters = tabRequesters,
                onFocusTab = { focusedTab = it },
                onClickTab = { selectTab(MainTab.entries[it]) },
                onFocusChanged = { barHasFocus = it },
                onDown = {
                    if (focusedTab != tabIndex) tabIndex = focusedTab
                    pendingContentFocus++
                },
            )
        }
    }
}

/**
 * Glass bar in the Apple TV style: the logo on the left, the sections in a
 * centred pill, the clock and profile on the right. The current section keeps
 * a soft filled pill; the one with focus turns white.
 */
@Composable
private fun TopBar(
    current: Int,
    requesters: List<FocusRequester>,
    onFocusTab: (Int) -> Unit,
    onClickTab: (Int) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onDown: () -> Unit,
) {
    val repo = LocalRepository.current
    val nav = LocalNavigator.current
    val profileId by repo.profileId.collectAsState()
    val profiles by repo.profiles.collectAsState(initial = emptyList())
    val profile = profiles.firstOrNull { it.id == profileId }
    val update by com.nansu.tvnansu.data.Updater.state.collectAsState()
    val updateWaiting = update is com.nansu.tvnansu.data.Updater.State.Available ||
        update is com.nansu.tvnansu.data.Updater.State.Ready

    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = CONTENT_EDGE, end = CONTENT_EDGE, top = 20.dp)
            .height(48.dp)
            .onFocusChanged { onFocusChanged(it.hasFocus) }
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
                    onDown()
                    true
                } else false
            }
            .focusRestorer()
            .focusGroup()
    ) {
        LogoFull(height = 20.dp, modifier = Modifier.align(Alignment.CenterStart))

        Row(
            Modifier
                .align(Alignment.Center)
                .glass(PillShape)
                .padding(PaddingValues(horizontal = 6.dp, vertical = 5.dp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MainTab.entries.forEachIndexed { i, t ->
                if (t == MainTab.SEARCH) {
                    Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(20.dp).background(Glass.Edge))
                }
                BarItem(
                    tab = t,
                    selected = i == current,
                    badge = t == MainTab.SETTINGS && updateWaiting,
                    modifier = Modifier
                        .focusRequester(requesters[i])
                        .onFocusChanged { if (it.isFocused) onFocusTab(i) },
                    onClick = { onClickTab(i) },
                )
                if (i < MainTab.entries.lastIndex) Spacer(Modifier.width(2.dp))
            }
        }

        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
            Status()
            if (profile != null) {
                Spacer(Modifier.width(14.dp))
                Surface(
                    onClick = { nav.push(Dest.Profiles) },
                    shape = ClickableSurfaceDefaults.shape(shape = PillShape),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.1f),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = Color.Transparent,
                        focusedContainerColor = Palette.Focus,
                    ),
                ) {
                    Box(Modifier.padding(3.dp)) { ProfileAvatar(profile.name, profile.avatar, 30.dp) }
                }
            }
        }
    }
}

@Composable
private fun BarItem(tab: MainTab, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, badge: Boolean = false) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(38.dp),
        shape = ClickableSurfaceDefaults.shape(shape = PillShape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Glass.FillStrong else Color.Transparent,
            contentColor = if (selected) Palette.Text else Palette.TextDim,
            focusedContainerColor = Palette.Focus,
            focusedContentColor = Color(0xFF0B0B0E),
        ),
    ) {
        val color = LocalContentColor.current
        Row(
            Modifier
                .align(Alignment.Center)
                .padding(horizontal = if (tab.iconOnly) 10.dp else 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (tab.iconOnly) {
                LineIcon(tab.icon, color, size = 19.dp)
            } else {
                Text(tab.label, style = Type.Section, color = color, maxLines = 1)
            }
        }
        if (badge) {
            // A new version is waiting in Ajustes.
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 6.dp)
                    .size(7.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(Palette.Accent)
            )
        }
    }
}

/** Sync progress (when there is any) and the clock. */
@Composable
private fun Status() {
    val repo = LocalRepository.current
    val sync by repo.syncState.collectAsState()
    val epg by repo.epgState.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(15_000)
        }
    }
    val running = (sync as? SyncState.Running)?.message ?: (epg as? SyncState.Running)?.message
    if (running != null) {
        // Only the spinner fits beside the centred pill; Ajustes shows the detail.
        Spinner(size = 16)
        Spacer(Modifier.width(14.dp))
    }
    Text(Fmt.clock(now), style = Type.Title, color = Palette.Text)
}
