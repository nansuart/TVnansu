package com.nansu.tvnansu.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import com.nansu.tvnansu.ui.components.CoverBox
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.nansu.tvnansu.data.LiveEvent
import com.nansu.tvnansu.data.LiveTheme
import com.nansu.tvnansu.data.NowNext
import com.nansu.tvnansu.data.ThemeSummary
import com.nansu.tvnansu.data.db.ChannelEntity
import com.nansu.tvnansu.data.db.Kind
import com.nansu.tvnansu.ui.Fmt
import com.nansu.tvnansu.ui.LocalEdge
import com.nansu.tvnansu.ui.LocalRepository
import com.nansu.tvnansu.ui.LocalTopInset
import com.nansu.tvnansu.ui.RevealScroll
import com.nansu.tvnansu.ui.keepAtTop
import com.nansu.tvnansu.ui.components.Skeleton
import kotlinx.coroutines.launch
import com.nansu.tvnansu.ui.components.CaptureImage
import com.nansu.tvnansu.ui.components.ChannelLogo
import com.nansu.tvnansu.ui.components.LiveChip
import com.nansu.tvnansu.ui.components.LivePreview
import com.nansu.tvnansu.ui.components.PillShape
import com.nansu.tvnansu.ui.components.ProgressLine
import com.nansu.tvnansu.ui.components.Shelf
import com.nansu.tvnansu.ui.components.rememberCapture
import com.nansu.tvnansu.ui.components.themeTint
import com.nansu.tvnansu.ui.focusMemory
import com.nansu.tvnansu.ui.nav.Dest
import com.nansu.tvnansu.ui.nav.LocalNavigator
import com.nansu.tvnansu.ui.rememberActions
import com.nansu.tvnansu.ui.rememberFocusMemory
import com.nansu.tvnansu.ui.theme.Palette
import com.nansu.tvnansu.ui.theme.Type
import kotlinx.coroutines.delay

/**
 * Canales: a clean menu. Mis canales on top (with empty places to fill), the guide
 * and the themes, what is on live right now, and the last channels watched.
 */
