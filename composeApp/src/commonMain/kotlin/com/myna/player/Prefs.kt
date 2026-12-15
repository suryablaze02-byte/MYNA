package com.myna.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Every setting, saved on the device. Each one is Compose state, so screens update when it changes. */
class Prefs(private val p: Platform) {
    /** Every on/off and choice setting, for Backup. */
    val all = ArrayList<Pref>()

    inner class Pref(val key: String, private val def: Int) {
        var v by mutableIntStateOf(p.getInt(key, def))
            private set
        init { all += this }
        fun reload() { v = p.getInt(key, def) }
        fun set(x: Int) { p.putInt(key, x); v = x }
        val on get() = v == 1
    }

    /** 0 = system, 1 = light, 2 = dark. */
    val theme = Pref("theme", 0)
    /** Index into SKINS; 0 is Bento. */
    val skin = Pref("skin", 0)
    /** Living cover: 0 = on, 1 = Wi-Fi only, 2 = off. */
    val animCovers = Pref("animCovers", 0)
    val tint = Pref("tint", 1)
    val downloadCovers = Pref("downloadCovers", 1)
    val gapless = Pref("gapless", 1)
    /** How long a tap on Next fades, in ms. */
    val skipFadeMs = Pref("skipFadeMs", 1000)
    val phoneSongs = Pref("phoneSongs", 0)
    val hideShort = Pref("hideShort", 1)
    val merge = Pref("merge", 1)
    /** Sound space: 0 Off, 1 Studio, 2 Stage, 3 Big Hall, 4 Headset. */
    val soundFx = Pref("soundFx", 0)
    /** Equaliser: 0 Flat, 1 Bass, 2 Vocal, 3 Bright, 4 Warm. */
    val eqPreset = Pref("eqPreset", 0)
    val clearBass = Pref("clearBass", 0)
    val lyricsDl = Pref("lyricsDl", 1)
    /** Similar songs follow when the queue runs out. */
    val autoplay = Pref("autoplay", 1)

    /** Equaliser on or off, and the level before it: 1 = set automatically, else dB (0 to -12). */
    val eqOn = Pref("eqOn", 1)
    val eqLevel = Pref("eqLevel", 1)
    val phonesOn = Pref("phonesOn", 1)
    val evenVolume = Pref("evenVolume", 0)
    val skipSilence = Pref("skipSilence", 0)
    /** Percent. */
    val speed = Pref("speed", 100)
    val pitch = Pref("pitch", 0)
    /** Android Auto: the line being sung takes the title's place. */
    val carLyrics = Pref("carLyrics", 0)

    /** The curves you made, by name: "My curve" first, then those you saved. [eqPreset] counts on from the presets. */
    var curves by mutableStateOf(loadCurves())
        private set

    private fun loadCurves(): List<Pair<String, List<Float>>> {
        val l = p.getStr("curves", "").lines().map { it.split('\t') }.filter { it.size == 11 }.map { r -> r[0] to r.drop(1).map { it.toFloatOrNull() ?: 0f } }
        return if (l.firstOrNull()?.first == MINE) l else listOf(MINE to SoundSet.FLAT) + l
    }

    fun setCurve(name: String, gains: List<Float>) {
        val n = name.trim().replace('\t', ' ').replace('\n', ' ')
        curves = if (curves.any { it.first == n }) curves.map { if (it.first == n) n to gains else it } else curves + (n to gains)
        p.putStr("curves", curves.joinToString("\n") { (a, g) -> (listOf(a) + g.map { "$it" }).joinToString("\t") })
    }

    /** The equaliser's curve now, whether a preset or your own. */
    val curve: List<Float> get() = eqPreset.v.let { if (it < SoundSet.PRESETS.size) SoundSet.preset(it) else curves.getOrNull(it - SoundSet.PRESETS.size)?.second ?: SoundSet.FLAT }
    val curveNames: List<String> get() = SoundSet.PRESETS + curves.map { it.first }

    /** Your headphones, the ones in use first. */
    var phones by mutableStateOf(loadPhones())
        private set

    private fun loadPhones() = p.getStr("phones", "").lines().mapNotNull(Phones::decode)
    fun pickPhones(x: Phones) { savePhones((listOf(x) + phones.filter { it.path != x.path }).take(8)) }
    fun dropPhones(x: Phones) { savePhones(phones.filter { it.path != x.path }) }
    private fun savePhones(l: List<Phones>) { phones = l; p.putStr("phones", l.joinToString("\n") { it.encode() }) }

