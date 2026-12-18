package com.neitl.phone.ui

import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.app.Activity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.neitl.phone.data.AudioRoute
import com.neitl.phone.data.CallState
import com.neitl.phone.data.CallUiState
import com.neitl.phone.data.Prefs
import com.neitl.phone.provider.ContactsProvider
import com.neitl.phone.telecom.CallManager
import com.neitl.phone.util.CallStateFormatter
import com.neitl.phone.util.PhoneUtils
import java.util.concurrent.Executors

class InCallActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var contactsProvider: ContactsProvider
    private var theme: ThemePalette = ThemeManager.palette(ThemeId.OLED)

    private val bgExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var latestState: CallUiState = CallUiState()
    private var resolvedName: String? = null
    private var lastResolvedNumber: String = ""
    private var showDtmfPad: Boolean = false
    private val dtmfHistory = StringBuilder()
    private var finishScheduled = false

    private lateinit var rootLayout: LinearLayout
    private lateinit var audioBadgeView: TextView
    private lateinit var stateBadgeView: TextView
    private lateinit var callerNameView: TextView
    private lateinit var callerNumberView: TextView
    private lateinit var timerView: TextView
    private lateinit var incomingControls: LinearLayout
    private lateinit var activeControls: LinearLayout
    private lateinit var dtmfSection: LinearLayout
    private lateinit var dtmfEchoView: TextView
    private lateinit var btnMute: TextView
    private lateinit var btnSpeaker: TextView
    private lateinit var btnKeypad: TextView
    private lateinit var btnHold: TextView

    private val timerTicker = object : Runnable {
        override fun run() {
            updateTimerText()
            if (latestState.state == CallState.ACTIVE) {
                mainHandler.postDelayed(this, 1000L)
            }
        }
    }

    private val callListener: (CallUiState) -> Unit = { state ->
        if (!isFinishing && !isDestroyed) {
            renderState(state)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockScreenWindow()

        prefs = Prefs(this)
        contactsProvider = ContactsProvider(this)
        theme = ThemeManager.palette(prefs.getThemeId())
        ThemeManager.applySystemBars(this, theme)

        buildUi()
        ThemeManager.applyTypography(rootLayout, prefs.getFontScale(), prefs.isBoldText())
        setContentView(rootLayout)

        ViewCompat.setOnApplyWindowInsetsListener(rootLayout) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            applyRootPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(rootLayout)

        CallManager.addListener(callListener)
    }

    override fun onDestroy() {
        CallManager.removeListener(callListener)
        mainHandler.removeCallbacksAndMessages(null)
        bgExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun configureLockScreenWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun applyRootPadding(barsLeft: Int, barsTop: Int, barsRight: Int, barsBottom: Int) {
        val cfg = resources.configuration
        val w = cfg.screenWidthDp
        val shortH = cfg.screenHeightDp < 460
        val hPad = when {
            w >= 640 && !shortH -> ((w - 520) / 2).coerceAtLeast(24)
            w <= 340 -> 12
            else -> 16
        }
        val vPad = if (shortH) 8 else 14
        rootLayout.setPadding(
            barsLeft + dp(hPad),
            barsTop + dp(vPad),
            barsRight + dp(hPad),
            barsBottom + dp(vPad)
        )
    }

    private fun buildUi() {
        val cfg = resources.configuration
        val shortH = cfg.screenHeightDp < 460
        val compactW = cfg.screenWidthDp <= 340

        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(theme.bg)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }
        applyRootPadding(0, 0, 0, 0)

        // Header bar
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(if (shortH) 6 else 10))
        }
        val headerTitle = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = if (shortH) 11f else 12f
            letterSpacing = 0.08f
            text = "NEITL // ЗВОНОК"
            setTextColor(theme.textSecondary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        audioBadgeView = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = if (shortH) 11f else 11.5f
            text = "[ТРУБКА]"
            setTextColor(theme.textMuted)
        }
        topBar.addView(headerTitle)
        topBar.addView(audioBadgeView)
        rootLayout.addView(topBar)
        rootLayout.addView(makeDivider())

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(if (shortH) 10 else 20), 0, dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        // Caller info block
        val infoCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = ThemeManager.inputDrawable(theme, resources.displayMetrics.density)
            setPadding(dp(14), dp(if (shortH) 12 else 22), dp(14), dp(if (shortH) 12 else 22))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(if (shortH) 10 else 16)
            }
        }

        stateBadgeView = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 11.5f
            letterSpacing = 0.1f
            gravity = Gravity.CENTER
            text = "СОЕДИНЕНИЕ..."
            setTextColor(theme.accent)
            setPadding(0, 0, 0, dp(8))
        }

        callerNameView = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = when {
                shortH -> 19f
                compactW -> 20f
                else -> 24f
            }
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            text = "Неизвестный"
            setTextColor(theme.textPrimary)
        }

        callerNumberView = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = if (shortH) 13f else 14.5f
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.MIDDLE
            setTextColor(theme.textSecondary)
            setPadding(0, dp(6), 0, 0)
        }

        timerView = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = if (shortH) 16f else 20f
            gravity = Gravity.CENTER
            text = "00:00"
            setTextColor(theme.textMuted)
            setPadding(0, dp(10), 0, 0)
        }

        infoCard.addView(stateBadgeView)
        infoCard.addView(callerNameView)
        infoCard.addView(callerNumberView)
        infoCard.addView(timerView)
        body.addView(infoCard)

        // Spacer pushes controls cleanly toward the thumb zone on tall screens
        body.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        })

        // Incoming controls: [ОТВЕТИТЬ] / [СБРОСИТЬ]
        incomingControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
        }
        val incomingH = dp(if (shortH) 48 else 56)
        val btnAnswer = makeActionBtn(
            label = "[ОТВЕТИТЬ]",
            textColor = theme.accent,
            heightPx = incomingH,
            strokeColor = theme.accent,
            marginEndPx = dp(8)
        ) {
            CallManager.answer()
        }
        val btnReject = makeActionBtn(
            label = "[СБРОСИТЬ]",
            textColor = theme.danger,
            heightPx = incomingH,
            strokeColor = theme.danger,
            marginEndPx = 0
        ) {
            CallManager.reject()
        }
        incomingControls.addView(btnAnswer)
        incomingControls.addView(btnReject)
        body.addView(incomingControls)

        // Active / Dialing / Holding controls
        activeControls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        // Collapsible inline DTMF keypad
        dtmfSection = buildDtmfPad(shortH)
        dtmfSection.visibility = View.GONE
        activeControls.addView(dtmfSection)

        val btnH = dp(if (shortH) 44 else 52)
        val gap = dp(if (shortH) 6 else 8)

        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = gap
            }
        }
        btnMute = makeActionBtn("[МИКРОФОН]", theme.textPrimary, btnH, theme.border, gap) {
            CallManager.toggleMute()
        }
        btnSpeaker = makeActionBtn("[ГРОМКАЯ]", theme.textPrimary, btnH, theme.border, 0) {
            CallManager.toggleSpeakerOrCycleAudio()
        }
        row1.addView(btnMute)
        row1.addView(btnSpeaker)

        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(if (shortH) 8 else 12)
            }
        }
        btnKeypad = makeActionBtn("[КЛАВИАТУРА]", theme.textPrimary, btnH, theme.border, gap) {
            showDtmfPad = !showDtmfPad
            dtmfSection.visibility = if (showDtmfPad) View.VISIBLE else View.GONE
            updateControlStyles()
        }
        btnHold = makeActionBtn("[УДЕРЖАТЬ]", theme.textPrimary, btnH, theme.border, 0) {
            CallManager.toggleHold()
        }
        row2.addView(btnKeypad)
        row2.addView(btnHold)

        val btnHangup = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = if (shortH) 13f else 14f
            text = "[ЗАВЕРШИТЬ]"
            gravity = Gravity.CENTER
            minHeight = dp(if (shortH) 48 else 56)
            setTextColor(theme.danger)
            background = ThemeManager.chipDrawable(theme, resources.displayMetrics.density, theme.danger)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(if (shortH) 48 else 56)
            )
            ThemeManager.attachPressScale(this)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                CallManager.hangup()
            }
        }

        activeControls.addView(row1)
        activeControls.addView(row2)
        activeControls.addView(btnHangup)
        body.addView(activeControls)

        scroll.addView(body)
        rootLayout.addView(scroll)
    }

    private fun buildDtmfPad(shortH: Boolean): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
        }
        dtmfEchoView = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 13f
            gravity = Gravity.CENTER
            hint = "DTMF..."
            setTextColor(theme.accent)
            setHintTextColor(theme.textMuted)
            setPadding(0, dp(2), 0, dp(6))
        }
        box.addView(dtmfEchoView)

        val rows = listOf(
            listOf('1', '2', '3'),
            listOf('4', '5', '6'),
            listOf('7', '8', '9'),
            listOf('*', '0', '#')
        )
        val keyH = dp(if (shortH) 38 else 44)
        val gap = dp(4)

        rows.forEachIndexed { rIdx, keys ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (rIdx < rows.lastIndex) bottomMargin = gap
                }
            }
            keys.forEachIndexed { cIdx, ch ->
                val btn = TextView(this).apply {
                    typeface = Typeface.MONOSPACE
                    textSize = if (shortH) 15f else 17f
                    text = ch.toString()
                    gravity = Gravity.CENTER
                    minHeight = keyH
                    setTextColor(theme.textPrimary)
                    background = ThemeManager.chipDrawable(theme, resources.displayMetrics.density)
                    layoutParams = LinearLayout.LayoutParams(0, keyH, 1f).apply {
                        if (cIdx < 2) marginEnd = gap
                    }
                    ThemeManager.attachPressScale(this)
                    setOnClickListener {
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        CallManager.playDtmf(ch)
                        if (dtmfHistory.length >= 24) dtmfHistory.deleteCharAt(0)
                        dtmfHistory.append(ch)
                        dtmfEchoView.text = dtmfHistory.toString()
                    }
                }
                row.addView(btn)
            }
            box.addView(row)
        }
        return box
    }

    private fun renderState(state: CallUiState) {
        latestState = state
        resolveContactNameIfNeeded(state.number)

        val formattedNum = PhoneUtils.formatNumber(state.number).ifEmpty { "Скрытый номер" }
        val displayName = resolvedName?.takeIf { it.isNotBlank() }
            ?: state.callerDisplayName.takeIf { it.isNotBlank() }

        if (displayName != null) {
            callerNameView.text = displayName
            callerNumberView.text = formattedNum
            callerNumberView.visibility = View.VISIBLE
        } else {
            callerNameView.text = formattedNum
            callerNumberView.text = ""
            callerNumberView.visibility = View.GONE
        }

        audioBadgeView.text = CallStateFormatter.audioRouteBadge(state.audioRoute)
        stateBadgeView.text = CallStateFormatter.stateLabel(state.state, state.disconnectCauseLabel)
        stateBadgeView.setTextColor(
            when (state.state) {
                CallState.RINGING, CallState.ACTIVE -> theme.accent
                CallState.HOLDING -> theme.warn
                CallState.DISCONNECTED, CallState.DISCONNECTING -> theme.danger
                else -> theme.textSecondary
            }
        )

        val isIncoming = state.state == CallState.RINGING
        val isEnded = state.state == CallState.DISCONNECTED || state.state == CallState.IDLE
        incomingControls.visibility = if (isIncoming) View.VISIBLE else View.GONE
        activeControls.visibility = if (!isIncoming && !isEnded) View.VISIBLE else View.GONE

        updateControlStyles()
        mainHandler.removeCallbacks(timerTicker)
        updateTimerText()
        if (state.state == CallState.ACTIVE) {
            mainHandler.postDelayed(timerTicker, 1000L)
        }

        if (!state.hasCall && !finishScheduled) {
            finishScheduled = true
            val delay = if (state.state == CallState.DISCONNECTED) 1200L else 0L
            mainHandler.postDelayed({
                if (!isFinishing && !isDestroyed && !CallManager.getState().hasCall) {
                    finish()
                }
            }, delay)
        } else if (state.hasCall) {
            finishScheduled = false
        }
    }

    private fun updateTimerText() {
        val state = latestState
        if (state.state == CallState.ACTIVE && state.connectTimeMillis > 0L) {
            val elapsed = (System.currentTimeMillis() - state.connectTimeMillis).coerceAtLeast(0L)
            timerView.text = CallStateFormatter.formatTimer(elapsed)
            timerView.setTextColor(theme.textPrimary)
            timerView.visibility = View.VISIBLE
        } else if (state.state == CallState.HOLDING && state.connectTimeMillis > 0L) {
            val elapsed = (System.currentTimeMillis() - state.connectTimeMillis).coerceAtLeast(0L)
            timerView.text = "${CallStateFormatter.formatTimer(elapsed)} · ПАУЗА"
            timerView.setTextColor(theme.warn)
            timerView.visibility = View.VISIBLE
        } else {
            timerView.visibility = View.GONE
        }
    }

    private fun updateControlStyles() {
        val d = resources.displayMetrics.density
        val state = latestState

        if (state.isMuted) {
            btnMute.text = "[МИКР. ВЫКЛ]"
            btnMute.setTextColor(theme.warn)
            btnMute.background = ThemeManager.highlightedChipDrawable(theme, d, theme.warn)
        } else {
            btnMute.text = "[МИКРОФОН]"
            btnMute.setTextColor(theme.textPrimary)
            btnMute.background = ThemeManager.chipDrawable(theme, d)
        }

        btnSpeaker.text = CallStateFormatter.audioToggleLabel(state.audioRoute)
        val audioActive = state.audioRoute == AudioRoute.SPEAKER || state.audioRoute == AudioRoute.BLUETOOTH
        btnSpeaker.setTextColor(if (audioActive) theme.accent else theme.textPrimary)
        btnSpeaker.background = if (audioActive) {
            ThemeManager.highlightedChipDrawable(theme, d, theme.accent)
        } else {
            ThemeManager.chipDrawable(theme, d)
        }

        btnKeypad.setTextColor(if (showDtmfPad) theme.accent else theme.textPrimary)
        btnKeypad.background = if (showDtmfPad) {
            ThemeManager.highlightedChipDrawable(theme, d, theme.accent)
        } else {
            ThemeManager.chipDrawable(theme, d)
        }

        val isHolding = state.state == CallState.HOLDING
        btnHold.text = if (isHolding) "[ПРОДОЛЖИТЬ]" else "[УДЕРЖАТЬ]"
        btnHold.isEnabled = state.canHold || isHolding
        btnHold.alpha = if (btnHold.isEnabled) 1f else 0.45f
        btnHold.setTextColor(if (isHolding) theme.warn else theme.textPrimary)
        btnHold.background = if (isHolding) {
            ThemeManager.highlightedChipDrawable(theme, d, theme.warn)
        } else {
            ThemeManager.chipDrawable(theme, d)
        }
    }

    private fun resolveContactNameIfNeeded(number: String) {
        if (number.isEmpty() || number == lastResolvedNumber) return
        lastResolvedNumber = number
        resolvedName = null
        if (bgExecutor.isShutdown) return
        try {
            bgExecutor.execute {
                val found = contactsProvider.lookupCallerName(number)
                mainHandler.post {
                    if (!isFinishing && !isDestroyed && lastResolvedNumber == number) {
                        resolvedName = found
                        if (!found.isNullOrBlank()) {
                            callerNameView.text = found
                            val formattedNum = PhoneUtils.formatNumber(number)
                            callerNumberView.text = formattedNum
                            callerNumberView.visibility = if (formattedNum.isNotEmpty()) View.VISIBLE else View.GONE
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun makeActionBtn(
        label: String,
        textColor: Int,
        heightPx: Int,
        strokeColor: Int,
        marginEndPx: Int,
        onClick: () -> Unit
    ): TextView {
        return TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 12f
            text = label
            gravity = Gravity.CENTER
            minHeight = heightPx
            setTextColor(textColor)
            background = ThemeManager.chipDrawable(theme, resources.displayMetrics.density, strokeColor)
            layoutParams = LinearLayout.LayoutParams(0, heightPx, 1f).apply {
                if (marginEndPx > 0) marginEnd = marginEndPx
            }
            ThemeManager.attachPressScale(this)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onClick()
            }
        }
    }

    private fun makeDivider(): View = View(this).apply {
        setBackgroundColor(theme.border)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
