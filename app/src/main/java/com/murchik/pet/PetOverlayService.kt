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
import kotlin.math.sin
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

    private enum class Mood { RUN, IDLE, PLAY, WASH, SLEEP }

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
        private var posX = 25f
        private var posY = 260f
        private var velocityX = 0f
        private var velocityY = 0f
        private var initializedPosition = false
        private var turnPause = 0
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

        private val tick = object : Runnable {
            override fun run() {
                frame++
                if (!initializedPosition) {
                    layoutParamsRef?.let { posX = it.x.toFloat(); posY = it.y.toFloat() }
                    initializedPosition = true
                }
                if (moodTicks > 0) moodTicks--
                if (heartTicks > 0) heartTicks--
                jump *= 0.82f
                if (jump < 0.25f) jump = 0f

                if (moodTicks == 0) {
                    mood = if (Random.nextInt(100) < 24) {
                        when (Random.nextInt(3)) {
                            0 -> Mood.WASH
                            1 -> Mood.IDLE
                            else -> Mood.SLEEP
                        }
                    } else Mood.RUN
                    moodTicks = if (mood == Mood.RUN) Random.nextInt(100, 220) else Random.nextInt(55, 110)
                }

                movePetSmoothly()
                if (frame % 170 == 0) blink = 8
                if (blink > 0) blink--
                invalidate()
                handler.postDelayed(this, 16L)
            }
        }

        fun begin() { handler.post(tick) }
        fun end() { handler.removeCallbacksAndMessages(null) }

        private fun movePetSmoothly() {
            val p = layoutParamsRef ?: return
            val metrics = resources.displayMetrics
            val maxX = (metrics.widthPixels - PET_W).coerceAtLeast(0).toFloat()
            val maxY = (metrics.heightPixels - PET_H).coerceAtLeast(30).toFloat()

            if (mood == Mood.RUN) {
                if (turnPause > 0) turnPause--
                val targetSpeed = if (turnPause > 0) 0f else direction * 3.2f
                velocityX += (targetSpeed - velocityX) * 0.075f
                // Explore the full screen instead of staying near the starting height.
                val targetVertical = verticalDirection * 2.25f
                velocityY += (targetVertical - velocityY) * 0.055f
                if (Random.nextInt(100) < 3 && turnPause == 0) {
                    verticalDirection = if (Random.nextBoolean()) 1 else -1
                }
            } else {
                velocityX *= 0.91f
                velocityY *= 0.88f
            }

            posX += velocityX
            posY += velocityY
            if (posX < 0f || posX > maxX) {
                posX = posX.coerceIn(0f, maxX)
                direction = if (posX <= 0f) 1 else -1
                velocityX *= 0.35f
                turnPause = 10
            }
            if (posY < 30f || posY > maxY) {
                posY = posY.coerceIn(30f, maxY)
                verticalDirection *= -1
                velocityY *= 0.4f
            }

            p.x = posX.toInt()
            p.y = posY.toInt()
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
            val phase = frame * 0.16f
            val bob = when (mood) {
                Mood.RUN -> (sin(phase.toDouble()).toFloat() + 1f) * 2.8f
                Mood.PLAY -> -jump * 0.45f + sin(phase.toDouble()).toFloat() * 1.5f
                Mood.SLEEP -> 2f + sin(phase * 0.35f).toFloat() * 1.8f
                else -> sin(phase * 0.45f).toFloat() * 0.8f
            }
            val y = bob - jump
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            fun paint(color: Int, style: Paint.Style = Paint.Style.FILL, stroke: Float = 1f): Paint =
                Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; this.style = style; this.strokeWidth = stroke; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
            val coat = Color.rgb(222, 174, 124)
            val coatLight = Color.rgb(246, 222, 190)
            val coatShadow = Color.rgb(190, 139, 94)
            val innerEar = Color.rgb(193, 119, 111)
            val brown = Color.rgb(73, 52, 40)
            val pinkNose = Color.rgb(213, 133, 133)
            val cream = paint(coatLight)
            val fur = paint(coat)
            val shadow = paint(coatShadow)
            val line = paint(brown, Paint.Style.STROKE, 2.4f)

            canvas.save()
            if (direction < 0) canvas.scale(-1f, 1f, width / 2f, height / 2f)
            canvas.translate(0f, y)

            // Big fluffy tail, with a soft rounded tip.
            val tail = Path().apply {
                moveTo(99f, 91f)
                cubicTo(119f, 91f, 123f, 67f, 135f, 72f)
                cubicTo(146f, 77f, 137f, 97f, 124f, 101f)
            }
            canvas.drawPath(tail, paint(coatShadow, Paint.Style.STROKE, 15f))
            canvas.drawPath(tail, paint(coat, Paint.Style.STROKE, 10f))

            // Plump body and little paws.
            canvas.drawOval(RectF(27f, 69f, 116f, 132f), fur)
            canvas.drawOval(RectF(37f, 98f, 108f, 132f), cream)
            val gait = if (mood == Mood.RUN) sin(phase.toDouble()).toFloat() * 5f else -1f
            canvas.drawOval(RectF(36f, 111f + gait, 61f, 136f + gait), cream)
            canvas.drawOval(RectF(83f, 111f - gait, 108f, 136f - gait), cream)
            canvas.drawLine(47f, 124f + gait, 47f, 131f + gait, paint(coatShadow, Paint.Style.STROKE, 1.5f))
            canvas.drawLine(94f, 124f - gait, 94f, 131f - gait, paint(coatShadow, Paint.Style.STROKE, 1.5f))

            // Rounded ears: curved silhouettes, never sharp triangles.
            val ears = Path().apply {
                // Two clearly pointed feline ears with softly curved outer edges.
                moveTo(29f, 48f)
                cubicTo(25f, 35f, 18f, 13f, 27f, 10f)
                cubicTo(36f, 7f, 47f, 29f, 51f, 38f)
                cubicTo(59f, 34f, 70f, 10f, 81f, 10f)
                cubicTo(94f, 10f, 101f, 34f, 98f, 49f)
                close()
            }
            canvas.drawPath(ears, fur)
            val earLeft = Path().apply {
                moveTo(28f, 36f); cubicTo(27f, 26f, 25f, 18f, 29f, 18f)
                cubicTo(35f, 20f, 42f, 32f, 44f, 40f); close()
            }
            val earRight = Path().apply {
                moveTo(78f, 40f); cubicTo(83f, 29f, 91f, 18f, 95f, 19f)
                cubicTo(99f, 23f, 94f, 36f, 93f, 43f); close()
            }
            canvas.drawPath(earLeft, paint(innerEar))
            canvas.drawPath(earRight, paint(innerEar))

            // Round head with cheek fluff.
            canvas.drawCircle(64f, 62f, 38f, fur)
            canvas.drawCircle(34f, 75f, 11f, fur)
            canvas.drawCircle(94f, 75f, 11f, fur)
            canvas.drawOval(RectF(38f, 72f, 90f, 105f), cream)

            // Soft forehead stripes and tiny fur tufts.
            canvas.drawArc(RectF(43f, 28f, 59f, 48f), 205f, 95f, false, paint(coatShadow, Paint.Style.STROKE, 3f))
            canvas.drawArc(RectF(63f, 25f, 80f, 47f), 245f, 90f, false, paint(coatShadow, Paint.Style.STROKE, 3f))
            canvas.drawArc(RectF(79f, 31f, 91f, 48f), 260f, 75f, false, paint(coatShadow, Paint.Style.STROKE, 2.5f))

            // Expressive eyes, blinks and cheek blush.
            canvas.drawCircle(44f, 59f, 12f, paint(Color.rgb(255, 250, 239)))
            canvas.drawCircle(83f, 59f, 12f, paint(Color.rgb(255, 250, 239)))
            if (mood == Mood.SLEEP || blink > 0) {
                canvas.drawArc(RectF(34f, 53f, 54f, 66f), 5f, 170f, false, line)
                canvas.drawArc(RectF(73f, 53f, 93f, 66f), 5f, 170f, false, line)
            } else {
                val pupilShift = if (mood == Mood.PLAY) 3f else 0f
                canvas.drawOval(RectF(39f + pupilShift, 52f, 49f + pupilShift, 67f), paint(Color.rgb(79, 119, 91)))
                canvas.drawOval(RectF(78f + pupilShift, 52f, 88f + pupilShift, 67f), paint(Color.rgb(79, 119, 91)))
                canvas.drawCircle(44f + pupilShift, 56f, 3.2f, paint(Color.WHITE))
                canvas.drawCircle(83f + pupilShift, 56f, 3.2f, paint(Color.WHITE))
            }
            canvas.drawOval(RectF(27f, 77f, 43f, 84f), paint(Color.rgb(238, 164, 151).also { }))
            canvas.drawOval(RectF(86f, 77f, 102f, 84f), paint(Color.rgb(238, 164, 151)))

            // Muzzle, nose, smile and delicate whiskers.
            canvas.drawOval(RectF(49f, 72f, 65f, 86f), cream)
            canvas.drawOval(RectF(64f, 72f, 80f, 86f), cream)
            canvas.drawCircle(64f, 76f, 4f, paint(pinkNose))
            canvas.drawLine(64f, 79f, 64f, 84f, line)
            canvas.drawArc(RectF(55f, 80f, 65f, 89f), 5f, 105f, false, line)
            canvas.drawArc(RectF(63f, 80f, 73f, 89f), 70f, 105f, false, line)
            canvas.drawLine(37f, 79f, 17f, 75f, paint(coatShadow, Paint.Style.STROKE, 1.5f))
            canvas.drawLine(37f, 84f, 16f, 87f, paint(coatShadow, Paint.Style.STROKE, 1.5f))
            canvas.drawLine(91f, 79f, 111f, 75f, paint(coatShadow, Paint.Style.STROKE, 1.5f))
            canvas.drawLine(91f, 84f, 112f, 87f, paint(coatShadow, Paint.Style.STROKE, 1.5f))

            // Playful paw wave while grooming.
            if (mood == Mood.WASH || mood == Mood.PLAY) {
                val pawY = if (mood == Mood.PLAY) 77f - (frame % 12) else 65f
                canvas.drawLine(92f, 102f, 104f, pawY, paint(coat, Paint.Style.STROKE, 12f))
                canvas.drawCircle(104f, pawY, 8f, cream)
            }
            if (heartTicks > 0) {
                val heart = Path().apply {
                    moveTo(116f, 22f); cubicTo(102f, 9f, 96f, 27f, 116f, 43f)
                    cubicTo(136f, 27f, 130f, 9f, 116f, 22f); close()
                }
                canvas.drawPath(heart, paint(Color.rgb(238, 111, 139)))
            }
            if (mood == Mood.SLEEP) {
                val z = paint(Color.rgb(145, 157, 181))
                z.textSize = 17f
                z.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
                canvas.drawText("z", 108f, 34f, z)
                canvas.drawText("z", 121f, 20f, z)
            }
            canvas.restore()
        }
    }
}
