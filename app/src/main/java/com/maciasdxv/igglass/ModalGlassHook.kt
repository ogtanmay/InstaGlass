package com.maciasdxv.igglass

import android.app.Activity
import android.app.Dialog
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import android.widget.PopupWindow
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedHelpers
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import kotlin.math.roundToInt

/**
 * Decora modales, diálogos, menús emergentes y hojas inferiores de Instagram
 * con el vidrio líquido de [GlassSurfaceDrawable], desenfoque detrás de ventana
 * (Android 12+) y bordes especulares suaves.
 *
 * Captura en coordenadas de pantalla el contenido real detrás de popups y
 * diálogos para que la refracción de lente y la transparencia se mantengan
 * nítidas sin bordes cuadrados ni fondos blancos opacos internos.
 */
internal object ModalGlassHook {

    private const val IG_PACKAGE = "com.instagram.android"

    private val decoratedViews = WeakHashMap<View, GlassSurfaceDrawable>()
    private val watchedWindows = WeakHashMap<View, Unit>()
    private var currentActivityRef: WeakReference<Activity>? = null

    fun install() {
        hookDialogs()
        hookPopupWindows()
    }

    /** Llamado desde [HookEntry] / [TabBarGlass] para vigilar hojas inferiores y la Activity activa. */
    fun attachToActivity(activity: Activity) {
        currentActivityRef = WeakReference(activity)
        if (Config.isOff || !GlassParams.MODAL_GLASS) return
        val decor = activity.window?.decorView ?: return
        if (watchedWindows.containsKey(decor)) return
        watchedWindows[decor] = Unit

        val observer = decor.viewTreeObserver
        val listener = ViewTreeObserver.OnGlobalLayoutListener {
            safe("vigilar hojas inferiores") { scanSheets(decor) }
        }
        observer.addOnGlobalLayoutListener(listener)
        decor.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) {
                watchedWindows.remove(decor)
                val vto = if (observer.isAlive) observer else decor.viewTreeObserver
                vto.removeOnGlobalLayoutListener(listener)
                v.removeOnAttachStateChangeListener(this)
            }
        })
    }

    private fun hookDialogs() {
        XposedHelpers.findAndHookMethod(
            Dialog::class.java,
            "onStart",
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (Config.isOff || !GlassParams.MODAL_GLASS) return
                    val dialog = param.thisObject as? Dialog ?: return
                    safe("decorar diálogo") { decorateDialog(dialog) }
                }
            },
        )
    }

    private fun hookPopupWindows() {
        XposedHelpers.findAndHookMethod(
            PopupWindow::class.java,
            "showAtLocation",
            View::class.java,
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    if (Config.isOff || !GlassParams.MODAL_GLASS) return
                    val popup = param.thisObject as? PopupWindow ?: return
                    safe("preparar popup showAtLocation") { preparePopupWindow(popup) }
                }

                override fun afterHookedMethod(param: MethodHookParam) {
                    if (Config.isOff || !GlassParams.MODAL_GLASS) return
                    val popup = param.thisObject as? PopupWindow ?: return
                    val anchor = param.args[0] as? View
                    safe("decorar popup showAtLocation") { decoratePopup(popup, anchor) }
                }
            },
        )
        XposedHelpers.findAndHookMethod(
            PopupWindow::class.java,
            "showAsDropDown",
            View::class.java,
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    if (Config.isOff || !GlassParams.MODAL_GLASS) return
                    val popup = param.thisObject as? PopupWindow ?: return
                    safe("preparar popup showAsDropDown") { preparePopupWindow(popup) }
                }

                override fun afterHookedMethod(param: MethodHookParam) {
                    if (Config.isOff || !GlassParams.MODAL_GLASS) return
                    val popup = param.thisObject as? PopupWindow ?: return
                    val anchor = param.args[0] as? View
                    safe("decorar popup showAsDropDown") { decoratePopup(popup, anchor) }
                }
            },
        )
    }

    private fun preparePopupWindow(popup: PopupWindow) {
        val content = popup.contentView ?: return
        if (content.javaClass.name.contains("ContextMenuOverlay")) return
        popup.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        popup.elevation = 0f
    }

    private fun decorateDialog(dialog: Dialog) {
        val window = dialog.window ?: return
        applyWindowBlur(window)
        val decor = window.decorView as? ViewGroup ?: return
        val content = decor.findViewById<ViewGroup>(android.R.id.content) ?: decor
        decor.post {
            safe("aplicar vidrio al diálogo") {
                val card = findCardContainer(content) ?: return@safe
                decorateContainer(
                    target = card,
                    topCornersOnly = false,
                    stripChildren = true,
                    sources = { resolveDialogBackdropSources(decor, card) },
                )
            }
        }
    }

    private fun decoratePopup(popup: PopupWindow, anchor: View?) {
        val content = popup.contentView ?: return
        if (content.javaClass.name.contains("ContextMenuOverlay")) return
        popup.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        content.post {
            safe("aplicar vidrio al popup") {
                if (!content.isAttachedToWindow) return@safe
                val target = (content as? ViewGroup)?.let { findPopupPanel(it) } ?: content
                decorateContainer(
                    target = target,
                    topCornersOnly = false,
                    stripChildren = true,
                    sources = { resolvePopupBackdropSources(anchor, target) },
                )
            }
        }
    }

    private fun scanSheets(decor: View) {
        if (Config.isOff || !GlassParams.MODAL_GLASS) return
        for (name in SHEET_CONTAINER_IDS) {
            val id = decor.resources.getIdentifier(name, "id", IG_PACKAGE)
            if (id == 0) continue
            val sheet = decor.findViewById<View>(id) ?: continue
            if (!sheet.isShown || sheet.height <= 0) continue
            if (decoratedViews.containsKey(sheet) || hasDecoratedAncestor(sheet)) continue
            decorateContainer(
                target = sheet,
                topCornersOnly = true,
                stripChildren = false,
                sources = { siblingSources(sheet) },
            )
        }
    }

    private fun decorateContainer(
        target: View,
        topCornersOnly: Boolean,
        stripChildren: Boolean,
        sources: () -> List<View>,
    ) {
        if (decoratedViews.containsKey(target) || hasDecoratedAncestor(target)) return
        val density = target.resources.displayMetrics.density
        val isDark = {
            val night = target.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            night == Configuration.UI_MODE_NIGHT_YES
        }
        val themeColor = { if (isDark()) 0xFF14161A.toInt() else Color.WHITE }

        if (!topCornersOnly) {
            target.clipToOutline = true
            target.elevation = 14f * density
            target.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    val maxR = minOf(view.width, view.height) / 2f
                    val r = (GlassParams.MENU_CORNER_RADIUS_DP * density).coerceIn(0f, maxR)
                    outline.setRoundRect(0, 0, view.width, view.height, r)
                }
            }
        }
        if (stripChildren) {
            stripOpaqueChildBackgrounds(target)
        }

        val glass = GlassSurfaceDrawable(
            host = target,
            sources = sources,
            themeColor = themeColor,
            topCornersOnly = topCornersOnly,
            cornerRadiusDp = {
                if (topCornersOnly) maxOf(GlassParams.MENU_CORNER_RADIUS_DP, 26f)
                else GlassParams.MENU_CORNER_RADIUS_DP
            },
            drawShadow = false,
        )
        decoratedViews[target] = glass
        target.background = glass

        val observer = target.viewTreeObserver
        val preDraw = ViewTreeObserver.OnPreDrawListener {
            safe("actualizar vidrio modal") {
                if (GlassParams.MODAL_GLASS && target.isShown) {
                    if (target.background !== glass) target.background = glass
                    if (stripChildren) stripOpaqueChildBackgrounds(target)
                    glass.updateBackdrop()
                }
            }
            true
        }
        observer.addOnPreDrawListener(preDraw)
        target.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) {
                decoratedViews.remove(target)
                val vto = if (observer.isAlive) observer else target.viewTreeObserver
                vto.removeOnPreDrawListener(preDraw)
                v.removeOnAttachStateChangeListener(this)
            }
        })
    }

    private fun resolvePopupBackdropSources(anchor: View?, target: View): List<View> {
        val list = ArrayList<View>(2)
        val anchorRoot = anchor?.rootView
        if (anchorRoot != null && anchorRoot.isShown && anchorRoot.windowToken != target.windowToken) {
            list += anchorRoot
        }
        val actDecor = currentActivityRef?.get()?.window?.decorView
        if (actDecor != null && actDecor.isShown && actDecor !== anchorRoot && actDecor.windowToken != target.windowToken) {
            list += actDecor
        }
        return list
    }

    private fun resolveDialogBackdropSources(dialogDecor: ViewGroup, card: View): List<View> {
        val list = ArrayList<View>(4)
        val actDecor = currentActivityRef?.get()?.window?.decorView
        if (actDecor != null && actDecor.isShown && actDecor.windowToken != card.windowToken) {
            list += actDecor
        }
        // Hermanos detrás de la tarjeta dentro del propio diálogo (p. ej. backdrop peek-and-pop).
        var cur: View = card
        while (cur.parent is ViewGroup && cur.parent !== dialogDecor) {
            val parent = cur.parent as ViewGroup
            val idx = parent.indexOfChild(cur)
            for (i in 0 until idx) {
                val sib = parent.getChildAt(i) ?: continue
                if (sib.visibility == View.VISIBLE && sib.isShown) list += sib
            }
            cur = parent
        }
        val topIdx = dialogDecor.indexOfChild(cur)
        for (i in 0 until topIdx) {
            val sib = dialogDecor.getChildAt(i) ?: continue
            if (sib.visibility == View.VISIBLE && sib.isShown) list += sib
        }
        return list
    }

    private fun stripOpaqueChildBackgrounds(view: View, depth: Int = 0) {
        if (depth > 0) {
            val bg = view.background
            val cls = view.javaClass.name
            val interactive = view.isClickable || view.isFocusable
            if (bg != null && (!interactive || bg is ColorDrawable) && isSolidPanelDrawable(bg)) {
                view.background = null
            }
            if (cls.contains("CardView")) {
                runCatching {
                    view.javaClass.getMethod("setCardBackgroundColor", Int::class.javaPrimitiveType)
                        .invoke(view, Color.TRANSPARENT)
                    view.javaClass.getMethod("setCardElevation", Float::class.javaPrimitiveType)
                        .invoke(view, 0f)
                }
            }
        }
        if (view is ViewGroup && depth < 5) {
            for (i in 0 until view.childCount) {
                view.getChildAt(i)?.let { stripOpaqueChildBackgrounds(it, depth + 1) }
            }
        }
    }

    private fun isSolidPanelDrawable(bg: Drawable): Boolean = when (bg) {
        is ColorDrawable -> Color.alpha(bg.color) > 40
        is GradientDrawable -> true
        else -> false
    }

    private fun applyWindowBlur(window: Window) {
        try {
            val density = window.decorView.resources.displayMetrics.density
            val blurPx = (GlassParams.MENU_BLUR_DP * density).roundToInt().coerceIn(0, 120)
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply {
                blurBehindRadius = blurPx
            }
            window.setBackgroundBlurRadius(blurPx)
        } catch (t: Throwable) {
            GlassLog.w("blur de ventana no disponible en este diálogo", t)
        }
    }

    private fun findPopupPanel(root: ViewGroup): View {
        var cur: View = root
        while (cur is ViewGroup && cur.background == null && cur.childCount == 1) {
            val only = cur.getChildAt(0) as? ViewGroup ?: break
            cur = only
        }
        return cur
    }

    private fun findCardContainer(root: ViewGroup): View? {
        if (root.background != null && root.width > 0 && root.height > 0) return root
        for (i in 0 until root.childCount) {
            val child = root.getChildAt(i) as? ViewGroup ?: continue
            if (child.isShown && child.background != null) return child
            findCardContainer(child)?.let { return it }
        }
        return if (root.childCount == 1) root.getChildAt(0) as? ViewGroup ?: root else root
    }

    private fun siblingSources(target: View): List<View> {
        val parent = target.parent as? ViewGroup ?: return emptyList()
        val idx = parent.indexOfChild(target)
        if (idx <= 0) return emptyList()
        return (0 until idx).mapNotNull { parent.getChildAt(it) }
            .filter { it.visibility == View.VISIBLE }
    }

    private fun hasDecoratedAncestor(view: View): Boolean {
        var p = view.parent
        while (p is View) {
            if (decoratedViews.containsKey(p)) return true
            p = p.parent
        }
        return false
    }

    private val SHEET_CONTAINER_IDS = listOf(
        "bottom_sheet_container",
        "layout_container_bottom_sheet",
        "igds_bottom_sheet_container",
    )
}
