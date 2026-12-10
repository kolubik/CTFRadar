package ua.ctfradar

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** 2x1: countdown to the first saved (or upcoming) CTF in the queue. */
class SmallCtfWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) mgr.updateAppWidget(id, Widget.build(ctx, Widget.Kind.SMALL, mgr.getAppWidgetOptions(id)))
        Widget.scheduleNext(ctx)
    }
}

/** 4x2: first CTF in the queue, then as many next ones as fit. Class name kept so placed widgets survive updates. */
class NextCtfWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) mgr.updateAppWidget(id, Widget.build(ctx, Widget.Kind.MEDIUM, mgr.getAppWidgetOptions(id)))
        Widget.scheduleNext(ctx)
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, options: Bundle) {
        mgr.updateAppWidget(id, Widget.build(ctx, Widget.Kind.MEDIUM, options))
    }
}

/** 4x3: first CTF in the queue and up to four next ones. */
class ListCtfWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) mgr.updateAppWidget(id, Widget.build(ctx, Widget.Kind.LARGE, mgr.getAppWidgetOptions(id)))
        Widget.scheduleNext(ctx)
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, options: Bundle) {
        mgr.updateAppWidget(id, Widget.build(ctx, Widget.Kind.LARGE, options))
    }
}

/** Fires when the next event in the queue starts or ends, so widgets move on right away. */
class WidgetTickReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Widget.updateAll(ctx)
    }
}

object Widget {
    enum class Kind { SMALL, MEDIUM, LARGE }

    private const val MAX_ROWS = 4

    private val providers = listOf(
        SmallCtfWidget::class.java to Kind.SMALL,
        NextCtfWidget::class.java to Kind.MEDIUM,
        ListCtfWidget::class.java to Kind.LARGE,
    )

    fun updateAll(ctx: Context) {
        try {
            val mgr = AppWidgetManager.getInstance(ctx)
            for ((cls, kind) in providers) {
                for (id in mgr.getAppWidgetIds(ComponentName(ctx, cls))) {
                    mgr.updateAppWidget(id, build(ctx, kind, mgr.getAppWidgetOptions(id)))
                }
            }
            scheduleNext(ctx)
        } catch (ignored: Exception) {
        }
        HackWidgets.updateAll(ctx)
    }

    /**
     * The queue: saved events that have not finished yet, in order of start time
     * (an event that is already running comes first because it started earliest).
     * If nothing is saved, all upcoming events in the same order.
     */
    fun queue(ctx: Context, now: ZonedDateTime): Pair<Boolean, List<CtfEvent>> {
        val hidden = Store.hidden(ctx)
        val favs = Store.favs(ctx)
        val upcoming = Store.loadEvents(ctx)
            .filter { it.finish.isAfter(now) && !hidden.contains(it.id.toString()) }
            .sortedWith(compareBy<CtfEvent>({ it.start }, { it.finish }))
        val saved = upcoming.filter { favs.contains(it.id.toString()) }
        return if (saved.isNotEmpty()) Pair(true, saved) else Pair(false, upcoming)
    }

