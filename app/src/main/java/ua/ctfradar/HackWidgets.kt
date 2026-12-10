package ua.ctfradar

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import java.time.format.DateTimeFormatter

/** Shared behaviour of the three hackathon widgets: draw from cache, then refresh a stale cache. */
abstract class HackWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        HackWidgets.updateAll(ctx)
        if (System.currentTimeMillis() - HackStore.updatedAt(ctx) < 3 * 60 * 60 * 1000L) return
        val pending = goAsync()
        val app = ctx.applicationContext
        Thread {
            try {
                HackStore.refresh(app)
                HackWidgets.updateAll(app)
            } catch (ignored: Exception) {
                // Offline: the widget keeps showing the cached list.
            } finally {
                pending.finish()
            }
        }.start()
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, options: Bundle) {
        HackWidgets.updateAll(ctx)
    }
}

/** 2x1: days until the nearest hackathon. */
class SmallHackWidget : HackWidgetProvider()

/** 4x2: the nearest hackathon, then more if the height allows. */
class NextHackWidget : HackWidgetProvider()

/** 4x3: the nearest hackathon and up to four next ones. */
class ListHackWidget : HackWidgetProvider()

object HackWidgets {
    private val providers = listOf(
        SmallHackWidget::class.java to R.layout.widget_small,
        NextHackWidget::class.java to R.layout.widget_next,
        ListHackWidget::class.java to R.layout.widget_list,
    )

    private val rowIds = listOf(
        intArrayOf(R.id.w_row1, R.id.w_row1_date, R.id.w_row1_title, R.id.w_row1_left),
        intArrayOf(R.id.w_row2, R.id.w_row2_date, R.id.w_row2_title, R.id.w_row2_left),
        intArrayOf(R.id.w_row3, R.id.w_row3_date, R.id.w_row3_title, R.id.w_row3_left),
        intArrayOf(R.id.w_row4, R.id.w_row4_date, R.id.w_row4_title, R.id.w_row4_left),
    )

    fun updateAll(ctx: Context) {
        try {
            val mgr = AppWidgetManager.getInstance(ctx)
            for ((cls, layout) in providers) {
                for (id in mgr.getAppWidgetIds(ComponentName(ctx, cls))) {
                    mgr.updateAppWidget(id, build(ctx, layout, mgr.getAppWidgetOptions(id)))
                }
            }
        } catch (ignored: Exception) {
        }
    }

    private fun build(ctx: Context, layout: Int, options: Bundle?): RemoteViews {
        L.lang = Store.lang(ctx)
        val pal = Pal(Store.isDark(ctx))
        val small = layout == R.layout.widget_small
        val rv = RemoteViews(ctx.packageName, layout)
        rv.setInt(R.id.w_root, "setBackgroundColor", pal.bg)
        rv.setTextColor(R.id.w_label, pal.accent)
        rv.setTextColor(R.id.w_title, pal.fg)

        val list = HackStore.load(ctx)
        val h = list.firstOrNull()
        val size = (if (small) 24f else 30f) * ctx.resources.displayMetrics.scaledDensity
        val count = when {
            h == null -> "--"
            HackStore.daysLeft(h) == 0L -> L.t("sec_today")
            else -> "${HackStore.daysLeft(h)}${L.t("u_d")}"
        }.uppercase(L.locale)
        val label = if (h == null) L.t("h_title") else "${L.t("h_title")} · ${HackStore.whenText(h)}"
        rv.setTextViewText(R.id.w_label, label.uppercase(L.locale))
        rv.setImageViewBitmap(R.id.w_count, Widget.pixelBitmap(ctx, count, pal.fg, size))
        rv.setTextViewText(R.id.w_title, h?.title ?: L.t(if (HackStore.updatedAt(ctx) > 0) "h_empty" else "h_w_empty"))

        if (!small) {
            rv.setViewVisibility(R.id.w_chrono, View.GONE)
            rv.setTextColor(R.id.w_meta, pal.fg2)
            rv.setTextColor(R.id.w_more, pal.fg3)
            rv.setInt(R.id.w_div, "setBackgroundColor", pal.line)
            val meta = if (h == null) "dou.ua" else listOf(h.dateText, h.place).filter { it.isNotBlank() }.joinToString(" · ")
            rv.setTextViewText(R.id.w_meta, meta.uppercase(L.locale))
            showRows(rv, list.drop(1), rowsFor(layout, options), pal)
        }

        val open = Intent(ctx, HackathonActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        rv.setOnClickPendingIntent(R.id.w_root,
            PendingIntent.getActivity(ctx, 9100, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        return rv
    }

    private fun rowsFor(layout: Int, options: Bundle?): Int {
        val height = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0
        return if (layout == R.layout.widget_next) {
            if (height <= 0) 1 else ((height - 150) / 26).coerceIn(0, rowIds.size)
        } else {
            if (height <= 0) rowIds.size else ((height - 160) / 26).coerceIn(1, rowIds.size)
        }
    }

    private fun showRows(rv: RemoteViews, rest: List<Hackathon>, maxRows: Int, pal: Pal) {
        val date = DateTimeFormatter.ofPattern("d MMM", L.locale)
        val shown = rest.take(maxRows)
        rowIds.forEachIndexed { i, ids ->
            val h = shown.getOrNull(i)
            rv.setViewVisibility(ids[0], if (h == null) View.GONE else View.VISIBLE)
            if (h != null) {
                rv.setTextViewText(ids[1], h.start.format(date).replace(".", "").uppercase(L.locale))
                rv.setTextColor(ids[1], pal.fg3)
                rv.setTextViewText(ids[2], h.title)
                rv.setTextColor(ids[2], pal.fg)
                rv.setTextViewText(ids[3], h.place.substringBefore(',').take(12))
                rv.setTextColor(ids[3], pal.fg2)
            }
        }
        val more = rest.size - shown.size
        rv.setViewVisibility(R.id.w_div, if (shown.isEmpty() && more <= 0) View.GONE else View.VISIBLE)
        rv.setViewVisibility(R.id.w_more, if (more > 0) View.VISIBLE else View.GONE)
        if (more > 0) rv.setTextViewText(R.id.w_more, L.f("w_more", more).uppercase(L.locale))
    }
}
