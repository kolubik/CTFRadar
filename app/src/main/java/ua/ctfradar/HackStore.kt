package ua.ctfradar

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Cached hackathon list shared by the screen and the widgets. */
object HackStore {
    private fun file(ctx: Context) = File(ctx.filesDir, "hackathons.json")

    /** 0 if nothing was ever downloaded. */
    fun updatedAt(ctx: Context): Long = file(ctx).lastModified()

    fun load(ctx: Context): List<Hackathon> = try {
        val arr = JSONArray(file(ctx).readText())
        DouApi.upcoming(List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            Hackathon(
                o.getString("title"), LocalDate.parse(o.getString("start")), LocalDate.parse(o.getString("end")),
                o.getString("dateText"), o.getString("place"), o.getString("price"), o.getString("url")
            )
        }, LocalDate.now())
    } catch (ignored: Exception) {
        emptyList()
    }

    /** Downloads and stores. Throws on network or layout errors, keeping the old cache. */
    @Synchronized
    fun refresh(ctx: Context): List<Hackathon> {
        val list = DouApi.download()
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject()
                .put("title", it.title).put("start", it.start.toString()).put("end", it.end.toString())
                .put("dateText", it.dateText).put("place", it.place).put("price", it.price).put("url", it.url))
        }
        file(ctx).writeText(arr.toString())
        return list
    }

    /** "Today", "Tomorrow", "In 5 days" or "Running now". */
    fun whenText(h: Hackathon): String {
        val days = daysLeft(h)
        return when {
            h.start.isBefore(LocalDate.now()) -> L.t("live_now")
            days == 0L -> L.t("sec_today")
            days == 1L -> L.t("sec_tomorrow")
            else -> L.f("h_in_days", days)
        }
    }

    fun daysLeft(h: Hackathon): Long = ChronoUnit.DAYS.between(LocalDate.now(), h.start).coerceAtLeast(0)
}
