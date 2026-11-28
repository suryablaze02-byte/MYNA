package com.myna.player.ui

import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

actual val PixelFont: FontFamily = FontFamily(Font("font/pixelify.ttf"))

private val fx by lazy { RuntimeEffect.makeForShader(LENS) }

actual fun lensEffect(w: Float, h: Float): RenderEffect? =
    ImageFilter.makeRuntimeShader(RuntimeShaderBuilder(fx).apply { uniform("size", w, h) }, "content", null).asComposeRenderEffect()
