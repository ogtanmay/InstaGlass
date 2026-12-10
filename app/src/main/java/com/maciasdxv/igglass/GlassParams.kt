package com.maciasdxv.igglass

/**
 * Todos los parámetros ajustables del efecto, en un solo sitio.
 *
 * Los de la física de la píldora (resortes) están en PillMotion.
 * Los valores de aquí son los de fábrica. Los que aparecen en [Settings] se
 * pueden cambiar desde la app: dentro de Instagram los aplica
 * [Settings.reload] al volver a la app (ver [HookEntry]).
 */
internal object GlassParams {

    // --- Barra flotante (cápsula de vidrio) ----------------------------------

    /**
     * true: el feed pasa por debajo de la barra y la barra es una cápsula de
     * vidrio flotante. false: se deja el fondo y el layout de Instagram.
     */
    @JvmField var FLOATING_BAR = true

    /**
     * Pestañas en las que se deja el layout original de Instagram: el contenido
     * no pasa por debajo de la barra. Vacío: Reels también es flotante y su
     * interfaz se eleva sobre la cápsula (ver [REELS_LIFT_UI]).
     */
    val NATIVE_LAYOUT_TABS = emptySet<String>()

    /**
     * En Reels el video llega hasta abajo y la interfaz del reel (botones,
     * descripción, barra de reproducción) sube para quedar encima de la cápsula.
     */
    @JvmField var REELS_LIFT_UI = true

    /**
     * Reels más bajos que la página (pantallas 20:9) se escalan desde el centro
     * hasta llenarla, recortando los lados, en vez de dejar franjas negras.
     */
    @JvmField var REELS_FILL_VIDEO = true

    /**
     * Escala máxima para llenar: un reel 9:16 en pantalla 20:9 necesita ~1.2.
     * Videos cuadrados u horizontales necesitarían mucho más y se dejan con franjas.
     */
    @JvmField var REELS_FILL_MAX_SCALE = 1.3f

    /** Separación entre la interfaz elevada del reel y la cápsula. */
    @JvmField var REELS_UI_GAP_DP = 4f

    /**
     * Elementos que Instagram ancla al borde inferior del contenido y que con
     * la barra flotante quedarían detrás de la cápsula: se suben por encima.
     * `direct_quick_snap_consumption_preview`: la burbuja de cámara de las
     * instantáneas en Mensajes (Instagram 456+).
     */
    val LIFT_ABOVE_CAPSULE = listOf("direct_quick_snap_consumption_preview")

    /** Pestañas en las que la barra no se encoge al hacer scroll. */
    val NO_COMPACT_TABS = setOf("clips_tab")

    /** Permite arrastrar la píldora con el dedo entre pestañas. */
    @JvmField var PILL_DRAG = true

    // --- Reacción de la barra al dedo ----------------------------------------

    /** Cuánto crece la barra al presionarla (0.02 = 2 %). */
    @JvmField var PRESS_SCALE = 0.02f

    /**
     * Desenfoque del compositor sobre los videos (SurfaceView), que la captura
     * normal no puede ver. 0 = desactivado: el video se ve nítido bajo la cápsula.
     */
    @JvmField var VIDEO_BLUR_RADIUS_DP = 16f

    /** Opacidad máxima del brillo bajo el dedo. */
    @JvmField var PRESS_GLOW_ALPHA = 0.25f

    /** Radio del brillo bajo el dedo. */
    @JvmField var PRESS_GLOW_RADIUS_DP = 64f

    /** Lo máximo que la barra sigue al dedo (nunca se alcanza: resistencia de goma). */
    @JvmField var PRESS_MAX_SHIFT_X_DP = 5f
    @JvmField var PRESS_MAX_SHIFT_Y_DP = 2.5f

    // --- Encoger al hacer scroll ----------------------------------------------

    /** Al hacer scroll hacia abajo la barra se encoge; hacia arriba vuelve. */
    @JvmField var COMPACT_ON_SCROLL = true

    /** Tamaño de la barra encogida (0.86 = 86 %). */
    @JvmField var COMPACT_SCALE = 0.86f

    /** Cuánto baja además la barra encogida. */
    @JvmField var COMPACT_DROP_DP = 4f

    /** Scroll hacia abajo acumulado para encoger. */
    @JvmField var COMPACT_TRIGGER_DP = 24f

    /** Scroll hacia arriba acumulado para volver al tamaño normal. */
    @JvmField var EXPAND_TRIGGER_DP = 12f

    /** Estiramiento extra en el eje del tirón, al acercarse al máximo (0.015 = 1.5 %). */
    @JvmField var PRESS_STRETCH = 0.015f

