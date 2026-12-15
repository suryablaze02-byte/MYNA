package com.myna.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.myna.player.Days
import com.myna.player.Listening
import com.myna.player.Play
import com.myna.player.StatSpan
import com.myna.player.Track
import com.myna.player.dayOf
import com.myna.player.key
import com.myna.player.matchUri
import kotlinx.coroutines.launch

private val SHORT = Days.MONTHS.map { it.take(3) }
private fun date(day: Long) = Days.civil(day).let { (_, m, d) -> "$d ${SHORT[m - 1]}" }
private fun hour(h: Int) = "${if (h % 12 == 0) 12 else h % 12} ${if (h < 12) "am" else "pm"}"
private fun plays(n: Int) = if (n == 1) "1 play" else "$n plays"

/** 11,940 */
private fun num(n: Long) = n.toString().reversed().chunked(3).joinToString(",").reversed()

/** Draws a page part as usual and keeps it, so it can be shared as a picture on the page's own background. */
@Composable
private fun Modifier.keep(layer: GraphicsLayer): Modifier {
    val bg = LocalPal.current.tray.copy(alpha = 1f)
    return drawWithContent {
        layer.record { drawRect(bg); this@drawWithContent.drawContent() }
        drawLayer(layer)
    }
}

@Composable
private fun SmallBtn(v: ImageVector, text: String, lime: Boolean = false, onClick: () -> Unit) {
    val p = LocalPal.current
    Row(
        Modifier.edge(Rnd(14.dp)).clip(Rnd(14.dp)).background(if (lime) Lime else p.tile).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ico(v, 16.dp, if (lime) OnLime else p.ink)
        Spacer(Modifier.width(8.dp))
        Txt(text, 13, FontWeight.ExtraBold, if (lime) OnLime else p.ink)
    }
}

@Composable
private fun rememberListening(app: AppCtx, span: StatSpan): Listening {
    val rows = app.library.history.rows
    return remember(rows, span) { Listening(rows, app.platform::zone, span.from, span.to) }
}

/** The songs MYNA knows, by song and by artist, for covers. */
@Composable
private fun rememberKnown(app: AppCtx): Pair<Map<String, Track>, Map<String, Track>> {
    val lib by app.library.tracks.collectAsState()
    return remember(lib, app.library.recent.tracks, app.library.likes.tracks) {
        app.library.known(lib).let { k -> k.associateBy { it.key } to k.associateBy { it.artist } }
    }
}

/** A song that was played but isn't kept anywhere: enough to find and play it. */
private fun Play.track() = Track("hist:$key", title, artist, "", ms, matchUri(title, artist, null), "")

