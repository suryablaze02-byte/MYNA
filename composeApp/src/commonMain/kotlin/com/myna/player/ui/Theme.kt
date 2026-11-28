package com.myna.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.math.max
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp

/** Bento colours. [block] is the "black tile" (inverted in dark mode), [soft] and [lav] are the pastel tiles. */
@Immutable
data class Pal(
    val tray: Color, val tile: Color, val ink: Color, val sub: Color, val line: Color,
    val block: Color, val onBlock: Color, val soft: Color, val lav: Color, val dark: Boolean,
    val accent: Color = Color(0xFFC6F432), val onAccent: Color = Color(0xFF111111), val edge: Color = Color.Transparent,
)

/** The skin's accent (Bento's lime), and the colour on top of it. */
val Lime: Color @Composable @ReadOnlyComposable get() = LocalPal.current.accent
val OnLime: Color @Composable @ReadOnlyComposable get() = LocalPal.current.onAccent

val LightPal = Pal(
    tray = Color(0xFFEDEDF0), tile = Color.White, ink = Color(0xFF111111), sub = Color(0xFF6E6E73),
    line = Color(0xFFE2E2E6), block = Color(0xFF111111), onBlock = Color.White,
    soft = Color(0xFFE9F8B8), lav = Color(0xFFDCD7FF), dark = false,
)
val DarkPal = Pal(
    tray = Color(0xFF0B0B0D), tile = Color(0xFF1C1C1F), ink = Color(0xFFF4F4F5), sub = Color(0xFF9B9BA3),
    line = Color(0xFF2C2C30), block = Color(0xFFF4F4F5), onBlock = Color(0xFF111111),
    soft = Color(0xFF2E3A10), lav = Color(0xFF2A2647), dark = true,
)

/**
 * A look: colours, corners ([round] scales every corner, 0 makes them square), [border] in the palette's edge colour,
 * a [hard] offset shadow, a soft [lift] shadow, a [wall] behind the tray (1 colour blobs, 2 plain white or black)
 * and a [font] (0 system, 1 monospace, 2 pixel). Layout never changes.
 */
@Immutable
data class Skin(
    val name: String, val light: Pal, val dark: Pal = light, val round: Float = 1f, val border: Dp = 0.dp,
    val hard: Dp = 0.dp, val hardColor: Color = Color.Black, val lift: Dp = 0.dp, val wall: Int = 0, val font: Int = 0,
)

private fun c(v: Long) = Color(v)

