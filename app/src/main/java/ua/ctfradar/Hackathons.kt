package ua.ctfradar

import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

data class Hackathon(
    val title: String,
    val start: LocalDate,
    val end: LocalDate,
    val dateText: String,
    val place: String,
    val price: String,
    val url: String,
)

/** DOU calendar has no public API, so the listing page is parsed. */
object DouApi {
    private const val UA = "Mozilla/5.0 (Linux; Android) CTFRadar/3.3"
    private const val LIST = "https://dou.ua/calendar/tags/%D1%85%D0%B0%D0%BA%D0%B0%D1%82%D0%BE%D0%BD/"
    private const val MAX_PAGES = 5

    private val months = listOf("січня", "лютого", "березня", "квітня", "травня", "червня",
        "липня", "серпня", "вересня", "жовтня", "листопада", "грудня")

    private val block = Regex(
        """<a class="date" href="https://dou\.ua/calendar/(\d{4}-\d{2}-\d{2})/"|<article class="b-postcard[^"]*">(.*?)</article>""",
        RegexOption.DOT_MATCHES_ALL
    )
    private val link = Regex("""<h2 class="title">\s*<a href="(https://dou\.ua/calendar/\d+/)">(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
    private val whenWhere = Regex("""<div class="when-and-where">(.*?)</div>""", RegexOption.DOT_MATCHES_ALL)
    private val dateSpan = Regex("""<span class="date">(.*?)</span>""", RegexOption.DOT_MATCHES_ALL)
    private val priceSpan = Regex("""<span style[^>]*>(.*?)</span>""", RegexOption.DOT_MATCHES_ALL)
    private val dayMonth = Regex("""(\d{1,2})\s+(${months.joinToString("|")})(?:\s+(\d{4}))?""")

    fun download(today: LocalDate = LocalDate.now()): List<Hackathon> {
        val out = LinkedHashMap<String, Hackathon>()
        for (page in 1..MAX_PAGES) {
            val html = fetch(if (page == 1) LIST else "${LIST}page-$page/") ?: break
            val found = parse(html, today)
            if (found.isEmpty()) {
                // Cards on the page that we cannot read mean the site layout changed.
                if (page == 1 && (html.contains("b-postcard") || !html.contains("page-events")))
                    throw RuntimeException("DOU: unknown page layout")
                break
            }
            val before = out.size
            found.forEach { out[it.url] = it }
            if (out.size == before || !html.contains("page-${page + 1}/")) break
        }
        return upcoming(out.values.toList(), today)
    }

    fun upcoming(list: List<Hackathon>, today: LocalDate): List<Hackathon> =
        list.filter { !it.end.isBefore(today) }.sortedBy { it.start }

    /** Null for a missing page beyond the first one. */
    private fun fetch(url: String): String? {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.setRequestProperty("User-Agent", UA)
        conn.setRequestProperty("Accept", "text/html")
        conn.connectTimeout = 15000
        conn.readTimeout = 25000
        try {
            val code = conn.responseCode
            if (code == 404 && url != LIST) return null
            if (code != 200) throw RuntimeException("DOU HTTP $code")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    fun parse(html: String, today: LocalDate): List<Hackathon> {
        val out = ArrayList<Hackathon>()
        var headerDate: LocalDate? = null
        for (m in block.findAll(html)) {
            if (m.groupValues[1].isNotEmpty()) {
                headerDate = runCatching { LocalDate.parse(m.groupValues[1]) }.getOrNull()
                continue
            }
            val card = m.groupValues[2]
            val a = link.find(card) ?: continue
            val title = clean(a.groupValues[2])
            val info = whenWhere.find(card)?.groupValues?.get(1) ?: ""
            val dateText = clean(dateSpan.find(info)?.groupValues?.get(1) ?: "")
            val price = clean(priceSpan.find(info)?.groupValues?.get(1) ?: "")
            val place = clean(info.replace(dateSpan, " ").replace(priceSpan, " "))
            val dates = dayMonth.findAll(dateText).mapNotNull { toDate(it, today) }.toList()
            val start = headerDate ?: dates.firstOrNull() ?: continue
            val end = dates.lastOrNull()?.takeIf { it.isAfter(start) } ?: start
            if (title.isBlank()) continue
            out.add(Hackathon(title, start, end, dateText, place, price, a.groupValues[1]))
        }
        return out
    }

    private fun toDate(m: MatchResult, today: LocalDate): LocalDate? = runCatching {
        val month = months.indexOf(m.groupValues[2]) + 1
        val day = m.groupValues[1].toInt()
        val year = m.groupValues[3].toIntOrNull()
        if (year != null) LocalDate.of(year, month, day)
        else LocalDate.of(today.year, month, day).let { if (it.isBefore(today.minusMonths(6))) it.plusYears(1) else it }
    }.getOrNull()

    private fun clean(s: String): String = s
        .replace(Regex("<[^>]*>"), " ")
        .replace("&nbsp;", " ").replace("&quot;", "\"").replace("&#39;", "'").replace("&#x27;", "'")
        .replace("&laquo;", "«").replace("&raquo;", "»").replace("&mdash;", "—").replace("&ndash;", "–")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
        .replace(Regex("[\\s\\u00A0]+"), " ")
        .trim()
}
