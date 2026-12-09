package com.nansu.tvnansu.data

import android.content.Context

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("tvnansu", Context.MODE_PRIVATE)

    /** Profile whose preferences are read below; set by the repository. */
    var profileId: Long = 1L

    private fun pk(key: String) = "${key}_p$profileId"

    var activeProfileId: Long
        get() = sp.getLong("active_profile", 1L)
        set(v) = sp.edit().putLong("active_profile", v).apply()

    var activePlaylistId: Long
        get() = sp.getLong("active_playlist", 0L)
        set(v) = sp.edit().putLong("active_playlist", v).apply()

    /** "ts" or "m3u8" for Xtream live streams. */
    var liveFormat: String
        get() = sp.getString("live_format", "ts") ?: "ts"
        set(v) = sp.edit().putString("live_format", v).apply()

    /** Live TV buffer: 0 normal, 1 medium, 2 large (starts later, survives longer drops). */
    var liveBuffer: Int
        get() = sp.getInt("live_buffer", 0).coerceIn(0, 2)
        set(v) = sp.edit().putInt("live_buffer", v.coerceIn(0, 2)).apply()

    var reduceMotion: Boolean
        get() = sp.getBoolean(pk("reduce_motion"), sp.getBoolean("reduce_motion", false))
        set(v) = sp.edit().putBoolean(pk("reduce_motion"), v).apply()

    /** 0 XS (Apple TV size, default), 1 S, 2 M, 3 L, 4 XL. */
    var subtitleSize: Int
        get() {
            if (sp.contains(pk("subtitle_size5"))) return sp.getInt(pk("subtitle_size5"), 0)
            // Older versions had four sizes (S…XL): keep the choice the user made.
            val legacy = when {
                sp.contains(pk("subtitle_size")) -> sp.getInt(pk("subtitle_size"), 1)
                sp.contains("subtitle_size") -> sp.getInt("subtitle_size", 1)
                else -> return 0
            }
            return (legacy + 1).coerceIn(0, 4)
        }
        set(v) = sp.edit().putInt(pk("subtitle_size5"), v).apply()

    /** Translucent rounded box behind subtitles instead of a soft shadow. */
    var subtitleBackground: Boolean
        get() = sp.getBoolean(pk("subtitle_background"), sp.getBoolean("subtitle_background", false))
        set(v) = sp.edit().putBoolean(pk("subtitle_background"), v).apply()

    /** Channel logos: 0 colour (smart background), 1 white. */
    var logoStyle: Int
        get() = sp.getInt("logo_style", 0)
        set(v) = sp.edit().putInt("logo_style", v).apply()

    /** nansu tv watermark in the bottom-left corner, live TV only. */
    var watermark: Boolean
        get() = sp.getBoolean("watermark", true)
        set(v) = sp.edit().putBoolean("watermark", v).apply()

    /** Muted live preview of the featured channel on Home and En vivo. */
    var livePreview: Boolean
        get() = sp.getBoolean("live_preview", true)
        set(v) = sp.edit().putBoolean("live_preview", v).apply()

    /** Refresh channel thumbnails in the background while the user is idle. */
    var autoThumbs: Boolean
        get() = sp.getBoolean("auto_thumbs", true)
        set(v) = sp.edit().putBoolean("auto_thumbs", v).apply()

    /** Hours between automatic refreshes of the playlist. 0 = never. */
    var autoRefreshHours: Int
        get() = sp.getInt("auto_refresh_hours", 24)
        set(v) = sp.edit().putInt("auto_refresh_hours", v).apply()

    /** Audio of films and series when none was chosen for that title: "" the file's own, or a language ("es", "en"). */
    var defaultAudioLang: String
        get() = sp.getString(pk("default_audio"), "") ?: ""
        set(v) = sp.edit().putString(pk("default_audio"), v).apply()

    /** Subtitles when none were chosen for that title: "auto" as the file says, "off", or a language. */
    var defaultTextLang: String
        get() = sp.getString(pk("default_text"), "auto") ?: "auto"
        set(v) = sp.edit().putString(pk("default_text"), v).apply()

    /**
     * Audio or subtitle track chosen for a film or a series ([key]), kept as
     * "language|name" ("spa|Castellano", "|Pista 2"), or "off" for subtitles turned off.
     */
    fun trackChoice(key: String, type: Char): String? = sp.getString(pk("track_${type}_$key"), null)

    fun saveTrackChoice(key: String, type: Char, value: String) =
        sp.edit().putString(pk("track_${type}_$key"), value).apply()
}
