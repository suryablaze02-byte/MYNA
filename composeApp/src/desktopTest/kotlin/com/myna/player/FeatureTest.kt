package com.myna.player

import androidx.compose.ui.graphics.ImageBitmap
import com.myna.player.online.SpotifyExport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Stats, smart playlists, folders, tags, the sound and the Spotify file. */
class FeatureTest {
    private class Store(val map: MutableMap<String, String> = mutableMapOf()) : Platform {
        override val isDesktop = true
        override suspend fun scan() = emptyList<Track>()
        override suspend fun art(track: Track): ImageBitmap? = null
        override fun newDeck(): Deck = error("no sound here")
        override fun getInt(key: String, def: Int) = map[key]?.toIntOrNull() ?: def
        override fun putInt(key: String, value: Int) { map[key] = "$value" }
        override fun getStr(key: String, def: String) = map[key] ?: def
        override fun putStr(key: String, value: String) { map[key] = value }
        override fun hour() = 0
        override fun sourceLabel() = ""
        override fun nowMs() = NOW
    }

    private fun library(p: Store) = Library(p, CoroutineScope(Dispatchers.Unconfined), Prefs(p))
    private fun song(n: String, artist: String = "A", year: Int = 0) = Track(n, n, artist, "", 200_000, "https://x/$n", "", year = year)

    @Test fun calendarAgreesWithJava() {
        for (day in -1000L..60_000L step 13) {
            val d = LocalDate.ofEpochDay(day)
            assertEquals(Triple(d.year, d.monthValue, d.dayOfMonth), Days.civil(day))
            assertEquals(day, Days.of(d.year, d.monthValue, d.dayOfMonth))
        }
        assertEquals(Days.of(2025, 12, 1), Days.of(2026, 0, 1))
        assertEquals(Days.of(2027, 1, 1), Days.of(2026, 13, 1))
    }

    @Test fun listeningUsesLocalDays() {
        val hour = 3_600_000L
        // 20:00 UTC on 30 November is already 1 December in India.
        val rows = listOf(Play("A", "x", Days.of(2026, 11, 30) * Days.MS + 20 * hour, 180_000), Play("A", "x", Days.of(2026, 11, 30) * Days.MS + 2 * hour, 60_000))
        val span = StatSpan.choices(Days.of(2026, 12, 15))[0]
        val l = Listening(rows, { 5 * hour + hour / 2 }, span.from, span.to)
        assertEquals(1, l.rows.size)
        assertEquals(3, l.minutes)
        assertEquals(1, l.hours[1])
        assertEquals(3L, l.days[Days.of(2026, 12, 1)])
        assertEquals(Days.of(2026, 11, 1) to Days.of(2026, 11, 15), span.before)
    }

    @Test fun smartPlaylist() {
        val p = Store()
        val lib = library(p)
        val ts = listOf(song("one", "Arijit Singh", 2013), song("two", "Arijit Singh, Pritam", 2020), song("three", "Dua Lipa", 2020))
        lib.likes.setAll(ts, true)
        repeat(3) { lib.history.add(ts[0]) }
        lib.tags.set(listOf(ts[1]), "Slow", true)
        fun names(vararg r: Rule, sort: Int = 3, max: Int = 0) = Smart(r.toList(), sort, max).songs(lib, emptyList(), NOW).map { it.title }
        assertEquals(listOf("one", "two"), names(Rule(Field.Artist, 0, "arijit singh")))
        assertEquals(listOf("two"), names(Rule(Field.Artist, 0, "Arijit Singh"), Rule(Field.Plays, 0, "2")))
        assertEquals(listOf("two"), names(Rule(Field.Tag, 0, "slow")))
        assertEquals(listOf("three", "two"), names(Rule(Field.Year, 2, "2015")))
        assertEquals(listOf("one"), names(Rule(Field.Last, 0, "7")))
        assertEquals(listOf("one"), names(sort = 1, max = 1))
        val s = Smart(listOf(Rule(Field.Artist, 1, "a\tb"), Rule(Field.Liked, 0)), 2, 25)
        assertEquals(Smart(listOf(Rule(Field.Artist, 1, "a b"), Rule(Field.Liked, 0)), 2, 25), Smart.decode(s.encode()))
    }

