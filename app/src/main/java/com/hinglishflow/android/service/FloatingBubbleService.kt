package com.hinglishflow.android.service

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
 * Draggable edge-snapping floating pill overlay.
 * Uses the exact proven 29f9b49 touch/snap/replace logic with the updated Obsidian/Emerald styling.
 */
class FloatingBubbleService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var windowManager: WindowManager
    private var bubbleRoot: FrameLayout? = null
    private var labelView: TextView? = null
    private var bgDrawable: GradientDrawable? = null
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
        val pillW = (48 * density).toInt()
        val pillH = (48 * density).toInt()

        bgDrawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(COLOR_IDLE)
            setStroke((1.5f * density).toInt(), COLOR_STROKE_IDLE)
        }

        val label = TextView(this).apply {
            text = "hf"
            setTextColor(COLOR_TEXT_IDLE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
        }
        labelView = label

        val root = FrameLayout(this).apply {
            background = bgDrawable
            elevation = 12 * density
            addView(label, FrameLayout.LayoutParams(pillW, pillH, Gravity.CENTER))
        }

        val params = WindowManager.LayoutParams(
            pillW,
            pillH,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = resources.displayMetrics.widthPixels - pillW - (12 * density).toInt()
            y = (resources.displayMetrics.heightPixels * 0.45f).toInt()
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        root.setOnTouchListener { view: View, event: MotionEvent ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 12 || abs(dy) > 12) moved = true
                    params.x = startX + dx
                    params.y = startY + dy
                    windowManager.updateViewLayout(view, params)
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        onBubbleTapped()
                    } else {
                        val screenW = resources.displayMetrics.widthPixels
                        val margin = (8 * density).toInt()
                        params.x = if (params.x + pillW / 2 < screenW / 2) margin else screenW - pillW - margin
                        val maxY = resources.displayMetrics.heightPixels - pillH - (72 * density).toInt()
                        params.y = params.y.coerceIn((40 * density).toInt(), maxY)
                        windowManager.updateViewLayout(view, params)
                    }
                    true
                }

                else -> false
            }
        }

        windowManager.addView(root, params)
        bubbleRoot = root
    }

    private fun onBubbleTapped() {
        if (isTranslating) return
        val acc = HinglishAccessibilityService.instance
        if (acc == null) {
            val openIntent = Intent(this, QuickTranslateActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(openIntent)
            return
        }

        isTranslating = true
        setBubbleState("...", COLOR_BUSY, COLOR_TEXT_IDLE, COLOR_STROKE_BUSY)

        scope.launch {
            val res = acc.translateActiveInputField()
            when (res) {
                is InPlaceResult.Success -> {
                    val accent = if (res.usedFallback) COLOR_FALLBACK else COLOR_SUCCESS
                    setBubbleState("✓", accent, COLOR_TEXT_DARK, accent)
                    delay(1100)
                }

                is InPlaceResult.Error -> {
                    setBubbleState("!", COLOR_ERROR, COLOR_TEXT_IDLE, COLOR_ERROR)
                    Toast.makeText(this@FloatingBubbleService, res.message, Toast.LENGTH_LONG).show()
                    delay(1400)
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
            .setContentText("Tap hf pill in any chat box to translate in place")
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
            val intent = Intent(context, FloatingBubbleService::class.java)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingBubbleService::class.java))
        }
    }
}
