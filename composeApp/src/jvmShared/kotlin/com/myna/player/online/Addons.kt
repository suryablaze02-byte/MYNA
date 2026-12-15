package com.myna.player.online

import com.myna.player.Addon
import com.myna.player.Track
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * BitChord-style add-ons: servers MYNA asks for a song before YouTube. Each one answers
 * `GET /manifest.json`, `GET /search?q=` → `{tracks: [{id, title, artist, duration}]}` and
 * `GET /stream/{id}` → `{url, headers}`. MYNA comes with none; the user adds their own.
 */
object Addons {
    internal class Meta(val title: String, val artist: String, val sec: Double?)

    private const val TTL_MS = 20 * 60 * 1000L
    @Volatile var list: List<Addon> = emptyList()
    private val meta = ConcurrentHashMap<String, Meta>()
    private val found = ConcurrentHashMap<String, Pair<ResolvedStream, Long>>()

    /** Remembers an online song's name, so an add-on can be asked for it when the deck opens its uri. */
    fun remember(t: Track) {
        meta[t.uri] = Meta(t.title, t.artist, (t.durationMs / 1000.0).takeIf { it > 0 })
    }

    /** "https://x.dev/manifest.json" and "https://x.dev/" are the same add-on. */
    fun root(url: String) = url.trim().removeSuffix("/manifest.json").trimEnd('/')

    /** The add-on's name from its manifest. Throws when [root] doesn't answer like an add-on. */
    fun manifest(root: String): String {
        val j = JSONObject(get("$root/manifest.json"))
        val res = j.optJSONArray("resources")
        if (res != null && (0 until res.length()).none { res.optString(it) == "stream" }) throw IOException("This add-on can't stream songs")
        return j.optString("name").ifBlank { URL(root).host }
    }

    /** A stream for [uri] from the first add-on that has the song, or null to use YouTube. Blocking. */
    fun resolve(uri: String): ResolvedStream? {
        val addons = list
        if (addons.isEmpty()) return null
        val m = metaOf(uri) ?: return null
        found[uri]?.takeIf { System.currentTimeMillis() - it.second < TTL_MS }?.let { return it.first }
        for (a in addons) {
            val s = runCatching { from(a.url, m) }
                .onFailure { System.err.println("MYNA add-on ${a.name}: ${it.message}") }.getOrNull() ?: continue
            if (found.size > 64) found.clear()
            found[uri] = s to System.currentTimeMillis()
            return s
        }
        return null
    }

    /** The name and length of the online song at [uri], when known. */
    internal fun metaOf(uri: String): Meta? = meta[uri] ?: matchMeta(uri)

    fun forget(uri: String) { found.remove(uri) }

    private fun from(root: String, m: Meta): ResolvedStream? {
        val tracks = JSONObject(get("$root/search?q=${enc("${m.title} ${m.artist}")}")).optJSONArray("tracks") ?: return null
        val hit = (0 until tracks.length()).map { tracks.getJSONObject(it) }
            .firstOrNull { same(m, it.optString("title"), it.optString("artist"), it.optDouble("duration", 0.0)) } ?: return null
        val s = JSONObject(get("$root/stream/${enc(hit.getString("id"))}"))
        // DASH manifests and encrypted streams aren't plain files the decks can open.
        if (s.optBoolean("encrypted") || !s.isNull("manifest") && s.optString("manifest") !in setOf("", "none")) return null
        val url = s.optString("url").takeIf { it.startsWith("http") } ?: return null
        val h = s.optJSONObject("headers")
        return ResolvedStream(url, h?.keys()?.asSequence()?.associateWith { h.getString(it) }.orEmpty(), null)
    }

    /** Same song: same name (without "(…)" or "feat."), same first artist, and within 6 s when both lengths are known. */
    internal fun same(m: Meta, title: String, artist: String, sec: Double): Boolean {
        val a = key(m.artist.split(',', '&').first())
        val b = key(artist.split(',', '&').first())
        return key(title) == key(m.title) && a.isNotEmpty() && b.isNotEmpty() && (a in key(artist) || b in key(m.artist)) &&
            (m.sec == null || sec <= 0 || abs(sec - m.sec) <= 6)
    }

    private fun key(s: String) = s.lowercase().replace(Regex("""\s*[(\[][^)\]]*[)\]]"""), "")
        .replace(Regex("""\s+(ft\.?|feat\.?|featuring)\s.*$"""), "").filter { it.isLetterOrDigit() }

    private fun matchMeta(uri: String): Meta? {
        if (!uri.startsWith(SongLinks.MATCH)) return null
        val p = queryParams(uri.substringAfter('?', ""))
        return Meta(p["t"].orEmpty(), p["a"].orEmpty(), p["d"]?.toDoubleOrNull())
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8_000
        c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", "MYNA")
        c.setRequestProperty("Accept", "application/json")
        try {
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode} from $url")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    init {
        val m = Meta("Housewife", "Tate McRae", 170.0)
        check(same(m, "Housewife", "Tate McRae", 171.0))
        check(same(m, "Housewife (feat. X)", "Tate McRae, X", 0.0))
        check(!same(m, "Housewife", "Tate McRae", 200.0))
        check(!same(m, "Housewives", "Tate McRae", 170.0))
        check(!same(m, "Housewife", "Someone Else", 170.0))
    }
}

/** Where an online song plays from: an add-on that has it, else a free FLAC of it on the Internet Archive, else YouTube. Null for files. Blocking. */
object Streams {
    fun resolve(uri: String): ResolvedStream? =
        Addons.resolve(uri) ?: Archive.resolve(uri) ?: SongLinks.videoIdFor(uri)?.let(YouTubeStreams::resolve)

    /** Drops the kept stream for [uri], so the next [resolve] finds a new one. */
    fun forget(uri: String) {
        Addons.forget(uri)
        Archive.forget(uri)
        SongLinks.knownVideoId(uri)?.let(YouTubeStreams::forget)
    }
}
