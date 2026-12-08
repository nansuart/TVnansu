package com.nansu.tvnansu.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.nansu.tvnansu.data.db.ChannelEntity
import com.nansu.tvnansu.data.db.FavoriteEntity
import com.nansu.tvnansu.data.db.Kind
import com.nansu.tvnansu.data.db.MovieEntity
import com.nansu.tvnansu.data.db.SeriesEntity
import com.nansu.tvnansu.ui.Fmt
import com.nansu.tvnansu.ui.LocalRepository
import com.nansu.tvnansu.ui.LocalTopInset
import com.nansu.tvnansu.ui.PivotScroll
import com.nansu.tvnansu.ui.RevealScroll
import com.nansu.tvnansu.ui.keepAtTop
import com.nansu.tvnansu.ui.components.ChannelArt
import com.nansu.tvnansu.ui.components.EmptySlotArt
import com.nansu.tvnansu.ui.components.EmptyState
import com.nansu.tvnansu.ui.components.FocusGlow
import com.nansu.tvnansu.ui.components.Glass
import com.nansu.tvnansu.ui.components.HeroData
import com.nansu.tvnansu.ui.components.MediaCard
import com.nansu.tvnansu.ui.components.Shelf
import com.nansu.tvnansu.ui.components.Skeleton
import com.nansu.tvnansu.ui.components.SkeletonShelf
import com.nansu.tvnansu.ui.components.cleanTitle
import com.nansu.tvnansu.ui.focusMemory
import com.nansu.tvnansu.ui.rememberActions
import com.nansu.tvnansu.ui.rememberFocusMemory
import com.nansu.tvnansu.ui.theme.Palette
import com.nansu.tvnansu.ui.theme.Type
import kotlinx.coroutines.delay

fun movieHero(m: MovieEntity) = HeroData(
    title = cleanTitle(m.name),
    image = m.backdrop ?: m.poster,
    wide = m.backdrop != null,
    meta = metaLine(m.year, m.rating, null),
    description = m.plot,
    eyebrow = "PELÍCULA",
)

fun seriesHero(s: SeriesEntity) = HeroData(
    title = cleanTitle(s.name),
    image = s.backdrop ?: s.poster,
    wide = s.backdrop != null,
    meta = metaLine(s.year, s.rating, s.genre),
    description = s.plot,
    eyebrow = "SERIE",
)

fun metaLine(year: String?, rating: Float, genre: String?): String =
    listOfNotNull(
        year?.takeIf { it.isNotBlank() },
        if (rating > 0f) "★ " + String.format("%.1f", rating) else null,
        genre?.takeIf { it.isNotBlank() },
    ).joinToString("  ·  ")

/** One page of the hero carousel: a movie or a series. */
private data class Slide(
    val key: String,
    val kind: Kind,
    val remoteId: String,
    val title: String,
    val eyebrow: String,
    val meta: String?,
    val description: String?,
    val image: String?,
    val wide: Boolean,
    val poster: String?,
)

private fun movieSlide(m: MovieEntity) = Slide(
    "m:" + m.remoteId, Kind.MOVIE, m.remoteId, cleanTitle(m.name), "PELÍCULA",
    metaLine(m.year, m.rating, null), m.plot, m.backdrop ?: m.poster, m.backdrop != null, m.poster,
)

private fun seriesSlide(s: SeriesEntity) = Slide(
    "s:" + s.remoteId, Kind.SERIES, s.remoteId, cleanTitle(s.name), "SERIE",
    metaLine(s.year, s.rating, s.genre), s.plot, s.backdrop ?: s.poster, s.backdrop != null, s.poster,
)

/** Places in Mis canales: at least this many show, empty ones with a plus. */
private const val MY_CHANNEL_SLOTS = 6

/**
 * Inicio: one menu of recommendations. A large centred carousel (the next and
 * previous titles peek at the sides), then Mis canales with empty places to fill,
 * Seguir viendo, recommended movies and series, and Mi lista. The artwork in focus
 * washes, blurred, behind the whole screen.
 */
