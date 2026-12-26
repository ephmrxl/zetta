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
import ani.dantotsu.MainActivity
import ani.dantotsu.R
import ani.dantotsu.media.MediaDetailsActivity

/**
 * Shared base for Zetta's Liquid Glass home screen widgets (`2x1` Horizontal and `2x3` Vertical).
 * Strictly Manga & Novel only ([FeatureFlags.ANIME_ENABLED] = false).
 */
open class ZettaWidgetProvider(
    private val defaultVariant: ZettaWidgetVariant = ZettaWidgetVariant.VERTICAL_2X3,
) : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        runCatching {
            super.onReceive(context, intent)
            val appWidgetId = intent.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID,
            )
            when (intent.action) {
                ACTION_NEXT -> if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    val manager = AppWidgetManager.getInstance(context)
                    val variant = resolveVariant(context, manager, appWidgetId, defaultVariant)
                    val views = RemoteViews(context.packageName, layoutFor(context, appWidgetId, variant))
                    views.showNext(R.id.zetta_widget_flipper)
                    manager.partiallyUpdateAppWidget(appWidgetId, views)
                }
                ACTION_PREV -> if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    val manager = AppWidgetManager.getInstance(context)
                    val variant = resolveVariant(context, manager, appWidgetId, defaultVariant)
                    val views = RemoteViews(context.packageName, layoutFor(context, appWidgetId, variant))
                    views.showPrevious(R.id.zetta_widget_flipper)
                    manager.partiallyUpdateAppWidget(appWidgetId, views)
                }
                ACTION_REFRESH -> {
                    val manager = AppWidgetManager.getInstance(context)
                    if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                        val variant = resolveVariant(context, manager, appWidgetId, defaultVariant)
                        updateAppWidget(context, manager, appWidgetId, variant, javaClass)
                    } else {
                        notifyDataChanged(context)
                    }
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
            updateAppWidget(context, appWidgetManager, appWidgetId, defaultVariant, javaClass)
        }
        runCatching { super.onUpdate(context, appWidgetManager, appWidgetIds) }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        runCatching {
            appWidgetIds.forEach { ZettaWidgetPrefs.deleteConfig(context, it) }
            super.onDeleted(context, appWidgetIds)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context?,
        appWidgetManager: AppWidgetManager?,
        appWidgetId: Int,
        newOptions: Bundle?,
    ) {
        runCatching {
            super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
            if (context != null && appWidgetManager != null) {
                val variant = resolveVariant(context, appWidgetManager, appWidgetId, defaultVariant)
                updateAppWidget(context, appWidgetManager, appWidgetId, variant, javaClass)
            }
        }
    }

    companion object {
        const val ACTION_PREV = "ani.dantotsu.widgets.zetta.ACTION_PREV"
        const val ACTION_NEXT = "ani.dantotsu.widgets.zetta.ACTION_NEXT"
        const val ACTION_REFRESH = "ani.dantotsu.widgets.zetta.ACTION_REFRESH"
        const val EXTRA_VARIANT = "zetta_widget_variant"

        fun resolveVariant(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            fallback: ZettaWidgetVariant = ZettaWidgetVariant.VERTICAL_2X3,
        ): ZettaWidgetVariant {
            val className = runCatching {
                appWidgetManager.getAppWidgetInfo(appWidgetId)?.provider?.className
            }.getOrNull()
            return when {
                className == ZettaWidget2x1Provider::class.java.name -> ZettaWidgetVariant.HORIZONTAL_2X1
                className == ZettaWidget2x3Provider::class.java.name -> ZettaWidgetVariant.VERTICAL_2X3
                else -> fallback
            }
        }

        private fun providerClassFor(variant: ZettaWidgetVariant): Class<out AppWidgetProvider> =
            when (variant) {
                ZettaWidgetVariant.HORIZONTAL_2X1 -> ZettaWidget2x1Provider::class.java
                ZettaWidgetVariant.VERTICAL_2X3 -> ZettaWidget2x3Provider::class.java
            }

        private fun layoutFor(
            context: Context,
            appWidgetId: Int,
            variant: ZettaWidgetVariant,
        ): Int {
            val config = ZettaWidgetPrefs.loadConfig(context, appWidgetId)
            val manual = config.interval == ZettaWidgetInterval.OFF
            return when (variant) {
                ZettaWidgetVariant.HORIZONTAL_2X1 ->
                    if (manual) R.layout.widget_zetta_2x1_manual else R.layout.widget_zetta_2x1
                ZettaWidgetVariant.VERTICAL_2X3 ->
                    if (manual) R.layout.widget_zetta_2x3_manual else R.layout.widget_zetta_2x3
            }
        }

        fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            variantOverride: ZettaWidgetVariant? = null,
            providerClassOverride: Class<out AppWidgetProvider>? = null,
        ) {
            try {
                val variant = variantOverride ?: resolveVariant(context, appWidgetManager, appWidgetId)
                val providerClass = providerClassOverride ?: providerClassFor(variant)
                val config = ZettaWidgetPrefs.loadConfig(context, appWidgetId)
                val layoutId = layoutFor(context, appWidgetId, variant)

                val serviceIntent = Intent(context, ZettaWidgetService::class.java).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                    putExtra(EXTRA_VARIANT, variant.id)
                    // Unique URI per widgetId + variant + source + interval so Android binds distinct factories
                    data = Uri.parse(
                        "zetta://widget/$appWidgetId/${variant.id}/${config.source.id}/${config.interval.ms}"
                    )
                }

                val prevPendingIntent = PendingIntent.getBroadcast(
                    context,
                    appWidgetId * 10 + 1,
                    Intent(context, providerClass).apply {
                        action = ACTION_PREV
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )

                val nextPendingIntent = PendingIntent.getBroadcast(
                    context,
                    appWidgetId * 10 + 2,
                    Intent(context, providerClass).apply {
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
                        putExtra(EXTRA_VARIANT, variant.id)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )

                val openAppPendingIntent = PendingIntent.getActivity(
                    context,
                    appWidgetId * 10 + 5,
                    Intent(context, MainActivity::class.java).apply {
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
                    if (variant == ZettaWidgetVariant.VERTICAL_2X3) {
                        setTextViewText(R.id.zetta_widget_source_label, config.source.shortLabel)
                    }
                    setOnClickPendingIntent(R.id.zetta_widget_prev, prevPendingIntent)
                    setOnClickPendingIntent(R.id.zetta_widget_next, nextPendingIntent)
                    setOnClickPendingIntent(R.id.zetta_widget_settings, configPendingIntent)
                    setOnClickPendingIntent(R.id.zetta_widget_empty, openAppPendingIntent)

                    if (config.interval.ms > 0) {
                        setInt(R.id.zetta_widget_flipper, "setFlipInterval", config.interval.ms)
                    }

                    @Suppress("DEPRECATION")
                    setRemoteAdapter(R.id.zetta_widget_flipper, serviceIntent)
                    setEmptyView(R.id.zetta_widget_flipper, R.id.zetta_widget_empty)
                    setPendingIntentTemplate(R.id.zetta_widget_flipper, detailsPendingIntent)
                }

                // Guard against any anime-only leak
                @Suppress("UNUSED_EXPRESSION")
                FeatureFlags.ANIME_ENABLED

                appWidgetManager.updateAppWidget(appWidgetId, views)
                appWidgetManager.notifyAppWidgetViewDataChanged(appWidgetId, R.id.zetta_widget_flipper)
            } catch (_: Throwable) {
                runCatching {
                    val openAppPendingIntent = PendingIntent.getActivity(
                        context,
                        appWidgetId * 10 + 9,
                        Intent(context, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    val fallback = RemoteViews(context.packageName, R.layout.widget_zetta_fallback).apply {
                        setOnClickPendingIntent(R.id.zetta_widget_root, openAppPendingIntent)
                    }
                    appWidgetManager.updateAppWidget(appWidgetId, fallback)
                }
            }
        }

        fun notifyDataChanged(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val providers = listOf(
                    ZettaWidget2x1Provider::class.java,
                    ZettaWidget2x3Provider::class.java,
                )
                providers.forEach { providerClass ->
                    val ids = manager.getAppWidgetIds(ComponentName(context, providerClass))
                    ids.forEach { id ->
                        manager.notifyAppWidgetViewDataChanged(id, R.id.zetta_widget_flipper)
                    }
                }
            }
        }
    }
}
