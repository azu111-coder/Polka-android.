package com.murchik.pet

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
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
        private const val PET_W = 150
        private const val PET_H = 140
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
            PET_W, PET_H,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            android.graphics.PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 25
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Мурчик", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun notification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL)
        else Notification.Builder(this)
        return builder.setContentTitle("Мурчик гуляет")
            .setContentText("Коснись котика, чтобы поиграть с ним")
            .setSmallIcon(android.R.drawable.sym_def_app_icon)
            .setOngoing(true).build()
    }

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onDestroy() {
        petView?.end()
        petView?.let { runCatching { windowManager.removeView(it) } }
        petView = null
        super.onDestroy()
    }

    inner class PetView : View(this@PetOverlayService) {
        var layoutParamsRef: WindowManager.LayoutParams? = null
        private val handler = Handler(Looper.getMainLooper())
        private val fur = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(224, 185, 137) }
        private val lightFur = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(244, 216, 179) }
        private val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(74, 54, 43) }
        private val eye = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(38, 31, 26) }
        private val pink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(207, 125, 119) }
        private val heartPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(239, 116, 135) }
        private var direction = 1
        private var frame = 0
        private var verticalDirection = 1
        private var mood = Mood.RUN
        private var moodTicks = 0
        private var jump = 0f
        private var blink = 0
        private var heartTicks = 0
        private var downX = 0f
        private var downY = 0f
        private var startWindowX = 0
        private var startWindowY = 0
        private var dragged = false

        private enum class Mood { RUN, IDLE, PLAY, WASH, SLEEP }

        private val tick = object : Runnable {
            override fun run() {
                frame++
                if (moodTicks > 0) moodTicks--
                if (heartTicks > 0) heartTicks--
                if (jump > 0f) jump = (jump - 1.8f).coerceAtLeast(0f)
                if (moodTicks == 0) {
                    mood = if (Random.nextInt(100) < 20) {
                        when (Random.nextInt(3)) {
                            0 -> Mood.WASH
                            1 -> Mood.IDLE
                            else -> Mood.SLEEP
                        }
                    } else Mood.RUN
                    moodTicks = if (mood == Mood.RUN) Random.nextInt(35, 100) else Random.nextInt(20, 42)
                }
                if (mood == Mood.RUN && frame % 2 == 0) movePet()
                if (frame % 83 == 0) blink = 5
                if (blink > 0) blink--
                invalidate()
                handler.postDelayed(this, 40L)
            }
        }

        fun begin() { handler.post(tick) }
        fun end() { handler.removeCallbacksAndMessages(null) }

        private fun movePet() {
            val p = layoutParamsRef ?: return
            val metrics = resources.displayMetrics
            val maxX = (metrics.widthPixels - PET_W).coerceAtLeast(0)
            val maxY = (metrics.heightPixels - PET_H).coerceAtLeast(0)
            p.x += direction * 7
            p.y += verticalDirection * 2
            if (p.x < 0 || p.x > maxX) {
                direction *= -1
                p.x = p.x.coerceIn(0, maxX)
            }
            if (p.y < 30 || p.y > maxY) {
                verticalDirection *= -1
                p.y = p.y.coerceIn(30, maxY)
            }
            if (Random.nextInt(100) < 2) verticalDirection *= -1
            runCatching { windowManager.updateViewLayout(this, p) }
        }

        private fun reactToTap() {
            mood = Mood.PLAY
            moodTicks = 42
            jump = 25f
            heartTicks = 30
            direction *= -1
            invalidate()
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            val p = layoutParamsRef ?: return true
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startWindowX = p.x
                    startWindowY = p.y
                    dragged = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (abs(dx) + abs(dy) > 10) dragged = true
                    if (dragged) {
                        p.x = (startWindowX + dx.toInt()).coerceIn(0, (resources.displayMetrics.widthPixels - PET_W).coerceAtLeast(0))
                        p.y = (startWindowY + dy.toInt()).coerceIn(0, (resources.displayMetrics.heightPixels - PET_H).coerceAtLeast(0))
                        runCatching { windowManager.updateViewLayout(this, p) }
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) reactToTap()
                    return true
                }
            }
            return true
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val save = canvas.save()
            if (direction < 0) canvas.scale(-1f, 1f, width / 2f, height / 2f)
            val bob = if (mood == Mood.RUN && frame % 8 < 4) 4f else 0f
            val lift = jump
            val bodyTop = 78f + bob - lift
            val tail = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(203, 160, 115)
                style = Paint.Style.STROKE
                strokeWidth = 13f
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawArc(RectF(91f, 48f + bob - lift, 139f, 112f + bob - lift), 190f, 150f, false, tail)
            canvas.drawOval(RectF(28f, bodyTop, 120f, 128f + bob - lift), fur)
            val step = if (mood == Mood.RUN && frame % 10 < 5) 5f else 0f
            canvas.drawOval(RectF(39f, 103f + bob - lift + step, 60f, 133f + bob - lift + step), lightFur)
            canvas.drawOval(RectF(83f, 103f + bob - lift - step, 104f, 133f + bob - lift - step), lightFur)
            val leftEar = Path().apply { moveTo(29f, 48f + bob - lift); lineTo(31f, 8f + bob - lift); lineTo(58f, 37f + bob - lift); close() }
            val rightEar = Path().apply { moveTo(74f, 37f + bob - lift); lineTo(101f, 8f + bob - lift); lineTo(99f, 53f + bob - lift); close() }
            canvas.drawPath(leftEar, fur)
            canvas.drawPath(rightEar, fur)
            canvas.drawCircle(65f, 58f + bob - lift, 43f, fur)
            canvas.drawCircle(45f, 75f + bob - lift, 20f, lightFur)
            canvas.drawCircle(83f, 75f + bob - lift, 20f, lightFur)
            if (mood == Mood.SLEEP || blink > 0) {
                val closed = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(55, 42, 34); style = Paint.Style.STROKE; strokeWidth = 3.5f; strokeCap = Paint.Cap.ROUND
                }
                canvas.drawLine(37f, 55f + bob - lift, 53f, 55f + bob - lift, closed)
                canvas.drawLine(77f, 55f + bob - lift, 93f, 55f + bob - lift, closed)
            } else {
                canvas.drawOval(RectF(35f, 44f + bob - lift, 54f, 64f + bob - lift), eye)
                canvas.drawOval(RectF(75f, 44f + bob - lift, 94f, 64f + bob - lift), eye)
                canvas.drawCircle(48f, 49f + bob - lift, 4f, lightFur)
                canvas.drawCircle(88f, 49f + bob - lift, 4f, lightFur)
            }
            canvas.drawCircle(65f, 72f + bob - lift, 5f, pink)
            val mouth = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(95, 64, 54); style = Paint.Style.STROKE; strokeWidth = 2.5f
            }
            canvas.drawArc(RectF(56f, 72f + bob - lift, 65f, 83f + bob - lift), 5f, 100f, false, mouth)
            canvas.drawArc(RectF(65f, 72f + bob - lift, 74f, 83f + bob - lift), 75f, 100f, false, mouth)
            if (heartTicks > 0) {
                val heart = Path().apply {
                    moveTo(112f, 28f); cubicTo(99f, 17f, 94f, 34f, 112f, 46f)
                    cubicTo(130f, 34f, 125f, 17f, 112f, 28f); close()
                }
                canvas.drawPath(heart, heartPaint)
            }
            if (mood == Mood.WASH) {
                canvas.drawCircle(116f, 67f, 5f, pink)
            }
            canvas.restoreToCount(save)
        }
    }
}
