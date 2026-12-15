package com.myna.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.myna.player.MINE
import com.myna.player.Phones
import com.myna.player.Prefs
import com.myna.player.SoundSet
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val SPACES = listOf(
    "Off" to "As it was recorded", "Studio" to "A small, close room", "Stage" to "Live, in front of the stage",
    "Big Hall" to "A large concert hall", "Headset" to "Wide surround in headphones",
)

internal fun soundLabel(pr: Prefs): String {
    val parts = listOfNotNull(
        SPACES[pr.soundFx.v].first.takeIf { pr.soundFx.v != 0 }, eqLabel(pr).takeIf { pr.eqOn.on && pr.eqPreset.v != 0 },
        "Clear Bass +${pr.clearBass.v}".takeIf { pr.clearBass.v > 0 },
    )
    return if (parts.isEmpty()) "Off" else parts.joinToString(" · ")
}

private fun eqLabel(pr: Prefs) = pr.curveNames.getOrElse(pr.eqPreset.v) { SoundSet.PRESETS[0] }
private fun db(v: Int) = if (v > 0) "+$v" else if (v < 0) "−${-v}" else "0"

internal fun LazyListScope.sound(app: AppCtx) {
    val pr = app.library.prefs
    val apply = { app.platform.applySound(pr.sound) }
    item { SectionHead("Space") }
    SPACES.withIndex().chunked(2).forEach { row ->
        item {
            val p = LocalPal.current
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (i, s) ->
                    val on = pr.soundFx.v == i
                    Tile(Modifier.weight(1f), color = if (on) Lime else p.tile, pad = 14.dp, onClick = { pr.soundFx.set(i); apply() }) {
                        Txt(s.first, 16, FontWeight.ExtraBold, if (on) OnLime else p.ink)
                        Txt(s.second, 12, FontWeight.SemiBold, if (on) OnLime.copy(alpha = 0.7f) else p.sub, lines = 2)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    // A wide window has room for the bands right here; the phone gives them their own page.
    if (app.wide) item { EqTile(app) } else item {
        Group({ ValueRow("Equaliser", "10 bands", if (pr.eqOn.on) eqLabel(pr) else "Off") { app.nav.push(Page.Set(9)) } })
    }
    item {
        SliderTile("Clear Bass", if (pr.clearBass.v == 0) "Off" else "+${pr.clearBass.v}", pr.clearBass.v.toFloat(), 10,
            caption = "Deeper bass without muddying the voice.", done = { apply() }) { pr.clearBass.set(it) }
    }
    item {
        Group(
            { ValueRow("Headphones", "Corrects how your pair sounds", pr.phones.firstOrNull()?.takeIf { pr.phonesOn.on }?.name ?: "Off") { app.nav.push(Page.Set(10)) } },
            { ToggleRow("Even volume", "Quiet and loud songs play at the same level", pr.evenVolume, apply) },
            { ToggleRow("Skip silence", "Cuts silent gaps at the start and end", pr.skipSilence, apply) },
        )
    }
    val speed: @Composable (Modifier) -> Unit = { m ->
        val v = pr.speed.v
        SliderTile("Speed", "${v / 100}.${(v % 100).toString().padStart(2, '0').trimEnd('0').ifEmpty { "0" }}×", v.toFloat(), 200,
            caption = "0.5× to 2×", min = 50, step = 5, modifier = m, done = { apply() }) { pr.speed.set(it) }
    }
    val pitch: @Composable (Modifier) -> Unit = { m ->
        SliderTile("Pitch", db(pr.pitch.v), pr.pitch.v.toFloat(), 6, caption = "Up or down 6 semitones", min = -6, modifier = m, done = { apply() }) { pr.pitch.set(it) }
    }
    if (app.wide) item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { speed(Modifier.weight(1f)); pitch(Modifier.weight(1f)) } }
    else { item { speed(Modifier.fillMaxWidth()) }; item { pitch(Modifier.fillMaxWidth()) } }
    if (app.platform.hasDolby) item {
        val p = LocalPal.current
        Tile(Modifier.fillMaxWidth(), color = p.block, onClick = { app.platform.openDolby() }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt("Dolby Atmos", 16, FontWeight.ExtraBold, p.onBlock)
                    Txt("Opens the phone's Dolby settings. Set Space to Off for pure Atmos.", 12, FontWeight.SemiBold, p.onBlock.copy(alpha = 0.65f), lines = 3)
                }
                Ico(Ic.chev, 18.dp, p.onBlock)
            }
        }
    }
}

/** A row that opens a page, with its current value. */
@Composable
internal fun ValueRow(name: String, hint: String?, value: String, onClick: () -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        RowText(name, hint, Modifier.weight(1.4f))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { Txt(value, 12, FontWeight.Bold, p.sub) }
        Spacer(Modifier.width(6.dp))
        Ico(Ic.chev, 16.dp, p.sub)
    }
}

// ---------------------------------------------------------------- equaliser

