package ua.ctfradar

import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.text.Editable
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.TextWatcher
import android.text.method.LinkMovementMethod
import android.text.style.ForegroundColorSpan
import android.text.util.Linkify
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class Mode(val key: String) {
    ALL("tab_all"), LIVE("tab_live"), ONLINE("tab_online"), ONSITE("tab_onsite"), UA("tab_ua"), FAV("tab_fav"), PAST("tab_past")
}

sealed class Row {
    class Header(val title: String, val count: Int) : Row()
    class Item(val e: CtfEvent) : Row()
    class Empty(val icon: Int, val title: String, val sub: String, val retry: Boolean) : Row()
}

/** Theme colors. */
class Pal(val dark: Boolean) {
    val bg = if (dark) 0xFF0E0E14.toInt() else 0xFFF5F4F0.toInt()
    val fg = if (dark) 0xFFEAE8F0.toInt() else 0xFF1A1A24.toInt()
    val fg2 = if (dark) 0xFFA09DB0.toInt() else 0xFF5A5870.toInt()
    val fg3 = if (dark) 0xFF65637A.toInt() else 0xFF8A889A.toInt()
    val line = if (dark) 0xFF1E1E28.toInt() else 0xFFD8D6CE.toInt()
    val ripple = if (dark) 0x1AFFFFFF else 0x14000000
    val scrim = if (dark) 0xCC0E0E14.toInt() else 0x66000000
    val live = 0xFFE85D75.toInt()
    val surface = if (dark) 0xFF16161E.toInt() else 0xFFEDECE6.toInt()
    val accent = 0xFFE85D75.toInt()
    val accentSoft = if (dark) 0x1FE85D75 else 0x18E85D75
}

/** 1dp dashed separator, horizontal or vertical. */
class DashedLine(ctx: Context, private val vertical: Boolean, color: Int) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = d
        pathEffect = DashPathEffect(floatArrayOf(3 * d, 3 * d), 0f)
    }

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    override fun onDraw(canvas: Canvas) {
        if (vertical) {
            val x = width / 2f
            canvas.drawLine(x, 0f, x, height.toFloat(), paint)
        } else {
            val y = height / 2f
            canvas.drawLine(0f, y, width.toFloat(), y, paint)
        }
    }
}

class MainActivity : Activity() {

    private lateinit var p: Pal
    private lateinit var tfPixel: Typeface
    private lateinit var tfMono: Typeface
    private lateinit var tfMonoMed: Typeface
    private val tfSans: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    private val tfSansMed: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    // Data
    private var all: List<CtfEvent> = emptyList()
    private var past: List<CtfEvent> = emptyList()
    private var rows: List<Row> = emptyList()
    @Volatile private var loading = false
    @Volatile private var loadingPast = false
    private var pastFailed = false
    private var lastError: String? = null
    private var pendingOpenId = -1

    // View state
    private var mode = Mode.ALL
    private var query = ""
    private var selectedDay: LocalDate? = null
    private var fFormat = 0
    private var fWeight = 0
    private var fLength = 0
    private var fAccess = 0
    private var fSort = 0
    private val weightSteps = listOf(0, 10, 25, 50)

    // Views
    private lateinit var statusView: TextView
    private lateinit var refreshIcon: ImageView
    private lateinit var listView: ListView
    private lateinit var searchInput: EditText
    private lateinit var filterBadge: TextView
    private lateinit var pullBox: FrameLayout
    private lateinit var pullText: TextView
    private lateinit var heroBox: LinearLayout
    private lateinit var heroLabel: TextView
    private lateinit var heroDot: View
    private lateinit var heroTitle: TextView
    private lateinit var heroMeta: TextView
    private lateinit var heroCountdown: Countdown
    private lateinit var dayStripBox: View
    private var heroEvent: CtfEvent? = null
    private val statNums = ArrayList<TextView>()
    private val tabs = LinkedHashMap<Mode, Pair<TextView, View>>()
    private val dayCells = ArrayList<DayCell>()
    private val adapter = EventAdapter()

    private var detailsCountdown: Countdown? = null
    private var detailsEvent: CtfEvent? = null
    private var openDialog: Dialog? = null

    // Pull to refresh
    private var pullStartY = -1f
    private var pulling = false

    private val handler = Handler(Looper.getMainLooper())
    private var ticks = 0
    private val ticker = object : Runnable {
        override fun run() {
            tick()
            handler.postDelayed(this, 1000)
        }
    }

    private val prefs by lazy { Store.prefs(this) }

    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    // ------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
    private fun dpf(v: Float): Float = v * resources.displayMetrics.density

    private val maxContentDp = 640
    private val contentDp: Int get() = minOf(resources.configuration.screenWidthDp, maxContentDp)
    private val k: Float get() = (contentDp / 392f).coerceIn(0.85f, 1.2f)
    private fun big(sp: Float): Float = sp * k

    private fun constrain(page: View): View = FrameLayout(this).apply {
        setBackgroundColor(p.bg)
        fitsSystemWindows = true
        addView(page, FrameLayout.LayoutParams(
            if (resources.configuration.screenWidthDp > maxContentDp) dp(maxContentDp) else MATCH,
            MATCH, Gravity.CENTER_HORIZONTAL
        ))
    }

    private fun box(fill: Int, stroke: Int? = null, radiusDp: Int = 0): GradientDrawable = GradientDrawable().apply {
        setColor(fill)
        if (stroke != null) setStroke(dp(1), stroke)
        if (radiusDp > 0) cornerRadius = dpf(radiusDp.toFloat())
    }

    private fun pressable(content: Drawable?): RippleDrawable =
        RippleDrawable(ColorStateList.valueOf(p.ripple), content, ColorDrawable(Color.WHITE))

    private fun text(sizeSp: Float, color: Int, tf: Typeface): TextView = TextView(this).apply {
        textSize = sizeSp
        setTextColor(color)
        typeface = tf
        includeFontPadding = false
    }

    private fun mono(sizeSp: Float, color: Int, medium: Boolean = false): TextView =
        text(sizeSp, color, if (medium) tfMonoMed else tfMono).apply {
            isAllCaps = true
            letterSpacing = 0.04f
        }

    private fun icon(res: Int, color: Int): ImageView = ImageView(this).apply {
        setImageResource(res)
        imageTintList = ColorStateList.valueOf(color)
        scaleType = ImageView.ScaleType.FIT_CENTER
    }

