package ani.dantotsu.widgets.zetta

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import ani.dantotsu.FeatureFlags
import ani.dantotsu.R
import ani.dantotsu.util.BitmapUtil
import java.io.Serializable

/**
 * RemoteViewsService backing the Zetta 2x3 liquid glass [android.widget.AdapterViewFlipper].
 */
class ZettaWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        ZettaWidgetRemoteViewsFactory(applicationContext, intent)
}

private class ZettaWidgetRemoteViewsFactory(
    private val context: Context,
    intent: Intent,
) : RemoteViewsService.RemoteViewsFactory {

    private val appWidgetId: Int = intent.getIntExtra(
        AppWidgetManager.EXTRA_APPWIDGET_ID,
        AppWidgetManager.INVALID_APPWIDGET_ID,
    )
    private var config: ZettaWidgetConfig = ZettaWidgetConfig()
    private var items: List<ZettaWidgetItem> = emptyList()

    override fun onCreate() {
        reload()
    }

    override fun onDataSetChanged() {
        reload()
    }

    override fun onDestroy() {
        items = emptyList()
    }

    private fun reload() {
        config = ZettaWidgetPrefs.loadConfig(context, appWidgetId)
        val raw = ZettaWidgetPrefs.loadItems(context, config.source)
        items = if (FeatureFlags.ANIME_ENABLED) raw else raw
    }

    override fun getCount(): Int = items.size

    override fun getViewAt(position: Int): RemoteViews? {
        val item = items.getOrNull(position) ?: return null
        val views = RemoteViews(context.packageName, R.layout.widget_zetta_card).apply {
            setTextViewText(R.id.zetta_widget_format, item.formatLabel)
            setTextViewText(R.id.zetta_widget_title, item.title)
            setTextViewText(R.id.zetta_widget_progress, item.progressText(config.source))
            setViewVisibility(
                R.id.zetta_widget_releasing_dot,
                if (item.isReleasing || item.isNewUpdate) View.VISIBLE else View.GONE,
            )

            val coverBitmap = loadRoundedCover(item.coverUrl)
            if (coverBitmap != null) {
                setImageViewBitmap(R.id.zetta_widget_cover, coverBitmap)
            } else {
                setImageViewResource(R.id.zetta_widget_cover, R.drawable.zetta_widget_cover_placeholder)
            }

            val fillInIntent = Intent().apply {
                putExtra("mediaId", item.id)
                putExtra("media", item.toLightweightMedia() as Serializable)
                putExtra("fromWidget", true)
            }
            setOnClickFillInIntent(R.id.zetta_widget_card_root, fillInIntent)
        }
        return views
    }

    private fun loadRoundedCover(url: String?): Bitmap? {
        if (url.isNullOrBlank()) return null
        return runCatching {
            val raw = BitmapUtil.downloadImageAsBitmap(url) ?: return null
            val density = context.resources.displayMetrics.density
            val targetW = (68 * density).toInt().coerceAtLeast(1)
            val targetH = (102 * density).toInt().coerceAtLeast(1)
            centerCropRounded(raw, targetW, targetH, 14f * density)
        }.getOrNull()
    }

    private fun centerCropRounded(
        source: Bitmap,
        targetWidth: Int,
        targetHeight: Int,
        cornerRadiusPx: Float,
    ): Bitmap {
        val output = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val scale: Float
        var dx = 0f
        var dy = 0f
        if (source.width * targetHeight > targetWidth * source.height) {
            scale = targetHeight.toFloat() / source.height.toFloat()
            dx = (targetWidth - source.width * scale) * 0.5f
        } else {
            scale = targetWidth.toFloat() / source.width.toFloat()
            dy = (targetHeight - source.height * scale) * 0.5f
        }

        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(dx, dy)
        }
        paint.shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(matrix)
        }
        canvas.drawRoundRect(
            RectF(0f, 0f, targetWidth.toFloat(), targetHeight.toFloat()),
            cornerRadiusPx,
            cornerRadiusPx,
            paint,
        )
        return output
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long = items.getOrNull(position)?.id?.toLong() ?: position.toLong()

    override fun hasStableIds(): Boolean = true
}