@Composable
fun LiveScreen() {
    val repo = LocalRepository.current
    val actions = rememberActions()
    val nav = LocalNavigator.current
    val memory = rememberFocusMemory()
    val pid by repo.activeId.collectAsState()
    val version by repo.dataVersion.collectAsState()
    val epgVersion by repo.epgVersion.collectAsState()
    val headerHidden = LocalHeaderHidden.current

    var minuteTick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            minuteTick++
        }
    }
    val events by produceState(repo.peek<List<LiveEvent>>(repo.memoKey("live", pid)) ?: emptyList(), pid, version, epgVersion, minuteTick) {
        value = repo.liveNowShared(pid)
    }
    val themesKey = repo.memoKey("themes", pid)
    val themes by produceState(repo.peek<List<ThemeSummary>>(themesKey) ?: emptyList(), pid, version) {
        value = repo.cached(themesKey) { repo.liveThemes(pid) }
    }
    val favorites by remember(pid) { repo.favorites(pid) }
        .collectAsState(initial = repo.peek("fav:$pid") ?: emptyList())
    // In the order they were added, so a new channel fills the next empty place.
    val liveFavIds = favorites.filter { it.kind == Kind.LIVE.name }.sortedBy { it.addedAt }.map { it.remoteId }.distinct()
    val favoriteChannels by produceState(repo.peek<List<ChannelEntity>>("home:mine:$pid") ?: emptyList(), pid, liveFavIds, version) {
        val found = repo.channelsByIds(pid, liveFavIds).associateBy { it.remoteId }
        value = liveFavIds.mapNotNull { found[it] }
        repo.store("home:mine:$pid", value)
    }
    val recentRefs by remember(pid) { repo.recentChannels(pid) }.collectAsState(initial = emptyList())
    val recentChannels by produceState(repo.peek<List<ChannelEntity>>("home:recent:$pid") ?: emptyList(), pid, recentRefs, version) {
        if (recentRefs.isEmpty() && value.isNotEmpty()) return@produceState
        value = repo.channelsByIds(pid, recentRefs.map { it.remoteId }.distinct())
        repo.store("home:recent:$pid", value)
    }
    // Sports and events first, then news.
    val liveNow = remember(events) {
        events.filter { it.label != "NOTICIAS" } + events.filter { it.label == "NOTICIAS" }
    }

    val listState = rememberLazyListState()
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 24 } }
    LaunchedEffect(scrolled) { headerHidden.value = scrolled }

    RevealScroll(top = 40.dp) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = LocalTopInset.current, bottom = 72.dp),
        ) {
            item(key = "fav") {
                MyChannelsShelf(
                    channels = favoriteChannels,
                    memory = memory,
                    cardWidth = 200.dp,
                )
            }
            item(key = "browse") {
                Shelf("Guía y temas") {
                    item(key = "guide") {
                        ThemeTile(
                            title = "Guía de programación",
                            subtitle = "Todos los canales, hora a hora",
                            colors = listOf(Color(0xFF3A3A46), Color(0xFF1C1C24)),
                            onClick = { nav.push(Dest.LiveGuide(null)) },
                            modifier = Modifier.focusMemory("theme:all", memory),
                        )
                    }
                    items(themes, key = { it.theme.name }) { t ->
                        ThemeTile(
                            title = t.theme.title,
                            subtitle = "${t.channelCount} canales",
                            colors = themeColors(t.theme),
                            onClick = { nav.push(Dest.LiveGuide(THEME_PREFIX + t.theme.name)) },
                            modifier = Modifier.focusMemory("theme:${t.theme.name}", memory),
                        )
                    }
                }
            }
            if (liveNow.isNotEmpty()) {
                item(key = "now") {
                    Shelf("En directo ahora", live = true, modifier = Modifier.animateItem()) {
                        items(liveNow, key = { "now:" + it.channel.remoteId }) { ev ->
                            com.nansu.tvnansu.ui.components.EventCard(
                                event = ev,
                                onClick = { actions.playChannels(liveNow.map { it.channel }, liveNow.indexOf(ev)) },
                                modifier = Modifier.focusMemory("lnow:${ev.channel.remoteId}", memory),
                            )
                        }
                    }
                }
            }
            if (recentChannels.isNotEmpty()) {
                item(key = "recent") {
                    Shelf("Últimos canales", modifier = Modifier.animateItem()) {
                        items(recentChannels, key = { "r:" + it.remoteId }) { c ->
                            ChannelCard(
                                c = c,
                                width = 176.dp,
                                showAge = true,
                                onClick = { actions.playChannels(recentChannels, recentChannels.indexOf(c)) },
                                onLongClick = { actions.toggleFavorite(Kind.LIVE, c.remoteId, c.name, c.logo) },
                                modifier = Modifier.focusMemory("lrec:${c.remoteId}", memory),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeTile(
    title: String,
    subtitle: String,
    colors: List<Color>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        onClick = onClick,
        modifier = modifier.size(width = 200.dp, height = 96.dp),
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(1.5.dp, Palette.Focus), shape = shape),
        ),
        glow = ClickableSurfaceDefaults.glow(focusedGlow = com.nansu.tvnansu.ui.components.FocusGlow),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Palette.Surface,
            contentColor = Color.White,
            focusedContainerColor = Palette.Surface2,
            focusedContentColor = Color.White,
        ),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(colors))
                .padding(14.dp)
        ) {
            Text(
                title,
                style = Type.Section.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
                color = Color.White,
                modifier = Modifier.align(Alignment.TopStart),
            )
            Text(
                subtitle,
                style = Type.Caption,
                color = Color.White.copy(alpha = 0.75f),
                modifier = Modifier.align(Alignment.BottomStart),
            )
        }
    }
}

private fun themeColors(t: LiveTheme): List<Color> = when (t) {
    LiveTheme.SPORTS -> listOf(Color(0xFF1F7A4A), Color(0xFF0F2E21))
    LiveTheme.NEWS -> listOf(Color(0xFF2A4C9C), Color(0xFF121D3D))
    LiveTheme.KIDS -> listOf(Color(0xFFE8752A), Color(0xFF5A2410))
    LiveTheme.MOVIES -> listOf(Color(0xFF7A2E8C), Color(0xFF2A0F33))
    LiveTheme.DOCS -> listOf(Color(0xFF1C7C7A), Color(0xFF0D2E2D))
    LiveTheme.MUSIC -> listOf(Color(0xFFC2307A), Color(0xFF3D0F28))
}
