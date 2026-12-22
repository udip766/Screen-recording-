package com.example.service

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.model.RecordingPhase
import com.example.model.formatDuration
import kotlin.math.abs

/**
 * Lightweight, draggable One UI-styled floating control pill built with native Views
 * over WindowManager.TYPE_APPLICATION_OVERLAY for minimal memory/CPU overhead while
 * recording apps at 30/60 FPS.
 */
class FloatingControlsOverlay(
    private val context: Context,
    private val onRecordClick: () -> Unit,
    private val onPauseClick: () -> Unit,
    private val onResumeClick: () -> Unit,
    private val onStopClick: () -> Unit,
    private val onDrawToggleClick: () -> Unit,
    private val onCloseClick: () -> Unit,
    private val onCompactChanged: (Boolean) -> Unit,
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = context.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private var rootView: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var snapAnimator: ValueAnimator? = null

    private var statusDotView: View? = null
    private var timerTextView: TextView? = null
    private var dividerView: View? = null
    private var gripContainer: View? = null
    private var readyActionsRow: LinearLayout? = null
    private var activeActionsRow: LinearLayout? = null
    private var pauseResumeButton: ImageButton? = null
    private var drawButtonReady: ImageButton? = null
    private var drawButtonActive: ImageButton? = null
    private var collapseButton: ImageButton? = null
    private var expandButton: ImageButton? = null

    private var pulseAnimator: ObjectAnimator? = null

    private var currentPhase: RecordingPhase = RecordingPhase.IDLE
    private var isCompact: Boolean = false
    private var isDrawing: Boolean = false
    private var hapticsEnabled: Boolean = true
    private var isAttached: Boolean = false

    val isShowing: Boolean
        get() = isAttached

    fun setHapticsEnabled(enabled: Boolean) {
        hapticsEnabled = enabled
    }

    fun show(startCompact: Boolean = false, phase: RecordingPhase = RecordingPhase.IDLE) {
        if (!Settings.canDrawOverlays(context)) return
        currentPhase = phase
        isCompact = startCompact
        if (isAttached) {
            applyState()
            return
        }

        val view = buildPillView()
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val screenBounds = getScreenSize()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = (screenBounds.second * 0.16f).toInt().coerceAtLeast(dp(56))
        }

        rootView = view
        layoutParams = params

        try {
            windowManager.addView(view, params)
            isAttached = true
            view.alpha = 0f
            view.scaleX = 0.88f
            view.scaleY = 0.88f
            view.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(180L)
                .setInterpolator(DecelerateInterpolator())
                .start()
            applyState()
        } catch (_: Exception) {
            isAttached = false
            rootView = null
            layoutParams = null
        }
    }

    fun hide() {
        snapAnimator?.cancel()
        stopPulse()
        val view = rootView ?: return
        try {
            if (isAttached) {
                windowManager.removeView(view)
            }
        } catch (_: Exception) {
            // Safe cleanup if window was already detached
        } finally {
            isAttached = false
            rootView = null
            layoutParams = null
        }
    }

    fun updatePhase(phase: RecordingPhase) {
        currentPhase = phase
        if (isAttached) {
            applyState()
        }
    }

    fun updateElapsed(millis: Long) {
        if (!isAttached) return
        if (currentPhase == RecordingPhase.RECORDING || currentPhase == RecordingPhase.PAUSED) {
            timerTextView?.text = formatDuration(millis)
        }
    }

    fun updateDrawingActive(active: Boolean) {
        isDrawing = active
        if (isAttached) {
            updateDrawButtonTint()
        }
    }

    fun clampToCurrentScreen() {
        val params = layoutParams ?: return
        val view = rootView ?: return
        if (!isAttached) return
        val (sw, sh) = getScreenSize()
        val maxX = (sw - view.width - dp(8)).coerceAtLeast(dp(8))
        val maxY = (sh - view.height - dp(24)).coerceAtLeast(dp(36))
        params.x = params.x.coerceIn(dp(8), maxX)
        params.y = params.y.coerceIn(dp(36), maxY)
        try {
            windowManager.updateViewLayout(view, params)
        } catch (_: Exception) {
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildPillView(): LinearLayout {
        val pill = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(52)
            setPadding(dp(8), dp(2), dp(8), dp(2))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(28).toFloat()
                setColor(ContextCompat.getColor(context, R.color.oneui_pill_bg))
                setStroke(dp(1), ContextCompat.getColor(context, R.color.oneui_pill_stroke))
            }
            elevation = dp(10).toFloat()
        }

        // Subtle vertical grip bar indicating drag affordance
        val grip = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            contentDescription = context.getString(R.string.cd_floating_drag)
            setPadding(dp(4), dp(8), dp(6), dp(8))
            val bar = View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(2).toFloat()
                    setColor(0x66FFFFFF)
                }
            }
            addView(bar, LinearLayout.LayoutParams(dp(4), dp(20)))
        }
        gripContainer = grip
        pill.addView(grip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)))

        // Status dot + Timer cluster (also acts as drag target & expand toggle when compact)
        val statusCluster = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(4), dp(8), dp(4))
            minimumHeight = dp(48)
        }

        val dot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ContextCompat.getColor(context, R.color.oneui_record_red))
            }
        }
        statusDotView = dot
        statusCluster.addView(
            dot,
            LinearLayout.LayoutParams(dp(10), dp(10)).apply { marginEnd = dp(8) }
        )

        val monoTypeface = try {
            ResourcesCompat.getFont(context, R.font.jetbrains_mono)
        } catch (_: Exception) {
            android.graphics.Typeface.MONOSPACE
        }
        val timer = TextView(context).apply {
            text = context.getString(R.string.notif_action_record)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = monoTypeface
            letterSpacing = 0.02f
            includeFontPadding = false
        }
        timerTextView = timer
        statusCluster.addView(timer)
        pill.addView(statusCluster)

        // Hairline divider
        val divider = View(context).apply {
            setBackgroundColor(0x2EFFFFFF)
        }
        dividerView = divider
        pill.addView(
            divider,
            LinearLayout.LayoutParams(dp(1), dp(22)).apply {
                marginStart = dp(2)
                marginEnd = dp(4)
            }
        )

        // Ready-mode actions: Record, Draw, Close
        val readyRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val recordBtn = createPillIconButton(
            iconRes = R.drawable.ic_overlay_record,
            contentDesc = R.string.cd_floating_record,
            bgColor = 0x26FF3B30,
            tintColor = null,
        ) {
            performHaptic()
            onRecordClick()
        }
        val drawReadyBtn = createPillIconButton(
            iconRes = R.drawable.ic_overlay_draw,
            contentDesc = R.string.cd_floating_draw,
            bgColor = Color.TRANSPARENT,
            tintColor = Color.WHITE,
        ) {
            performHaptic()
            onDrawToggleClick()
        }
        drawButtonReady = drawReadyBtn
        val closeBtn = createPillIconButton(
            iconRes = R.drawable.ic_overlay_close,
            contentDesc = R.string.cd_floating_close,
            bgColor = Color.TRANSPARENT,
            tintColor = 0xCCFFFFFF.toInt(),
        ) {
            performHaptic()
            onCloseClick()
        }
        readyRow.addView(recordBtn)
        readyRow.addView(drawReadyBtn)
        readyRow.addView(closeBtn)
        readyActionsRow = readyRow
        pill.addView(readyRow)

        // Active-mode actions: Draw, Pause/Resume, Stop, Collapse
        val activeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
        }
        val drawActiveBtn = createPillIconButton(
            iconRes = R.drawable.ic_overlay_draw,
            contentDesc = R.string.cd_floating_draw,
            bgColor = Color.TRANSPARENT,
            tintColor = Color.WHITE,
        ) {
            performHaptic()
            onDrawToggleClick()
        }
        drawButtonActive = drawActiveBtn

        val pauseBtn = createPillIconButton(
            iconRes = R.drawable.ic_overlay_pause,
            contentDesc = R.string.cd_floating_pause,
            bgColor = 0x29FFFFFF,
            tintColor = Color.WHITE,
        ) {
            performHaptic()
            if (currentPhase == RecordingPhase.PAUSED) {
                onResumeClick()
            } else {
                onPauseClick()
            }
        }
        pauseResumeButton = pauseBtn

        val stopBtn = createPillIconButton(
            iconRes = R.drawable.ic_overlay_stop,
            contentDesc = R.string.cd_floating_stop,
            bgColor = ContextCompat.getColor(context, R.color.oneui_record_red),
            tintColor = Color.WHITE,
            innerBgInsetDp = 7,
        ) {
            performHaptic()
            onStopClick()
        }

        val collapseBtn = createPillIconButton(
            iconRes = R.drawable.ic_overlay_collapse,
            contentDesc = R.string.cd_floating_collapse,
            bgColor = Color.TRANSPARENT,
            tintColor = 0xCCFFFFFF.toInt(),
        ) {
            performHaptic()
            isCompact = true
            applyState()
            onCompactChanged(true)
        }
        collapseButton = collapseBtn

        activeRow.addView(drawActiveBtn)
        activeRow.addView(pauseBtn)
        activeRow.addView(stopBtn)
        activeRow.addView(collapseBtn)
        activeActionsRow = activeRow
        pill.addView(activeRow)

        // Compact-mode expand chevron
        val expandBtn = createPillIconButton(
            iconRes = R.drawable.ic_overlay_expand,
            contentDesc = R.string.cd_floating_expand,
            bgColor = Color.TRANSPARENT,
            tintColor = Color.WHITE,
        ) {
            performHaptic()
            isCompact = false
            applyState()
            onCompactChanged(false)
        }.apply {
            visibility = View.GONE
        }
        expandButton = expandBtn
        pill.addView(expandBtn)

        // Attach smooth drag handler to pill background, grip, and status cluster
        val dragListener = createDragTouchListener(allowTapToExpand = true)
        pill.setOnTouchListener(dragListener)
        grip.setOnTouchListener(createDragTouchListener(allowTapToExpand = false))
        statusCluster.setOnTouchListener(createDragTouchListener(allowTapToExpand = true))

        return pill
    }

    private fun createPillIconButton(
        iconRes: Int,
        contentDesc: Int,
        bgColor: Int,
        tintColor: Int?,
        innerBgInsetDp: Int = 5,
        onClick: () -> Unit,
    ): ImageButton {
        val inset = dp(innerBgInsetDp)
        val circleShape = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(bgColor)
        }
        val maskShape = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.WHITE)
        }
        val layerBg = android.graphics.drawable.InsetDrawable(circleShape, inset)
        val layerMask = android.graphics.drawable.InsetDrawable(maskShape, inset)
        val ripple = RippleDrawable(
            ColorStateList.valueOf(0x40FFFFFF),
            layerBg,
            layerMask
        )
        return ImageButton(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(48))
            minimumWidth = dp(48)
            minimumHeight = dp(48)
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = ripple
            if (tintColor != null) {
                imageTintList = ColorStateList.valueOf(tintColor)
            }
            contentDescription = context.getString(contentDesc)
            setOnClickListener { onClick() }
        }
    }

    private fun applyState() {
        val isActive = currentPhase == RecordingPhase.RECORDING || currentPhase == RecordingPhase.PAUSED
        val isPaused = currentPhase == RecordingPhase.PAUSED

        val dotDrawable = statusDotView?.background as? GradientDrawable
        when {
            isPaused -> {
                dotDrawable?.setColor(ContextCompat.getColor(context, R.color.oneui_pause_amber))
                stopPulse()
                statusDotView?.alpha = 1f
            }
            currentPhase == RecordingPhase.RECORDING -> {
                dotDrawable?.setColor(ContextCompat.getColor(context, R.color.oneui_record_red))
                startPulse()
            }
            else -> {
                dotDrawable?.setColor(ContextCompat.getColor(context, R.color.oneui_record_red))
                stopPulse()
                statusDotView?.alpha = 1f
                timerTextView?.text = if (isCompact) "REC" else "Ready"
            }
        }

        if (isCompact) {
            readyActionsRow?.visibility = View.GONE
            activeActionsRow?.visibility = View.GONE
            dividerView?.visibility = View.GONE
            expandButton?.visibility = View.VISIBLE
        } else {
            expandButton?.visibility = View.GONE
            dividerView?.visibility = View.VISIBLE
            readyActionsRow?.visibility = if (isActive) View.GONE else View.VISIBLE
            activeActionsRow?.visibility = if (isActive) View.VISIBLE else View.GONE
        }

        pauseResumeButton?.let { btn ->
            if (isPaused) {
                btn.setImageResource(R.drawable.ic_overlay_resume)
                btn.contentDescription = context.getString(R.string.cd_floating_resume)
                btn.imageTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.oneui_pause_amber)
                )
            } else {
                btn.setImageResource(R.drawable.ic_overlay_pause)
                btn.contentDescription = context.getString(R.string.cd_floating_pause)
                btn.imageTintList = ColorStateList.valueOf(Color.WHITE)
            }
        }

        updateDrawButtonTint()
        rootView?.post { clampToCurrentScreen() }
    }

    private fun updateDrawButtonTint() {
        val color = if (isDrawing) {
            ContextCompat.getColor(context, R.color.oneui_blue)
        } else {
            Color.WHITE
        }
        drawButtonReady?.imageTintList = ColorStateList.valueOf(color)
        drawButtonActive?.imageTintList = ColorStateList.valueOf(color)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createDragTouchListener(allowTapToExpand: Boolean): View.OnTouchListener {
        return object : View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var initialTouchX = 0f
            private var initialTouchY = 0f
            private var isDragging = false

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                val params = layoutParams ?: return false
                val root = rootView ?: return false

                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        snapAnimator?.cancel()
                        startX = params.x
                        startY = params.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        isDragging = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - initialTouchX).toInt()
                        val dy = (event.rawY - initialTouchY).toInt()
                        if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                            isDragging = true
                        }
                        if (isDragging) {
                            val (sw, sh) = getScreenSize()
                            val maxX = (sw - root.width - dp(6)).coerceAtLeast(dp(6))
                            val maxY = (sh - root.height - dp(20)).coerceAtLeast(dp(32))
                            params.x = (startX + dx).coerceIn(dp(6), maxX)
                            params.y = (startY + dy).coerceIn(dp(32), maxY)
                            try {
                                windowManager.updateViewLayout(root, params)
                            } catch (_: Exception) {
                            }
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (!isDragging && allowTapToExpand && isCompact) {
                            performHaptic()
                            isCompact = false
                            applyState()
                            onCompactChanged(false)
                        } else if (isDragging) {
                            snapToNearestHorizontalEdge(root, params)
                        }
                        return true
                    }
                }
                return false
            }
        }
    }

    private fun snapToNearestHorizontalEdge(root: View, params: WindowManager.LayoutParams) {
        val (sw, _) = getScreenSize()
        val margin = dp(10)
        val centerX = params.x + root.width / 2
        val targetX = if (centerX < sw / 2) {
            margin
        } else {
            (sw - root.width - margin).coerceAtLeast(margin)
        }
        val startX = params.x
        if (abs(targetX - startX) < dp(2)) return

        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofInt(startX, targetX).apply {
            duration = 190L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                if (!isAttached) return@addUpdateListener
                params.x = anim.animatedValue as Int
                try {
                    windowManager.updateViewLayout(root, params)
                } catch (_: Exception) {
                }
            }
            start()
        }
    }

    private fun startPulse() {
        val dot = statusDotView ?: return
        if (pulseAnimator != null) return
        pulseAnimator = ObjectAnimator.ofFloat(dot, View.ALPHA, 1f, 0.25f).apply {
            duration = 650L
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            start()
        }
    }

    private fun stopPulse() {
        pulseAnimator?.cancel()
        pulseAnimator = null
        statusDotView?.alpha = 1f
    }

    private fun performHaptic() {
        if (!hapticsEnabled) return
        rootView?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(18L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(18L)
            }
        } catch (_: Exception) {
        }
    }

    private fun getScreenSize(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val dm = context.resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
    }

    private fun dp(value: Int): Int = (value * density + 0.5f).toInt()
}