    /** Lo mismo en vertical, más contenido (0.006 = 0.6 %). */
    @JvmField var PRESS_STRETCH_Y = 0.006f

    /**
     * Alto de la cápsula (iOS: ~54dp). La barra de Instagram mide 47dp, así que
     * se agranda. En las pestañas nativas (Reels) la diferencia queda sobre el video.
     */
    @JvmField var CAPSULE_HEIGHT_DP = 54f

    /** Separación entre la cápsula y los lados de la pantalla (iOS: ~21dp). */
    @JvmField var CAPSULE_MARGIN_H_DP = 21f

    /** Separación entre los bordes de la cápsula y la primera/última pestaña. */
    @JvmField var CAPSULE_PADDING_H_DP = 0f

    /** Opacidad del contorno fino y uniforme de la cápsula (0 = sin contorno). */
    @JvmField var CAPSULE_EDGE_ALPHA = 0.12f

    /**
     * En las pestañas nativas (Reels), cuánto pasa el video por debajo de la
     * cápsula. Más de ~15dp empieza a tapar la línea de tiempo del video.
     */
    @JvmField var NATIVE_OVERLAP_DP = 12f

    /** Fracción de resolución a la que se captura y procesa el fondo */
    @JvmField var CAPSULE_RESOLUTION_SCALE = 0.33f

    /** Desenfoque del contenido detrás de la cápsula */
    @JvmField var CAPSULE_BLUR_DP = 8f

    /** Saturación del fondo: 1 = original, 1.5 = colores más vivos */
    @JvmField var CAPSULE_SATURATION = 1.5f

    /** Lente del borde de la cápsula. */
    @JvmField var CAPSULE_LENS_HEIGHT_DP = 18f
    @JvmField var CAPSULE_LENS_AMOUNT_DP = 16f

    /**
     * Opacidad del velo de color sobre la cápsula. El color es
     * casi negro en tema oscuro y casi blanco en tema claro.
     */
    @JvmField var CAPSULE_TINT_ALPHA = 0.4f

    /** Lo mismo en tema claro: el vidrio de iOS es bastante más blanco en claro. */
    @JvmField var CAPSULE_TINT_ALPHA_LIGHT = 0.65f

    // --- Geometría de la píldora ---------------------------------------------

    /** Margen entre la píldora y los lados de su pestaña (iOS: ~4dp). */
    @JvmField var PILL_INSET_H_DP = 4f

    /** Margen entre la píldora y el borde superior/inferior de la barra (iOS: ~4dp). */
    @JvmField var PILL_INSET_V_DP = 4f

    /**
     * Cuánto crece en alto al levantarse. Más de 2 × [PILL_INSET_V_DP]
     * la saca de la barra y se recorta.
     */
    @JvmField var PILL_LIFT_DP = 6f

    /**
     * true: la píldora se vuelve vidrio con lente al moverse.
     * false: píldora lisa de relleno uniforme, como en Instagram para iOS.
     */
    @JvmField var PILL_GLASS = false

    // --- Refracción (shader de lente) ----------------------------------------

    /** Ancho de la franja del borde que curva la imagen (0 = sin lente). */
    @JvmField var LENS_HEIGHT_DP = 12f

    /** Cuánto se desplaza la imagen en el borde: la fuerza de la refracción. */
    @JvmField var LENS_AMOUNT_DP = 14f

    /** Separa los colores en el borde, como un prisma. */
    @JvmField var CHROMATIC_ABERRATION = true

    /** Suma una curvatura radial hacia el centro (efecto "gota"). */
    @JvmField var DEPTH_EFFECT = false

    // --- Brillo del borde (shader de highlight) ------------------------------

    /** Grosor del borde brillante. */
    @JvmField var RIM_WIDTH_DP = 0.5f

    /** Opacidad del brillo (0..1). */
    @JvmField var RIM_ALPHA = 0.5f

    /** De dónde viene la luz, en grados (45 = arriba a la izquierda y abajo a la derecha). */
    @JvmField var RIM_ANGLE_DEG = 45f

    /** Qué tan rápido se apaga el brillo lejos de la dirección de la luz (1 = lineal). */
    @JvmField var RIM_FALLOFF = 1f

    // --- Sombra --------------------------------------------------------------

    /** Difuminado de la sombra bajo la píldora. */
    @JvmField var SHADOW_BLUR_DP = 6f

    /** Desplazamiento vertical de la sombra. */
    @JvmField var SHADOW_OFFSET_Y_DP = 2f

    /** Opacidad de la sombra (0 = sin sombra). */
    @JvmField var SHADOW_ALPHA = 0.3f

    // --- Tinte ---------------------------------------------------------------

