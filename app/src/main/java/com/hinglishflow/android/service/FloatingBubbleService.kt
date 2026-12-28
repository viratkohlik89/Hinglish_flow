package com.hinglishflow.android.service

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.hinglishflow.android.HinglishFlowApp
import com.hinglishflow.android.MainActivity
import com.hinglishflow.android.QuickTranslateActivity
import com.hinglishflow.android.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Refined matte-obsidian floating pill with smooth spring edge-snapping physics
 * and tactile press scaling.
 */
class FloatingBubbleService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var windowManager: WindowManager
    private var bubbleRoot: FrameLayout? = null
    private var labelView: TextView? = null
    private var bgDrawable: GradientDrawable? = null
    private var snapAnimator: ValueAnimator? = null
    private var isTranslating = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        attachBubble()
        _isRunning.value = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            val app = application as? HinglishFlowApp
            app?.appScope?.launch { app.settingsRepository.updateFloatingBubble(false) }
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        _isRunning.value = false
        snapAnimator?.cancel()
        bubbleRoot?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        bubbleRoot = null
        scope.cancel()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachBubble() {
        val density = resources.displayMetrics.density
        val sizePx = (48 * density).toInt()

        bgDrawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(COLOR_IDLE)
            setStroke((1.5f * density).toInt(), Color.argb(190, 52, 211, 153))
        }

        val label = TextView(this).apply {
            text = "hf"
            setTextColor(COLOR_TEXT_IDLE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            paint.isFakeBoldText = true
            letterSpacing = -0.04f
            gravity = Gravity.CENTER
        }
        labelView = label

        val root = FrameLayout(this).apply {
            background = bgDrawable
            elevation = 14 * density
            addView(label, FrameLayout.LayoutParams(sizePx, sizePx, Gravity.CENTER))
        }

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = resources.displayMetrics.widthPixels - sizePx - (10 * density).toInt()
            y = (resources.displayMetrics.heightPixels * 0.44f).toInt()
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        root.setOnTouchListener { view: View, event: MotionEvent ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    snapAnimator?.cancel()
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    view.animate().scaleX(0.88f).scaleY(0.88f).setDuration(80).start()
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    params.x = startX + dx
                    params.y = startY + dy
                    safeUpdateLayout(view, params)
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
                    if (!moved && event.action == MotionEvent.ACTION_UP) {
                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        onBubbleTapped()
                    } else {
                        val screenW = resources.displayMetrics.widthPixels
                        val margin = (8 * density).toInt()
                        val targetX = if (params.x + sizePx / 2 < screenW / 2) margin else screenW - sizePx - margin
                        val maxY = resources.displayMetrics.heightPixels - sizePx - (80 * density).toInt()
                        params.y = params.y.coerceIn((44 * density).toInt(), maxY)
                        animateSnapX(view, params, params.x, targetX)
                    }
                    true
                }

                else -> false
            }
        }

        windowManager.addView(root, params)
        bubbleRoot = root
    }

    private fun animateSnapX(view: View, params: WindowManager.LayoutParams, fromX: Int, toX: Int) {
        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofInt(fromX, toX).apply {
            duration = 210L
            interpolator = DecelerateInterpolator(2.2f)
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                safeUpdateLayout(view, params)
            }
            start()
        }
    }

    private fun safeUpdateLayout(view: View, params: WindowManager.LayoutParams) {
        try {
            if (view.isAttachedToWindow) {
                windowManager.updateViewLayout(view, params)
            }
        } catch (_: Exception) {
        }
    }

    private fun onBubbleTapped() {
        if (isTranslating) return
        val acc = HinglishAccessibilityService.instance
        if (acc == null) {
            startActivity(
                Intent(this, QuickTranslateActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            return
        }

        isTranslating = true
        setBubbleState("•••", COLOR_BUSY, COLOR_TEXT_IDLE, COLOR_STROKE_BUSY)

        scope.launch {
            val res = acc.translateActiveInputField()
            when (res) {
                is InPlaceResult.Success -> {
                    val accent = if (res.usedFallback) COLOR_FALLBACK else COLOR_SUCCESS
                    setBubbleState("✓", accent, COLOR_TEXT_DARK, accent)
                    delay(950)
                }

                is InPlaceResult.Error -> {
                    setBubbleState("!", COLOR_ERROR, COLOR_TEXT_IDLE, COLOR_ERROR)
                    Toast.makeText(this@FloatingBubbleService, res.message, Toast.LENGTH_SHORT).show()
                    delay(1250)
                }
            }
            setBubbleState("hf", COLOR_IDLE, COLOR_TEXT_IDLE, COLOR_STROKE_IDLE)
            isTranslating = false
        }
    }

    private fun setBubbleState(text: String, bgColor: Int, fgColor: Int, strokeColor: Int) {
        labelView?.text = text
        labelView?.setTextColor(fgColor)
        val density = resources.displayMetrics.density
        bgDrawable?.setColor(bgColor)
        bgDrawable?.setStroke((1.5f * density).toInt(), strokeColor)
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Floating Translate Pill",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps the Hinglish Flow floating pill active."
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopPending = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingBubbleService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_qs_tile)
            .setContentTitle("hinglish.flow pill is active")
            .setContentText("Tap hf pill inside any chat box to rewrite in place")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openPending)
            .addAction(0, "Hide Pill", stopPending)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "hinglish_flow_bubble"
        private const val NOTIFICATION_ID = 2048
        const val ACTION_STOP = "com.hinglishflow.android.action.STOP_BUBBLE"

        private val COLOR_IDLE = Color.parseColor("#0F0F13")
        private val COLOR_BUSY = Color.parseColor("#18181D")
        private val COLOR_SUCCESS = Color.parseColor("#34D399")
        private val COLOR_FALLBACK = Color.parseColor("#F59E0B")
        private val COLOR_ERROR = Color.parseColor("#EF4444")
        private val COLOR_TEXT_IDLE = Color.parseColor("#FAFAFA")
        private val COLOR_TEXT_DARK = Color.parseColor("#09090B")
        private val COLOR_STROKE_IDLE = Color.argb(190, 52, 211, 153)
        private val COLOR_STROKE_BUSY = Color.argb(220, 250, 250, 250)

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context) {
            context.startForegroundService(Intent(context, FloatingBubbleService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingBubbleService::class.java))
        }
    }
}
