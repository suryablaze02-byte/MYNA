package com.myna.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** One rule of a smart playlist. [op] indexes [Field.ops]; [value] is a name, a number or a number of days. */
data class Rule(val field: Field, val op: Int, val value: String = "")

/** What a smart playlist can look at. */
enum class Field(val label: String, val ops: List<String>, val kind: Int) {
    Artist("Artist", listOf("is", "is not"), TEXT),
    Album("Album", listOf("is", "is not"), TEXT),
    Genre("Genre", listOf("is", "is not"), TEXT),
    Tag("Tag", listOf("is", "is not"), TEXT),
    Year("Year", listOf("is", "before", "after"), NUMBER),
    Liked("Liked", listOf("yes", "no"), NONE),
    Plays("Plays", listOf("fewer than", "more than"), NUMBER),
    Last("Last played", listOf("in the last", "not in the last"), DAYS),
    Added("Added", listOf("in the last", "not in the last"), DAYS),
}

const val NONE = 0
const val TEXT = 1
const val NUMBER = 2
const val DAYS = 3

/** A playlist that fills itself: songs matching every rule, in an order, at most [max] of them (0 = all). */
data class Smart(val rules: List<Rule> = emptyList(), val sort: Int = 0, val max: Int = 50) {
    fun encode() = (listOf("$sort\t$max") + rules.map { "${it.field.name}\t${it.op}\t${it.value.replace('\t', ' ').replace('\n', ' ')}" }).joinToString("\n")

    /** The songs that match now. */
    fun songs(lib: Library, tracks: List<Track>, now: Long): List<Track> {
        val plays = HashMap<String, Int>()
        val last = HashMap<String, Long>()
        val genre = HashMap<String, String>()
        for (r in lib.history.rows) {
            plays[r.key] = (plays[r.key] ?: 0) + 1
            if ((last[r.key] ?: 0) < r.at) last[r.key] = r.at
            if (r.genre.isNotEmpty()) genre.getOrPut(r.key) { r.genre }
        }
        val liked = lib.likes.tracks.map { it.key }.toSet()
        fun ok(t: Track, r: Rule): Boolean {
            val n = r.value.trim().toLongOrNull() ?: 0
            fun within(at: Long) = now - at < n * Days.MS
            return when (r.field) {
                Field.Artist -> (t.artist.equals(r.value, true) || t.artist.split(',', '&').any { it.trim().equals(r.value.trim(), true) }) == (r.op == 0)
                Field.Album -> t.album.equals(r.value.trim(), true) == (r.op == 0)
                Field.Genre -> (t.genre.ifEmpty { genre[t.key].orEmpty() }).equals(r.value.trim(), true) == (r.op == 0)
                Field.Tag -> lib.tags.of(t).any { it.equals(r.value.trim(), true) } == (r.op == 0)
                Field.Year -> t.year > 0 && when (r.op) { 0 -> t.year.toLong() == n; 1 -> t.year < n; else -> t.year > n }
                Field.Liked -> (t.key in liked) == (r.op == 0)
                Field.Plays -> (plays[t.key] ?: 0).let { if (r.op == 0) it < n else it > n }
                Field.Last -> within(last[t.key] ?: 0) == (r.op == 0)
                Field.Added -> within(t.addedAt * 1000) == (r.op == 0)
            }
        }
        val hit = lib.everything(tracks).filter { t -> rules.all { ok(t, it) } }
        val sorted = when (sort) {
            0 -> hit.sortedBy { last[it.key] ?: 0 }
            1 -> hit.sortedByDescending { plays[it.key] ?: 0 }
            2 -> hit.sortedByDescending { it.addedAt }
            3 -> hit.sortedBy { it.title.lowercase() }
            else -> hit.sortedBy { it.artist.lowercase() }
        }
        return if (max > 0) sorted.take(max) else sorted
    }

    companion object {
        val SORTS = listOf("Least recently played", "Most played", "Recently added", "Title A–Z", "Artist A–Z")
        val MAXES = listOf(25, 50, 100, 200, 0)

        fun decode(s: String): Smart? {
            val l = s.lines()
            val head = l.first().split('\t')
            if (head.size < 2) return null
            return Smart(l.drop(1).mapNotNull { r ->
                val f = r.split('\t')
                val field = Field.entries.firstOrNull { it.name == f[0] } ?: return@mapNotNull null
                Rule(field, f.getOrNull(1)?.toIntOrNull()?.coerceIn(field.ops.indices) ?: 0, f.getOrNull(2).orEmpty())
            }, head[0].toIntOrNull() ?: 0, head[1].toIntOrNull() ?: 50)
        }
    }
}

/** The song as likes, playlists and the play history know it. */
val Track.key get() = "${title.lowercase()}|${artist.lowercase()}"

/** Your own labels on songs, saved as one "song<TAB>tag<TAB>tag" line per song. */
class Tags(private val p: Platform) {
    private var map by mutableStateOf(load())

    private fun load() = p.getStr("tags", "").lines().map { it.split('\t') }.filter { it.size > 1 }.associate { it[0] to it.drop(1).toSet() }
    fun reload() { map = load() }

    val names: List<String> get() = map.values.flatten().distinct().sortedBy { it.lowercase() }
    fun of(t: Track): Set<String> = map[clean(t.key)].orEmpty()

    /** Puts [tag] on every song in [ts], or with [on] false takes it off. */
    fun set(ts: List<Track>, tag: String, on: Boolean) {
        val n = clean(tag).trim()
        if (n.isEmpty()) return
        val m = map.toMutableMap()
        for (t in ts) clean(t.key).let { k -> (m[k].orEmpty()).let { if (on) it + n else it - n }.let { if (it.isEmpty()) m.remove(k) else m[k] = it } }
        map = m
        p.putStr("tags", m.entries.joinToString("\n") { (k, v) -> (listOf(k) + v).joinToString("\t") })
    }

    private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ')
}