    @Test fun playlistsSurviveRenameMoveAndRestart() {
        val p = Store()
        val pls = Playlists(p)
        listOf("Gym", "Late night", "Road").forEach(pls::create)
        pls.songs("Gym").setAll(listOf(song("a"), song("b")), true)
        assertTrue(pls.saveSmart("Best", Smart(listOf(Rule(Field.Liked, 0)))))
        assertFalse(pls.saveSmart("Gym", Smart()))
        pls.setFolder("Gym", "Trips")
        assertTrue(pls.rename("Gym", "Workout"))
        assertFalse(pls.rename("Workout", "Road"))
        pls.reorder(listOf("Best", "Road", "Late night"))
        val again = Playlists(p)
        assertEquals(listOf("Workout", "Best", "Road", "Late night"), again.names)
        assertEquals(listOf("Workout", "Road", "Late night"), again.own)
        assertEquals("Trips", again.folderOf("Workout"))
        assertEquals(listOf("a", "b"), again.songs("Workout").tracks.map { it.title })
        assertNotNull(again.smart("Best"))
        again.delete("Best"); again.delete("Workout")
        assertEquals(emptyList(), Playlists(p).folders)
    }

    @Test fun backupBringsItAllBack() {
        val p = Store()
        val lib = library(p)
        lib.playlists.create("Gym"); lib.playlists.setFolder("Gym", "Trips")
        lib.playlists.saveSmart("Best", Smart(listOf(Rule(Field.Plays, 1, "5"))))
        lib.tags.set(listOf(song("a")), "Slow", true)
        lib.prefs.setCurve("Mine", List(10) { it.toFloat() })
        val text = Backup.make(p, lib)
        val q = Store()
        val to = library(q)
        Backup.restore(text, q, to, Engine(q, CoroutineScope(Dispatchers.Unconfined), to.prefs))
        assertEquals(listOf("Gym", "Best"), to.playlists.names)
        assertEquals("Trips", to.playlists.folderOf("Gym"))
        assertEquals(Rule(Field.Plays, 1, "5"), to.playlists.smart("Best")?.rules?.single())
        assertEquals(setOf("Slow"), to.tags.of(song("a")))
        assertEquals("Mine" to List(10) { it.toFloat() }, to.prefs.curves.last())
    }

    @Test fun duplicatesKeepOneAndCanComeBack() {
        val p = Store()
        val lib = library(p)
        lib.playlists.create("Gym")
        lib.playlists.songs("Gym").setAll(listOf(song("Hi"), song("Hi (Remastered)"), song("Other")), true)
        val (place, copies) = lib.duplicates().single()
        assertEquals("Gym", place)
        lib.keepOne(place, copies)
        assertEquals(listOf("Hi", "Other"), lib.playlists.songs("Gym").tracks.map { it.title })
    }

    // ------------------------------------------------------------ sound

    private fun tone(hz: Int, level: Double, sec: Double = 2.0, silentFirst: Int = 0): ShortArray =
        ShortArray(((silentFirst + sec * 44_100).toInt()) * 2) { i -> (i / 2).let { f -> if (f < silentFirst) 0 else (sin(2 * PI * hz * f / 44_100) * level * 32767).toInt().toShort() } }

