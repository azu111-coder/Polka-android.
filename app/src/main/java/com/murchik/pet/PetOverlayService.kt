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
import android.os.SystemClock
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

    private enum class Mood { RUN, IDLE, PLAY, WASH, SLEEP, EAT, SIT, LIE, ROLL, STRETCH }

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
        private var isDragging = false
        private var lastTapTime = 0L
        private var bowlTicks = 0

        private val tick = object : Runnable {
            override fun run() {
                frame++
                if (!initializedPosition) {
                    layoutParamsRef?.let { posX = it.x.toFloat(); posY = it.y.toFloat() }
                    initializedPosition = true
                }
                if (moodTicks > 0) moodTicks--
                if (heartTicks > 0) heartTicks--
                if (bowlTicks > 0) bowlTicks--
                jump *= 0.82f
                if (jump < 0.25f) jump = 0f

                if (bowlTicks > 0) {
                    mood = Mood.EAT
                    moodTicks = bowlTicks
                } else if (moodTicks == 0) {
                    mood = if (Random.nextInt(100) < 24) {
                        when (Random.nextInt(7)) {
                            0 -> Mood.WASH
                            1 -> Mood.IDLE
                            2 -> Mood.SLEEP
                            3 -> Mood.SIT
                            4 -> Mood.LIE
                            5 -> Mood.ROLL
                            else -> Mood.STRETCH
                        }
                    } else Mood.RUN
                    moodTicks = if (mood == Mood.RUN) Random.nextInt(100, 220) else Random.nextInt(90, 190)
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
            if (isDragging) return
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

        private fun feedCat() {
            bowlTicks = 240
            mood = Mood.EAT
            moodTicks = bowlTicks
            velocityX = 0f
            velocityY = 0f
            heartTicks = 24
            invalidate()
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
                    isDragging = true
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (abs(dx) + abs(dy) > 10) dragged = true
                    if (dragged) {
                        p.x = (startWindowX + dx.toInt()).coerceIn(0, (resources.displayMetrics.widthPixels - PET_W).coerceAtLeast(0))
                        p.y = (startWindowY + dy.toInt()).coerceIn(0, (resources.displayMetrics.heightPixels - PET_H).coerceAtLeast(0))
                        posX = p.x.toFloat()
                        posY = p.y.toFloat()
                        velocityX = 0f
                        velocityY = 0f
                        runCatching { windowManager.updateViewLayout(this, p) }
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    isDragging = false
                    if (!dragged) {
                        val now = SystemClock.uptimeMillis()
                        if (now - lastTapTime <= 350L) {
                            feedCat()
                            lastTapTime = 0L
                        } else {
                            lastTapTime = now
                            reactToTap()
                        }
                    } else {
                        posX = p.x.toFloat()
                        posY = p.y.toFloat()
                        velocityX = 0f
                        velocityY = 0f
                        mood = Mood.IDLE
                        moodTicks = 45
                    }
                    return true
                }
            }
            return true
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val phase = frame * 0.22f
            val bob = when (mood) {
                Mood.RUN -> sin(phase.toDouble()).toFloat() * 1.8f
                Mood.PLAY -> -jump * 0.35f + sin(phase.toDouble()).toFloat()
                Mood.SLEEP -> 1.5f + sin(phase * 0.3f).toFloat()
                Mood.EAT -> 2.5f + sin(phase * 0.8f).toFloat()
                Mood.SIT -> sin(phase * 0.18f).toFloat() * 1.8f
                Mood.LIE -> sin(phase * 0.35f).toFloat() * 1.2f
                Mood.ROLL -> sin(phase * 0.12f).toFloat() * 2f
                Mood.STRETCH -> sin(phase * 0.25f).toFloat() * 1.5f
                else -> 0f
            }
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            fun paint(color: Int, style: Paint.Style = Paint.Style.FILL, stroke: Float = 1f): Paint =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.color = color
                    this.style = style
                    this.strokeWidth = stroke
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }

            val coat = Color.rgb(222, 174, 124)
            val coatLight = Color.rgb(246, 222, 190)
            val coatShadow = Color.rgb(190, 139, 94)
            val innerEar = Color.rgb(193, 119, 111)
            val brown = Color.rgb(73, 52, 40)
            val cream = paint(coatLight)
            val fur = paint(coat)
            val line = paint(brown, Paint.Style.STROKE, 2.2f)

            // Special relaxed poses have distinct silhouettes and small natural movements.
            if (mood == Mood.SIT || mood == Mood.LIE || mood == Mood.ROLL || mood == Mood.STRETCH) {
                canvas.save()
                val wiggle = sin(phase * 0.9f).toFloat()
                if (mood == Mood.SIT) {
                    // Sitting on hind legs and looking around.
                    canvas.drawOval(RectF(44f, 85f, 112f, 123f), paint(coatShadow))
                    canvas.drawOval(RectF(55f, 47f, 105f, 111f), fur)
                    canvas.drawOval(RectF(68f, 75f, 101f, 108f), cream)
                    canvas.drawCircle(91f, 48f, 27f, fur)
                    val ears = Path().apply {
                        moveTo(69f, 32f); lineTo(70f, 8f); lineTo(85f, 29f)
                        moveTo(94f, 29f); lineTo(112f, 8f); lineTo(111f, 35f)
                    }
                    canvas.drawPath(ears, paint(coat))
                    canvas.drawCircle(82f + wiggle * 2f, 47f, 3.5f, eye)
                    canvas.drawCircle(101f + wiggle * 2f, 47f, 3.5f, eye)
                    canvas.drawCircle(92f + wiggle * 2f, 57f, 3f, pink)
                    canvas.drawLine(65f, 112f, 50f, 125f, line)
                    canvas.drawLine(99f, 112f, 116f, 124f, line)
                    canvas.drawLine(79f, 105f, 76f, 124f, paint(coatShadow, Paint.Style.STROKE, 9f))
                } else if (mood == Mood.LIE) {
                    // Side resting pose with a gentle breathing motion and paw twitch.
                    canvas.drawOval(RectF(24f, 78f, 126f, 120f), fur)
                    canvas.drawOval(RectF(45f, 91f, 112f, 117f), cream)
                    canvas.drawCircle(119f, 82f, 27f, fur)
                    canvas.drawCircle(130f, 83f, 3f, pink)
                    canvas.drawCircle(126f, 74f, 3f, eye)
                    canvas.drawOval(RectF(34f, 107f, 53f, 120f + wiggle * 4f), cream)
                    canvas.drawOval(RectF(73f, 108f, 93f, 121f - wiggle * 4f), cream)
                    canvas.drawLine(35f, 91f, 12f, 77f, paint(coatShadow, Paint.Style.STROKE, 10f))
                } else if (mood == Mood.ROLL) {
                    // Belly-up play with paws waving as the body rocks gently.
                    canvas.save()
                    canvas.rotate(wiggle * 13f, 77f, 91f)
                    canvas.drawOval(RectF(30f, 67f, 119f, 119f), fur)
                    canvas.drawOval(RectF(49f, 77f, 108f, 113f), cream)
                    canvas.drawCircle(119f, 78f, 25f, fur)
                    canvas.drawCircle(128f, 80f, 3f, pink)
                    canvas.drawCircle(124f, 71f, 3f, eye)
                    canvas.drawLine(52f, 77f, 38f, 49f + wiggle * 8f, paint(coat, Paint.Style.STROKE, 11f))
                    canvas.drawLine(89f, 75f, 102f, 45f - wiggle * 8f, paint(coat, Paint.Style.STROKE, 11f))
                    canvas.drawLine(54f, 111f, 40f, 132f - wiggle * 7f, paint(coatShadow, Paint.Style.STROKE, 10f))
                    canvas.drawLine(91f, 111f, 108f, 132f + wiggle * 7f, paint(coatShadow, Paint.Style.STROKE, 10f))
                    canvas.restore()
                } else {
                    // Long stretch with front paws reaching forward.
                    canvas.drawOval(RectF(28f, 79f, 112f, 116f), fur)
                    canvas.drawCircle(119f, 73f, 25f, fur)
                    canvas.drawCircle(130f, 76f, 3f, pink)
                    canvas.drawCircle(124f, 66f, 3f, eye)
                    canvas.drawLine(102f, 92f, 143f, 111f + wiggle * 3f, paint(coat, Paint.Style.STROKE, 10f))
                    canvas.drawLine(99f, 98f, 139f, 123f - wiggle * 3f, paint(coat, Paint.Style.STROKE, 10f))
                    canvas.drawLine(39f, 103f, 23f, 119f, paint(coatShadow, Paint.Style.STROKE, 10f))
                    canvas.drawLine(59f, 106f, 47f, 125f, paint(coatShadow, Paint.Style.STROKE, 10f))
                }
                canvas.restore()
                if (heartTicks > 0) {
                    val heart = Path().apply {
                        moveTo(115f, 20f); cubicTo(101f, 7f, 95f, 25f, 115f, 41f)
                        cubicTo(135f, 25f, 129f, 7f, 115f, 20f); close()
                    }
                    canvas.drawPath(heart, paint(Color.rgb(238, 111, 139)))
                }
                return
            }

            canvas.save()
            if (direction < 0) canvas.scale(-1f, 1f, width / 2f, height / 2f)
            canvas.translate(0f, bob - jump * 0.25f)

            // Tail behind the body: long and curved like a cat's tail.
            val tail = Path().apply {
                moveTo(32f, 91f)
                cubicTo(10f, 85f, 12f, 54f, 25f, 48f)
                cubicTo(35f, 43f, 38f, 57f, 29f, 65f)
            }
            canvas.drawPath(tail, paint(coatShadow, Paint.Style.STROKE, 13f))
            canvas.drawPath(tail, paint(coat, Paint.Style.STROKE, 8f))

            // Four separate legs. Front and rear pairs swing in opposite phases.
            val stride = if (mood == Mood.RUN) sin(phase.toDouble()).toFloat() * 11f else 0f
            val rearSwing = stride
            val frontSwing = -stride
            fun leg(x: Float, swing: Float, shade: Int) {
                val legPaint = paint(shade, Paint.Style.STROKE, 10f)
                val pawPaint = paint(coatLight)
                val topY = 91f
                val bottomY = 125f + swing
                canvas.drawLine(x, topY, x + swing * 0.45f, bottomY - 5f, legPaint)
                canvas.drawOval(
                    RectF(x - 7f + swing * 0.45f, bottomY - 7f, x + 8f + swing * 0.45f, bottomY + 3f),
                    pawPaint
                )
            }

            // Far-side legs first, then the body, then near-side legs for depth.
            leg(45f, -rearSwing, coatShadow)
            leg(91f, -frontSwing, coatShadow)

            // Long, low feline body rather than an upright humanoid shape.
            canvas.drawOval(RectF(27f, 61f, 111f, 111f), fur)
            canvas.drawOval(RectF(43f, 84f, 105f, 108f), cream)

            leg(55f, rearSwing, coat)
            leg(101f, frontSwing, coat)

            // Neck and head in side profile, facing right.
            canvas.drawOval(RectF(83f, 48f, 126f, 91f), fur)

            // Pointed cat ears.
            val ears = Path().apply {
                moveTo(91f, 60f)
                cubicTo(86f, 45f, 87f, 29f, 94f, 31f)
                cubicTo(101f, 35f, 103f, 47f, 104f, 54f)
                cubicTo(111f, 44f, 121f, 34f, 126f, 40f)
                cubicTo(131f, 47f, 124f, 61f, 120f, 66f)
                close()
            }
            canvas.drawPath(ears, fur)
            val inner = Path().apply {
                moveTo(94f, 52f); lineTo(94f, 37f); lineTo(101f, 54f); close()
                moveTo(115f, 57f); lineTo(124f, 44f); lineTo(120f, 61f); close()
            }
            canvas.drawPath(inner, paint(innerEar))

            // One visible eye and a projecting muzzle make the profile unmistakably feline.
            canvas.drawCircle(111f, 67f, 5.5f, paint(Color.rgb(255, 250, 239)))
            if (mood == Mood.SLEEP || blink > 0) {
                canvas.drawArc(RectF(105f, 65f, 117f, 71f), 5f, 170f, false, line)
            } else {
                canvas.drawCircle(113f, 67f, 3.2f, paint(Color.rgb(79, 119, 91)))
                canvas.drawCircle(114f, 65f, 1.2f, paint(Color.WHITE))
            }
            canvas.drawOval(RectF(116f, 73f, 139f, 87f), cream)
            canvas.drawCircle(137f, 78f, 3f, paint(Color.rgb(213, 133, 133)))
            canvas.drawArc(RectF(126f, 80f, 139f, 91f), 5f, 95f, false, line)
            canvas.drawLine(129f, 80f, 145f, 76f, paint(coatShadow, Paint.Style.STROKE, 1.4f))
            canvas.drawLine(129f, 84f, 145f, 87f, paint(coatShadow, Paint.Style.STROKE, 1.4f))

            // Small forehead stripes.
            canvas.drawLine(99f, 58f, 103f, 63f, paint(coatShadow, Paint.Style.STROKE, 2f))
            canvas.drawLine(105f, 54f, 108f, 60f, paint(coatShadow, Paint.Style.STROKE, 2f))

            if (mood == Mood.WASH || mood == Mood.PLAY) {
                val pawY = if (mood == Mood.PLAY) 78f - (frame % 12) else 70f
                canvas.drawLine(102f, 91f, 110f, pawY, paint(coat, Paint.Style.STROKE, 9f))
                canvas.drawCircle(110f, pawY, 6f, cream)
            }
            if (mood == Mood.EAT && bowlTicks > 0) {
                // A small food bowl appears by Murchik's front paws while he eats.
                val bowl = paint(Color.rgb(205, 112, 82))
                val rim = paint(Color.rgb(244, 205, 157))
                canvas.drawOval(RectF(105f, 105f, 145f, 124f), bowl)
                canvas.drawOval(RectF(108f, 103f, 142f, 115f), rim)
                canvas.drawOval(RectF(113f, 105f, 137f, 112f), paint(Color.rgb(126, 78, 48)))
                canvas.drawCircle(120f, 107f, 2.5f, paint(Color.rgb(218, 166, 83)))
                canvas.drawCircle(130f, 108f, 2.5f, paint(Color.rgb(218, 166, 83)))
            }
            if (heartTicks > 0) {
                val heart = Path().apply {
                    moveTo(115f, 20f); cubicTo(101f, 7f, 95f, 25f, 115f, 41f)
                    cubicTo(135f, 25f, 129f, 7f, 115f, 20f); close()
                }
                canvas.drawPath(heart, paint(Color.rgb(238, 111, 139)))
            }
            if (mood == Mood.SLEEP) {
                val z = paint(Color.rgb(145, 157, 181))
                z.textSize = 17f
                z.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
                canvas.drawText("z", 119f, 28f, z)
            }
            canvas.restore()
        }
    }
}