    /** All of it, ready for the decks. */
    val sound: SoundSet get() {
        val eq = if (eqOn.on) curve else SoundSet.FLAT
        val level = if (!eqOn.on) 0f else if (eqLevel.v == 1) SoundSet.safe(eq) else eqLevel.v.toFloat()
        return SoundSet(soundFx.v, eq, level, clearBass.v, phones.firstOrNull()?.takeIf { phonesOn.on }, evenVolume.on, skipSilence.on, speed.v / 100f, pitch.v)
    }

    /** Songs left out of the library by Find duplicates. */
    var hidden by mutableStateOf(p.getStr("hidden", "").lines().filter { it.isNotBlank() }.toSet())
        private set

    fun unhide() { hidden = emptySet(); p.putStr("hidden", "") }
    fun hide(ids: Set<String>) { hidden = hidden + ids; p.putStr("hidden", hidden.joinToString("\n")) }

    /** Where Discover's charts come from: a code in [REGIONS], "" for Global. Starts as the device's country. */
    var region by mutableStateOf(p.getStr("region", REGIONS.firstOrNull { it.first == p.country }?.first ?: ""))
        private set

    fun pickRegion(code: String) { region = code; p.putStr("region", code); storeCountry = code.ifEmpty { "US" } }

    init { storeCountry = region.ifEmpty { "US" } }

    /** Folders (as the scan names them) whose songs are left out. */
    var excluded by mutableStateOf(p.getStr("excluded", "").split('\n').filter { it.isNotBlank() }.toSet())
        private set

    /** Recent searches, newest first. */
    var searches by mutableStateOf(p.getStr("searches", "").lines().filter { it.isNotBlank() })
        private set

    /** Reads every setting again, after a backup was restored. */
    fun reload() {
        all.forEach { it.reload() }
        pickRegion(p.getStr("region", region))
        curves = loadCurves(); phones = loadPhones()
        searches = p.getStr("searches", "").lines().filter { it.isNotBlank() }
    }

    fun addSearch(q: String) {
        val s = q.trim().replace('\n', ' ')
        if (s.length < 2) return
        searches = (listOf(s) + searches.filter { !it.equals(s, true) }).take(8)
        p.putStr("searches", searches.joinToString("\n"))
    }

    fun clearSearches() { searches = emptyList(); p.putStr("searches", "") }

    fun toggleFolder(f: String) {
        excluded = if (f in excluded) excluded - f else excluded + f
        p.putStr("excluded", excluded.joinToString("\n"))
    }
}

/** The curve you drag yourself. */
const val MINE = "My curve"

/** Songs as text, one per line. */
fun encodeTracks(ts: List<Track>) = ts.joinToString("\n") {
    listOf(it.id, it.title, it.artist, it.album, it.durationMs.toString(), it.uri, it.artRef, it.genre, it.year.toString(), it.addedAt.toString())
        .joinToString("\t") { s -> s.replace('\t', ' ').replace('\n', ' ') }
}

fun decodeTracks(text: String) = text.lines().mapNotNull { l ->
    val f = l.split('\t')
    if (f.size < 7) null else Track(f[0], f[1], f[2], f[3], f[4].toLongOrNull() ?: 0, f[5], f[6],
        genre = f.getOrElse(7) { "" }, year = f.getOrNull(8)?.toIntOrNull() ?: 0, addedAt = f.getOrNull(9)?.toLongOrNull() ?: 0)
}

/** A saved list of whole songs, newest first (liked songs, recently played), so online songs play again later. */
class TrackStore(private val p: Platform, private val store: String, private val cap: Int = 100_000) {
    var tracks by mutableStateOf(decodeTracks(p.getStr(store, "")))
        private set

    fun reload() { tracks = decodeTracks(p.getStr(store, "")) }

    private fun key(t: Track) = "${t.title.lowercase()}|${t.artist.lowercase()}"
    fun has(t: Track) = tracks.any { key(it) == key(t) }

    fun toggle(t: Track) {
        tracks = if (has(t)) tracks.filter { key(it) != key(t) } else listOf(t) + tracks
        save()
    }

    /** Puts [t] first (moving it if it is already here). */
    fun push(t: Track) {
        tracks = (listOf(t) + tracks.filter { key(it) != key(t) }).take(cap)
        save()
    }