@Composable
fun HomeScreen() {
    val repo = LocalRepository.current
    val actions = rememberActions()
    val memory = rememberFocusMemory()
    val pid by repo.activeId.collectAsState()
    val version by repo.dataVersion.collectAsState()
    val reduceMotion = repo.prefs.reduceMotion
    val headerHidden = LocalHeaderHidden.current
    val ambient = LocalAmbient.current

    // Everything below starts from what was shown last time (kept in memory), so
    // coming back to Inicio is instant; fresh data replaces it when it arrives.
    val continueList by remember(pid) { repo.continueWatching(pid) }
        .collectAsState(initial = repo.peek("cw:$pid") ?: emptyList())
    val favorites by remember(pid) { repo.favorites(pid) }
        .collectAsState(initial = repo.peek("fav:$pid") ?: emptyList())
    LaunchedEffect(continueList) { repo.store("cw:$pid", continueList) }
    LaunchedEffect(favorites) { repo.store("fav:$pid", favorites) }

    // Mis canales in the order they were added: new ones fill the next empty place.
    val liveFavIds = favorites.filter { it.kind == Kind.LIVE.name }.sortedBy { it.addedAt }.map { it.remoteId }.distinct()
    val favoriteChannels by produceState(repo.peek<List<ChannelEntity>>("home:mine:$pid") ?: emptyList(), pid, liveFavIds, version) {
        val found = repo.channelsByIds(pid, liveFavIds).associateBy { it.remoteId }
        value = liveFavIds.mapNotNull { found[it] }
        repo.store("home:mine:$pid", value)
    }
    val moviesOrNull by produceState(repo.peek<List<MovieEntity>>(repo.memoKey("recm", pid)), pid, version) {
        value = repo.cached(repo.memoKey("recm", pid)) { repo.recommendedMovies(pid) }
    }
    val seriesOrNull by produceState(repo.peek<List<SeriesEntity>>(repo.memoKey("recs", pid)), pid, version) {
        value = repo.cached(repo.memoKey("recs", pid)) { repo.recommendedSeries(pid) }
    }
    val movies = moviesOrNull ?: emptyList()
    val series = seriesOrNull ?: emptyList()
    val myList = favorites.filter { it.kind == Kind.MOVIE.name || it.kind == Kind.SERIES.name }

    // Carousel: recommended and recently added titles, wide artwork first.
    var backdropTick by remember { mutableIntStateOf(0) }
    val slidesKey = repo.memoKey("slides2", pid)
    val slides by produceState(repo.peek<List<Slide>>(slidesKey) ?: emptyList(), pid, version, backdropTick, movies.size, series.size) {
        val ms = (movies.take(6) + repo.dao.recentMovies(pid, 6)).distinctBy { it.remoteId }
        val ss = (series.take(6) + repo.dao.recentSeries(pid, 6)).distinctBy { it.remoteId }
        val all = ArrayList<Slide>()
        for (i in 0 until maxOf(ms.size, ss.size)) {
            ms.getOrNull(i)?.let { all += movieSlide(it) }
            ss.getOrNull(i)?.let { all += seriesSlide(it) }
        }
        val sorted = all.filter { it.image != null }.sortedByDescending { it.wide }.take(8)
        value = sorted
        repo.store(slidesKey, sorted)
        if (backdropTick == 0 && repo.prefetchBackdrops(ms.take(8))) backdropTick++
    }
    LaunchedEffect(slides) {
        if (ambient.value == null) ambient.value = slides.firstOrNull()?.image
    }

    val loading = moviesOrNull == null || seriesOrNull == null
    val nothing = continueList.isEmpty() && movies.isEmpty() && series.isEmpty() &&
        myList.isEmpty() && favoriteChannels.isEmpty() && slides.isEmpty()
    if (nothing && !loading) {
        EmptyState(
            title = "Todavía no hay nada aquí",
            message = "Explora Canales, Películas o Series. Lo que veas aparecerá en Inicio.",
        )
        return
    }

    fun openSlide(s: Slide) {
        if (s.kind == Kind.SERIES) actions.openSeries(s.remoteId) else actions.openMovie(s.remoteId)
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
            item(key = "hero") {
                if (slides.isEmpty()) {
                    HeroSkeleton(Modifier.keepAtTop(listState))
                } else {
                    HeroCarousel(
                        slides = slides,
                        reduceMotion = reduceMotion,
                        onFocusSlide = { ambient.value = it.image },
                        onOpen = { openSlide(it) },
                        onLongClick = { actions.toggleFavorite(it.kind, it.remoteId, it.title, it.poster) },
                        memory = memory,
                        modifier = Modifier.keepAtTop(listState),
                    )
                }
            }
            // Mis canales: the chosen channels, then empty places with a plus.
            if (!loading || favoriteChannels.isNotEmpty()) {
                item(key = "mine") {
                    MyChannelsShelf(
                        channels = favoriteChannels,
                        memory = memory,
                        modifier = Modifier.animateItem(),
                    )
                }
            }
            if (loading && continueList.isEmpty()) {
                item(key = "sk1") { SkeletonShelf() }
                item(key = "sk2") { SkeletonShelf() }
            }
            if (continueList.isNotEmpty()) {
                item(key = "continue") {
                    Shelf("Seguir viendo", modifier = Modifier.animateItem()) {
                        items(continueList, key = { it.uid }) { p ->
                            val fraction = if (p.durationMs > 0) p.positionMs.toFloat() / p.durationMs else 0f
                            MediaCard(
                                title = p.title,
                                image = p.image,
                                subtitle = if (p.kind == Kind.SERIES.name) p.subtitle
                                else Fmt.minutesLeft(p.durationMs - p.positionMs),
                                progress = fraction,
                                onClick = { actions.openProgress(p) },
                                onLongClick = { actions.removeFromContinue(p) },
                                onFocused = { p.image?.let { ambient.value = it } },
                                modifier = Modifier.focusMemory("continue:${p.uid}", memory),
                            )
                        }
                    }
                }
            }
            if (movies.isNotEmpty()) {
                item(key = "movies") {
                    Shelf("Películas recomendadas", modifier = Modifier.animateItem()) {
                        items(movies, key = { "m:" + it.remoteId }) { m ->
                            MediaCard(
                                title = cleanTitle(m.name),
                                image = m.poster,
                                rating = m.rating,
                                onClick = { actions.openMovie(m) },
                                onLongClick = { actions.toggleFavorite(Kind.MOVIE, m.remoteId, m.name, m.poster) },
                                onFocused = { (m.backdrop ?: m.poster)?.let { ambient.value = it } },
                                modifier = Modifier.focusMemory("movie:${m.remoteId}", memory),
                            )
                        }
                    }
                }
            }
            if (series.isNotEmpty()) {
                item(key = "series") {
                    Shelf("Series recomendadas", modifier = Modifier.animateItem()) {
                        items(series, key = { "s:" + it.remoteId }) { s ->
                            MediaCard(
                                title = cleanTitle(s.name),
                                image = s.poster,
                                rating = s.rating,
                                onClick = { actions.openSeries(s) },
                                onLongClick = { actions.toggleFavorite(Kind.SERIES, s.remoteId, s.name, s.poster) },
                                onFocused = { (s.backdrop ?: s.poster)?.let { ambient.value = it } },
                                modifier = Modifier.focusMemory("series:${s.remoteId}", memory),
                            )
                        }
                    }
                }
            }
            if (myList.isNotEmpty()) {
                item(key = "mylist") {
                    Shelf("Mi lista", modifier = Modifier.animateItem()) {
                        items(myList, key = { it.uid }) { f -> FavoriteCard(f, memory) }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------- hero carousel

private val HERO_GAP = 20.dp

/** Size of the centred card: about 62% of the width, never taller than 300dp. */
private fun heroCardSize(screenWidth: Dp): Pair<Dp, Dp> {
    val w = (screenWidth * 0.62f).coerceAtMost(300.dp * 2.1f)
    return w to (w / 2.1f)
}

/**
 * The large centred carousel. The card in focus sits in the middle with a white
 * edge; its neighbours peek dimmed at each side. Resting on a card for a while
 * moves on to the next one by itself.
 */
@Composable
private fun HeroCarousel(
    slides: List<Slide>,
    reduceMotion: Boolean,
    onFocusSlide: (Slide) -> Unit,
    onOpen: (Slide) -> Unit,
    onLongClick: (Slide) -> Unit,
    memory: MutableState<String?>,
    modifier: Modifier = Modifier,
) {
    val config = LocalConfiguration.current
    val screenW = config.screenWidthDp.dp
    val (cardW, cardH) = heroCardSize(screenW)
    val side = (screenW - cardW) / 2
    val rowState = rememberLazyListState()
    var focusedIndex by remember { mutableIntStateOf(-1) }
    // The card in the middle, focused or not: it keeps full colour while focus is below.
    var currentIndex by remember { mutableIntStateOf(0) }
    val requesters = remember(slides.size) { List(slides.size) { FocusRequester() } }

    // Idle on a card: move on to the next one (the next card is always on screen, peeking).
    LaunchedEffect(focusedIndex, reduceMotion, slides.size) {
        val i = focusedIndex
        if (i < 0 || reduceMotion || slides.size < 2) return@LaunchedEffect
        delay(9_000)
        val next = (i + 1) % slides.size
        if (next == 0) {
            rowState.animateScrollToItem(0)
            delay(60)
        }
        runCatching { requesters[next].requestFocus() }
    }

    Column(modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        PivotScroll(side) {
            LazyRow(
                state = rowState,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRestorer(),
                contentPadding = PaddingValues(horizontal = side, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(HERO_GAP),
            ) {
                itemsIndexed(slides, key = { _, s -> s.key }) { i, s ->
                    HeroCard(
                        slide = s,
                        width = cardW,
                        height = cardH,
                        reduceMotion = reduceMotion,
                        current = i == currentIndex,
                        onClick = { onOpen(s) },
                        onLongClick = { onLongClick(s) },
                        onFocused = {
                            focusedIndex = i
                            currentIndex = i
                            onFocusSlide(s)
                        },
                        onBlur = { if (focusedIndex == i) focusedIndex = -1 },
                        modifier = Modifier
                            .focusRequester(requesters[i])
                            .focusMemory("hero:${s.key}", memory),
                    )
                }
            }
        }
        // Where you are in the carousel.
        Row(
            Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val current = currentIndex
            slides.indices.forEach { i ->
                val active = i == current
                val w by animateDpAsState(if (active) 22.dp else 6.dp, label = "dot")
                Box(
                    Modifier
                        .size(width = w, height = 6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (active) Color.White else Color.White.copy(alpha = 0.3f))
                )
            }
        }
    }
}

@Composable
private fun HeroCard(
    slide: Slide,
    width: Dp,
    height: Dp,
    reduceMotion: Boolean,
    current: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onFocused: () -> Unit,
    onBlur: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val dim by animateFloatAsState(if (focused || current) 0f else 0.5f, tween(if (reduceMotion) 0 else 300), label = "dim")
    val shape = RoundedCornerShape(22.dp)
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier
            .size(width, height)
            .onFocusChanged {
                val f = it.isFocused
                if (f != focused) {
                    focused = f
                    if (f) onFocused() else onBlur()
                }
            },
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
        border = ClickableSurfaceDefaults.border(
            border = Border(border = BorderStroke(1.dp, Glass.Edge), shape = shape),
            focusedBorder = Border(border = BorderStroke(3.dp, Palette.Focus), shape = shape),
        ),
        glow = ClickableSurfaceDefaults.glow(focusedGlow = FocusGlow),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Palette.Surface,
            focusedContainerColor = Palette.Surface,
        ),
    ) {
        SlideArt(slide, reduceMotion = reduceMotion || !focused)
        // Readability: dark at the bottom left, the picture shows elsewhere.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to Color.Black.copy(alpha = 0.72f),
                        0.45f to Color.Black.copy(alpha = 0.25f),
                        0.7f to Color.Transparent,
                    )
                )
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f)))
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.68f)
                .padding(start = 26.dp, bottom = 22.dp)
        ) {
            Text(slide.eyebrow, style = Type.Label.copy(fontWeight = FontWeight.SemiBold), color = Palette.Accent)
            Spacer(Modifier.height(6.dp))
            Text(
                text = slide.title,
                style = Type.Display.copy(fontSize = 28.sp, lineHeight = 32.sp),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!slide.meta.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(slide.meta, style = Type.Label, color = Color.White.copy(alpha = 0.78f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (focused && !slide.description.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    slide.description,
                    style = Type.Caption,
                    color = Color.White.copy(alpha = 0.68f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (focused) {
                Spacer(Modifier.height(10.dp))
                Text(
                    if (slide.kind == Kind.SERIES) "OK  Ver serie" else "OK  Ver película",
                    style = Type.Caption,
                    color = Color.White.copy(alpha = 0.6f),
                )
            }
        }
        // The cards at the sides stay in the background.
        if (dim > 0.01f) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
        }
    }
}

@Composable
private fun HeroSkeleton(modifier: Modifier = Modifier) {
    val screenW = LocalConfiguration.current.screenWidthDp.dp
    val (cardW, cardH) = heroCardSize(screenW)
    Box(modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
        Skeleton(Modifier.size(cardW, cardH), RoundedCornerShape(22.dp))
    }
}

/** Artwork of a slide: slow zoom for wide images, poster over its own blur otherwise. */
@Composable
private fun SlideArt(s: Slide, reduceMotion: Boolean) {
    val zoom = if (reduceMotion) 1f else {
        val transition = rememberInfiniteTransition(label = "kb")
        val z by transition.animateFloat(
            initialValue = 1f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(tween(16_000, easing = LinearEasing), RepeatMode.Reverse),
            label = "zoom",
        )
        z
    }
    Box(Modifier.fillMaxSize()) {
        if (s.wide) {
            AsyncImage(
                model = s.image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                    },
            )
        } else {
            AsyncImage(
                model = s.image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 0.6f }
                    .blur(30.dp),
            )
            AsyncImage(
                model = s.poster ?: s.image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 30.dp, top = 22.dp, bottom = 22.dp)
                    .fillMaxHeight()
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(12.dp)),
            )
        }
    }
}

