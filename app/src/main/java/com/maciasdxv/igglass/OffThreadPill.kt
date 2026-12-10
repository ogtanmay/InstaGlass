package com.maciasdxv.igglass

import android.annotation.SuppressLint
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.RectF
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.Surface
import android.view.SurfaceControl
import android.view.View

/**
 * La píldora animada fuera del hilo principal.
 *
 * La primera vez que se abre una pestaña, Instagram bloquea su hilo principal
 * 300-650 ms armándola. Una animación en ese hilo se congela y luego salta.
 * Aquí la física ([PillMotion]) corre en un hilo propio con su propio
 * Choreographer, y cada frame se dibuja en una capa propia del compositor,
 * hija de la ventana de Instagram: el compositor la muestra aunque Instagram
 * no dibuje nada.
 *
 * Solo mientras se mueve. En reposo la píldora vuelve al overlay de la barra
 * ([GlassPillDrawable]), que queda bien tapado si una hoja de Instagram se
 * pone encima. El relevo overlay ↔ capa se hace en el mismo frame con
 * applyTransactionOnDraw, así nunca se ven dos píldoras.
 *
 * Hilos: los métodos de [PillControl] y [syncGeometry] se llaman desde el
 * hilo principal; [motion] solo se toca en el hilo de la píldora.
 */
