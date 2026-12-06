package com.maciasdxv.igglass

import android.app.Activity
import android.content.res.Configuration
import android.graphics.Rect
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.TextView
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedHelpers
import java.util.WeakHashMap
import kotlin.math.hypot

/**
 * Engancha pulsaciones largas sobre posts del feed y miniaturas de cuadrícula
 * en Instagram (Explore, Perfil, Guardados) para abrir [ContextMenuOverlay]
 * estilo iOS 26 Liquid Glass.
 *
 * Todo se apoya en [Activity.dispatchTouchEvent] y nombres de recurso de
 * Instagram obtenidos por `getIdentifier`, sin depender de clases ofuscadas.
 */
internal object PostContextMenuHook {

    private const val IG_PACKAGE = "com.instagram.android"

    private val trackers = WeakHashMap<Activity, TouchTracker>()

    fun install() {
        XposedHelpers.findAndHookMethod(
            Activity::class.java,
            "dispatchTouchEvent",
            MotionEvent::class.java,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    if (Config.isOff || !GlassParams.CONTEXT_MENU_GLASS) return
                    val activity = param.thisObject as? Activity ?: return
                    val event = param.args[0] as? MotionEvent ?: return
                    safe("menú contextual") {
                        val tracker = trackers.getOrPut(activity) { TouchTracker(activity) }
                        if (tracker.onDispatchTouchEvent(event)) {
                            param.result = true
                        }
                    }
                }
            },
        )
    }

    private class TouchTracker(private val activity: Activity) {

        private val slop = ViewConfiguration.get(activity).scaledTouchSlop.toFloat()
        private val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()

        private var activeOverlay: ContextMenuOverlay? = null
        private var pendingTarget: HitTarget? = null
        private var downRawX = 0f
        private var downRawY = 0f
        private var dragActiveFromLongPress = false

        private val triggerRunnable = Runnable {
            safe("disparar menú contextual") {
                val target = pendingTarget ?: return@safe
                pendingTarget = null
                openOverlay(target)
            }
        }

        fun onDispatchTouchEvent(ev: MotionEvent): Boolean {
            val overlay = activeOverlay
            if (overlay != null && overlay.isAttachedToWindow) {
                if (dragActiveFromLongPress) {
                    overlay.handleExternalTouch(ev.rawX, ev.rawY, ev.actionMasked)
                    if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
                        dragActiveFromLongPress = false
                    }
                    return true
                }
                // Dejar que el overlay procese toques normales mientras está abierto.
                overlay.dispatchTouchEvent(ev)
                return true
            } else if (overlay != null) {
                activeOverlay = null
                dragActiveFromLongPress = false
            }

            val decor = activity.window?.decorView as? ViewGroup ?: return false
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    cancelPending(decor)
                    if (ev.pointerCount == 1) {
                        val hit = findTargetUnder(decor, ev.rawX, ev.rawY)
                        if (hit != null) {
                            pendingTarget = hit
                            downRawX = ev.rawX
                            downRawY = ev.rawY
                            decor.postDelayed(triggerRunnable, longPressTimeout)
                        }
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    if (pendingTarget != null) {
                        if (ev.pointerCount > 1 || hypot(ev.rawX - downRawX, ev.rawY - downRawY) > slop) {
                            cancelPending(decor)
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    cancelPending(decor)
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    cancelPending(decor)
                }
            }
            return false
        }

        private fun cancelPending(decor: View) {
            pendingTarget = null
            decor.removeCallbacks(triggerRunnable)
        }

        private fun openOverlay(hit: HitTarget) {
            val decor = activity.window?.decorView as? ViewGroup ?: return
            if (!hit.targetView.isAttachedToWindow || !hit.targetView.isShown) return

            // Cancelar el toque actual en Instagram para que no dispare un clic al soltar.
            val now = SystemClock.uptimeMillis()
            val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, downRawX, downRawY, 0)
            decor.dispatchTouchEvent(cancel)
            cancel.recycle()

            val rootContainer = (decor.findViewById<View>(android.R.id.content) as? ViewGroup) ?: decor
            val actions = buildActions(hit)
            val authorHeader = extractAuthorHeader(decor, hit)
            val isDark = {
                val night = activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                night == Configuration.UI_MODE_NIGHT_YES
            }

            val overlay = ContextMenuOverlay(
                context = activity,
                hostRoot = rootContainer,
                targetView = hit.targetView,
                actions = actions,
                isDark = isDark,
                isGridItem = hit.isGridItem,
                authorHeader = authorHeader,
                onDismissed = {
                    if (activeOverlay != null) activeOverlay = null
                    dragActiveFromLongPress = false
                },
            )
            activeOverlay = overlay
            dragActiveFromLongPress = true
            overlay.show()
        }

        private fun buildActions(hit: HitTarget): List<ContextMenuOverlay.MenuAction> {
            val root = hit.feedRoot ?: hit.targetView
            val likeBtn = findByNames(root, FEED_LIKE_IDS)
            val commentBtn = findByNames(root, FEED_COMMENT_IDS)
            val shareBtn = findByNames(root, FEED_SHARE_IDS)
            val saveBtn = findByNames(root, FEED_SAVE_IDS)
            val moreBtn = findByNames(root, FEED_MORE_IDS)

            if (!hit.isGridItem && (likeBtn != null || commentBtn != null || shareBtn != null)) {
                val list = ArrayList<ContextMenuOverlay.MenuAction>()
                likeBtn?.let { btn ->
                    val liked = btn.isSelected
                    list += ContextMenuOverlay.MenuAction(
                        id = "like",
                        title = if (liked) "Unlike" else "Like",
                        glyph = ContextMenuOverlay.GlyphKind.HEART,
                        onSelect = { btn.performClick() },
                    )
                }
                commentBtn?.let { btn ->
                    list += ContextMenuOverlay.MenuAction(
                        id = "comment",
                        title = "Comment",
                        glyph = ContextMenuOverlay.GlyphKind.COMMENT,
                        onSelect = { btn.performClick() },
                    )
                }
                shareBtn?.let { btn ->
                    list += ContextMenuOverlay.MenuAction(
                        id = "share",
                        title = "Share",
                        glyph = ContextMenuOverlay.GlyphKind.SHARE,
                        onSelect = { btn.performClick() },
                    )
                }
                saveBtn?.let { btn ->
                    val saved = btn.isSelected
                    list += ContextMenuOverlay.MenuAction(
                        id = "save",
                        title = if (saved) "Remove from Saved" else "Save",
                        glyph = ContextMenuOverlay.GlyphKind.BOOKMARK,
                        onSelect = { btn.performClick() },
                    )
                }
                moreBtn?.let { btn ->
                    list += ContextMenuOverlay.MenuAction(
                        id = "more",
                        title = "More options",
                        glyph = ContextMenuOverlay.GlyphKind.MORE,
                        dividerAbove = true,
                        onSelect = { btn.performClick() },
                    )
                }
                if (list.isNotEmpty()) return list
            }

            // Elemento de cuadrícula (Explore, Perfil, Guardados) o post sin UFI visible en pantalla.
            return listOf(
                ContextMenuOverlay.MenuAction(
                    id = "open",
                    title = "Open post",
                    glyph = ContextMenuOverlay.GlyphKind.OPEN,
                    onSelect = { dispatchClick(hit.targetView) },
                ),
                ContextMenuOverlay.MenuAction(
                    id = "like_grid",
                    title = "Like",
                    glyph = ContextMenuOverlay.GlyphKind.HEART,
                    onSelect = {
                        if (likeBtn != null) likeBtn.performClick() else dispatchClick(hit.targetView)
                    },
                ),
                ContextMenuOverlay.MenuAction(
                    id = "share_grid",
                    title = "Share",
                    glyph = ContextMenuOverlay.GlyphKind.SHARE,
                    onSelect = {
                        if (shareBtn != null) shareBtn.performClick() else hit.targetView.performLongClick()
                    },
                ),
                ContextMenuOverlay.MenuAction(
                    id = "save_grid",
                    title = "Save",
                    glyph = ContextMenuOverlay.GlyphKind.BOOKMARK,
                    onSelect = {
                        if (saveBtn != null) saveBtn.performClick() else dispatchClick(hit.targetView)
                    },
                ),
                ContextMenuOverlay.MenuAction(
                    id = "more_grid",
                    title = "More options",
                    glyph = ContextMenuOverlay.GlyphKind.MORE,
                    dividerAbove = true,
                    onSelect = {
                        if (moreBtn != null) moreBtn.performClick() else hit.targetView.performLongClick()
                    },
                ),
            )
        }

        private fun extractAuthorHeader(decor: ViewGroup, hit: HitTarget): ContextMenuOverlay.AuthorHeader {
            val searchRoot = hit.feedRoot ?: decor
            val nameView = findByNames(searchRoot, AUTHOR_NAME_IDS) as? TextView
                ?: if (hit.isGridItem) findByNames(decor, PROFILE_TITLE_IDS) as? TextView else null
            val avatarView = findByNames(searchRoot, AUTHOR_AVATAR_IDS)
                ?: if (hit.isGridItem) findByNames(decor, PROFILE_AVATAR_IDS) else null

            val rawName = nameView?.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            val fallbackFromDesc = if (rawName == null) {
                parseAuthorFromDescription(hit.targetView.contentDescription?.toString())
            } else {
                null
            }
            val username = rawName ?: fallbackFromDesc ?: "Instagram"
            return ContextMenuOverlay.AuthorHeader(username = username, avatarView = avatarView)
        }

        private fun parseAuthorFromDescription(desc: String?): String? {
            if (desc.isNullOrBlank()) return null
            val marker = " by "
            val idx = desc.indexOf(marker, ignoreCase = true)
            if (idx < 0) return null
            val rest = desc.substring(idx + marker.length).trim()
            return rest.split(' ', ',', '.', '\n').firstOrNull()?.takeIf { it.isNotEmpty() }
        }

        private fun dispatchClick(view: View) {
            if (!view.isAttachedToWindow) return
            if (view.performClick()) return
            val loc = IntArray(2).also { view.getLocationOnScreen(it) }
            val cx = loc[0] + view.width / 2f
            val cy = loc[1] + view.height / 2f
            val now = SystemClock.uptimeMillis()
            val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, cx, cy, 0)
            val up = MotionEvent.obtain(now, now + 40, MotionEvent.ACTION_UP, cx, cy, 0)
            activity.window?.decorView?.dispatchTouchEvent(down)
            activity.window?.decorView?.dispatchTouchEvent(up)
            down.recycle()
            up.recycle()
        }
    }

    private data class HitTarget(
        val targetView: View,
        val isGridItem: Boolean,
        val feedRoot: ViewGroup?,
    )

    private val rect = Rect()

    private fun findTargetUnder(decor: ViewGroup, rawX: Float, rawY: Float): HitTarget? {
        val x = rawX.toInt()
        val y = rawY.toInt()

        // Nunca interceptar sobre la barra de navegación, barra superior, historias o modales.
        if (hitsExcluded(decor, x, y)) return null

        val path = ArrayList<View>(16)
        collectHitPath(decor, x, y, path)
        if (path.isEmpty()) return null

        // 1. Buscar si pertenece a un contenedor de media de un post del feed.
        for (i in path.lastIndex downTo 0) {
            val v = path[i]
            val name = entryName(v) ?: continue
            if (name in FEED_MEDIA_IDS && v.width >= decor.width * 0.65f && v.height >= decor.width * 0.45f) {
                val feedRoot = findFeedRoot(path, i)
                return HitTarget(targetView = v, isGridItem = false, feedRoot = feedRoot)
            }
        }

        // 2. Buscar si pertenece a una miniatura de cuadrícula (Explore, Perfil, Guardados).
        val minGridW = decor.width * 0.20f
        val maxGridW = decor.width * 0.48f
        for (i in path.lastIndex downTo 0) {
            val v = path[i]
            if (v.width.toFloat() !in minGridW..maxGridW) continue
            if (v.height < minGridW * 0.7f || v.height > decor.height * 0.55f) continue
            val name = entryName(v)
            val desc = v.contentDescription?.toString().orEmpty()
            val looksGrid = (name != null && name in GRID_ITEM_IDS) ||
                (v.isClickable && desc.isNotEmpty() && isInsideScrollableList(path, i))
            if (looksGrid) {
                return HitTarget(targetView = v, isGridItem = true, feedRoot = null)
            }
        }
        return null
    }

    private fun findFeedRoot(path: List<View>, mediaIndex: Int): ViewGroup? {
        for (j in mediaIndex - 1 downTo 0) {
            val parent = path[j] as? ViewGroup ?: continue
            if (findByNames(parent, FEED_LIKE_IDS) != null || findByNames(parent, FEED_COMMENT_IDS) != null) {
                return parent
            }
            if (parent.javaClass.name.contains("RecyclerView")) break
        }
        return path.getOrNull(mediaIndex - 1) as? ViewGroup
    }

    private fun isInsideScrollableList(path: List<View>, index: Int): Boolean {
        for (j in index - 1 downTo 0) {
            val cls = path[j].javaClass.name
            if (cls.contains("RecyclerView") || cls.contains("GridView") || cls.contains("Litho")) {
                return true
            }
        }
        return false
    }

    private fun hitsExcluded(decor: ViewGroup, x: Int, y: Int): Boolean {
        for (name in EXCLUDED_IDS) {
            val id = decor.resources.getIdentifier(name, "id", IG_PACKAGE)
            if (id == 0) continue
            val v = decor.findViewById<View>(id) ?: continue
            if (!v.isShown) continue
            v.getGlobalVisibleRect(rect)
            if (rect.contains(x, y)) return true
        }
        return false
    }

    private fun collectHitPath(view: View, x: Int, y: Int, out: MutableList<View>) {
        if (!view.isShown) return
        view.getGlobalVisibleRect(rect)
        if (!rect.contains(x, y)) return
        out += view
        if (view is ViewGroup) {
            for (i in view.childCount - 1 downTo 0) {
                val child = view.getChildAt(i) ?: continue
                collectHitPath(child, x, y, out)
                if (out.last() !== view) return
            }
        }
    }

    private fun findByNames(root: View, names: Set<String>): View? {
        for (name in names) {
            val id = root.resources.getIdentifier(name, "id", IG_PACKAGE)
            if (id != 0) {
                root.findViewById<View>(id)?.let { if (it.isShown) return it }
            }
        }
        return null
    }

    private fun entryName(view: View): String? {
        val id = view.id
        if (id == View.NO_ID || id ushr 24 == 0) return null
        return try {
            view.resources.getResourceEntryName(id)
        } catch (_: Throwable) {
            null
        }
    }

    private val FEED_MEDIA_IDS = setOf(
        "row_feed_media_container",
        "media_group",
        "carousel_media_group",
        "zoomable_view_container",
        "row_feed_photo_imageview",
    )

    private val FEED_LIKE_IDS = setOf("row_feed_button_like", "like_button")
    private val FEED_COMMENT_IDS = setOf("row_feed_button_comment", "comment_button")
    private val FEED_SHARE_IDS = setOf("row_feed_button_share", "share_button")
    private val FEED_SAVE_IDS = setOf("row_feed_button_save", "save_button")
    private val FEED_MORE_IDS = setOf("row_feed_button_options", "media_option_button")

    private val GRID_ITEM_IDS = setOf(
        "image_button",
        "media_set_row_content_identifier",
        "preview_image",
        "grid_item_container",
    )

    private val AUTHOR_NAME_IDS = setOf(
        "row_feed_photo_profile_name",
        "feed_header_username",
    )
    private val AUTHOR_AVATAR_IDS = setOf(
        "row_feed_photo_profile_imageview",
        "profile_picture",
    )
    private val PROFILE_TITLE_IDS = setOf(
        "action_bar_title",
        "action_bar_large_title",
        "profile_header_full_name",
    )
    private val PROFILE_AVATAR_IDS = setOf(
        "row_profile_header_imageview",
    )

    private val EXCLUDED_IDS = setOf(
        "tab_bar",
        "ls_nav_bar",
        "action_bar_container",
        "tray_list_view",
        "bottom_sheet_container",
        "layout_container_bottom_sheet",
        "igds_bottom_sheet_container",
    )
}
