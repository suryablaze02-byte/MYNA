package com.myna.player

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaDescription
import android.media.browse.MediaBrowser.MediaItem
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.Process
import android.service.media.MediaBrowserService
import androidx.compose.ui.graphics.asAndroidBitmap
import com.myna.player.ui.songList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Android Auto. The car draws the screens; MYNA gives it four tabs to browse, the queue, two buttons
 * (like, lyrics), and the line being sung in place of the title.
 *
 * Ids: "play:<what>" plays a whole list, "song:<what>", a line break and a song id
 * plays a list from that song, anything else opens.
 * <what> is a [songList] id, "shelf:<name>", "recent", "now" or "release:<album id>".
 */
class Car(private val app: MynaApplication) {
    private val lib get() = app.library
    private val pr get() = app.library.prefs

    /** The phone is connected to a car right now. */
    private var connected = false
    private var lyrics = Lyrics.NONE
    private var lyricsFor: String? = null
    private var finding: Job? = null

    init {
        val changed = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = check() }
        val f = IntentFilter("androidx.car.app.connection.action.CAR_CONNECTION_UPDATED")
        if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(changed, f, Context.RECEIVER_EXPORTED) else app.registerReceiver(changed, f)
        check()
        app.scope.launch { app.engine.state.collect { follow(it) } }
    }

    /** Asks Android Auto whether it is running. */
    private fun check() {
        app.scope.launch {
            val now = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.query(Uri.parse("content://androidx.car.app.connection"), arrayOf("CarConnectionState"), null, null, null)
                        ?.use { it.moveToFirst() && it.getInt(0) != 0 } == true
                }.getOrDefault(false)
            }
            if (now != connected) { connected = now; app.controls.playback() }
        }
    }

    private fun follow(s: PlayerState) {
        val t = s.current
        if (!connected || !pr.carLyrics.on || t == null) { app.controls.line = null; return }
        if (lyricsFor != t.id) {
            lyricsFor = t.id
            lyrics = Lyrics.NONE
            finding?.cancel()
            finding = app.scope.launch { lyrics = Lyrics.forTrack(app.platform, t, pr.lyricsDl.on) }
        }
        app.controls.line = lyrics.lines.getOrNull(lyrics.at(s.positionMs))?.second?.takeIf { it != "♪" }
    }

    /** The car's own buttons. On the phone they would only crowd the notification. */
    fun buttons(): List<PlaybackState.CustomAction> {
        val t = app.engine.state.value.current
        if (!connected || t == null) return emptyList()
        val liked = lib.likes.has(t)
        return listOf(
            PlaybackState.CustomAction.Builder("like", if (liked) "Unlike" else "Like", if (liked) R.drawable.ic_heart_on else R.drawable.ic_heart).build(),
            PlaybackState.CustomAction.Builder("lyrics", if (pr.carLyrics.on) "Hide lyrics" else "Show lyrics", R.drawable.ic_lyrics).build(),
        )
    }

    fun button(a: String) {
        when (a) {
            "like" -> app.engine.state.value.current?.let { lib.likes.toggle(it) }
            "lyrics" -> pr.carLyrics.set(if (pr.carLyrics.on) 0 else 1)
        }
        app.controls.playback()
    }

    /** The name and songs of a <what>. */
    private suspend fun songs(what: String): Pair<String, List<Track>> = when {
        what == "recent" -> "Recently played" to lib.recent.tracks.take(50)
        what.startsWith("shelf:") -> what.removePrefix("shelf:").let { n -> n to (lib.discover.mixes.value + lib.discover.shelves.value).firstOrNull { it.title == n }?.tracks.orEmpty() }
        what.startsWith("release:") -> lib.discover.releases.value.firstOrNull { "release:${it.id}" == what }.let { a -> a?.title.orEmpty() to a?.let { app.platform.online?.album(it) }.orEmpty() }
        else -> songList(lib, app.platform.nowMs(), what, lib.tracks.value)
    }

    fun play(id: String) {
        if (id == "play:now") return app.controls.command(MediaControls.PLAY)
        app.scope.launch {
            val one = id.startsWith("song:")
            val what = id.substringAfter(':').let { if (one) it.substringBefore('\n') else it }
            val (name, list) = songs(what)
            app.engine.play(list, if (one) list.indexOfFirst { it.id == id.substringAfter('\n') } else 0, from = name)
        }
    }

    /** "Play … on MYNA": a playlist by that name, else an artist, else a song, else the best match online. */
    fun playSearch(q: String) {
        val want = q.trim()
        if (want.isEmpty()) {
            if (app.engine.state.value.current != null) return app.controls.command(MediaControls.PLAY)
            return app.engine.play(lib.likes.tracks.ifEmpty { lib.tracks.value }.shuffled(), 0, from = "Liked songs")
        }
        app.scope.launch {
            val list = lib.playlists.names.firstOrNull { it.equals(want, true) }
            val all = lib.everything(lib.tracks.value)
            val artist = all.filter { it.artist.equals(want, true) }
            val words = want.lowercase().split(' ')
            val named = all.filter { t -> "${t.title} ${t.artist}".lowercase().let { s -> words.all { it in s } } }
            val own = artist.shuffled().ifEmpty { named }
            val found = when {
                list != null -> songs("pl:$list").second
                own.size >= 10 -> own
                // A few songs of your own are topped up, so the music doesn't end after them.
                else -> (own + runCatching { app.platform.online?.songs(want, 25) }.getOrNull().orEmpty()).distinctBy { it.songKey }
            }
            app.engine.play(found, 0, from = list ?: want)
        }
    }

    // ------------------------------------------------------------ browsing

    private fun item(id: String, title: String, sub: String, art: Uri?, open: Boolean, group: String? = null) = MediaItem(
        MediaDescription.Builder().setMediaId(id).setTitle(title).setSubtitle(sub).setIconUri(art)
            .apply { if (group != null) setExtras(Bundle().apply { putString("android.media.browse.CONTENT_STYLE_GROUP_TITLE_HINT", group) }) }.build(),
        if (open) MediaItem.FLAG_BROWSABLE else MediaItem.FLAG_PLAYABLE,
    )

    private fun icon(name: String) = Uri.parse("android.resource://com.myna.player/drawable/$name")
    private fun count(n: Int) = if (n == 1) "1 song" else "$n songs"

    private fun listItem(what: String, title: String, sub: String = ""): MediaItem {
        val ts = songList(lib, app.platform.nowMs(), what, lib.tracks.value).second
        return item(what, title, sub + count(ts.size), ts.firstOrNull()?.let(CarArt::uri), open = true)
    }

    private fun playlist(n: String) = listItem("pl:$n", n, if (lib.playlists.smart(n) != null) "Smart · " else "")

    suspend fun children(id: String): List<MediaItem> {
        val d = lib.discover
        val pls = lib.playlists
        return when {
            id == ROOT -> listOf(
                item("home", "Home", "", icon("ic_car_home"), open = true), item("discover", "Discover", "", icon("ic_car_discover"), open = true),
                item("liked", "Liked", "", icon("ic_heart"), open = true), item("lists", "Playlists", "", icon("ic_car_lists"), open = true),
            )
            id == "home" -> listOfNotNull(app.engine.state.value.current?.let { item("play:now", "Continue", it.title, CarArt.uri(it), open = false) }) +
                d.mixes.value.map { item("play:shelf:${it.title}", it.title, it.why, CarArt.uri(it.tracks.first()), open = false) } +
                listOfNotNull(lib.recent.tracks.firstOrNull()?.let { item("recent", "Recently played", count(lib.recent.tracks.size.coerceAtMost(50)), CarArt.uri(it), open = true) }) +
                listItem("added", "Recently added")
            id == "discover" -> d.shelves.value.map { item("shelf:${it.title}", it.title, it.source, CarArt.uri(it.tracks.first()), open = true) } +
                d.releases.value.map { item("play:release:${it.id}", it.title, it.artist, CarArt.uri(it.coverTrack), open = false, group = "New from your artists") }
            id == "lists" -> pls.folders.map { f -> item("plfolder:$f", f, "Folder · ${pls.names.count { pls.folderOf(it) == f }}", icon("ic_folder"), open = true) } +
                pls.names.filter { pls.folderOf(it) == null }.map(::playlist) + listItem("repeat", "On repeat")
            id.startsWith("plfolder:") -> pls.names.filter { pls.folderOf(it) == id.removePrefix("plfolder:") }.map(::playlist)
            // shortcut: the first 200 songs, as a longer answer could be too big to send; page it if someone needs more.
            else -> songs(id).second.take(200).map { item("song:$id\n${it.id}", it.title, it.artist, CarArt.uri(it), open = false) }
        }
    }

    companion object { const val ROOT = "root" }
}