@Composable
fun StatsScreen(app: AppCtx) {
    val p = LocalPal.current
    val today = app.platform.dayOf(app.platform.nowMs())
    val choices = remember(today) { StatSpan.choices(today) }
    val span = app.nav.span ?: choices[0]
    val l = rememberListening(app, span)
    val (byKey, byArtist) = rememberKnown(app)
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val year = choices[2]
    val rewind = { app.nav.push(Page.RewindP("Rewind ${year.label}", year.from!!, year.to)) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PAD, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Header("Your stats", null, app, back = true) }
                val share: () -> Unit = { if (l.rows.isNotEmpty()) scope.launch { app.platform.sharePicture("MYNA stats", layer.toImageBitmap()) } }
                if (app.wide) {
                    SmallBtn(Ic.play, "Rewind ${year.label}", lime = true, onClick = rewind)
                    Spacer(Modifier.width(10.dp))
                    SmallBtn(Ic.share, "Share", onClick = share)
                } else HdrBtn(Ic.share, share)
            }
        }
        item { SpanChips(app, choices, span) }
        if (l.rows.isEmpty()) {
            item {
                Tile(Modifier.fillMaxWidth(), pad = 20.dp) {
                    Txt("Nothing yet", 20, FontWeight.ExtraBold)
                    Txt("A song counts once it has played 30 seconds.", 14, color = p.sub, lines = 2)
                }
            }
            return@LazyColumn
        }
        item {
            Column(Modifier.keep(layer), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile(Modifier.fillMaxWidth(), color = p.block, pad = 18.dp) {
                    val was = remember(span, app.library.history.rows) { span.before?.let { (a, b) -> Listening(app.library.history.rows, app.platform::zone, a, b).minutes } ?: 0 }
                    val change = if (was < 1) null else ((l.minutes - was) * 100 / was).let { "${kotlin.math.abs(it)}% ${if (it >= 0) "more" else "less"} than ${span.beforeName}" }
                    Txt("Minutes listened", 12, FontWeight.Bold, p.onBlock.copy(alpha = 0.7f))
                    Txt(num(l.minutes), 44, FontWeight.ExtraBold, if (p.dark) p.onBlock else Lime)
                    Txt(listOfNotNull(plays(l.rows.size), "${l.songs.size} different songs", change).joinToString(" · "), 13, FontWeight.Bold, p.onBlock.copy(alpha = 0.7f), lines = 2)
                }
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile(Modifier.weight(1f).fillMaxHeight()) {
                        Txt("Top artist", 12, FontWeight.Bold, p.sub)
                        Txt(l.artists.firstOrNull()?.first ?: "–", 17, FontWeight.ExtraBold, lines = 2)
                        Txt(plays(l.artists.firstOrNull()?.second ?: 0), 12, color = p.sub)
                    }
                    Tile(Modifier.weight(1f).fillMaxHeight(), color = p.soft) {
                        Txt("Top song", 12, FontWeight.Bold, p.sub)
                        Txt(l.songs.first().first.title, 17, FontWeight.ExtraBold, lines = 2)
                        Txt(plays(l.songs.first().second), 12, color = p.sub)
                    }
                }
            }
        }
        if (app.wide) item {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Clock(l, Modifier.weight(1f).fillMaxHeight(), fill = true)
                Month(l, span.to, Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            item { Clock(l, Modifier.fillMaxWidth(), fill = false) }
            item { Month(l, span.to, Modifier.fillMaxWidth()) }
        }
        fun open(kind: Int) { app.nav.topKind = kind; app.nav.push(Page.Top) }
        val songs: @Composable (Modifier) -> Unit = { m ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHead("Top songs", "All") { open(0) }
                val list = l.songs.take(5).map { (s, n) -> (byKey[s.key] ?: s.track()) to n }
                list.forEachIndexed { i, (t, n) -> TopRow(i, t, t.title, t.artist, n) { app.engine.play(list.map { it.first }, i, from = "Top songs") } }
            }
        }
        val artists: @Composable (Modifier) -> Unit = { m ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHead("Top artists", "All") { open(1) }
                l.artists.take(5).forEachIndexed { i, (a, n) -> TopRow(i, byArtist[a], a, null, n) { app.nav.push(Page.ArtistP(a)) } }
            }
        }
        if (app.wide) item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { songs(Modifier.weight(1f)); artists(Modifier.weight(1f)) } }
        else { item { songs(Modifier.fillMaxWidth()) }; item { artists(Modifier.fillMaxWidth()) } }
        item { MonthChart(app, today) }
        if (!app.wide) item { Row { ActionTile(Ic.play, "Rewind ${year.label}", true, rewind) } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpanChips(app: AppCtx, choices: List<StatSpan>, span: StatSpan) {
    val p = LocalPal.current
    var asking by remember { mutableStateOf(false) }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        choices.forEach { c -> Chip(c.label, span.label == c.label) { app.nav.span = c } }
        val own = choices.none { it.label == span.label }
        Chip(if (own) span.label else "Dates…", own) { asking = true }
    }
    if (asking) {
        val st = rememberDateRangePickerState()
        DatePickerDialog({ asking = false }, confirmButton = {
            val a = st.selectedStartDateMillis
            Box(
                Modifier.padding(12.dp).clip(Pill).background(if (a != null) Lime else p.line).clickable(a != null) {
                    val from = a!! / Days.MS
                    val to = (st.selectedEndDateMillis ?: a) / Days.MS
                    app.nav.span = StatSpan(if (from == to) date(from) else "${date(from)} – ${date(to)}", from, to)
                    asking = false
                }.padding(horizontal = 22.dp, vertical = 12.dp),
            ) { Txt("Show", 15, FontWeight.ExtraBold, if (a != null) OnLime else p.sub) }
        }) {
            DateRangePicker(st, Modifier.weight(1f), title = { Txt("Show these days", 18, FontWeight.ExtraBold, modifier = Modifier.padding(start = 24.dp, top = 20.dp)) }, showModeToggle = false)
        }
    }
}

