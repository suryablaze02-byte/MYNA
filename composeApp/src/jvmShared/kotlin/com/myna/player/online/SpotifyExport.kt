package com.myna.player.online

import com.myna.player.Days
import com.myna.player.Play
import com.myna.player.SpotifyData
import com.myna.player.Track
import com.myna.player.matchUri
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/** Reads the files Spotify sends when you ask for your data: playlists, liked songs and what you played. */
object SpotifyExport {
    fun read(file: ByteArray): SpotifyData {
        val lists = ArrayList<Pair<String, List<Track>>>(); val liked = ArrayList<Track>(); val plays = ArrayList<Play>()
        fun one(name: String, text: String) = runCatching {
            val base = name.substringAfterLast('/')
            when {
                base.startsWith("Playlist", true) -> JSONObject(text).getJSONArray("playlists").each { l ->
                    val ts = (l.optJSONArray("items") ?: JSONArray()).map { it.optJSONObject("track")?.let { t -> song(t.optString("trackName"), t.optString("artistName"), t.optString("albumName")) } }
                    if (ts.isNotEmpty()) lists += l.optString("name").ifBlank { "Spotify playlist" } to ts
                }
                base.startsWith("YourLibrary", true) -> liked += JSONObject(text).getJSONArray("tracks").map { song(it.optString("track"), it.optString("artist"), it.optString("album")) }
                base.contains("History", true) && !base.contains("podcast", true) -> JSONArray(text).each { r ->
                    // The yearly files and the full history write the same things differently.
                    val ms = r.optLong("msPlayed", r.optLong("ms_played"))
                    val title = r.text("trackName") ?: r.text("master_metadata_track_name")
                    val by = r.text("artistName") ?: r.text("master_metadata_album_artist_name")
                    val at = time(r.text("endTime") ?: r.text("ts") ?: "")
                    // As in MYNA, a song counts once it has played 30 seconds.
                    if (title != null && by != null && at != null && ms >= 30_000) plays += Play(by, title, at, ms)
                }
            }
        }
        if (file.size > 1 && file[0] == 'P'.code.toByte() && file[1] == 'K'.code.toByte()) ZipInputStream(ByteArrayInputStream(file)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (!e.isDirectory && e.name.endsWith(".json", true)) one(e.name, z.readBytes().decodeToString())
            }
        } else {
            // A single file from the ZIP, without its name: tell it by what it holds.
            val t = file.decodeToString().trimStart()
            one(if (t.startsWith("[")) "History" else if ("\"playlists\"" in t.take(200)) "Playlist" else "YourLibrary", t)
        }
        return SpotifyData(lists, liked, plays)
    }

    private fun song(title: String, artist: String, album: String): Track? = if (title.isBlank() || artist.isBlank()) null
    else Track("Spotify:$title|$artist", title, artist, album, 0, matchUri(title, artist, null), "")

    /** "2026-03-01 18:40" or "2026-03-01T18:40:12Z", both UTC. */
    private fun time(s: String): Long? {
        val n = Regex("""\d+""").findAll(s).map { it.value.toInt() }.toList()
        if (n.size < 5) return null
        return Days.of(n[0], n[1], n[2]) * Days.MS + n[3] * 3_600_000L + n[4] * 60_000L + n.getOrElse(5) { 0 } * 1000L
    }

    private fun JSONObject.text(k: String) = if (isNull(k)) null else optString(k).ifBlank { null }
    private fun JSONArray.each(f: (JSONObject) -> Unit) { for (i in 0 until length()) optJSONObject(i)?.let(f) }
    private fun JSONArray.map(f: (JSONObject) -> Track?) = (0 until length()).mapNotNull { optJSONObject(it)?.let(f) }
}
