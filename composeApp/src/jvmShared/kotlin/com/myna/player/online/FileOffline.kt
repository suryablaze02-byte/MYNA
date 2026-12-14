package com.myna.player.online

import com.myna.player.Offline
import com.myna.player.Track
import com.myna.player.online
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

/**
 * Saves online songs as files in [dir] (the audio YouTube streams, kept as is) and lists them in `index.txt`.
 * One song downloads at a time, in 1 MB ranges: googlevideo serves ranges at full speed but paces open reads.
 */
class FileOffline(private val dir: File) : Offline {
    private val index = File(dir.apply { mkdirs() }, "index.txt")
    private val _saved = MutableStateFlow(index.takeIf { it.isFile }?.readLines().orEmpty().filter { it.isNotBlank() && file(it).isFile }.toSet())
    override val saved: StateFlow<Set<String>> = _saved.asStateFlow()
    private val _progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    override val progress: StateFlow<Map<String, Float>> = _progress.asStateFlow()
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "MYNA save").apply { isDaemon = true } }

    private fun file(id: String) = File(dir, MessageDigest.getInstance("SHA-1").digest(id.toByteArray()).joinToString("") { "%02x".format(it) })

    override fun fileFor(t: Track): String? = if (t.id in _saved.value) file(t.id).takeIf { it.isFile }?.path else null

    override fun save(ts: List<Track>) {
        val todo = ts.filter { it.online && it.id !in _saved.value && it.id !in _progress.value }.distinctBy { it.id }
        _progress.update { m -> m + todo.associate { it.id to 0f } }
        todo.forEach { t -> worker.execute { fetchSafely(t) } }
    }

    override fun remove(ts: List<Track>) {
        ts.forEach { file(it.id).delete() }
        val ids = ts.map { it.id }.toSet()
        _saved.update { it - ids }
        writeIndex()
    }

    private fun fetchSafely(t: Track) {
        if (t.id !in _progress.value) return
        try {
            fetch(t, retry = true)
            _saved.update { it + t.id }
            writeIndex()
        } catch (e: Exception) {
            System.err.println("MYNA save ${t.title}: ${e.message}")
        } finally {
            _progress.update { it - t.id }
        }
    }

    private fun fetch(t: Track, retry: Boolean) {
        val video = SongLinks.videoIdFor(t.uri) ?: throw IOException("Not a YouTube song")
        val s = YouTubeStreams.resolve(video)
        val tmp = File(dir, file(t.id).name + ".part")
        var refused = false
        try {
            tmp.outputStream().use { out ->
                val total = s.contentLength
                var at = 0L
                do {
                    val c = URL(s.url).openConnection() as HttpURLConnection
                    c.connectTimeout = 10_000; c.readTimeout = 20_000
                    s.headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
                    if (total != null) c.setRequestProperty("Range", "bytes=$at-${minOf(total, at + CHUNK) - 1}")
                    val code = c.responseCode
                    if (code !in 200..299) {
                        c.disconnect()
                        if (code in listOf(403, 410) && retry) { refused = true; break }
                        throw IOException("HTTP $code")
                    }
                    c.inputStream.use { at += it.copyTo(out) }
                    c.disconnect()
                    if (total != null) _progress.update { it + (t.id to (at.toFloat() / total).coerceIn(0f, 1f)) }
                } while (total != null && at < total)
            }
            if (!refused && !tmp.renameTo(file(t.id))) throw IOException("Couldn't keep the file")
        } finally {
            tmp.delete()
        }
        // An expired stream link: get a fresh one and start again, once.
        if (refused) { YouTubeStreams.forgetUrl(s.url); fetch(t, retry = false) }
    }

    @Synchronized private fun writeIndex() = index.writeText(_saved.value.joinToString("\n"))

    private companion object { const val CHUNK = 1024L * 1024 }
}