/** What Android Auto connects to. */
class CarService : MediaBrowserService() {
    private val scope = MainScope()
    private val app get() = application as MynaApplication

    override fun onCreate() {
        super.onCreate()
        sessionToken = app.controls.token
        val lib = app.library
        // The car can start MYNA without its screen ever opening.
        val audio = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        if (lib.tracks.value.isEmpty() && checkSelfPermission(audio) == PackageManager.PERMISSION_GRANTED) lib.rescan()
        if (lib.discover.shelves.value.isEmpty()) lib.discover.refresh()
        scope.launch { lib.discover.mixes.drop(1).collect { notifyChildrenChanged("home") } }
        scope.launch { lib.discover.releases.drop(1).collect { notifyChildrenChanged("discover") } }
        scope.launch { lib.discover.shelves.drop(1).collect { notifyChildrenChanged("discover") } }
        scope.launch { lib.tracks.drop(1).collect { notifyChildrenChanged("home"); notifyChildrenChanged("lists") } }
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    /** Only the car, the voice assistant and the system may look: the lists are the user's own. */
    override fun onGetRoot(client: String, uid: Int, hints: Bundle?): BrowserRoot? {
        val ok = uid == Process.myUid() || uid == Process.SYSTEM_UID || client in ALLOWED && packageManager.getPackagesForUid(uid)?.contains(client) == true
        if (!ok) return null
        // 2 is a grid of covers, 1 a list.
        return BrowserRoot(Car.ROOT, Bundle().apply {
            putBoolean("android.media.browse.CONTENT_STYLE_SUPPORTED", true)
            putInt("android.media.browse.CONTENT_STYLE_BROWSABLE_HINT", 2)
            putInt("android.media.browse.CONTENT_STYLE_PLAYABLE_HINT", 2)
        })
    }

    override fun onLoadChildren(id: String, result: Result<MutableList<MediaItem>>) {
        result.detach()
        scope.launch { result.sendResult(runCatching { app.controls.car!!.children(id) }.getOrDefault(emptyList()).toMutableList()) }
    }

    private companion object {
        val ALLOWED = setOf(
            "com.google.android.projection.gearhead", "com.google.android.googlequicksearchbox", "com.google.android.carassistant",
            "com.google.android.apps.bard", "com.android.systemui", "com.android.bluetooth", "com.google.android.bluetooth",
        )
    }
}

/** Hands covers to the car, which can't reach MYNA's own. Only songs MYNA has just listed can be asked for. */
class CarArt : ContentProvider() {
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val key = uri.lastPathSegment ?: return null
        val t = known[key] ?: return null
        val f = File(context!!.cacheDir, "car/$key.jpg")
        if (!f.exists()) {
            val b = runBlocking { (context!!.applicationContext as MynaApplication).platform.art(t) }?.asAndroidBitmap() ?: return null
            f.parentFile?.mkdirs()
            // Written beside and moved in, so a second reader never gets half a picture.
            val part = File(f.path + "." + System.nanoTime())
            part.outputStream().use { b.copy(Bitmap.Config.ARGB_8888, false).compress(Bitmap.CompressFormat.JPEG, 88, it) }
            part.renameTo(f)
        }
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun onCreate() = true
    override fun getType(uri: Uri) = "image/jpeg"
    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = null
    override fun insert(u: Uri, v: ContentValues?) = null
    override fun delete(u: Uri, s: String?, a: Array<String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0

    companion object {
        private val known = ConcurrentHashMap<String, Track>()
        fun uri(t: Track): Uri {
            val key = java.util.UUID.nameUUIDFromBytes("${t.title}|${t.artist}|${t.album}".toByteArray()).toString()
            known[key] = t
            return Uri.parse("content://com.myna.player.art/$key")
        }
    }
}
