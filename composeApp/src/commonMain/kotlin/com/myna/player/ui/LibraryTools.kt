package com.myna.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.myna.player.DAYS
import com.myna.player.Field
import com.myna.player.NONE
import com.myna.player.NUMBER
import com.myna.player.Rule
import com.myna.player.Smart
import com.myna.player.SpotifyData
import com.myna.player.TEXT
import com.myna.player.Track
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// ---------------------------------------------------------------- select many

/** Lets [list], the songs on this page, be picked with Ctrl+A or a Shift-click run. */
@Composable
internal fun PickFrom(app: AppCtx, list: List<Track>) = DisposableEffect(list) {
    app.nav.pool = list
    onDispose { if (app.nav.pool === list) app.nav.pool = emptyList() }
}

/** A [SongRow] that can be selected: hold it on a phone, Ctrl- or Shift-click it on Windows. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun PickRow(
    app: AppCtx, t: Track, current: Boolean, number: Int? = null, cover: Boolean = number == null,
    trail: (@Composable () -> Unit)? = null, onClick: () -> Unit,
) {
    val p = LocalPal.current
    val nav = app.nav
    val win = LocalWindowInfo.current
    val picking = nav.picked.isNotEmpty()
    val mark: @Composable () -> Unit = {
        val on = t.id in nav.picked
        Box(Modifier.padding(horizontal = 8.dp).size(30.dp).clip(Pill).background(if (on) Lime else if (current) p.onBlock.copy(alpha = 0.2f) else p.tray), contentAlignment = Alignment.Center) {
            if (on) Ico(Ic.check, 16.dp, OnLime)
        }
    }
    SongRow(t, current, number, cover, if (picking) mark else trail, onLong = if (app.platform.isDesktop) null else ({ nav.pick(t.id) })) {
        val k = win.keyboardModifiers
        when {
            k.isShiftPressed -> nav.pickTo(t.id)
            k.isCtrlPressed || picking -> nav.pick(t.id)
            else -> onClick()
        }
    }
}

/** What can be done with the picked songs. */
@Composable
internal fun PickBar(app: AppCtx, modifier: Modifier = Modifier) {
    val nav = app.nav
    if (nav.picked.isEmpty()) return
    val p = LocalPal.current
    val lib = app.library
    var tagging by remember { mutableStateOf<List<Track>?>(null) }
    var naming by remember { mutableStateOf<List<Track>?>(null) }
    var lists by remember { mutableStateOf(false) }
    val ts = nav.pickedTracks
    val done = { nav.picked.clear() }
    val id = (nav.top as? Page.ListP)?.id
    val remove: Pair<String, () -> Unit>? = when {
        id == "liked" -> "Unlike" to { lib.likes.setAll(ts, false) }
        id != null && id.startsWith("pl:") -> id.removePrefix("pl:").let { n -> if (lib.playlists.smart(n) != null) null else "Remove" to { lib.playlists.songs(n).setAll(ts, false) } }
        id != null && id.startsWith("tag:") -> "Remove tag" to { lib.tags.set(ts, id.removePrefix("tag:"), false) }
        nav.top == Page.Lib || id != null && id.startsWith("folder:") -> "Remove" to { lib.drop(ts) }
        else -> null
    }
    @Composable
    fun Act(label: String, onClick: () -> Unit) =
        Box(Modifier.clip(Pill).background(p.onBlock.copy(alpha = 0.14f)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp)) { Txt(label, 13, FontWeight.ExtraBold, p.onBlock) }
    val acts: @Composable () -> Unit = {
        Act("Play next") { ts.reversed().forEach { app.engine.enqueue(it, next = true) }; done() }
        Act("Add to queue") { ts.forEach { app.engine.enqueue(it, next = false) }; done() }
        Box {
            Act("Add to playlist…") { lists = true }
            DropdownMenu(lists, { lists = false }) {
                lib.playlists.own.forEach { n -> MenuItem(n) { lib.playlists.songs(n).setAll(ts, true); lists = false; done() } }
                MenuItem("New playlist…") { lists = false; naming = ts }
            }
        }
        Act("Tag…") { tagging = ts }
        remove?.let { (label, act) -> Act(label) { act(); done() } }
    }
    val count: @Composable (Modifier) -> Unit = { m -> Txt("${nav.picked.size} selected", 15, FontWeight.ExtraBold, p.onBlock, modifier = m) }
    val all: @Composable () -> Unit = { Txt("All", 13, FontWeight.ExtraBold, p.onBlock, modifier = Modifier.clip(Pill).clickable { nav.selectAll() }.padding(horizontal = 12.dp, vertical = 12.dp)) }
    Column(modifier.fillMaxWidth().edge(Rnd(20.dp)).clip(Rnd(20.dp)).background(p.block.copy(alpha = 1f)).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 6.dp)) {
        if (app.wide) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            count(Modifier.weight(1f)); acts(); IconBtn(Ic.x, p.onBlock) { done() }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) { count(Modifier.weight(1f)); all(); IconBtn(Ic.x, p.onBlock) { done() } }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { acts() }
        }
    }
    tagging?.let { l -> TagDialog(app, l) { tagging = null; done() } }
    naming?.let { l -> NameDialog({ n -> lib.playlists.create(n); lib.playlists.songs(n.trim()).setAll(l, true) }) { naming = null; done() } }
}