    private fun play(set: SoundSet, pcm: ShortArray, lead: Boolean = false): ShortArray {
        val space = Space().apply { set(set) }
        val dsp = SpaceDsp(space).apply { reset(44_100); this.lead = lead }
        val input = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN).apply { asShortBuffer().put(pcm) }
        val out = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        dsp.process(input, out)
        out.flip()
        return ShortArray(out.remaining() / 2).also { out.asShortBuffer().get(it) }
    }

    /** How much louder the second half is than it went in, in dB. */
    private fun gain(set: SoundSet, hz: Int, level: Double = 0.1): Double {
        val out = play(set, tone(hz, level))
        val peak = out.drop(out.size / 2).maxOf { abs(it.toInt()) }
        return 20 * log10(peak / (level * 32767))
    }

    @Test fun bandsLiftTheirOwnPitch() {
        val up = SoundSet(eq = List(10) { if (it == 5) 6f else 0f })
        assertEquals(6.0, gain(up, 1000), 0.3)
        assertEquals(0.0, gain(up, 62), 0.3)
        assertEquals(-6.0, gain(SoundSet(eq = List(10) { if (it == 5) -6f else 0f }), 1000), 0.3)
        assertEquals(0.0, gain(SoundSet(), 1000), 0.01)
        assertTrue(gain(SoundSet(clearBass = 10), 40) - gain(SoundSet(clearBass = 10), 2000) > 7)
    }

    @Test fun loudSoundNeverCrackles() {
        val out = play(SoundSet(eq = List(10) { 12f }), tone(1000, 0.9))
        // A clipped wave has many samples stuck at the top; a turned-down one has none.
        assertEquals(0, out.count { abs(it.toInt()) >= 32767 })
    }

    @Test fun nothingToPlayIsFine() {
        // ExoPlayer starts each song by passing one empty buffer as both the input and the output.
        val empty = ByteBuffer.allocateDirect(0)
        for (set in listOf(SoundSet(), SoundSet(space = 1), SoundSet(skipSilence = true))) SpaceDsp(Space().apply { set(set) }).process(empty, empty)
    }

    @Test fun evenVolumeMeetsInTheMiddle() {
        fun end(level: Double): Double { val o = play(SoundSet(even = true), tone(500, level, 12.0)); return 20 * log10(o.takeLast(20_000).maxOf { abs(it.toInt()) } / 32767.0) }
        assertTrue(abs(end(0.7) - end(0.15)) < 1.5, "${end(0.7)} ${end(0.15)}")
    }

    @Test fun silentOpeningIsCut() {
        val pcm = tone(500, 0.5, 1.0, silentFirst = 44_100)
        assertEquals(44_100.0, play(SoundSet(skipSilence = true), pcm, lead = true).size / 2.0, 50.0)
        assertEquals(88_200, play(SoundSet(), pcm, lead = true).size / 2)
    }

    // ------------------------------------------------------------ Spotify's file

    @Test fun spotifyZip() {
        val o = ByteArrayOutputStream()
        ZipOutputStream(o).use { z ->
            fun put(n: String, t: String) { z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() }
            put("Spotify Account Data/Playlist1.json", """{"playlists":[{"name":"Gym","items":[{"track":{"trackName":"greedy","artistName":"Tate McRae","albumName":"x"}},{"track":null}]}]}""")
            put("Spotify Account Data/YourLibrary.json", """{"tracks":[{"artist":"Dua Lipa","album":"y","track":"Levitating"}]}""")
            put("Spotify Account Data/StreamingHistory_music_0.json", """[{"endTime":"2026-03-01 18:40","artistName":"A","trackName":"B","msPlayed":120000},{"endTime":"2026-03-01 18:41","artistName":"A","trackName":"B","msPlayed":900}]""")
            put("Streaming_History_Audio_2025_1.json", """[{"ts":"2025-01-02T03:04:05Z","ms_played":60000,"master_metadata_track_name":"C","master_metadata_album_artist_name":"D"},{"ts":"2025-01-02T03:04:05Z","ms_played":60000,"master_metadata_track_name":null}]""")
            put("Userdata.json", """{"email":"x"}""")
        }
        val d = SpotifyExport.read(o.toByteArray())
        assertEquals("Gym" to listOf("greedy"), d.playlists.single().let { it.first to it.second.map { t -> t.title } })
        assertEquals("Levitating", d.liked.single().title)
        assertEquals(setOf("B", "C"), d.plays.map { it.title }.toSet())
        assertEquals(java.time.Instant.parse("2025-01-02T03:04:05Z").toEpochMilli(), d.plays.first { it.title == "C" }.at)
        val lib = library(Store())
        assertEquals(2, lib.history.merge(d.plays))
        assertEquals(0, lib.history.merge(d.plays))
        assertTrue(SpotifyExport.read("junk".toByteArray()).empty)
    }

    @Test fun phonesSave() {
        val x = Phones("Sony WH-1000XM4", "over-ear", "a/b", -5.5f, List(10) { it - 5f })
        assertEquals(x, Phones.decode(x.encode()))
        assertNull(Phones.decode("x"))
    }

    private companion object { const val NOW = 1_797_400_000_000L }
}
