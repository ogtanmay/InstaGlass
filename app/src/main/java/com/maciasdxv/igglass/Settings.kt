package com.maciasdxv.igglass

import android.content.SharedPreferences
import android.os.Bundle
import kotlin.math.roundToInt
import kotlin.reflect.KMutableProperty0

/**
 * Catálogo de ajustes: la única fuente que usan la app (para dibujar sus
 * controles) y el módulo (para leer los valores dentro de Instagram).
 *
 * Cada ajuste apunta a un campo de [GlassParams]: su valor de fábrica es el
 * que tenga ese campo al cargar la clase.
 *
 * Almacenamiento dual (root + non-root):
 *  - En LSPosed/Vector con root: SharedPreferences [PREFS_NAME] en MODE_WORLD_READABLE
 *    leído por XSharedPreferences y sincronizado por [SettingsProvider].
 *  - En LSPatch sin root: [SettingsProvider] (ContentProvider exportado) + caché local
 *    [LOCAL_IG_PREFS] dentro de Instagram, actualizado también desde el menú in-app.
 */
internal object Settings {

    const val PREFS_NAME = "settings"
    const val LOCAL_IG_PREFS = "igglass_local_settings"
    const val KEY_UPDATED_AT = "_igglass_updated_at"
    const val KEY_LAST_HOOK_SYNC_AT = "_igglass_last_hook_sync_at"
    const val KEY_LAST_HOOK_IG_VERSION = "_igglass_last_hook_ig_version"
    val PROVIDER_AUTHORITY: String get() = "${BuildConfig.APPLICATION_ID}.settings"

    enum class Section(val title: String) {
        FEATURES("Features"),
        CAPSULE("Capsule"),
        PILL("Pill"),
        TOUCH("Touch"),
        SCROLL("Scrolling"),
        TABLET("Tablet"),
        MENUS("Menus & Modals"),
    }

    sealed class Setting(
        val key: String,
        val title: String,
        val section: Section,
        val summary: String?,
        /** El cambio se ve al reiniciar (o forzar detención de) Instagram. */
        val needsRestart: Boolean,
    )

    class Bool(
        key: String, title: String, section: Section, summary: String? = null,
        needsRestart: Boolean = false,
        val field: KMutableProperty0<Boolean>,
    ) : Setting(key, title, section, summary, needsRestart) {
        val default = field.get()
    }

    class Number(
        key: String, title: String, section: Section, summary: String? = null,
        needsRestart: Boolean = false,
        val field: KMutableProperty0<Float>,
        val min: Float,
        val max: Float,
        /** Cómo mostrar el valor: "dp", "%" (0..1 → 0..100 %), "×" o "". */
        val unit: String = "",
    ) : Setting(key, title, section, summary, needsRestart) {
        val default = field.get()
    }

    private val P = GlassParams

