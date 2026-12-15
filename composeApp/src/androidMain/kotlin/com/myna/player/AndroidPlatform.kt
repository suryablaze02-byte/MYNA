package com.myna.player

import kotlin.math.roundToInt
import android.media.AudioManager
import android.app.Application
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.myna.player.online.WebOnline
import com.myna.player.online.OnlineMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.withContext
import java.util.Calendar

/** Holds the player and library for the whole process, so music keeps going when the screen is closed. */
class MynaApplication : Application() {
    lateinit var platform: AndroidPlatform
    lateinit var engine: Engine
    lateinit var library: Library
    lateinit var controls: MediaControls
    lateinit var scope: kotlinx.coroutines.CoroutineScope

    override fun onCreate() {
        super.onCreate()
        scope = MainScope()
        platform = AndroidPlatform(this)
        val prefs = Prefs(platform)
        engine = Engine(platform, scope, prefs)
        library = Library(platform, scope, prefs)
        engine.onPlayed = library::played
        platform.applySound(prefs.sound)
        controls = MediaControls(this, engine, platform, scope)
        AudioFocus(this, engine, scope)
        controls.car = Car(this)
        PlayerWidget.follow(this)
    }
}

class AndroidPlatform(private val ctx: Context) : Platform {
    override val isDesktop = false
    override val country: String = java.util.Locale.getDefault().country.ifEmpty { "US" }
    private val prefs = ctx.getSharedPreferences("myna", Context.MODE_PRIVATE)