    /** Schedules a refresh at the moment the next queued event starts or ends. */
    fun scheduleNext(ctx: Context) {
        try {
            val now = ZonedDateTime.now()
            val (_, list) = queue(ctx, now)
            val next = list.take(MAX_ROWS + 1)
                .map { if (it.start.isAfter(now)) it.start else it.finish }
                .minOrNull() ?: return
            val am = ctx.getSystemService(AlarmManager::class.java) ?: return
            val pi = PendingIntent.getBroadcast(ctx, 9001, Intent(ctx, WidgetTickReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            am.setAndAllowWhileIdle(AlarmManager.RTC, next.toInstant().toEpochMilli() + 5_000L, pi)
        } catch (ignored: Exception) {
        }
    }

    private fun short(d: Duration): String {
        val totalMin = d.toMinutes().coerceAtLeast(0)
        val days = totalMin / 1440
        val hours = (totalMin % 1440) / 60
        val mins = totalMin % 60
        val ud = L.t("u_d"); val uh = L.t("u_h"); val um = L.t("u_m")
        return when {
            days > 0 -> "$days$ud $hours$uh"
            hours > 0 -> "$hours$uh ${String.format("%02d", mins)}$um"
            else -> "$mins$um"
        }.uppercase(L.locale)
    }

    fun pixelBitmap(ctx: Context, text: String, color: Int, sizePx: Float): Bitmap {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = ctx.resources.getFont(R.font.tiny5)
            textSize = sizePx
            this.color = color
        }
        val fm = paint.fontMetrics
        val w = paint.measureText(text).toInt().coerceAtLeast(1) + 2
        val h = (fm.descent - fm.ascent).toInt().coerceAtLeast(1) + 2
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawText(text, 0f, -fm.ascent, paint)
        return bmp
    }

    private fun layoutFor(kind: Kind) = when (kind) {
        Kind.SMALL -> R.layout.widget_small
        Kind.MEDIUM -> R.layout.widget_next
        Kind.LARGE -> R.layout.widget_list
    }

    /** How many queue rows fit, from the widget height the launcher reports (portrait = max height). */
    private fun rowsFor(kind: Kind, options: Bundle?): Int {
        val h = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0
        return when (kind) {
            Kind.SMALL -> 0
            Kind.MEDIUM -> if (h <= 0) 1 else ((h - 150) / 26).coerceIn(0, MAX_ROWS)
            Kind.LARGE -> if (h <= 0) MAX_ROWS else ((h - 160) / 26).coerceIn(1, MAX_ROWS)
        }
    }

    private val rowIds = listOf(
        intArrayOf(R.id.w_row1, R.id.w_row1_date, R.id.w_row1_title, R.id.w_row1_left),
        intArrayOf(R.id.w_row2, R.id.w_row2_date, R.id.w_row2_title, R.id.w_row2_left),
        intArrayOf(R.id.w_row3, R.id.w_row3_date, R.id.w_row3_title, R.id.w_row3_left),
        intArrayOf(R.id.w_row4, R.id.w_row4_date, R.id.w_row4_title, R.id.w_row4_left),
    )

    fun build(ctx: Context, kind: Kind, options: Bundle? = null): RemoteViews {
        L.lang = Store.lang(ctx)
        val pal = Pal(Store.isDark(ctx))
        val rv = RemoteViews(ctx.packageName, layoutFor(kind))
        rv.setInt(R.id.w_root, "setBackgroundColor", pal.bg)
        rv.setTextColor(R.id.w_label, pal.fg3)
        rv.setTextColor(R.id.w_title, pal.fg)
        if (kind != Kind.SMALL) {
            rv.setTextColor(R.id.w_meta, pal.fg2)
            rv.setTextColor(R.id.w_chrono, pal.fg2)
            rv.setTextColor(R.id.w_more, pal.fg3)
            rv.setInt(R.id.w_div, "setBackgroundColor", pal.line)
        }
        val sp = ctx.resources.displayMetrics.scaledDensity
        val pixelSize = (if (kind == Kind.SMALL) 24f else 30f) * sp

        val now = ZonedDateTime.now()
        val (isSaved, list) = queue(ctx, now)
        val e = list.firstOrNull()

        if (e == null) {
            rv.setTextViewText(R.id.w_label, "CTF RADAR")
            rv.setImageViewBitmap(R.id.w_count, pixelBitmap(ctx, "--", pal.fg, pixelSize))
            rv.setTextViewText(R.id.w_title, L.t("w_empty"))
            if (kind != Kind.SMALL) {
                rv.setTextViewText(R.id.w_meta, "ctftime.org")
                rv.setViewVisibility(R.id.w_chrono, View.GONE)
                showRows(rv, emptyList(), 0, now, pal, ctx)
            }
            val open = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            rv.setOnClickPendingIntent(R.id.w_root,
                PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            return rv
        }

        val live = !e.start.isAfter(now)
        val head = if (isSaved) L.t("tab_fav") else L.t("next_up")
        val tail = if (live) L.t("live_now") else L.t("to_start")
        val position = if (list.size > 1) " · 1/${list.size}" else ""
        val label = if (kind == Kind.SMALL) "$tail$position" else "$head$position · $tail"
        rv.setTextViewText(R.id.w_label, label.uppercase(L.locale))
        rv.setTextColor(R.id.w_label, if (live) pal.accent else pal.fg3)

        val target = if (live) e.finish else e.start
        val left = Duration.between(now, target)
        rv.setImageViewBitmap(R.id.w_count, pixelBitmap(ctx, short(left), pal.fg, pixelSize))
        rv.setTextViewText(R.id.w_title, e.title)

        if (kind != Kind.SMALL) {
            val fmt = DateTimeFormatter.ofPattern("d MMM HH:mm", L.locale)
            val place = if (e.onsite) L.t("onsite") else L.t("online")
            rv.setTextViewText(R.id.w_meta,
                (e.start.format(fmt).replace(".", "") + " · " + place +
                    (if (e.format.isNotBlank()) " · " + e.format else "")).uppercase(L.locale))
            val base = SystemClock.elapsedRealtime() + left.toMillis()
            rv.setViewVisibility(R.id.w_chrono, View.VISIBLE)
            rv.setChronometer(R.id.w_chrono, base, null, true)
            rv.setChronometerCountDown(R.id.w_chrono, true)
            showRows(rv, list.drop(1), rowsFor(kind, options), now, pal, ctx)
        }

        rv.setOnClickPendingIntent(R.id.w_root, Reminders.openIntent(ctx, e.id))
        return rv
    }

    private fun showRows(rv: RemoteViews, rest: List<CtfEvent>, maxRows: Int, now: ZonedDateTime, pal: Pal, ctx: Context) {
        val dayFmt = DateTimeFormatter.ofPattern("d MMM HH:mm", L.locale)
        val shown = rest.take(maxRows)
        rowIds.forEachIndexed { i, ids ->
            val ev = shown.getOrNull(i)
            if (ev == null) {
                rv.setViewVisibility(ids[0], View.GONE)
            } else {
                val evLive = !ev.start.isAfter(now)
                rv.setViewVisibility(ids[0], View.VISIBLE)
                rv.setTextViewText(ids[1], ev.start.format(dayFmt).replace(".", "").uppercase(L.locale))
                rv.setTextColor(ids[1], pal.fg3)
                rv.setTextViewText(ids[2], ev.title)
                rv.setTextColor(ids[2], pal.fg)
                rv.setTextViewText(ids[3], short(Duration.between(now, if (evLive) ev.finish else ev.start)))
                rv.setTextColor(ids[3], if (evLive) pal.accent else pal.fg2)
                rv.setOnClickPendingIntent(ids[0], Reminders.openIntent(ctx, ev.id))
            }
        }
        val more = rest.size - shown.size
        rv.setViewVisibility(R.id.w_div, if (shown.isEmpty() && more <= 0) View.GONE else View.VISIBLE)
        if (more > 0) {
            rv.setViewVisibility(R.id.w_more, View.VISIBLE)
            rv.setTextViewText(R.id.w_more, L.f("w_more", more).uppercase(L.locale))
        } else {
            rv.setViewVisibility(R.id.w_more, View.GONE)
        }
    }
}
