package com.myna.player

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The home screen player. It changes shape as it is resized: one row, a square with a big cover, or two rows with recent songs. */
class PlayerWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = refresh(ctx)
    override fun onAppWidgetOptionsChanged(ctx: Context, m: AppWidgetManager, id: Int, o: Bundle) = refresh(ctx)

    override fun onReceive(ctx: Context, intent: Intent) {
        val app = ctx.applicationContext as MynaApplication
        val a = intent.action.orEmpty()
        when {
            a == LIKE -> app.engine.state.value.current?.let { app.library.likes.toggle(it); refresh(ctx) }
            a == MediaControls.TOGGLE || a == MediaControls.NEXT || a == MediaControls.PREV -> app.controls.command(a)
            a.startsWith(RECENT) -> {
                val list = app.library.recent.tracks
                val i = list.indexOfFirst { it.id == intent.getStringExtra("id") }
                if (i >= 0) app.engine.play(list, i, from = "Recently played")
            }
            else -> super.onReceive(ctx, intent)
        }
    }

    companion object {
        private const val LIKE = "widget.like"
        private const val RECENT = "widget.recent"

        /** Keeps the widgets up to date with the player. */
        fun follow(app: MynaApplication) {
            app.scope.launch { app.engine.state.map { it.current?.id to it.playing }.distinctUntilChanged().collectLatest { draw(app) } }
        }

        private fun refresh(ctx: Context) {
            val app = ctx.applicationContext as MynaApplication
            app.scope.launch { draw(app) }
        }

        private suspend fun draw(app: MynaApplication) {
            val m = AppWidgetManager.getInstance(app)
            val ids = m.getAppWidgetIds(ComponentName(app, PlayerWidget::class.java))
            if (ids.isEmpty()) return
            val t = app.engine.state.value.current
            val recent = app.library.recent.tracks.filter { it.id != t?.id }.take(4)
            val cover = t?.let { app.library.art.get(it)?.asAndroidBitmap() }
            val small = recent.map { app.library.art.get(it)?.asAndroidBitmap() }
            ids.forEach { m.updateAppWidget(it, views(app, m, it, t, recent, cover, small)) }
        }

        private fun views(app: MynaApplication, m: AppWidgetManager, id: Int, t: Track?, recent: List<Track>, cover: Bitmap?, small: List<Bitmap?>): RemoteViews {
            val o = m.getAppWidgetOptions(id)
            // Upright, the launcher's smallest width and largest height are the real ones.
            val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
            val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 60)
            val shape = if (h < 120) R.layout.widget_row else if (w < 220) R.layout.widget_square else R.layout.widget_large
            fun tap(action: String, song: String? = null) = PendingIntent.getBroadcast(
                app, action.hashCode(), Intent(app, PlayerWidget::class.java).setAction(action).putExtra("id", song), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val open = PendingIntent.getActivity(app, 3, Intent(app, MainActivity::class.java).putExtra("np", t != null), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            return RemoteViews(app.packageName, shape).apply {
                setTextViewText(R.id.w_title, t?.title ?: "MYNA")
                setTextViewText(R.id.w_artist, t?.artist ?: "Tap to pick a song")
                val big = shape == R.layout.widget_square
                if (cover != null) setImageViewBitmap(R.id.w_cover, round(cover, if (big) 360 else 160, if (big) 0.11f else 0.22f))
                else setImageViewResource(R.id.w_cover, R.mipmap.ic_launcher)
                setImageViewResource(R.id.w_play, if (app.engine.state.value.playing) R.drawable.ic_pause else R.drawable.ic_play)
                setOnClickPendingIntent(R.id.w_cover, open)
                setOnClickPendingIntent(android.R.id.background, open)
                setOnClickPendingIntent(R.id.w_play, if (t != null) tap(MediaControls.TOGGLE) else open)
                if (!big) setOnClickPendingIntent(R.id.w_next, tap(MediaControls.NEXT))
                if (shape == R.layout.widget_row) {
                    setOnClickPendingIntent(R.id.w_prev, tap(MediaControls.PREV))
                    // Narrower than four cells there is no room for Previous.
                    setViewVisibility(R.id.w_prev, if (w < 250) View.GONE else View.VISIBLE)
                }
                if (shape == R.layout.widget_large) {
                    setImageViewResource(R.id.w_like, if (t != null && app.library.likes.has(t)) R.drawable.ic_heart_on else R.drawable.ic_heart)
                    setOnClickPendingIntent(R.id.w_like, tap(LIKE))
                    listOf(R.id.w_r1, R.id.w_r2, R.id.w_r3, R.id.w_r4).forEachIndexed { i, v ->
                        val r = recent.getOrNull(i)
                        setViewVisibility(v, if (r == null) View.INVISIBLE else View.VISIBLE)
                        if (r == null) return@forEachIndexed
                        small[i]?.let { setImageViewBitmap(v, round(it, 200, 0.14f)) } ?: setImageViewResource(v, R.mipmap.ic_launcher)
                        setContentDescription(v, "Play ${r.title}")
                        setOnClickPendingIntent(v, tap("$RECENT$i", r.id))
                    }
                }
            }
        }

        /** [b] cut square, [px] wide, with round corners. */
        private fun round(b: Bitmap, px: Int, corner: Float): Bitmap {
            val src = if (b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false) else b
            val side = minOf(src.width, src.height)
            val k = px.toFloat() / side
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            paint.shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setTranslate(-(src.width - side) / 2f, -(src.height - side) / 2f); postScale(k, k) })
            }
            return Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { Canvas(it).drawRoundRect(0f, 0f, px.toFloat(), px.toFloat(), px * corner, px * corner, paint) }
        }
    }
}