/** Plays in each hour of the day; the busiest one is lime. With [fill] the bars take the height that is left. */
@Composable
private fun Clock(l: Listening, modifier: Modifier, fill: Boolean) {
    val p = LocalPal.current
    val top = l.hours.max()
    val at = l.hours.indexOf(top)
    Tile(modifier) {
        Txt("When you listen", 12, FontWeight.Bold, p.sub)
        Txt(if (top == 0) "–" else "Most at ${hour(at)} · ${plays(top)}", 15, FontWeight.ExtraBold)
        Spacer(Modifier.height(10.dp))
        Row(if (fill) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth().height(130.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
            l.hours.forEachIndexed { h, n ->
                Box(
                    Modifier.weight(1f).fillMaxHeight((n.toFloat() / top.coerceAtLeast(1)).coerceAtLeast(0.02f)).clip(Rnd(4.dp)).background(if (h == at && top > 0) Lime else p.ink)
                        .semantics { contentDescription = "${hour(h)}, ${plays(n)}" },
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { listOf(0, 6, 12, 18, 23).forEach { Txt(hour(it), 11, FontWeight.Bold, p.sub) } }
    }
}

/** The month that [last] falls in, one square per day, greener the more was played. */
@Composable
private fun Month(l: Listening, last: Long, modifier: Modifier) {
    val p = LocalPal.current
    val (y, m, _) = Days.civil(last)
    val first = Days.of(y, m, 1)
    val days = (Days.of(y, m + 1, 1) - first).toInt()
    val top = (0 until days).maxOf { l.days[first + it] ?: 0 }.coerceAtLeast(1)
    val steps = if (p.dark) HEAT_DARK else HEAT
    Tile(modifier) {
        Txt("${Days.MONTHS[m - 1]} $y", 12, FontWeight.Bold, p.sub)
        Spacer(Modifier.height(10.dp))
        // Weeks start on Monday; 1 January 1970 was a Thursday.
        val skip = (first + 3).mod(7L).toInt()
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (w in 0 until (skip + days + 6) / 7) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (c in 0 until 7) {
                    val d = w * 7 + c - skip
                    if (d !in 0 until days) { Spacer(Modifier.weight(1f)); continue }
                    val min = l.days[first + d] ?: 0
                    val step = if (min == 0L) 0 else (1 + (min * 3 / top).toInt()).coerceAtMost(4)
                    Box(
                        Modifier.weight(1f).height(30.dp).clip(Rnd(8.dp)).background(steps[step]).semantics { contentDescription = "${date(first + d)}, $min minutes" },
                        contentAlignment = Alignment.Center,
                    ) { Txt("${d + 1}", 11, FontWeight.Bold, if (p.dark == (step >= 3)) Color(0xFF111111) else Color.White) }
                }
            }
        }
    }
}

// Dark numbers sit on the first three light steps and the last two dark ones, white on the others.
private val HEAT = listOf(0xFFE2E2E6, 0xFFDDF08F, 0xFFB4DB2C, 0xFF5C740B, 0xFF465A05).map { Color(it) }
private val HEAT_DARK = listOf(0xFF2C2C30, 0xFF3F4E0E, 0xFF5A7110, 0xFF9BC01C, 0xFFC6F432).map { Color(it) }

@Composable
private fun TopRow(i: Int, cover: Track?, name: String, sub: String?, n: Int, of: Int = 0, picture: Boolean = true, onClick: (() -> Unit)? = null) {
    val p = LocalPal.current
    Row(
        Modifier.fillMaxWidth().edge(Rnd(16.dp)).clip(Rnd(16.dp)).background(p.tile).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).heightIn(min = 62.dp).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Txt("${i + 1}", 14, FontWeight.ExtraBold, p.sub, modifier = Modifier.width(30.dp).padding(start = 6.dp))
        if (picture) { Cover(cover, Modifier.size(46.dp), 10.dp); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Txt(name, 15, FontWeight.ExtraBold)
            if (sub != null) Txt(sub, 13, FontWeight.SemiBold, p.sub)
            if (of > 0) Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(6.dp).clip(Rnd(3.dp)).background(p.line)) {
                Box(Modifier.fillMaxWidth(n.toFloat() / of).fillMaxHeight().background(Lime))
            }
        }
        Spacer(Modifier.width(10.dp))
        Txt("$n", 15, FontWeight.ExtraBold, modifier = Modifier.padding(end = 6.dp))
    }
}