    /**
     * Opacidad del relleno de la píldora en reposo. Se desvanece mientras es
     * vidrio y vuelve al aterrizar. El color se elige contra el fondo de la
     * barra: blanco sobre barra oscura, negro sobre barra clara.
     */
    @JvmField var TINT_ALPHA = 0.16f

    /** Relleno de la píldora en tema claro (negro sobre la cápsula blanca). */
    @JvmField var TINT_ALPHA_LIGHT = 0.10f

    // ---- Cambio de pestaña ----

    /**
     * Al tocar otra pestaña, la píldora sale al instante y el toque llega a
     * Instagram este tiempo después, cuando ya aterrizó. La primera vez que se
     * abre una pestaña Instagram bloquea su hilo principal 300-650 ms armándola,
     * y la píldora (que se anima en ese hilo) se congelaría a medio camino.
     * 0 = el toque pasa directo, como en Instagram.
     */
    @JvmField var TAB_SWITCH_DELAY_MS = 250L

    /**
     * La píldora se anima en un hilo propio y se dibuja en una capa del
     * compositor mientras se mueve: Instagram puede bloquear su hilo principal
     * y la píldora sigue fluida. Con esto activo, el toque llega a Instagram
     * justo después del primer frame de la animación (sin [TAB_SWITCH_DELAY_MS]).
     * No aplica con [PILL_GLASS] (la lente necesita el hilo principal).
     */
    @JvmField var PILL_OFF_THREAD = true

    /**
     * Al soltar, la barra vuelve a su tamaño con animaciones del RenderThread
     * (la misma curva de resorte), no frame a frame en el hilo principal: si
     * Instagram se bloquea al cambiar de pestaña, la cápsula no se congela
     * agrandada. Si el sistema no lo permite, se usan los resortes de siempre.
     */
    @JvmField var PRESS_RELEASE_RENDER_THREAD = true

    /** Pestañas que abren otra pantalla en vez de cambiar de pestaña: su toque pasa directo. */
    val NO_PILL_TABS = setOf("creation_tab")

    // ---- Barra lateral (tablet / ventanas anchas) ----

    /** Cápsula de vidrio vertical alrededor de las pestañas de la barra lateral. */
    @JvmField var RAIL_GLASS = true

    /** Separación entre la cápsula y los lados de la columna de la barra lateral. */
    @JvmField var RAIL_CAPSULE_MARGIN_H_DP = 6f

    /** Separación entre los bordes de arriba/abajo de la cápsula y la primera/última pestaña. */
    @JvmField var RAIL_CAPSULE_PADDING_V_DP = 8f

    /** Margen horizontal de la píldora dentro de la cápsula vertical. */
    @JvmField var RAIL_PILL_INSET_H_DP = 10f

    // ---- Menús contextuales y modales (iOS 26 Liquid Glass) -----------------

    /** Menú flotante y tarjeta peek al mantener pulsado un post o elemento de cuadrícula. */
    @JvmField var CONTEXT_MENU_GLASS = true

    /** Modales, diálogos y hojas inferiores de Instagram con vidrio translúcido. */
    @JvmField var MODAL_GLASS = true

    /** Arrastrar el dedo desde la pulsación larga por las opciones del menú y soltar para elegir. */
    @JvmField var MENU_DRAG_TO_SELECT = true

    /** Desenfoque del contenido detrás del menú flotante o modal. */
    @JvmField var MENU_BLUR_DP = 10f

    /** Desenfoque del fondo detrás de la tarjeta peek y el menú contextual. */
    @JvmField var MENU_BACKDROP_BLUR_DP = 4f

    /** Oscurecimiento del fondo detrás del menú contextual (0..0.8). */
    @JvmField var MENU_BACKDROP_DIM = 0.32f

    /** Velo de color del menú/modal en tema oscuro (translúcido para dejar brillar el fondo). */
    @JvmField var MENU_TINT_ALPHA = 0.28f

    /** Velo de color del menú/modal en tema claro (translúcido para mostrar refracción y colores). */
    @JvmField var MENU_TINT_ALPHA_LIGHT = 0.24f

    /** Radio de las esquinas de los menús flotantes y diálogos. */
    @JvmField var MENU_CORNER_RADIUS_DP = 24f

    /** Intensidad del borde especular en menús y modales. */
    @JvmField var MENU_RIM_ALPHA = 0.72f

    /** Fuerza de refracción en los bordes del vidrio de menús y modales. */
    @JvmField var MENU_LENS_AMOUNT_DP = 18f

    /** Escala de elevación de la tarjeta peek al mantener pulsado. */
    @JvmField var PEEK_CARD_SCALE = 1.03f
}
