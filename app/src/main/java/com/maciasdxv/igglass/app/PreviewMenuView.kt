package com.maciasdxv.igglass.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.CornerPathEffect
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.maciasdxv.igglass.ContextMenuOverlay
import com.maciasdxv.igglass.GlassParams
import com.maciasdxv.igglass.GlassSurfaceDrawable
import com.maciasdxv.igglass.safe
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Vista previa en vivo para la sección "Menus & Modals":
 * muestra en tiempo real la tarjeta peek con encabezado de autor, el menú
 * flotante translúcido con iconos a la izquierda + etiquetas y bordes
 * especulares suaves, la vista en cuadrícula y una hoja modal translúcida.
 *
 * Lee [GlassParams] en cada frame para que cualquier deslizador se refleje
 * al instante.
 */
@SuppressLint("ViewConstructor")
internal class PreviewMenuView(context: Context) : FrameLayout(context) {

    enum class Mode(val label: String) {
        POST("Post"),
        GRID("Grid"),
        MODAL("Modal"),
    }

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density
    private fun dpx(v: Float) = (v * density).roundToInt()

    var light = false
        set(value) {
            if (field == value) return
            field = value
            setBackgroundColor(themeColor)
            rebuildGlassCards()
            invalidate()
        }

    var mode = Mode.POST
        set(value) {
            if (field == value) return
            field = value
            updateModeVisibility()
            invalidate()
        }

    private val themeColor get() = if (light) Color.WHITE else 0xFF0C1014.toInt()
    private var menuDismissedByTap = false

    private val backdropView = SampleFeedOrGridView(context, { light }, { mode == Mode.GRID })
    private val backdropNode = RenderNode("igglass-preview-menu-bg")
    private val rawBackdropNode = RenderNode("igglass-preview-menu-raw")
    private val backdropScale = 0.35f
    private val rawBackdropScale = 0.5f
    private var appliedBlur = -1f
    private val scrimPaint = Paint()

    // Tarjeta peek con encabezado de autor + menú flotante con iconos a la izquierda.
    private val contextStage: FrameLayout
    private val peekCard: PeekThumbView
    private val menuCard: LinearLayout
    private val menuGlass: GlassSurfaceDrawable

    // Hoja modal translúcida (modo Modal).
    private val modalSheet: LinearLayout
    private val modalGlass: GlassSurfaceDrawable

    private val preDraw = ViewTreeObserver.OnPreDrawListener {
        safe("vista previa menús") { onPreDraw() }
        true
    }

    init {
        setBackgroundColor(themeColor)
        setWillNotDraw(false)
        clipChildren = true
        clipToPadding = false

        addView(backdropView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        contextStage = object : FrameLayout(context) {
            override fun dispatchDraw(canvas: Canvas) {
                if (!menuDismissedByTap && canvas.isHardwareAccelerated) {
                    drawBlurredStageBackdrop(canvas)
                }
                super.dispatchDraw(canvas)
            }
        }.apply {
            clipChildren = false
            clipToPadding = false
        }
        addView(contextStage, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        peekCard = PeekThumbView(context, { light }, { mode == Mode.GRID })
        contextStage.addView(peekCard)

        menuCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val padV = dpx(4f)
            setPadding(dpx(4f), padV, dpx(4f), padV)
            clipChildren = true
            clipToPadding = true
            clipToOutline = true
            elevation = dp(18f)
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    val maxR = minOf(view.width, view.height) / 2f
                    val r = dp(GlassParams.MENU_CORNER_RADIUS_DP).coerceIn(0f, maxR)
                    outline.setRoundRect(0, 0, view.width, view.height, r)
                }
            }
        }
        menuGlass = GlassSurfaceDrawable(
            host = menuCard,
            sources = { emptyList() },
            themeColor = { themeColor },
            topCornersOnly = false,
            drawShadow = false,
            customRecorder = { rec -> recordStageBackdropFor(menuCard, rec) },
        )
        menuCard.background = menuGlass
        contextStage.addView(menuCard)

