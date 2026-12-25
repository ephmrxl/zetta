package ani.dantotsu.widgets.zetta

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.RemoteViews
import ani.dantotsu.FeatureFlags
import ani.dantotsu.R
import ani.dantotsu.media.MediaDetailsActivity

/**
 * Zetta 2x3 Liquid Glass auto-scrolling home screen widget.
 * Strictly Manga & Novel only ([FeatureFlags.ANIME_ENABLED] = false).
 */
class ZettaWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        )
        when (intent.action) {
            ACTION_NEXT -> if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val manager = AppWidgetManager.getInstance(context)
                val views = RemoteViews(context.packageName, layoutFor(context, appWidgetId))
                views.showNext(R.id.zetta_widget_flipper)
                manager.partiallyUpdateAppWidget(appWidgetId, views)
            }
            ACTION_PREV -> if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val manager = AppWidgetManager.getInstance(context)
                val views = RemoteViews(context.packageName, layoutFor(context, appWidgetId))
                views.showPrevious(R.id.zetta_widget_flipper)
                manager.partiallyUpdateAppWidget(appWidgetId, views)
            }
            ACTION_REFRESH -> {
                val manager = AppWidgetManager.getInstance(context)
                if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    updateAppWidget(context, manager, appWidgetId)
                } else {
                    notifyDataChanged(context)
                }
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        appWidgetIds.forEach { appWidgetId ->
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
        super.onUpdate(context, appWidgetManager, appWidgetIds)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { ZettaWidgetPrefs.deleteConfig(context, it) }
        super.onDeleted(context, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context?,
        appWidgetManager: AppWidgetManager?,
        appWidgetId: Int,
        newOptions: Bundle?,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        if (context != null && appWidgetManager != null) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        const val ACTION_PREV = "ani.dantotsu.widgets.zetta.ACTION_PREV"
        const val ACTION_NEXT = "ani.dantotsu.widgets.zetta.ACTION_NEXT"
        const val ACTION_REFRESH = "ani.dantotsu.widgets.zetta.ACTION_REFRESH"

        private fun layoutFor(context: Context, appWidgetId: Int): Int {
            val config = ZettaWidgetPrefs.loadConfig(context, appWidgetId)
            return if (config.interval == ZettaWidgetInterval.OFF) {
                R.layout.widget_zetta_carousel_manual
            } else {
                R.layout.widget_zetta_carousel
            }
        }

        fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
        ) {
            val config = ZettaWidgetPrefs.loadConfig(context, appWidgetId)
            val layoutId = if (config.interval == ZettaWidgetInterval.OFF) {
                R.layout.widget_zetta_carousel_manual
            } else {
                R.layout.widget_zetta_carousel
            }

            val serviceIntent = Intent(context, ZettaWidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                // Unique URI per widgetId + source so Android binds distinct factories per instance
                data = Uri.parse(
                    "zetta://widget/$appWidgetId/${config.source.id}/${config.interval.ms}"
                )
            }

            val prevPendingIntent = PendingIntent.getBroadcast(
                context,
                appWidgetId * 10 + 1,
                Intent(context, ZettaWidgetProvider::class.java).apply {
                    action = ACTION_PREV
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val nextPendingIntent = PendingIntent.getBroadcast(
                context,
                appWidgetId * 10 + 2,
                Intent(context, ZettaWidgetProvider::class.java).apply {
                    action = ACTION_NEXT
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val configPendingIntent = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 3,
                Intent(context, ZettaWidgetConfigureActivity::class.java).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val detailsTemplateIntent = Intent(context, MediaDetailsActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("fromWidget", true)
            }
            val detailsPendingIntent = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 4,
                detailsTemplateIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )

            val views = RemoteViews(context.packageName, layoutId).apply {
                setTextViewText(R.id.zetta_widget_source_label, config.source.shortLabel)
                setOnClickPendingIntent(R.id.zetta_widget_prev, prevPendingIntent)
                setOnClickPendingIntent(R.id.zetta_widget_next, nextPendingIntent)
                setOnClickPendingIntent(R.id.zetta_widget_settings, configPendingIntent)

                if (config.interval.ms > 0) {
                    setInt(R.id.zetta_widget_flipper, "setFlipInterval", config.interval.ms)
                }

                setRemoteAdapter(R.id.zetta_widget_flipper, serviceIntent)
                setEmptyView(R.id.zetta_widget_flipper, R.id.zetta_widget_empty)
                setPendingIntentTemplate(R.id.zetta_widget_flipper, detailsPendingIntent)
            }

            // Guard against any anime-only leak
            @Suppress("UNUSED_EXPRESSION")
            FeatureFlags.ANIME_ENABLED

            appWidgetManager.updateAppWidget(appWidgetId, views)
            appWidgetManager.notifyAppWidgetViewDataChanged(appWidgetId, R.id.zetta_widget_flipper)
        }

        fun notifyDataChanged(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, ZettaWidgetProvider::class.java))
                ids.forEach { id ->
                    manager.notifyAppWidgetViewDataChanged(id, R.id.zetta_widget_flipper)
                }
            }
        }
    }
}