@Composable
private fun MonthChart(app: AppCtx, today: Long) {
    val p = LocalPal.current
    val rows = app.library.history.rows
    val (y, m, _) = Days.civil(today)
    val mins = remember(rows, m) { (5 downTo 0).map { b -> Listening(rows, app.platform::zone, Days.of(y, m - b, 1), Days.of(y, m - b + 1, 1) - 1).minutes } }
    val top = mins.max().coerceAtLeast(1)
    Tile(Modifier.fillMaxWidth()) {
        Txt("By month", 12, FontWeight.Bold, p.sub)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().height(130.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            mins.forEachIndexed { i, n ->
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    Txt(num(n), 11, FontWeight.Bold, p.sub)
                    Box(Modifier.fillMaxWidth().fillMaxHeight(0.75f * n / top + 0.02f).clip(Rnd(8.dp)).background(if (i == 5) Lime else p.ink))
                    Spacer(Modifier.height(4.dp))
                    Txt(SHORT[(m - 1 - (5 - i)).mod(12)], 11, color = p.sub)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- top lists

@Composable
fun TopScreen(app: AppCtx) {
    val p = LocalPal.current
    val today = app.platform.dayOf(app.platform.nowMs())
    val choices = remember(today) { StatSpan.choices(today) }
    val span = app.nav.span ?: choices[0]
    val l = rememberListening(app, span)
    val (byKey, byArtist) = rememberKnown(app)
    val songs = remember(l, byKey) { l.songs.take(100).map { (s, n) -> (byKey[s.key] ?: s.track()) to n } }
    var naming by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PAD, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Header("Top lists", null, app, back = true) }
        item { SpanChips(app, choices, span) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Songs", "Artists", "Genres").forEachIndexed { i, s -> Chip(s, app.nav.topKind == i) { app.nav.topKind = i } }
            }
        }
        if (l.rows.isEmpty()) item { Txt("Nothing played in these days.", 14, color = p.sub, modifier = Modifier.padding(4.dp)) }
        when (app.nav.topKind) {
            0 -> {
                if (songs.isNotEmpty()) item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ActionTile(Ic.play, "Play all", true) { app.engine.play(songs.map { it.first }, 0, from = "Top songs") }
                        ActionTile(Ic.plus, "Save as playlist", false) { naming = true }
                    }
                }
                itemsIndexed(songs) { i, (t, n) -> TopRow(i, t, t.title, t.artist, n, songs[0].second) { app.engine.play(songs.map { it.first }, i, from = "Top songs") } }
            }
            1 -> itemsIndexed(l.artists.take(100)) { i, (a, n) -> TopRow(i, byArtist[a], a, null, n, l.artists[0].second) { app.nav.push(Page.ArtistP(a)) } }
            else -> {
                itemsIndexed(l.genres) { i, (g, n) -> TopRow(i, null, g, null, n, l.genres[0].second, picture = false) }
                item { Txt("Genres are found as songs play, so older plays have none.", 13, color = p.sub, lines = 2, modifier = Modifier.padding(4.dp)) }
            }
        }
    }
    if (naming) NameDialog({ n -> app.library.playlists.create(n); app.library.playlists.songs(n.trim()).setAll(songs.map { it.first }, true) }) { naming = false }
}

// ---------------------------------------------------------------- rewind

private class Card(val label: String, val big: String, val small: String, val cover: Track?, val color: Color, val on: Color)

/** On Home: the year from 1 December, last month in the first week of a month. */
@Composable
internal fun RewindBanner(app: AppCtx) {
    val today = app.platform.dayOf(app.platform.nowMs())
    val (y, m, d) = Days.civil(today)
    val page = when {
        m == 12 -> Page.RewindP("Rewind $y", Days.of(y, 1, 1), today)
        d <= 7 -> Page.RewindP("${Days.MONTHS[(m - 2).mod(12)]} recap", Days.of(y, m - 1, 1), Days.of(y, m, 1) - 1)
        else -> return
    }
    val rows = app.library.history.rows
    val n = remember(rows, page) { Listening(rows, app.platform::zone, page.from, page.to).rows.size }
    if (n < 20) return
    val open = { app.nav.push(page) }
    Tile(Modifier.fillMaxWidth(), color = LocalPal.current.lav, onClick = open) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt(page.title, 17, FontWeight.ExtraBold)
                Txt("Your listening in five cards", 13, FontWeight.SemiBold, LocalPal.current.sub)
            }
            RoundBtn(Ic.play, 40.dp, Lime, OnLime, onClick = open)
        }
    }
}

