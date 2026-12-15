package com.myna.player.online

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Quietly upgrades an online song to lossless: when the Internet Archive has a free FLAC
 * of the same studio recording (netlabel, Creative Commons or public-domain uploads; never concerts or live sets),
 * that file plays instead of YouTube.
 */
object Archive {
    private const val SITE = "https://archive.org"
    /** Download URL per song uri; "" when the archive has no FLAC of it. */
    private val found = ConcurrentHashMap<String, String>()

    /** A FLAC of the song at [uri], or null to play it from YouTube. Blocking. */
    fun resolve(uri: String): ResolvedStream? {
        val m = Addons.metaOf(uri) ?: return null
        // Without a length a live take of the song could pass for the record.
        if (m.sec == null || m.title.isBlank() || m.artist.isBlank()) return null
        val url = found.getOrPut(uri) {
            runCatching { find(m) }.onFailure { System.err.println("MYNA archive: ${it.message}") }.getOrNull().orEmpty()
        }
        if (found.size > 500) found.clear()
        return url.takeIf { it.isNotEmpty() }?.let { ResolvedStream(it, emptyMap(), null) }
    }

    /** A FLAC that broke off isn't tried again: the song carries on from YouTube. */
    fun forget(uri: String) { if (!found[uri].isNullOrEmpty()) found[uri] = "" }

    private fun find(m: Addons.Meta): String? {
        val artist = words(m.artist.split(',', '&').first())
        if (artist.isBlank()) return null
        // Song names inside an album aren't searchable, so the artist's most downloaded albums are read instead.
        val q = "creator:($artist) AND mediatype:audio AND format:(Flac) AND -collection:etree AND -subject:live AND " +
            "(collection:netlabels OR licenseurl:*creativecommons* OR licenseurl:*publicdomain*)"
        val docs = JSONObject(get("$SITE/advancedsearch.php?q=${enc(q)}&fl%5B%5D=identifier&sort%5B%5D=downloads+desc&rows=5&output=json"))
            .getJSONObject("response").getJSONArray("docs")
        for (i in 0 until docs.length()) {
            val id = docs.getJSONObject(i).getString("identifier")
            val j = JSONObject(get("$SITE/metadata/${enc(id)}"))
            val md = j.optJSONObject("metadata")
            if (md == null || LIVE.containsMatchIn(md.optString("title"))) continue
            val creator = md.optString("creator")
            val files = j.optJSONArray("files") ?: continue
            val hit = (0 until files.length()).map { files.getJSONObject(it) }.firstOrNull { f ->
                "flac" in f.optString("format").lowercase() && !LIVE.containsMatchIn(f.optString("title")) &&
                    Addons.same(m, f.optString("title"), f.optString("creator").ifBlank { creator }, seconds(f.optString("length")).toDouble())
            } ?: continue
            return "$SITE/download/${enc(id)}/${hit.getString("name").split('/').joinToString("/", transform = ::enc)}"
        }
        return null
    }

    /** A concert or live take, not the record. */
    private val LIVE = Regex("""(?i)\b(live|concert|unplugged|bootleg)\b|\d{4}-\d{2}-\d{2}""")

    /** Letters, digits and spaces only, so a song name can't break the search syntax. */
    private fun words(s: String) = s.replace(Regex("""[^\p{L}\p{N}\s]"""), " ").trim().replace(Regex("""\s+"""), " ")

    /** "245.3", "4:05" or "1:02:03" as whole seconds; 0 when not known. */
    private fun seconds(s: String): Long =
        if (':' in s) s.split(':').fold(0L) { acc, p -> acc * 60 + (p.toDoubleOrNull()?.toLong() ?: return 0) }
        else s.toDoubleOrNull()?.toLong() ?: 0

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 5_000
        c.readTimeout = 8_000
        c.setRequestProperty("User-Agent", "MYNA")
        try {
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode} from $url")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    init {
        check(seconds("245.3") == 245L)
        check(seconds("4:05") == 245L)
        check(seconds("1:02:03") == 3723L)
        check(seconds("") == 0L)
        check(LIVE.containsMatchIn("Ripple (Live at Fillmore)") && LIVE.containsMatchIn("gd1977-12-31") && !LIVE.containsMatchIn("Olivia") && !LIVE.containsMatchIn("Deliver"))
        check(words("Don't Stop (Live)") == "Don t Stop Live")
    }
}
