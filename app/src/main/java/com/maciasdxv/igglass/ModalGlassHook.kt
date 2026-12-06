package com.maciasdxv.igglass

import android.app.Activity
import android.app.Dialog
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import android.widget.PopupWindow
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedHelpers
import java.util.WeakHashMap
import kotlin.math.roundToInt

/**
 * Decora modales, diálogos, menús emergentes y hojas inferiores de Instagram
 * con el vidrio líquido de [GlassSurfaceDrawable], desenfoque detrás de ventana
 * (Android 12+) y bordes especulares suaves.
 *
 * Previene la anidación vidrio-sobre-vidrio comprobando si un ancestro ya fue
 * decorado.
 */
internal object ModalGlassHook {

    private const val IG_PACKAGE = "com.instagram.android"

    private val decoratedViews = WeakHashMap<View, GlassSurfaceDrawable>()
    private val watchedWindows = WeakHashMap<View, Unit>()

    fun install() {
        hookDialogs()
        hookPopupWindows()
    }

    /** Llamado desde [HookEntry] / [TabBarGlass] para vigilar hojas inferiores dentro de la Activity. */
    fun attachToActivity(activity: Activity) {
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
                    safe("decorar popup showAtLocation") { decoratePopup(popup) }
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
                    safe("decorar popup showAsDropDown") { decoratePopup(popup) }
                }
            },
        )
    }

    private fun decorateDialog(dialog: Dialog) {
        val window = dialog.window ?: return
        applyWindowBlur(window)
        val decor = window.decorView as? ViewGroup ?: return
        val content = decor.findViewById<ViewGroup>(android.R.id.content) ?: decor
        decor.post {
            safe("aplicar vidrio al diálogo") {
                val card = findCardContainer(content) ?: return@safe
                decorateContainer(card, topCornersOnly = false, sources = { emptyList() })
            }
        }
    }

    private fun decoratePopup(popup: PopupWindow) {
        val content = popup.contentView ?: return
        if (content.javaClass.name.contains("ContextMenuOverlay")) return
        popup.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        val target = (content as? ViewGroup)?.let { findCardContainer(it) } ?: content
        decorateContainer(target, topCornersOnly = false, sources = { emptyList() })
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
                sources = { siblingSources(sheet) },
            )
        }
    }

    private fun decorateContainer(
        target: View,
        topCornersOnly: Boolean,
        sources: () -> List<View>,
    ) {
        if (decoratedViews.containsKey(target) || hasDecoratedAncestor(target)) return
        val isDark = {
            val night = target.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            night == Configuration.UI_MODE_NIGHT_YES
        }
        val themeColor = { if (isDark()) 0xFF14161A.toInt() else Color.WHITE }
        val glass = GlassSurfaceDrawable(
            host = target,
            sources = sources,
            themeColor = themeColor,
            topCornersOnly = topCornersOnly,
            cornerRadiusDp = {
                if (topCornersOnly) maxOf(GlassParams.MENU_CORNER_RADIUS_DP, 26f)
                else GlassParams.MENU_CORNER_RADIUS_DP
            },
            drawShadow = !topCornersOnly,
        )
        decoratedViews[target] = glass
        target.background = glass

        val observer = target.viewTreeObserver
        val preDraw = ViewTreeObserver.OnPreDrawListener {
            safe("actualizar vidrio modal") {
                if (GlassParams.MODAL_GLASS && target.isShown) {
                    if (target.background !== glass) target.background = glass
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

    private fun findCardContainer(root: ViewGroup): View? {
        if (root.background != null && root.width > 0 && root.height > 0) return root
        for (i in 0 until root.childCount) {
            val child = root.getChildAt(i) ?: continue
            if (child.isShown && child.background != null) return child
            if (child is ViewGroup) {
                findCardContainer(child)?.let { return it }
            }
        }
        return if (root.childCount == 1) root.getChildAt(0) else root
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
