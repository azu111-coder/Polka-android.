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
        private const val PET_H = 195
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

    private enum class Mood { RUN, IDLE, PLAY, WASH, SLEEP, EAT, SIT, LIE, ROLL, STRETCH, PARACHUTE }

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
        private var parachuteFrame = 0
        private var parachuteOriginX = 0f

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
                } else if (moodTicks == 0 && mood != Mood.PARACHUTE) {
                    mood = if (Random.nextInt(100) < 8) {
                        parachuteFrame = 0
                        parachuteOriginX = posX
                        velocityX = 0f
                        velocityY = 0f
                        Mood.PARACHUTE
                    } else if (Random.nextInt(100) < 24) {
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
                    moodTicks = when (mood) {
                        Mood.RUN -> Random.nextInt(100, 220)
                        Mood.PARACHUTE -> 420
                        else -> Random.nextInt(90, 190)
                    }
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

            if (mood == Mood.PARACHUTE) {
                parachuteFrame++
                // Hop upward, open the canopy, then glide down with a soft side-to-side sway.
                if (parachuteFrame <= 16) {
                    posY -= 3.8f
                    posX += direction * 0.35f
                } else {
                    val glide = (parachuteFrame - 16).toFloat()
                    posY += 1.35f
                    posX = parachuteOriginX + sin(glide * 0.075f) * 24f
                }
                posX = posX.coerceIn(0f, maxX)
                if (posY >= maxY || parachuteFrame >= 420) {
                    posY = posY.coerceIn(30f, maxY)
                    mood = Mood.RUN
                    moodTicks = Random.nextInt(110, 210)
                    velocityX = direction * 1.4f
                    velocityY = 0f
                    parachuteFrame = 0
                }
            } else if (mood == Mood.RUN) {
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

            // A compact, unmistakably feline 3/4 view: rounded head, short muzzle,
            // visible whiskers, striped coat and a high flexible tail.
            canvas.save()
            if (direction < 0) canvas.scale(-1f, 1f, width / 2f, height / 2f)
            canvas.translate(0f, bob - jump * 0.25f)
            // Reserve real vertical space for the inflated canopy and long suspension lines.
            if (mood == Mood.PARACHUTE) canvas.translate(0f, 48f)

            val bodyFur = paint(Color.rgb(224, 166, 105))
            val furLight = paint(Color.rgb(247, 218, 180))
            val furDark = paint(Color.rgb(166, 111, 69))
            val earPink = paint(Color.rgb(205, 126, 124))
            val ink = paint(Color.rgb(74, 48, 34), Paint.Style.STROKE, 2f)
            val white = paint(Color.rgb(255, 250, 239))
            val iris = paint(Color.rgb(91, 137, 91))
            val nose = paint(Color.rgb(211, 125, 132))
            val stride = if (mood == Mood.RUN) sin(phase.toDouble()).toFloat() * 9f else if (mood == Mood.PARACHUTE) sin(phase * 0.8f).toFloat() * 2.5f else 0f
            val tailWave = sin(phase * 0.65f).toFloat() * if (mood == Mood.RUN) 7f else 2f

            // Inflated dome stays clearly above the cat; suspension lines are drawn again
            // over the cat below so they visibly attach to a small shoulder harness.
            if (mood == Mood.PARACHUTE && parachuteFrame > 10) {
                val sway = sin((parachuteFrame - 16) * 0.075f).toFloat() * 3f
                canvas.save()
                canvas.rotate(sway, 75f, -23f)
                val canopy = Path().apply {
                    moveTo(7f, 9f)
                    cubicTo(10f, -23f, 29f, -48f, 75f, -50f)
                    cubicTo(121f, -48f, 140f, -23f, 143f, 9f)
                    cubicTo(124f, 17f, 103f, 15f, 75f, 13f)
                    cubicTo(47f, 15f, 26f, 17f, 7f, 9f)
                    close()
                }
                canvas.drawPath(canopy, paint(Color.rgb(218, 73, 66)))
                val leftPanel = Path().apply {
                    moveTo(75f, -50f)
                    cubicTo(52f, -40f, 34f, -15f, 25f, 13f)
                    lineTo(48f, 14f)
                    cubicTo(56f, -17f, 66f, -39f, 75f, -50f)
                    close()
                }
                val rightPanel = Path().apply {
                    moveTo(75f, -50f)
                    cubicTo(84f, -39f, 94f, -17f, 102f, 14f)
                    lineTo(125f, 13f)
                    cubicTo(116f, -15f, 98f, -40f, 75f, -50f)
                    close()
                }
                canvas.drawPath(leftPanel, paint(Color.rgb(255, 183, 91)))
                canvas.drawPath(rightPanel, paint(Color.rgb(246, 139, 73)))
                val highlight = Path().apply {
                    moveTo(75f, -46f)
                    cubicTo(91f, -34f, 105f, -13f, 111f, 4f)
                    cubicTo(94f, -4f, 83f, -20f, 75f, -46f)
                    close()
                }
                canvas.drawPath(highlight, paint(Color.argb(75, 255, 238, 204)))
                canvas.drawPath(canopy, paint(Color.rgb(126, 62, 55), Paint.Style.STROKE, 2f))
                canvas.restore()
            }

            // Soft ground shadow gives the little cat some visual weight.
            canvas.drawOval(RectF(20f, 126f, 127f, 137f), paint(Color.argb(42, 0, 0, 0)))

            // Tail is raised, thick at the base and tapered at the tip.
            val tail = Path().apply {
                moveTo(35f, 91f)
                cubicTo(14f, 83f, 15f, 55f, 27f, 42f + tailWave)
                cubicTo(35f, 32f + tailWave, 46f, 40f + tailWave, 39f, 51f + tailWave)
            }
            canvas.drawPath(tail, paint(Color.rgb(190, 130, 78), Paint.Style.STROKE, 15f))
            canvas.drawPath(tail, paint(Color.rgb(224, 166, 105), Paint.Style.STROKE, 10f))
            canvas.drawPath(tail, paint(Color.rgb(166, 111, 69), Paint.Style.STROKE, 2f))

            // Far legs swing opposite to the near legs.
            fun pawLeg(x: Float, swing: Float, color: Int) {
                val legPaint = paint(color, Paint.Style.STROKE, 10f)
                canvas.drawLine(x, 91f, x + swing * 0.5f, 121f + swing, legPaint)
                canvas.drawOval(
                    RectF(x - 7f + swing * 0.5f, 116f + swing, x + 8f + swing * 0.5f, 128f + swing),
                    furLight
                )
                canvas.drawLine(x - 3f + swing * 0.5f, 123f + swing, x + 3f + swing * 0.5f, 123f + swing,
                    paint(Color.rgb(218, 184, 151), Paint.Style.STROKE, 1f))
            }
            pawLeg(48f, -stride, Color.rgb(183, 128, 83))
            pawLeg(91f, stride, Color.rgb(183, 128, 83))

            // Low, rounded body with a cream chest and belly.
            val body = Path().apply {
                moveTo(31f, 79f)
                cubicTo(36f, 59f, 54f, 55f, 77f, 61f)
                cubicTo(101f, 62f, 115f, 77f, 111f, 101f)
                cubicTo(108f, 119f, 87f, 124f, 60f, 117f)
                cubicTo(38f, 112f, 25f, 99f, 31f, 79f)
                close()
            }
            canvas.drawPath(body, bodyFur)
            canvas.drawOval(RectF(49f, 88f, 105f, 116f), furLight)

            // Near legs are drawn over the body to keep all four paws readable.
            pawLeg(58f, stride, Color.rgb(224, 166, 105))
            pawLeg(101f, -stride, Color.rgb(224, 166, 105))

            // Three soft tabby stripes on the back.
            val stripe = paint(Color.rgb(169, 112, 69), Paint.Style.STROKE, 3f)
            canvas.drawArc(RectF(48f, 57f, 71f, 86f), 205f, 105f, false, stripe)
            canvas.drawArc(RectF(66f, 56f, 88f, 83f), 205f, 105f, false, stripe)
            canvas.drawArc(RectF(84f, 61f, 103f, 85f), 205f, 95f, false, stripe)

            // Neck and round head, slightly turned toward the viewer.
            canvas.drawOval(RectF(82f, 59f, 112f, 103f), furLight)
            canvas.drawCircle(105f, 58f, 31f, bodyFur)

            // Two triangular ears with pink inner bodyFur; rounded bases avoid a fox-like look.
            val leftEar = Path().apply {
                moveTo(82f, 43f); quadTo(77f, 13f, 96f, 28f)
                quadTo(103f, 35f, 101f, 48f); close()
            }
            val rightEar = Path().apply {
                moveTo(108f, 43f); quadTo(122f, 14f, 130f, 39f)
                quadTo(132f, 49f, 121f, 54f); close()
            }
            canvas.drawPath(leftEar, bodyFur)
            canvas.drawPath(rightEar, bodyFur)
            val leftInner = Path().apply {
                moveTo(86f, 38f); lineTo(88f, 25f); lineTo(97f, 43f); close()
            }
            val rightInner = Path().apply {
                moveTo(115f, 43f); lineTo(126f, 27f); lineTo(124f, 47f); close()
            }
            canvas.drawPath(leftInner, earPink)
            canvas.drawPath(rightInner, earPink)

            // Forehead M-mark and cheek tufts.
            val forehead = paint(Color.rgb(166, 111, 69), Paint.Style.STROKE, 2.5f)
            canvas.drawLine(99f, 35f, 105f, 42f, forehead)
            canvas.drawLine(105f, 42f, 111f, 35f, forehead)
            canvas.drawLine(83f, 66f, 75f, 72f, paint(Color.rgb(247, 218, 180), Paint.Style.STROKE, 3f))
            canvas.drawLine(125f, 66f, 133f, 72f, paint(Color.rgb(247, 218, 180), Paint.Style.STROKE, 3f))

            // Big, expressive eyes with green irises and tiny highlights.
            fun catEye(cx: Float, cy: Float) {
                canvas.drawOval(RectF(cx - 7f, cy - 9f, cx + 7f, cy + 9f), white)
                if (mood == Mood.SLEEP || blink > 0) {
                    canvas.drawArc(RectF(cx - 7f, cy - 2f, cx + 7f, cy + 5f), 5f, 170f, false, ink)
                } else {
                    canvas.drawOval(RectF(cx - 3.2f, cy - 6f, cx + 3.2f, cy + 6f), iris)
                    canvas.drawOval(RectF(cx - 1.5f, cy - 5f, cx + 1.5f, cy + 5f), paint(Color.rgb(35, 40, 30)))
                    canvas.drawCircle(cx - 1.5f, cy - 3.5f, 1.5f, white)
                }
            }
            catEye(94f, 57f)
            catEye(116f, 57f)

            // Short muzzle, tiny triangular nose and smile.
            canvas.drawOval(RectF(91f, 69f, 119f, 88f), furLight)
            canvas.drawCircle(105f, 75f, 3.5f, nose)
            canvas.drawLine(105f, 78f, 105f, 82f, ink)
            canvas.drawArc(RectF(97f, 78f, 106f, 87f), 5f, 105f, false, ink)
            canvas.drawArc(RectF(104f, 78f, 113f, 87f), 70f, 105f, false, ink)

            // Three fine whiskers on each cheek.
            val whisker = paint(Color.rgb(105, 78, 60), Paint.Style.STROKE, 1.25f)
            canvas.drawLine(91f, 75f, 73f, 70f, whisker)
            canvas.drawLine(91f, 80f, 71f, 81f, whisker)
            canvas.drawLine(93f, 84f, 76f, 91f, whisker)
            canvas.drawLine(119f, 75f, 137f, 70f, whisker)
            canvas.drawLine(119f, 80f, 139f, 81f, whisker)
            canvas.drawLine(117f, 84f, 134f, 91f, whisker)

            // Paw raised to the cheek for grooming or playful batting.
            if (mood == Mood.WASH || mood == Mood.PLAY) {
                val pawY = if (mood == Mood.PLAY) 65f + sin(phase * 2f).toFloat() * 5f else 70f
                canvas.drawLine(99f, 99f, 103f, pawY, paint(Color.rgb(224, 166, 105), Paint.Style.STROKE, 10f))
                canvas.drawCircle(103f, pawY, 6f, furLight)
            }

            // Four suspension lines sit in front of the body and meet a visible shoulder harness.
            if (mood == Mood.PARACHUTE && parachuteFrame > 10) {
                val sway = sin((parachuteFrame - 16) * 0.075f).toFloat() * 3f
                val ropes = paint(Color.rgb(248, 239, 218), Paint.Style.STROKE, 1.8f)
                canvas.drawLine(13f + sway, 9f, 69f, 83f, ropes)
                canvas.drawLine(137f + sway, 9f, 91f, 83f, ropes)
                canvas.drawLine(43f + sway, 14f, 74f, 86f, ropes)
                canvas.drawLine(107f + sway, 14f, 86f, 86f, ropes)
                val harness = paint(Color.rgb(80, 65, 53), Paint.Style.STROKE, 3f)
                canvas.drawArc(RectF(66f, 78f, 94f, 101f), 5f, 170f, false, harness)
                canvas.drawCircle(69f, 83f, 3f, paint(Color.rgb(244, 205, 157)))
                canvas.drawCircle(91f, 83f, 3f, paint(Color.rgb(244, 205, 157)))
            }

            // Food bowl during the feeding animation.
            if (mood == Mood.EAT && bowlTicks > 0) {
                canvas.drawOval(RectF(105f, 111f, 145f, 130f), paint(Color.rgb(190, 102, 75)))
                canvas.drawOval(RectF(108f, 109f, 142f, 120f), paint(Color.rgb(244, 205, 157)))
                canvas.drawOval(RectF(113f, 111f, 137f, 117f), paint(Color.rgb(126, 78, 48)))
                canvas.drawCircle(120f, 113f, 2.5f, paint(Color.rgb(218, 166, 83)))
                canvas.drawCircle(130f, 114f, 2.5f, paint(Color.rgb(218, 166, 83)))
            }

            if (heartTicks > 0) {
                val heart = Path().apply {
                    moveTo(115f, 17f); cubicTo(101f, 4f, 95f, 22f, 115f, 38f)
                    cubicTo(135f, 22f, 129f, 4f, 115f, 17f); close()
                }
                canvas.drawPath(heart, paint(Color.rgb(238, 111, 139)))
            }
            if (mood == Mood.SLEEP) {
                val z = paint(Color.rgb(145, 157, 181))
                z.textSize = 17f
                z.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
                canvas.drawText("z", 127f, 25f, z)
            }
            canvas.restore()
        }
    }
}
