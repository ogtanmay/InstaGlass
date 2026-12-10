package com.maciasdxv.igglass

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings as AndroidSettings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.WeakHashMap
import kotlin.math.roundToInt

/**
 * Menú de ajustes in-app estilo InstaEclipse con cristal líquido (iOS 26),
 * abierto al mantener pulsada la pestaña Explore (`search_tab`) dentro de Instagram.
 *
 * Permite ajustar todos los parámetros en vivo sin root ni salir de Instagram,
 * sincronizando los cambios tanto en la caché local de Instagram como con la
 * app compañera mediante [ModulePrefs].
 */
@SuppressLint("ViewConstructor")
internal class InAppSettingsOverlay private constructor(
    private val activity: Activity,
    private val hostRoot: ViewGroup,
) : FrameLayout(activity) {

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density
    private fun dpx(v: Float) = (v * density).roundToInt()

    private var activeSection = Settings.Section.CAPSULE
    private val card: LinearLayout
    private val glass: GlassSurfaceDrawable
    private val tabsRow: LinearLayout
    private val rowsContainer: LinearLayout
    private val scrollView: ScrollView
    private val tabPills = HashMap<Settings.Section, TextView>()
    private var confirmResetArmed = false
    private var resetBtn: TextView? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val disarmResetRunnable = Runnable {
        confirmResetArmed = false
        resetBtn?.text = "Reset defaults"
    }

    private val isDark: Boolean
        get() = (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    private val themeColor: Int
        get() = if (isDark) 0xFF0C1014.toInt() else Color.WHITE

    private val fgColor: Int
        get() = if (isDark) Color.WHITE else 0xFF111315.toInt()

    private val mutedColor: Int
        get() = if (isDark) 0xFFA5ABB4.toInt() else 0xFF5C6066.toInt()

    private val accentColor: Int
        get() = 0xFFE1306C.toInt()

    private val preDraw = ViewTreeObserver.OnPreDrawListener {
        safe("actualizar vidrio menú in-app") {
            glass.updateBackdrop()
            glass.invalidateSelf()
        }
        true
    }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        setBackgroundColor(Color.argb(120, 0, 0, 0))
        setOnClickListener { dismiss() }

        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels
        val cardW = minOf(dpx(396f), screenW - dpx(24f))
        val maxCardH = (screenH * 0.78f).roundToInt()

        card = object : LinearLayout(activity) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val cappedH = MeasureSpec.makeMeasureSpec(maxCardH, MeasureSpec.AT_MOST)
                super.onMeasure(widthMeasureSpec, cappedH)
            }
        }.apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            elevation = dp(22f)
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(24f))
                }
            }
        }

        glass = GlassSurfaceDrawable(
            host = card,
            sources = { backdropSources() },
            themeColor = { themeColor },
            topCornersOnly = false,
            cornerRadiusDp = { 24f },
            drawShadow = true,
        )
        card.background = glass

        // ---- Encabezado ----
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpx(18f), dpx(16f), dpx(14f), dpx(10f))
        }
        val titleCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }
        titleCol.addView(TextView(activity).apply {
            text = "InstaGlass"
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, 700, false)
            setTextColor(fgColor)
        })
        titleCol.addView(TextView(activity).apply {
            text = "In-app menu · Long-press Explore"
            textSize = 11.5f
            setTextColor(mutedColor)
        })
        header.addView(titleCol, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

        header.addView(chipButton("App") { openCompanionApp() }, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            rightMargin = dpx(8f)
        })
        header.addView(chipButton("✕") { dismiss() })
        card.addView(header, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        // ---- Selector de secciones ----
        tabsRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dpx(14f), dpx(2f), dpx(14f), dpx(10f))
        }
        val tabsScroll = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(tabsRow, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        }
        Settings.Section.entries.forEach { section ->
            val pill = TextView(activity).apply {
                text = section.title
                textSize = 12.5f
                typeface = Typeface.create(Typeface.DEFAULT, 600, false)
                setPadding(dpx(12f), dpx(6f), dpx(12f), dpx(6f))
                setOnClickListener { selectSection(section) }
            }
            tabPills[section] = pill
            tabsRow.addView(pill, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                rightMargin = dpx(6f)
            })
        }
        card.addView(tabsScroll, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        card.addView(dividerView(), LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 1))

        // ---- Lista de ajustes ----
        rowsContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpx(16f), dpx(8f), dpx(16f), dpx(10f))
        }
        scrollView = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            addView(rowsContainer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        card.addView(scrollView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        card.addView(dividerView(), LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 1))

        // ---- Pie con acciones rápidas ----
        val footer = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpx(14f), dpx(10f), dpx(14f), dpx(12f))
        }
        val reset = TextView(activity).apply {
            text = "Reset defaults"
            textSize = 12.5f
            typeface = Typeface.create(Typeface.DEFAULT, 600, false)
            setTextColor(0xFFFF453A.toInt())
            setPadding(dpx(10f), dpx(7f), dpx(10f), dpx(7f))
            setOnClickListener { handleResetTap() }
        }
        resetBtn = reset
        footer.addView(reset)
        footer.addView(View(activity), LinearLayout.LayoutParams(0, 1, 1f))

        footer.addView(chipButton("App Info") { openInstagramAppInfo() }, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            rightMargin = dpx(8f)
        })
        val doneBtn = TextView(activity).apply {
            text = "Done"
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, 600, false)
            setTextColor(Color.WHITE)
            setPadding(dpx(16f), dpx(7f), dpx(16f), dpx(7f))
            background = GradientDrawable().apply {
                cornerRadius = dp(999f)
                setColor(accentColor)
            }
            setOnClickListener { dismiss() }
        }
        footer.addView(doneBtn)
        card.addView(footer, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        addView(card, LayoutParams(cardW, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        selectSection(activeSection)
    }

    private fun backdropSources(): List<View> {
        val list = ArrayList<View>(hostRoot.childCount)
        for (i in 0 until hostRoot.childCount) {
            val child = hostRoot.getChildAt(i) ?: continue
            if (child !== this && child.visibility == VISIBLE) list += child
        }
        return list
    }

    private fun selectSection(section: Settings.Section) {
        activeSection = section
        tabPills.forEach { (sec, pill) ->
            val selected = sec == section
            pill.setTextColor(if (selected) Color.WHITE else fgColor)
            pill.background = GradientDrawable().apply {
                cornerRadius = dp(999f)
                setColor(
                    when {
                        selected -> accentColor
                        isDark -> Color.argb(26, 255, 255, 255)
                        else -> Color.argb(18, 0, 0, 0)
                    },
                )
            }
        }
        rebuildRows()
        scrollView.scrollTo(0, 0)
    }

    private fun rebuildRows() {
        rowsContainer.removeAllViews()
        val items = Settings.all.filter { it.section == activeSection }
        items.forEachIndexed { idx, setting ->
            if (idx > 0) {
                rowsContainer.addView(
                    dividerView(),
                    LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 1).apply {
                        topMargin = dpx(4f)
                        bottomMargin = dpx(4f)
                    },
                )
            }
            when (setting) {
                is Settings.Bool -> rowsContainer.addView(buildBoolRow(setting))
                is Settings.Number -> rowsContainer.addView(buildNumberRow(setting))
            }
        }
    }

    private fun buildBoolRow(setting: Settings.Bool): View {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpx(2f), dpx(8f), dpx(2f), dpx(8f))
        }
        val textCol = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        textCol.addView(TextView(activity).apply {
            text = setting.title
            textSize = 14.5f
            typeface = Typeface.create(Typeface.DEFAULT, 500, false)
            setTextColor(fgColor)
        })
        Settings.formatSummary(setting)?.let { sum ->
            textCol.addView(TextView(activity).apply {
                text = sum
                textSize = 11.5f
                setTextColor(mutedColor)
                setPadding(0, dpx(2f), dpx(8f), 0)
            })
        }
        row.addView(textCol, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

        @SuppressLint("UseSwitchCompatOrMaterialCode")
        val sw = Switch(activity).apply {
            isChecked = setting.field.get()
            thumbTintList = ColorStateList.valueOf(Color.WHITE)
            trackTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(accentColor, if (isDark) Color.argb(80, 255, 255, 255) else Color.argb(60, 0, 0, 0)),
            )
            setOnCheckedChangeListener { _, isChecked ->
                ModulePrefs.saveFromInApp(activity, setting, isChecked)
                notifyLiveChanged()
            }
        }
        row.setOnClickListener { sw.toggle() }
        row.addView(sw)
        return row
    }

    private fun buildNumberRow(setting: Settings.Number): View {
        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpx(2f), dpx(8f), dpx(2f), dpx(6f))
        }
        val top = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(TextView(activity).apply {
            text = setting.title
            textSize = 14.5f
            typeface = Typeface.create(Typeface.DEFAULT, 500, false)
            setTextColor(fgColor)
        }, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

        val valueLabel = TextView(activity).apply {
            text = Settings.formatValue(setting.field.get(), setting.unit)
            textSize = 13.5f
            typeface = Typeface.create(Typeface.DEFAULT, 600, false)
            setTextColor(accentColor)
        }
        val resetRowBtn = TextView(activity).apply {
            text = "Reset"
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, 600, false)
            setTextColor(mutedColor)
            setPadding(dpx(10f), dpx(2f), dpx(2f), dpx(2f))
            visibility = if (setting.field.get() != setting.default) VISIBLE else GONE
        }
        top.addView(valueLabel)
        top.addView(resetRowBtn)
        col.addView(top)

        Settings.formatSummary(setting)?.let { sum ->
            col.addView(TextView(activity).apply {
                text = sum
                textSize = 11.5f
                setTextColor(mutedColor)
                setPadding(0, dpx(2f), 0, dpx(4f))
            })
        }

        val steps = 1000
        fun toProgress(v: Float): Int =
            (((v - setting.min) / (setting.max - setting.min)).coerceIn(0f, 1f) * steps).roundToInt()

        fun fromProgress(p: Int): Float =
            setting.min + (p.toFloat() / steps) * (setting.max - setting.min)

        val seek = SeekBar(activity).apply {
            max = steps
            progress = toProgress(setting.field.get())
            progressTintList = ColorStateList.valueOf(accentColor)
            thumbTintList = ColorStateList.valueOf(accentColor)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val v = fromProgress(progress)
                    setting.field.set(v)
                    Settings.touch()
                    valueLabel.text = Settings.formatValue(v, setting.unit)
                    resetRowBtn.visibility = if (v != setting.default) VISIBLE else GONE
                    notifyLiveChanged()
                }

                override fun onStartTrackingTouch(sb: SeekBar?) = Unit

                override fun onStopTrackingTouch(sb: SeekBar?) {
                    val v = fromProgress(progress)
                    ModulePrefs.saveFromInApp(activity, setting, v)
                    notifyLiveChanged()
                }
            })
        }
        resetRowBtn.setOnClickListener {
            seek.progress = toProgress(setting.default)
            valueLabel.text = Settings.formatValue(setting.default, setting.unit)
            resetRowBtn.visibility = GONE
            ModulePrefs.saveFromInApp(activity, setting, setting.default)
            notifyLiveChanged()
        }
        col.addView(seek, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dpx(4f)
        })
        return col
    }

    private fun handleResetTap() {
        if (!confirmResetArmed) {
            confirmResetArmed = true
            resetBtn?.text = "Tap again to reset"
            mainHandler.removeCallbacks(disarmResetRunnable)
            mainHandler.postDelayed(disarmResetRunnable, 3000L)
            return
        }
        mainHandler.removeCallbacks(disarmResetRunnable)
        confirmResetArmed = false
        resetBtn?.text = "Reset defaults"
        ModulePrefs.resetFromInApp(activity)
        rebuildRows()
        notifyLiveChanged()
        Toast.makeText(activity, "Defaults restored", Toast.LENGTH_SHORT).show()
    }

    private fun notifyLiveChanged() {
        hostRoot.requestLayout()
        hostRoot.invalidate()
        activity.window?.decorView?.let { decor ->
            decor.invalidate()
            val barId = activity.resources.getIdentifier("tab_bar", "id", activity.packageName)
            if (barId != 0) decor.findViewById<View>(barId)?.invalidate()
            val railId = activity.resources.getIdentifier("ls_nav_bar", "id", activity.packageName)
            if (railId != 0) decor.findViewById<View>(railId)?.invalidate()
        }
    }

    private fun openCompanionApp() {
        val intent = activity.packageManager.getLaunchIntentForPackage(BuildConfig.APPLICATION_ID)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { activity.startActivity(intent) }
                .onFailure { Toast.makeText(activity, "Couldn't open InstaGlass app", Toast.LENGTH_SHORT).show() }
        } else {
            Toast.makeText(activity, "Running in standalone patched mode (companion app not installed)", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openInstagramAppInfo() {
        val intent = Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${activity.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            activity.startActivity(intent)
            Toast.makeText(activity, "Tap Force stop, then reopen Instagram", Toast.LENGTH_LONG).show()
        }.onFailure {
            Toast.makeText(activity, "Open Android Settings > Apps > Instagram to force-stop", Toast.LENGTH_SHORT).show()
        }
    }

    private fun chipButton(label: String, onClick: () -> Unit): TextView = TextView(activity).apply {
        text = label
        textSize = 12.5f
        typeface = Typeface.create(Typeface.DEFAULT, 600, false)
        setTextColor(fgColor)
        setPadding(dpx(11f), dpx(6f), dpx(11f), dpx(6f))
        background = GradientDrawable().apply {
            cornerRadius = dp(999f)
            setColor(if (isDark) Color.argb(30, 255, 255, 255) else Color.argb(18, 0, 0, 0))
        }
        setOnClickListener { onClick() }
    }

    private fun dividerView(): View = View(activity).apply {
        setBackgroundColor(if (isDark) Color.argb(26, 255, 255, 255) else Color.argb(22, 0, 0, 0))
    }

    fun showAnimated() {
        if (parent == null) {
            hostRoot.addView(this, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
        requestFocus()
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        alpha = 0f
        card.scaleX = 0.94f
        card.scaleY = 0.94f
        animate().alpha(1f).setDuration(180L).start()
        card.animate().scaleX(1f).scaleY(1f).setDuration(200L).start()
    }

    fun dismiss() {
        mainHandler.removeCallbacks(disarmResetRunnable)
        activeOverlays.remove(activity)
        animate().alpha(0f).setDuration(150L).withEndAction {
            safe("cerrar menú in-app") {
                (parent as? ViewGroup)?.removeView(this)
            }
        }.start()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnPreDrawListener(preDraw)
    }

    override fun onDetachedFromWindow() {
        mainHandler.removeCallbacks(disarmResetRunnable)
        viewTreeObserver.removeOnPreDrawListener(preDraw)
        activeOverlays.remove(activity)
        super.onDetachedFromWindow()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
            dismiss()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    companion object {
        private val activeOverlays = WeakHashMap<Activity, InAppSettingsOverlay>()

        fun showFromView(view: View) {
            val activity = findActivity(view.context) ?: return
            show(activity)
        }

        fun show(activity: Activity) {
            val existing = activeOverlays[activity]
            if (existing != null && existing.isAttachedToWindow) {
                existing.bringToFront()
                return
            }
            val decor = activity.window?.decorView as? ViewGroup ?: return
            val root = (decor.findViewById<View>(android.R.id.content) as? ViewGroup) ?: decor
            val overlay = InAppSettingsOverlay(activity, root)
            activeOverlays[activity] = overlay
            overlay.showAnimated()
        }

        private fun findActivity(context: Context): Activity? {
            var ctx: Context? = context
            while (ctx is ContextWrapper) {
                if (ctx is Activity) return ctx
                ctx = ctx.baseContext
            }
            return null
        }
    }
}
