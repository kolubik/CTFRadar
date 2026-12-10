package ua.ctfradar

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

data class CtfEvent(
    val id: Int,
    val title: String,
    val start: ZonedDateTime,
    val finish: ZonedDateTime,
    val onsite: Boolean,
    val location: String,
    val format: String,
    val weight: Double,
    val participants: Int,
    val url: String,
    val ctftimeUrl: String,
    val description: String,
    val organizers: String,
    val restrictions: String,
)

object CtfApi {
    private const val UA = "Mozilla/5.0 (Linux; Android) CTFRadar/3.0"

    /** Events from two weeks ago (still running ones) to about four months ahead. */
    fun download(): String {
        val now = Instant.now().epochSecond
        return download(now - 14 * 86400L, now + 120 * 86400L)
    }

    /** Events that finished during the last two months, for the archive. */
    fun downloadPast(): String {
        val now = Instant.now().epochSecond
        return download(now - 75 * 86400L, now)
    }

    private fun download(from: Long, to: Long): String {
        val url = "https://ctftime.org/api/v1/events/?limit=300&start=$from&finish=$to"
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.setRequestProperty("User-Agent", UA)
        conn.setRequestProperty("Accept", "application/json")
        conn.connectTimeout = 15000
        conn.readTimeout = 25000
        try {
            val code = conn.responseCode
            if (code != 200) throw RuntimeException("CTFtime HTTP $code")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun JSONObject.str(key: String): String =
        if (!has(key) || isNull(key)) "" else optString(key, "").trim()

    fun parse(json: String): List<CtfEvent> {
        val arr = JSONArray(json)
        val zone = ZoneId.systemDefault()
        val out = ArrayList<CtfEvent>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            try {
                val orgNames = ArrayList<String>()
                val orgs = o.optJSONArray("organizers")
                if (orgs != null) {
                    for (j in 0 until orgs.length()) {
                        val n = orgs.optJSONObject(j)?.str("name") ?: ""
                        if (n.isNotBlank()) orgNames.add(n)
                    }
                }
                val id = o.optInt("id")
                out.add(
                    CtfEvent(
                        id = id,
                        title = o.str("title"),
                        start = OffsetDateTime.parse(o.getString("start")).atZoneSameInstant(zone),
                        finish = OffsetDateTime.parse(o.getString("finish")).atZoneSameInstant(zone),
                        onsite = o.optBoolean("onsite", false),
                        location = o.str("location"),
                        format = o.str("format"),
                        weight = o.optDouble("weight", 0.0).let { if (it.isNaN()) 0.0 else it },
                        participants = o.optInt("participants", 0),
                        url = o.str("url"),
                        ctftimeUrl = o.str("ctftime_url").ifBlank { "https://ctftime.org/event/$id" },
                        description = o.str("description").replace("\r", ""),
                        organizers = orgNames.joinToString(", "),
                        restrictions = o.str("restrictions"),
                    )
                )
            } catch (ignored: Exception) {
            }
        }
        return out.sortedBy { it.start }
    }
}

/** Platforms without a public API: opened in the browser from Settings. */
data class Platform(val name: String, val url: String)

val PLATFORMS = listOf(
    Platform("CTFtime", "https://ctftime.org/event/list/upcoming"),
    Platform("Hack The Box CTF", "https://ctf.hackthebox.com"),
    Platform("Root-Me", "https://www.root-me.org/en/Capture-The-Flag/Calendar/"),
    Platform("picoCTF", "https://picoctf.org"),
    Platform("AlpacaHack", "https://alpacahack.com"),
    Platform("Dreamhack", "https://dreamhack.io/ctf"),
)

/** Author credit shown in the app. */
object Author {
    const val NAME = "meowcryp"
    const val GITHUB = "kolubik"
    const val URL = "https://github.com/kolubik"
}