    private fun hLine(): DashedLine = DashedLine(this, false, p.line)
    private fun vLine(): DashedLine = DashedLine(this, true, p.line)
    private fun llp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)
    private fun square(fill: Int): View = View(this).apply { background = box(fill) }

    private fun haptic(v: View, long: Boolean = false) {
        v.performHapticFeedback(if (long) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.VIRTUAL_KEY)
    }

    private fun toast(key: String) = Toast.makeText(this, L.t(key), Toast.LENGTH_SHORT).show()

    private fun hideKeyboard() {
        if (!::searchInput.isInitialized) return
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(searchInput.windowToken, 0)
        searchInput.clearFocus()
    }

    private fun iconButton(res: Int, sizeDp: Int = 22, onClick: (View) -> Unit): FrameLayout = FrameLayout(this).apply {
        background = pressable(null)
        isClickable = true
        setOnClickListener { onClick(it) }
        addView(icon(res, p.fg), FrameLayout.LayoutParams(dp(sizeDp), dp(sizeDp), Gravity.CENTER))
    }

    /** Outline or filled button with a label and an arrow. */
    private fun outlineButton(label: String, filled: Boolean, iconRes: Int = R.drawable.ic_arrow, onClick: () -> Unit): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(14), 0)
            background = pressable(if (filled) box(p.accent, radiusDp = 10) else box(p.bg, p.line, radiusDp = 10))
            isClickable = true
            setOnClickListener { onClick() }
            val c = if (filled) 0xFFFFFFFF.toInt() else p.fg
            addView(mono(12.5f, c, true).apply {
                text = label
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }, llp(0, WRAP, 1f))
            addView(icon(iconRes, c), llp(dp(16), dp(16)).apply { leftMargin = dp(12) })
        }

    /** Pixel countdown: days, hours, minutes, seconds with labels. */
    inner class Countdown(sizeSp: Float) {
        val view = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
        private val nums = ArrayList<TextView>()

        init {
            listOf("c_days", "c_hours", "c_min", "c_sec").forEachIndexed { i, key ->
                if (i > 0) view.addView(text(sizeSp, p.fg3, tfPixel).apply { text = ":" },
                    llp(WRAP, WRAP).apply { leftMargin = dp(3); rightMargin = dp(3) })
                val cell = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                }
                val n = text(sizeSp, p.fg, tfPixel).apply {
                    text = "00"
                    gravity = Gravity.CENTER
                }
                nums.add(n)
                cell.addView(n, llp(WRAP, WRAP))
                cell.addView(mono(9.5f, p.fg3).apply {
                    text = L.t(key)
                    gravity = Gravity.CENTER
                    setPadding(0, dp(6), 0, 0)
                }, llp(WRAP, WRAP))
                view.addView(cell)
            }
        }

        fun set(d: Duration) {
            var s = d.seconds.coerceAtLeast(0)
            val days = s / 86400; s %= 86400
            val h = s / 3600; s %= 3600
            val m = s / 60; s %= 60
            val values = listOf(days, h, m, s)
            for (i in 0 until 4) nums[i].text = String.format(Locale.US, "%02d", values[i])
        }
    }

    inner class DayCell(val date: LocalDate, val root: LinearLayout, val wd: TextView, val num: TextView, val dots: List<View>)

    // ------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        L.lang = Store.lang(this)
        p = Pal(Store.isDark(this))
        tfPixel = resources.getFont(R.font.tiny5)
        tfMono = resources.getFont(R.font.jbmono)
        tfMonoMed = resources.getFont(R.font.jbmono_medium)
        fFormat = prefs.getInt("f_format", 0)
        fWeight = prefs.getInt("f_weight", 0)
        fLength = prefs.getInt("f_length", 0)
        fAccess = prefs.getInt("f_access", 0)
        fSort = prefs.getInt("f_sort", 0)

        Reminders.ensureChannel(this)
        applyWindowColors(window)
        setContentView(buildUi())
        pendingOpenId = intent?.getIntExtra("event_id", -1) ?: -1

        loadCache()
        val f = Store.cacheFile(this)
        val age = System.currentTimeMillis() - (if (f.exists()) f.lastModified() else 0L)
        if (all.isEmpty() || age > 30 * 60 * 1000L) refresh()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val id = intent.getIntExtra("event_id", -1)
        if (id > 0) {
            pendingOpenId = id
            openPending()
        }
    }

    override fun onResume() {
        super.onResume()
        render()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(ticker)
    }

    override fun onDestroy() {
        openDialog?.dismiss()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun applyWindowColors(w: Window) {
        w.statusBarColor = p.bg
        w.navigationBarColor = p.bg
        w.setBackgroundDrawable(ColorDrawable(p.bg))
        var flags = w.decorView.systemUiVisibility
        flags = if (!p.dark) flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        else flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv() and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
        w.decorView.systemUiVisibility = flags
    }

    private fun tick() {
        val now = ZonedDateTime.now()
        heroEvent?.let { e -> heroCountdown.set(left(e, now)) }
        detailsEvent?.let { e -> detailsCountdown?.set(left(e, now)) }
        ticks++
        if (ticks % 60 == 0) render()
    }

    private fun left(e: CtfEvent, now: ZonedDateTime): Duration =
        if (isLive(e, now)) Duration.between(now, e.finish) else Duration.between(now, e.start)

    private fun openPending() {
        if (pendingOpenId <= 0) return
        val e = all.firstOrNull { it.id == pendingOpenId } ?: past.firstOrNull { it.id == pendingOpenId } ?: return
        pendingOpenId = -1
        openDialog?.dismiss()
        showDetails(e)
    }

    // ------------------------------------------------------------
    // Main layout
    // ------------------------------------------------------------

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.bg)
        }

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(14), dp(8), dp(14))
        }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brand.addView(text(big(28f), p.fg, tfPixel).apply { text = "CTF RADAR" })
        statusView = mono(10.5f, p.fg3).apply { setPadding(0, dp(6), 0, 0) }
        brand.addView(statusView)
        bar.addView(brand, llp(0, WRAP, 1f))
        val refreshBtn = iconButton(R.drawable.ic_refresh) { refresh() }
        refreshIcon = refreshBtn.getChildAt(0) as ImageView
        bar.addView(refreshBtn, llp(dp(44), dp(44)))
        bar.addView(iconButton(R.drawable.ic_trophy) {
            startActivity(Intent(this, HackathonActivity::class.java))
        }.apply { contentDescription = L.t("h_title") }, llp(dp(44), dp(44)))
        bar.addView(iconButton(R.drawable.ic_menu, 24) { showSettings() }, llp(dp(44), dp(44)))
        root.addView(bar)
        root.addView(hLine(), llp(MATCH, dp(1)))

        listView = ListView(this).apply {
            divider = null
            dividerHeight = 0
            selector = ColorDrawable(Color.TRANSPARENT)
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
            setPadding(0, 0, 0, dp(32))
            addHeaderView(buildListHeader(), null, false)
            addFooterView(buildFooter(), null, false)
            adapter = this@MainActivity.adapter
            setOnScrollListener(object : AbsListView.OnScrollListener {
                override fun onScrollStateChanged(view: AbsListView?, state: Int) {
                    if (state == AbsListView.OnScrollListener.SCROLL_STATE_TOUCH_SCROLL) hideKeyboard()
                }
                override fun onScroll(view: AbsListView?, first: Int, visible: Int, total: Int) {}
            })
            setOnTouchListener { _, ev -> onListTouch(ev); false }
        }
        root.addView(listView, llp(MATCH, 0, 1f))
        return constrain(root)
    }

    private fun buildListHeader(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = AbsListView.LayoutParams(MATCH, WRAP)
        }

        // Pull-to-refresh indicator (height grows while pulling)
        pullBox = FrameLayout(this)
        pullText = mono(10.5f, p.fg3).apply { gravity = Gravity.CENTER }
        pullBox.addView(pullText, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER))
        col.addView(pullBox, llp(MATCH, 0))

        // Hero
        heroBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(26), dp(20), dp(26))
        }
        val labelRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        heroDot = square(p.accent)
        labelRow.addView(heroDot, llp(dp(7), dp(7)).apply { rightMargin = dp(8) })
        heroLabel = mono(11f, p.fg3, true)
        labelRow.addView(heroLabel)
        heroBox.addView(labelRow)
        heroTitle = text(big(24f), p.fg, tfSansMed).apply {
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            setLineSpacing(dpf(2f), 1f)
        }
        heroBox.addView(heroTitle, llp(MATCH, WRAP).apply { topMargin = dp(14) })
        heroBox.addView(View(this).apply { setBackgroundColor(p.accent) }, llp(dp(28), dp(2)).apply { topMargin = dp(12) })
        heroMeta = mono(11f, p.fg2).apply { setLineSpacing(dpf(4f), 1f) }
        heroBox.addView(heroMeta, llp(MATCH, WRAP).apply { topMargin = dp(14) })
        heroCountdown = Countdown(big(34f))
        heroBox.addView(heroCountdown.view, llp(WRAP, WRAP).apply { topMargin = dp(20) })
        val heroActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        heroActions.addView(outlineButton(L.t("more"), false) { heroEvent?.let { showDetails(it) } },
            llp(0, dp(46), 1f).apply { rightMargin = dp(10) })
        heroActions.addView(FrameLayout(this).apply {
            background = pressable(box(p.surface, p.line, radiusDp = 10))
            isClickable = true
            setOnClickListener { heroEvent?.let { shareEvent(it) } }
            addView(icon(R.drawable.ic_share, p.fg), FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
        }, llp(dp(46), dp(46)))
        heroBox.addView(heroActions, llp(MATCH, WRAP).apply { topMargin = dp(22) })
        col.addView(heroBox)
        col.addView(hLine(), llp(MATCH, dp(1)))

        // Stats
        val stats = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(20), 0, dp(20))
        }
        listOf("stat_live", "stat_week", "stat_total").forEachIndexed { i, key ->
            if (i > 0) stats.addView(vLine(), llp(dp(1), MATCH))
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
            }
            val n = text(big(32f), p.fg, tfPixel).apply {
                text = "0"
                gravity = Gravity.CENTER
            }
            statNums.add(n)
            cell.addView(n, llp(WRAP, WRAP))
            cell.addView(mono(10f, p.fg3).apply {
                text = L.t(key)
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(8), dp(4), 0)
            }, llp(WRAP, WRAP))
            stats.addView(cell, llp(0, WRAP, 1f))
        }
        col.addView(stats)
        col.addView(hLine(), llp(MATCH, dp(1)))

        // Day strip: next 14 days
        val strip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        val today = LocalDate.now()
        val wdFmt = DateTimeFormatter.ofPattern("EE", L.locale)
        for (i in 0 until 14) {
            val date = today.plusDays(i.toLong())
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(0, dp(8), 0, dp(8))
                isClickable = true
            }
            val wd = mono(9.5f, p.fg3).apply {
                text = date.format(wdFmt).replace(".", "")
                gravity = Gravity.CENTER
            }
            val num = text(big(20f), p.fg, tfPixel).apply {
                text = date.dayOfMonth.toString()
                gravity = Gravity.CENTER
            }
            val dotsRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            val dots = ArrayList<View>()
            for (j in 0 until 3) {
                val d = square(p.fg)
                dots.add(d)
                dotsRow.addView(d, llp(dp(4), dp(4)).apply { leftMargin = dp(1); rightMargin = dp(1) })
            }
            cell.addView(wd, llp(WRAP, WRAP))
            cell.addView(num, llp(WRAP, WRAP).apply { topMargin = dp(6) })
            cell.addView(dotsRow, llp(WRAP, dp(4)).apply { topMargin = dp(7) })
            cell.setOnClickListener {
                haptic(it)
                selectedDay = if (selectedDay == date) null else date
                if (mode == Mode.PAST) mode = Mode.ALL
                render()
            }
            dayCells.add(DayCell(date, cell, wd, num, dots))
            strip.addView(cell, llp(dp(46), WRAP).apply { rightMargin = dp(4) })
        }
        val stripScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(strip)
        }
        val stripWrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        stripWrap.addView(stripScroll)
        stripWrap.addView(hLine(), llp(MATCH, dp(1)))
        dayStripBox = stripWrap
        col.addView(stripWrap)

        // Search + filters button
        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val search = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = box(p.surface, p.line, radiusDp = 12)
            setPadding(dp(14), 0, dp(8), 0)
        }
        search.addView(icon(R.drawable.ic_search, p.fg3), llp(dp(18), dp(18)))
        searchInput = EditText(this).apply {
            hint = L.t("search_hint")
            setHintTextColor(p.fg3)
            setTextColor(p.fg)
            typeface = tfMono
            textSize = 13.5f
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            background = null
            setPadding(dp(12), 0, dp(4), 0)
            setOnEditorActionListener { _, _, _ -> hideKeyboard(); true }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    query = s?.toString()?.trim() ?: ""
                    render()
                }
            })
        }
        search.addView(searchInput, llp(0, MATCH, 1f))
        searchRow.addView(search, llp(0, dp(48), 1f))
        val filterBtn = FrameLayout(this).apply {
            background = pressable(box(p.surface, p.line, radiusDp = 12))
            isClickable = true
            setOnClickListener { showFilters() }
        }
        filterBtn.addView(icon(R.drawable.ic_filter, p.fg), FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
        filterBadge = text(10f, 0xFFFFFFFF.toInt(), tfMonoMed).apply {
            gravity = Gravity.CENTER
            background = box(p.accent, radiusDp = 8)
        }
        filterBtn.addView(filterBadge, FrameLayout.LayoutParams(dp(16), dp(16), Gravity.TOP or Gravity.END).apply {
            topMargin = dp(4); rightMargin = dp(4)
        })
        searchRow.addView(filterBtn, llp(dp(48), dp(48)).apply { leftMargin = dp(8) })
        col.addView(searchRow, llp(MATCH, WRAP).apply {
            leftMargin = dp(20); rightMargin = dp(20); topMargin = dp(20)
        })

        // Tabs
        val tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(20), 0, dp(12), 0)
        }
        for (m in Mode.values()) {
            val t = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                isClickable = true
                setOnClickListener {
                    if (mode != m) {
                        mode = m
                        if (m == Mode.PAST) {
                            selectedDay = null
                            if (past.isEmpty()) loadPast()
                        }
                        render()
                    }
                }
            }
            val label = mono(12f, p.fg3, true).apply {
                isAllCaps = false
                setPadding(0, dp(14), 0, dp(10))
            }
            val underline = View(this).apply { setBackgroundColor(p.accent) }
            t.addView(label)
            t.addView(underline, llp(MATCH, dp(2)))
            tabs[m] = Pair(label, underline)
            tabRow.addView(t, llp(WRAP, WRAP).apply { rightMargin = dp(22) })
        }
        col.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(tabRow)
        }, llp(MATCH, WRAP).apply { topMargin = dp(10) })
        col.addView(hLine(), llp(MATCH, dp(1)))
        return col
    }

    /** Author signature at the very end of the list. */
    private fun buildFooter(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = AbsListView.LayoutParams(MATCH, WRAP)
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(36), 0, dp(12))
        }
        col.addView(mono(10f, p.fg3).apply {
            text = "// " + L.t("made_by")
            gravity = Gravity.CENTER
        })
        col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(12), dp(24), dp(12))
            background = pressable(null)
            isClickable = true
            setOnClickListener { openUrl(Author.URL) }
            addView(text(big(26f), p.fg, tfPixel).apply {
                text = Author.NAME.uppercase(Locale.US)
                gravity = Gravity.CENTER
            })
            addView(mono(10f, p.fg2).apply {
                isAllCaps = false
                text = "github.com/${Author.GITHUB}"
                paintFlags = paintFlags or Paint.UNDERLINE_TEXT_FLAG
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, 0)
            })
        }, llp(WRAP, WRAP).apply { topMargin = dp(4) })
        val ver = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        } catch (ignored: Exception) {
            ""
        }
        col.addView(mono(9.5f, p.fg3).apply {
            text = "CTF RADAR v$ver · DATA: CTFTIME.ORG"
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        })
        return col
    }

    // ------------------------------------------------------------
    // Pull to refresh
    // ------------------------------------------------------------

    private fun atTop(): Boolean =
        listView.firstVisiblePosition == 0 && (listView.getChildAt(0)?.top ?: 0) >= 0

    private fun setPull(h: Int) {
        val lp = pullBox.layoutParams
        lp.height = h.coerceIn(0, dp(110))
        pullBox.layoutParams = lp
        pullText.text = if (lp.height >= dp(64)) L.t("release") else L.t("pull")
        pullText.setTextColor(if (lp.height >= dp(64)) p.fg else p.fg3)
    }

    private fun onListTouch(ev: MotionEvent) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pullStartY = if (atTop()) ev.rawY else -1f
                pulling = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (pullStartY < 0 && atTop()) pullStartY = ev.rawY
                if (pullStartY >= 0) {
                    val dy = ev.rawY - pullStartY
                    if (dy > 0 && atTop()) {
                        if (!pulling) hideKeyboard()
                        pulling = true
                        setPull((dy * 0.45f).toInt())
                    } else if (pulling) {
                        setPull(0)
                        pulling = false
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (pulling) {
                    val h = pullBox.layoutParams.height
                    if (h >= dp(64)) {
                        haptic(listView)
                        if (mode == Mode.PAST) loadPast() else refresh()
                    }
                    val anim = ValueAnimator.ofInt(h, 0)
                    anim.setDuration(220)
                    anim.addUpdateListener { setPull(it.animatedValue as Int) }
                    anim.start()
                }
                pulling = false
                pullStartY = -1f
            }
        }
    }

    // ------------------------------------------------------------
    // Data
    // ------------------------------------------------------------

    private fun loadCache() {
        val f = Store.cacheFile(this)
        if (f.exists()) {
            all = Store.loadEvents(this)
            statusView.text = L.f("updated", stamp(f.lastModified()))
        } else {
            statusView.text = L.t("updating")
        }
        val pf = Store.pastFile(this)
        if (pf.exists()) {
            past = try {
                CtfApi.parse(pf.readText()).sortedByDescending { it.finish }
            } catch (ignored: Exception) {
                emptyList()
            }
        }
        render()
        openPending()
    }

    private fun refresh() {
        if (loading) return
        loading = true
        lastError = null
        refreshIcon.animate().rotationBy(360f).setDuration(700).start()
        statusView.text = L.t("updating")
        render()
        Thread {
            try {
                val json = CtfApi.download()
                val parsed = CtfApi.parse(json)
                Store.cacheFile(this).writeText(json)
                Reminders.reschedule(this)
                Widget.updateAll(this)
                runOnUiThread {
                    all = parsed
                    loading = false
                    statusView.text = L.f("updated", stamp(System.currentTimeMillis()))
                    render()
                    openPending()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    loading = false
                    lastError = e.message ?: e.javaClass.simpleName
                    val f = Store.cacheFile(this)
                    statusView.text = if (all.isNotEmpty()) L.f("offline", stamp(f.lastModified())) else L.t("no_conn")
                    if (all.isNotEmpty()) toast("refresh_failed")
                    render()
                }
            }
        }.start()
    }

    private fun loadPast() {
        if (loadingPast) return
        loadingPast = true
        pastFailed = false
        render()
        Thread {
            try {
                val json = CtfApi.downloadPast()
                val now = ZonedDateTime.now()
                val parsed = CtfApi.parse(json).filter { !it.finish.isAfter(now) }.sortedByDescending { it.finish }
                Store.pastFile(this).writeText(json)
                runOnUiThread {
                    past = parsed
                    loadingPast = false
                    render()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    loadingPast = false
                    pastFailed = true
                    render()
                }
            }
        }.start()
    }

    private fun stamp(ms: Long): String =
        Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("d MMM HH:mm", L.locale)).replace(".", "")

    private fun isFav(id: Int) = Store.favs(this).contains(id.toString())

    private fun toggleFav(e: CtfEvent, anchor: View?) {
        val on = Store.toggle(this, "fav", e.id)
        anchor?.let { haptic(it) }
        toast(if (on) "fav_added" else "fav_removed")
        if (on && Reminders.enabled(this) && !Reminders.canNotify(this) && Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 7)
        }
        Thread {
            Reminders.reschedule(this)
            Widget.updateAll(this)
        }.start()
        render()
    }

    private fun hideEvent(e: CtfEvent) {
        Store.toggle(this, "hidden", e.id)
        toast("hidden_toast")
        Widget.updateAll(this)
        render()
    }

    // ------------------------------------------------------------
    // Filtering
    // ------------------------------------------------------------

    private fun activeFilters(): Int =
        listOf(fFormat, fWeight, fLength, fAccess, fSort).count { it != 0 }

    private fun passesFilters(e: CtfEvent): Boolean {
        val f = e.format.lowercase(Locale.US)
        val okFormat = when (fFormat) {
            1 -> f.contains("jeopardy")
            2 -> f.contains("attack")
            3 -> f.contains("quest")
            else -> true
        }
        val okWeight = e.weight >= weightSteps[fWeight.coerceIn(0, 3)]
        val h = Duration.between(e.start, e.finish).toHours()
        val okLength = when (fLength) {
            1 -> h <= 24
            2 -> h > 24 && h <= 48
            3 -> h > 48
            else -> true
        }
        val r = e.restrictions.lowercase(Locale.US)
        val okAccess = when (fAccess) {
            1 -> r == "open" || r.isEmpty()
            2 -> r == "academic" || r == "high school"
            else -> true
        }
        return okFormat && okWeight && okLength && okAccess
    }

    private fun sorted(list: List<CtfEvent>): List<CtfEvent> = when (fSort) {
        1 -> list.sortedByDescending { it.weight }
        2 -> list.sortedByDescending { it.participants }
        else -> list
    }

    private fun activeOn(e: CtfEvent, day: LocalDate): Boolean =
        !e.start.toLocalDate().isAfter(day) && !e.finish.toLocalDate().isBefore(day)

    private val uaKeywords = listOf("ukraine", "україна", "kyiv", "київ", "lviv", "львів",
        "odesa", "одеса", "kharkiv", "харків", "dnipro", "дніпро")

    private fun isUkraine(e: CtfEvent): Boolean {
        val loc = e.location.lowercase()
        return uaKeywords.any { loc.contains(it) }
    }

    private fun matches(e: CtfEvent, m: Mode, now: ZonedDateTime, fav: Set<String>) = when (m) {
        Mode.ALL, Mode.PAST -> true
        Mode.LIVE -> isLive(e, now)
        Mode.ONLINE -> !e.onsite
        Mode.ONSITE -> e.onsite
        Mode.UA -> isUkraine(e)
        Mode.FAV -> fav.contains(e.id.toString())
    }

    private fun searchFilter(list: List<CtfEvent>): List<CtfEvent> {
        val q = query.lowercase(L.locale)
        if (q.isEmpty()) return list
        return list.filter { e ->
            e.title.lowercase(L.locale).contains(q) ||
                e.organizers.lowercase(L.locale).contains(q) ||
                e.location.lowercase(L.locale).contains(q) ||
                e.format.lowercase(L.locale).contains(q)
        }
    }

    // ------------------------------------------------------------
    // Render
    // ------------------------------------------------------------

    private fun render() {
        if (!::listView.isInitialized) return
        val now = ZonedDateTime.now()
        val fav = Store.favs(this)
        val hidden = Store.hidden(this)
        val upcoming = all.filter { it.finish.isAfter(now) && !hidden.contains(it.id.toString()) }
        val pastVisible = past.filter { !hidden.contains(it.id.toString()) }

        // Hero
        val liveList = upcoming.filter { isLive(it, now) }
        heroEvent = liveList.minByOrNull { it.finish } ?: upcoming.firstOrNull()
        val h = heroEvent
        if (h == null) {
            heroBox.visibility = View.GONE
        } else {
            heroBox.visibility = View.VISIBLE
            val live = isLive(h, now)
            heroDot.visibility = if (live) View.VISIBLE else View.GONE
            heroLabel.text = if (live) L.t("live_now") + " · " + L.t("to_end") else L.t("next_up") + " · " + L.t("to_start")
            heroLabel.setTextColor(if (live) p.accent else p.fg3)
            heroTitle.text = h.title
            heroMeta.text = placeLine(h) + "\n" + rangeText(h) + "  ·  " + lengthText(h)
            heroCountdown.set(left(h, now))
        }

        // Stats
        statNums[0].text = liveList.size.toString()
        statNums[1].text = upcoming.count { !isLive(it, now) && it.start.isBefore(now.plusDays(7)) }.toString()
        statNums[2].text = upcoming.size.toString()

        // Day strip
        dayStripBox.visibility = if (mode == Mode.PAST || mode == Mode.UA) View.GONE else View.VISIBLE
        for (c in dayCells) {
            val n = upcoming.count { activeOn(it, c.date) }
            val sel = c.date == selectedDay
            c.root.background = pressable(if (sel) box(p.accentSoft, p.accent, radiusDp = 10) else null)
            c.num.setTextColor(if (sel) p.accent else if (n == 0) p.fg3 else p.fg)
            c.wd.setTextColor(if (sel) p.accent else p.fg3)
            c.dots.forEachIndexed { i, d ->
                d.visibility = if (i < n) View.VISIBLE else View.GONE
                d.background = box(if (sel) p.accent else p.fg3, radiusDp = 2)
            }
        }

        // Filter badge
        val af = activeFilters()
        filterBadge.visibility = if (af > 0) View.VISIBLE else View.GONE
        filterBadge.text = af.toString()

        // Tabs
        val searchedUp = searchFilter(upcoming)
        val searchedPast = searchFilter(pastVisible)
        for ((m, pair) in tabs) {
            val (label, underline) = pair
            val sel = m == mode
            val count = if (m == Mode.PAST) searchedPast.size
                else searchedUp.count { matches(it, m, now, fav) }
            val sb = SpannableStringBuilder(L.t(m.key).uppercase(L.locale))
            if (m != Mode.PAST || past.isNotEmpty()) {
                val i = sb.length
                sb.append(" ").append(count.toString())
                sb.setSpan(ForegroundColorSpan(p.fg3), i, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            label.text = sb
            label.setTextColor(if (sel) p.fg else p.fg3)
            underline.visibility = if (sel) View.VISIBLE else View.INVISIBLE
        }

        // Rows
        val day = selectedDay
        rows = if (mode == Mode.PAST) {
            val list = sorted(searchedPast.filter { passesFilters(it) })
            when {
                list.isNotEmpty() -> if (fSort != 0) sortedRows(list) else groupPast(list)
                loadingPast -> listOf(Row.Empty(R.drawable.ic_clock, L.t("e_past_loading_t"), L.t("e_past_loading_s"), false))
                past.isEmpty() && pastFailed -> listOf(Row.Empty(R.drawable.ic_cloud_off, L.t("e_past_t"), L.t("e_past_s"), true))
                searchedPast.isNotEmpty() -> listOf(Row.Empty(R.drawable.ic_filter, L.t("e_filter_t"), L.t("e_filter_s"), false))
                else -> listOf(emptyRow(query.isNotEmpty()))
            }
        } else {
            val byMode = searchedUp.filter { matches(it, mode, now, fav) }
            val byDay = if (day != null) byMode.filter { activeOn(it, day) } else byMode
            val list = sorted(byDay.filter { passesFilters(it) })
            when {
                list.isNotEmpty() -> when {
                    day != null -> {
                        val title = day.format(DateTimeFormatter.ofPattern("d MMMM, EEEE", L.locale))
                        listOf<Row>(Row.Header(title, list.size)) + list.map { Row.Item(it) }
                    }
                    fSort != 0 -> sortedRows(list)
                    else -> group(list, now)
                }
                day != null && byDay.isEmpty() -> listOf(Row.Empty(R.drawable.ic_calendar, L.t("e_day_t"), L.t("e_day_s"), false))
                byDay.isNotEmpty() -> listOf(Row.Empty(R.drawable.ic_filter, L.t("e_filter_t"), L.t("e_filter_s"), false))
                else -> listOf(emptyRow(query.isNotEmpty()))
            }
        }
        adapter.notifyDataSetChanged()
    }

    private fun sortedRows(list: List<CtfEvent>): List<Row> {
        val label = L.t("f_sort") + ": " + L.t(listOf("s_date", "s_weight", "s_teams")[fSort])
        return listOf<Row>(Row.Header(label, list.size)) + list.map { Row.Item(it) }
    }

    private fun emptyRow(searching: Boolean): Row = when {
        loading && all.isEmpty() -> Row.Empty(R.drawable.ic_clock, L.t("e_loading_t"), L.t("e_loading_s"), false)
        all.isEmpty() -> Row.Empty(R.drawable.ic_cloud_off, L.t("e_noconn_t"),
            L.t("e_noconn_s") + (lastError?.let { "\n\n$it" } ?: ""), true)
        searching -> Row.Empty(R.drawable.ic_search, L.t("e_search_t"), L.t("e_search_s"), false)
        mode == Mode.FAV -> Row.Empty(R.drawable.ic_star, L.t("e_fav_t"), L.t("e_fav_s"), false)
        mode == Mode.LIVE -> Row.Empty(R.drawable.ic_clock, L.t("e_live_t"), L.t("e_live_s"), false)
        mode == Mode.UA -> Row.Empty(R.drawable.ic_flag, L.t("e_ua_t"), L.t("e_ua_s"), false)
        else -> Row.Empty(R.drawable.ic_flag, L.t("e_cat_t"), L.t("e_cat_s"), false)
    }

    private fun group(events: List<CtfEvent>, now: ZonedDateTime): List<Row> {
        val sections = LinkedHashMap<String, MutableList<CtfEvent>>()
        val today = now.toLocalDate()
        val monthFmt = DateTimeFormatter.ofPattern("LLLL yyyy", L.locale)
        for (e in events) {
            val d = e.start.toLocalDate()
            val key = when {
                isLive(e, now) -> L.t("sec_live")
                d == today -> L.t("sec_today")
                d == today.plusDays(1) -> L.t("sec_tomorrow")
                d.isBefore(today.plusDays(7)) -> L.t("sec_week")
                else -> e.start.format(monthFmt)
            }
            sections.getOrPut(key) { ArrayList() }.add(e)
        }
        val out = ArrayList<Row>()
        for ((key, list) in sections) {
            out.add(Row.Header(key, list.size))
            list.forEach { out.add(Row.Item(it)) }
        }
        return out
    }

    private fun groupPast(events: List<CtfEvent>): List<Row> {
        val sections = LinkedHashMap<String, MutableList<CtfEvent>>()
        val monthFmt = DateTimeFormatter.ofPattern("LLLL yyyy", L.locale)
        for (e in events) sections.getOrPut(e.finish.format(monthFmt)) { ArrayList() }.add(e)
        val out = ArrayList<Row>()
        for ((key, list) in sections) {
            out.add(Row.Header(key, list.size))
            list.forEach { out.add(Row.Item(it)) }
        }
        return out
    }

    // ------------------------------------------------------------
    // Formatting
    // ------------------------------------------------------------

    private fun isLive(e: CtfEvent, now: ZonedDateTime) = !e.start.isAfter(now) && e.finish.isAfter(now)
    private fun isPast(e: CtfEvent, now: ZonedDateTime) = !e.finish.isAfter(now)

    private fun human(d: Duration): String {
        val totalMin = d.toMinutes().coerceAtLeast(0)
        val days = totalMin / 1440
        val hours = (totalMin % 1440) / 60
        val mins = totalMin % 60
        val ud = L.t("u_d"); val uh = L.t("u_h"); val um = L.t("u_m")
        return when {
            days > 0 -> if (hours > 0) "$days$ud $hours$uh" else "$days$ud"
            hours > 0 -> if (mins > 0) "$hours$uh $mins$um" else "$hours$uh"
            else -> "$mins$um"
        }
    }

    private fun lengthText(e: CtfEvent): String {
        val h = Duration.between(e.start, e.finish).toHours()
        return if (h >= 72 && h % 24 == 0L) "${h / 24}${L.t("u_d")}" else "$h${L.t("u_h")}"
    }

    private fun shortDate(z: ZonedDateTime) =
        z.format(DateTimeFormatter.ofPattern("d MMM HH:mm", L.locale)).replace(".", "")

    private fun rangeText(e: CtfEvent): String {
        val b = if (e.start.toLocalDate() == e.finish.toLocalDate())
            e.finish.format(DateTimeFormatter.ofPattern("HH:mm")) else shortDate(e.finish)
        return "${shortDate(e.start)} – $b"
    }

    private fun placeLine(e: CtfEvent): String {
        val place = if (e.onsite) {
            val city = e.location.split(",").first().trim()
            if (city.isNotBlank()) "${L.t("onsite")} · $city" else L.t("onsite")
        } else L.t("online")
        return if (e.format.isNotBlank()) "$place · ${e.format}" else place
    }

    private fun statusText(e: CtfEvent, now: ZonedDateTime) = when {
        isPast(e, now) -> L.f("ended_ago", human(Duration.between(e.finish, now)))
        isLive(e, now) -> L.f("live_left", human(Duration.between(now, e.finish)))
        else -> L.f("in", human(Duration.between(now, e.start)))
    }

    private fun restrictionText(r: String): String = when (r.lowercase(Locale.US)) {
        "open" -> L.t("r_open")
        "academic" -> L.t("r_academic")
        "prequalified" -> L.t("r_preq")
        "high school" -> L.t("r_hs")
        "invited" -> L.t("r_inv")
        "individual" -> L.t("r_ind")
        else -> r
    }

    private fun shareText(e: CtfEvent): String {
        val lines = ArrayList<String>()
        lines.add(e.title)
        lines.add(rangeText(e) + " (" + lengthText(e) + ")")
        val meta = ArrayList<String>()
        meta.add(placeLine(e))
        if (e.weight > 0) meta.add(L.t("weight") + " " + String.format(Locale.US, "%.1f", e.weight))
        lines.add(meta.joinToString(" · "))
        lines.add("")
        if (e.url.isNotBlank()) lines.add(e.url)
        lines.add(e.ctftimeUrl)
        lines.add("")
        lines.add(L.t("shared_from"))
        return lines.joinToString("\n")
    }

    // ------------------------------------------------------------
    // List
    // ------------------------------------------------------------

    private inner class ItemHolder(
        val row: LinearLayout,
        val day: TextView,
        val month: TextView,
        val weekday: TextView,
        val title: TextView,
        val star: ImageView,
        val placeIcon: ImageView,
        val place: TextView,
        val dates: TextView,
        val dot: View,
        val status: TextView,
        val top: TextView,
        val meta: TextView,
    )

    private inner class EventAdapter : BaseAdapter() {
        override fun getCount() = rows.size
        override fun getItem(position: Int): Any = rows[position]
        override fun getItemId(position: Int): Long = position.toLong()
        override fun getViewTypeCount() = 3
        override fun getItemViewType(position: Int) = when (rows[position]) {
            is Row.Header -> 0
            is Row.Item -> 1
            is Row.Empty -> 2
        }
        override fun areAllItemsEnabled() = false
        override fun isEnabled(position: Int) = false

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View =
            when (val r = rows[position]) {
                is Row.Header -> headerView(r)
                is Row.Item -> {
                    val v = convertView ?: createItem()
                    bindItem(v.tag as ItemHolder, r.e)
                    v
                }
                is Row.Empty -> emptyView(r)
            }
    }

    private fun headerView(r: Row.Header): View {
        val v = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = AbsListView.LayoutParams(MATCH, WRAP)
        }
        val line = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(26), dp(20), dp(12))
        }
        line.addView(mono(11.5f, p.fg, true).apply { text = "// " + r.title }, llp(0, WRAP, 1f))
        line.addView(mono(11.5f, p.fg3).apply { text = String.format(Locale.US, "%02d", r.count) })
        v.addView(line)
        v.addView(hLine(), llp(MATCH, dp(1)).apply { leftMargin = dp(20); rightMargin = dp(20) })
        return v
    }

    private fun emptyView(r: Row.Empty): View {
        val v = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = AbsListView.LayoutParams(MATCH, WRAP)
            setPadding(dp(20), dp(48), dp(20), dp(24))
        }
        v.addView(FrameLayout(this).apply {
            background = box(p.surface, p.line, radiusDp = 14)
            addView(icon(r.icon, p.fg2), FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
        }, llp(dp(56), dp(56)))
        v.addView(text(20f, p.fg, tfSansMed).apply { text = r.title }, llp(MATCH, WRAP).apply { topMargin = dp(20) })
        v.addView(text(14.5f, p.fg2, tfSans).apply {
            text = r.sub
            setLineSpacing(dpf(4f), 1f)
        }, llp(MATCH, WRAP).apply { topMargin = dp(10) })
        if (r.retry) v.addView(outlineButton(L.t("retry"), true) {
            if (mode == Mode.PAST) loadPast() else refresh()
        }, llp(dp(170), dp(46)).apply { topMargin = dp(22) })
        return v
    }

    private fun createItem(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = AbsListView.LayoutParams(MATCH, WRAP)
            background = pressable(null)
            isClickable = true
            isLongClickable = true
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(20), dp(18), dp(20), dp(18))
        }

        val dateCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val day = text(big(30f), p.fg, tfPixel)
        val month = mono(10.5f, p.fg2, true).apply { setPadding(0, dp(6), 0, 0) }
        val weekday = mono(10.5f, p.fg3).apply { setPadding(0, dp(3), 0, 0) }
        dateCol.addView(day)
        dateCol.addView(month)
        dateCol.addView(weekday)
        content.addView(dateCol, llp((dp(50) * k).toInt(), WRAP))
        content.addView(vLine(), llp(dp(1), MATCH).apply { leftMargin = dp(4); rightMargin = dp(16) })

        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val topRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val title = text(16.5f, p.fg, tfSansMed).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setLineSpacing(dpf(2f), 1f)
        }
        topRow.addView(title, llp(0, WRAP, 1f))
        val star = icon(R.drawable.ic_star_filled, p.fg)
        topRow.addView(star, llp(dp(14), dp(14)).apply { leftMargin = dp(10); topMargin = dp(3) })
        info.addView(topRow)

        val placeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val placeIcon = icon(R.drawable.ic_globe, p.fg2)
        placeRow.addView(placeIcon, llp(dp(14), dp(14)))
        val place = mono(11f, p.fg2).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(7), 0, 0, 0)
        }
        placeRow.addView(place, llp(0, WRAP, 1f))
        info.addView(placeRow, llp(MATCH, WRAP).apply { topMargin = dp(10) })

        val dateRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        dateRow.addView(icon(R.drawable.ic_clock, p.fg2), llp(dp(14), dp(14)))
        val dates = mono(11f, p.fg2).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(7), 0, 0, 0)
        }
        dateRow.addView(dates, llp(0, WRAP, 1f))
        info.addView(dateRow, llp(MATCH, WRAP).apply { topMargin = dp(7) })

        val foot = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val dot = square(p.accent)
        foot.addView(dot, llp(dp(6), dp(6)).apply { rightMargin = dp(8) })
        val status = mono(11.5f, p.fg, true).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        foot.addView(status, llp(0, WRAP, 1f))
        val top = mono(9.5f, p.accent, true).apply {
            text = "TOP"
            background = box(p.accentSoft, radiusDp = 4)
            setPadding(dp(5), dp(2), dp(5), dp(2))
        }
        foot.addView(top, llp(WRAP, WRAP).apply { rightMargin = dp(8) })
        val meta = mono(10.5f, p.fg3).apply { maxLines = 1 }
        foot.addView(meta)
        info.addView(foot, llp(MATCH, WRAP).apply { topMargin = dp(14) })

        content.addView(info, llp(0, WRAP, 1f))
        row.addView(content)
        row.addView(hLine(), llp(MATCH, dp(1)).apply { leftMargin = dp(20); rightMargin = dp(20) })
        row.tag = ItemHolder(row, day, month, weekday, title, star, placeIcon, place, dates, dot, status, top, meta)
        return row
    }

    private fun bindItem(h: ItemHolder, e: CtfEvent) {
        val now = ZonedDateTime.now()
        val ended = isPast(e, now)
        val anchor = if (ended) e.finish else e.start
        h.day.text = anchor.dayOfMonth.toString()
        h.day.setTextColor(if (ended) p.fg2 else p.fg)
        h.month.text = anchor.format(DateTimeFormatter.ofPattern("MMM", L.locale)).replace(".", "")
        h.weekday.text = anchor.format(DateTimeFormatter.ofPattern("EE", L.locale)).replace(".", "")
        h.title.text = e.title
        h.star.visibility = if (isFav(e.id)) View.VISIBLE else View.GONE
        h.placeIcon.setImageResource(if (e.onsite) R.drawable.ic_pin else R.drawable.ic_globe)
        h.place.text = placeLine(e)
        h.dates.text = rangeText(e) + "  ·  " + lengthText(e)

        val live = isLive(e, now)
        h.dot.visibility = if (live) View.VISIBLE else View.GONE
        h.status.text = statusText(e, now)
        h.status.setTextColor(if (live) p.accent else if (ended) p.fg3 else p.accent)
        h.top.visibility = if (e.weight >= 50) View.VISIBLE else View.GONE

        val parts = ArrayList<String>()
        if (e.weight > 0) parts.add(L.t("weight") + " " + String.format(Locale.US, "%.1f", e.weight))
        if (e.participants > 0) parts.add("${e.participants} ${L.t("teams_short")}")
        h.meta.text = parts.joinToString(" · ")

        h.row.setOnClickListener { showDetails(e) }
        h.row.setOnLongClickListener {
            haptic(it, true)
            showActions(e)
            true
        }
    }

    // ------------------------------------------------------------
    // Pages
    // ------------------------------------------------------------

    private fun page(title: String, rights: List<View>, buildContent: (LinearLayout, Dialog) -> Unit): Dialog {
        val dialog = Dialog(this, android.R.style.Theme_Material_NoActionBar)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.bg)
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        val back = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(14), 0)
            background = pressable(null)
            isClickable = true
            setOnClickListener { dialog.dismiss() }
            addView(icon(R.drawable.ic_back, p.fg), llp(dp(20), dp(20)))
            addView(mono(12f, p.fg, true).apply {
                text = L.t("back")
                setPadding(dp(10), 0, 0, 0)
            })
        }
        bar.addView(back, llp(WRAP, dp(44)))
        bar.addView(mono(12f, p.fg3).apply {
            text = title
            gravity = Gravity.END
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(8), 0, dp(12), 0)
        }, llp(0, WRAP, 1f))
        for (r in rights) bar.addView(r, llp(dp(44), dp(44)))
        root.addView(bar)
        root.addView(hLine(), llp(MATCH, dp(1)))

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(40))
        }
        buildContent(content, dialog)
        root.addView(ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(content)
        }, llp(MATCH, 0, 1f))

        dialog.setContentView(constrain(root))
        dialog.window?.let { w ->
            applyWindowColors(w)
            w.setLayout(MATCH, MATCH)
            w.setWindowAnimations(android.R.style.Animation_Activity)
        }
        dialog.setOnDismissListener { if (openDialog === dialog) openDialog = null }
        openDialog = dialog
        return dialog
    }

    private fun sectionTitle(c: LinearLayout, title: String) {
        c.addView(mono(11.5f, p.fg, true).apply {
            text = "// $title"
            setPadding(dp(20), dp(28), dp(20), dp(12))
        })
        c.addView(hLine(), llp(MATCH, dp(1)).apply { leftMargin = dp(20); rightMargin = dp(20) })
    }

    /** Row with a square radio/check mark on the right. */
    private fun optionRow(c: LinearLayout, label: String, selected: Boolean, onClick: (View) -> Unit) {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), 0, dp(20), 0)
            background = pressable(null)
            isClickable = true
            setOnClickListener { onClick(it) }
        }
        r.addView(text(16f, p.fg, tfSans).apply { text = label }, llp(0, WRAP, 1f))
        val mark = FrameLayout(this).apply { background = box(p.bg, if (selected) p.accent else p.line, radiusDp = 4) }
        if (selected) mark.addView(View(this).apply { background = box(p.accent, radiusDp = 2) }, FrameLayout.LayoutParams(dp(8), dp(8), Gravity.CENTER))
        r.addView(mark, llp(dp(18), dp(18)))
        c.addView(r, llp(MATCH, dp(52)))
    }

    /** Horizontal segmented choice used on the filters page. */
    private fun segmented(c: LinearLayout, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(20), dp(14), dp(12), dp(4))
        }
        val views = ArrayList<TextView>()
        fun paint(sel: Int) {
            views.forEachIndexed { i, v ->
                v.background = pressable(if (i == sel) box(p.accentSoft, p.accent, radiusDp = 8) else box(p.surface, p.line, radiusDp = 8))
                v.setTextColor(if (i == sel) p.accent else p.fg)
            }
        }
        options.forEachIndexed { i, o ->
            val v = mono(11.5f, p.fg, true).apply {
                text = o
                gravity = Gravity.CENTER
                setPadding(dp(14), 0, dp(14), 0)
                isClickable = true
                setOnClickListener {
                    haptic(it)
                    paint(i)
                    onPick(i)
                }
            }
            views.add(v)
            row.addView(v, llp(WRAP, dp(40)).apply { rightMargin = dp(8) })
        }
        paint(selected)
        c.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(row)
        })
    }

    private fun showDetails(e: CtfEvent) {
        hideKeyboard()
        val starBtn = iconButton(if (isFav(e.id)) R.drawable.ic_star_filled else R.drawable.ic_star) { v ->
            toggleFav(e, v)
            ((v as FrameLayout).getChildAt(0) as ImageView)
                .setImageResource(if (isFav(e.id)) R.drawable.ic_star_filled else R.drawable.ic_star)
        }
        val shareBtn = iconButton(R.drawable.ic_share, 20) { shareEvent(e) }

        val dialog = page("CTFtime #${e.id}", listOf(shareBtn, starBtn)) { c, _ ->
            val now = ZonedDateTime.now()
            val live = isLive(e, now)
            val ended = isPast(e, now)

            val head = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(26), dp(20), dp(26))
            }
            val lbl = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            if (live) lbl.addView(square(p.accent), llp(dp(7), dp(7)).apply { rightMargin = dp(8) })
            lbl.addView(mono(11f, if (live) p.accent else p.fg3, true).apply {
                text = when {
                    live -> L.t("live_now")
                    ended -> L.t("ended")
                    else -> placeLine(e)
                }
            })
            if (e.weight >= 50) lbl.addView(mono(9.5f, p.accent, true).apply {
                text = "TOP"
                background = box(p.accentSoft, radiusDp = 4)
                setPadding(dp(5), dp(2), dp(5), dp(2))
            }, llp(WRAP, WRAP).apply { leftMargin = dp(10) })
            head.addView(lbl)
            head.addView(text(big(26f), p.fg, tfSansMed).apply {
                text = e.title
                setLineSpacing(dpf(3f), 1f)
            }, llp(MATCH, WRAP).apply { topMargin = dp(14) })
            head.addView(View(this).apply { setBackgroundColor(p.accent) }, llp(dp(28), dp(2)).apply { topMargin = dp(14) })

            if (ended) {
                head.addView(mono(11.5f, p.fg2, true).apply { text = statusText(e, now) },
                    llp(WRAP, WRAP).apply { topMargin = dp(22) })
            } else {
                head.addView(mono(10.5f, p.fg3, true).apply { text = L.t(if (live) "to_end" else "to_start") },
                    llp(WRAP, WRAP).apply { topMargin = dp(24) })
                val cd = Countdown(big(38f))
                detailsCountdown = cd
                detailsEvent = e
                cd.set(left(e, now))
                head.addView(cd.view, llp(WRAP, WRAP).apply { topMargin = dp(10) })
            }
            c.addView(head)
            c.addView(hLine(), llp(MATCH, dp(1)))

            val facts = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(20), dp(20), dp(12))
            }
            val full = DateTimeFormatter.ofPattern("EEEE, d MMMM, HH:mm", L.locale)
            fun fact(iconRes: Int, label: String, value: String) {
                if (value.isBlank()) return
                val r = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, dp(8), 0, dp(8))
                }
                r.addView(icon(iconRes, p.fg2), llp(dp(18), dp(18)).apply { topMargin = dp(1) })
                val sb = SpannableStringBuilder("$label: ")
                sb.setSpan(ForegroundColorSpan(p.fg3), 0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.append(value)
                r.addView(text(15f, p.fg, tfSans).apply {
                    text = sb
                    setLineSpacing(dpf(3f), 1f)
                }, llp(0, WRAP, 1f).apply { leftMargin = dp(14) })
                facts.addView(r)
            }
            val cap: (String) -> String = { s -> s.replaceFirstChar { it.titlecase(L.locale) } }
            fact(R.drawable.ic_calendar, L.t("start"), cap(e.start.format(full)))
            fact(R.drawable.ic_flag, L.t("end"), cap(e.finish.format(full)))
            fact(R.drawable.ic_clock, L.t("duration"), lengthText(e))
            fact(if (e.onsite) R.drawable.ic_pin else R.drawable.ic_globe, L.t("where"),
                if (e.onsite) L.t("onsite") + (if (e.location.isNotBlank()) ", ${e.location}" else "") else L.t("online"))
            fact(R.drawable.ic_info, L.t("format"), e.format)
            if (e.weight > 0) fact(R.drawable.ic_trophy, L.t("weight_full"), String.format(Locale.US, "%.2f", e.weight))
            if (e.participants > 0) fact(R.drawable.ic_users, L.t("teams"), e.participants.toString())
            fact(R.drawable.ic_lock, L.t("who"), restrictionText(e.restrictions))
            fact(R.drawable.ic_org, L.t("organizer"), e.organizers)
            c.addView(facts)

            val actions = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(8), dp(20), dp(26))
            }
            val writeups = e.ctftimeUrl.trimEnd('/') + "/tasks/"
            if (ended) {
                actions.addView(outlineButton(L.t("btn_writeups"), true, R.drawable.ic_book) { openUrl(writeups) }, llp(MATCH, dp(50)))
            } else {
                actions.addView(outlineButton(L.t("btn_calendar"), true, R.drawable.ic_calendar) { addToCalendar(e) }, llp(MATCH, dp(50)))
                actions.addView(outlineButton(L.t("a_share"), false, R.drawable.ic_share) { shareEvent(e) },
                    llp(MATCH, dp(50)).apply { topMargin = dp(10) })
            }
            val links = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(18), 0, 0)
            }
            fun link(label: String, url: String) {
                links.addView(mono(11.5f, p.fg2, true).apply {
                    text = label
                    paintFlags = paintFlags or Paint.UNDERLINE_TEXT_FLAG
                    setPadding(0, dp(8), dp(22), dp(8))
                    isClickable = true
                    setOnClickListener { openUrl(url) }
                })
            }
            if (e.url.isNotBlank()) link(L.t("btn_site"), e.url)
            link(if (ended) L.t("btn_results") else L.t("btn_ctftime"), e.ctftimeUrl)
            actions.addView(HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                addView(links)
            })
            c.addView(actions)

            if (e.description.isNotBlank()) {
                c.addView(hLine(), llp(MATCH, dp(1)))
                val desc = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(20), dp(24), dp(20), dp(8))
                }
                desc.addView(mono(11.5f, p.fg, true).apply { text = "// " + L.t("description") })
                desc.addView(TextView(this).apply {
                    textSize = 15f
                    typeface = tfSans
                    setTextColor(p.fg2)
                    setLinkTextColor(p.fg)
                    setLineSpacing(dpf(5f), 1f)
                    autoLinkMask = Linkify.WEB_URLS
                    text = e.description
                    movementMethod = LinkMovementMethod.getInstance()
                    setTextIsSelectable(true)
                }, llp(MATCH, WRAP).apply { topMargin = dp(14) })
                c.addView(desc)
            }

            c.addView(mono(10f, p.fg3).apply {
                isAllCaps = false
                text = L.f("tz_note", ZoneId.systemDefault().id)
                setLineSpacing(dpf(3f), 1f)
                setPadding(dp(20), dp(24), dp(20), 0)
            })
        }
        dialog.setOnDismissListener {
            detailsEvent = null
            detailsCountdown = null
            if (openDialog === dialog) openDialog = null
        }
        dialog.show()
    }

    private fun showFilters() {
        hideKeyboard()
        var nf = fFormat
        var nw = fWeight
        var nl = fLength
        var na = fAccess
        var ns = fSort
        lateinit var applyBtn: TextView

        fun preview(): Int {
            val now = ZonedDateTime.now()
            val hidden = Store.hidden(this)
            val base = if (mode == Mode.PAST) past else all.filter { it.finish.isAfter(now) }
            val keep = listOf(fFormat, fWeight, fLength, fAccess)
            fFormat = nf; fWeight = nw; fLength = nl; fAccess = na
            val n = base.count { !hidden.contains(it.id.toString()) && passesFilters(it) }
            fFormat = keep[0]; fWeight = keep[1]; fLength = keep[2]; fAccess = keep[3]
            return n
        }

        val dialog = page(L.t("filters"), emptyList()) { c, d ->
            val any = L.t("f_any")
            fun refreshCount() { applyBtn.text = L.f("f_apply", preview()) }

            sectionTitle(c, L.t("f_format"))
            segmented(c, listOf(any, "Jeopardy", "Attack-Defense", "Hack quest"), nf) { nf = it; refreshCount() }
            sectionTitle(c, L.t("f_weight"))
            segmented(c, listOf(any, "10+", "25+", "50+"), nw) { nw = it; refreshCount() }
            sectionTitle(c, L.t("f_length"))
            segmented(c, listOf(any, L.t("f_l_short"), L.t("f_l_mid"), L.t("f_l_long")), nl) { nl = it; refreshCount() }
            sectionTitle(c, L.t("f_access"))
            segmented(c, listOf(any, L.t("f_a_open"), L.t("f_a_students")), na) { na = it; refreshCount() }
            sectionTitle(c, L.t("f_sort"))
            segmented(c, listOf(L.t("s_date"), L.t("s_weight"), L.t("s_teams")), ns) { ns = it }

            val actions = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(20), dp(32), dp(20), 0)
            }
            actions.addView(mono(12.5f, p.fg, true).apply {
                text = L.t("f_reset")
                gravity = Gravity.CENTER
                background = pressable(box(p.bg, p.line, radiusDp = 10))
                isClickable = true
                setOnClickListener {
                    fFormat = 0; fWeight = 0; fLength = 0; fAccess = 0; fSort = 0
                    saveFilters()
                    d.dismiss()
                    render()
                }
            }, llp(0, dp(50), 1f).apply { rightMargin = dp(10) })
            applyBtn = mono(12.5f, 0xFFFFFFFF.toInt(), true).apply {
                gravity = Gravity.CENTER
                background = pressable(box(p.accent, radiusDp = 10))
                isClickable = true
                setOnClickListener {
                    fFormat = nf; fWeight = nw; fLength = nl; fAccess = na; fSort = ns
                    saveFilters()
                    d.dismiss()
                    render()
                }
            }
            actions.addView(applyBtn, llp(0, dp(50), 1.4f))
            c.addView(actions)
            refreshCount()
        }
        dialog.show()
    }

    private fun saveFilters() {
        prefs.edit()
            .putInt("f_format", fFormat).putInt("f_weight", fWeight).putInt("f_length", fLength)
            .putInt("f_access", fAccess).putInt("f_sort", fSort)
            .apply()
    }

    /** Bottom sheet with quick actions for an event (long-press). */
    private fun showActions(e: CtfEvent) {
        val d = Dialog(this)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.bg)
            setPadding(0, 0, 0, dp(16))
        }
        sheet.addView(View(this).apply { setBackgroundColor(p.accent) }, llp(MATCH, dp(2)))
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(14))
        }
        head.addView(text(17f, p.fg, tfSansMed).apply {
            text = e.title
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        })
        head.addView(mono(10.5f, p.fg3).apply {
            text = rangeText(e)
            setPadding(0, dp(6), 0, 0)
        })
        sheet.addView(head)
        sheet.addView(hLine(), llp(MATCH, dp(1)))

        fun action(iconRes: Int, label: String, run: () -> Unit) {
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(20), 0, dp(20), 0)
                background = pressable(null)
                isClickable = true
                setOnClickListener {
                    d.dismiss()
                    run()
                }
            }
            r.addView(icon(iconRes, p.fg), llp(dp(20), dp(20)))
            r.addView(text(16f, p.fg, tfSans).apply {
                text = label
                setPadding(dp(16), 0, 0, 0)
            }, llp(0, WRAP, 1f))
            sheet.addView(r, llp(MATCH, dp(52)))
        }

        val now = ZonedDateTime.now()
        val fav = isFav(e.id)
        if (!isPast(e, now)) action(if (fav) R.drawable.ic_star_filled else R.drawable.ic_star,
            L.t(if (fav) "a_fav_remove" else "a_fav_add")) { toggleFav(e, listView) }
        action(R.drawable.ic_share, L.t("a_share")) { shareEvent(e) }
        if (!isPast(e, now)) action(R.drawable.ic_calendar, L.t("btn_calendar")) { addToCalendar(e) }
        else action(R.drawable.ic_book, L.t("btn_writeups")) { openUrl(e.ctftimeUrl.trimEnd('/') + "/tasks/") }
        action(R.drawable.ic_copy, L.t("a_copy")) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("CTF", e.url.ifBlank { e.ctftimeUrl }))
            toast("copied")
        }
        action(R.drawable.ic_eye_off, L.t("a_hide")) { hideEvent(e) }

        d.setContentView(constrainSheet(sheet))
        d.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            w.setLayout(MATCH, WRAP)
            w.setGravity(Gravity.BOTTOM)
            w.setWindowAnimations(android.R.style.Animation_InputMethod)
        }
        d.show()
    }

    private fun constrainSheet(sheet: View): View = FrameLayout(this).apply {
        addView(sheet, FrameLayout.LayoutParams(
            if (resources.configuration.screenWidthDp > maxContentDp) dp(maxContentDp) else MATCH,
            WRAP, Gravity.CENTER_HORIZONTAL
        ))
    }

    private fun showSettings() {
        hideKeyboard()
        val dialog = page(L.t("settings"), emptyList()) { c, d ->
            sectionTitle(c, L.t("theme"))
            val theme = prefs.getInt("theme", 0)
            listOf("theme_system", "theme_light", "theme_dark").forEachIndexed { i, key ->
                optionRow(c, L.t(key), theme == i) {
                    if (theme != i) {
                        prefs.edit().putInt("theme", i).apply()
                        Widget.updateAll(this)
                        d.dismiss()
                        recreate()
                    }
                }
            }

            sectionTitle(c, L.t("language"))
            L.names.forEachIndexed { i, name ->
                optionRow(c, name, L.lang == i) {
                    if (L.lang != i) {
                        prefs.edit().putInt("lang", i).apply()
                        L.lang = i
                        Reminders.ensureChannel(this)
                        Widget.updateAll(this)
                        d.dismiss()
                        recreate()
                    }
                }
            }

            sectionTitle(c, L.t("notif"))
            var on = Reminders.enabled(this)
            val leadsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            fun buildLeads() {
                leadsBox.removeAllViews()
                if (!on) return
                for (i in 0 until 3) {
                    val sel = Reminders.leadOn(this, i)
                    optionRow(leadsBox, L.t("lead_$i"), sel) {
                        prefs.edit().putBoolean("notif_lead_$i", !sel).apply()
                        Thread { Reminders.reschedule(this) }.start()
                        buildLeads()
                    }
                }
            }
            optionRow(c, L.t("notif_on"), on) { v ->
                on = !on
                prefs.edit().putBoolean("notif_on", on).apply()
                if (on && !Reminders.canNotify(this) && Build.VERSION.SDK_INT >= 33) {
                    requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 7)
                }
                Thread { Reminders.reschedule(this) }.start()
                val mark = (v as LinearLayout).getChildAt(1) as FrameLayout
                mark.removeAllViews()
                mark.background = box(p.bg, if (on) p.fg else p.line)
                if (on) mark.addView(square(p.fg), FrameLayout.LayoutParams(dp(8), dp(8), Gravity.CENTER))
                buildLeads()
            }
            c.addView(leadsBox)
            buildLeads()
            val denied = on && !Reminders.canNotify(this@MainActivity)
            c.addView(text(13.5f, if (denied) p.live else p.fg3, tfSans).apply {
                text = if (denied) L.t("notif_denied") else L.t("notif_hint")
                setLineSpacing(dpf(3f), 1f)
                setPadding(dp(20), dp(8), dp(20), 0)
            })

            sectionTitle(c, L.t("widget"))
            val wr = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(20), dp(14), dp(20), 0)
            }
            wr.addView(icon(R.drawable.ic_widget, p.fg2), llp(dp(20), dp(20)).apply { topMargin = dp(2) })
            wr.addView(text(14.5f, p.fg2, tfSans).apply {
                text = L.t("widget_hint")
                setLineSpacing(dpf(4f), 1f)
            }, llp(0, WRAP, 1f).apply { leftMargin = dp(14) })
            c.addView(wr)

            val hiddenCount = Store.hidden(this).size
            if (hiddenCount > 0) {
                sectionTitle(c, L.t("hidden_sec"))
                val hr = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(20), dp(12), dp(20), 0)
                }
                hr.addView(text(16f, p.fg, tfSans).apply { text = L.f("hidden_count", hiddenCount) }, llp(0, WRAP, 1f))
                hr.addView(outlineButton(L.t("restore_all"), false, R.drawable.ic_x) {
                    prefs.edit().putStringSet("hidden", emptySet()).apply()
                    Widget.updateAll(this)
                    d.dismiss()
                    render()
                }, llp(dp(180), dp(44)))
                c.addView(hr)
            }

            sectionTitle(c, L.t("platforms"))
            for (pl in PLATFORMS) {
                val r = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(20), dp(12), dp(20), dp(12))
                    background = pressable(null)
                    isClickable = true
                    setOnClickListener { openUrl(pl.url) }
                }
                val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                t.addView(text(16f, p.fg, tfSans).apply { text = pl.name })
                t.addView(mono(10.5f, p.fg3).apply {
                    isAllCaps = false
                    text = pl.url.removePrefix("https://").removePrefix("www.").trimEnd('/')
                    setPadding(0, dp(5), 0, 0)
                })
                r.addView(t, llp(0, WRAP, 1f))
                r.addView(icon(R.drawable.ic_arrow, p.fg2), llp(dp(18), dp(18)))
                c.addView(r)
            }
            c.addView(text(13.5f, p.fg3, tfSans).apply {
                text = L.t("platforms_note")
                setLineSpacing(dpf(3f), 1f)
                setPadding(dp(20), dp(8), dp(20), 0)
            })

            sectionTitle(c, L.t("about"))
            c.addView(text(big(28f), p.fg, tfPixel).apply {
                text = "CTF RADAR"
                setPadding(dp(20), dp(18), dp(20), 0)
            })
            c.addView(text(14.5f, p.fg2, tfSans).apply {
                text = L.t("about_text") + "\n\n" + L.t("tip")
                setLineSpacing(dpf(4f), 1f)
                setPadding(dp(20), dp(12), dp(20), 0)
            })
            val ver = try {
                packageManager.getPackageInfo(packageName, 0).versionName ?: ""
            } catch (ignored: Exception) {
                ""
            }
            c.addView(mono(10.5f, p.fg3).apply {
                text = "${L.t("version")} $ver · ctftime.org"
                setPadding(dp(20), dp(14), dp(20), 0)
            })

            sectionTitle(c, L.t("author"))
            val ar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(20), dp(16), dp(20), dp(16))
                background = pressable(null)
                isClickable = true
                setOnClickListener { openUrl(Author.URL) }
            }
            ar.addView(FrameLayout(this).apply {
                background = box(p.fg)
                addView(text(big(18f), p.bg, tfPixel).apply {
                    text = "S"
                    gravity = Gravity.CENTER
                }, FrameLayout.LayoutParams(MATCH, MATCH))
            }, llp(dp(44), dp(44)))
            val at = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), 0, 0, 0)
            }
            at.addView(text(big(20f), p.fg, tfPixel).apply { text = Author.NAME.uppercase(Locale.US) })
            at.addView(mono(10.5f, p.fg3).apply {
                isAllCaps = false
                text = "${L.t("github_profile")} · ${Author.GITHUB}"
                setPadding(0, dp(6), 0, 0)
            })
            ar.addView(at, llp(0, WRAP, 1f))
            ar.addView(icon(R.drawable.ic_arrow, p.fg2), llp(dp(18), dp(18)))
            c.addView(ar)
        }
        dialog.show()
    }

    // ------------------------------------------------------------
    // Actions
    // ------------------------------------------------------------

    private fun shareEvent(e: CtfEvent) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, e.title)
            putExtra(Intent.EXTRA_TEXT, shareText(e))
        }
        try {
            startActivity(Intent.createChooser(send, L.t("a_share")))
        } catch (ignored: Exception) {
            toast("no_link")
        }
    }

    private fun addToCalendar(e: CtfEvent) {
        val intent = Intent(Intent.ACTION_INSERT)
            .setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.start.toInstant().toEpochMilli())
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.finish.toInstant().toEpochMilli())
            .putExtra(CalendarContract.Events.TITLE, e.title)
            .putExtra(CalendarContract.Events.EVENT_LOCATION, if (e.onsite) e.location else L.t("online"))
            .putExtra(CalendarContract.Events.DESCRIPTION,
                listOf(e.url, e.ctftimeUrl).filter { it.isNotBlank() }.joinToString("\n"))
        try {
            startActivity(intent)
        } catch (ignored: Exception) {
            toast("no_calendar")
        }
    }

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (ignored: Exception) {
            toast("no_link")
        }
    }
}