    val all: List<Setting> = listOf(
        // ---- Funciones ----
        Bool("floating_bar", "Floating bar", Section.FEATURES,
            "Content scrolls underneath a glass capsule.", needsRestart = true, field = P::FLOATING_BAR),
        Bool("pill_drag", "Drag the pill", Section.FEATURES,
            "Slide your finger along the bar to switch tabs.", needsRestart = true, field = P::PILL_DRAG),
        Bool("compact_on_scroll", "Shrink on scroll", Section.FEATURES,
            "The bar shrinks when scrolling down and comes back when scrolling up.", needsRestart = true, field = P::COMPACT_ON_SCROLL),
        Bool("reels_lift_ui", "Reels: buttons above the capsule", Section.FEATURES,
            field = P::REELS_LIFT_UI),
        Bool("reels_fill_video", "Full-screen Reels", Section.FEATURES,
            field = P::REELS_FILL_VIDEO),
        Bool("pill_off_thread", "Pill on its own thread", Section.FEATURES,
            "Keeps moving while Instagram is busy opening a tab.", needsRestart = true, field = P::PILL_OFF_THREAD),
        Bool("press_release_rt", "Bounce on the RenderThread", Section.FEATURES,
            "The bar springs back even while Instagram is busy.", field = P::PRESS_RELEASE_RENDER_THREAD),
        Bool("chromatic_aberration", "Chromatic aberration", Section.CAPSULE,
            "Splits colors slightly at the edge of the lens.", field = P::CHROMATIC_ABERRATION),
        Bool("rail_glass", "Glass side rail", Section.FEATURES,
            "Tablets and wide windows.", needsRestart = true, field = P::RAIL_GLASS),

        // ---- Cápsula ----
        Number("capsule_height", "Height", Section.CAPSULE, needsRestart = true,
            field = P::CAPSULE_HEIGHT_DP, min = 40f, max = 72f, unit = "dp"),
        Number("capsule_margin", "Side margin", Section.CAPSULE,
            field = P::CAPSULE_MARGIN_H_DP, min = 0f, max = 48f, unit = "dp"),
        Number("capsule_blur", "Blur", Section.CAPSULE,
            field = P::CAPSULE_BLUR_DP, min = 0f, max = 24f, unit = "dp"),
        Number("capsule_saturation", "Saturation", Section.CAPSULE,
            field = P::CAPSULE_SATURATION, min = 0f, max = 2.5f, unit = "×"),
        Number("capsule_lens_height", "Lens width", Section.CAPSULE,
            "How much of the edge bends light.", field = P::CAPSULE_LENS_HEIGHT_DP, min = 0f, max = 48f, unit = "dp"),
        Number("capsule_lens_amount", "Lens strength", Section.CAPSULE,
            field = P::CAPSULE_LENS_AMOUNT_DP, min = 0f, max = 48f, unit = "dp"),
        Number("capsule_tint", "Tint (dark theme)", Section.CAPSULE,
            field = P::CAPSULE_TINT_ALPHA, min = 0f, max = 1f, unit = "%"),
        Number("capsule_tint_light", "Tint (light theme)", Section.CAPSULE,
            field = P::CAPSULE_TINT_ALPHA_LIGHT, min = 0f, max = 1f, unit = "%"),
        Number("capsule_edge", "Outline", Section.CAPSULE,
            field = P::CAPSULE_EDGE_ALPHA, min = 0f, max = 0.5f, unit = "%"),
        Number("rim_alpha", "Rim highlight", Section.CAPSULE,
            field = P::RIM_ALPHA, min = 0f, max = 1f, unit = "%"),
        Number("video_blur", "Blur over videos", Section.CAPSULE,
            "0 = off.", field = P::VIDEO_BLUR_RADIUS_DP, min = 0f, max = 40f, unit = "dp"),

        // ---- Píldora ----
        Number("pill_tint", "Fill (dark theme)", Section.PILL,
            field = P::TINT_ALPHA, min = 0f, max = 0.5f, unit = "%"),
        Number("pill_tint_light", "Fill (light theme)", Section.PILL,
            field = P::TINT_ALPHA_LIGHT, min = 0f, max = 0.5f, unit = "%"),
        Number("pill_inset_h", "Side inset", Section.PILL,
            field = P::PILL_INSET_H_DP, min = 0f, max = 16f, unit = "dp"),
        Number("pill_inset_v", "Top and bottom inset", Section.PILL,
            field = P::PILL_INSET_V_DP, min = 0f, max = 16f, unit = "dp"),
        Number("pill_lift", "Growth while moving", Section.PILL,
            field = P::PILL_LIFT_DP, min = 0f, max = 16f, unit = "dp"),

        // ---- Al tocar ----
        Number("press_scale", "Grow on press", Section.TOUCH,
            field = P::PRESS_SCALE, min = 0f, max = 0.08f, unit = "%"),
        Number("press_glow", "Glow under finger", Section.TOUCH,
            field = P::PRESS_GLOW_ALPHA, min = 0f, max = 1f, unit = "%"),
        Number("press_glow_radius", "Glow size", Section.TOUCH,
            field = P::PRESS_GLOW_RADIUS_DP, min = 16f, max = 160f, unit = "dp"),
        Number("press_stretch", "Stretch while dragging", Section.TOUCH,
            field = P::PRESS_STRETCH, min = 0f, max = 0.05f, unit = "%"),

        // ---- Scroll ----
        Number("compact_scale", "Shrunk size", Section.SCROLL,
            field = P::COMPACT_SCALE, min = 0.6f, max = 1f, unit = "%"),
        Number("compact_trigger", "Scroll distance to shrink", Section.SCROLL,
            field = P::COMPACT_TRIGGER_DP, min = 4f, max = 96f, unit = "dp"),

        // ---- Tablet ----
        Number("rail_margin", "Rail capsule margin", Section.TABLET,
            field = P::RAIL_CAPSULE_MARGIN_H_DP, min = 0f, max = 24f, unit = "dp"),
        Number("rail_pill_inset", "Rail pill inset", Section.TABLET,
            field = P::RAIL_PILL_INSET_H_DP, min = 0f, max = 24f, unit = "dp"),

        // ---- Menús y modales ----
        Bool("context_menu_glass", "Floating context menus", Section.MENUS,
            "Long-press posts or grid items for an iOS-style peek card and glass menu.", needsRestart = true, field = P::CONTEXT_MENU_GLASS),
        Bool("modal_glass", "Translucent modals & sheets", Section.MENUS,
            "Dialogs, pop-up menus and bottom sheets use liquid glass.", field = P::MODAL_GLASS),
        Bool("menu_drag_select", "Drag to select", Section.MENUS,
            "Slide your finger straight into the menu and release to pick an action.", field = P::MENU_DRAG_TO_SELECT),
        Number("menu_blur", "Glass blur", Section.MENUS,
            field = P::MENU_BLUR_DP, min = 0f, max = 32f, unit = "dp"),
        Number("menu_backdrop_blur", "Backdrop blur", Section.MENUS,
            "Blur behind the peek card when a context menu opens.", field = P::MENU_BACKDROP_BLUR_DP, min = 0f, max = 32f, unit = "dp"),
        Number("menu_backdrop_dim", "Backdrop dim", Section.MENUS,
            field = P::MENU_BACKDROP_DIM, min = 0f, max = 0.8f, unit = "%"),
        Number("menu_tint", "Tint (dark theme)", Section.MENUS,
            field = P::MENU_TINT_ALPHA, min = 0f, max = 1f, unit = "%"),
        Number("menu_tint_light", "Tint (light theme)", Section.MENUS,
            field = P::MENU_TINT_ALPHA_LIGHT, min = 0f, max = 1f, unit = "%"),
        Number("menu_corner_radius", "Corner radius", Section.MENUS,
            field = P::MENU_CORNER_RADIUS_DP, min = 8f, max = 32f, unit = "dp"),
        Number("menu_rim_alpha", "Specular border", Section.MENUS,
            field = P::MENU_RIM_ALPHA, min = 0f, max = 1f, unit = "%"),
        Number("menu_lens_amount", "Lens strength", Section.MENUS,
            field = P::MENU_LENS_AMOUNT_DP, min = 0f, max = 24f, unit = "dp"),
        Number("peek_card_scale", "Peek card scale", Section.MENUS,
            field = P::PEEK_CARD_SCALE, min = 1.0f, max = 1.10f, unit = "×"),
    )

