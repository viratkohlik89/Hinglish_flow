package com.hinglishflow.android.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.hinglishflow.android.HinglishFlowApp
import com.hinglishflow.android.MainActivity
import com.hinglishflow.android.QuickTranslateActivity
import com.hinglishflow.android.R
import com.hinglishflow.android.data.TargetLanguage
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
 * - Single tap: EXACT existing chat-box replace (Hinglish/English -> targetLanguage, default English)
 * - Long press (500ms): Compact mini-menu with "Read Last Msg" (Chinese/foreign -> EN/Hinglish card)
 *   and quick Target Language pills (EN / 中文 / HI / JA / KO / ES)
 */
class FloatingBubbleService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var windowManager: WindowManager
    private var bubbleRoot: FrameLayout? = null
    private var menuView: View? = null
    private var readerCardView: View? = null
    private var labelView: TextView? = null
    private var bgDrawable: GradientDrawable? = null
    private var isTranslating = false
    private var longPressTriggered = false
    private var currentTargetLang: TargetLanguage = TargetLanguage.ENGLISH

    private val longPressRunnable = Runnable {
        longPressTriggered = true
        bubbleRoot?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        toggleMiniMenu()
    }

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
        observeTargetLanguage()
        _isRunning.value = true
    }

    private fun observeTargetLanguage() {
        val app = application as? HinglishFlowApp ?: return
        scope.launch {
            app.currentConfig.collect { cfg ->
                currentTargetLang = cfg.targetLanguage
                if (!isTranslating) {
                    labelView?.text = idleBadgeText()
                }
            }
        }
    }

    private fun idleBadgeText(): String =
        if (currentTargetLang == TargetLanguage.ENGLISH) "hf" else currentTargetLang.shortCode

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
        mainHandler.removeCallbacks(longPressRunnable)
        dismissMiniMenu()
        dismissReaderCard()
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
            text = idleBadgeText()
            setTextColor(COLOR_TEXT_IDLE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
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
                    longPressTriggered = false
                    mainHandler.removeCallbacks(longPressRunnable)
                    mainHandler.postDelayed(longPressRunnable, 480L)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 12 || abs(dy) > 12) {
                        moved = true
                        mainHandler.removeCallbacks(longPressRunnable)
                    }
                    if (!longPressTriggered) {
                        params.x = startX + dx
                        params.y = startY + dy
                        windowManager.updateViewLayout(view, params)
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    if (longPressTriggered) {
                        true
                    } else if (!moved && event.action == MotionEvent.ACTION_UP) {
                        dismissMiniMenu()
                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        onBubbleTapped()
                        true
                    } else {
                        val screenW = resources.displayMetrics.widthPixels
                        val margin = (8 * density).toInt()
                        params.x = if (params.x + pillW / 2 < screenW / 2) margin else screenW - pillW - margin
                        val maxY = resources.displayMetrics.heightPixels - pillH - (72 * density).toInt()
                        params.y = params.y.coerceIn((40 * density).toInt(), maxY)
                        windowManager.updateViewLayout(view, params)
                        true
                    }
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
            setBubbleState(idleBadgeText(), COLOR_IDLE, COLOR_TEXT_IDLE, COLOR_STROKE_IDLE)
            isTranslating = false
        }
    }

    private fun toggleMiniMenu() {
        if (menuView != null) {
            dismissMiniMenu()
            return
        }
        dismissReaderCard()

        val density = resources.displayMetrics.density
        val pad = (12 * density).toInt()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 18 * density
                setColor(COLOR_IDLE)
                setStroke((1 * density).toInt(), COLOR_BORDER)
            }
            elevation = 16 * density
        }

        // Action 1: Read Incoming Foreign Message (e.g. Chinese -> EN / Hinglish)
        val readBtn = makeActionChip("Read Last Msg (→ EN/Hinglish)", COLOR_SUCCESS, COLOR_TEXT_DARK) {
            dismissMiniMenu()
            readAndShowLastMessage()
        }
        container.addView(readBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (8 * density).toInt() })

        // Quick Output Language label
        val langLabel = TextView(this).apply {
            text = "OUTPUT LANGUAGE"
            setTextColor(COLOR_TEXT_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            paint.isFakeBoldText = true
        }
        container.addView(langLabel, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (6 * density).toInt() })

        // Quick Output Language pills row
        val quickLangs = listOf(
            TargetLanguage.ENGLISH,
            TargetLanguage.CHINESE,
            TargetLanguage.HINDI,
            TargetLanguage.JAPANESE,
            TargetLanguage.KOREAN,
            TargetLanguage.SPANISH
        )
        val langRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val app = application as? HinglishFlowApp
        for (lang in quickLangs) {
            val active = lang == currentTargetLang
            val chip = makeActionChip(
                text = lang.shortCode,
                bgColor = if (active) COLOR_SUCCESS else COLOR_SURFACE_ELEV,
                fgColor = if (active) COLOR_TEXT_DARK else COLOR_TEXT_IDLE,
                horizPadDp = 10,
                vertPadDp = 6
            ) {
                app?.appScope?.launch { app.settingsRepository.updateTargetLanguage(lang) }
                currentTargetLang = lang
                labelView?.text = idleBadgeText()
                dismissMiniMenu()
                Toast.makeText(
                    this@FloatingBubbleService,
                    "Output: ${lang.promptName}",
                    Toast.LENGTH_SHORT
                ).show()
            }
            langRow.addView(chip, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { rightMargin = (5 * density).toInt() })
        }
        container.addView(langRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (8 * density).toInt() })

        val closeBtn = makeActionChip("Close Menu", COLOR_SURFACE_ELEV, COLOR_TEXT_MUTED) {
            dismissMiniMenu()
        }
        container.addView(closeBtn)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER_HORIZONTAL or Gravity.CENTER_VERTICAL
        }

        windowManager.addView(container, params)
        menuView = container
    }

    private fun readAndShowLastMessage() {
        val acc = HinglishAccessibilityService.instance
        val app = application as? HinglishFlowApp ?: return

        val fromScreen = acc?.readLastIncomingMessage()
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val fromClip = clipboard.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
        val targetText = fromScreen?.takeIf { it.isNotBlank() } ?: fromClip.takeIf { it.isNotBlank() }

        if (targetText.isNullOrBlank()) {
            Toast.makeText(this, "No message found — copy the message or enable Accessibility.", Toast.LENGTH_LONG).show()
            return
        }

        showReaderCard(app, targetText, explainInHinglish = false)
    }

    private fun showReaderCard(app: HinglishFlowApp, sourceText: String, explainInHinglish: Boolean) {
        dismissReaderCard()
        val density = resources.displayMetrics.density
        val pad = (14 * density).toInt()

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 20 * density
                setColor(COLOR_IDLE)
                setStroke((1.2f * density).toInt(), COLOR_STROKE_IDLE)
            }
            elevation = 18 * density
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleView = TextView(this).apply {
            text = if (explainInHinglish) "MEANING · HINGLISH" else "MEANING · ENGLISH"
            setTextColor(COLOR_SUCCESS)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            paint.isFakeBoldText = true
        }
        headerRow.addView(titleView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val closeX = makeActionChip("✕", COLOR_SURFACE_ELEV, COLOR_TEXT_IDLE, horizPadDp = 10, vertPadDp = 4) {
            dismissReaderCard()
        }
        headerRow.addView(closeX)
        card.addView(headerRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (8 * density).toInt() })

        val srcPreview = TextView(this).apply {
            text = sourceText.take(120)
            setTextColor(COLOR_TEXT_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 2
        }
        card.addView(srcPreview, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (8 * density).toInt() })

        val resultView = TextView(this).apply {
            text = "Reading…"
            setTextColor(COLOR_TEXT_IDLE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        }
        card.addView(resultView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (10 * density).toInt() })

        var latestMeaning = ""
        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val toggleBtn = makeActionChip(
            text = if (explainInHinglish) "Show English" else "Show Hinglish",
            bgColor = COLOR_SURFACE_ELEV,
            fgColor = COLOR_TEXT_IDLE
        ) {
            showReaderCard(app, sourceText, explainInHinglish = !explainInHinglish)
        }
        btnRow.addView(toggleBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            rightMargin = (6 * density).toInt()
        })
        val copyBtn = makeActionChip("Copy", COLOR_SUCCESS, COLOR_TEXT_DARK) {
            if (latestMeaning.isNotBlank()) {
                val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cb.setPrimaryClip(ClipData.newPlainText("Hinglish Flow Meaning", latestMeaning))
                Toast.makeText(this@FloatingBubbleService, "Copied!", Toast.LENGTH_SHORT).show()
            }
        }
        btnRow.addView(copyBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(btnRow)

        val widthPx = (resources.displayMetrics.widthPixels * 0.88f).toInt()
        val params = WindowManager.LayoutParams(
            widthPx,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (72 * density).toInt()
        }

        windowManager.addView(card, params)
        readerCardView = card

        scope.launch {
            try {
                val res = app.translationEngine.understandForeign(sourceText, explainInHinglish)
                latestMeaning = res.text
                val tag = if (res.fromCache) "CACHE" else if (res.skipped) "LOCAL" else "${res.provider.uppercase()} · ${res.durationMs}ms"
                resultView.text = "${res.text}\n($tag)"
            } catch (e: Exception) {
                resultView.text = e.message ?: "Failed to read message."
                resultView.setTextColor(COLOR_ERROR)
            }
        }
    }

    private fun makeActionChip(
        text: String,
        bgColor: Int,
        fgColor: Int,
        horizPadDp: Int = 12,
        vertPadDp: Int = 8,
        onClick: () -> Unit
    ): TextView {
        val density = resources.displayMetrics.density
        return TextView(this).apply {
            this.text = text
            setTextColor(fgColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            setPadding(
                (horizPadDp * density).toInt(),
                (vertPadDp * density).toInt(),
                (horizPadDp * density).toInt(),
                (vertPadDp * density).toInt()
            )
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 12 * density
                setColor(bgColor)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun dismissMiniMenu() {
        menuView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        menuView = null
    }

    private fun dismissReaderCard() {
        readerCardView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        readerCardView = null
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
            .setContentText("Tap to rewrite · Long-press to read foreign msg or switch language")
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
        private val COLOR_SURFACE_ELEV = Color.parseColor("#1F1F26")
        private val COLOR_BORDER = Color.parseColor("#2E2E38")
        private val COLOR_SUCCESS = Color.parseColor("#34D399")
        private val COLOR_FALLBACK = Color.parseColor("#F59E0B")
        private val COLOR_ERROR = Color.parseColor("#EF4444")
        private val COLOR_TEXT_IDLE = Color.parseColor("#FAFAFA")
        private val COLOR_TEXT_DARK = Color.parseColor("#09090B")
        private val COLOR_TEXT_MUTED = Color.parseColor("#9CA3AF")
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