@Composable
fun RewindScreen(app: AppCtx, pg: Page.RewindP) {
    val p = LocalPal.current
    val l = rememberListening(app, remember(pg) { StatSpan(pg.title, pg.from, pg.to) })
    val (byKey, byArtist) = rememberKnown(app)
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val cards = remember(l, byKey, p) {
        if (l.rows.isEmpty()) return@remember emptyList<Card>()
        val (song, songN) = l.songs.first()
        val covers = l.songs.take(8).mapNotNull { byKey[it.first.key] }
        val day = l.days.maxByOrNull { it.value }
        val h = l.hours.indexOf(l.hours.max())
        fun long(min: Long) = if (min >= 2880) "More than ${min / 1440} days of music" else if (min >= 120) "${min / 60} hours of music" else "$min minutes of music"
        listOfNotNull(
            Card("Minutes", num(l.minutes), long(l.minutes), covers.getOrNull(2) ?: covers.firstOrNull(), p.block, p.onBlock),
            l.artists.firstOrNull()?.let { (a, n) -> Card("Top artist", a, "${plays(n)} · ${long(l.rows.filter { it.artist == a }.sumOf { it.ms } / 60_000)}", byArtist[a], p.soft, p.ink) },
            Card("Top song", song.title, "${song.artist} · ${plays(songN)}", byKey[song.key] ?: song.track(), p.tile, p.ink),
            day?.let { (d, min) -> Card("Busiest day", date(d), long(min), covers.getOrNull(3) ?: covers.lastOrNull(), p.lav, p.ink) },
            Card("Your hour", hour(h), "${l.hours[h] * 100 / l.rows.size}% of your plays", covers.getOrNull(1) ?: covers.firstOrNull(), p.block, p.onBlock),
        )
    }
    var at by remember { mutableStateOf(0) }
    val share: () -> Unit = { scope.launch { app.platform.sharePicture("MYNA ${pg.title}", layer.toImageBitmap()) } }
    Column(Modifier.fillMaxSize().padding(PAD), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Header(pg.title, null, app, back = true) }
            if (app.wide && cards.isNotEmpty()) SmallBtn(Ic.share, "Share picture", lime = true, onClick = share)
        }
        if (cards.isEmpty()) { Txt("Nothing played in these days.", 15, color = p.sub); return@Column }
        if (app.wide) Row(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 440.dp).keep(layer), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            cards.forEach { c ->
                Tile(Modifier.weight(1f).fillMaxHeight(), color = c.color) {
                    Txt(c.label, 12, FontWeight.Bold, c.on.copy(alpha = 0.7f))
                    Spacer(Modifier.height(10.dp))
                    Cover(c.cover, Modifier.fillMaxWidth().aspectRatio(1f), 14.dp)
                    Spacer(Modifier.weight(1f))
                    Txt(c.big, 24, FontWeight.ExtraBold, c.on, lines = 3)
                    Txt(c.small, 12, FontWeight.SemiBold, c.on.copy(alpha = 0.7f), lines = 3)
                }
            }
        } else {
            val c = cards[at.coerceIn(cards.indices)]
            Column(
                Modifier.fillMaxWidth().weight(1f).keep(layer).clip(Rnd(28.dp)).background(c.color)
                    .clickable { if (at < cards.lastIndex) at++ else app.nav.back() }.padding(22.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    cards.indices.forEach { i -> Box(Modifier.weight(1f).height(4.dp).clip(Pill).background(if (i <= at) Lime else c.on.copy(alpha = 0.25f))) }
                }
                Spacer(Modifier.height(18.dp))
                Txt(c.label, 13, FontWeight.Bold, c.on.copy(alpha = 0.7f))
                Spacer(Modifier.height(12.dp))
                Cover(c.cover, Modifier.weight(1f, fill = false).aspectRatio(1f), 18.dp)
                Spacer(Modifier.height(16.dp))
                Txt(c.big, 32, FontWeight.ExtraBold, c.on, lines = 2)
                Txt(c.small, 15, FontWeight.Bold, c.on.copy(alpha = 0.8f), lines = 2)
                Spacer(Modifier.height(14.dp))
                Txt(if (at < cards.lastIndex) "Tap for the next one" else "Tap to close", 12, FontWeight.Bold, c.on.copy(alpha = 0.6f))
            }
            Row { ActionTile(Ic.share, "Share picture", true, share) }
        }
    }
}
