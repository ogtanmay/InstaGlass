package com.maciasdxv.igglass

import android.content.res.Configuration
import android.graphics.Color
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import java.util.WeakHashMap

/**
 * Barra lateral de Instagram en tablets y ventanas anchas (`ls_nav_bar`).
 *
 * Instagram oculta `tab_bar` y pone las mismas pestañas (`feed_tab`,
 * `clips_tab`...) en una columna vertical a la izquierda, con el contenido a
 * su derecha. Aquí la barra conserva su columna: solo se le pone de fondo una
 * cápsula de vidrio vertical y encima la píldora, que viaja en Y con la misma
 * física que en la barra inferior.
 */
internal object RailGlass {

    /** Barras laterales ya modificadas. Débil: no retiene vistas de Activities muertas. */
    private val installed = WeakHashMap<View, Unit>()

    /** Instala el vidrio en [rail] si aún no lo tiene. Se puede llamar en cada layout. */
    fun attach(rail: ViewGroup) {
        if (!GlassParams.RAIL_GLASS || installed.containsKey(rail)) return
        val tabs = (0 until rail.childCount).mapNotNull { rail.getChildAt(it) }
            .filter { it.visibility == View.VISIBLE }
        if (tabs.size < 2) return
        installed[rail] = Unit
        Installation(rail, tabs).install()
    }

    private class Installation(private val rail: ViewGroup, private val tabs: List<View>) {

        private val density = rail.resources.displayMetrics.density
        private fun dp(value: Float) = value * density

        private var themeColor = backgroundColor(rail.background)
            ?: (rail.parent as? View)?.background?.let(::backgroundColor)
            ?: defaultThemeColor()

        private lateinit var pill: GlassPillDrawable
        private var capsule: CapsuleGlassDrawable? = null
        private var windowObserver: ViewTreeObserver? = null

        /** Crecer, brillo y seguir al dedo, en vertical. */
        private val press = BarPressEffect(rail, vertical = true)
        /** La columna que contiene la barra (`ls_vertical_nav_bar_stub`): aloja la capa de arrastre. */
        private val wrapper = rail.parent as? FrameLayout
        private var dragView: PillDragView? = null

        private val preDraw = ViewTreeObserver.OnPreDrawListener {
            safe("frame barra lateral") { onPreDraw() }
            true
        }

        private val layoutListener = View.OnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            safe("layout barra lateral") {
                pill.setBounds(0, 0, v.width, v.height)
                pill.control.stepDp = tabStepPx() / density
                pill.invalidateSelf()
            }
        }

        fun install() {
            pill = GlassPillDrawable(rail, tabs, selectedIndex() ?: 0, { themeColor }, vertical = true)
            pill.control.stepDp = tabStepPx() / density
            pill.setBounds(0, 0, rail.width, rail.height)
            rail.overlay.add(pill)
            pill.enableOffThread()
            press.onRenderThreadRelease = pill::followBarRelease
            rail.addOnLayoutChangeListener(layoutListener)

            capsule = CapsuleGlassDrawable(rail, { emptyList() }, { themeColor }, press, ::capsuleShape).also {
                rail.background = it
            }
            if (GlassParams.PILL_DRAG && wrapper != null) {
                dragView = PillDragView(
                    rail.context,
                    rail,
                    tabs,
                    pill.control,
                    press,
                    vertical = true,
                    onExploreLongPress = { InAppSettingsOverlay.showFromView(rail) },
                ).also {
                    wrapper.addView(it, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                }
            } else {
                tabs.firstOrNull { LayoutGuard.nameOf(it) == "search_tab" }?.setOnLongClickListener {
                    InAppSettingsOverlay.showFromView(rail)
                    true
                }
            }

            windowObserver = rail.viewTreeObserver
            rail.viewTreeObserver.addOnPreDrawListener(preDraw)
            rail.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit

                override fun onViewDetachedFromWindow(v: View) {
                    safe("desmontar barra lateral") { uninstall() }
                    v.removeOnAttachStateChangeListener(this)
                }
            })
            val names = tabs.map { LayoutGuard.nameOf(it) }
            GlassLog.i(
                "barra lateral instalada (${rail.width}x${rail.height}, ${tabs.size} pestañas: " +
                    "${names.joinToString()}, paso=${tabStepPx()}px, tema=#${Integer.toHexString(themeColor)}, " +
                    "arrastre=${dragView != null}, columna=${rail.parent?.javaClass?.simpleName})",
            )
        }

        private fun uninstall() {
            windowObserver?.takeIf { it.isAlive }?.removeOnPreDrawListener(preDraw)
            rail.removeOnLayoutChangeListener(layoutListener)
            pill.release()
            tabBackgrounds.restore()
            press.stop()
            rail.overlay.remove(pill)
            installed.remove(rail)
            // Igual que en la barra inferior: quitar un hijo dentro de
            // dispatchDetachedFromWindow rompe el recorrido del contenedor; después.
            val drag = dragView ?: return
            Handler(Looper.getMainLooper()).post {
                safe("quitar capa de arrastre lateral") {
                    if (!rail.isAttachedToWindow) (drag.parent as? ViewGroup)?.removeView(drag)
                }
            }
        }

        private var lastSettingsVersion = Settings.version

        private fun onPreDraw() {
            if (!rail.isShown) return
            pill.syncLayer()
            follow()
            val capsule = capsule ?: return
            // Instagram vuelve a poner su fondo al cambiar de tema: recuperar el color y reemplazarlo.
            if (rail.background !== capsule) {
                backgroundColor(rail.background)?.let { themeColor = it }
                rail.background = capsule
            }
            tabBackgrounds.hide()
            if (Settings.version != lastSettingsVersion) {
                lastSettingsVersion = Settings.version
                capsule.invalidateSelf()
                pill.invalidateSelf()
                rail.requestLayout()
                rail.invalidate()
            }
            capsule.updateBackdrop()
        }

        private val tabBackgrounds = TabBackgrounds(tabs)

        /** La cápsula envuelve las pestañas, separada de los lados de la columna. */
        private fun capsuleShape(out: RectF): Boolean {
            val first = tabs.first()
            val last = tabs.last()
            val marginH = dp(GlassParams.RAIL_CAPSULE_MARGIN_H_DP)
            val padV = dp(GlassParams.RAIL_CAPSULE_PADDING_V_DP)
            out.set(
                marginH,
                (first.top - padV).coerceAtLeast(0f),
                rail.width - marginH,
                (last.bottom + padV).coerceAtMost(rail.height.toFloat()),
            )
            return true
        }

        private val follower by lazy {
            PillFollower(rail, pill.control, ::selectedIndex) { "${LayoutGuard.nameOf(tabs[it])} (lateral)" }
        }

        /** Desliza la píldora cuando Instagram cambia de pestaña. Ver [PillFollower]. */
        private fun follow() {
            follower.update()
        }

        private fun selectedIndex(): Int? =
            tabs.indexOfFirst(TabBarGlass::isSelected).takeIf { it >= 0 }

        private fun tabStepPx(): Float =
            if (tabs.size < 2) 0f else tabs[1].top.toFloat() - tabs[0].top

        private fun defaultThemeColor(): Int {
            val night = rail.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            return if (night == Configuration.UI_MODE_NIGHT_YES) Color.BLACK else Color.WHITE
        }
    }

    private fun backgroundColor(background: Any?): Int? =
        (background as? ColorDrawable)?.color?.takeIf { Color.alpha(it) > 0 }
}
