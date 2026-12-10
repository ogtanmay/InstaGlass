package com.maciasdxv.igglass

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Matrix
import android.graphics.Rect
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Capa invisible encima de la barra que permite arrastrar la píldora.
 *
 * Todo toque sobre la barra pasa por aquí y se reenvía tal cual a la barra,
 * así que tocar, mantener pulsado o tocar dos veces siguen funcionando como en
 * Instagram. Solo cuando el dedo se desliza en horizontal más allá del umbral
 * del sistema, la barra recibe un CANCEL y el gesto pasa a mover la píldora.
 * Al soltar, si la píldora quedó en otra pestaña, se simula un toque en ella:
 * Instagram cambia de pestaña por su camino normal.
 *
 * Al soltar, basta con haber pasado un 30 % del camino a la siguiente pestaña
 * para cambiar a ella. Más allá de la primera o la última pestaña la píldora
 * se resiste: solo avanza un tercio de lo que se mueve el dedo.
 */
@SuppressLint("ViewConstructor")
internal class PillDragView(
    context: Context,
    private val bar: ViewGroup,
    private val tabs: List<View>,
    private val motion: PillControl,
    /** Reacción de toda la barra al dedo (crecer, brillo, seguirlo); null = sin ella. */
    private val press: BarPressEffect?,
    /** Barra lateral: se arrastra en vertical y solo responde sobre las pestañas. */
    private val vertical: Boolean = false,
    /** Pulsación larga sobre la pestaña Explore (`search_tab`) para abrir el menú in-app. */
    private val onExploreLongPress: (() -> Unit)? = null,
) : View(context) {

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()
    private val hitRect = Rect()
    private val inverse = Matrix()
    private val point = FloatArray(2)

    private var tracking = false
    private var dragging = false
    private var downX = 0f
    private var downY = 0f
    private var startIndex = 0
    private var lastHapticTab = 0

    /** Toque diferido a otra pestaña, pendiente de entregar (ver [deferTap]). */
    private var pendingTap: Runnable? = null

    private val exploreLongPressRunnable = Runnable {
        if (!tracking || dragging) return@Runnable
        tracking = false
        press?.up()
        val now = SystemClock.uptimeMillis()
        val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, downX, downY, 0)
        forward(cancel)
        cancel.recycle()
        bar.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        onExploreLongPress?.invoke()
    }

    /** Dónde tocó el dedo, a lo largo de las pestañas, en coordenadas de la barra. */
    private var downAlongBar = 0f
    /** La píldora saltó al dedo al empezar el arrastre (el dedo empezó lejos de ella). */
    private var grabbed = false
    /** Posición de la píldora (pasos de pestaña) cuando el dedo estaba donde empezó. */
    private var anchor = 0f

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /**
     * Sin tamaño propio: solo ocupa lo que el contenedor le da exacto. La
     * columna de la barra lateral mide wrap_content; con la medida por defecto
     * esta capa pediría todo el ancho disponible, la columna crecería hasta
     * llenar la pantalla y empujaría el contenido de Instagram fuera de vista.
     * FrameLayout vuelve a medir a sus hijas MATCH_PARENT con su tamaño final.
     */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(exactOrZero(widthMeasureSpec), exactOrZero(heightMeasureSpec))
    }

    private fun exactOrZero(spec: Int): Int =
        if (MeasureSpec.getMode(spec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(spec) else 0

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean = try {
        handle(event)
    } catch (t: Throwable) {
        GlassLog.w("fallo en el arrastre de la píldora", t)
        removeCallbacks(exploreLongPressRunnable)
        tracking = false
        dragging = false
        false
    }

    private fun handle(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!bar.isShown || !overBar(event)) return false
                // Un toque nuevo antes de que llegara el diferido: entregarlo ya, en orden.
                flushPendingTap()
                removeCallbacks(exploreLongPressRunnable)
                tracking = true
                dragging = false
                downX = event.x
                downY = event.y
                toBar(event.x, event.y)
                downAlongBar = if (vertical) point[1] else point[0]
                if (onExploreLongPress != null) {
                    val idx = tabAt(point[0], point[1])
                    if (idx != null && LayoutGuard.nameOf(tabs[idx]) == "search_tab") {
                        postDelayed(exploreLongPressRunnable, longPressTimeout)
                    }
                }
                press?.down(point[0], point[1])
                forward(event)
            }

            MotionEvent.ACTION_MOVE -> {
                if (!tracking) return false
                toBar(event.x, event.y)
                press?.move(point[0], point[1], event.x - downX, event.y - downY)
                if (!dragging) {
                    if (abs(event.x - downX) > slop || abs(event.y - downY) > slop) {
                        removeCallbacks(exploreLongPressRunnable)
                    }
                    // a lo largo de las pestañas / de través
                    val along = along(event)
                    val across = if (vertical) event.x - downX else event.y - downY
                    if (abs(along) > slop && abs(along) > abs(across) && tabs.size > 1) {
                        beginDrag(event)
                    } else {
                        forward(event)
                    }
                }
                if (dragging) dragTo(along(event))
            }

            MotionEvent.ACTION_UP -> {
                removeCallbacks(exploreLongPressRunnable)
                if (!tracking) return false
                tracking = false
                press?.up()
                when {
                    dragging -> endDrag(along(event))
                    !deferTap(event) -> forward(event)
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(exploreLongPressRunnable)
                if (!tracking) return false
                tracking = false
                press?.up()
                if (dragging) {
                    dragging = false
                    motion.release(startIndex)
                } else {
                    forward(event)
                }
            }

            else -> if (tracking && !dragging) forward(event)
        }
        return true
    }

    private fun beginDrag(event: MotionEvent) {
        removeCallbacks(exploreLongPressRunnable)
        dragging = true
        // La barra deja de ver el gesto: ningún botón queda pulsado.
        val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
        forward(cancel)
        cancel.recycle()
        // Que el contenedor de Instagram (deslizar a cámara/mensajes) no nos lo quite.
        parent?.requestDisallowInterceptTouchEvent(true)
        startIndex = motion.index
        // Si el dedo empezó lejos de la píldora, la píldora salta a él y lo
        // sigue desde ahí (como en iOS). Si empezó sobre ella, se arrastra desde
        // su sitio.
        val finger = tabPosition(downAlongBar).coerceIn(0f, tabs.lastIndex.toFloat())
        grabbed = abs(finger - startIndex) > GRAB_DISTANCE
        anchor = if (grabbed) finger else startIndex.toFloat()
        lastHapticTab = anchor.roundToInt()
        motion.startDrag()
        if (grabbed) motion.dragTo(anchor)
    }

    /** Dónde queda la píldora, en pasos de pestaña, con resistencia más allá de los extremos. */
    private fun dragPosition(rawDx: Float): Float {
        val step = tabStep()
        if (step <= 0f) return anchor
        val raw = anchor + rawDx * direction() / step
        val last = tabs.lastIndex.toFloat()
        return when {
            raw < 0f -> raw * EDGE_RESISTANCE
            raw > last -> last + (raw - last) * EDGE_RESISTANCE
            else -> raw
        }
    }

    private fun dragTo(rawDx: Float) {
        val position = dragPosition(rawDx)
        motion.dragTo(position)

        val approximateTab = position.coerceIn(0f, tabs.lastIndex.toFloat()).roundToInt()
        if (approximateTab != lastHapticTab) {
            bar.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            lastHapticTab = approximateTab
        }
    }

    private fun endDrag(rawDx: Float) {
        dragging = false
        val newIndex = if (grabbed) {
            // Tomada lejos: se queda en la pestaña más cercana a donde la soltó.
            dragPosition(rawDx).roundToInt()
        } else {
            val step = tabStep()
            val ratio = if (step > 0f) rawDx * direction() / step else 0f
            val shift = when {
                ratio > SWITCH_THRESHOLD -> maxOf(1, ratio.roundToInt())
                ratio < -SWITCH_THRESHOLD -> minOf(-1, ratio.roundToInt())
                else -> 0
            }
            startIndex + shift
        }.coerceIn(0, tabs.lastIndex)
        if (LayoutGuard.nameOf(tabs[newIndex]) in GlassParams.NO_PILL_TABS) {
            // "Crear" abre otra pantalla, no es una pestaña: la píldora vuelve ya.
            motion.release(startIndex)
            scheduleTap(tabs[newIndex], 0L)
            return
        }
        motion.release(newIndex)
        if (newIndex == startIndex) return
        // Instagram puede bloquearse al cambiar de pestaña: la píldora aterriza en
        // su hilo y la cápsula vuelve a su tamaño en el RenderThread
        // ([BarPressEffect.up]), así que el toque va en cuanto la capa salga en pantalla.
        scheduleTap(tabs[newIndex], 0L)
    }

    /** Posición en pasos de pestaña de una coordenada de la barra (a lo largo de las pestañas). */
    private fun tabPosition(along: Float): Float {
        val step = tabStep()
        if (step <= 0f || tabs.isEmpty()) return 0f
        val first = tabs[0]
        val center = if (vertical) first.top + first.height / 2f else first.left + first.width / 2f
        return (along - center) / step * direction()
    }

    /**
     * Toque corto sobre otra pestaña: la píldora sale ya y el toque llega a
     * Instagram [GlassParams.TAB_SWITCH_DELAY_MS] después, cuando aterrizó.
     * No se retrasa el gesto original (un UP tardío podría contar como
     * pulsación larga): la barra recibe CANCEL ahora y luego un toque limpio.
     * Devuelve false si el toque debe pasar directo.
     */
    private fun deferTap(event: MotionEvent): Boolean {
        val delay = GlassParams.TAB_SWITCH_DELAY_MS
        // Con hilo propio basta con esperar a que la capa salga en pantalla.
        val offThread = motion is OffThreadPill
        if (!offThread && delay <= 0L) return false
        // Si ya fue pulsación larga, Instagram la manejó: no tocar nada.
        if (event.eventTime - event.downTime >= ViewConfiguration.getLongPressTimeout()) return false
        toBar(event.x, event.y)
        val index = tabAt(point[0], point[1]) ?: return false
        if (index == motion.index) return false // misma pestaña: doble toque, subir al inicio...
        if (LayoutGuard.nameOf(tabs[index]) in GlassParams.NO_PILL_TABS) return false

        val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
        forward(cancel)
        cancel.recycle()
        motion.animateTo(index)
        scheduleTap(tabs[index], if (offThread) 0L else delay)
        return true
    }

    /**
     * Entrega un toque a [tab] más tarde. Con hilo propio y [delay] 0, en
     * cuanto el frame que oculta el overlay y muestra la capa llegue a
     * pantalla: si Instagram se bloquea después, la capa sigue moviéndose sola.
     */
    private fun scheduleTap(tab: View, delay: Long) {
        flushPendingTap()
        val tap = object : Runnable {
            override fun run() {
                // Ya entregado (por flushPendingTap) o reemplazado por otro toque.
                if (pendingTap !== this) return
                pendingTap = null
                safe("toque diferido") { if (bar.isShown) tapTab(tab) }
            }
        }
        pendingTap = tap
        if (delay <= 0L && motion is OffThreadPill) {
            bar.viewTreeObserver.registerFrameCommitCallback { post(tap) }
            bar.invalidate()
        } else {
            postDelayed(tap, delay)
        }
    }

    private fun flushPendingTap() {
        val tap = pendingTap ?: return
        removeCallbacks(tap)
        tap.run()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(exploreLongPressRunnable)
        pendingTap?.let(::removeCallbacks)
        pendingTap = null
        super.onDetachedFromWindow()
    }

    /** La pestaña bajo un punto en coordenadas de la barra. */
    private fun tabAt(x: Float, y: Float): Int? {
        val index = tabs.indexOfFirst { tab ->
            tab.visibility == VISIBLE &&
                x >= tab.left && x < tab.right && y >= tab.top && y < tab.bottom
        }
        return index.takeIf { it >= 0 }
    }

    /** Un toque sintético en el centro de [tab], entregado a la barra. */
    private fun tapTab(tab: View) {
        val x = tab.left + tab.width / 2f
        val y = tab.top + tab.height / 2f
        val now = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0)
        val up = MotionEvent.obtain(now, now, MotionEvent.ACTION_UP, x, y, 0)
        bar.dispatchTouchEvent(down)
        bar.dispatchTouchEvent(up)
        down.recycle()
        up.recycle()
    }

    /**
     * Reenvía [event] a la barra, pasado a sus coordenadas. Igual que hace
     * ViewGroup: restar la posición y deshacer la transformación (la barra
     * puede estar desplazada o escalada por [press]).
     */
    private fun forward(event: MotionEvent) {
        val copy = MotionEvent.obtain(event)
        copy.offsetLocation((left - bar.left).toFloat(), (top - bar.top).toFloat())
        if (!bar.matrix.isIdentity) {
            bar.matrix.invert(inverse)
            copy.transform(inverse)
        }
        bar.dispatchTouchEvent(copy)
        copy.recycle()
    }

    /** Pasa un punto de esta capa a coordenadas de la barra; queda en [point]. */
    private fun toBar(x: Float, y: Float) {
        point[0] = x + left - bar.left
        point[1] = y + top - bar.top
        if (!bar.matrix.isIdentity) {
            bar.matrix.invert(inverse)
            inverse.mapPoints(point)
        }
    }

    private fun overBar(event: MotionEvent): Boolean {
        bar.getHitRect(hitRect)
        if (!hitRect.contains((event.x + left).toInt(), (event.y + top).toInt())) return false
        if (!vertical || tabs.isEmpty()) return true
        // La columna lateral es mucho más alta que las pestañas: solo cuenta la cápsula.
        toBar(event.x, event.y)
        return point[1] >= tabs.first().top - slop && point[1] <= tabs.last().bottom + slop
    }

    /** Desplazamiento del dedo desde que tocó, en el eje de las pestañas. */
    private fun along(event: MotionEvent): Float =
        if (vertical) event.y - downY else event.x - downX

    /** Distancia entre los centros de dos pestañas vecinas. */
    private fun tabStep(): Float = when {
        tabs.size < 2 -> 0f
        vertical -> abs((tabs[1].top + tabs[1].height / 2f) - (tabs[0].top + tabs[0].height / 2f))
        else -> abs((tabs[1].left + tabs[1].width / 2f) - (tabs[0].left + tabs[0].width / 2f))
    }

    private fun direction() = if (!vertical && bar.layoutDirection == LAYOUT_DIRECTION_RTL) -1f else 1f

    private companion object {
        const val SWITCH_THRESHOLD = 0.3f
        const val EDGE_RESISTANCE = 0.33f
        /** A más de media pestaña de la píldora, el dedo "la toma" y ella salta a él. */
        const val GRAB_DISTANCE = 0.5f
    }
}
