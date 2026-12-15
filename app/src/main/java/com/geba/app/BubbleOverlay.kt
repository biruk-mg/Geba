package com.geba.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/** A small round bubble that floats over other apps (for example telebirr). It shows the equb ring, and a tap opens a short chat-style report. */
object BubbleOverlay {
    private var view: BubbleView? = null
    private var wm: WindowManager? = null
    private var lp: WindowManager.LayoutParams? = null
    private val handler = Handler(Looper.getMainLooper())
    private var appOpen = false

    fun canDraw(ctx: Context): Boolean = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(ctx)

    /** Shows or hides the bubble to match the setting. */
    fun sync(ctx: Context) {
        val app = ctx.applicationContext as GebaApp
        if (app.goal.bubble && canDraw(ctx) && app.license.phone != null) show(app) else hide()
    }

    fun setAppOpen(open: Boolean) { appOpen = open; view?.visibility = if (open) View.GONE else View.VISIBLE }

    fun refresh() { handler.post { view?.refresh() } }

    private fun show(app: GebaApp) {
        if (view != null) return
        val ctx = app.applicationContext
        val manager = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else legacyType()
        val params = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT)
        params.gravity = Gravity.TOP or Gravity.START; params.x = 16; params.y = 320
        val v = BubbleView(ctx, app)
        v.onDrag = { dx, dy -> params.x += dx; params.y += dy; runCatching { manager.updateViewLayout(v, params) } }
        v.visibility = if (appOpen) View.GONE else View.VISIBLE
        runCatching { manager.addView(v, params) }.onFailure { return }
        wm = manager; lp = params; view = v
        tick()
    }

    @Suppress("DEPRECATION")
    private fun legacyType() = WindowManager.LayoutParams.TYPE_PHONE

    private fun tick() { handler.postDelayed({ if (view != null) { view?.refresh(); tick() } }, 4000) }

    fun hide() {
        handler.removeCallbacksAndMessages(null)
        view?.let { runCatching { wm?.removeView(it) } }
        view = null
    }
}

private class BubbleView(ctx: Context, val app: GebaApp) : FrameLayout(ctx) {
    var onDrag: (Int, Int) -> Unit = { _, _ -> }
    private val d = ctx.resources.displayMetrics.density
    private val ring = RingView(ctx)
    private val panel = LinearLayout(ctx)
    private var open = false

    init {
        val size = (60 * d).toInt()
        addView(ring, LayoutParams(size, size))
        panel.orientation = LinearLayout.VERTICAL
        panel.visibility = View.GONE
        panel.background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = 18 * d; setStroke((1 * d).toInt(), Color.parseColor("#D1D5DB")) }
        panel.setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (10 * d).toInt())
        val lpPanel = LayoutParams((270 * d).toInt(), LayoutParams.WRAP_CONTENT)
        lpPanel.topMargin = (66 * d).toInt()
        addView(panel, lpPanel)
        var sx = 0f; var sy = 0f; var lx = 0f; var ly = 0f; var moved = false
        ring.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; lx = sx; ly = sy; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(e.rawX - sx) > 12 * d || abs(e.rawY - sy) > 12 * d) moved = true
                    if (moved) { onDrag((e.rawX - lx).toInt(), (e.rawY - ly).toInt()); lx = e.rawX; ly = e.rawY }
                }
                MotionEvent.ACTION_UP -> if (!moved) toggle()
            }
            true
        }
        refresh()
    }

    private fun toggle() { open = !open; panel.visibility = if (open) View.VISIBLE else View.GONE; refresh() }

    fun refresh() {
        val e = Equb.state(app.store, app.goal)
        val today = Chat.periodSum(app, "day")
        ring.progress = e?.progress ?: 0f
        ring.center = if (e != null) (e.progress * 100).toInt().toString() + "%" else today.seats.toString()
        ring.done = e?.done == true
        ring.invalidate()
        if (!open) return
        panel.removeAllViews()
        panel.addView(text(t("Geba ረዳት", "Geba assistant"), 13f, Color.parseColor("#6B7280"), bold = true))
        Chat.lines(app).forEach { msg ->
            val tv = text(msg, 14f, Color.parseColor("#0B3D20"), bold = false)
            tv.background = GradientDrawable().apply { setColor(Color.parseColor("#DDF6E6")); cornerRadius = 14 * d }
            tv.setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
            val p = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            p.topMargin = (6 * d).toInt()
            panel.addView(tv, p)
        }
    }

    private fun text(s: String, sp: Float, color: Int, bold: Boolean) = TextView(context).apply {
        text = s; textSize = sp; setTextColor(color); if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private class RingView(ctx: Context) : View(ctx) {
        var progress = 0f; var center = ""; var done = false
        private val d = ctx.resources.displayMetrics.density
        private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 6 * d; color = Color.parseColor("#E5E7EB") }
        private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 6 * d; strokeCap = Paint.Cap.ROUND; color = Color.parseColor("#0A8F45") }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; color = Color.parseColor("#111827"); typeface = Typeface.DEFAULT_BOLD; textSize = 15 * d }
        override fun onDraw(c: Canvas) {
            val w = width.toFloat(); val pad = 5 * d
            c.drawCircle(w / 2, w / 2, w / 2 - 1 * d, fill)
            val r = RectF(pad, pad, w - pad, w - pad)
            c.drawArc(r, 0f, 360f, false, track)
            if (progress > 0f) c.drawArc(r, -90f, 360f * progress, false, arc)
            c.drawText(if (done) "✓" else center, w / 2, w / 2 + 5 * d, txt)
        }
    }
}