    val byKey: Map<String, Setting> = all.associateBy { it.key }

    /** Sube con cada cambio aplicado; quien cachea algo calculado con los ajustes lo compara. */
    @Volatile
    var version = 0
        private set

    /** Un ajuste cambió en vivo (la vista previa o menú in-app): invalidar lo cacheado. */
    fun touch() {
        version++
    }

    /** Devuelve [GlassParams] a los valores de fábrica. */
    fun resetFields() {
        for (s in all) {
            when (s) {
                is Bool -> s.field.set(s.default)
                is Number -> s.field.set(s.default)
            }
        }
        version++
    }

    /** Copia los valores guardados a [GlassParams]. Los que falten quedan con su valor de fábrica. */
    fun apply(prefs: SharedPreferences) {
        for (s in all) {
            when (s) {
                is Bool -> s.field.set(prefs.getBoolean(s.key, s.default))
                is Number -> s.field.set(prefs.getFloat(s.key, s.default))
            }
        }
        version++
    }

    /** Serializa las preferencias actuales a un [Bundle] seguro para cruzar procesos. */
    fun toBundle(prefs: SharedPreferences): Bundle = Bundle().apply {
        putLong(KEY_UPDATED_AT, prefs.getLong(KEY_UPDATED_AT, 0L))
        for (s in all) {
            when (s) {
                is Bool -> putBoolean(s.key, prefs.getBoolean(s.key, s.default))
                is Number -> putFloat(s.key, prefs.getFloat(s.key, s.default))
            }
        }
    }

    /** Serializa el estado en memoria de [GlassParams] a un [Bundle]. */
    fun currentToBundle(updatedAt: Long): Bundle = Bundle().apply {
        putLong(KEY_UPDATED_AT, updatedAt)
        for (s in all) {
            when (s) {
                is Bool -> putBoolean(s.key, s.field.get())
                is Number -> putFloat(s.key, s.field.get())
            }
        }
    }

    /** Aplica un [Bundle] a [GlassParams] y opcionalmente lo persiste en [targetPrefs]. */
    fun applyBundle(bundle: Bundle, targetPrefs: SharedPreferences? = null) {
        val editor = targetPrefs?.edit()
        for (s in all) {
            when (s) {
                is Bool -> {
                    val v = if (bundle.containsKey(s.key)) bundle.getBoolean(s.key, s.default) else s.default
                    s.field.set(v)
                    editor?.putBoolean(s.key, v)
                }
                is Number -> {
                    val v = if (bundle.containsKey(s.key)) bundle.getFloat(s.key, s.default) else s.default
                    s.field.set(v.coerceIn(s.min, s.max))
                    editor?.putFloat(s.key, v.coerceIn(s.min, s.max))
                }
            }
        }
        if (bundle.containsKey(KEY_UPDATED_AT)) {
            editor?.putLong(KEY_UPDATED_AT, bundle.getLong(KEY_UPDATED_AT, 0L))
        }
        editor?.apply()
        version++
    }

    fun formatValue(value: Float, unit: String): String = when (unit) {
        "%" -> "${(value * 100).roundToInt()} %"
        "dp" -> if (value % 1f == 0f) "${value.toInt()} dp" else "%.1f dp".format(value)
        "×" -> "%.2f×".format(value)
        else -> "%.2f".format(value)
    }

    fun formatSummary(setting: Setting): String? =
        listOfNotNull(setting.summary, if (setting.needsRestart) "Restart Instagram to apply." else null)
            .joinToString(" ")
            .ifEmpty { null }
}