@Composable
internal fun EqHeader(app: AppCtx) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.weight(1f)) { Header("Equaliser", null, app, back = true) }
    EqSwitch(app)
}

@Composable
private fun EqSwitch(app: AppCtx) {
    val pr = app.library.prefs
    MynaSwitch(pr.eqOn.on) { pr.eqOn.set(if (pr.eqOn.on) 0 else 1); app.platform.applySound(pr.sound) }
}

private fun pickCurve(app: AppCtx, i: Int) {
    val pr = app.library.prefs
    pr.eqPreset.set(i); pr.eqOn.set(1); pr.eqLevel.set(1)
    app.platform.applySound(pr.sound)
}

@Composable
private fun EqTile(app: AppCtx) {
    val pr = app.library.prefs
    val p = LocalPal.current
    Tile(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RowText("Equaliser", "Drag a band to make your own curve", Modifier.weight(1f))
            SaveCurve(app) { open -> Txt("Save as…", 13, FontWeight.Bold, p.sub, modifier = Modifier.clip(Rnd(8.dp)).clickable(onClick = open).padding(8.dp)) }
            Spacer(Modifier.width(12.dp))
            EqSwitch(app)
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().clip(Rnd(12.dp)).background(p.line).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            pr.curveNames.forEachIndexed { i, o ->
                val on = i == pr.eqPreset.v
                Box(Modifier.weight(1f).clip(Rnd(9.dp)).background(if (on) p.tile else Color.Transparent).clickable { pickCurve(app, i) }.padding(horizontal = 4.dp, vertical = 8.dp), Alignment.Center) {
                    Txt(o, 12, FontWeight.ExtraBold, if (on) p.ink else p.sub)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Bands(app, 200)
    }
}

/** Ten upright sliders, -12 to +12 dB. Moving one makes it your own curve. */
@Composable
private fun Bands(app: AppCtx, height: Int) {
    val p = LocalPal.current
    val pr = app.library.prefs
    val lime = Lime
    val gains = pr.curve
    fun set(i: Int, frac: Float) {
        val v = (12 - frac.coerceIn(0f, 1f) * 24).roundToInt().toFloat()
        val now = pr.curve
        if (now[i] == v && pr.eqOn.on) return
        pr.setCurve(MINE, now.mapIndexed { k, g -> if (k == i) v else g })
        pickCurve(app, SoundSet.PRESETS.size)
    }
    Row(Modifier.fillMaxWidth().height(height.dp)) {
        SoundSet.BANDS.forEachIndexed { i, hz ->
            val g = gains[i]
            val name = if (hz >= 1000) "${hz / 1000}k" else "$hz"
            Column(
                Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = "$name hertz, ${db(g.roundToInt())} decibels" },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Txt(db(g.roundToInt()), 11, FontWeight.Bold, p.sub)
                Box(
                    Modifier.weight(1f).fillMaxWidth().padding(vertical = 4.dp)
                        .pointerInput(i) { detectTapGestures { set(i, (it.y - 11.dp.toPx()) / (size.height - 22.dp.toPx())) } }
                        .pointerInput(i) { detectVerticalDragGestures { ch, _ -> ch.consume(); set(i, (ch.position.y - 11.dp.toPx()) / (size.height - 22.dp.toPx())) } }
                        .drawBehind {
                            val w = 6.dp.toPx()
                            val r = 11.dp.toPx()
                            val x = size.width / 2
                            val y = r + (12 - g) / 24 * (size.height - 2 * r)
                            val mid = size.height / 2
                            drawRoundRect(p.line, Offset(x - w / 2, 0f), Size(w, size.height), CornerRadius(w))
                            drawRect(lime, Offset(x - w / 2, minOf(y, mid)), Size(w, kotlin.math.abs(mid - y)))
                            drawCircle(p.ink, r, Offset(x, y))
                        },
                )
                Txt(name, 11, FontWeight.Bold, p.sub)
            }
        }
    }
}

/** Asks for a name and keeps the curve under it. [button] is what opens it. */
@Composable
private fun SaveCurve(app: AppCtx, button: @Composable (() -> Unit) -> Unit) {
    var naming by remember { mutableStateOf(false) }
    val pr = app.library.prefs
    button { naming = true }
    if (naming) NameDialog({ n -> pr.setCurve(n, pr.curve); pickCurve(app, SoundSet.PRESETS.size + pr.curves.indexOfFirst { it.first == n.trim() }) }, "Save this curve", "Save") { naming = false }
}

internal fun LazyListScope.equaliser(app: AppCtx) {
    val pr = app.library.prefs
    item {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pr.curveNames.forEachIndexed { i, n -> Chip(n, pr.eqPreset.v == i) { pickCurve(app, i) } }
        }
    }
    item {
        Tile(Modifier.fillMaxWidth()) {
            Row { Txt("±12 dB", 14, FontWeight.Bold, modifier = Modifier.weight(1f)); Txt("Drag a band", 12, FontWeight.SemiBold, LocalPal.current.sub) }
            Spacer(Modifier.height(8.dp))
            Bands(app, 230)
        }
    }
    item {
        val auto = pr.eqLevel.v == 1
        val level = if (auto) SoundSet.safe(pr.curve).roundToInt() else pr.eqLevel.v
        SliderTile("Level before the curve", "${db(level)} dB", level.toFloat(), 0, min = -12,
            caption = if (auto) "Set for you, so boosted bands never distort." else "Set by you. Move a band to set it automatically again.",
            done = { app.platform.applySound(pr.sound) }) { if (it != level) pr.eqLevel.set(it) }
    }
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionTile(Ic.refresh, "Reset", false) { pr.setCurve(MINE, SoundSet.FLAT); pickCurve(app, 0) }
            Row(Modifier.weight(1f)) { SaveCurve(app) { open -> ActionTile(Ic.plus, "Save as…", true, open) } }
        }
    }
}

