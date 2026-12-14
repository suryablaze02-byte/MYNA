package com.myna.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.myna.player.Track
import com.myna.player.online

/** How saved for offline [ts] are: null when none are online songs (they're files already), -1 not saved, 0..1 saving, 1 saved. */
@Composable
fun rememberSave(app: AppCtx, ts: List<Track>): Float? {
    val off = app.platform.offline ?: return null
    val saved by off.saved.collectAsState()
    val prog by off.progress.collectAsState()
    val on = ts.filter { it.online }
    if (on.isEmpty()) return null
    if (on.all { it.id in saved }) return 1f
    if (on.none { it.id in prog }) return -1f
    return on.sumOf { if (it.id in saved) 1.0 else (prog[it.id] ?: 0f).toDouble() }.toFloat() / on.size
}

/** Saves [ts] for offline (and adds them to the library); when all are saved already, deletes the files. */
fun toggleSave(app: AppCtx, ts: List<Track>, state: Float?) {
    val off = app.platform.offline ?: return
    val on = ts.filter { it.online }
    if (state == 1f) off.remove(on) else { app.library.setSaved(on, true); off.save(on) }
}

/** Fills the button with [color] from the bottom up as saving goes on. */
fun Modifier.saveFill(state: Float?, color: Color) = drawBehind {
    if (state != null && state >= 0f) {
        val h = size.height * state
        drawRect(color, Offset(0f, size.height - h), Size(size.width, h))
    }
}

private fun saveLabel(state: Float?) = when {
    state == null -> "Already on this device"
    state == 1f -> "Saved. Tap to remove"
    state >= 0f -> "Saving"
    else -> "Save for offline"
}

/** The Save tile beside Pause, and on album and playlist pages. */
@Composable
fun RowScope.SaveTile(app: AppCtx, ts: List<Track>, height: Dp, radius: Dp, label: Boolean) {
    val p = LocalPal.current
    val s = rememberSave(app, ts)
    val done = s == 1f
    val fg = if (done) OnLime else if (s == null) p.sub.copy(alpha = 0.5f) else p.ink
    Row(
        Modifier.weight(1f).height(height).edge(Rnd(radius)).clip(Rnd(radius)).background(p.tile).saveFill(s, Lime)
            .semantics { contentDescription = saveLabel(s) }
            .clickable(enabled = s != null) { toggleSave(app, ts, s) },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Ico(if (done) Ic.check else Ic.save, 20.dp, fg)
        if (label) {
            Spacer(Modifier.width(8.dp))
            Txt(if (done) "Saved" else "Save", 15, FontWeight.ExtraBold, fg)
        }
    }
}

/** Windows player bar: a round Save button. */
@Composable
fun SaveIconBtn(app: AppCtx, t: Track?) {
    val p = LocalPal.current
    val s = rememberSave(app, listOfNotNull(t))
    Box(
        Modifier.size(40.dp).clip(Pill).saveFill(s, Lime)
            .semantics { contentDescription = saveLabel(s) }
            .clickable(enabled = s != null) { toggleSave(app, listOfNotNull(t), s) },
        contentAlignment = Alignment.Center,
    ) { Ico(if (s == 1f) Ic.check else Ic.save, 20.dp, if (s == 1f) OnLime else if (s == null) p.sub.copy(alpha = 0.5f) else p.ink) }
}