    /** Adds [t] at the end, if it is not here yet (playlists keep the order songs were added). */
    fun add(t: Track) { if (!has(t)) { tracks = tracks + t; save() } }
    fun remove(t: Track) { tracks = tracks.filter { key(it) != key(t) }; save() }
    /** Adds every song in [ts] not here yet, or with [on] false takes them all out (one save either way). */
    fun setAll(ts: List<Track>, on: Boolean) {
        val keys = ts.map(::key).toSet()
        tracks = if (on) tracks + ts.filter { !has(it) }.distinctBy(::key) else tracks.filter { key(it) !in keys }
        save()
    }
    /** Leaves only the songs [ok] says yes to. */
    fun keep(ok: (Track) -> Boolean) { tracks = tracks.filter(ok); save() }
    fun clear() { tracks = emptyList(); save() }

    private fun save() = p.putStr(store, encodeTracks(tracks))
}

/**
 * The person's own playlists, in their order: a list of names, each with its own [TrackStore].
 * A smart one keeps its rules under "smart:<name>" instead. A playlist can sit in a folder.
 */
class Playlists(private val p: Platform) {
    var names by mutableStateOf(load())
        private set
    /** Playlist name to folder name. */
    private var folder by mutableStateOf(loadFolders())
    private var smarts by mutableStateOf(loadSmarts())
    private val stores = HashMap<String, TrackStore>()

    private fun load() = p.getStr("playlists", "").lines().filter { it.isNotBlank() }
    private fun loadFolders() = p.getStr("plFolders", "").lines().filter { '\t' in it }.associate { it.substringBefore('\t') to it.substringAfter('\t') }
    private fun loadSmarts() = names.mapNotNull { n -> p.getStr("smart:$n", "").ifEmpty { null }?.let(Smart::decode)?.let { n to it } }.toMap()

    fun songs(name: String): TrackStore = stores.getOrPut(name) { TrackStore(p, "pl:$name") }
    fun smart(name: String): Smart? = smarts[name]
    /** The ones songs can be added to. */
    val own: List<String> get() = names.filter { it !in smarts }
    fun folderOf(name: String): String? = folder[name]
    val folders: List<String> get() = names.mapNotNull { folder[it] }.distinct()

    fun reload() { stores.clear(); names = load(); folder = loadFolders(); smarts = loadSmarts() }

    private fun save(l: List<String>) { names = l; p.putStr("playlists", l.joinToString("\n")) }
    private fun saveFolders(m: Map<String, String>) { folder = m; p.putStr("plFolders", m.entries.joinToString("\n") { "${it.key}\t${it.value}" }) }
    private fun clean(s: String) = s.trim().replace('\n', ' ').replace('\t', ' ')

    fun create(name: String) {
        val n = clean(name)
        if (n.isEmpty() || n in names) return
        save(names + n)
    }

    /** Makes a smart playlist, or changes [old] into it. False when the name is taken. */
    fun saveSmart(name: String, s: Smart, old: String? = null): Boolean {
        val n = clean(name)
        if (n.isEmpty() || n != old && n in names) return false
        if (old != null && old != n) rename(old, n) else if (old == null) save(names + n)
        p.putStr("smart:$n", s.encode())
        smarts = smarts + (n to s)
        return true
    }

    /** False when the new name is empty or taken. */
    fun rename(old: String, name: String): Boolean {
        val n = clean(name)
        if (n == old) return true
        if (n.isEmpty() || n in names) return false
        val s = smarts[old]
        if (s != null) { p.putStr("smart:$n", s.encode()); p.putStr("smart:$old", ""); smarts = smarts - old + (n to s) }
        else { songs(n).setAll(songs(old).tracks, true); songs(old).clear(); stores.remove(old) }
        folder[old]?.let { saveFolders(folder - old + (n to it)) }
        save(names.map { if (it == old) n else it })
        return true
    }

    /** Puts [name] into folder [f], or out of any with null. */
    fun setFolder(name: String, f: String?) {
        val n = f?.let(::clean)
        saveFolders(if (n.isNullOrEmpty()) folder - name else folder + (name to n))
    }

    /** Puts the playlists in [order] into the places they take up now, in that order. */
    fun reorder(order: List<String>) {
        val set = order.toSet()
        val next = order.iterator()
        save(names.map { if (it in set) next.next() else it })
    }

    fun delete(name: String) {
        if (name in smarts) { p.putStr("smart:$name", ""); smarts = smarts - name } else songs(name).clear()
        if (name in folder) saveFolders(folder - name)
        save(names - name)
    }
}