/** Ticks tags on and off for [ts], and takes a new one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TagDialog(app: AppCtx, ts: List<Track>, onClose: () -> Unit) {
    val tags = app.library.tags
    val names = remember { tags.names }
    val was = remember { names.filter { n -> ts.all { n in tags.of(it) } } }
    val on = remember { mutableStateListOf<String>().apply { addAll(was) } }
    var new by remember { mutableStateOf("") }
    MynaDialog(
        if (ts.size == 1) "Tags" else "Tag ${ts.size} songs", "Save", Lime to OnLime,
        onConfirm = {
            (on - was.toSet()).forEach { tags.set(ts, it, true) }
            (was - on.toSet()).forEach { tags.set(ts, it, false) }
            tags.set(ts, new, true)
        }, onClose = onClose,
    ) {
        if (names.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            names.forEach { n -> Chip(n, n in on) { if (n in on) on.remove(n) else on.add(n) } }
        }
        Input(new, "New tag, like Workout", Modifier.fillMaxWidth()) { new = it }
    }
}

// ---------------------------------------------------------------- drag to reorder

/**
 * Rows that can be dragged into order by the handle each one is given.
 * The dragged row follows the mouse or finger and drops into the place it is over. [stamp] changes when the rows' places do.
 */
@Composable
internal fun <T> DragList(items: List<T>, id: (T) -> Any, stamp: Any?, onMove: (Int, Int) -> Unit, row: @Composable (Int, T, @Composable () -> Unit) -> Unit) {
    val p = LocalPal.current
    var from by remember { mutableStateOf<Int?>(null) }
    var dy by remember { mutableStateOf(0f) }
    var rowH by remember { mutableStateOf(1f) }
    val gap = with(LocalDensity.current) { 8.dp.toPx() }
    fun dropAt() = from?.let { (it + (dy / (rowH + gap)).roundToInt()).coerceIn(0, items.lastIndex) }
    val target = dropAt()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEachIndexed { i, x ->
            key(id(x), i) {
                // Rows between the dragged one and its drop place slide over to make room.
                val f = from
                val shift = when {
                    f == null || target == null || i == f -> 0f
                    i in (f + 1)..target -> -(rowH + gap)
                    i in target until f -> rowH + gap
                    else -> 0f
                }
                Box(
                    Modifier.fillMaxWidth().zIndex(if (i == f) 1f else 0f)
                        .graphicsLayer { translationY = if (i == from) dy else shift }
                        .onSizeChanged { rowH = it.height.toFloat() },
                ) {
                    row(i, x) {
                        Box(
                            Modifier.size(36.dp).pointerInput(id(x), i, stamp, items.size) {
                                detectDragGestures(
                                    onDragStart = { from = i; dy = 0f },
                                    onDragEnd = {
                                        val a = from
                                        val b = dropAt()
                                        if (a != null && b != null) onMove(a, b)
                                        from = null; dy = 0f
                                    },
                                    onDragCancel = { from = null; dy = 0f },
                                ) { ch, d -> ch.consume(); dy += d.y }
                            },
                            contentAlignment = Alignment.Center,
                        ) { Ico(Ic.grip, 20.dp, p.sub) }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- playlists

/** A row in the library with something other than a song: an icon or cover, a name and a line under it. */
@Composable
internal fun LibRow(lead: @Composable () -> Unit, name: String, sub: String, onClick: () -> Unit, trail: @Composable RowScope.() -> Unit) {
    val p = LocalPal.current
    Row(
        Modifier.fillMaxWidth().edge(Rnd(16.dp)).clip(Rnd(16.dp)).background(p.tile).clickable(onClick = onClick).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        lead()
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Txt(name, 15, FontWeight.ExtraBold)
            Txt(sub, 13, FontWeight.SemiBold, p.sub)
        }
        trail()
    }
}

@Composable
internal fun IconTile(v: androidx.compose.ui.graphics.vector.ImageVector, bg: Color, fg: Color) =
    Box(Modifier.size(46.dp).clip(Rnd(12.dp)).background(bg), contentAlignment = Alignment.Center) { Ico(v, 22.dp, fg) }

/** The playlists in [names], to open, drag into order or change. */
@Composable
internal fun PlaylistRows(app: AppCtx, names: List<String>) {
    val pls = app.library.playlists
    DragList(names, { it }, names, { a, b -> pls.reorder(names.toMutableList().apply { add(b, removeAt(a)) }) }) { _, n, handle ->
        val smart = pls.smart(n) != null
        val ts by rememberSongs(app, "pl:$n")
        LibRow(
            { if (smart) IconTile(Ic.sparkle, Lime, OnLime) else Mosaic(ts, 46.dp) },
            n, (if (smart) "Smart · " else "") + plural(ts.size, "song"), { app.nav.push(Page.ListP("pl:$n")) },
        ) { PlaylistMenu(app, n); handle() }
    }
}

/** The songs behind a [Page.ListP] id, worked out again only when something they come from changes. */
@Composable
internal fun rememberSongs(app: AppCtx, id: String): State<List<Track>> {
    val lib = app.library.tracks.collectAsState()
    return remember(id) { derivedStateOf { songList(app, id, lib.value).second } }
}

/** Rename, move to a folder, delete; and edit the rules of a smart one. [onPage]: the playlist's own page is showing. */
@Composable
internal fun PlaylistMenu(app: AppCtx, name: String, onPage: Boolean = false) {
    val pls = app.library.playlists
    var open by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    // 1 rename, 2 new folder, 3 delete
    var ask by remember { mutableStateOf(0) }
    val close = { open = false; moving = false }
    Box {
        if (onPage) HdrBtn(Ic.more) { open = true } else IconBtn(Ic.more, LocalPal.current.sub, 36.dp) { open = true }
        DropdownMenu(open, close) {
            if (moving) {
                pls.folders.forEach { f -> if (f != pls.folderOf(name)) MenuItem(f) { pls.setFolder(name, f); close() } }
                if (pls.folderOf(name) != null) MenuItem("Out of its folder") { pls.setFolder(name, null); close() }
                MenuItem("New folder…") { close(); ask = 2 }
            } else {
                if (pls.smart(name) != null) MenuItem("Edit rules") { close(); app.nav.push(Page.SmartP(name)) }
                MenuItem("Rename") { close(); ask = 1 }
                MenuItem("Move to folder…") { moving = true }
                MenuItem("Delete playlist") { close(); ask = 3 }
            }
        }
    }
    when (ask) {
        1 -> NameDialog({ n -> if (pls.rename(name, n) && onPage) { app.nav.back(); app.nav.push(Page.ListP("pl:${n.trim()}")) } }, "Rename playlist", "Rename", name, pls.names - name) { ask = 0 }
        2 -> NameDialog({ pls.setFolder(name, it) }, "New folder", "Move here") { ask = 0 }
        3 -> DeleteDialog(name, { pls.delete(name); if (onPage) app.nav.back() }) { ask = 0 }
    }
}

@Composable
internal fun FolderScreen(app: AppCtx, name: String) {
    val pls = app.library.playlists
    val names = pls.names.filter { pls.folderOf(it) == name }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PAD, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Header(name, plural(names.size, "playlist"), app, back = true) }
        if (names.isEmpty()) item { Txt("Nothing in this folder now.", 14, color = LocalPal.current.sub, modifier = Modifier.padding(4.dp)) }
        item { PlaylistRows(app, names) }
    }
}

// ---------------------------------------------------------------- smart playlists

/** A value that opens its choices when tapped. */
@Composable
private fun Pick(options: List<String>, at: Int, modifier: Modifier = Modifier, pick: (Int) -> Unit) {
    val p = LocalPal.current
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(Modifier.clip(Rnd(12.dp)).background(p.tray).clickable { open = true }.padding(horizontal = 12.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Txt(options.getOrElse(at) { "" }, 14, FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            Ico(Ic.down, 14.dp, p.sub)
        }
        DropdownMenu(open, { open = false }) { options.forEachIndexed { i, o -> MenuItem(o) { open = false; pick(i) } } }
    }
}

@Composable
fun SmartScreen(app: AppCtx, old: String?) {
    val p = LocalPal.current
    val lib = app.library
    val tracks by lib.tracks.collectAsState()
    val first = remember { old?.let { lib.playlists.smart(it) } ?: Smart(listOf(Rule(Field.Artist, 0))) }
    var name by remember { mutableStateOf(old ?: "") }
    val rules = remember { mutableStateListOf<Rule>().apply { addAll(first.rules) } }
    var sort by remember { mutableStateOf(first.sort) }
    var max by remember { mutableStateOf(first.max) }
    // A rule still missing its value is left out, so it doesn't empty the list.
    val smart = Smart(rules.filter { it.field.kind == NONE || it.value.isNotBlank() }, sort, max)
    val hits = remember(smart, tracks) { smart.songs(lib, tracks, app.platform.nowMs()).size }
    val known = remember(tracks) { lib.everything(tracks) }
    val taken = name.trim() != old && name.trim() in lib.playlists.names
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PAD, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Header("Smart playlist", null, app, back = true) }
        item {
            Tile(Modifier.fillMaxWidth()) {
                Txt(if (taken) "Name · already used" else "Name", 12, FontWeight.Bold, p.sub)
                Spacer(Modifier.height(6.dp))
                Input(name, "Name", Modifier.fillMaxWidth()) { name = it }
            }
        }
        item { SectionHead("Songs that match all of these") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rules.forEachIndexed { i, r ->
                    Tile(Modifier.fillMaxWidth(), pad = 10.dp) {
                        val value: @Composable (Modifier) -> Unit = { m ->
                            if (r.field.kind != NONE) Row(m, verticalAlignment = Alignment.CenterVertically) {
                                Input(r.value, when (r.field.kind) { TEXT -> r.field.label; NUMBER -> "Number"; else -> "30" }, Modifier.weight(1f), number = r.field.kind != TEXT) { rules[i] = r.copy(value = it) }
                                if (r.field.kind == DAYS) Txt("days", 14, FontWeight.Bold, p.sub, modifier = Modifier.padding(start = 10.dp))
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pick(Field.entries.map { it.label }, r.field.ordinal) { rules[i] = Rule(Field.entries[it], 0) }
                            Pick(r.field.ops, r.op) { rules[i] = r.copy(op = it) }
                            if (app.wide) value(Modifier.weight(1f))
                            if (!app.wide || r.field.kind == NONE) Spacer(Modifier.weight(1f))
                            IconBtn(Ic.x, p.sub, 40.dp) { rules.removeAt(i) }
                        }
                        if (!app.wide && r.field.kind != NONE) { Spacer(Modifier.height(8.dp)); value(Modifier.fillMaxWidth()) }
                        if (r.field.kind == TEXT) {
                            val all = remember(known, r.field) {
                                when (r.field) {
                                    Field.Artist -> known.map { it.artist }
                                    Field.Album -> known.map { it.album }
                                    Field.Genre -> known.map { it.genre } + lib.history.rows.map { it.genre }
                                    else -> lib.tags.names
                                }.filter { it.isNotBlank() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
                            }
                            val near = if (all.any { it.equals(r.value.trim(), true) }) emptyList() else all.filter { it.contains(r.value.trim(), true) }.take(6)
                            if (near.isNotEmpty()) Row(Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                near.forEach { n ->
                                    Box(Modifier.clip(Pill).background(p.tray).clickable { rules[i] = r.copy(value = n) }.padding(horizontal = 12.dp, vertical = 9.dp)) { Txt(n, 13, FontWeight.Bold) }
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Row { ActionTile(Ic.plus, "Add a rule", false) { rules.add(Rule(Field.entries.first { f -> f != Field.Artist && rules.none { it.field == f } || f == Field.Added }, 0)) } } }
        item { SectionHead("Then") }
        item {
            Group(
                { Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { RowText("Sort by", null, Modifier.weight(1f)); Pick(Smart.SORTS, sort) { sort = it } } },
                { Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { RowText("At most", null, Modifier.weight(1f)); Pick(Smart.MAXES.map { if (it == 0) "No limit" else "$it songs" }, Smart.MAXES.indexOf(max)) { max = Smart.MAXES[it] } } },
            )
        }
        item { Tile(Modifier.fillMaxWidth(), color = p.soft) { Txt(if (hits == 1) "1 song matches now" else "$hits songs match now", 15, FontWeight.ExtraBold) } }
        item {
            Row {
                ActionTile(Ic.check, "Save", true) {
                    if (lib.playlists.saveSmart(name, smart, old)) {
                        app.nav.back()
                        // Its page, when this came from there, still has the old name.
                        if (app.nav.top is Page.ListP) app.nav.back()
                        app.nav.push(Page.ListP("pl:${name.trim()}"))
                    }
                }
            }
        }
        if (name.isBlank()) item { Txt("Give it a name to save it.", 13, color = p.sub, modifier = Modifier.padding(4.dp)) }
    }
}

// ---------------------------------------------------------------- duplicates

/** Settings › Library: looks for songs that are there twice, only when asked. */
@Composable
internal fun Duplicates(app: AppCtx) {
    val p = LocalPal.current
    var found by remember { mutableStateOf<List<Pair<String, List<Track>>>?>(null) }
    val hidden = app.library.prefs.hidden
    Column {
        NavRow("Find duplicates", found?.let { if (it.isEmpty()) "No duplicates" else plural(it.size, "song") + " more than once" } ?: "The same song twice in your library or a playlist") { found = app.library.duplicates() }
        found?.take(100)?.forEach { (place, copies) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(copies.first(), Modifier.size(44.dp), 10.dp)
                Spacer(Modifier.width(12.dp))
                RowText(copies.first().title, "In ${place.ifEmpty { "your library" }} ${copies.size} times", Modifier.weight(1f))
                Box(Modifier.clip(Pill).background(Lime).clickable { app.library.keepOne(place, copies); found = app.library.duplicates() }.padding(horizontal = 14.dp, vertical = 11.dp)) { Txt("Keep one", 13, FontWeight.ExtraBold, OnLime) }
            }
        }
        if (hidden.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RowText("Removed songs", "${hidden.size} left out of MYNA. The files are still there.", Modifier.weight(1f))
            Txt("Show again", 13, FontWeight.ExtraBold, p.ink, modifier = Modifier.clip(Pill).clickable { app.library.prefs.unhide(); app.library.refilter() }.padding(12.dp))
        }
    }
}

// ---------------------------------------------------------------- Spotify import

/** Brings a public playlist, or everything in Spotify's own data file, into MYNA. No sign-in. */
@Composable
internal fun Accounts(app: AppCtx) {
    val p = LocalPal.current
    val online = app.platform.online
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var list by remember { mutableStateOf<Pair<String, List<Track>>?>(null) }
    var data by remember { mutableStateOf<SpotifyData?>(null) }
    val want = remember { mutableStateListOf(true, true, true) }
    val pls = app.library.playlists
    /** Adds [ts] as a playlist, next to a smart one that already has the name. */
    fun keep(name: String, ts: List<Track>) {
        val n = name.trim().replace('\n', ' ').replace('\t', ' ').ifEmpty { "Spotify" }.let { if (pls.smart(it) != null) "$it (Spotify)" else it }
        pls.create(n)
        pls.songs(n).setAll(ts, true)
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHead("Spotify playlist")
        Tile(Modifier.fillMaxWidth()) {
            Txt("Paste a public playlist link", 13, FontWeight.Bold, p.sub)
            Spacer(Modifier.height(8.dp))
            Input(link, "open.spotify.com/playlist/…", Modifier.fillMaxWidth()) { link = it }
            Spacer(Modifier.height(10.dp))
            Row {
                ActionTile(Ic.search, if (busy == "list") "Finding…" else "Find songs", true) {
                    if (busy.isEmpty() && link.isNotBlank()) scope.launch {
                        busy = "list"; note = ""
                        list = runCatching { online?.spotifyList(link) }.getOrNull()?.takeIf { it.second.isNotEmpty() }
                        if (list == null) note = "Couldn't read that playlist. Check that the link is right and the playlist is public."
                        busy = ""
                    }
                }
            }
            list?.let { (name, ts) ->
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Cover(ts.first(), Modifier.size(46.dp), 10.dp)
                    Spacer(Modifier.width(12.dp))
                    RowText(name, plural(ts.size, "song") + if (ts.size >= 100) " · a link shows only the first 100" else "", Modifier.weight(1f))
                    Box(Modifier.clip(Pill).background(Lime).clickable { keep(name, ts); list = null; link = ""; note = "“$name” is in your library." }.padding(horizontal = 16.dp, vertical = 12.dp)) { Txt("Add", 13, FontWeight.ExtraBold, OnLime) }
                }
            }
        }
        SectionHead("Everything from Spotify")
        Tile(Modifier.fillMaxWidth()) {
            Txt("Your Spotify data file", 15, FontWeight.ExtraBold)
            Txt("Ask for it on spotify.com › Account › Privacy. It arrives by email within 30 days: playlists, liked songs, full history.", 13, FontWeight.SemiBold, p.sub, lines = 4)
            Spacer(Modifier.height(10.dp))
            Row {
                ActionTile(Ic.folder, if (busy == "file") "Reading…" else "Choose the ZIP", false) {
                    if (busy.isEmpty()) app.platform.openFile { b ->
                        if (b != null) scope.launch {
                            busy = "file"; note = ""
                            data = runCatching { online?.spotifyData(b) }.getOrNull()?.takeIf { !it.empty }
                            if (data == null) note = "Nothing from Spotify in that file. Pick the ZIP just as it came."
                            busy = ""
                        }
                    }
                }
            }
        }
        data?.let { d ->
            Tile(Modifier.fillMaxWidth(), color = p.soft) {
                listOf(
                    "Playlists" to plural(d.playlists.size, "playlist") + " · " + plural(d.playlists.sumOf { it.second.size }, "song"),
                    "Liked songs" to plural(d.liked.size, "song"), "History" to plural(d.plays.size, "play"),
                ).forEachIndexed { i, (n, v) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { RowText(n, v, Modifier.weight(1f)); MynaSwitch(want[i]) { want[i] = !want[i] } }
                }
                Spacer(Modifier.height(8.dp))
                Row {
                    ActionTile(Ic.check, "Bring them in", true) {
                        if (want[0]) d.playlists.forEach { (n, ts) -> keep(n, ts) }
                        if (want[1]) app.library.likes.setAll(d.liked, true)
                        val plays = if (want[2]) app.library.history.merge(d.plays) else 0
                        data = null
                        note = "Done." + if (plays > 0) " ${plural(plays, "play")} added to Your stats." else ""
                    }
                }
            }
        }
        if (note.isNotEmpty()) Txt(note, 14, FontWeight.Bold, lines = 3, modifier = Modifier.padding(4.dp))
        Txt("No Spotify sign-in. Songs are found when you play them.", 12, FontWeight.SemiBold, p.sub, lines = 2, modifier = Modifier.padding(4.dp))
    }
}

// ---------------------------------------------------------------- song recognition

/** Listens for ten seconds and names the song. Starts by itself; the microphone is only on while this shows. */
@Composable
internal fun Listen(app: AppCtx, onDone: () -> Unit) {
    val p = LocalPal.current
    var round by remember { mutableStateOf(0) }
    // 0 listening, 1 looking it up, 2 no microphone, 3 not found, 4 found
    var step by remember { mutableStateOf(0) }
    var hit by remember { mutableStateOf<Track?>(null) }
    LaunchedEffect(round) {
        step = 0; hit = null
        val pcm = app.platform.listen(10)
        if (pcm == null) { step = 2; return@LaunchedEffect }
        step = 1
        hit = runCatching { app.platform.online?.recognise(pcm) }.getOrNull()
        step = if (hit != null) 4 else 3
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val t = hit
        if (t == null) {
            Box(Modifier.padding(top = 20.dp).size(120.dp).clip(Pill).background(if (step < 2) Lime else p.line).clickable(step >= 2) { round++ }, contentAlignment = Alignment.Center) { Ico(Ic.mic, 48.dp, if (step < 2) OnLime else p.ink) }
            Txt(listOf("Listening…", "Looking it up…", "No microphone", "No match")[step], 22, FontWeight.ExtraBold)
            Txt(
                listOf("Hold the $DEVICE near the music", "One moment", "Allow the microphone, then try again.", "Move closer, then try again.")[step],
                14, FontWeight.SemiBold, p.sub, lines = 2,
            )
            if (step >= 2) Row { ActionTile(Ic.refresh, "Try again", true) { round++ } }
        } else {
            Txt("Found it", 14, FontWeight.Bold, p.sub)
            SongRow(t, false) { app.engine.play(listOf(t), 0, from = "Found by listening"); onDone() }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionTile(Ic.plus, "Add to queue", false) { app.engine.enqueue(t, next = false); onDone() }
                ActionTile(Ic.play, "Play", true) { app.engine.play(listOf(t), 0, from = "Found by listening"); onDone() }
            }
            Row { ActionTile(Ic.mic, "Listen again", false) { round++ } }
        }
    }
}

private val DEVICE get() = com.myna.player.device

@Composable
internal fun ListenScreen(app: AppCtx) = Column(Modifier.fillMaxSize().padding(PAD)) {
    Header("Listen", null, app, back = true)
    Listen(app) { app.nav.back() }
}
