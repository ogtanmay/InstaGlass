package com.maciasdxv.igglass

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Superficie reutilizable de vidrio líquido (iOS 26 Liquid Glass) para menús
 * contextuales flotantes, diálogos y hojas inferiores.
 *
 * Captura en GPU ([RenderNode]) las vistas que hay detrás de [host], aplica
 * desenfoque -> saturación -> refracción de lente AGSL en los bordes, tinta
 * translúcida adaptable al tema y el brillo especular de [GlassRim].
 *
 * Si no hay vistas capturables (por ejemplo en ventanas independientes de
 * Dialog/PopupWindow donde el compositor del sistema aporta el blur detrás de
 * la ventana), mantiene la tinta translúcida, la sombra de profundidad y el
 * borde especular sin fallar.
 */
internal class GlassSurfaceDrawable(
    private val host: View,
    private val sources: () -> List<View>,
    private val themeColor: () -> Int,
    private val topCornersOnly: Boolean = false,
    private val cornerRadiusDp: () -> Float = { GlassParams.MENU_CORNER_RADIUS_DP },
    private val blurDp: () -> Float = { GlassParams.MENU_BLUR_DP },
    private val tintAlpha: () -> Float = {
        if (Color.luminance(themeColor()) <= 0.5f) GlassParams.MENU_TINT_ALPHA
        else GlassParams.MENU_TINT_ALPHA_LIGHT
    },
    private val rimAlpha: () -> Float = { GlassParams.MENU_RIM_ALPHA },
    private val lensAmountDp: () -> Float = { GlassParams.MENU_LENS_AMOUNT_DP },
    private val drawShadow: Boolean = true,
    private val customRecorder: ((Canvas) -> Unit)? = null,
) : Drawable() {

    private val density = host.resources.displayMetrics.density
    private fun dp(value: Float) = value * density

    private val scale = 0.5f
    private val backdrop = RenderNode("igglass-surface")
    private val shadowNode = RenderNode("igglass-surface-shadow")
    private var lensShader = RuntimeShader(
        if (GlassParams.CHROMATIC_ABERRATION) Shaders.REFRACTION_DISPERSION else Shaders.REFRACTION,
    )
    private var lensChromatic = GlassParams.CHROMATIC_ABERRATION
    private val rim = GlassRim(density)
    private val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val localPath = Path()
    private val rect = RectF()
    private val hostLoc = IntArray(2)
    private val srcLoc = IntArray(2)

    private var effectW = -1
    private var effectH = -1
    private var effectVersion = -1
    private var failed = false

    val isDark: Boolean
        get() = Color.luminance(themeColor()) <= 0.5f

    private val hasBackdrop: Boolean
        get() = customRecorder != null || sources().isNotEmpty()

    /** Regraba el fondo detrás de [host]. Llamar en cada frame o antes de invalidar. */
    fun updateBackdrop() {
        if (failed || !hasBackdrop || !host.isAttachedToWindow) return
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return
        try {
            record(b.width().toFloat(), b.height().toFloat())
        } catch (t: Throwable) {
            failed = true
            GlassLog.w("superficie de vidrio falló al capturar el fondo; queda translúcida", t)
            invalidateSelf()
        }
    }

    private fun record(bw: Float, bh: Float) {
        val w = ceil(bw * scale).toInt().coerceAtLeast(1)
        val h = ceil(bh * scale).toInt().coerceAtLeast(1)

        backdrop.setPosition(0, 0, w, h)
        val rec = backdrop.beginRecording(w, h)
        try {
            rec.drawColor(themeColor())
            rec.scale(scale, scale)
            if (customRecorder != null) {
                customRecorder.invoke(rec)
            } else {
                host.getLocationOnScreen(hostLoc)
                rec.translate(-bounds.left.toFloat(), -bounds.top.toFloat())
                for (view in sources()) {
                    if (!view.isShown || view === host || isAncestor(view, host)) continue
                    view.getLocationOnScreen(srcLoc)
                    val dx = (srcLoc[0] - hostLoc[0]).toFloat()
                    val dy = (srcLoc[1] - hostLoc[1]).toFloat()
                    rec.save()
                    rec.translate(dx, dy)
                    view.draw(rec)
                    rec.restore()
                }
            }
        } finally {
            backdrop.endRecording()
        }

        if (w != effectW || h != effectH || effectVersion != Settings.version) {
            backdrop.setRenderEffect(effectFor(w, h))
            effectW = w
            effectH = h
            effectVersion = Settings.version
        }
    }

    private fun isAncestor(candidate: View, target: View): Boolean {
        var p = target.parent
        while (p is View) {
            if (p === candidate) return true
            p = p.parent
        }
        return false
    }

    private fun effectFor(w: Int, h: Int): RenderEffect? {
        val blurPx = (dp(blurDp()) * scale).coerceAtLeast(0f)
        var effect: RenderEffect? = if (blurPx > 0.5f) {
            RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
        } else {
            null
        }

        val saturation = ColorMatrix().apply { setSaturation(1.75f) }
        val satEffect = RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(saturation))
        effect = if (effect != null) RenderEffect.createChainEffect(satEffect, effect) else satEffect

        val lensAmt = dp(lensAmountDp()) * scale
        if (lensAmt > 0.5f) {
            if (lensChromatic != GlassParams.CHROMATIC_ABERRATION) {
                lensChromatic = GlassParams.CHROMATIC_ABERRATION
                lensShader = RuntimeShader(
                    if (lensChromatic) Shaders.REFRACTION_DISPERSION else Shaders.REFRACTION,
                )
            }
            val radii = scaledCornerRadii(w.toFloat(), h.toFloat(), scale)
            lensShader.apply {
                setFloatUniform("size", w.toFloat(), h.toFloat())
                setFloatUniform("offset", 0f, 0f)
                setFloatUniform("cornerRadii", radii)
                setFloatUniform("refractionHeight", dp(20f) * scale)
                setFloatUniform("refractionAmount", -lensAmt)
                setFloatUniform("depthEffect", 0.85f)
                if (lensChromatic) setFloatUniform("chromaticAberration", 0.95f)
            }
            val lensEffect = RenderEffect.createRuntimeShaderEffect(lensShader, "content")
            effect = RenderEffect.createChainEffect(lensEffect, effect)
        }
        return effect
    }

    private fun cornerRadiiPx(w: Float, h: Float): FloatArray {
        val maxR = minOf(w, h) / 2f
        val r = dp(cornerRadiusDp()).coerceIn(0f, maxR)
        return if (topCornersOnly) {
            floatArrayOf(r, r, 0f, 0f)
        } else {
            floatArrayOf(r, r, r, r)
        }
    }

    private fun scaledCornerRadii(w: Float, h: Float, s: Float): FloatArray {
        val raw = cornerRadiiPx(w / s, h / s)
        return floatArrayOf(raw[0] * s, raw[1] * s, raw[2] * s, raw[3] * s)
    }

    private fun buildPath(w: Float, h: Float) {
        val r = cornerRadiiPx(w, h)
        val pathRadii = floatArrayOf(r[0], r[0], r[1], r[1], r[2], r[2], r[3], r[3])
        rect.set(0f, 0f, w, h)
        localPath.rewind()
        localPath.addRoundRect(rect, pathRadii, Path.Direction.CW)
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return

        buildPath(w, h)

        if (drawShadow && !host.clipToOutline && canvas.isHardwareAccelerated) {
            drawOuterShadow(canvas, b.left.toFloat(), b.top.toFloat(), w, h)
        }

        canvas.save()
        canvas.translate(b.left.toFloat(), b.top.toFloat())
        canvas.clipPath(localPath)

        if (!failed && canvas.isHardwareAccelerated && hasBackdrop) {
            canvas.save()
            canvas.scale(1f / scale, 1f / scale)
            canvas.drawRenderNode(backdrop)
            canvas.restore()
        }

        val tint = if (isDark) 0xFF101318.toInt() else Color.WHITE
        val baseAlpha = tintAlpha().coerceIn(0f, 1f)
        // Sin captura detrás, subir ligeramente la densidad manteniendo transparencia suave.
        val effectiveAlpha = if (!hasBackdrop || failed || !canvas.isHardwareAccelerated) {
            (baseAlpha + 0.12f).coerceIn(0f, 0.78f)
        } else {
            baseAlpha
        }
        tintPaint.color = tint
        tintPaint.alpha = (effectiveAlpha * 255).roundToInt()
        canvas.drawRect(0f, 0f, w, h, tintPaint)

        val radii = cornerRadiiPx(w, h)
        val rAlpha = rimAlpha().coerceIn(0f, 1f)
        if (!isDark) {
            // En tema claro, un fino contorno neutro define la silueta del cristal sin tapar el brillo.
            rim.drawEdge(canvas, localPath, (rAlpha * 0.14f).coerceAtMost(0.16f), Color.BLACK)
        }
        rim.drawEdge(canvas, localPath, (rAlpha * (if (isDark) 0.28f else 0.42f)).coerceAtMost(0.45f))
        if (canvas.isHardwareAccelerated) {
            rim.draw(canvas, localPath, w, h, radii, rAlpha)
        }

        canvas.restore()
    }

    private fun drawOuterShadow(canvas: Canvas, left: Float, top: Float, w: Float, h: Float) {
        val blur = dp(18f)
        val offsetY = dp(6f)
        val margin = ceil(blur * 2.2f).toInt()
        shadowPaint.alpha = ((if (isDark) 0.42f else 0.18f) * 255).roundToInt()
        shadowNode.setPosition(0, 0, w.roundToInt() + 2 * margin, h.roundToInt() + 2 * margin)
        val rec = shadowNode.beginRecording()
        try {
            rec.translate(margin.toFloat(), margin + offsetY)
            rec.drawPath(localPath, shadowPaint)
        } finally {
            shadowNode.endRecording()
        }
        shadowNode.setRenderEffect(RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.DECAL))

        canvas.save()
        canvas.translate(left - margin, top - margin)
        canvas.drawRenderNode(shadowNode)
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