val SKINS = listOf(
    Skin("Bento", LightPal, DarkPal),
    Skin("Clay", Pal(c(0xFFF6EEE7), c(0xFFFFFFFF), c(0xFF2B2340), c(0xFF625877), c(0xFFEFE5DC), c(0xFF3B2F7A), c(0xFFFFFFFF),
        c(0xFFD9F2E3), c(0xFFFFE1D8), false, c(0xFFFFB4A2), c(0xFF2B2340)), round = 1.5f, lift = 6.dp),
    Skin("Brutalist", Pal(c(0xFFF2F0E6), c(0xFFFFFFFF), c(0xFF000000), c(0xFF333333), c(0xFFE5E2D6), c(0xFF000000), c(0xFFFFFFFF),
        c(0xFFFFE14D), c(0xFFFFC2D6), false, c(0xFFFF3B1F), c(0xFF000000), c(0xFF000000)), round = 0f, border = 3.dp, hard = 5.dp, font = 1),
    Skin("Swiss", Pal(c(0xFFF4F4F1), c(0xFFFFFFFF), c(0xFF111111), c(0xFF555555), c(0xFFE4E4E0), c(0xFF111111), c(0xFFFFFFFF),
        c(0xFFFFFFFF), c(0xFFFFFFFF), false, c(0xFFD61F16), c(0xFFFFFFFF), c(0xFF111111)), round = 0.2f, border = 1.dp),
    Skin("Glass", Pal(c(0x4D1A1630), c(0xF23E3A5C), c(0xFFFFFFFF), c(0xD1FFFFFF), c(0x33FFFFFF), c(0x6B0A0818), c(0xFFFFFFFF),
        c(0xF2534E75), c(0xF2534E75), true, c(0xFFB8F5D8), c(0xFF0B1020), c(0x66FFFFFF)), round = 1.3f, border = 1.dp, wall = 1),
    Skin("Mono", Pal(c(0xFFFFFFFF), c(0xFFFFFFFF), c(0xFF111111), c(0xFF555555), c(0xFFEAEAEA), c(0xFF111111), c(0xFFFFFFFF),
        c(0xFFF1F1F1), c(0xFFF1F1F1), false, c(0xFF111111), c(0xFFFFFFFF), c(0xFF111111)), border = 1.5.dp),
    Skin("Midnight", Pal(c(0xFF000000), c(0xFF121214), c(0xFFF5F5F7), c(0xFFA1A1AA), c(0xFF232328), c(0xFF1B1B20), c(0xFFF5F5F7),
        c(0xFF0E1A2E), c(0xFF1A1530), true, c(0xFF4DA3FF), c(0xFF000000), c(0xFF232328)), round = 1.2f, border = 1.dp),
    Skin("Soft UI", Pal(c(0xFFE6E9EF), c(0xFFE6E9EF), c(0xFF2E3440), c(0xFF525A68), c(0xFFD5D9E1), c(0xFFD5DAE3), c(0xFF2E3440),
        c(0xFFE6E9EF), c(0xFFE6E9EF), false, c(0xFF4C5BEF), c(0xFFFFFFFF), c(0xB3FFFFFF)), round = 1.2f, border = 1.dp, lift = 8.dp),
    Skin("Liquid Glass",
        Pal(c(0x4DFFFFFF), c(0x1FFFFFFF), c(0xFF0F1222), c(0xFF2E3348), c(0x330F1222), c(0xCC0F1222), c(0xFFFFFFFF),
            c(0x59FFFFFF), c(0x59FFFFFF), false, c(0xFF0066DD), c(0xFFFFFFFF), c(0xD9FFFFFF)),
        Pal(c(0x4D000000), c(0x14FFFFFF), c(0xFFFFFFFF), c(0xEBFFFFFF), c(0x33FFFFFF), c(0x24FFFFFF), c(0xFFFFFFFF),
            c(0x1AFFFFFF), c(0x1AFFFFFF), true, c(0xFF9FE3FF), c(0xFF0B1020), c(0x8CFFFFFF)),
        round = 1.5f, border = 1.dp, wall = 2),
    Skin("Material", Pal(c(0xFFFEF7FF), c(0xFFF3EDF7), c(0xFF1D1B20), c(0xFF49454F), c(0xFFE7E0EC), c(0xFF6750A4), c(0xFFFFFFFF),
        c(0xFFFFD8E4), c(0xFFEADDFF), false, c(0xFFD0BCFF), c(0xFF21005D)), round = 1.5f),
    Skin("Pixel", Pal(c(0xFF1A1C2C), c(0xFF333C57), c(0xFFF4F4F4), c(0xFF94B0C2), c(0xFF41496A), c(0xFF29366F), c(0xFFF4F4F4),
        c(0xFF257179), c(0xFF5D275D), true, c(0xFFA7F070), c(0xFF1A1C2C), c(0xFF0B0C14)), round = 0f, border = 3.dp, hard = 4.dp, hardColor = c(0xFF0B0C14), font = 2),
)

val LocalPal = staticCompositionLocalOf { LightPal }
val LocalSkin = staticCompositionLocalOf { SKINS[0] }

/** The pixel font, bundled per platform. */
expect val PixelFont: FontFamily

/** A rounded corner scaled by the skin. */
@Composable @ReadOnlyComposable
fun Rnd(r: Dp): Shape = LocalSkin.current.round.let { if (it == 0f) RectangleShape else RoundedCornerShape(r * it) }

@Composable @ReadOnlyComposable
fun RndTop(r: Dp): Shape = LocalSkin.current.round.let { if (it == 0f) RectangleShape else RoundedCornerShape(topStart = r * it, topEnd = r * it) }

/** Round buttons, square in square skins. */
val Pill: Shape @Composable @ReadOnlyComposable get() = if (LocalSkin.current.round == 0f) RectangleShape else CircleShape

/** The skin's border and shadows for a tile of [shape]. Goes before the tile's clip. */
@Composable
fun Modifier.edge(shape: Shape): Modifier {
    val s = LocalSkin.current
    val p = LocalPal.current
    var m = this
    if (s.hard > 0.dp) m = m.drawBehind { val o = s.hard.toPx(); translate(o, o) { drawOutline(shape.createOutline(size, layoutDirection, this), s.hardColor) } }
    if (s.lift > 0.dp) m = m.shadow(s.lift, shape, clip = false, ambientColor = p.ink.copy(alpha = 0.25f), spotColor = p.block.copy(alpha = 0.35f))
    if (s.wall == 2) {
        val bd = LocalBackdrop.current
        // Floating glass hides the page under it, then shows it again bent.
        if (bd != null) m = m.drawBehind { drawOutline(shape.createOutline(size, layoutDirection, this), if (p.dark) Color.Black else Color.White) }
        if (bd != null) m = m.refract(bd, shape)
        // Specular rim: bright top-left and bottom-right, nearly clear between, like the light catching thick glass.
        // On white, a darker middle lets the clear glass show its edge. (A shadow here leaks through the clear tile.)
        val mid = if (p.dark) Color.White.copy(alpha = 0.12f) else p.ink.copy(alpha = 0.18f)
        return m.border(s.border, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.95f), mid, Color.White.copy(alpha = 0.6f))), shape)
    }
    if (s.border > 0.dp) m = m.border(s.border, p.edge, shape)
    return m
}

