package com.nansu.tvnansu.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.nansu.tvnansu.data.LiveTheme
import com.nansu.tvnansu.data.ThemeSummary
import com.nansu.tvnansu.data.db.CategoryEntity
import com.nansu.tvnansu.data.db.ChannelEntity
import com.nansu.tvnansu.data.db.Kind
import com.nansu.tvnansu.ui.LocalRepository
import com.nansu.tvnansu.ui.components.AmbientBackdrop
import com.nansu.tvnansu.ui.components.CardShape
import com.nansu.tvnansu.ui.components.ChannelArt
import com.nansu.tvnansu.ui.components.EmptyState
import com.nansu.tvnansu.ui.components.FocusGlow
import com.nansu.tvnansu.ui.components.Glass
import com.nansu.tvnansu.ui.components.LoadingView
import com.nansu.tvnansu.ui.components.PillShape
import com.nansu.tvnansu.ui.components.glass
import com.nansu.tvnansu.ui.nav.LocalNavigator
import com.nansu.tvnansu.ui.rememberActions
import com.nansu.tvnansu.ui.theme.Palette
import com.nansu.tvnansu.ui.theme.Type
import kotlinx.coroutines.delay

private const val PICK_RECENT = "__recent"
private const val PICK_ALL = "__all"
private const val PICK_THEME = "theme:"

/**
 * Choosing a channel for Mis canales: the lists on the left, their channels on
 * the right. OK on a channel adds it and goes back to the place it fills.
 */
@Composable
fun PickChannelScreen() {
    val repo = LocalRepository.current
    val actions = rememberActions()
    val nav = LocalNavigator.current
    val pid by repo.activeId.collectAsState()
    val version by repo.dataVersion.collectAsState()
    val favUids by remember(pid) { repo.favoriteUids(pid) }.collectAsState(initial = emptyList())
    val mine = remember(favUids) { favUids.toHashSet() }
    var busy by remember { mutableStateOf(false) }

    val categories by produceState<List<CategoryEntity>?>(null, pid, version) {
        value = repo.dao.categories(pid, Kind.LIVE.name)
    }
    val themes by produceState(emptyList<ThemeSummary>(), pid, version) {
        value = repo.liveThemes(pid)
    }
    var selected by rememberSaveable { mutableStateOf(PICK_ALL) }
    var pending by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(pending) {
        val p = pending ?: return@LaunchedEffect
        delay(350)
        selected = p
    }
    val channels by produceState<List<ChannelEntity>?>(null, pid, selected, version) {
        val sel = selected
        value = null
        value = when {
            sel == PICK_RECENT -> repo.channelsByIds(pid, repo.recentsOf(pid, 60).map { it.remoteId })
            sel == PICK_ALL -> repo.dao.allChannels(pid, 8000)
            sel.startsWith(PICK_THEME) ->
                LiveTheme.fromKey(sel.removePrefix(PICK_THEME))?.let { repo.channelsOfTheme(pid, it) } ?: emptyList()
            else -> repo.dao.channelsIn(pid, sel)
        }
    }
    val firstChannel = remember { FocusRequester() }
    var initialDone by rememberSaveable { mutableStateOf(false) }
    // Focus starts on the first channel; the grid may need a moment to be composed.
    var gridHasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(channels) {
        if (initialDone || channels.isNullOrEmpty()) return@LaunchedEffect
        delay(100)
        for (attempt in 0 until 15) {
            runCatching { firstChannel.requestFocus() }
            delay(120)
            if (gridHasFocus) break
            delay(150)
        }
        initialDone = true
    }

    val cats = categories
    Box(Modifier.fillMaxSize()) {
        AmbientBackdrop(null)
        Column(Modifier.fillMaxSize().padding(start = 56.dp, end = 48.dp, top = 30.dp)) {
            Text("Añadir a Mis canales", style = Type.Display, color = Palette.Text)
            Spacer(Modifier.height(4.dp))
            Text(
                "Elige una lista y pulsa OK sobre un canal. Para quitar uno de Mis canales, mantén pulsado OK sobre él.",
                style = Type.Body,
                color = Palette.TextDim,
            )
            Spacer(Modifier.height(18.dp))
            if (cats == null) {
                LoadingView()
                return@Column
            }
            val lists = listOf(PICK_ALL to "Todos", PICK_RECENT to "Recientes") +
                themes.map { (PICK_THEME + it.theme.name) to it.theme.title } +
                cats.map { it.remoteId to it.name }
            Row(Modifier.fillMaxSize()) {
                // Lists.
                LazyColumn(
                    modifier = Modifier
                        .width(230.dp)
                        .fillMaxHeight()
                        .glass(RoundedCornerShape(18.dp))
                        .focusRestorer(),
                    contentPadding = PaddingValues(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(lists, key = { it.first }) { (id, name) ->
                        ListEntry(
                            name = name,
                            selected = id == selected,
                            onFocus = { pending = id },
                            onClick = { pending = null; selected = id },
                        )
                    }
                }
                Spacer(Modifier.width(24.dp))
                // Channels.
                val list = channels
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    when {
                        list == null -> LoadingView()
                        list.isEmpty() -> EmptyState(title = "Esta lista no tiene canales")
                        else -> LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            modifier = Modifier
                                .fillMaxSize()
                                .onFocusChanged { gridHasFocus = it.hasFocus }
                                .focusRestorer(),
                            contentPadding = PaddingValues(top = 10.dp, bottom = 40.dp, start = 10.dp, end = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            itemsIndexed(list, key = { _, c -> c.id }) { i, c ->
                                PickCard(
                                    channel = c,
                                    isMine = repo.uid(pid, Kind.LIVE, c.remoteId) in mine,
                                    onClick = {
                                        if (busy) return@PickCard
                                        busy = true
                                        actions.addMyChannel(c.remoteId, c.name, c.logo) { nav.pop() }
                                    },
                                    modifier = if (i == 0) Modifier.focusRequester(firstChannel) else Modifier,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ListEntry(name: String, selected: Boolean, onFocus: () -> Unit, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .onFocusChanged { if (it.isFocused) onFocus() },
        shape = ClickableSurfaceDefaults.shape(shape = PillShape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Glass.FillStrong else Color.Transparent,
            contentColor = if (selected) Palette.Text else Palette.TextDim,
            focusedContainerColor = Palette.Focus,
            focusedContentColor = Color(0xFF0B0B0E),
        ),
    ) {
        Text(
            name,
            style = Type.Section,
            color = LocalContentColor.current,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(horizontal = 16.dp),
        )
    }
}

@Composable
private fun PickCard(channel: ChannelEntity, isMine: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column {
        Surface(
            onClick = onClick,
            modifier = modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
            shape = ClickableSurfaceDefaults.shape(shape = CardShape),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(border = BorderStroke(2.dp, Palette.Focus), shape = CardShape)
            ),
            glow = ClickableSurfaceDefaults.glow(focusedGlow = FocusGlow),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Palette.Surface,
                focusedContainerColor = Palette.Surface2,
            ),
        ) {
            ChannelArt(channel = channel, modifier = Modifier.fillMaxSize(), showAge = false)
            if (isMine) {
                // Already in Mis canales.
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Palette.Accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("✓", style = Type.Label, color = Color.White)
                }
            }
        }
        Text(
            channel.name,
            style = Type.Label,
            color = Palette.TextDim,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp, start = 2.dp),
        )
    }
}
