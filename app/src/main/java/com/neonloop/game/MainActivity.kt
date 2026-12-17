package com.neonloop.game

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class MainActivity : Activity() {

    private lateinit var sound: SoundEngine
    private lateinit var gameView: LoopGameView
    private lateinit var levelText: TextView
    private lateinit var movesText: TextView
    private lateinit var winBanner: LinearLayout

    private var level = 1
    private var moves = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        window.statusBarColor = Color.parseColor("#070B1A")
        window.navigationBarColor = Color.parseColor("#070B1A")

        val prefs = getSharedPreferences("neon_loop_prefs", Context.MODE_PRIVATE)
        level = prefs.getInt("level", 1)

        sound = SoundEngine().apply {
            musicEnabled = prefs.getBoolean("music", true)
            sfxEnabled = prefs.getBoolean("sfx", true)
        }

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#070B1A"))
        }

        val mainCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(-1, -1)
        }

        // === الشريط العلوي ===
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(20), dp(18), dp(8))
        }

        val infoCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        levelText = TextView(this).apply {
            text = "المرحلة $level"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }
        movesText = TextView(this).apply {
            text = "النقرات: 0"
            textSize = 13f
            setTextColor(Color.parseColor("#94A3B8"))
        }
        infoCol.addView(levelText)
        infoCol.addView(movesText)

        val musicBtn = makeIconBtn(if (sound.musicEnabled) "♫" else "♪") {
            sound.musicEnabled = !sound.musicEnabled
            prefs.edit().putBoolean("music", sound.musicEnabled).apply()
            it.text = if (sound.musicEnabled) "♫" else "✕"
            it.alpha = if (sound.musicEnabled) 1f else 0.45f
        }.apply {
            if (!sound.musicEnabled) {
                text = "✕"
                alpha = 0.45f
            }
        }

        val sfxBtn = makeIconBtn(if (sound.sfxEnabled) "🔊" else "🔇") {
            sound.sfxEnabled = !sound.sfxEnabled
            prefs.edit().putBoolean("sfx", sound.sfxEnabled).apply()
            it.text = if (sound.sfxEnabled) "🔊" else "🔇"
        }

        val restartBtn = makeIconBtn("↻") {
            moves = 0
            movesText.text = "النقرات: 0"
            winBanner.visibility = View.GONE
            gameView.startLevel(level)
            sound.playTap()
        }

        header.addView(infoCol)
        header.addView(musicBtn)
        header.addView(sfxBtn)
        header.addView(restartBtn)
        mainCol.addView(header)

        // === ساحة اللعب ===
        gameView = LoopGameView(this,
            onMove = { connectedIncreased ->
                moves++
                movesText.text = "النقرات: $moves"
                if (connectedIncreased) sound.playConnect() else sound.playTap()
            },
            onWin = {
                sound.playWin()
                winBanner.visibility = View.VISIBLE
                winBanner.alpha = 0f
                winBanner.animate().alpha(1f).setDuration(260).start()
            }
        ).apply {
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        }
        mainCol.addView(gameView)

        val hint = TextView(this).apply {
            text = "اضغط على أي قطعة لتدويرها حتى تتصل كل الخطوط وتضيء"
            textSize = 12.5f
            setTextColor(Color.parseColor("#64748B"))
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(6), dp(16), dp(22))
        }
        mainCol.addView(hint)
        root.addView(mainCol)

        // === بطاقة الفوز والانتقال للمرحلة التالية ===
        winBanner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E60F172A"))
                cornerRadius = dp(28).toFloat()
                setStroke(dp(2), Color.parseColor("#34D399"))
            }
            setPadding(dp(28), dp(24), dp(28), dp(24))
            layoutParams = FrameLayout.LayoutParams(dp(290), -2, Gravity.CENTER)
        }

        val winTitle = TextView(this).apply {
            text = "اكتملت الحلقة! ✨"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#34D399"))
            gravity = Gravity.CENTER
        }
        val winSub = TextView(this).apply {
            text = "عمل رائع — جاهز للتحدي التالي؟"
            textSize = 13f
            setTextColor(Color.parseColor("#CBD5E1"))
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(18))
        }
        val nextBtn = Button(this).apply {
            text = "المرحلة التالية"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            setTextColor(Color.parseColor("#052E16"))
            background = RippleDrawable(
                ColorStateList.valueOf(Color.parseColor("#55FFFFFF")),
                GradientDrawable().apply {
                    setColor(Color.parseColor("#34D399"))
                    cornerRadius = dp(18).toFloat()
                },
                null
            )
            layoutParams = LinearLayout.LayoutParams(-1, dp(52))
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                level++
                moves = 0
                prefs.edit().putInt("level", level).apply()
                levelText.text = "المرحلة $level"
                movesText.text = "النقرات: 0"
                winBanner.visibility = View.GONE
                gameView.startLevel(level)
                sound.playTap()
            }
        }
        winBanner.addView(winTitle)
        winBanner.addView(winSub)
        winBanner.addView(nextBtn)
        root.addView(winBanner)

        setContentView(root)
        gameView.startLevel(level)
    }

    override fun onResume() {
        super.onResume()
        sound.resume()
    }

    override fun onPause() {
        sound.pause()
        super.onPause()
    }

    override fun onDestroy() {
        sound.release()
        super.onDestroy()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun makeIconBtn(label: String, onClick: (Button) -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 16f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = RippleDrawable(
                ColorStateList.valueOf(Color.parseColor("#44FFFFFF")),
                GradientDrawable().apply {
                    setColor(Color.parseColor("#16203A"))
                    cornerRadius = dp(14).toFloat()
                    setStroke(dp(1), Color.parseColor("#2A3A5E"))
                },
                null
            )
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply {
                marginStart = dp(8)
            }
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onClick(this)
            }
        }
    }
}

