package com.myna.player

/**
 * Likes, playlists, the library, play history, add-ons and settings as one text file. The first line names the
 * format; each other line is "i" (a number) or "s" (text), the setting's key and its value, split by tabs.
 * Song files and songs saved offline aren't in it.
 */
object Backup {
    private const val HEAD = "MYNA backup 1"
    private val LISTS = listOf("liked", "saved", "recent")
    private val TEXTS = LISTS + listOf("history", "playlists", "plFolders", "tags", "curves", "phones", "searches", "region", "addons")
    private const val PL = "pl:"
    private const val SMART = "smart:"

    fun make(p: Platform, lib: Library): String = buildString {
        appendLine(HEAD)
        for (k in lib.prefs.all.map { it.key } + "crossfade") p.getInt(k, Int.MIN_VALUE).let { if (it != Int.MIN_VALUE) appendLine("i\t$k\t$it") }
        for (k in TEXTS + lib.playlists.names.flatMap { listOf(PL + it, SMART + it) }) p.getStr(k, "").let { if (it.isNotEmpty()) appendLine("s\t${esc(k)}\t${esc(it)}") }
    }

    fun valid(text: String) = text.lineSequence().firstOrNull()?.trim() == HEAD

    /** Replaces what MYNA has now with the backup [text]. */
    fun restore(text: String, p: Platform, lib: Library, engine: Engine) {
        require(valid(text))
        val ints = lib.prefs.all.map { it.key } + "crossfade"
        val here = lib.all.value.associateBy { it.songKey }
        TEXTS.forEach { p.putStr(it, "") }
        lib.playlists.names.forEach { p.putStr(PL + it, ""); p.putStr(SMART + it, "") }
        for (l in text.lineSequence().drop(1)) {
            val f = l.trimEnd('\r').split('\t')
            if (f.size != 3) continue
            val k = unesc(f[1])
            if (f[0] == "i" && k in ints) f[2].toIntOrNull()?.let { p.putInt(k, it) }
            if (f[0] == "s" && (k in TEXTS || k.startsWith(PL) || k.startsWith(SMART))) {
                val v = unesc(f[2])
                p.putStr(k, if (k in LISTS || k.startsWith(PL)) encodeTracks(decodeTracks(v).map { move(it, here) }) else v)
            }
        }
        lib.reload()
        p.online?.reloadAddons()
        engine.setCrossfade(p.getInt("crossfade", 6))
        p.applySound(lib.prefs.sound)
    }

    /** A song file's address only means something on the device it came from: use this device's copy, or stream it. */
    private fun move(t: Track, here: Map<String, Track>): Track = if (t.online) t else here[t.songKey]
        ?: t.copy(uri = matchUri(t.title, t.artist, (t.durationMs / 1000.0).takeIf { it > 0 }), artRef = "")

    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r")

    private fun unesc(s: String) = buildString {
        var i = 0
        while (i < s.length) {
            val c = s[i++]
            if (c != '\\' || i >= s.length) { append(c); continue }
            append(when (val e = s[i++]) { 't' -> '\t'; 'n' -> '\n'; 'r' -> '\r'; else -> e })
        }
    }

    init {
        val odd = "a\tb\nc\\n\\\\t\r"
        check(unesc(esc(odd)) == odd && '\n' !in esc(odd) && '\t' !in esc(odd))
    }
}
