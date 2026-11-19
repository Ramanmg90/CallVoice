package com.example.callvoice

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** رنگ‌های طراحی. سطح‌ها با روشنایی از هم جدا می‌شوند، نه با کادر پررنگ. */
object Palette {
    val BG = Color.parseColor("#0A0F1C")
    val SURFACE = Color.parseColor("#121A2B")
    val SURFACE_HI = Color.parseColor("#1B2539")
    val OUTLINE = Color.parseColor("#26324A")
    val TEXT = Color.parseColor("#E8EEFB")
    val TEXT_DIM = Color.parseColor("#9AA7C4")
    val TEXT_FAINT = Color.parseColor("#6B7896")
    val ACCENT = Color.parseColor("#22D3EE")
    val ON_ACCENT = Color.parseColor("#04222A")
    val OK = Color.parseColor("#34D399")
    val BAD = Color.parseColor("#F87171")
    val WARN = Color.parseColor("#FBBF24")
}

object Fonts {
    val regular: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val bold: Typeface = Typeface.create("sans-serif", Typeface.BOLD)
}

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

fun tint(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha shl 24)

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

/** LayoutParams کوتاه برای LinearLayout. همه‌ی فاصله‌ها بر حسب dp. */
fun Context.lp(
    w: Int = WRAP, h: Int = WRAP, top: Int = 0, bottom: Int = 0,
    start: Int = 0, end: Int = 0, weight: Float = 0f
): LinearLayout.LayoutParams =
    LinearLayout.LayoutParams(w, h, weight).apply {
        topMargin = dp(top)
        bottomMargin = dp(bottom)
        marginStart = dp(start)
        marginEnd = dp(end)
    }

fun Context.shape(
    fill: Int, radius: Int = 0, strokeColor: Int = 0, strokeDp: Int = 0, oval: Boolean = false
): GradientDrawable = GradientDrawable().apply {
    if (oval) setShape(GradientDrawable.OVAL) else cornerRadius = dp(radius).toFloat()
    setColor(fill)
    if (strokeDp > 0) setStroke(dp(strokeDp), strokeColor)
}

/** پس‌زمینه‌ی قابل‌لمس با ریپل هم‌شکلِ خودش. */
fun Context.pressable(
    fill: Int, radius: Int = 0, strokeColor: Int = 0, strokeDp: Int = 0, oval: Boolean = false,
    ripple: Int = tint(Color.WHITE, 40)
): Drawable = RippleDrawable(
    ColorStateList.valueOf(ripple),
    shape(fill, radius, strokeColor, strokeDp, oval),
    shape(Color.WHITE, radius, oval = oval)
)

fun Context.txt(
    s: CharSequence, size: Float, color: Int,
    face: Typeface = Fonts.regular, spacing: Float = 0f
): TextView = TextView(this).apply {
    text = s
    textSize = size
    setTextColor(color)
    typeface = face
    letterSpacing = spacing
}

fun Context.iconView(res: Int, sizeDp: Int, color: Int): ImageView = ImageView(this).apply {
    setImageResource(res)
    imageTintList = ColorStateList.valueOf(color)
    layoutParams = ViewGroup.LayoutParams(dp(sizeDp), dp(sizeDp))
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
}

/** دایره‌ی رنگی با آیکون وسطش. */
fun Context.badge(res: Int, color: Int, sizeDp: Int = 40, iconDp: Int = 20): FrameLayout =
    FrameLayout(this).apply {
        background = shape(tint(color, 34), oval = true)
        addView(
            iconView(res, iconDp, color),
            FrameLayout.LayoutParams(dp(iconDp), dp(iconDp), Gravity.CENTER)
        )
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
    }

fun Context.card(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    background = shape(Palette.SURFACE, 20, Palette.OUTLINE, 1)
    setPadding(dp(18), dp(16), dp(18), dp(18))
}

fun Context.cardTitle(title: String, subtitle: String? = null): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(txt(title, 16f, Palette.TEXT, Fonts.medium))
        if (subtitle != null) {
            addView(txt(subtitle, 13f, Palette.TEXT_DIM), lp(top = 2))
        }
    }

fun Context.pageTitle(title: String, subtitle: String? = null): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(txt(title, 28f, Palette.TEXT, Fonts.bold))
        if (subtitle != null) {
            addView(txt(subtitle, 14f, Palette.TEXT_DIM), lp(top = 4))
        }
    }

/** دکمه‌ی اصلی: پُر، با آیکون و متن. */
fun Context.primaryButton(icon: Int, label: String, onClick: () -> Unit): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        minimumHeight = dp(52)
        background = pressable(Palette.ACCENT, 14, ripple = tint(Color.BLACK, 40))
        setPadding(dp(16), dp(12), dp(16), dp(12))
        addView(iconView(icon, 20, Palette.ON_ACCENT))
        addView(txt(label, 15f, Palette.ON_ACCENT, Fonts.bold), lp(start = 8))
        isClickable = true
        isFocusable = true
        contentDescription = label
        setOnClickListener { onClick() }
    }