// ---------------------------------------------------------------------------- mis canales

/**
 * Mis canales as a row of places: the chosen channels first, then empty places
 * with a plus (always at least one). OK on a plus opens the channel picker;
 * holding OK on a channel takes it out.
 */
@Composable
fun MyChannelsShelf(
    channels: List<ChannelEntity>,
    memory: MutableState<String?>,
    modifier: Modifier = Modifier,
    cardWidth: Dp = 188.dp,
    title: String = "Mis canales",
) {
    val actions = rememberActions()
    val empty = maxOf(1, MY_CHANNEL_SLOTS - channels.size)
    Shelf(title, live = channels.isNotEmpty(), modifier = modifier) {
        items(channels, key = { "f:" + it.remoteId }) { c ->
            ChannelCard(
                c = c,
                width = cardWidth,
                onClick = { actions.playChannels(channels, channels.indexOf(c)) },
                onLongClick = { actions.toggleFavorite(Kind.LIVE, c.remoteId, c.name, c.logo) },
                modifier = Modifier.focusMemory("favch:${c.remoteId}", memory),
            )
        }
        items(empty, key = { "slot:$it" }) { i ->
            AddChannelsCard(
                empty = channels.isEmpty() && i == 0,
                first = i == 0,
                onClick = { actions.pickMyChannels() },
                width = cardWidth,
                modifier = Modifier.focusMemory("favch:slot$i", memory),
            )
        }
    }
}