// ---------------------------------------------------------------- headphones

private val POPULAR = listOf("Apple AirPods Pro 2", "Sony WH-1000XM5", "Sony WH-1000XM4", "OnePlus Buds 3", "Samsung Galaxy Buds3", "Sennheiser HD 560S")

@Composable
internal fun HeadphoneList(app: AppCtx) {
    val p = LocalPal.current
    val pr = app.library.prefs
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var note by remember { mutableStateOf<String?>(null) }
    val all by produceState<List<Phones>?>(null) { value = app.platform.online?.headphones().orEmpty() }
    val words = q.lowercase().split(' ').filter { it.isNotBlank() }
    val found = remember(all, q) {
        val l = all.orEmpty()
        if (words.isEmpty()) POPULAR.mapNotNull { n -> l.firstOrNull { it.name.equals(n, true) } ?: l.firstOrNull { it.name.startsWith(n, true) } }
        else l.filter { x -> x.name.lowercase().let { n -> words.all { it in n } } }.sortedBy { it.name.length }.take(40)
    }
    fun pick(x: Phones) {
        note = "Getting the curve for ${x.name}…"
        scope.launch {
            val c = if (x.gains.isNotEmpty()) x else app.platform.online?.headphoneCurve(x)
            note = if (c == null) "Couldn't get that curve. Check the internet." else null
            if (c != null) { q = ""; pr.pickPhones(c); pr.phonesOn.set(1); app.platform.applySound(pr.sound) }
        }
    }
    @Composable
    fun One(x: Phones, m: Modifier, trail: @Composable () -> Unit) {
        Row(m.edge(Rnd(16.dp)).clip(Rnd(16.dp)).background(p.tile).clickable { pick(x) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(Rnd(12.dp)).background(p.tray), contentAlignment = Alignment.Center) { Ico(Ic.headphones, 20.dp) }
            Spacer(Modifier.width(12.dp))
            RowText(x.name, x.kind, Modifier.weight(1f))
            trail()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().clip(Rnd(16.dp)).background(p.tile).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Ico(Ic.search, 20.dp, p.sub)
            Input(q, "Search your headphones", Modifier.weight(1f), bg = p.tile) { q = it }
        }
        Group({ ToggleRow("Correct the sound", "Off: hear them as they are", pr.phonesOn) { app.platform.applySound(pr.sound) } })
        note?.let { Txt(it, 13, FontWeight.SemiBold, p.sub, lines = 2, modifier = Modifier.padding(horizontal = 4.dp)) }
        if (words.isEmpty() && pr.phones.isNotEmpty()) {
            SectionHead("Yours")
            pr.phones.forEachIndexed { i, x ->
                One(x, Modifier.fillMaxWidth()) {
                    if (i == 0) Ico(Ic.check, 20.dp)
                    IconBtn(Ic.x, p.sub) { pr.dropPhones(x); app.platform.applySound(pr.sound) }
                }
            }
        }
        SectionHead(if (words.isEmpty()) "Popular" else "Found")
        val l = all
        when {
            l == null -> Txt("Loading the list…", 14, color = p.sub, modifier = Modifier.padding(4.dp))
            l.isEmpty() -> Txt("Couldn't load the list. Check the internet.", 14, color = p.sub, modifier = Modifier.padding(4.dp))
            found.isEmpty() -> Txt("Not in AutoEq's list of ${l.size} headphones.", 14, color = p.sub, lines = 2, modifier = Modifier.padding(4.dp))
            else -> found.chunked(if (app.wide) 2 else 1).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { x -> One(x, Modifier.weight(1f)) { Ico(Ic.plus, 20.dp, p.sub, Modifier.padding(end = 8.dp)) } }
                    if (app.wide && row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Txt("Curves from AutoEq, a free list of measured headphones. MYNA only corrects its own sound.", 12, FontWeight.SemiBold, p.sub, lines = 3, modifier = Modifier.padding(4.dp))
    }
}
