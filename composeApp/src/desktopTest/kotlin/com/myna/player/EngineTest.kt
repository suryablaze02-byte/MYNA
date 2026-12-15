package com.myna.player

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EngineTest {
    private class FakeDeck(val uri: String) : Deck {
        var pos = 0L
        override var ended = false
        override var failed = false
        var on = false
        override fun load(uri: String, startMs: Long) { pos = startMs }
        override fun play() { on = true }
        override fun pause() { on = false }
        override fun seek(ms: Long) { pos = ms }
        override var volume = 1f
        override val positionMs get() = pos
        override val durationMs = 200_000L
        override fun release() {}
    }

    private class FakePlatform(val store: MutableMap<String, String> = mutableMapOf()) : Platform {
        val decks = mutableListOf<FakeDeck>()
        var net = true
        var like = emptyList<Track>()
        override val isDesktop = true
        override suspend fun scan() = emptyList<Track>()
        override suspend fun art(track: Track): ImageBitmap? = null
        override fun newDeck(): Deck = FakeDeck("").also { decks += it }
        override fun getInt(key: String, def: Int) = store[key]?.toIntOrNull() ?: def
        override fun putInt(key: String, value: Int) { store[key] = "$value" }
        override fun getStr(key: String, def: String) = store[key] ?: def
        override fun putStr(key: String, value: String) { store[key] = value }
        override fun hour() = 0
        override fun sourceLabel() = ""
        override fun connected() = net
        override val online = object : Online {
            override val problem: String? = null
            override suspend fun songs(query: String, max: Int) = emptyList<Track>()
            override suspend fun list(l: OnlineList) = emptyList<Track>()
            override suspend fun similar(t: Track) = like
        }
    }

    private fun song(n: String) = Track(n, "Song $n", "Artist $n", "", 200_000, "https://x/$n", "")

    /** One thread, like the app's main thread. */
    private fun run(p: FakePlatform, body: suspend (Engine) -> Unit) = runBlocking {
        val scope = CoroutineScope(coroutineContext + Job())
        try { body(Engine(p, scope, Prefs(p))) } finally { scope.cancel() }
    }

    private suspend fun until(what: () -> Boolean) = withTimeout(8_000) { while (!what()) delay(20) }

    @Test fun queueOrder() = run(FakePlatform()) { e ->
        e.play(listOf(song("a"), song("b")))
        e.enqueue(song("c"), next = true)
        e.enqueue(song("d"), next = false)
        assertEquals("acbd", e.state.value.queue.joinToString("") { it.id })
        e.toggleShuffle(); e.enqueue(song("e"), next = true); e.toggleShuffle()
        assertEquals("aecbd", e.state.value.queue.joinToString("") { it.id })
    }

    @Test fun carriesOnAfterADrop() {
        val p = FakePlatform()
        run(p) { e ->
            e.play(listOf(song("a"), song("b")))
            p.decks[0].pos = 60_000
            delay(100)
            p.net = false
            p.decks[0].failed = true
            delay(1_500)
            assertEquals(1, p.decks.size, "waits while offline")
            p.net = true
            until { p.decks.size == 2 }
            assertEquals(60_000, p.decks[1].pos)
            assertEquals("a", e.state.value.current?.id)
        }
    }

    @Test fun cutShortIsNotTheEnd() {
        val p = FakePlatform()
        run(p) { e ->
            e.play(listOf(song("a"), song("b")))
            p.decks[0].pos = 90_000; p.decks[0].ended = true
            until { p.decks.size == 2 }
            assertEquals("a", e.state.value.current?.id)
        }
    }

    @Test fun givesUpOnASongThatNeverStarts() {
        val p = FakePlatform()
        run(p) { e ->
            e.play(listOf(song("a"), song("b")))
            until { p.decks.filter { it.pos == 0L && !it.failed }.forEach { if (e.state.value.current?.id == "a") it.failed = true }; e.state.value.current?.id == "b" }
            assertEquals(4, p.decks.size)
        }
    }

    @Test fun keepsPlayingSimilarSongs() {
        val p = FakePlatform().apply { like = listOf(song("a"), song("x"), song("y")) }
        run(p) { e ->
            e.play(listOf(song("a")))
            p.decks[0].pos = 170_000
            until { e.state.value.queue.size == 3 }
            assertEquals("axy", e.state.value.queue.joinToString("") { it.id })
        }
    }

    @Test fun remembersTheQueue() {
        val p = FakePlatform()
        run(p) { e ->
            e.play(listOf(song("a"), song("b")), 1, from = "Mix")
            p.decks[0].pos = 42_000
            delay(100); e.toggle(); delay(100)
        }
        val again = FakePlatform(p.store)
        run(again) { e ->
            val s = e.state.value
            assertEquals("b", s.current?.id); assertEquals(42_000, s.positionMs); assertEquals("Mix", s.from)
            assertFalse(s.playing); assertTrue(again.decks.isEmpty())
            e.toggle()
            assertEquals(42_000, again.decks.single().pos)
        }
    }

    @Test fun longQueueKeepsItsPlace() {
        val p = FakePlatform()
        run(p) { e -> e.play(List(2_000) { song("$it") }, 1_500); delay(150) }
        run(FakePlatform(p.store)) { e -> assertEquals("1500", e.state.value.current?.id) }
    }

    @Test fun backupComesBack() {
        val p = FakePlatform()
        run(p) { e ->
            val scope = CoroutineScope(Dispatchers.Unconfined)
            val lib = Library(p, scope, Prefs(p))
            lib.likes.toggle(song("a"))
            lib.likes.toggle(song("f").copy(uri = "content://media/7"))
            lib.playlists.create("Road\\trip"); lib.playlists.songs("Road\\trip").add(song("b"))
            val text = Backup.make(p, lib)
            val q = FakePlatform()
            val other = Library(q, scope, Prefs(q))
            other.playlists.create("Old")
            Backup.restore(text, q, other, e)
            assertEquals(listOf("Road\\trip"), other.playlists.names)
            assertEquals("b", other.playlists.songs("Road\\trip").tracks.single().id)
            assertEquals(setOf("a", "f"), other.likes.tracks.map { it.id }.toSet())
            assertTrue(other.likes.tracks.all { it.online }, "a file from another device is streamed")
            assertFalse(Backup.valid("hello"))
        }
    }
}