        modalSheet = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val padH = dpx(16f)
            setPadding(padH, dpx(10f), padH, dpx(12f))
        }
        modalGlass = GlassSurfaceDrawable(
            host = modalSheet,
            sources = { listOf(backdropView) },
            themeColor = { themeColor },
            topCornersOnly = true,
            cornerRadiusDp = { maxOf(GlassParams.MENU_CORNER_RADIUS_DP, 26f) },
            drawShadow = false,
        )
        modalSheet.background = modalGlass
        addView(
            modalSheet,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM),
        )

        rebuildGlassCards()
        updateModeVisibility()

        contextStage.setOnClickListener {
            if (mode == Mode.MODAL) return@setOnClickListener
            menuDismissedByTap = !menuDismissedByTap
            peekCard.visibility = if (menuDismissedByTap) INVISIBLE else VISIBLE
            menuCard.visibility = if (menuDismissedByTap) INVISIBLE else VISIBLE
            contextStage.invalidate()
        }
        backdropView.setOnLongClickListener {
            if (menuDismissedByTap) {
                menuDismissedByTap = false
                peekCard.visibility = VISIBLE
                menuCard.visibility = VISIBLE
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                contextStage.invalidate()
                true
            } else {
                false
            }
        }
    }

    private fun rebuildGlassCards() {
        val fg = if (light) 0xFF111315.toInt() else Color.WHITE
        val muted = if (light) 0xFF5C6066.toInt() else 0xFFA2A8B0.toInt()

        menuCard.removeAllViews()
        val items = listOf(
            Triple("Like", ContextMenuOverlay.GlyphKind.HEART, fg),
            Triple("Comment", ContextMenuOverlay.GlyphKind.COMMENT, fg),
            Triple("Share", ContextMenuOverlay.GlyphKind.SHARE, fg),
            Triple("Save", ContextMenuOverlay.GlyphKind.BOOKMARK, fg),
        )
        items.forEachIndexed { idx, (label, glyph, color) ->
            if (idx > 0) {
                val div = View(context).apply {
                    setBackgroundColor(if (light) Color.argb(20, 0, 0, 0) else Color.argb(24, 255, 255, 255))
                }
                menuCard.addView(
                    div,
                    LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 1).apply {
                        leftMargin = dpx(10f)
                        rightMargin = dpx(10f)
                    },
                )
            }
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpx(12f), dpx(7f), dpx(12f), dpx(7f))
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    Toast.makeText(context, "$label selected", Toast.LENGTH_SHORT).show()
                }
            }
            row.addView(
                PreviewGlyphView(context, glyph, color),
                LinearLayout.LayoutParams(dpx(18f), dpx(18f)).apply {
                    rightMargin = dpx(10f)
                },
            )
            row.addView(
                TextView(context).apply {
                    text = label
                    textSize = 13.5f
                    typeface = Typeface.create(Typeface.DEFAULT, 500, false)
                    setTextColor(color)
                    setSingleLine()
                },
                LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f),
            )
            menuCard.addView(row, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }

        modalSheet.removeAllViews()
        val handle = View(context).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(3f)
                setColor(if (light) Color.argb(55, 0, 0, 0) else Color.argb(70, 255, 255, 255))
            }
        }
        modalSheet.addView(
            handle,
            LinearLayout.LayoutParams(dpx(36f), dpx(4f)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dpx(10f)
            },
        )
        val sheetTitle = TextView(context).apply {
            text = "Share post"
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, 600, false)
            setTextColor(fg)
            setPadding(0, 0, 0, dpx(6f))
        }
        modalSheet.addView(sheetTitle)

        listOf("Add to story" to "Share with friends", "Copy link" to "instagram.com/p/glass").forEach { (t, sub) ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpx(12f), dpx(8f), dpx(12f), dpx(8f))
                background = GradientDrawable().apply {
                    cornerRadius = dp(12f)
                    setColor(if (light) Color.argb(14, 0, 0, 0) else Color.argb(20, 255, 255, 255))
                }
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    Toast.makeText(context, "$t tapped", Toast.LENGTH_SHORT).show()
                }
            }
            row.addView(TextView(context).apply {
                text = t
                textSize = 13.5f
                typeface = Typeface.create(Typeface.DEFAULT, 500, false)
                setTextColor(fg)
            })
            row.addView(TextView(context).apply {
                text = sub
                textSize = 11.5f
                setTextColor(muted)
            })
            modalSheet.addView(
                row,
                LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dpx(6f)
                },
            )
        }
    }

    private fun updateModeVisibility() {
        val isModal = mode == Mode.MODAL
        contextStage.visibility = if (isModal) GONE else VISIBLE
        modalSheet.visibility = if (isModal) VISIBLE else GONE
        menuDismissedByTap = false
        peekCard.visibility = VISIBLE
        menuCard.visibility = VISIBLE
        peekCard.invalidate()
        backdropView.invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnPreDrawListener(preDraw)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnPreDrawListener(preDraw)
        super.onDetachedFromWindow()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        val w = right - left
        val h = bottom - top
        if (w <= 0 || h <= 0) return

        val pad = dpx(14f)
        val gap = dpx(12f)
        val menuW = dpx(164f).coerceAtMost((w - pad * 2) / 2)
        menuCard.measure(
            MeasureSpec.makeMeasureSpec(menuW, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
        )
        val mh = menuCard.measuredHeight.coerceAtMost(h - pad * 2)

        val availPeekW = (w - pad * 2 - gap - menuW).coerceAtLeast(dpx(108f))
        val peekW = availPeekW.coerceAtMost(h - pad * 2 + dpx(24f))
        val peekH = (h - pad * 2).coerceAtMost(peekW + dpx(26f))
        val peekTop = (h - peekH) / 2
        val menuTop = (h - mh) / 2
        val totalW = peekW + gap + menuW
        val startX = (w - totalW) / 2

        peekCard.layout(startX, peekTop, startX + peekW, peekTop + peekH)
        menuCard.layout(startX + peekW + gap, menuTop, startX + totalW, menuTop + mh)
        menuGlass.setBounds(0, 0, menuCard.width, menuCard.height)
    }

    private fun onPreDraw() {
        val scale = GlassParams.PEEK_CARD_SCALE
        peekCard.pivotX = peekCard.width / 2f
        peekCard.pivotY = peekCard.height / 2f
        peekCard.scaleX = scale
        peekCard.scaleY = scale

        if (mode == Mode.MODAL) {
            modalGlass.updateBackdrop()
            modalGlass.invalidateSelf()
        } else if (!menuDismissedByTap) {
            recordStageBackdrop()
            menuGlass.updateBackdrop()
            menuGlass.invalidateSelf()
            contextStage.invalidate()
        }
    }

    private fun recordStageBackdrop() {
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return
        val bw = (w * backdropScale).roundToInt().coerceAtLeast(1)
        val bh = (h * backdropScale).roundToInt().coerceAtLeast(1)
        backdropNode.setPosition(0, 0, bw, bh)
        val rec = backdropNode.beginRecording(bw, bh)
        try {
            rec.drawColor(themeColor)
            rec.scale(backdropScale, backdropScale)
            backdropView.draw(rec)
        } finally {
            backdropNode.endRecording()
        }
        val blurPx = (dp(GlassParams.MENU_BACKDROP_BLUR_DP) * backdropScale).coerceAtLeast(0f)
        if (abs(blurPx - appliedBlur) >= 0.25f) {
            appliedBlur = blurPx
            backdropNode.setRenderEffect(
                if (blurPx > 0.5f) RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                else null,
            )
        }

        val rw = (w * rawBackdropScale).roundToInt().coerceAtLeast(1)
        val rh = (h * rawBackdropScale).roundToInt().coerceAtLeast(1)
        rawBackdropNode.setPosition(0, 0, rw, rh)
        val rawRec = rawBackdropNode.beginRecording(rw, rh)
        try {
            rawRec.drawColor(themeColor)
            rawRec.scale(rawBackdropScale, rawBackdropScale)
            backdropView.draw(rawRec)
        } finally {
            rawBackdropNode.endRecording()
        }
    }

    private fun drawBlurredStageBackdrop(canvas: Canvas) {
        canvas.save()
        canvas.scale(1f / backdropScale, 1f / backdropScale)
        canvas.drawRenderNode(backdropNode)
        canvas.restore()

        val dimAlpha = (GlassParams.MENU_BACKDROP_DIM * 255).roundToInt().coerceIn(0, 255)
        if (dimAlpha > 0) {
            scrimPaint.color = Color.argb(dimAlpha, 0, 0, 0)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrimPaint)
        }
    }

    private fun recordStageBackdropFor(target: View, rec: Canvas) {
        rec.translate(-target.left.toFloat(), -target.top.toFloat())
        rec.save()
        rec.scale(1f / rawBackdropScale, 1f / rawBackdropScale)
        rec.drawRenderNode(rawBackdropNode)
        rec.restore()
    }

    /** Tarjeta peek unificada con encabezado de autor (avatar + usuario) y media redondeada. */
    private class PeekThumbView(
        context: Context,
        private val light: () -> Boolean,
        private val isGrid: () -> Boolean,
    ) : View(context) {
        private val density = resources.displayMetrics.density
        private fun dp(v: Float) = v * density
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.WHITE
            strokeWidth = dp(0.8f)
        }
        private val rect = RectF()
        private val src = android.graphics.Rect()
        private val clipPath = Path()
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, 600, false)
            textSize = dp(11f)
        }

        init {
            clipToOutline = true
            elevation = dp(14f)
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(18f))
                }
            }
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val dark = !light()

            val headerH = dp(30f)
            headerPaint.color = if (dark) 0xFF1A1C20.toInt() else 0xFFF7F8FA.toInt()
            canvas.drawRect(0f, 0f, w, headerH, headerPaint)

            val avSize = dp(18f)
            val cx = dp(8f) + avSize / 2f
            val cy = headerH / 2f
            val avatar = PreviewPosts.avatar
            if (avatar != null) {
                canvas.save()
                clipPath.rewind()
                clipPath.addCircle(cx, cy, avSize / 2f, Path.Direction.CW)
                canvas.clipPath(clipPath)
                rect.set(cx - avSize / 2f, cy - avSize / 2f, cx + avSize / 2f, cy + avSize / 2f)
                canvas.drawBitmap(avatar, null, rect, paint)
                canvas.restore()
            } else {
                paint.color = 0xFF8E8E93.toInt()
                canvas.drawCircle(cx, cy, avSize / 2f, paint)
            }
            textPaint.color = if (dark) Color.WHITE else 0xFF111315.toInt()
            val fm = textPaint.fontMetrics
            val ty = headerH / 2f - (fm.ascent + fm.descent) / 2f
            canvas.drawText(PreviewPosts.CREATOR, dp(8f) + avSize + dp(6f), ty, textPaint)

            val img = PreviewPosts.images.getOrNull(if (isGrid()) 1 else 0)
            rect.set(0f, headerH, w, h)
            if (img != null) {
                val scale = maxOf(w / img.width, (h - headerH) / img.height)
                val sw = (w / scale).toInt()
                val sh = ((h - headerH) / scale).toInt()
                val sx = (img.width - sw) / 2
                val sy = (img.height - sh) / 2
                src.set(sx, sy, sx + sw, sy + sh)
                canvas.drawBitmap(img, src, rect, paint)
            } else {
                paint.shader = LinearGradient(0f, headerH, w, h, 0xFF833AB4.toInt(), 0xFFE1306C.toInt(), Shader.TileMode.CLAMP)
                canvas.drawRect(rect, paint)
                paint.shader = null
            }

            rimPaint.alpha = if (light()) 90 else 65
            canvas.drawRoundRect(
                dp(0.4f), dp(0.4f), w - dp(0.4f), h - dp(0.4f),
                dp(18f), dp(18f), rimPaint,
            )
        }
    }

    /** Glifo vectorial para las filas de vista previa. */
    private class PreviewGlyphView(
        context: Context,
        private val kind: ContextMenuOverlay.GlyphKind,
        color: Int,
    ) : View(context) {
        private val density = resources.displayMetrics.density
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.7f * density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            this.color = color
            pathEffect = CornerPathEffect(1f * density)
        }
        private val path = Path()
        private val heartTemplate = androidx.core.graphics.PathParser.createPathFromPathData(
            "M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09" +
                "C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z",
        )
        private val matrix = android.graphics.Matrix()

        override fun onDraw(canvas: Canvas) {
            val s = minOf(width, height).toFloat()
            if (s <= 0f) return
            when (kind) {
                ContextMenuOverlay.GlyphKind.HEART -> {
                    val k = s / 22f
                    matrix.setTranslate(-1f, -2f)
                    matrix.postScale(k, k)
                    path.rewind()
                    heartTemplate.transform(matrix, path)
                    canvas.drawPath(path, stroke)
                }
                ContextMenuOverlay.GlyphKind.COMMENT -> {
                    canvas.drawCircle(s * 0.5f, s * 0.48f, s * 0.38f, stroke)
                    canvas.drawLine(s * 0.22f, s * 0.78f, s * 0.08f, s * 0.92f, stroke)
                }
                ContextMenuOverlay.GlyphKind.SHARE -> {
                    path.rewind()
                    path.moveTo(s * 0.46f, s * 0.62f)
                    path.lineTo(s * 0.68f, s * 0.92f)
                    path.lineTo(s * 0.92f, s * 0.08f)
                    path.lineTo(s * 0.08f, s * 0.34f)
                    path.lineTo(s * 0.42f, s * 0.58f)
                    path.lineTo(s * 0.60f, s * 0.40f)
                    canvas.drawPath(path, stroke)
                }
                ContextMenuOverlay.GlyphKind.BOOKMARK -> {
                    path.rewind()
                    path.moveTo(s * 0.18f, s * 0.10f)
                    path.lineTo(s * 0.82f, s * 0.10f)
                    path.lineTo(s * 0.82f, s * 0.92f)
                    path.lineTo(s * 0.50f, s * 0.65f)
                    path.lineTo(s * 0.18f, s * 0.92f)
                    path.close()
                    canvas.drawPath(path, stroke)
                }
                else -> Unit
            }
        }
    }

    /** Feed o cuadrícula 3×N animada en el fondo para demostrar el desenfoque y la refracción en vivo. */
    private class SampleFeedOrGridView(
        context: Context,
        private val light: () -> Boolean,
        private val isGrid: () -> Boolean,
    ) : View(context) {
        private val density = resources.displayMetrics.density
        private fun dp(v: Float) = v * density
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private val src = android.graphics.Rect()
        private var scroll = 0f
        private var lastFrame = SystemClock.uptimeMillis()

        override fun onDraw(canvas: Canvas) {
            val now = SystemClock.uptimeMillis()
            val dt = (now - lastFrame).coerceAtMost(80) / 1000f
            lastFrame = now
            scroll += dp(22f) * dt

            val images = PreviewPosts.images
            val bg = if (light()) Color.WHITE else 0xFF0C1014.toInt()
            canvas.drawColor(bg)

            if (isGrid()) {
                drawGrid(canvas, images)
            } else {
                drawFeed(canvas, images)
            }
            postInvalidateOnAnimation()
        }

        private fun drawGrid(canvas: Canvas, images: List<Bitmap>) {
            val cols = 3
            val gap = dp(2f)
            val cell = (width - gap * (cols - 1)) / cols
            val rows = 4
            val cycle = (cell + gap) * rows
            val offset = scroll % cycle
            var y = -offset
            var idx = 0
            while (y < height + cell) {
                for (c in 0 until cols) {
                    val x = c * (cell + gap)
                    rect.set(x, y, x + cell, y + cell)
                    drawPhotoOrGradient(canvas, rect, images.getOrNull(idx % maxOf(1, images.size)), idx)
                    idx++
                }
                y += cell + gap
            }
        }

        private fun drawFeed(canvas: Canvas, images: List<Bitmap>) {
            val w = width.toFloat()
            val postH = w * 0.65f + dp(44f)
            val count = maxOf(2, images.size)
            val cycle = postH * count
            val offset = scroll % cycle
            var y = -offset
            var idx = 0
            while (y < height + postH) {
                rect.set(0f, y + dp(34f), w, y + postH - dp(10f))
                drawPhotoOrGradient(canvas, rect, images.getOrNull(idx % count), idx)
                y += postH
                idx++
            }
        }

        private fun drawPhotoOrGradient(canvas: Canvas, dst: RectF, bmp: Bitmap?, idx: Int) {
            if (bmp != null) {
                val scale = maxOf(dst.width() / bmp.width, dst.height() / bmp.height)
                val sw = (dst.width() / scale).toInt()
                val sh = (dst.height() / scale).toInt()
                val sx = (bmp.width - sw) / 2
                val sy = (bmp.height - sh) / 2
                src.set(sx, sy, sx + sw, sy + sh)
                canvas.drawBitmap(bmp, src, dst, paint)
            } else {
                val c1 = if (idx % 2 == 0) 0xFF833AB4.toInt() else 0xFFFCAF45.toInt()
                val c2 = if (idx % 2 == 0) 0xFFFD1D1D.toInt() else 0xFFE1306C.toInt()
                paint.shader = LinearGradient(dst.left, dst.top, dst.right, dst.bottom, c1, c2, Shader.TileMode.CLAMP)
                canvas.drawRect(dst, paint)
                paint.shader = null
            }
        }
    }
}