class LoopGameView(
    context: Context,
    private val onMove: (Boolean) -> Unit,
    private val onWin: () -> Unit
) : View(context) {

    // بتات الاتجاهات: TOP=1, RIGHT=2, BOTTOM=4, LEFT=8
    private data class Tile(
        val baseMask: Int,
        var rot: Int,
        var displayAngle: Float,
        var targetAngle: Float
    )

    private data class Particle(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var life: Float,
        var radius: Float,
        var color: Int
    )

    private data class AmbientDot(
        var x: Float,
        var y: Float,
        var vy: Float,
        var radius: Float,
        var alpha: Int
    )

    private var cols = 4
    private var rows = 4
    private var grid: Array<Array<Tile>> = emptyArray()
    private var solved = false
    private var prevConnectedPairs = 0

    private var cellSize = 0f
    private var startX = 0f
    private var startY = 0f

    private val particles = mutableListOf<Particle>()
    private val ambientDots = mutableListOf<AmbientDot>()
    private val tmpPath = Path()

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tileCardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#10182E")
    }
    private val tileBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.parseColor("#1E2C4D")
    }
    private val lineGlowOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val lineGlowMid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val lineCore = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val nodePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var lastFrameNanos = 0L

    init {
        isClickable = true
        for (i in 0 until 24) {
            ambientDots.add(
                AmbientDot(
                    x = Random.nextFloat(),
                    y = Random.nextFloat(),
                    vy = 0.008f + Random.nextFloat() * 0.014f,
                    radius = 2f + Random.nextFloat() * 4.5f,
                    alpha = 20 + Random.nextInt(45)
                )
            )
        }
    }

    fun startLevel(level: Int) {
        val size = when {
            level <= 2 -> 3
            level <= 6 -> 4
            level <= 12 -> 5
            else -> 6
        }
        cols = size
        rows = size
        solved = false
        particles.clear()

        val rng = Random(level * 7919L + System.currentTimeMillis() % 97)
        val base = Array(rows) { IntArray(cols) }

        var edgeCount = 0
        var attempts = 0
        while (edgeCount < (cols * rows) / 2 && attempts < 10) {
            edgeCount = 0
            for (r in 0 until rows) for (c in 0 until cols) base[r][c] = 0
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    if (c + 1 < cols && rng.nextFloat() < 0.54f) {
                        base[r][c] = base[r][c] or 2
                        base[r][c + 1] = base[r][c + 1] or 8
                        edgeCount++
                    }
                    if (r + 1 < rows && rng.nextFloat() < 0.54f) {
                        base[r][c] = base[r][c] or 4
                        base[r + 1][c] = base[r + 1][c] or 1
                        edgeCount++
                    }
                }
            }
            attempts++
        }

        grid = Array(rows) { r ->
            Array(cols) { c ->
                val b = base[r][c]
                val initialRot = if (b == 0 || b == 15) 0 else rng.nextInt(4)
                Tile(b, initialRot, initialRot * 90f, initialRot * 90f)
            }
        }

        // تأكد أن المرحلة لا تبدأ محلولة مسبقاً
        if (checkSolved()) {
            for (r in 0 until rows) {
                var rotated = false
                for (c in 0 until cols) {
                    val t = grid[r][c]
                    if (t.baseMask != 0 && t.baseMask != 15) {
                        t.rot = (t.rot + 1) % 4
                        t.displayAngle = t.rot * 90f
                        t.targetAngle = t.rot * 90f
                        rotated = true
                        break
                    }
                }
                if (rotated) break
            }
        }

        prevConnectedPairs = countConnectedPairs()
        updateLayout()
        invalidate()
    }

    private fun updateLayout() {
        if (width <= 0 || height <= 0) return
        val pad = min(width, height) * 0.06f
        val availW = width - pad * 2f
        val availH = height - pad * 2f
        cellSize = min(availW / cols, availH / rows)
        startX = (width - cellSize * cols) / 2f
        startY = (height - cellSize * rows) / 2f
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        bgPaint.shader = RadialGradient(
            w / 2f, h * 0.45f, min(w, h) * 0.72f,
            Color.parseColor("#132046"),
            Color.parseColor("#070B1A"),
            Shader.TileMode.CLAMP
        )
        updateLayout()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN && !solved && cellSize > 0f) {
            val c = floor((event.x - startX) / cellSize).toInt()
            val r = floor((event.y - startY) / cellSize).toInt()
            if (r in 0 until rows && c in 0 until cols) {
                val tile = grid[r][c]
                if (tile.baseMask != 0) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    tile.rot = (tile.rot + 1) % 4
                    tile.targetAngle += 90f

                    val nowPairs = countConnectedPairs()
                    val improved = nowPairs > prevConnectedPairs
                    prevConnectedPairs = nowPairs

                    spawnTapSparks(startX + (c + 0.5f) * cellSize, startY + (r + 0.5f) * cellSize, improved)
                    onMove(improved)

                    if (checkSolved()) {
                        solved = true
                        spawnWinBurst()
                        onWin()
                    }
                    postInvalidateOnAnimation()
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }

    private fun rotatedMask(base: Int, rot: Int): Int {
        val r = ((rot % 4) + 4) % 4
        var out = 0
        if ((base and 1) != 0) out = out or (1 shl ((0 + r) % 4))
        if ((base and 2) != 0) out = out or (1 shl ((1 + r) % 4))
        if ((base and 4) != 0) out = out or (1 shl ((2 + r) % 4))
        if ((base and 8) != 0) out = out or (1 shl ((3 + r) % 4))
        return out
    }

    private fun countConnectedPairs(): Int {
        var count = 0
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val m = rotatedMask(grid[r][c].baseMask, grid[r][c].rot)
                if ((m and 2) != 0 && c + 1 < cols && (rotatedMask(grid[r][c + 1].baseMask, grid[r][c + 1].rot) and 8) != 0) {
                    count++
                }
                if ((m and 4) != 0 && r + 1 < rows && (rotatedMask(grid[r + 1][c].baseMask, grid[r + 1][c].rot) and 1) != 0) {
                    count++
                }
            }
        }
        return count
    }

    private fun isTileFullyConnected(r: Int, c: Int): Boolean {
        val m = rotatedMask(grid[r][c].baseMask, grid[r][c].rot)
        if (m == 0) return false
        if ((m and 1) != 0 && (r - 1 < 0 || (rotatedMask(grid[r - 1][c].baseMask, grid[r - 1][c].rot) and 4) == 0)) return false
        if ((m and 2) != 0 && (c + 1 >= cols || (rotatedMask(grid[r][c + 1].baseMask, grid[r][c + 1].rot) and 8) == 0)) return false
        if ((m and 4) != 0 && (r + 1 >= rows || (rotatedMask(grid[r + 1][c].baseMask, grid[r + 1][c].rot) and 1) == 0)) return false
        if ((m and 8) != 0 && (c - 1 < 0 || (rotatedMask(grid[r][c - 1].baseMask, grid[r][c - 1].rot) and 2) == 0)) return false
        return true
    }

    private fun checkSolved(): Boolean {
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val m = rotatedMask(grid[r][c].baseMask, grid[r][c].rot)
                if (m != 0 && !isTileFullyConnected(r, c)) return false
            }
        }
        return true
    }

    private fun spawnTapSparks(cx: Float, cy: Float, bright: Boolean) {
        val color = if (bright) Color.parseColor("#34D399") else Color.parseColor("#818CF8")
        val count = if (bright) 10 else 5
        for (i in 0 until count) {
            val ang = Random.nextDouble(0.0, 2.0 * PI)
            val spd = 80f + Random.nextFloat() * 140f
            particles.add(
                Particle(cx, cy, (cos(ang) * spd).toFloat(), (sin(ang) * spd).toFloat(), 0.45f, 4f + Random.nextFloat() * 3f, color)
            )
        }
    }

    private fun spawnWinBurst() {
        val colors = intArrayOf(
            Color.parseColor("#34D399"),
            Color.parseColor("#22D3EE"),
            Color.parseColor("#A5B4FC"),
            Color.WHITE
        )
        val cx = width / 2f
        val cy = height / 2f
        for (i in 0 until 48) {
            val ang = Random.nextDouble(0.0, 2.0 * PI)
            val spd = 140f + Random.nextFloat() * 380f
            particles.add(
                Particle(
                    cx, cy,
                    (cos(ang) * spd).toFloat(),
                    (sin(ang) * spd).toFloat(),
                    1.1f + Random.nextFloat() * 0.5f,
                    5f + Random.nextFloat() * 5f,
                    colors[i % colors.size]
                )
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = System.nanoTime()
        val dt = if (lastFrameNanos == 0L) 0.016f else ((now - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNanos = now

        // 1. خلفية بتدرج إشعاعي نيون ناعم
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // 2. جزيئات خلفية تطفو بهدوء
        for (d in ambientDots) {
            d.y -= d.vy * dt
            if (d.y < -0.05f) {
                d.y = 1.05f
                d.x = Random.nextFloat()
            }
            particlePaint.color = Color.argb(d.alpha, 129, 140, 248)
            canvas.drawCircle(d.x * width, d.y * height, d.radius, particlePaint)
        }

        val half = cellSize / 2f
        val coreW = (cellSize * 0.095f).coerceAtLeast(6f)
        lineGlowOuter.strokeWidth = coreW * 3.1f
        lineGlowMid.strokeWidth = coreW * 1.9f
        lineCore.strokeWidth = coreW

        val cardInset = cellSize * 0.07f
        val cardRadius = cellSize * 0.2f

        // 3. رسم البطاقات والخطوط المضيئة
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val tile = grid[r][c]
                val left = startX + c * cellSize
                val top = startY + r * cellSize
                val cx = left + half
                val cy = top + half

                // حركة دوران ناعمة (Spring easing)
                val diff = tile.targetAngle - tile.displayAngle
                if (kotlin.math.abs(diff) > 0.4f) {
                    tile.displayAngle += diff * min(1f, dt * 16f)
                } else {
                    tile.displayAngle = tile.targetAngle
                }

                // خلفية كل خلية
                canvas.drawRoundRect(
                    left + cardInset, top + cardInset,
                    left + cellSize - cardInset, top + cellSize - cardInset,
                    cardRadius, cardRadius, tileCardPaint
                )
                val connected = isTileFullyConnected(r, c)
                tileBorderPaint.color = when {
                    solved -> Color.parseColor("#34D399")
                    connected -> Color.parseColor("#2A4D5E")
                    else -> Color.parseColor("#1E2C4D")
                }
                canvas.drawRoundRect(
                    left + cardInset, top + cardInset,
                    left + cellSize - cardInset, top + cellSize - cardInset,
                    cardRadius, cardRadius, tileBorderPaint
                )

                if (tile.baseMask == 0) continue

                val mainColor = when {
                    solved -> Color.parseColor("#34D399")
                    connected -> Color.parseColor("#22D3EE")
                    else -> Color.parseColor("#818CF8")
                }
                val glowAlphaOuter = if (solved || connected) 55 else 35
                val glowAlphaMid = if (solved || connected) 115 else 75

                lineGlowOuter.color = Color.argb(glowAlphaOuter, Color.red(mainColor), Color.green(mainColor), Color.blue(mainColor))
                lineGlowMid.color = Color.argb(glowAlphaMid, Color.red(mainColor), Color.green(mainColor), Color.blue(mainColor))
                lineCore.color = if (solved) Color.parseColor("#D1FAE5") else if (connected) Color.parseColor("#CFFAFE") else Color.parseColor("#E0E7FF")

                canvas.save()
                canvas.rotate(tile.displayAngle, cx, cy)
                drawTileLines(canvas, tile.baseMask, cx, cy, half, mainColor)
                canvas.restore()
            }
        }

        // 4. تحديث ورسم الشرارات وجزيئات الفوز
        val iter = particles.iterator()
        while (iter.hasNext()) {
            val p = iter.next()
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.vx *= 0.94f
            p.vy *= 0.94f
            p.life -= dt
            if (p.life <= 0f) {
                iter.remove()
            } else {
                val a = (p.life.coerceIn(0f, 1f) * 255).toInt()
                particlePaint.color = Color.argb(a, Color.red(p.color), Color.green(p.color), Color.blue(p.color))
                canvas.drawCircle(p.x, p.y, p.radius * p.life.coerceIn(0.3f, 1f), particlePaint)
            }
        }

        postInvalidateOnAnimation()
    }

    private fun drawTileLines(canvas: Canvas, mask: Int, cx: Float, cy: Float, half: Float, mainColor: Int) {
        val reach = half - cellSize * 0.05f
        val ends = mutableListOf<Pair<Float, Float>>()
        if ((mask and 1) != 0) ends.add(cx to (cy - reach))
        if ((mask and 2) != 0) ends.add((cx + reach) to cy)
        if ((mask and 4) != 0) ends.add(cx to (cy + reach))
        if ((mask and 8) != 0) ends.add((cx - reach) to cy)

        tmpPath.reset()
        if (ends.size == 2) {
            tmpPath.moveTo(ends[0].first, ends[0].second)
            tmpPath.quadTo(cx, cy, ends[1].first, ends[1].second)
        } else {
            for (pt in ends) {
                tmpPath.moveTo(cx, cy)
                tmpPath.lineTo(pt.first, pt.second)
            }
        }

        canvas.drawPath(tmpPath, lineGlowOuter)
        canvas.drawPath(tmpPath, lineGlowMid)
        canvas.drawPath(tmpPath, lineCore)

        // نقطة نهاية مضيئة للخطوط المفردة أو عقدة وسطى للتقاطعات
        if (ends.size == 1 || ends.size >= 3) {
            nodePaint.color = mainColor
            canvas.drawCircle(cx, cy, lineCore.strokeWidth * 1.15f, nodePaint)
            nodePaint.color = Color.WHITE
            canvas.drawCircle(cx, cy, lineCore.strokeWidth * 0.55f, nodePaint)
        }
    }
}
