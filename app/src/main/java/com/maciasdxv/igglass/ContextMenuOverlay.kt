package com.maciasdxv.igglass

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.CornerPathEffect
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Choreographer
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Menú contextual flotante estilo iOS 26 Liquid Glass con tarjeta "peek":
 *
 *  1. Atenúa ligeramente el fondo conservando el color vivo detrás del menú.
 *  2. Eleva una tarjeta peek unificada con encabezado de autor (avatar +
 *     usuario) y captura GPU ([RenderNode]) del post o miniatura.
 *  3. Despliega debajo, centrado y sin recortar filas, un menú flotante
 *     translúcido sobre [GlassSurfaceDrawable] con iconos a la izquierda +
 *     etiquetas, refracción de borde y brillo especular suave.
 *  4. Soporta arrastrar el dedo directo desde la pulsación larga por las filas
 *     del menú (drag-to-select) o tocar después de soltar.
 */
@SuppressLint("ViewConstructor")
internal class ContextMenuOverlay(
    context: Context,
    private val hostRoot: ViewGroup,
    private val targetView: View,
    private val actions: List<MenuAction>,
    private val isDark: () -> Boolean,
    private val isGridItem: Boolean = false,
    private val authorHeader: AuthorHeader? = null,
    private val onDismissed: () -> Unit = {},
) : FrameLayout(context) {

    enum class GlyphKind {
        HEART,
        COMMENT,
        SHARE,
        BOOKMARK,
        OPEN,
        COPY,
        MORE,
    }

    data class AuthorHeader(
        val username: String,
        val avatarView: View? = null,
    )

    data class MenuAction(
        val id: String,
        val title: String,
        val glyph: GlyphKind,
        val destructive: Boolean = false,
        val dividerAbove: Boolean = false,
        val onSelect: () -> Unit,
    )

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density
    private fun dpx(v: Float) = (v * density).roundToInt()

    private val backdropScale = 0.35f
    private val rawBackdropScale = 0.5f
    private val backdropNode = RenderNode("igglass-ctx-backdrop")
    private val rawBackdropNode = RenderNode("igglass-ctx-raw-backdrop")
    private val peekNode = RenderNode("igglass-ctx-peek")
    private val avatarNode = RenderNode("igglass-ctx-avatar")

    private var backdropReady = false
    private var rawBackdropReady = false
    private var peekReady = false
    private var avatarReady = false
    private var avatarSrcW = 1
    private var avatarSrcH = 1
    private var backdropBlurApplied = -1f

    private val targetWindowRect = RectF()
    private val peekRect = RectF()
    private val menuRect = RectF()

    private val peekContainer: FrameLayout
    private val headerHeightPx = if (authorHeader != null) dpx(44f) else 0
    private val menuCard: FrameLayout
    private val menuScroll: ScrollView
    private val rowsContainer: LinearLayout
    private val menuGlass: GlassSurfaceDrawable
    private val rowViews = ArrayList<MenuRow>()

    private var openProgress = 0f
    private var springValue = 0.0
    private var springVelocity = 0.0
    private var springTarget = 1.0
    private var closing = false
    private var running = false
    private var lastFrameNanos = -1L

    private var activeHoverIndex = -1
    private var dragTracking = false
    private var dragLeftPeek = false

    private val frameCallback = Choreographer.FrameCallback { now ->
        safe("animación menú contextual") { stepSpring(now) }
    }

    private val scrimPaint = Paint()
    private val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, 600, false)
        textSize = dp(13.5f)
    }
    private val avatarFallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val avatarClipPath = Path()
    private val peekRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
    }

    init {
        setWillNotDraw(false)
        isFocusable = true
        isFocusableInTouchMode = true
        clipChildren = false
        clipToPadding = false

        val themeColorProvider = { if (isDark()) 0xFF0C1014.toInt() else Color.WHITE }

        // Tarjeta peek unificada (encabezado de autor + media redondeada).
        peekContainer = object : FrameLayout(context) {
            override fun dispatchDraw(canvas: Canvas) {
                super.dispatchDraw(canvas)
                val w = width.toFloat()
                val h = height.toFloat()
                if (w <= 0f || h <= 0f) return
                val dark = isDark()

                if (authorHeader != null && headerHeightPx > 0) {
                    headerPaint.color = if (dark) 0xFF1A1C20.toInt() else 0xFFF7F8FA.toInt()
                    canvas.drawRect(0f, 0f, w, headerHeightPx.toFloat(), headerPaint)

                    val avSize = dp(26f)
                    val avLeft = dp(12f)
                    val avTop = (headerHeightPx - avSize) / 2f
                    val cx = avLeft + avSize / 2f
                    val cy = avTop + avSize / 2f

                    canvas.save()
                    avatarClipPath.rewind()
                    avatarClipPath.addCircle(cx, cy, avSize / 2f, Path.Direction.CW)
                    canvas.clipPath(avatarClipPath)
                    if (avatarReady && canvas.isHardwareAccelerated) {
                        canvas.save()
                        canvas.translate(avLeft, avTop)
                        canvas.scale(avSize / avatarSrcW.coerceAtLeast(1), avSize / avatarSrcH.coerceAtLeast(1))
                        canvas.drawRenderNode(avatarNode)
                        canvas.restore()
                    } else {
                        avatarFallbackPaint.color = if (dark) 0xFF3A3E45.toInt() else 0xFFD8DCE3.toInt()
                        canvas.drawCircle(cx, cy, avSize / 2f, avatarFallbackPaint)
                    }
                    canvas.restore()

                    headerTextPaint.color = if (dark) Color.WHITE else 0xFF111315.toInt()
                    val fm = headerTextPaint.fontMetrics
                    val textY = headerHeightPx / 2f - (fm.ascent + fm.descent) / 2f
                    canvas.drawText(authorHeader.username, avLeft + avSize + dp(10f), textY, headerTextPaint)
                }

                if (peekReady && canvas.isHardwareAccelerated) {
                    val mediaH = (h - headerHeightPx).coerceAtLeast(1f)
                    canvas.save()
                    canvas.translate(0f, headerHeightPx.toFloat())
                    canvas.scale(
                        w / targetWindowRect.width().coerceAtLeast(1f),
                        mediaH / targetWindowRect.height().coerceAtLeast(1f),
                    )
                    canvas.drawRenderNode(peekNode)
                    canvas.restore()
                }

                val r = dp(22f)
                peekRimPaint.strokeWidth = dp(0.75f)
                peekRimPaint.alpha = if (dark) 56 else 84
                canvas.drawRoundRect(
                    peekRimPaint.strokeWidth / 2f,
                    peekRimPaint.strokeWidth / 2f,
                    w - peekRimPaint.strokeWidth / 2f,
                    h - peekRimPaint.strokeWidth / 2f,
                    r,
                    r,
                    peekRimPaint,
                )
            }
        }.apply {
            val radius = dp(22f)
            clipToOutline = true
            elevation = dp(20f)
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, radius)
                }
            }
        }
        addView(peekContainer)

        // Menú flotante de vidrio líquido desacoplado (iconos a la izquierda + texto).
        menuCard = FrameLayout(context).apply {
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
            themeColor = themeColorProvider,
            topCornersOnly = false,
            drawShadow = false,
            customRecorder = { rec -> recordMenuBackdrop(rec) },
        )
        menuCard.background = menuGlass

        rowsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val padV = dpx(6f)
            setPadding(dpx(6f), padV, dpx(6f), padV)
        }
        menuScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(
                rowsContainer,
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT),
            )
        }
        menuCard.addView(
            menuScroll,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT),
        )
        buildRows()
        addView(menuCard)
    }

    private fun buildRows() {
        rowViews.clear()
        rowsContainer.removeAllViews()
        actions.forEachIndexed { index, action ->
            if (action.dividerAbove && index > 0) {
                val divider = View(context).apply {
                    setBackgroundColor(
                        if (isDark()) Color.argb(28, 255, 255, 255)
                        else Color.argb(24, 0, 0, 0),
                    )
                }
                rowsContainer.addView(
                    divider,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dpx(0.75f).coerceAtLeast(1),
                    ).apply {
                        leftMargin = dpx(12f)
                        rightMargin = dpx(12f)
                        topMargin = dpx(3f)
                        bottomMargin = dpx(3f)
                    },
                )
            }
            val row = MenuRow(context, action, isDark) {
                triggerAction(action)
            }
            rowViews += row
            rowsContainer.addView(
                row,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dpx(46f),
                ),
            )
        }
    }

    /** Captura el fondo y la tarjeta antes de añadir la superposición al árbol. */
    fun show() {
        captureBackdropAndPeek()
        if (parent != null) return
        hostRoot.addView(
            this,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
        requestFocus()
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        springValue = 0.0
        springVelocity = 0.0
        springTarget = 1.0
        closing = false
        startAnimation()
    }

    fun dismiss(after: (() -> Unit)? = null) {
        if (closing) return
        closing = true
        springTarget = 0.0
        startAnimation()
        postDelayed({
            safe("cerrar menú contextual") {
                if (parent != null) (parent as? ViewGroup)?.removeView(this)
                onDismissed()
                after?.invoke()
            }
        }, 210L)
    }

    /** Recibe los movimientos del dedo mientras sigue pulsado tras el long-press. */
    fun handleExternalTouch(rawX: Float, rawY: Float, actionMasked: Int): Boolean {
        if (!GlassParams.MENU_DRAG_TO_SELECT || closing) return false
        val loc = IntArray(2)
        getLocationOnScreen(loc)
        val x = rawX - loc[0]
        val y = rawY - loc[1]

        when (actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                dragTracking = true
                val idx = findRowAt(x, y)
                if (idx >= 0) dragLeftPeek = true
                setHoveredRow(idx)
            }
            MotionEvent.ACTION_UP -> {
                val idx = findRowAt(x, y)
                if (idx >= 0) {
                    val action = actions[idx]
                    setHoveredRow(-1)
                    triggerAction(action)
                    return true
                }
                if (dragLeftPeek) {
                    setHoveredRow(-1)
                    dismiss()
                    return true
                }
                dragTracking = false
                setHoveredRow(-1)
            }
            MotionEvent.ACTION_CANCEL -> {
                dragTracking = false
                setHoveredRow(-1)
            }
        }
        return true
    }

    private fun findRowAt(x: Float, y: Float): Int {
        val oLoc = IntArray(2).also { getLocationOnScreen(it) }
        val mLoc = IntArray(2).also { menuCard.getLocationOnScreen(it) }
        val mx = x - (mLoc[0] - oLoc[0])
        val my = y - (mLoc[1] - oLoc[1])
        if (mx < 0f || mx > menuCard.width || my < 0f || my > menuCard.height) return -1
        for (i in rowViews.indices) {
            val row = rowViews[i]
            val rLoc = IntArray(2).also { row.getLocationOnScreen(it) }
            val top = (rLoc[1] - oLoc[1]).toFloat()
            val bottom = top + row.height
            if (y >= top && y <= bottom) return i
        }
        return -1
    }

    private fun setHoveredRow(index: Int) {
        if (index == activeHoverIndex) return
        if (activeHoverIndex in rowViews.indices) {
            rowViews[activeHoverIndex].setHighlighted(false)
        }
        activeHoverIndex = index
        if (index in rowViews.indices) {
            rowViews[index].setHighlighted(true)
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    private fun triggerAction(action: MenuAction) {
        performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        dismiss { action.onSelect() }
    }

    private fun captureBackdropAndPeek() {
        val rootW = hostRoot.width.coerceAtLeast(1)
        val rootH = hostRoot.height.coerceAtLeast(1)
        val rootLoc = IntArray(2).also { hostRoot.getLocationInWindow(it) }
        val targetLoc = IntArray(2).also { targetView.getLocationInWindow(it) }

        targetWindowRect.set(
            (targetLoc[0] - rootLoc[0]).toFloat(),
            (targetLoc[1] - rootLoc[1]).toFloat(),
            (targetLoc[0] - rootLoc[0] + targetView.width).toFloat(),
            (targetLoc[1] - rootLoc[1] + targetView.height).toFloat(),
        )

        // 1. Fondo capturado limpio para que el vidrio del menú refracte los colores vivos.
        try {
            val bw = (rootW * backdropScale).roundToInt().coerceAtLeast(1)
            val bh = (rootH * backdropScale).roundToInt().coerceAtLeast(1)
            backdropNode.setPosition(0, 0, bw, bh)
            val rec = backdropNode.beginRecording(bw, bh)
            try {
                rec.drawColor(if (isDark()) 0xFF0C1014.toInt() else Color.WHITE)
                rec.scale(backdropScale, backdropScale)
                hostRoot.draw(rec)
            } finally {
                backdropNode.endRecording()
            }
            applyBackdropBlur()
            backdropReady = true
        } catch (t: Throwable) {
            backdropReady = false
            GlassLog.w("no se pudo capturar el fondo del menú contextual", t)
        }

        // 1b. Copia sin desenfoque previo para que menuGlass refracte colores nítidos en los bordes.
        try {
            val rw = (rootW * rawBackdropScale).roundToInt().coerceAtLeast(1)
            val rh = (rootH * rawBackdropScale).roundToInt().coerceAtLeast(1)
            rawBackdropNode.setPosition(0, 0, rw, rh)
            val rec = rawBackdropNode.beginRecording(rw, rh)
            try {
                rec.drawColor(if (isDark()) 0xFF0C1014.toInt() else Color.WHITE)
                rec.scale(rawBackdropScale, rawBackdropScale)
                hostRoot.draw(rec)
            } finally {
                rawBackdropNode.endRecording()
            }
            rawBackdropReady = true
        } catch (_: Throwable) {
            rawBackdropReady = false
        }

        // 2. Tarjeta peek del elemento pulsado.
        try {
            val tw = targetView.width.coerceAtLeast(1)
            val th = targetView.height.coerceAtLeast(1)
            peekNode.setPosition(0, 0, tw, th)
            val rec = peekNode.beginRecording(tw, th)
            try {
                targetView.draw(rec)
            } finally {
                peekNode.endRecording()
            }
            peekReady = true
        } catch (t: Throwable) {
            peekReady = false
            GlassLog.w("no se pudo capturar la tarjeta peek", t)
        }

        // 3. Avatar del autor si está disponible.
        val av = authorHeader?.avatarView
        if (av != null && av.width > 0 && av.height > 0 && av.isShown) {
            try {
                avatarSrcW = av.width
                avatarSrcH = av.height
                avatarNode.setPosition(0, 0, avatarSrcW, avatarSrcH)
                val rec = avatarNode.beginRecording(avatarSrcW, avatarSrcH)
                try {
                    av.draw(rec)
                } finally {
                    avatarNode.endRecording()
                }
                avatarReady = true
            } catch (_: Throwable) {
                avatarReady = false
            }
        } else {
            avatarReady = false
        }
    }

    private fun applyBackdropBlur() {
        val blurPx = (dp(GlassParams.MENU_BACKDROP_BLUR_DP) * backdropScale).coerceAtLeast(0f)
        if (abs(blurPx - backdropBlurApplied) < 0.25f) return
        backdropBlurApplied = blurPx
        backdropNode.setRenderEffect(
            if (blurPx > 0.5f) RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
            else null,
        )
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val w = (right - left).toFloat()
        val h = (bottom - top).toFloat()
        if (w <= 0f || h <= 0f) return

        val padH = dp(16f)
        val sysBars = rootWindowInsets?.getInsets(android.view.WindowInsets.Type.systemBars())
        val topInset = sysBars?.top?.toFloat()?.coerceAtLeast(dp(24f)) ?: dp(24f)
        val bottomInset = sysBars?.bottom?.toFloat()?.coerceAtLeast(dp(20f)) ?: dp(20f)

        val menuW = dp(236f).coerceAtMost(w - padH * 2f).roundToInt()
        // Medir primero todas las filas sin restricción para evitar cualquier recorte en el último botón.
        rowsContainer.measure(
            MeasureSpec.makeMeasureSpec(menuW, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
        )
        val fullMenuH = rowsContainer.measuredHeight.toFloat()
        val gap = dp(12f)
        val availTotalH = (h - topInset - bottomInset - gap - dp(16f)).coerceAtLeast(dp(180f))

        // Reservar espacio para todo el menú; la tarjeta peek se adapta si hace falta.
        val menuH = fullMenuH.coerceAtMost(availTotalH * 0.52f)
        val maxPeekTotalH = (availTotalH - menuH).coerceAtLeast(dp(140f))
        val maxMediaH = (maxPeekTotalH - headerHeightPx).coerceAtLeast(dp(96f))

        val rawW = targetWindowRect.width().coerceAtLeast(dp(72f))
        val rawH = targetWindowRect.height().coerceAtLeast(dp(72f))
        val aspect = rawH / rawW
        val desiredPeekW = if (isGridItem) {
            minOf(w - padH * 2f, maxOf(rawW * 2.15f, dp(312f)))
        } else {
            minOf(w - padH * 2f, rawW * GlassParams.PEEK_CARD_SCALE)
        }
        var peekW = desiredPeekW
        var mediaH = peekW * aspect
        if (mediaH > maxMediaH) {
            mediaH = maxMediaH
            peekW = (mediaH / aspect).coerceAtLeast(dp(120f))
        }
        val peekTotalH = mediaH + headerHeightPx

        val peekLeft = ((w - peekW) / 2f).coerceIn(padH, w - padH - peekW)
        val idealTop = targetWindowRect.centerY() - peekTotalH / 2f
        val maxTop = (h - bottomInset - menuH - gap - peekTotalH).coerceAtLeast(topInset)
        val peekTop = idealTop.coerceIn(topInset, maxTop)
        val menuTop = peekTop + peekTotalH + gap
        val menuLeft = (peekLeft + (peekW - menuW) / 2f).coerceIn(padH, w - padH - menuW)

        peekRect.set(peekLeft, peekTop, peekLeft + peekW, peekTop + peekTotalH)
        menuRect.set(menuLeft, menuTop, menuLeft + menuW, menuTop + menuH)

        peekContainer.measure(
            MeasureSpec.makeMeasureSpec(peekW.roundToInt(), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(peekTotalH.roundToInt(), MeasureSpec.EXACTLY),
        )
        peekContainer.layout(
            peekRect.left.roundToInt(),
            peekRect.top.roundToInt(),
            peekRect.right.roundToInt(),
            peekRect.bottom.roundToInt(),
        )
        menuCard.measure(
            MeasureSpec.makeMeasureSpec(menuW, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(menuH.roundToInt(), MeasureSpec.EXACTLY),
        )
        menuCard.layout(
            menuRect.left.roundToInt(),
            menuRect.top.roundToInt(),
            menuRect.right.roundToInt(),
            menuRect.bottom.roundToInt(),
        )
        menuGlass.setBounds(0, 0, menuCard.width, menuCard.height)
    }

    override fun dispatchDraw(canvas: Canvas) {
        val p = openProgress.coerceIn(0f, 1.15f)
        val alpha = p.coerceIn(0f, 1f)

        if (backdropReady && canvas.isHardwareAccelerated) {
            applyBackdropBlur()
            val layerAlpha = (alpha * 255).roundToInt()
            canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), layerAlpha)
            canvas.scale(1f / backdropScale, 1f / backdropScale)
            canvas.drawRenderNode(backdropNode)
            canvas.restore()
        }

        val dimAlpha = (GlassParams.MENU_BACKDROP_DIM * alpha * 255).roundToInt().coerceIn(0, 255)
        if (dimAlpha > 0) {
            scrimPaint.color = Color.argb(dimAlpha, 0, 0, 0)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrimPaint)
        }

        // Actualizar el fondo refractado detrás del menú flotante.
        menuGlass.updateBackdrop()
        super.dispatchDraw(canvas)
    }

    private fun recordMenuBackdrop(rec: Canvas) {
        rec.translate(-menuCard.left.toFloat(), -menuCard.top.toFloat())
        if (rawBackdropReady) {
            rec.save()
            rec.scale(1f / rawBackdropScale, 1f / rawBackdropScale)
            rec.drawRenderNode(rawBackdropNode)
            rec.restore()
        } else if (backdropReady) {
            rec.save()
            rec.scale(1f / backdropScale, 1f / backdropScale)
            rec.drawRenderNode(backdropNode)
            rec.restore()
        }
    }

    private fun startAnimation() {
        if (running) return
        running = true
        lastFrameNanos = -1L
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    private fun stepSpring(now: Long) {
        if (!running) return
        val dt = if (lastFrameNanos < 0) 0.0 else (now - lastFrameNanos) / 1e9
        lastFrameNanos = now

        val stiffness = if (closing) 520.0 else 420.0
        val damping = if (closing) 38.0 else 31.0
        var t = dt
        while (t > 0.0) {
            val h = if (t > 1 / 240.0) 1 / 240.0 else t
            springVelocity += (-stiffness * (springValue - springTarget) - damping * springVelocity) * h
            springValue += springVelocity * h
            t -= h
        }
        openProgress = springValue.toFloat()

        val cardScale = lerp(0.92f, 1f, openProgress)
        peekContainer.pivotX = peekContainer.width / 2f
        peekContainer.pivotY = peekContainer.height / 2f
        peekContainer.scaleX = cardScale
        peekContainer.scaleY = cardScale
        peekContainer.alpha = openProgress.coerceIn(0f, 1f)

        val menuScale = lerp(0.76f, 1f, openProgress)
        menuCard.pivotX = menuCard.width / 2f
        menuCard.pivotY = 0f
        menuCard.scaleX = menuScale
        menuCard.scaleY = menuScale
        menuCard.translationY = -dp(10f) * (1f - openProgress)
        menuCard.alpha = openProgress.coerceIn(0f, 1f)

        invalidate()

        val settled = abs(springValue - springTarget) < 0.002 && abs(springVelocity) < 0.01
        if (settled) {
            springValue = springTarget
            springVelocity = 0.0
            openProgress = springTarget.toFloat()
            running = false
            return
        }
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!menuRect.contains(event.x, event.y)) {
                    dismiss()
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (GlassParams.MENU_DRAG_TO_SELECT) {
                    val idx = findRowAt(event.x, event.y)
                    setHoveredRow(idx)
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                val idx = findRowAt(event.x, event.y)
                if (idx >= 0) {
                    setHoveredRow(-1)
                    triggerAction(actions[idx])
                } else if (activeHoverIndex >= 0) {
                    setHoveredRow(-1)
                }
                return true
            }
        }
        return true
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
            dismiss()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDetachedFromWindow() {
        if (running) Choreographer.getInstance().removeFrameCallback(frameCallback)
        running = false
        super.onDetachedFromWindow()
    }

    /** Fila del menú con icono a la izquierda + etiqueta (estilo captura de referencia). */
    private class MenuRow(
        context: Context,
        private val action: MenuAction,
        private val isDark: () -> Boolean,
        private val onClick: () -> Unit,
    ) : LinearLayout(context) {

        private val density = resources.displayMetrics.density
        private fun dp(v: Float) = v * density
        private val label: TextView
        private val icon: GlyphView
        private var highlighted = false

        init {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val padH = (12f * density).roundToInt()
            val padV = (4f * density).roundToInt()
            setPadding(padH, padV, padH, padV)

            val bg = GradientDrawable().apply {
                cornerRadius = dp(14f)
                setColor(Color.TRANSPARENT)
            }
            background = bg

            val textColor = when {
                action.destructive -> 0xFFFF453A.toInt()
                isDark() -> Color.WHITE
                else -> 0xFF111315.toInt()
            }

            icon = GlyphView(context, action.glyph, textColor)
            addView(
                icon,
                LayoutParams((22f * density).roundToInt(), (22f * density).roundToInt()).apply {
                    rightMargin = (14f * density).roundToInt()
                },
            )

            label = TextView(context).apply {
                text = action.title
                textSize = 15f
                typeface = Typeface.create(Typeface.DEFAULT, 500, false)
                setTextColor(textColor)
                setSingleLine()
            }
            addView(label, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

            setOnClickListener { onClick() }
        }

        fun setHighlighted(value: Boolean) {
            if (highlighted == value) return
            highlighted = value
            val bg = background as? GradientDrawable ?: return
            bg.setColor(
                if (!value) Color.TRANSPARENT
                else if (isDark()) Color.argb(46, 255, 255, 255)
                else Color.argb(26, 0, 0, 0),
            )
            invalidate()
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> setHighlighted(true)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> setHighlighted(false)
            }
            return super.onTouchEvent(event)
        }
    }

    /** Glifos vectoriales propios (no dependen de recursos de Instagram ni Material). */
    private class GlyphView(
        context: Context,
        private val kind: GlyphKind,
        color: Int,
    ) : View(context) {
        private val density = resources.displayMetrics.density
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.9f * density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            this.color = color
            pathEffect = CornerPathEffect(1.2f * density)
        }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
        }
        private val path = Path()
        private val rect = RectF()
        private val heartTemplate = androidx.core.graphics.PathParser.createPathFromPathData(
            "M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09" +
                "C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z",
        )
        private val matrix = android.graphics.Matrix()

        override fun onDraw(canvas: Canvas) {
            val s = minOf(width, height).toFloat()
            if (s <= 0f) return
            when (kind) {
                GlyphKind.HEART -> {
                    val k = s / 22f
                    matrix.setTranslate(-1f, -2f)
                    matrix.postScale(k, k)
                    path.rewind()
                    heartTemplate.transform(matrix, path)
                    canvas.drawPath(path, stroke)
                }
                GlyphKind.COMMENT -> {
                    canvas.drawCircle(s * 0.5f, s * 0.48f, s * 0.38f, stroke)
                    canvas.drawLine(s * 0.22f, s * 0.78f, s * 0.08f, s * 0.92f, stroke)
                }
                GlyphKind.SHARE -> {
                    path.rewind()
                    path.moveTo(s * 0.46f, s * 0.62f)
                    path.lineTo(s * 0.68f, s * 0.92f)
                    path.lineTo(s * 0.92f, s * 0.08f)
                    path.lineTo(s * 0.08f, s * 0.34f)
                    path.lineTo(s * 0.42f, s * 0.58f)
                    path.lineTo(s * 0.60f, s * 0.40f)
                    canvas.drawPath(path, stroke)
                }
                GlyphKind.BOOKMARK -> {
                    path.rewind()
                    path.moveTo(s * 0.18f, s * 0.10f)
                    path.lineTo(s * 0.82f, s * 0.10f)
                    path.lineTo(s * 0.82f, s * 0.92f)
                    path.lineTo(s * 0.50f, s * 0.65f)
                    path.lineTo(s * 0.18f, s * 0.92f)
                    path.close()
                    canvas.drawPath(path, stroke)
                }
                GlyphKind.OPEN -> {
                    rect.set(s * 0.14f, s * 0.14f, s * 0.86f, s * 0.86f)
                    canvas.drawRoundRect(rect, s * 0.18f, s * 0.18f, stroke)
                    canvas.drawLine(s * 0.45f, s * 0.55f, s * 0.78f, s * 0.22f, stroke)
                    canvas.drawLine(s * 0.55f, s * 0.22f, s * 0.78f, s * 0.22f, stroke)
                    canvas.drawLine(s * 0.78f, s * 0.22f, s * 0.78f, s * 0.45f, stroke)
                }
                GlyphKind.COPY -> {
                    rect.set(s * 0.14f, s * 0.28f, s * 0.70f, s * 0.86f)
                    canvas.drawRoundRect(rect, s * 0.12f, s * 0.12f, stroke)
                    path.rewind()
                    path.moveTo(s * 0.32f, s * 0.26f)
                    path.lineTo(s * 0.32f, s * 0.14f)
                    path.lineTo(s * 0.86f, s * 0.14f)
                    path.lineTo(s * 0.86f, s * 0.70f)
                    path.lineTo(s * 0.72f, s * 0.70f)
                    canvas.drawPath(path, stroke)
                }
                GlyphKind.MORE -> {
                    val r = s * 0.085f
                    canvas.drawCircle(s * 0.22f, s * 0.5f, r, fill)
                    canvas.drawCircle(s * 0.50f, s * 0.5f, r, fill)
                    canvas.drawCircle(s * 0.78f, s * 0.5f, r, fill)
                }
            }
        }
    }

    private companion object {
        fun lerp(a: Float, b: Float, f: Float) = a + (b - a) * f
    }
}