    override suspend fun scan(): List<Track> = withContext(Dispatchers.IO) {
        val proj = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.TRACK, MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.YEAR,
        )
        val out = ArrayList<Track>()
        ctx.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, proj,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} > 5000", null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                val artist = c.getString(2)?.takeUnless { it == "<unknown>" } ?: "Unknown artist"
                out += Track(
                    id = id.toString(),
                    title = c.getString(1) ?: "Unknown",
                    artist = artist,
                    album = c.getString(3) ?: "Unknown album",
                    durationMs = c.getLong(5),
                    uri = uri.toString(),
                    artRef = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), c.getLong(4)).toString(),
                    trackNo = c.getInt(6) % 1000,
                    addedAt = c.getLong(7),
                    folder = c.getString(8)?.substringBeforeLast('/')?.removePrefix("/storage/emulated/0/").orEmpty(),
                    year = c.getInt(9),
                )
            }
        }
        out
    }

    override suspend fun art(track: Track): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            if (track.online) {
                val url = track.artRef.ifEmpty { null } ?: WebOnline.officialArt(track.title, track.artist)
                return@runCatching (url?.let(::image) ?: track.id.takeIf { it.startsWith("yt:") }?.let { youTubeArt(it.removePrefix("yt:")) })?.asImageBitmap()
            }
            val bmp = if (Build.VERSION.SDK_INT >= 29) {
                ctx.contentResolver.loadThumbnail(Uri.parse(track.uri), Size(512, 512), null)
            } else {
                ctx.contentResolver.openInputStream(Uri.parse(track.artRef))?.use(BitmapFactory::decodeStream)
            }
            // No cover in the file: look the album's official one up, when Settings allow it.
            bmp?.asImageBitmap() ?: if (getInt("downloadCovers", 1) == 1 && track.artist != "Unknown artist")
                WebOnline.officialArt(track.title, track.artist)?.let(::image)?.asImageBitmap() else null
        }.getOrNull()
    }

    private val sound = AndroidSound(ctx)
    override fun newDeck(): Deck = ExoDeck(ctx, sound)
    override fun applySound(s: SoundSet) = sound.apply(s)
    override val hasDolby get() = sound.hasDolby
    override fun openDolby() = sound.openDolby()
    override suspend fun lyrics(title: String, artist: String, durationSec: Long): String? =
        withContext(Dispatchers.IO) { WebOnline.lyrics(title, artist, durationSec) }
    override fun openOutput() {
        // Android 14+ has a system output switcher; the old settings panel is gone there.
        val shown = if (android.os.Build.VERSION.SDK_INT >= 34) runCatching { android.media.MediaRouter2.getInstance(ctx).showSystemOutputSwitcher() }.getOrDefault(false)
        else runCatching {
            ctx.startActivity(Intent("com.android.settings.panel.action.MEDIA_OUTPUT").putExtra("com.android.settings.panel.extra.PACKAGE_NAME", ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (!shown) runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private val am = ctx.getSystemService(AudioManager::class.java)
    private fun devices() = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).mapNotNull { d ->
        val kind = when (d.type) {
            android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> 0
            android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, 26, 27 -> 1 // 26, 27: Bluetooth LE headset / speaker
            android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET, android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> 2
            android.media.AudioDeviceInfo.TYPE_USB_HEADSET, android.media.AudioDeviceInfo.TYPE_USB_DEVICE -> 3
            else -> return@mapNotNull null
        }
        val name = when (kind) { 0 -> "This phone"; 2 -> "Headphones"; else -> d.productName?.toString().orEmpty().ifBlank { if (kind == 1) "Bluetooth" else "USB audio" } }
        d to OutDevice(d.id, name, kind)
    }.distinctBy { it.second.kind to it.second.name }
    override fun outputs() = devices().map { it.second }
    override fun currentOutput(): Int {
        val all = outputs()
        sound.preferred?.let { p -> all.firstOrNull { it.id == p.id }?.let { return it.id } }
        // Android plays on the newest headphones when nothing is picked.
        return (all.firstOrNull { it.kind == 1 } ?: all.firstOrNull { it.kind != 0 } ?: all.firstOrNull())?.id ?: 0
    }
    override fun setOutput(id: Int) { sound.preferred = devices().firstOrNull { it.second.id == id }?.first }
    override fun volume() = am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    override fun setVolume(v: Float) = am.setStreamVolume(AudioManager.STREAM_MUSIC, (v * am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).roundToInt(), 0)
    override fun clock(ms: Long): String = android.text.format.DateFormat.getTimeFormat(ctx).format(java.util.Date(ms))
    override fun getInt(key: String, def: Int) = prefs.getInt(key, def)
    override fun putInt(key: String, value: Int) = prefs.edit().putInt(key, value).apply()
    override fun hour() = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    override fun sourceLabel() = "All music on this phone"

    /** The play history has its own file: it is big, and the other one is rewritten every few seconds while music plays. */
    private val big = ctx.getSharedPreferences("myna-history", Context.MODE_PRIVATE)
    init { prefs.getString("history", null)?.let { big.edit().putString("history", it).commit(); prefs.edit().remove("history").apply() } }
    private fun store(key: String) = if (key == "history") big else prefs
    override fun getStr(key: String, def: String) = store(key).getString(key, def) ?: def
    override fun putStr(key: String, value: String) = store(key).edit().putString(key, value).apply()
    override val online: Online = WebOnline(this)
    override val updater: AndroidUpdates by lazy { AndroidUpdates(ctx) }
    override val offline by lazy { com.myna.player.online.FileOffline(java.io.File(ctx.filesDir, "saved")) }
    override fun nowMs() = System.currentTimeMillis()
    override fun zone(ms: Long) = java.util.TimeZone.getDefault().getOffset(ms).toLong()

    /** The open screen, which can show Android's file pickers. */
    var files: MainActivity? = null
    override fun saveText(name: String, text: String, done: (Boolean) -> Unit) = files?.saveText(name, text, done) ?: done(false)
    override fun openFile(done: (ByteArray?) -> Unit) = files?.openFile(done) ?: done(null)
    override fun sharePicture(name: String, image: ImageBitmap) {
        val f = java.io.File(ctx.cacheDir, "share/$name.png").apply { parentFile?.mkdirs() }
        f.outputStream().use { image.asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "com.myna.player.files", f)
        ctx.startActivity(Intent.createChooser(
            Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).apply { clipData = android.content.ClipData.newRawUri("", uri) }.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null,
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    @android.annotation.SuppressLint("MissingPermission") // asked for just before
    override suspend fun listen(seconds: Int): ShortArray? {
        val ok = kotlinx.coroutines.suspendCancellableCoroutine { c -> files?.askMic { if (c.isActive) c.resumeWith(Result.success(it)) } ?: c.resumeWith(Result.success(false)) }
        if (!ok) return null
        return withContext(Dispatchers.IO) {
            val size = maxOf(android.media.AudioRecord.getMinBufferSize(16_000, android.media.AudioFormat.CHANNEL_IN_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT), 8192)
            val r = android.media.AudioRecord(android.media.MediaRecorder.AudioSource.MIC, 16_000, android.media.AudioFormat.CHANNEL_IN_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT, size)
            try {
                if (r.state != android.media.AudioRecord.STATE_INITIALIZED) return@withContext null
                r.startRecording()
                val out = ShortArray(16_000 * seconds)
                var n = 0
                while (n < out.size) {
                    coroutineContext.ensureActive()
                    val k = r.read(out, n, minOf(3200, out.size - n))
                    if (k <= 0) return@withContext null
                    n += k
                }
                out
            } finally { r.release() }
        }
    }

    override fun connected(): Boolean {
        val cm = ctx.getSystemService(android.net.ConnectivityManager::class.java) ?: return true
        return cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    override fun onWifi(): Boolean {
        val cm = ctx.getSystemService(android.net.ConnectivityManager::class.java) ?: return false
        return cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
    }

}

private fun image(url: String): android.graphics.Bitmap? = WebOnline.bytes(url)?.let {
    BitmapFactory.decodeByteArray(it, 0, it.size, BitmapFactory.Options().apply { inPreferredConfig = android.graphics.Bitmap.Config.RGB_565 })
}

/** The YouTube video's own picture, cut to the square in its middle (where the cover sits). */
private fun youTubeArt(videoId: String): android.graphics.Bitmap? {
    val b = image(WebOnline.youTubeThumb(videoId)) ?: return null
    val side = minOf(b.width, b.height * 3 / 4)
    return android.graphics.Bitmap.createBitmap(b, (b.width - side) / 2, (b.height - side) / 2, side, side)
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class ExoDeck(private val ctx: Context, private val sound: AndroidSound) : Deck {
    private val space = SpaceProcessor(sound.space)
    private val p = ExoPlayer.Builder(ctx, object : androidx.media3.exoplayer.DefaultRenderersFactory(ctx) {
        // MYNA's sound spaces run inside the player, so they work on every phone and speaker.
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean) =
            androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context).setAudioProcessorChain(SoundChain(space)).build()
    })
        .setMediaSourceFactory(DefaultMediaSourceFactory(OnlineMedia.dataSourceFactory(ctx)))
        .build().apply {
        // Two players run at once during a fade, so neither may take audio focus from the other.
        setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
            false,
        )
        setWakeMode(C.WAKE_MODE_LOCAL)
        // Both decks play into one session, where MYNA's sound effects sit.
        setAudioSessionId(sound.session)
        sound.attach(this)
    }

    private var uri = ""
    private var size = -1L
    override val quality: String get() {
        val f = p.audioFormat ?: return ""
        if (size < 0) size = if (uri.startsWith("content:")) runCatching {
            ctx.contentResolver.openAssetFileDescriptor(Uri.parse(uri), "r")?.use { it.length }
        }.getOrNull() ?: 0 else com.myna.player.online.Quality.bytes(uri)
        val bits = when (f.pcmEncoding) { C.ENCODING_PCM_16BIT -> 16; C.ENCODING_PCM_24BIT -> 24; C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 32; else -> 0 }
        return com.myna.player.online.Quality.label(f.sampleMimeType, f.sampleRate, bits, f.averageBitrate.coerceAtLeast(0), size, durationMs)
    }

    override fun load(uri: String, startMs: Long) {
        this.uri = uri; size = -1
        space.dsp.lead = startMs == 0L
        p.setMediaItem(MediaItem.fromUri(uri), startMs)
        p.prepare()
    }
    override fun play() = p.play()
    override fun pause() = p.pause()
    override fun seek(ms: Long) { space.dsp.lead = false; p.seekTo(ms) }
    override val quietMs get() = space.dsp.quietMs
    override var volume: Float
        get() = p.volume
        set(v) { p.volume = v }
    override val positionMs get() = p.currentPosition
    override val durationMs get() = p.duration.let { if (it == C.TIME_UNSET) -1L else it }
    override val ended get() = p.playbackState == Player.STATE_ENDED
    override val failed get() = p.playerError != null
    override fun release() { sound.detach(p); p.release() }
}