// ---------------------------------------------------------------------------- cards

@Composable
fun ChannelCard(
    c: ChannelEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onFocused: () -> Unit = {},
    width: Dp = 176.dp,
    showAge: Boolean = false,
) {
    MediaCard(
        title = c.name,
        image = c.logo,
        width = width,
        aspectRatio = 16f / 9f,
        art = { ChannelArt(channel = c, modifier = Modifier.fillMaxSize(), showAge = showAge) },
        onClick = onClick,
        onLongClick = onLongClick,
        onFocused = onFocused,
        modifier = modifier,
    )
}

/** An empty place in Mis canales: a glass card with a plus that opens the channel picker. */
@Composable
fun AddChannelsCard(
    empty: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 188.dp,
    first: Boolean = true,
) {
    MediaCard(
        title = when {
            empty -> "Elige tus canales"
            first -> "Añadir canal"
            else -> ""
        },
        image = null,
        width = width,
        aspectRatio = 16f / 9f,
        art = { EmptySlotArt(label = null) },
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
private fun FavoriteCard(f: FavoriteEntity, memory: MutableState<String?>) {
    val actions = rememberActions()
    val isSeries = f.kind == Kind.SERIES.name
    MediaCard(
        title = f.title,
        image = f.image,
        width = com.nansu.tvnansu.ui.components.POSTER_W,
        onClick = { if (isSeries) actions.openSeries(f.remoteId) else actions.openMovie(f.remoteId) },
        onLongClick = {
            actions.toggleFavorite(if (isSeries) Kind.SERIES else Kind.MOVIE, f.remoteId, f.title, f.image)
        },
        modifier = Modifier.focusMemory("fav:${f.uid}", memory),
    )
}
