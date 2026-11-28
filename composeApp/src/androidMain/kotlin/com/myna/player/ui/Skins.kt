package com.myna.player.ui

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.myna.player.R

actual val PixelFont: FontFamily = FontFamily(Font(R.font.pixelify))

// shortcut: runtime shaders need Android 13; older phones show the page unbent under the glass.
actual fun lensEffect(w: Float, h: Float): RenderEffect? {
    if (Build.VERSION.SDK_INT < 33) return null
    val sh = RuntimeShader(LENS).apply { setFloatUniform("size", w, h) }
    return android.graphics.RenderEffect.createRuntimeShaderEffect(sh, "content").asComposeRenderEffect()
}
