```kotlin
package com.neonloop.game

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

data class LoopTheme(
    val name: String,
    val bgTop: Int,
    val bgBottom: Int,
    val idleLine: Int,
    val connectedLine: Int,
    val solvedLine: Int,
    val idleCore: Int,
    val ambientColor: Int,
    val accentHex: String,
    val isLight: Boolean = false,
    val snowFall: Boolean = false,
    val hasAurora: Boolean = false
)

object Themes {
    val ALL = listOf(
        LoopTheme(
            name = "فضاء",
            bgTop = Color.parseColor("#1D2E6B"),
            bgBottom = Color.parseColor("#040714"),
            idleLine = Color.parseColor("#818CF8"),
            connectedLine = Color.parseColor("#22D3EE"),
            solvedLine = Color.parseColor("#34D399"),
            idleCore = Color.parseColor("#E0E7FF"),
            ambientColor = Color.parseColor("#E2E8F0"),
            accentHex = "#22D3EE"
        ),
        LoopTheme(
            name = "شفق",
            bgTop = Color.parseColor("#0F6660"),
            bgBottom = Color.parseColor("#031917"),
            idleLine = Color.parseColor("#38BDF8"),
            connectedLine = Color.parseColor("#4ADE80"),
            solvedLine = Color.parseColor("#A3E635"),
            idleCore = Color.parseColor("#DCFCE7"),
            ambientColor = Color.parseColor("#86EFAC"),
            accentHex = "#4ADE80",
            hasAurora = true
        ),
        LoopTheme(
            name = "غروب",
            bgTop = Color.parseColor("#7A284E"),
            bgBottom = Color.parseColor("#1F0A19"),
            idleLine = Color.parseColor("#F472B6"),
            connectedLine = Color.parseColor("#FB923C"),
            solvedLine = Color.parseColor("#FACC15"),
            idleCore = Color.parseColor("#FEF3C7"),
            ambientColor = Color.parseColor("#FDBA74"),
            accentHex = "#FB923C"
        ),
        LoopTheme(
            name = "جليد",
            bgTop = Color.parseColor("#1E5288"),
            bgBottom = Color.parseColor("#0B2038"),
            idleLine = Color.parseColor("#93C5FD"),
            connectedLine = Color.parseColor("#67E8F9"),
            solvedLine = Color.parseColor("#FFFFFF"),
            idleCore = Color.parseColor("#F0F9FF"),
            ambientColor = Color.parseColor("#FFFFFF"),
            accentHex = "#67E8F9",
            snowFall = true
        ),
        LoopTheme(
            name = "نهاري",
            bgTop = Color.parseColor("#F8FAFC"),
            bgBottom = Color.parseColor("#CBD5E1"),
            idleLine = Color.parseColor("#4F46E5"),
            connectedLine = Color.parseColor("#0891B2"),
            solvedLine = Color.parseColor("#059669"),
            idleCore = Color.parseColor("#312E81"),
            ambientColor = Color.parseColor("#64748B"),
            accentHex = "#4F46E5",
            isLight = true
        )
    )
}

class MainActivity : Activity() {

    private lateinit var sound: SoundEngine
    private lateinit var gameView: LoopGameView
    private lateinit var levelText: TextView
    private lateinit var movesText: TextView
    private lateinit var hintText: TextView
    private lateinit var restartBtn: Button
    private lateinit var settingsBtn: Button
    private lateinit var rootFrame: FrameLayout
    private lateinit var winBanner: LinearLayout
    private lateinit var settingsOverlay: FrameLayout

    private var level = 1
    private var moves = 0
    private var themeIndex = 0
    private var musicTrack = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL

        val prefs = getSharedPreferences("neon_loop_prefs", Context.MODE_PRIVATE)
        level = prefs.getInt("level", 1)
        themeIndex = prefs.getInt("theme", 0).coerceIn(0, Themes.ALL.lastIndex)
        musicTrack = prefs.getInt("music_track", 0).coerceIn(0, 5)

        sound = SoundEngine().apply {
            musicEnabled = prefs.getBoolean("music", true)
            sfxEnabled = prefs.getBoolean("sfx", true)
            musicTrack = this@MainActivity.musicTrack
        }

        val currentTheme = Themes.ALL[themeIndex]
        rootFrame = FrameLayout(this).apply {
            setBackgroundColor(currentTheme.bgBottom)
        }

        val mainCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(-1, -1)
        }

        // === الشريط العلوي ===
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(22), dp(18), dp(6))
        }

        val infoCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        levelText = TextView(this).apply {
            text = "المرحلة $level"
            textSize = 23f
            typeface = Typeface.DEFAULT_BOLD
        }
        movesText = TextView(this).apply {
            text = "النقرات: 0"
            textSize = 13f
        }
        infoCol.addView(levelText)
        infoCol.addView(movesText)

        restartBtn = makeTopBtn("↻") {
            moves = 0
            movesText.text = "النقرات: 0"
            winBanner.visibility = View.GONE
            gameView.restartCurrentLevel()
            sound.playTap()
        }

        settingsBtn = makeTopBtn("⚙") {
            settingsOverlay.visibility = View.VISIBLE
            settingsOverlay.alpha = 0f
            settingsOverlay.animate().alpha(1f).setDuration(180).start()
            sound.playTap()
        }

        header.addView(infoCol)
        header.addView(restartBtn)
        header.addView(settingsBtn)
        mainCol.addView(header)

        // === ساحة اللعب ===
        gameView = LoopGameView(this,
            initialTheme = currentTheme,
            onMove = { improved ->
                moves++
                movesText.text = "النقرات: $moves"
                if (improved) sound.playConnect() else sound.playTap()
            },
            onWin = {
                sound.playWin()
                winBanner.visibility = View.VISIBLE
                winBanner.alpha = 0f
                winBanner.scaleX = 0.88f
                winBanner.scaleY = 0.88f
                winBanner.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(280).start()
            }
        ).apply {
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        }
        mainCol.addView(gameView)

        hintText = TextView(this).apply {
            text = "المس القطع لتدويرها وتكوين حلقات مضيئة مكتملة"
            textSize = 12.5f
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(4), dp(16), dp(22))
        }
        mainCol.addView(hintText)
        rootFrame.addView(mainCol)

        // === بطاقة الفوز ===
        winBanner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EB0F172A"))
                cornerRadius = dp(28).toFloat()
                setStroke(dp(2), Color.parseColor("#34D399"))
            }
            setPadding(dp(28), dp(26), dp(28), dp(24))
            layoutParams = FrameLayout.LayoutParams(dp(290), -2, Gravity.CENTER)
        }
        winBanner.addView(TextView(this).apply {
            text = "اكتملت الحلقة! ✨"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#34D399"))
            gravity = Gravity.CENTER
        })
        winBanner.addView(TextView(this).apply {
            text = "عمل رائع — لننتقل للمرحلة التالية"
            textSize = 13f
            setTextColor(Color.parseColor("#CBD5E1"))
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(18))
        })
        winBanner.addView(Button(this).apply {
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
        })
        rootFrame.addView(winBanner)

        // === نافذة الإعدادات ===
        settingsOverlay = buildSettingsOverlay(prefs)
        rootFrame.addView(settingsOverlay)

        applyThemeToChrome(currentTheme)
        setContentView(rootFrame)
        gameView.startLevel(level)
    }

    private fun applyThemeToChrome(theme: LoopTheme) {
        rootFrame.setBackgroundColor(theme.bgBottom)
        window.statusBarColor = theme.bgTop
        window.navigationBarColor = theme.bgBottom

        val mainTextColor = if (theme.isLight) Color.parseColor("#0F172A") else Color.WHITE
        val subTextColor = if (theme.isLight) Color.parseColor("#475569") else Color.parseColor("#94A3B8")
        levelText.setTextColor(mainTextColor)
        movesText.setTextColor(subTextColor)
        hintText.setTextColor(subTextColor)

        val btnFill = if (theme.isLight) "#E2E8F0" else "#1E293B"
        val btnStroke = if (theme.isLight) "#94A3B8" else "#334155"
        listOf(restartBtn, settingsBtn).forEach { b ->
            b.setTextColor(mainTextColor)
            b.background = RippleDrawable(
                ColorStateList.valueOf(Color.parseColor("#44FFFFFF")),
                GradientDrawable().apply {
                    setColor(Color.parseColor(btnFill))
                    cornerRadius = dp(14).toFloat()
                    setStroke(dp(1), Color.parseColor(btnStroke))
                },
                null
            )
        }
    }

    private fun buildSettingsOverlay(prefs: android.content.SharedPreferences): FrameLayout {
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#C2000000"))
            visibility = View.GONE
            isClickable = true
            setOnClickListener { visibility = View.GONE }
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F50F172A"))
                cornerRadius = dp(26).toFloat()
                setStroke(dp(1), Color.parseColor("#334155"))
            }
            setPadding(dp(20), dp(20), dp(20), dp(18))
            layoutParams = FrameLayout.LayoutParams(dp(332), -2, Gravity.CENTER)
        }

        card.addView(TextView(this).apply {
            text = "الإعدادات"
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(12))
        })

        // 1. اختيار الموسيقى (6 أنواع في شبكة 2×3)
        card.addView(sectionLabel("الموسيقى الفضائية"))
        val musicNames = listOf(
            "الفضاء العميق", "ضوء القمر",
            "أفق الفجر", "السديم البنفسجي",
            "مطر النجوم", "صمت المدار"
        )
        val musicBtns = mutableListOf<Button>()
        val musicGrid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
        }
        var idx = 0
        while (idx < musicNames.size) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) }
            }
            for (c in 0 until 2) {
                val trackIdx = idx
                val btn = Button(this).apply {
                    text = musicNames[trackIdx]
                    textSize = 12.5f
                    isAllCaps = false
                    typeface = Typeface.DEFAULT_BOLD
                    layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                        setMargins(dp(3), 0, dp(3), 0)
                    }
                    styleChoiceBtn(this, sound.musicEnabled && musicTrack == trackIdx)
                    setOnClickListener {
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        musicTrack = trackIdx
                        sound.musicEnabled = true
                        sound.musicTrack = trackIdx
                        prefs.edit().putBoolean("music", true).putInt("music_track", trackIdx).apply()
                        musicBtns.forEachIndexed { i, b -> styleChoiceBtn(b, i == trackIdx) }
                        sound.playTap()
                    }
                }
                musicBtns.add(btn)
                row.addView(btn)
                idx++
            }
            musicGrid.addView(row)
        }
        card.addView(musicGrid)

        // تشغيل / كتم الموسيقى والمؤثرات
        val toggleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) }
        }
        val musicMuteBtn = makeToggleBtn(if (sound.musicEnabled) "الموسيقى: شغّالة" else "الموسيقى: صامت") { b ->
            sound.musicEnabled = !sound.musicEnabled
            prefs.edit().putBoolean("music", sound.musicEnabled).apply()
            b.text = if (sound.musicEnabled) "الموسيقى: شغّالة" else "الموسيقى: صامت"
            musicBtns.forEachIndexed { i, mb -> styleChoiceBtn(mb, sound.musicEnabled && i == musicTrack) }
        }
        val sfxMuteBtn = makeToggleBtn(if (sound.sfxEnabled) "المؤثرات: شغّالة" else "المؤثرات: صامت") { b ->
            sound.sfxEnabled = !sound.sfxEnabled
            prefs.edit().putBoolean("sfx", sound.sfxEnabled).apply()
            b.text = if (sound.sfxEnabled) "المؤثرات: شغّالة" else "المؤثرات: صامت"
        }
        toggleRow.addView(musicMuteBtn)
        toggleRow.addView(sfxMuteBtn)
        card.addView(toggleRow)

        // 2. اختيار الثيم (5 ثيمات مختلفة جذرياً)
        card.addView(sectionLabel("ثيم الخلفية"))
        val themeBtns = mutableListOf<Button>()
        val themeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16) }
        }
        Themes.ALL.forEachIndexed { tIdx, theme ->
            val btn = Button(this).apply {
                text = theme.name
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                isAllCaps = false
                setTextColor(if (theme.isLight) Color.parseColor("#0F172A") else Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                    setMargins(dp(2), 0, dp(2), 0)
                }
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    themeIndex = tIdx
                    prefs.edit().putInt("theme", tIdx).apply()
                    applyThemeToChrome(Themes.ALL[tIdx])
                    gameView.setTheme(Themes.ALL[tIdx])
                    themeBtns.forEachIndexed { i, b -> styleThemeBtn(b, Themes.ALL[i], i == tIdx) }
                    sound.playTap()
                }
            }
            styleThemeBtn(btn, theme, tIdx == themeIndex)
            themeBtns.add(btn)
            themeRow.addView(btn)
        }
        card.addView(themeRow)

        card.addView(Button(this).apply {
            text = "تم"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#4F46E5"))
                cornerRadius = dp(14).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(-1, dp(44))
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                overlay.visibility = View.GONE
            }
        })

        overlay.addView(card)
        return overlay
    }

    private fun sectionLabel(label: String): TextView = TextView(this).apply {
        text = label
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.parseColor("#94A3B8"))
        setPadding(0, 0, 0, dp(6))
    }

    private fun styleChoiceBtn(btn: Button, selected: Boolean) {
        btn.setTextColor(if (selected) Color.parseColor("#0F172A") else Color.WHITE)
        btn.background = GradientDrawable().apply {
            setColor(Color.parseColor(if (selected) "#22D3EE" else "#1E293B"))
            cornerRadius = dp(12).toFloat()
            setStroke(dp(1), Color.parseColor(if (selected) "#67E8F9" else "#334155"))
        }
    }

    private fun styleThemeBtn(btn: Button, theme: LoopTheme, selected: Boolean) {
        btn.background = GradientDrawable().apply {
            setColor(theme.bgTop)
            cornerRadius = dp(12).toFloat()
            setStroke(dp(if (selected) 3 else 1), Color.parseColor(if (selected) theme.accentHex else "#475569"))
        }
    }

    private fun makeToggleBtn(label: String, onClick: (Button) -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 11.5f
            isAllCaps = false
            setTextColor(Color.parseColor("#CBD5E1"))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#182238"))
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor("#334155"))
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply {
                setMargins(dp(3), 0, dp(3), 0)
            }
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onClick(this)
            }
        }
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

    private fun makeTopBtn(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 19f
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(46)).apply {
                marginStart = dp(8)
            }
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onClick()
            }
        }
    }
}

class LoopGameView(
    context: Context,
    initialTheme: LoopTheme,
    private val onMove: (Boolean) -> Unit,
    private val onWin: () -> Unit
) : View(context) {

    private data class Tile(
        val baseMask: Int,
        val initialRot: Int,
        var rot: Int,
        var displayAngle: Float,
        var targetAngle: Float,
        var scalePop: Float = 1f
    )

    private data class RippleRing(
        var x: Float,
        var y: Float,
        var radius: Float,
        var maxRadius: Float,
        var life: Float,
        var maxLife: Float,
        var color: Int
    )

    private data class Particle(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var life: Float,
        var maxLife: Float,
        var radius: Float,
        var color: Int
    )

    private data class AmbientDot(
        var x: Float,
        var y: Float,
        var speed: Float,
        var radius: Float,
        var baseAlpha: Int,
        var phase: Float
    )

    private var theme: LoopTheme = initialTheme
    private var cols = 3
    private var rows = 3
    private var grid: Array<Array<Tile>> = emptyArray()
    private var solved = false
    private var prevConnectedPairs = 0

    private var cellSize = 0f
    private var startX = 0f
    private var startY = 0f

    private val ripples = mutableListOf<RippleRing>()
    private val particles = mutableListOf<Particle>()
    private val ambientDots = mutableListOf<AmbientDot>()
    private val tmpPath = Path()

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val auroraPaint = Paint(Paint.ANTI_ALIAS_FLAG)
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
    private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val nodePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var lastFrameNanos = 0L
    private var elapsedSec = 0f

    init {
        isClickable = true
        for (i in 0 until 48) {
            ambientDots.add(
                AmbientDot(
                    x = Random.nextFloat(),
                    y = Random.nextFloat(),
                    speed = 0.008f + Random.nextFloat() * 0.020f,
                    radius = 2f + Random.nextFloat() * 4.5f,
                    baseAlpha = 45 + Random.nextInt(120),
                    phase = Random.nextFloat() * 6.28f
                )
            )
        }
    }

    fun setTheme(newTheme: LoopTheme) {
        theme = newTheme
        rebuildBgShader()
        invalidate()
    }

    fun startLevel(level: Int) {
        val size = when {
            level <= 10 -> 3
            level <= 20 -> 4
            level <= 30 -> 5
            level <= 40 -> 6
            else -> 7
        }
        cols = size
        rows = size
        solved = false
        ripples.clear()
        particles.clear()

        val rng = Random(level * 7919L + 1337L)
        val base = Array(rows) { IntArray(cols) }

        var edgeCount = 0
        var attempts = 0
        val targetMin = maxOf(3, (cols * rows) / 2)
        while (edgeCount < targetMin && attempts < 12) {
            edgeCount = 0
            for (r in 0 until rows) for (c in 0 until cols) base[r][c] = 0
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    if (c + 1 < cols && rng.nextFloat() < 0.56f) {
                        base[r][c] = base[r][c] or 2
                        base[r][c + 1] = base[r][c + 1] or 8
                        edgeCount++
                    }
                    if (r + 1 < rows && rng.nextFloat() < 0.56f) {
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
                val initRot = if (b == 0 || b == 15) 0 else rng.nextInt(4)
                Tile(b, initRot, initRot, initRot * 90f, initRot * 90f, 1f)
            }
        }

        if (checkSolved()) {
            for (r in 0 until rows) {
                var rotated = false
                for (c in 0 until cols) {
                    val t = grid[r][c]
                    if (t.baseMask != 0 && t.baseMask != 15) {
                        val fixedRot = (t.rot + 1) % 4
                        grid[r][c] = t.copy(
                            initialRot = fixedRot,
                            rot = fixedRot,
                            displayAngle = fixedRot * 90f,
                            targetAngle = fixedRot * 90f
                        )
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

    fun restartCurrentLevel() {
        solved = false
        ripples.clear()
        particles.clear()
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val t = grid[r][c]
                t.rot = t.initialRot
                t.targetAngle = t.initialRot * 90f
                t.scalePop = 1f
            }
        }
        prevConnectedPairs = countConnectedPairs()
        postInvalidateOnAnimation()
    }

    private fun updateLayout() {
        if (width <= 0 || height <= 0) return
        val pad = min(width, height) * 0.08f
        val availW = width - pad * 2f
        val availH = height - pad * 2f
        cellSize = min(availW / cols, availH / rows)
        startX = (width - cellSize * cols) / 2f
        startY = (height - cellSize * rows) / 2f
    }

    private fun rebuildBgShader() {
        if (width <= 0 || height <= 0) return
        bgPaint.shader = LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            theme.bgTop, theme.bgBottom, Shader.TileMode.CLAMP
        )
        auroraPaint.shader = RadialGradient(
            width * 0.5f, height * 0.30f, min(width, height) * 0.72f,
            Color.argb(if (theme.hasAurora) 95 else 55, Color.red(theme.connectedLine), Color.green(theme.connectedLine), Color.blue(theme.connectedLine)),
            Color.TRANSPARENT, Shader.TileMode.CLAMP
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildBgShader()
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
                    tile.scalePop = 1.15f

                    val nowPairs = countConnectedPairs()
                    val improved = nowPairs > prevConnectedPairs
                    prevConnectedPairs = nowPairs

                    val cx = startX + (c + 0.5f) * cellSize
                    val cy = startY + (r + 0.5f) * cellSize
                    val fxColor = if (improved) theme.connectedLine else theme.idleLine

                    ripples.add(RippleRing(cx, cy, cellSize * 0.12f, cellSize * 0.78f, 0.44f, 0.44f, fxColor))
                    spawnTapSparks(cx, cy, fxColor, if (improved) 14 else 7)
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
                if ((m and 2) != 0 && c + 1 < cols && (rotatedMask(grid[r][c + 1].baseMask, grid[r][c + 1].rot) and 8) != 0) count++
                if ((m and 4) != 0 && r + 1 < rows && (rotatedMask(grid[r + 1][c].baseMask, grid[r + 1][c].rot) and 1) != 0) count++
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

    private fun spawnTapSparks(cx: Float, cy: Float, color: Int, count: Int) {
        for (i in 0 until count) {
            val ang = Random.nextDouble(0.0, 2.0 * PI)
            val spd = 90f + Random.nextFloat() * 190f
            val life = 0.35f + Random.nextFloat() * 0.25f
            particles.add(
                Particle(cx, cy, (cos(ang) * spd).toFloat(), (sin(ang) * spd).toFloat(), life, life, 3.5f + Random.nextFloat() * 3.5f, color)
            )
        }
    }

    private fun spawnWinBurst() {
        val cx = width / 2f
        val cy = height / 2f
        ripples.add(RippleRing(cx, cy, 24f, min(width, height) * 0.7f, 0.9f, 0.9f, theme.solvedLine))
        val colors = intArrayOf(theme.solvedLine, theme.connectedLine, theme.idleLine, if (theme.isLight) Color.parseColor("#0F172A") else Color.WHITE)
        for (i in 0 until 60) {
            val ang = Random.nextDouble(0.0, 2.0 * PI)
            val spd = 160f + Random.nextFloat() * 420f
            val life = 0.9f + Random.nextFloat() * 0.65f
            particles.add(
                Particle(cx, cy, (cos(ang) * spd).toFloat(), (sin(ang) * spd).toFloat(), life, life, 4.5f + Random.nextFloat() * 5.5f, colors[i % colors.size])
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = System.nanoTime()
        val dt = if (lastFrameNanos == 0L) 0.016f else ((now - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNanos = now
        elapsedSec += dt

        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        if (!theme.isLight) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), auroraPaint)
        }

        val ac = theme.ambientColor
        for (d in ambientDots) {
            if (theme.snowFall) {
                d.y += d.speed * dt * 1.4f
                d.x += sin(elapsedSec + d.phase) * 0.0008f
                if (d.y > 1.04f) {
                    d.y = -0.04f
                    d.x = Random.nextFloat()
                }
            } else {
                d.y -= d.speed * dt
                if (d.y < -0.04f) {
                    d.y = 1.04f
                    d.x = Random.nextFloat()
                }
            }
            val twinkle = 0.55f + 0.45f * sin(elapsedSec * 1.9f + d.phase)
            val a = (d.baseAlpha * twinkle * (if (theme.isLight) 0.35f else 1f)).toInt().coerceIn(0, 255)
            particlePaint.color = Color.argb(a, Color.red(ac), Color.green(ac), Color.blue(ac))
            canvas.drawCircle(d.x * width, d.y * height, d.radius, particlePaint)
        }

        val half = cellSize / 2f
        val coreW = (cellSize * 0.115f).coerceAtLeast(7f)
        lineGlowOuter.strokeWidth = coreW * 3.0f
        lineGlowMid.strokeWidth = coreW * 1.75f
        lineCore.strokeWidth = coreW

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val tile = grid[r][c]
                if (tile.baseMask == 0) continue

                val cx = startX + c * cellSize + half
                val cy = startY + r * cellSize + half

                val diff = tile.targetAngle - tile.displayAngle
                if (abs(diff) > 0.35f) {
                    tile.displayAngle += diff * min(1f, dt * 15f)
                } else {
                    tile.displayAngle = tile.targetAngle
                }

                if (tile.scalePop > 1.002f) {
                    tile.scalePop += (1f - tile.scalePop) * min(1f, dt * 13f)
                } else {
                    tile.scalePop = 1f
                }

                val connected = isTileFullyConnected(r, c)
                val mainColor = when {
                    solved -> theme.solvedLine
                    connected -> theme.connectedLine
                    else -> theme.idleLine
                }

                val outerA = if (theme.isLight) 38 else if (solved || connected) 68 else 46
                val midA = if (theme.isLight) 90 else if (solved || connected) 135 else 92
                lineGlowOuter.color = Color.argb(outerA, Color.red(mainColor), Color.green(mainColor), Color.blue(mainColor))
                lineGlowMid.color = Color.argb(midA, Color.red(mainColor), Color.green(mainColor), Color.blue(mainColor))
                lineCore.color = when {
                    theme.isLight -> mainColor
                    solved || connected -> Color.WHITE
                    else -> theme.idleCore
                }

                canvas.save()
                canvas.translate(cx, cy)
                canvas.scale(tile.scalePop, tile.scalePop)
                canvas.rotate(tile.displayAngle)
                drawTileLines(canvas, tile.baseMask, half, mainColor)
                canvas.restore()
            }
        }

        val rIter = ripples.iterator()
        while (rIter.hasNext()) {
            val rp = rIter.next()
            rp.life -= dt
            if (rp.life <= 0f) {
                rIter.remove()
            } else {
                val p = 1f - (rp.life / rp.maxLife).coerceIn(0f, 1f)
                val rad = rp.radius + (rp.maxRadius - rp.radius) * p
                ripplePaint.strokeWidth = 6f * (1f - p).coerceAtLeast(0.15f)
                ripplePaint.color = Color.argb((190 * (1f - p)).toInt().coerceIn(0, 255), Color.red(rp.color), Color.green(rp.color), Color.blue(rp.color))
                canvas.drawCircle(rp.x, rp.y, rad, ripplePaint)
            }
        }

        val pIter = particles.iterator()
        while (pIter.hasNext()) {
            val pt = pIter.next()
            pt.x += pt.vx * dt
            pt.y += pt.vy * dt
            pt.vx *= 0.93f
            pt.vy *= 0.93f
            pt.life -= dt
            if (pt.life <= 0f) {
                pIter.remove()
            } else {
                val ratio = (pt.life / pt.maxLife).coerceIn(0f, 1f)
                particlePaint.color = Color.argb((ratio * 255).toInt(), Color.red(pt.color), Color.green(pt.color), Color.blue(pt.color))
                canvas.drawCircle(pt.x, pt.y, pt.radius * ratio.coerceAtLeast(0.25f), particlePaint)
            }
        }

        postInvalidateOnAnimation()
    }

    private fun drawTileLines(canvas: Canvas, mask: Int, half: Float, mainColor: Int) {
        val ends = mutableListOf<Pair<Float, Float>>()
        if ((mask and 1) != 0) ends.add(0f to -half)
        if ((mask and 2) != 0) ends.add(half to 0f)
        if ((mask and 4) != 0) ends.add(0f to half)
        if ((mask and 8) != 0) ends.add(-half to 0f)

        tmpPath.reset()
        if (ends.size == 2) {
            tmpPath.moveTo(ends[0].first, ends[0].second)
            tmpPath.quadTo(0f, 0f, ends[1].first, ends[1].second)
        } else {
            for (pt in ends) {
                tmpPath.moveTo(0f, 0f)
                tmpPath.lineTo(pt.first, pt.second)
            }
        }

        canvas.drawPath(tmpPath, lineGlowOuter)
        canvas.drawPath(tmpPath, lineGlowMid)
        canvas.drawPath(tmpPath, lineCore)

        if (ends.size == 1 || ends.size >= 3) {
            nodePaint.color = mainColor
            canvas.drawCircle(0f, 0f, lineCore.strokeWidth * 1.25f, nodePaint)
            nodePaint.color = Color.WHITE
            canvas.drawCircle(0f, 0f, lineCore.strokeWidth * 0.58f, nodePaint)
        }
    }
}
```
