package ua.ctfradar

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.airbnb.lottie.LottieAnimationView
import com.airbnb.lottie.LottieDrawable

/** Separate screen with the upcoming hackathons from the DOU calendar. */
class HackathonActivity : Activity() {
    private lateinit var p: Pal
    private lateinit var tfPixel: Typeface
    private lateinit var tfMono: Typeface
    private lateinit var content: LinearLayout
    private lateinit var status: TextView
    private lateinit var refreshIcon: ImageView

    private var items: List<Hackathon> = emptyList()
    private var loading = false
    private var error: String? = null

    private val match = LinearLayout.LayoutParams.MATCH_PARENT
    private val wrap = LinearLayout.LayoutParams.WRAP_CONTENT

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        L.lang = Store.lang(this)
        p = Pal(Store.isDark(this))
        tfPixel = resources.getFont(R.font.tiny5)
        tfMono = resources.getFont(R.font.jbmono)
        applyWindowColors()
        setContentView(buildUi())

        items = HackStore.load(this)
        render()
        val age = System.currentTimeMillis() - HackStore.updatedAt(this)
        if (items.isEmpty() || age > 30 * 60 * 1000L) refresh()
    }

    @Suppress("DEPRECATION")
    private fun applyWindowColors() {
        window.statusBarColor = p.bg
        window.navigationBarColor = p.bg
        window.setBackgroundDrawable(ColorDrawable(p.bg))
        if (!p.dark) window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
    }

    private fun refresh() {
        if (loading) return
        loading = true
        error = null
        refreshIcon.animate().rotationBy(360f).setDuration(700).start()
        render()
        Thread {
            val result = runCatching { HackStore.refresh(applicationContext) }
            Widget.updateAll(applicationContext)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                loading = false
                result.onSuccess { items = it }
                result.onFailure {
                    error = it.message ?: it.javaClass.simpleName
                    if (items.isNotEmpty()) Toast.makeText(this, L.t("refresh_failed"), Toast.LENGTH_SHORT).show()
                }
                render()
            }
        }.start()
    }

    // ------------------------------------------------------------
    // Layout
    // ------------------------------------------------------------

    private fun buildUi(): View {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val bar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(10), dp(8), dp(10))
        }
        bar.addView(iconButton(R.drawable.ic_back, L.t("back")) { finish() }, LinearLayout.LayoutParams(dp(48), dp(48)))
        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), 0, 0, 0)
        }
        titles.addView(text(24f, p.fg, tfPixel).apply { text = L.t("h_title").uppercase(L.locale) })
        status = mono(10.5f, p.fg3).apply { setPadding(0, dp(5), 0, 0) }
        titles.addView(status)
        bar.addView(titles, LinearLayout.LayoutParams(0, wrap, 1f))
        val refreshButton = iconButton(R.drawable.ic_refresh, L.t("h_refresh")) { refresh() }
        refreshIcon = refreshButton.getChildAt(0) as ImageView
        bar.addView(refreshButton, LinearLayout.LayoutParams(dp(48), dp(48)))
        root.addView(bar)
        root.addView(DashedLine(this, false, p.line), LinearLayout.LayoutParams(match, dp(1)))

        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(32))
        }
        root.addView(ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(content)
        }, LinearLayout.LayoutParams(match, 0, 1f))

        return FrameLayout(this).apply {
            fitsSystemWindows = true
            val wide = resources.configuration.screenWidthDp > 640
            addView(root, FrameLayout.LayoutParams(if (wide) dp(640) else match, match, Gravity.CENTER_HORIZONTAL))
        }
    }

    private fun render() {
        val updated = HackStore.updatedAt(this)
        val stamp = if (updated > 0) android.text.format.DateFormat.format("dd.MM HH:mm", updated).toString() else ""
        status.text = when {
            loading -> L.t("updating")
            error != null && updated > 0 -> L.f("offline", stamp)
            error != null -> L.t("no_conn")
            else -> L.f("updated", stamp)
        }

        content.removeAllViews()
        when {
            items.isNotEmpty() -> {
                items.forEachIndexed { i, h -> content.addView(card(h, i == 0), spaced()) }
                content.addView(mono(10.5f, p.fg3).apply {
                    text = L.t("h_source")
                    gravity = Gravity.CENTER
                }, spaced())
            }
            loading -> state(L.t("h_loading"), "", false)
            error != null -> state(L.t("h_error"), error ?: "", true)
            else -> state(L.t("h_empty"), L.t("h_empty_s"), true)
        }
    }

    private fun card(h: Hackathon, hero: Boolean): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            val shape = shape(p.surface, if (hero) p.accent else p.line, 14)
            background = RippleDrawable(ColorStateList.valueOf(p.ripple), shape, null)
            isClickable = true
            isFocusable = true
            setOnClickListener { open(h.url) }
        }
        box.addView(mono(11f, p.accent).apply { text = HackStore.whenText(h) })
        box.addView(text(if (hero) 22f else 17f, p.fg, Typeface.create("sans-serif-medium", Typeface.NORMAL)).apply {
            text = h.title
            setPadding(0, dp(8), 0, 0)
        })
        box.addView(mono(11.5f, p.fg2).apply {
            text = listOf(h.dateText, h.place).filter { it.isNotBlank() }.joinToString("  ·  ")
            setPadding(0, dp(10), 0, 0)
        })
        if (h.price.isNotBlank()) box.addView(text(13f, p.fg3, Typeface.SANS_SERIF).apply {
            text = h.price
            setPadding(0, dp(6), 0, 0)
        })
        return box
    }

    /** Loading, empty and error states with the radar animation. */
    private fun state(title: String, sub: String, retry: Boolean) {
        val radar = LottieAnimationView(this).apply {
            setAnimation(R.raw.radar)
            repeatCount = LottieDrawable.INFINITE
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            // Respect the system "remove animations" setting with a still frame.
            if (ValueAnimator.areAnimatorsEnabled()) playAnimation() else progress = 0.15f
        }
        content.addView(radar, LinearLayout.LayoutParams(dp(160), dp(160)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dp(48)
        })
        content.addView(text(18f, p.fg, Typeface.create("sans-serif-medium", Typeface.NORMAL)).apply {
            text = title
            gravity = Gravity.CENTER
        }, spaced(20))
        if (sub.isNotBlank()) content.addView(text(14f, p.fg2, Typeface.SANS_SERIF).apply {
            text = sub
            gravity = Gravity.CENTER
        }, spaced(8))
        if (retry) content.addView(mono(12.5f, Color.WHITE).apply {
            text = L.t("retry")
            gravity = Gravity.CENTER
            background = RippleDrawable(ColorStateList.valueOf(p.ripple), shape(p.accent, null, 10), null)
            isClickable = true
            isFocusable = true
            setOnClickListener { refresh() }
        }, LinearLayout.LayoutParams(dp(180), dp(48)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dp(24)
        })
    }

    private fun open(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            Toast.makeText(this, url, Toast.LENGTH_LONG).show()
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

    private fun spaced(top: Int = 12) = LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(top) }

    private fun shape(fill: Int, stroke: Int?, radius: Int) = GradientDrawable().apply {
        setColor(fill)
        if (stroke != null) setStroke(dp(1), stroke)
        cornerRadius = dp(radius).toFloat()
    }

    private fun text(size: Float, color: Int, tf: Typeface) = TextView(this).apply {
        textSize = size
        setTextColor(color)
        typeface = tf
        includeFontPadding = false
    }

    private fun mono(size: Float, color: Int) = text(size, color, tfMono).apply {
        isAllCaps = true
        letterSpacing = 0.04f
    }

    private fun iconButton(res: Int, label: String, onClick: () -> Unit) = FrameLayout(this).apply {
        background = RippleDrawable(ColorStateList.valueOf(p.ripple), null, ColorDrawable(Color.WHITE))
        isClickable = true
        isFocusable = true
        contentDescription = label
        setOnClickListener { onClick() }
        addView(ImageView(context).apply {
            setImageResource(res)
            imageTintList = ColorStateList.valueOf(p.fg)
        }, FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
    }
}
