package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import com.example.R

/**
 * Full-screen transparent drawing overlay triggered by the floating widget's pencil icon,
 * matching Samsung One UI Screen Recorder's live screen annotation tool.
 */
class ScreenAnnotationOverlay(
    private val context: Context,
    private val onDone: () -> Unit,
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = context.resources.displayMetrics.density

    private var containerView: FrameLayout? = null
    private var canvasView: DoodleCanvasView? = null
    private var isAttached = false

    val isShowing: Boolean
        get() = isAttached

    private val paletteColors = listOf(
        0xFFFF3B30.toInt(), // Coral Red
        0xFF0381FE.toInt(), // One UI Blue
        0xFFFFCC00.toInt(), // Bright Yellow
        0xFF34C759.toInt(), // Vivid Green
        0xFFFFFFFF.toInt(), // Pure White
    )

    fun show() {
        if (isAttached || !Settings.canDrawOverlays(context)) return

        val container = FrameLayout(context)
        val doodle = DoodleCanvasView(context, density)
        canvasView = doodle
        container.addView(
            doodle,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        val toolbar = buildColorToolbar(doodle)
        val barParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply {
            bottomMargin = dp(48)
        }
        container.addView(toolbar, barParams)

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        )

        containerView = container
        try {
            windowManager.addView(container, params)
            isAttached = true
        } catch (_: Exception) {
            containerView = null
            canvasView = null
            isAttached = false
        }
    }

    fun hide() {
        val view = containerView ?: return
        try {
            if (isAttached) {
                windowManager.removeView(view)
            }
        } catch (_: Exception) {
        } finally {
            isAttached = false
            containerView = null
            canvasView = null
        }
    }

    private fun buildColorToolbar(doodle: DoodleCanvasView): LinearLayout {
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(28).toFloat()
                setColor(ContextCompat.getColor(context, R.color.oneui_pill_bg))
                setStroke(dp(1), ContextCompat.getColor(context, R.color.oneui_pill_stroke))
            }
            elevation = dp(10).toFloat()
        }

        val swatchViews = mutableListOf<View>()
        var selectedColor = paletteColors.first()
        doodle.strokeColor = selectedColor

        fun refreshSwatches() {
            swatchViews.forEachIndexed { index, swatch ->
                val color = paletteColors[index]
                val isSelected = color == selectedColor
                swatch.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(color)
                    if (isSelected) {
                        setStroke(dp(3), Color.WHITE)
                    } else {
                        setStroke(dp(1), 0x66FFFFFF)
                    }
                }
            }
        }

        paletteColors.forEach { color ->
            val wrapper = FrameLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(44), dp(48))
                minimumWidth = dp(48)
                minimumHeight = dp(48)
                contentDescription = context.getString(R.string.cd_draw_color)
                val dot = View(context)
                val dotLp = FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER)
                addView(dot, dotLp)
                swatchViews.add(dot)
                setOnClickListener {
                    selectedColor = color
                    doodle.strokeColor = color
                    refreshSwatches()
                }
            }
            bar.addView(wrapper)
        }
        refreshSwatches()

        val divider = View(context).apply { setBackgroundColor(0x33FFFFFF) }
        bar.addView(
            divider,
            LinearLayout.LayoutParams(dp(1), dp(22)).apply {
                marginStart = dp(4)
                marginEnd = dp(4)
            }
        )

        bar.addView(createToolButton(R.drawable.ic_overlay_undo, R.string.cd_draw_undo) {
            doodle.undo()
        })
        bar.addView(createToolButton(R.drawable.ic_overlay_clear, R.string.cd_draw_clear) {
            doodle.clear()
        })
        bar.addView(
            createToolButton(
                R.drawable.ic_overlay_check,
                R.string.cd_draw_done,
                tint = ContextCompat.getColor(context, R.color.oneui_blue)
            ) {
                hide()
                onDone()
            }
        )
        return bar
    }

    private fun createToolButton(
        iconRes: Int,
        descRes: Int,
        tint: Int = Color.WHITE,
        onClick: () -> Unit,
    ): ImageButton {
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.WHITE)
        }
        return ImageButton(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(48))
            minimumWidth = dp(48)
            minimumHeight = dp(48)
            setImageResource(iconRes)
            imageTintList = ColorStateList.valueOf(tint)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), null, mask)
            contentDescription = context.getString(descRes)
            setOnClickListener { onClick() }
        }
    }

    private fun dp(value: Int): Int = (value * density + 0.5f).toInt()

    private class DoodleCanvasView(context: Context, density: Float) : View(context) {
        private data class Stroke(val path: Path, val paint: Paint)

        private val strokes = mutableListOf<Stroke>()
        private var currentPath: Path? = null
        private var currentPaint: Paint? = null
        private var lastX = 0f
        private var lastY = 0f
        private val strokeWidthPx = 4.5f * density

        var strokeColor: Int = 0xFFFF3B30.toInt()

        private fun createPaint(): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = strokeColor
            style = Paint.Style.STROKE
            strokeWidth = strokeWidthPx
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            val x = event.x
            val y = event.y
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val path = Path().apply { moveTo(x, y) }
                    val paint = createPaint()
                    currentPath = path
                    currentPaint = paint
                    lastX = x
                    lastY = y
                    strokes.add(Stroke(path, paint))
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val path = currentPath ?: return false
                    val midX = (lastX + x) / 2f
                    val midY = (lastY + y) / 2f
                    path.quadTo(lastX, lastY, midX, midY)
                    lastX = x
                    lastY = y
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    currentPath?.lineTo(x, y)
                    currentPath = null
                    currentPaint = null
                    invalidate()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            for (stroke in strokes) {
                canvas.drawPath(stroke.path, stroke.paint)
            }
        }

        fun undo() {
            if (strokes.isNotEmpty()) {
                strokes.removeAt(strokes.lastIndex)
                invalidate()
            }
        }

        fun clear() {
            strokes.clear()
            invalidate()
        }
    }
}
