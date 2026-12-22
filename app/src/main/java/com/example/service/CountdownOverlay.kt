package com.example.service

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.example.R

/**
 * Circular One UI 3-2-1 countdown badge displayed over apps before recording starts.
 */
class CountdownOverlay(
    private val context: Context,
    private val onCancel: () -> Unit,
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = context.resources.displayMetrics.density

    private var rootView: LinearLayout? = null
    private var numberView: TextView? = null
    private var isAttached = false

    fun showNumber(number: Int) {
        if (!Settings.canDrawOverlays(context)) return
        if (!isAttached) {
            val view = buildView()
            val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
            }
            rootView = view
            try {
                windowManager.addView(view, params)
                isAttached = true
            } catch (_: Exception) {
                isAttached = false
                rootView = null
                return
            }
        }

        numberView?.apply {
            text = number.toString()
            scaleX = 0.65f
            scaleY = 0.65f
            alpha = 0f
            animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(220L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }

    fun hide() {
        val view = rootView ?: return
        try {
            if (isAttached) windowManager.removeView(view)
        } catch (_: Exception) {
        } finally {
            isAttached = false
            rootView = null
            numberView = null
        }
    }

    private fun buildView(): LinearLayout {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val monoFont = try {
            ResourcesCompat.getFont(context, R.font.jetbrains_mono)
        } catch (_: Exception) {
            Typeface.DEFAULT_BOLD
        }

        val badge = TextView(context).apply {
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 44f)
            typeface = monoFont
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ContextCompat.getColor(context, R.color.oneui_pill_bg))
                setStroke(dp(2), ContextCompat.getColor(context, R.color.oneui_blue))
            }
            elevation = dp(12).toFloat()
        }
        numberView = badge
        container.addView(badge, LinearLayout.LayoutParams(dp(112), dp(112)))

        val cancelPill = TextView(context).apply {
            text = context.getString(R.string.home_countdown_cancel)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
            minimumHeight = dp(48)
            setPadding(dp(20), dp(10), dp(20), dp(10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor(ContextCompat.getColor(context, R.color.oneui_pill_bg))
                setStroke(dp(1), ContextCompat.getColor(context, R.color.oneui_pill_stroke))
            }
            setOnClickListener { onCancel() }
        }
        container.addView(
            cancelPill,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(48)
            ).apply {
                topMargin = dp(14)
            }
        )
        return container
    }

    private fun dp(value: Int): Int = (value * density + 0.5f).toInt()
}
