package com.nansu.tvnansu.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.nansu.tvnansu.data.Prefs
import com.nansu.tvnansu.data.Repository
import com.nansu.tvnansu.data.db.AppDatabase
import com.nansu.tvnansu.data.db.CategoryEntity
import com.nansu.tvnansu.data.db.ChannelEntity
import com.nansu.tvnansu.data.db.Kind
import com.nansu.tvnansu.data.db.MovieEntity
import com.nansu.tvnansu.data.db.PlaylistEntity
import com.nansu.tvnansu.data.db.ProgressEntity
import com.nansu.tvnansu.data.db.SeriesEntity
import com.nansu.tvnansu.ui.theme.TVnansuTheme
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assume
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import java.io.File
import java.io.FileOutputStream
import java.time.Duration

/**
 * Renders the TV app at 1920×1080 with sample data, moves around with the remote
 * (D-pad and OK) and saves a picture of each step in app/build/snapshots. It only
 * runs when SNAPSHOTS=1 (CI does it after publishing the APK); it fails if a screen
 * crashes while composing or reacting to the keys.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi", application = Application::class)
class TvScreensSnapshot {

    private val out = File("build/snapshots").apply { mkdirs() }
    private lateinit var activity: ComponentActivity

    @Before
    fun onlyWhenAsked() {
        Assume.assumeTrue(System.getenv("SNAPSHOTS") == "1")
    }

    private fun art(ctx: Context, name: String, w: Int, h: Int, hue: Float): String {
        val f = File(ctx.filesDir, "$name.png")
        if (!f.exists()) {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val a = Color.HSVToColor(floatArrayOf(hue % 360f, 0.7f, 0.85f))
            val b = Color.HSVToColor(floatArrayOf((hue + 50f) % 360f, 0.8f, 0.25f))
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), a, b, Shader.TileMode.CLAMP) })
            val ring = Paint().apply { style = Paint.Style.STROKE; strokeWidth = w / 40f; color = Color.HSVToColor(floatArrayOf((hue + 180f) % 360f, 0.5f, 1f)) }
            c.drawCircle(w * 0.65f, h * 0.4f, minOf(w, h) * 0.3f, ring)
            c.drawCircle(w * 0.3f, h * 0.75f, minOf(w, h) * 0.18f, ring)
            FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return "file://" + f.absolutePath
    }

    private fun seed(ctx: Context): Repository = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java)
            .addCallback(AppDatabase.SEED_PROFILE)
            .build()
        val dao = db.dao()
        val now = System.currentTimeMillis()
        val pid = dao.insertPlaylist(
            PlaylistEntity(name = "Demo", type = "xtream", server = "http://demo.invalid", username = "u", password = "p", lastSync = now, lastEpgSync = now)
        )
        val prefs = Prefs(ctx)
        prefs.activePlaylistId = pid
        prefs.livePreview = false
        prefs.autoThumbs = false
        dao.insertCategories(
            listOf(
                CategoryEntity(playlistId = pid, kind = Kind.LIVE.name, remoteId = "1", name = "Deportes", position = 0),
                CategoryEntity(playlistId = pid, kind = Kind.LIVE.name, remoteId = "2", name = "Noticias", position = 1),
                CategoryEntity(playlistId = pid, kind = Kind.LIVE.name, remoteId = "3", name = "Cine", position = 2),
                CategoryEntity(playlistId = pid, kind = Kind.MOVIE.name, remoteId = "10", name = "Estrenos", position = 0),
                CategoryEntity(playlistId = pid, kind = Kind.SERIES.name, remoteId = "20", name = "Drama", position = 0),
            )
        )
        val names = listOf("La 1", "La 2", "Antena 3", "Cuatro", "Telecinco", "laSexta", "24 Horas", "Teledeporte", "DAZN 1", "Movistar Plus+", "Cine Clásico", "Canal Sur")
        dao.insertChannels(names.mapIndexed { i, n ->
            ChannelEntity(
                playlistId = pid, remoteId = "c$i", name = n, logo = art(ctx, "logo$i", 320, 180, i * 30f),
                categoryId = ((i % 3) + 1).toString(), epgId = null, url = "http://demo.invalid/$i.ts", number = i + 1, catchup = false,
            )
        })
        dao.insertMovies((1..14).map { i ->
            MovieEntity(
                playlistId = pid, remoteId = "m$i", name = "Película de ejemplo $i (2025)",
                poster = art(ctx, "poster$i", 300, 450, i * 25f), backdrop = if (i % 2 == 0) art(ctx, "back$i", 1280, 720, i * 25f + 10f) else null,
                categoryId = "10", rating = 6.8f + (i % 3) * 0.6f, year = "2025", added = now - i * 1000L, url = "http://demo.invalid/m$i.mkv",
                plot = "Una historia de prueba para ver cómo se lee la descripción en la tarjeta grande del carrusel de Inicio.",
            )
        })
        dao.insertSeries((1..8).map { i ->
            SeriesEntity(
                playlistId = pid, remoteId = "s$i", name = "Serie de ejemplo $i",
                poster = art(ctx, "sposter$i", 300, 450, 200f + i * 20f), backdrop = art(ctx, "sback$i", 1280, 720, 200f + i * 20f),
                categoryId = "20", rating = 7.4f, year = "2024", added = now - i * 1000L, plot = "Temporadas completas.", genre = "Drama",
            )
        })
        val repo = Repository(db, OkHttpClient(), prefs)
        repo.collections.dir = File(ctx.filesDir, "colecciones").apply { mkdirs() }
        repo.captures.dir = File(ctx.filesDir, "capturas").apply { mkdirs() }
        repo.collections.bundled = { File("src/main/assets/colecciones.json").takeIf { it.exists() }?.readText() ?: "{}" }
        // Two channels already in Mis canales, one title half watched.
        repo.toggleFavorite(pid, Kind.LIVE, "c0", "La 1", null)
        repo.toggleFavorite(pid, Kind.LIVE, "c8", "DAZN 1", null)
        dao.upsertProgress(
            ProgressEntity(
                uid = repo.uid(pid, Kind.MOVIE, "m3"), profileId = 1, playlistId = pid, kind = Kind.MOVIE.name, remoteId = "m3",
                title = "Película de ejemplo 3", subtitle = null, image = art(ctx, "poster3", 300, 450, 75f), url = "http://demo.invalid/m3.mkv",
                seriesId = null, positionMs = 40 * 60_000L, durationMs = 100 * 60_000L, updatedAt = now,
            )
        )
        repo
    }

    /** Lets time pass: the UI clock moves on and background work (Room, images) finishes. */
    private fun settle(ms: Long) {
        var t = 0L
        while (t < ms) {
            Thread.sleep(10)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(40))
            t += 40
        }
    }

    private fun key(code: Int, wait: Long = 450) {
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        settle(wait)
    }

    private fun shot(name: String) {
        val view = activity.window.decorView
        println("SNAP $name focus=${activity.currentFocus?.javaClass?.simpleName} hasWindowFocus=${view.hasWindowFocus()} touchMode=${view.isInTouchMode}")
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        FileOutputStream(File(out, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun walkThroughTheApp() {
        org.robolectric.shadows.ShadowLog.stream = System.out
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val repo = seed(ctx)
        activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            CompositionLocalProvider(LocalRepository provides repo) {
                TVnansuTheme { AppRoot() }
            }
        }
        settle(8_000)
        shot("01_inicio")

        key(KeyEvent.KEYCODE_DPAD_RIGHT, 900)
        shot("02_inicio_carrusel_siguiente")

        key(KeyEvent.KEYCODE_DPAD_DOWN, 900)
        shot("03_inicio_mis_canales")

        key(KeyEvent.KEYCODE_DPAD_DOWN, 900)
        key(KeyEvent.KEYCODE_DPAD_DOWN, 900)
        shot("04_inicio_filas")

        key(KeyEvent.KEYCODE_BACK, 700)
        shot("05_barra_superior")

        key(KeyEvent.KEYCODE_DPAD_RIGHT, 1_200)
        shot("06_canales")

        // Into Canales, along Mis canales to the first empty place, OK: the picker.
        key(KeyEvent.KEYCODE_DPAD_DOWN, 2_000)
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        shot("07_canales_hueco_mas")
        key(KeyEvent.KEYCODE_DPAD_CENTER, 2_000)
        shot("08_selector_de_canales")

        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        key(KeyEvent.KEYCODE_DPAD_CENTER, 2_000)
        shot("09_canales_tras_anadir")

        key(KeyEvent.KEYCODE_BACK, 700)
        key(KeyEvent.KEYCODE_DPAD_RIGHT, 1_500)
        shot("10_peliculas")

        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        key(KeyEvent.KEYCODE_DPAD_RIGHT, 1_500)
        shot("11_ajustes")
    }
}
