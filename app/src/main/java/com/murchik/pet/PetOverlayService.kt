package com.murchik.pet

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import kotlin.math.abs
import kotlin.random.Random

class PetOverlayService : Service() {
    companion object {
        const val ACTION_START = "com.murchik.pet.START"
        const val ACTION_STOP = "com.murchik.pet.STOP"
        private const val CHANNEL = "murchik_pet"
    }

    private lateinit var windowManager: WindowManager
    private var petView: PetView? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopPet()
            else -> {
                startForeground(41, notification())
                if (petView == null) showPet()
            }
        }
        return START_NOT_STICKY
    }

    private fun showPet() {
        if (!android.provider.Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        val view = PetView()
        petView = view
        val params = WindowManager.LayoutParams(
            150, 140,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            android.graphics.PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 35
            y = 260
        }
        view.layoutParamsRef = params
        windowManager.addView(view, params)
        view.begin()
    }

    private fun stopPet() {
        petView?.let {
            it.end()
            runCatching { windowManager.removeView(it) }
        }
        petView = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Мурчик", NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun notification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else Notification.Builder(this)
        return builder.setContentTitle("Мурчик гуляет")
            .setContentText("Котик находится поверх приложений")
            .setSmallIcon(android.R.drawable.sym_def_app_icon)
            .setOngoing(true).build()
    }

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onDestroy() { stopPet(); super.onDestroy() }

    inner class PetView : View(this@PetOverlayService) {
        var layoutParamsRef: WindowManager.LayoutParams? = null
        private val handler = Handler(Looper.getMainLooper())
        private val fur = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(224, 185, 137) }
        private val lightFur = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(244, 216, 179) }
        private val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(74, 54, 43) }
        private val eye = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(38, 31, 26) }
        private val pink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(207, 125, 119) }
        private var direction = 1
        private var frame = 0
        private var paused = false
        private var downX = 0f
        private var downY = 0f
        private var startWindowX = 0
        private var startWindowY = 0
        private var dragged = false

        private val tick = object : Runnable {
            override fun run() {
                frame++
                if (frame % 95 == 0) paused = !paused
                if (!paused && frame % 2 == 0) movePet()
                invalidate()
                handler.postDelayed(this, 42L)
            }
        }

        fun begin() { handler.post(tick) }
        fun end() { handler.removeCallbacksAndMessages(null) }

        private fun movePet() {
            val p = layoutParamsRef ?: return
            val bounds = resources.displayMetrics.widthPixels
            p.x += direction * 5
            if (p.x < 0 || p.x > bounds - 150) {
                direction *= -1
                p.x = p.x.coerceIn(0, bounds - 150)
            }
            if (Random.nextInt(160) == 0) paused = true
            runCatching { windowManager.updateViewLayout(this, p) }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            val p = layoutParamsRef ?: return true
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY
                    startWindowX = p.x; startWindowY = p.y
                    dragged = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (abs(dx) + abs(dy) > 8) dragged = true
                    if (dragged) {
                        p.x = startWindowX + dx.toInt()
                        p.y = startWindowY + dy.toInt()
                        runCatching { windowManager.updateViewLayout(this, p) }
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) paused = !paused
                    return true
                }
            }
            return true
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val save = canvas.save()
            if (direction < 0) canvas.scale(-1f, 1f, width / 2f, height / 2f)
            val bob = if (!paused && frame % 8 < 4) 3f else 0f
            val legShift = if (!paused && frame % 10 < 5) 5f else -3f
            // Tail
            val tail = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(203, 160, 115); style = Paint.Style.STROKE; strokeWidth = 13f; strokeCap = Paint.Cap.ROUND
            }
            canvas.drawArc(RectF(91f, 48f + bob, 139f, 112f + bob), 190f, 150f, false, tail)
            // Feet and body
            canvas.drawOval(RectF(28f, 78f + bob, 120f, 128f + bob), fur)
            canvas.drawOval(RectF(39f, 103f + bob + legShift, 60f, 133f + bob + legShift), lightFur)
            canvas.drawOval(RectF(83f, 103f + bob - legShift, 104f, 133f + bob - legShift), lightFur)
            // Ears
            val leftEar = android.graphics.Path().apply { moveTo(29f, 48f + bob); lineTo(31f, 8f + bob); lineTo(58f, 37f + bob); close() }
            val rightEar = android.graphics.Path().apply { moveTo(74f, 37f + bob); lineTo(101f, 8f + bob); lineTo(99f, 53f + bob); close() }
            canvas.drawPath(leftEar, fur); canvas.drawPath(rightEar, fur)
            // Head and cheeks
            canvas.drawCircle(65f, 58f + bob, 43f, fur)
            canvas.drawCircle(45f, 75f + bob, 20f, lightFur)
            canvas.drawCircle(83f, 75f + bob, 20f, lightFur)
            canvas.drawOval(RectF(35f, 44f + bob, 54f, 64f + bob), eye)
            canvas.drawOval(RectF(75f, 44f + bob, 94f, 64f + bob), eye)
            canvas.drawCircle(48f, 49f + bob, 4f, lightFur)
            canvas.drawCircle(88f, 49f + bob, 4f, lightFur)
            canvas.drawCircle(65f, 72f + bob, 5f, pink)
            val mouth = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(95, 64, 54); style = Paint.Style.STROKE; strokeWidth = 2.5f }
            canvas.drawArc(RectF(56f, 72f + bob, 65f, 83f + bob), 5f, 100f, false, mouth)
            canvas.drawArc(RectF(65f, 72f + bob, 74f, 83f + bob), 75f, 100f, false, mouth)
            canvas.restoreToCount(save)
        }
    }
}