/** دکمه‌ی ثانویه: فقط خط دور. */
fun Context.secondaryButton(
    icon: Int, label: String, color: Int = Palette.ACCENT, onClick: () -> Unit
): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER
    minimumHeight = dp(52)
    background = pressable(Color.TRANSPARENT, 14, tint(color, 110), 1, ripple = tint(color, 40))
    setPadding(dp(16), dp(12), dp(16), dp(12))
    addView(iconView(icon, 20, color))
    addView(txt(label, 15f, color, Fonts.medium), lp(start = 8))
    isClickable = true
    isFocusable = true
    contentDescription = label
    setOnClickListener { onClick() }
}

/** ردیف لیستی با آیکون، عنوان، زیرعنوان و یک نمای انتهایی (اختیاری). */
fun Context.listRow(
    icon: Int, color: Int, title: String, subtitle: String?, trailing: View?
): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    addView(badge(icon, color))
    val texts = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        addView(txt(title, 15f, Palette.TEXT, Fonts.medium))
        if (subtitle != null) addView(txt(subtitle, 13f, Palette.TEXT_DIM), lp(top = 1))
    }
    addView(texts, lp(w = 0, weight = 1f, start = 14))
    if (trailing != null) addView(trailing, lp(start = 10))
}

/** حالت خالی: آیکون، عنوان و راهنمای کار بعدی. */
fun Context.emptyState(icon: Int, title: String, hint: String): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(8), dp(20), dp(8), dp(12))
        addView(iconView(icon, 36, Palette.TEXT_FAINT))
        addView(txt(title, 16f, Palette.TEXT, Fonts.medium), lp(top = 12))
        addView(
            txt(hint, 13f, Palette.TEXT_DIM).apply {
                gravity = Gravity.CENTER
                setLineSpacing(0f, 1.15f)
            },
            lp(top = 4)
        )
    }

/** چیپ وضعیت: نقطه‌ی رنگی + متن. */
class StatusChip(ctx: Context) : LinearLayout(ctx) {
    private val dot = View(ctx)
    private val label = ctx.txt("", 13f, Palette.TEXT_DIM, Fonts.medium)

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(ctx.dp(12), ctx.dp(7), ctx.dp(14), ctx.dp(7))
        addView(dot, LinearLayout.LayoutParams(ctx.dp(8), ctx.dp(8)).apply { marginEnd = ctx.dp(8) })
        addView(label)
    }

    fun set(text: String, color: Int) {
        label.text = text
        label.setTextColor(color)
        dot.background = context.shape(color, oval = true)
        background = context.shape(tint(color, 30), 20)
    }
}

/** مقدار وضعیت با آیکون: درست، خطا، هشدار یا خنثی. */
class StatusValue(ctx: Context) : LinearLayout(ctx) {
    enum class Kind { OK, BAD, WARN, IDLE }

    private val icon = ImageView(ctx)
    private val label = ctx.txt("", 14f, Palette.TEXT_DIM, Fonts.medium)
    private var last: Pair<Kind, String>? = null

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(icon, LinearLayout.LayoutParams(ctx.dp(16), ctx.dp(16)).apply { marginEnd = ctx.dp(6) })
        addView(label)
        icon.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun set(kind: Kind, text: String) {
        if (last == Pair(kind, text)) return
        last = Pair(kind, text)
        val color = when (kind) {
            Kind.OK -> Palette.OK
            Kind.BAD -> Palette.BAD
            Kind.WARN -> Palette.WARN
            Kind.IDLE -> Palette.TEXT_DIM
        }
        val res = when (kind) {
            Kind.OK -> R.drawable.ic_check
            Kind.BAD -> R.drawable.ic_x
            Kind.WARN, Kind.IDLE -> R.drawable.ic_info
        }
        icon.setImageResource(res)
        icon.imageTintList = ColorStateList.valueOf(color)
        label.text = text
        label.setTextColor(color)
    }
}

/** ردیف «برچسب ←→ مقدار» در کارت بررسی سیستم. */
fun Context.checkRow(icon: Int, label: String, value: View): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(44)
        addView(iconView(icon, 20, Palette.TEXT_DIM))
        addView(txt(label, 15f, Palette.TEXT), lp(w = 0, weight = 1f, start = 12))
        addView(value)
    }

fun Context.divider(): View = View(this).apply {
    setBackgroundColor(Palette.OUTLINE)
    layoutParams = LinearLayout.LayoutParams(MATCH, 1)
}

fun transparent(): Drawable = ColorDrawable(Color.TRANSPARENT)