@Composable
/** [mode]: 0 follows the system, 1 light, 2 dark (only Bento has both). [skin] indexes [SKINS]. */
fun MynaTheme(mode: Int = 0, skin: Int = 0, content: @Composable () -> Unit) {
    val dark = when (mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val s = SKINS.getOrElse(skin) { SKINS[0] }
    val p = if (dark) s.dark else s.light
    val solid = if (p.tile.alpha < 1f) p.tray.copy(alpha = 1f) else p.tile // menus and dialogs stay readable on glass skins
    val scheme = (if (p.dark) darkColorScheme(primary = p.accent, onPrimary = p.onAccent, background = p.tray, surface = solid, onSurface = p.ink, onBackground = p.ink)
    else lightColorScheme(primary = p.accent, onPrimary = p.onAccent, background = p.tray, surface = solid, onSurface = p.ink, onBackground = p.ink))
        .copy(surfaceContainer = solid, surfaceContainerHigh = solid, surfaceTint = solid)
    MaterialTheme(colorScheme = scheme, shapes = androidx.compose.material3.Shapes(extraSmall = RoundedCornerShape(16.dp * s.round))) {
        val font = when (s.font) { 1 -> FontFamily.Monospace; 2 -> PixelFont; else -> null }
        CompositionLocalProvider(
            LocalPal provides p, LocalSkin provides s, LocalContentColor provides p.ink,
            LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = font ?: LocalTextStyle.current.fontFamily),
        ) { content() }
    }
}

/** What sits behind the tray on glass skins: colour blobs on Glass; on Liquid Glass plain white or black (never the playing cover). */
@Composable
fun SkinWall() {
    val s = LocalSkin.current
    if (s.wall == 0) return
    val p = LocalPal.current
    if (s.wall == 2) androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(if (p.dark) Color.Black else Color.White))
    else androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().drawBehind {
        fun blob(x: Float, y: Float, r: Float, c: Color) =
            drawRect(Brush.radialGradient(listOf(c, Color.Transparent), Offset(size.width * x, size.height * y), size.maxDimension * r))
        blob(0.15f, 0.2f, 0.45f, Color(0xFFC9A227)); blob(0.85f, 0.55f, 0.5f, Color(0xFF5B3FA8)); blob(0.3f, 0.9f, 0.55f, Color(0xFF1F5E7A))
    })
}

/** The page as last drawn, and where it sits, so glass floating over it (the phone's bar) can bend what scrolls beneath. */
class Backdrop(val layer: androidx.compose.ui.graphics.layer.GraphicsLayer) { var origin by mutableStateOf(Offset.Zero) }

/** Set only around glass that floats over the page, never inside the page (it would draw itself). */
val LocalBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/** A lens for a w x h piece of glass: pulls the picture toward the centre, much more near the rim. Null where the platform can't. */
expect fun lensEffect(w: Float, h: Float): androidx.compose.ui.graphics.RenderEffect?

/** The lens in AGSL (Android) and SkSL (Windows). */
const val LENS = """
uniform shader content;
uniform float2 size;
half4 main(float2 p) {
    float2 c = size * 0.5;
    float2 d = p - c;
    float r = min(size.x, size.y) * 0.45;
    float2 q = abs(d) - (c - r);
    float dist = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
    float rim = clamp(1.0 + dist / (min(size.x, size.y) * 0.5), 0.0, 1.0);
    float k = 0.10 + 0.45 * rim * rim * rim;
    return content.eval(c + d * (1.0 - k));
}
"""

/** Draws the page behind this glass, bent by [lensEffect], inside [shape]. */
@Composable
private fun Modifier.refract(bd: Backdrop, shape: Shape): Modifier {
    val layer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    var at by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { at = it.positionInRoot() }.drawBehind {
        val fx = lensEffect(size.width, size.height) ?: return@drawBehind
        layer.renderEffect = fx
        layer.record { translate(bd.origin.x - at.x, bd.origin.y - at.y) { drawLayer(bd.layer) } }
        clipPath(Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawBehind)) }) { drawLayer(layer) }
    }
}