internal class OffThreadPill private constructor(
    private val bar: View,
    private val drawable: GlassPillDrawable,
    initialIndex: Int,
    /** La capa actual. Se reemplaza si la barra cambia de tamaño (ver [resizeLayer]). Solo hilo principal. */
    private var layer: SurfaceControl,
    /** Dónde dibuja el hilo de la píldora; se reemplaza junto con [layer]. */
    @Volatile private var surface: Surface,
    initialWidth: Int,
    initialHeight: Int,
) : PillControl {

    private val main = Handler(Looper.getMainLooper())
    private val thread = HandlerThread("igglass-pill").apply { start() }
    private val worker = Handler(thread.looper)

    // ---- Solo hilo de la píldora ----
    private lateinit var motion: PillMotion
    private val rect = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val transform = Matrix()
    /** Última orden ejecutada (ver [seq]). */
    private var workerSeq = 0
    private var wasMoving = false

    // ---- Compartido: escrito en el principal, leído en el de la píldora ----
    @Volatile private var geometry: PillGeometry? = null
    @Volatile private var barMatrix = FloatArray(9).also { Matrix.IDENTITY_MATRIX.getValues(it) }
    @Volatile private var fillColor = 0
    /** La vuelta de la barra en el RenderThread, si hay una en curso (ver [followBarRelease]). */
    @Volatile private var barAnim: BarReleaseAnim? = null

    // ---- Solo hilo principal ----
    override var index = initialIndex
        private set
    override var isDragging = false
        private set
    override var stepDp = 0f
        set(value) {
            field = value
            worker.post { motion.stepDp = value }
        }

    /** Cada orden la incrementa: un "ya terminé" viejo no debe apagar una animación nueva. */
    private var seq = 0
    /** La capa está visible y el overlay oculto. */
    private var layerShown = false
    private var positionX = Int.MIN_VALUE
    private var positionY = Int.MIN_VALUE
    private var bufferW = initialWidth
    private var bufferH = initialHeight
    private val loc = IntArray(2)
    private var released = false

    init {
        worker.post {
            motion = PillMotion(initialIndex) { safe("frame píldora (hilo propio)") { onWorkerFrame() } }
        }
    }

    // ---- PillControl (hilo principal) ----

    override fun animateTo(next: Int) {
        if (next == index && !isDragging) return
        index = next
        command { motion.animateTo(next) }
    }

    override fun startDrag() {
        isDragging = true
        command { motion.startDrag() }
    }

    override fun dragTo(position: Float) {
        worker.post { motion.dragTo(position) }
    }

    override fun release(next: Int) {
        isDragging = false
        index = next
        command { motion.release(next) }
    }

    override fun stop() {
        if (released) return
        released = true
        worker.post {
            safe("parar píldora") { motion.stop() }
            thread.quitSafely()
        }
        safe("liberar capa de la píldora") {
            SurfaceControl.Transaction().reparent(layer, null).apply()
            layer.release()
            surface.release()
        }
    }

    /**
     * La barra vuelve a su tamaño en el RenderThread ([BarPressEffect]). La
     * foto de [syncGeometry] ya tiene el valor final (y si Instagram está
     * bloqueado ni se actualiza): mientras dure, la capa calcula la
     * transformación con la misma curva, así píldora y cápsula van juntas.
     * null = se interrumpió (un dedo nuevo): volver a la foto.
     */
    fun followBarRelease(anim: BarReleaseAnim?) {
        if (released) return
        barAnim = anim
        if (anim != null) worker.post { safe("frames vuelta barra") { barFrame() } }
    }

    private val barFrameCallback = android.view.Choreographer.FrameCallback {
        safe("frame vuelta barra") { barFrame() }
    }

    /** Redibuja la capa mientras la barra vuelve, si la píldora no lo está haciendo ya. */
    private fun barFrame() {
        val anim = barAnim ?: return
        if (motion.isFlat) draw()
        if (anim.isRunning(SystemClock.uptimeMillis())) {
            android.view.Choreographer.getInstance().postFrameCallback(barFrameCallback)
        }
    }

    /** Pasa el relevo a la capa (si no lo tiene ya) y ejecuta [block] en el hilo de la píldora. */
    private fun command(block: () -> Unit) {
        if (released) return
        val mySeq = ++seq
        if (!showLayer()) GlassLog.w("capa de la píldora sin ventana; este movimiento no se verá animado")
        worker.post {
            workerSeq = mySeq
            block()
            // Dibujar ya el estado inicial: la capa se hace visible en el
            // próximo frame y no debe mostrar un búfer viejo o vacío.
            safe("primer frame píldora") { draw() }
            // La orden no puso nada en movimiento (ya estaba ahí): devolver el
            // relevo ya, o el overlay quedaría oculto esperando un final que no llega.
            if (motion.isFlat) {
                wasMoving = false
                main.post { safe("relevo al overlay") { onSettled(mySeq) } }
            }
        }
    }

    /**
     * Foto de la barra para el hilo de la píldora, y la capa colocada sobre
     * ella. Llamar en cada OnPreDraw de la barra.
     */
    fun syncGeometry(tabs: List<View>, vertical: Boolean) {
        if (released) return
        val g = PillGeometry.of(bar, tabs, vertical)
        if (!g.sameAs(geometry)) geometry = g
        fillColor = drawable.restFillColor()
        val m = FloatArray(9).also { bar.matrix.getValues(it) }
        if (!m.contentEquals(barMatrix)) barMatrix = m

        val parent = bar.parent as? View ?: return
        parent.getLocationInWindow(loc)
        val x = loc[0] + bar.left
        val y = loc[1] + bar.top
        val w = bar.width.coerceAtLeast(1)
        val h = bar.height.coerceAtLeast(1)
        if (x == positionX && y == positionY && w == bufferW && h == bufferH) return
        val root = bar.rootSurfaceControl ?: return
        positionX = x
        positionY = y
        if (w != bufferW || h != bufferH) {
            resizeLayer(root, w, h)
            return
        }
        root.applyTransactionOnDraw(SurfaceControl.Transaction().setPosition(layer, x.toFloat(), y.toFloat()))
    }

    /**
     * La barra cambió de tamaño (al girar la pantalla). setBufferSize no
     * cambia el búfer del Surface en el que dibuja el hilo de la píldora: el
     * compositor estiraría el dibujo viejo. Se crea una capa nueva del tamaño
     * correcto, se cambia en el mismo frame y la vieja se libera después de que
     * el hilo de la píldora deje de usarla.
     */
    private fun resizeLayer(root: android.view.AttachedSurfaceControl, w: Int, h: Int) {
        val newLayer = buildLayer(w, h)
        val t = root.buildReparentTransaction(newLayer) ?: run {
            newLayer.release()
            return
        }
        t.setLayer(newLayer, LAYER_Z)
        t.setPosition(newLayer, positionX.toFloat(), positionY.toFloat())
        t.setVisibility(newLayer, layerShown)
        val oldLayer = layer
        t.setVisibility(oldLayer, false)
        val newSurface = Surface(newLayer)
        layer = newLayer
        bufferW = w
        bufferH = h
        root.applyTransactionOnDraw(t)
        GlassLog.i("capa de la píldora: nuevo tamaño ${w}x$h")
        worker.post {
            val oldSurface = surface
            surface = newSurface
            safe("redibujar capa nueva") { draw() }
            safe("liberar capa vieja") {
                oldSurface.release()
                SurfaceControl.Transaction().reparent(oldLayer, null).apply()
                oldLayer.release()
            }
        }
    }

    /**
     * Da el relevo a la capa. Devuelve false si no se pudo (la ventana no tiene
     * superficie ahora): entonces el overlay sigue pintando.
     */
    private fun showLayer(): Boolean {
        if (layerShown) return true
        val root = bar.rootSurfaceControl ?: return false
        // Volver a colgarla de la ventana cada vez: al salir y volver a Instagram
        // Android recrea la superficie de la ventana y la capa quedaría huérfana
        // (existe, pero fuera de pantalla).
        val t = root.buildReparentTransaction(layer) ?: return false
        t.setLayer(layer, LAYER_Z)
        if (positionX != Int.MIN_VALUE) t.setPosition(layer, positionX.toFloat(), positionY.toFloat())
        t.setVisibility(layer, true)
        layerShown = true
        drawable.hiddenForLayer = true
        // El mismo frame que deja de pintar el overlay muestra la capa.
        root.applyTransactionOnDraw(t)
        drawable.invalidateSelf()
        bar.invalidate()
        return true
    }

    /** El hilo de la píldora avisa que quedó quieta tras la orden [doneSeq]. */
    private fun onSettled(doneSeq: Int) {
        if (released || doneSeq != seq || isDragging) return
        // El overlay vuelve siempre, aunque la ventana no tenga superficie ahora.
        drawable.hiddenForLayer = false
        drawable.restIndex = index
        drawable.invalidateSelf()
        bar.invalidate()
        if (!layerShown) return
        layerShown = false
        val t = SurfaceControl.Transaction().setVisibility(layer, false)
        val root = bar.rootSurfaceControl
        if (root != null) root.applyTransactionOnDraw(t) else t.apply()
    }

    /**
     * Un frame (hilo de la píldora): dibujar la píldora en la capa. Si quedó
     * quieta, avisar al hilo principal para devolver el relevo al overlay.
     */
    private fun onWorkerFrame() {
        draw()
        val moving = !motion.isFlat
        if (wasMoving && !moving) {
            val done = workerSeq
            main.post { safe("relevo al overlay") { onSettled(done) } }
        }
        wasMoving = moving
    }

    private fun draw() {
        val g = geometry ?: return
        val canvas = surface.lockHardwareCanvas()
        try {
            canvas.drawColor(0, PorterDuff.Mode.CLEAR)
            // La presión del dedo escala y desplaza la barra: la capa la sigue.
            val anim = barAnim
            val now = SystemClock.uptimeMillis()
            if (anim != null && anim.isRunning(now)) anim.matrixAt(now, transform) else transform.setValues(barMatrix)
            canvas.concat(transform)
            if (g.layout(rect, motion)) {
                val radius = minOf(rect.width(), rect.height()) / 2f
                paint.color = fillColor
                canvas.drawRoundRect(rect, radius, radius, paint)
            }
        } finally {
            surface.unlockCanvasAndPost(canvas)
        }
    }

    companion object {
        /**
         * Crea la capa sobre [bar]; null si no se puede (la barra aún sin
         * ventana, o el sistema no lo permite): entonces la píldora sigue en
         * el hilo principal, como antes.
         */
        fun create(bar: View, drawable: GlassPillDrawable, initialIndex: Int): OffThreadPill? = try {
            val root = bar.rootSurfaceControl ?: throw IllegalStateException("barra sin ventana")
            val w = bar.width.coerceAtLeast(1)
            val h = bar.height.coerceAtLeast(1)
            val layer = buildLayer(w, h)
            val t = root.buildReparentTransaction(layer)
                ?: throw IllegalStateException("la ventana no admite capas hijas")
            t.setLayer(layer, LAYER_Z)
            root.applyTransactionOnDraw(t)
            OffThreadPill(bar, drawable, initialIndex, layer, Surface(layer), w, h).also {
                GlassLog.i("píldora en hilo propio: capa ${w}x$h")
            }
        } catch (t: Throwable) {
            GlassLog.w("píldora en hilo propio no disponible; sigue en el hilo principal", t)
            null
        }

        /** Encima del contenido de la ventana. */
        private const val LAYER_Z = 1_000

        @SuppressLint("WrongConstant")
        private fun buildLayer(w: Int, h: Int): SurfaceControl = SurfaceControl.Builder()
            .setName("igglass-pill")
            .setBufferSize(w, h)
            .setFormat(PixelFormat.TRANSLUCENT)
            .setHidden(true)
            .build()
    }
}
