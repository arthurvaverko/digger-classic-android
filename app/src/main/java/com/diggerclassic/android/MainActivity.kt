package com.diggerclassic.android

import android.annotation.SuppressLint
import android.content.res.Configuration
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : AppCompatActivity() {

    private lateinit var gameView: DiggerGameView
    private lateinit var swipePad: SwipePadView
    private lateinit var stageContainer: LinearLayout
    private lateinit var controlDeck: LinearLayout
    private lateinit var actionButtonsColumn: LinearLayout
    private lateinit var initialsKeypadContainer: LinearLayout
    private lateinit var initialsRowsContainer: LinearLayout

    private lateinit var btnStartPause: Button
    private lateinit var btnMode: Button
    private lateinit var btnMusic: Button
    private lateinit var btnSfx: Button
    private lateinit var btnSwipeMode: Button
    private lateinit var btnDpadToggle: Button
    private lateinit var btnPalette: Button
    private lateinit var btnSpeedDown: Button
    private lateinit var btnSpeedUp: Button
    private lateinit var btnTitle: Button
    private lateinit var btnFire: Button
    private lateinit var btnStop: Button

    private lateinit var swipeController: SwipeController
    private val audioPlayer = DiggerAudioPlayer()

    private var currentPhase = DiggerNative.PHASE_TITLE
    private var musicOn = true
    private var soundOn = true
    private var cgaPalette = false
    private var hwDirMask = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        enableImmersiveMode()

        bindViews()
        setupSwipeController()
        setupHudButtons()
        setupActionButtons()
        buildInitialsKeypad()
        applyOrientationLayout(resources.configuration.orientation)

        // Start native Digger Remastered C engine (scores & ini persist in filesDir)
        DiggerNative.nativeStart(filesDir.absolutePath)
        audioPlayer.start()
        gameView.startRendering()
    }

    private fun enableImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun bindViews() {
        gameView = findViewById(R.id.gameView)
        swipePad = findViewById(R.id.swipePad)
        stageContainer = findViewById(R.id.stageContainer)
        controlDeck = findViewById(R.id.controlDeck)
        actionButtonsColumn = findViewById(R.id.actionButtonsColumn)
        initialsKeypadContainer = findViewById(R.id.initialsKeypadContainer)
        initialsRowsContainer = findViewById(R.id.initialsRowsContainer)

        btnStartPause = findViewById(R.id.btnStartPause)
        btnMode = findViewById(R.id.btnMode)
        btnMusic = findViewById(R.id.btnMusic)
        btnSfx = findViewById(R.id.btnSfx)
        btnSwipeMode = findViewById(R.id.btnSwipeMode)
        btnDpadToggle = findViewById(R.id.btnDpadToggle)
        btnPalette = findViewById(R.id.btnPalette)
        btnSpeedDown = findViewById(R.id.btnSpeedDown)
        btnSpeedUp = findViewById(R.id.btnSpeedUp)
        btnTitle = findViewById(R.id.btnTitle)
        btnFire = findViewById(R.id.btnFire)
        btnStop = findViewById(R.id.btnStop)
    }

    private fun setupSwipeController() {
        val density = resources.displayMetrics.density
        // ~18dp swipe threshold feels crisp and responsive on phones & tablets
        val thresholdPx = 18f * density

        swipeController = SwipeController(
            thresholdPx = thresholdPx,
            onDirectionChanged = { dirMask ->
                swipePad.activeDirection = dirMask
                DiggerNative.nativeSetDirection(dirMask)
                // If user swipes while on Title or Paused screen, start/resume immediately!
                if (dirMask != DiggerNative.DIR_NONE &&
                    (currentPhase == DiggerNative.PHASE_TITLE || currentPhase == DiggerNative.PHASE_PAUSED)
                ) {
                    DiggerNative.nativePushKey(DiggerNative.AK_START, ' '.code)
                }
            },
            onTap = {
                when (currentPhase) {
                    DiggerNative.PHASE_TITLE, DiggerNative.PHASE_PAUSED -> {
                        DiggerNative.nativePushKey(DiggerNative.AK_START, ' '.code)
                    }
                    DiggerNative.PHASE_PLAYING -> {
                        // Tapping game screen fires fireball!
                        DiggerNative.nativeFirePulse()
                    }
                }
            }
        )

        gameView.swipeController = swipeController
        swipePad.swipeController = swipeController
        gameView.onPhasePolled = { phase ->
            runOnUiThread { onPhaseChanged(phase) }
        }
    }

    private fun setupHudButtons() {
        btnStartPause.setOnClickListener {
            when (currentPhase) {
                DiggerNative.PHASE_TITLE -> {
                    swipeController.stopMovement()
                    DiggerNative.nativePushKey(DiggerNative.AK_START, ' '.code)
                }
                DiggerNative.PHASE_PLAYING -> {
                    swipeController.stopMovement()
                    DiggerNative.nativePushKey(DiggerNative.AK_PAUSE, ' '.code)
                }
                DiggerNative.PHASE_PAUSED -> {
                    DiggerNative.nativePushKey(DiggerNative.AK_START, ' '.code)
                }
            }
        }

        btnMode.setOnClickListener {
            if (currentPhase == DiggerNative.PHASE_TITLE) {
                DiggerNative.nativePushKey(DiggerNative.AK_MODE, 'n'.code)
            }
        }

        btnMusic.setOnClickListener {
            DiggerNative.nativePushKey(DiggerNative.AK_MUSIC, 0)
            musicOn = !musicOn
            refreshAudioChipLabels()
        }

        btnSfx.setOnClickListener {
            DiggerNative.nativePushKey(DiggerNative.AK_SOUND, 0)
            soundOn = !soundOn
            refreshAudioChipLabels()
        }

        btnSwipeMode.setOnClickListener {
            swipeController.mode = if (swipeController.mode == SwipeController.Mode.SWIPE_LATCH) {
                SwipeController.Mode.HOLD_DRAG
            } else {
                SwipeController.Mode.SWIPE_LATCH
            }
            btnSwipeMode.setText(
                if (swipeController.mode == SwipeController.Mode.SWIPE_LATCH) {
                    R.string.btn_swipe
                } else {
                    R.string.btn_hold
                }
            )
            swipePad.invalidate()
        }

        btnDpadToggle.setOnClickListener {
            swipePad.dpadMode = !swipePad.dpadMode
            btnDpadToggle.setTextColor(
                ContextCompat.getColor(
                    this,
                    if (swipePad.dpadMode) R.color.accent_gold else R.color.text_primary
                )
            )
        }

        btnPalette.setOnClickListener {
            cgaPalette = !cgaPalette
            DiggerNative.nativeSetCgaPalette(cgaPalette)
            btnPalette.setText(if (cgaPalette) R.string.btn_cga else R.string.btn_vga)
            btnPalette.setTextColor(
                ContextCompat.getColor(
                    this,
                    if (cgaPalette) R.color.accent_gold else R.color.text_primary
                )
            )
        }

        btnSpeedDown.setOnClickListener {
            DiggerNative.nativePushKey(DiggerNative.AK_SPEED_DOWN, '-'.code)
        }

        btnSpeedUp.setOnClickListener {
            DiggerNative.nativePushKey(DiggerNative.AK_SPEED_UP, '+'.code)
        }

        btnTitle.setOnClickListener {
            if (currentPhase == DiggerNative.PHASE_PLAYING || currentPhase == DiggerNative.PHASE_PAUSED) {
                swipeController.stopMovement()
                if (currentPhase == DiggerNative.PHASE_PAUSED) {
                    // Unpause first, then exit to title
                    DiggerNative.nativePushKey(DiggerNative.AK_START, ' '.code)
                }
                DiggerNative.nativePushKey(DiggerNative.AK_EXIT, 27)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupActionButtons() {
        btnFire.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    if (currentPhase == DiggerNative.PHASE_TITLE || currentPhase == DiggerNative.PHASE_PAUSED) {
                        DiggerNative.nativePushKey(DiggerNative.AK_START, ' '.code)
                    } else {
                        DiggerNative.nativeSetFire(true)
                        DiggerNative.nativeFirePulse()
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    DiggerNative.nativeSetFire(false)
                    true
                }
                else -> true
            }
        }

        btnStop.setOnClickListener {
            swipeController.stopMovement()
        }
    }

    private fun buildInitialsKeypad() {
        val rows = listOf(
            "ABCDEFGHIJ",
            "KLMNOPQRST",
            "UVWXYZ0123",
            "456789\b"
        )
        val density = resources.displayMetrics.density
        val keyMargin = (2 * density).toInt()
        val keyHeight = (38 * density).toInt()

        initialsRowsContainer.removeAllViews()
        for (row in rows) {
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (4 * density).toInt()
                }
            }
            for (ch in row) {
                val label = if (ch == '\b') "DEL" else ch.toString()
                val btn = Button(this).apply {
                    text = label
                    textSize = if (ch == '\b') 11f else 13f
                    isAllCaps = false
                    setPadding(0, 0, 0, 0)
                    setTextColor(
                        ContextCompat.getColor(
                            this@MainActivity,
                            if (ch == '\b') R.color.accent_fire else R.color.text_primary
                        )
                    )
                    setBackgroundResource(R.drawable.bg_hud_chip)
                    layoutParams = LinearLayout.LayoutParams(
                        0,
                        keyHeight,
                        if (ch == '\b') 1.8f else 1f
                    ).apply {
                        setMargins(keyMargin, 0, keyMargin, 0)
                    }
                    setOnClickListener {
                        val sym = if (ch == '\b') 8 else ch.code
                        DiggerNative.nativePushKey(sym, sym)
                    }
                }
                rowLayout.addView(btn)
            }
            initialsRowsContainer.addView(rowLayout)
        }
    }

    private fun onPhaseChanged(phase: Int) {
        currentPhase = phase
        when (phase) {
            DiggerNative.PHASE_TITLE -> {
                swipeController.stopMovement()
                btnStartPause.setText(R.string.btn_start)
                btnMode.visibility = View.VISIBLE
                btnTitle.visibility = View.GONE
                controlDeck.visibility = View.VISIBLE
                initialsKeypadContainer.visibility = View.GONE
            }
            DiggerNative.PHASE_PLAYING -> {
                btnStartPause.setText(R.string.btn_pause)
                btnMode.visibility = View.GONE
                btnTitle.visibility = View.VISIBLE
                controlDeck.visibility = View.VISIBLE
                initialsKeypadContainer.visibility = View.GONE
            }
            DiggerNative.PHASE_PAUSED -> {
                swipeController.stopMovement()
                btnStartPause.setText(R.string.btn_resume)
                btnMode.visibility = View.GONE
                btnTitle.visibility = View.VISIBLE
                controlDeck.visibility = View.VISIBLE
                initialsKeypadContainer.visibility = View.GONE
            }
            DiggerNative.PHASE_INITIALS -> {
                swipeController.stopMovement()
                btnStartPause.setText(R.string.btn_start)
                btnMode.visibility = View.GONE
                btnTitle.visibility = View.GONE
                controlDeck.visibility = View.GONE
                initialsKeypadContainer.visibility = View.VISIBLE
            }
        }
        // Sync actual audio flags from engine
        musicOn = DiggerNative.nativeIsMusicOn()
        soundOn = DiggerNative.nativeIsSoundOn()
        refreshAudioChipLabels()
    }

    private fun refreshAudioChipLabels() {
        btnMusic.setText(if (musicOn) R.string.btn_music_on else R.string.btn_music_off)
        btnMusic.setTextColor(
            ContextCompat.getColor(
                this,
                if (musicOn) R.color.accent_emerald else R.color.text_muted
            )
        )
        btnSfx.setText(if (soundOn) R.string.btn_sfx_on else R.string.btn_sfx_off)
        btnSfx.setTextColor(
            ContextCompat.getColor(
                this,
                if (soundOn) R.color.accent_emerald else R.color.text_muted
            )
        )
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyOrientationLayout(newConfig.orientation)
        enableImmersiveMode()
    }

    private fun detachFromParent(view: View) {
        (view.parent as? ViewGroup)?.removeView(view)
    }

    private fun applyOrientationLayout(screenOrientation: Int) {
        val density = resources.displayMetrics.density
        val isLandscape = screenOrientation == Configuration.ORIENTATION_LANDSCAPE

        // Reparent controls cleanly for ergonomic Portrait vs Landscape play without restarting game
        detachFromParent(gameView)
        detachFromParent(swipePad)
        detachFromParent(actionButtonsColumn)
        detachFromParent(initialsKeypadContainer)
        detachFromParent(controlDeck)
        stageContainer.removeAllViews()
        controlDeck.removeAllViews()

        if (isLandscape) {
            stageContainer.orientation = LinearLayout.HORIZONTAL

            // Left: Swipe Pad
            swipePad.layoutParams = LinearLayout.LayoutParams(
                (148 * density).toInt(),
                ViewGroup.LayoutParams.MATCH_PARENT
            ).apply {
                marginEnd = (6 * density).toInt()
            }
            stageContainer.addView(swipePad)

            // Center: Game View (plus initials keypad stacked below if active)
            val centerCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    1f
                )
            }
            gameView.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            centerCol.addView(gameView)
            initialsKeypadContainer.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (4 * density).toInt()
            }
            centerCol.addView(initialsKeypadContainer)
            stageContainer.addView(centerCol)

            // Right: Fire & Stop buttons
            actionButtonsColumn.layoutParams = LinearLayout.LayoutParams(
                (108 * density).toInt(),
                ViewGroup.LayoutParams.MATCH_PARENT
            ).apply {
                marginStart = (6 * density).toInt()
            }
            stageContainer.addView(actionButtonsColumn)
            controlDeck.visibility = View.GONE
        } else {
            stageContainer.orientation = LinearLayout.VERTICAL

            gameView.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1.15f
            )
            stageContainer.addView(gameView)

            controlDeck.orientation = LinearLayout.HORIZONTAL
            controlDeck.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                0.85f
            ).apply {
                topMargin = (8 * density).toInt()
            }

            swipePad.layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.MATCH_PARENT,
                1f
            ).apply {
                marginEnd = (10 * density).toInt()
            }
            controlDeck.addView(swipePad)

            actionButtonsColumn.layoutParams = LinearLayout.LayoutParams(
                (112 * density).toInt(),
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            controlDeck.addView(actionButtonsColumn)

            stageContainer.addView(controlDeck)

            initialsKeypadContainer.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (8 * density).toInt()
            }
            stageContainer.addView(initialsKeypadContainer)

            controlDeck.visibility =
                if (currentPhase == DiggerNative.PHASE_INITIALS) View.GONE else View.VISIBLE
        }
    }

    override fun onResume() {
        super.onResume()
        enableImmersiveMode()
        DiggerNative.nativeSetAppPaused(false)
        audioPlayer.resume()
        gameView.startRendering()
    }

    override fun onPause() {
        super.onPause()
        swipeController.stopMovement()
        DiggerNative.nativeSetFire(false)
        gameView.stopRendering()
        audioPlayer.pause()
        DiggerNative.nativeSetAppPaused(true)
    }

    override fun onDestroy() {
        super.onDestroy()
        gameView.stopRendering()
        audioPlayer.stop()
    }

    // Physical keyboard / Bluetooth gamepad support in addition to mobile swipes
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (currentPhase == DiggerNative.PHASE_INITIALS) {
            val unicode = event.unicodeChar
            if (keyCode == KeyEvent.KEYCODE_DEL) {
                DiggerNative.nativePushKey(8, 8)
                return true
            }
            if (unicode in 'a'.code..'z'.code || unicode in 'A'.code..'Z'.code || unicode in '0'.code..'9'.code) {
                val upper = Character.toUpperCase(unicode)
                DiggerNative.nativePushKey(upper, upper)
                return true
            }
        }

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> {
                hwDirMask = hwDirMask or DiggerNative.DIR_RIGHT
                swipeController.forceDirection(hwDirMask)
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> {
                hwDirMask = hwDirMask or DiggerNative.DIR_LEFT
                swipeController.forceDirection(hwDirMask)
                return true
            }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W -> {
                hwDirMask = hwDirMask or DiggerNative.DIR_UP
                swipeController.forceDirection(hwDirMask)
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S -> {
                hwDirMask = hwDirMask or DiggerNative.DIR_DOWN
                swipeController.forceDirection(hwDirMask)
                return true
            }
            KeyEvent.KEYCODE_F1, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_Z -> {
                if (currentPhase == DiggerNative.PHASE_TITLE) {
                    DiggerNative.nativePushKey(DiggerNative.AK_START, ' '.code)
                } else {
                    DiggerNative.nativeSetFire(true)
                    DiggerNative.nativeFirePulse()
                }
                return true
            }
            KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BUTTON_START -> {
                if (currentPhase == DiggerNative.PHASE_PLAYING) {
                    DiggerNative.nativePushKey(DiggerNative.AK_PAUSE, ' '.code)
                } else {
                    DiggerNative.nativePushKey(DiggerNative.AK_START, ' '.code)
                }
                return true
            }
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                if (currentPhase == DiggerNative.PHASE_PLAYING || currentPhase == DiggerNative.PHASE_PAUSED) {
                    swipeController.stopMovement()
                    if (currentPhase == DiggerNative.PHASE_PAUSED) {
                        DiggerNative.nativePushKey(DiggerNative.AK_START, ' '.code)
                    }
                    DiggerNative.nativePushKey(DiggerNative.AK_EXIT, 27)
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> {
                hwDirMask = hwDirMask and DiggerNative.DIR_RIGHT.inv()
                swipeController.forceDirection(hwDirMask)
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> {
                hwDirMask = hwDirMask and DiggerNative.DIR_LEFT.inv()
                swipeController.forceDirection(hwDirMask)
                return true
            }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W -> {
                hwDirMask = hwDirMask and DiggerNative.DIR_UP.inv()
                swipeController.forceDirection(hwDirMask)
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S -> {
                hwDirMask = hwDirMask and DiggerNative.DIR_DOWN.inv()
                swipeController.forceDirection(hwDirMask)
                return true
            }
            KeyEvent.KEYCODE_F1, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_Z -> {
                DiggerNative.nativeSetFire(false)
                return true
            }
        }
        return super.onKeyUp(keyCode, event)
    }
}
