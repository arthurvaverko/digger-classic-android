package com.diggerclassic.android

import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : AppCompatActivity() {

    private lateinit var gameView: DiggerGameView
    private lateinit var btnMenu: Button
    private lateinit var menuOverlay: FrameLayout
    private lateinit var initialsKeypadContainer: LinearLayout
    private lateinit var initialsRowsContainer: LinearLayout

    private lateinit var btnStartPause: Button
    private lateinit var btnMode: Button
    private lateinit var btnMusic: Button
    private lateinit var btnSfx: Button
    private lateinit var btnPalette: Button
    private lateinit var btnSpeedDown: Button
    private lateinit var btnSpeedUp: Button
    private lateinit var btnTitle: Button
    private lateinit var btnCloseMenu: Button

    private lateinit var swipeController: SwipeController
    private val audioPlayer = DiggerAudioPlayer()

    private var currentPhase = DiggerNative.PHASE_TITLE
    private var menuOpen = false
    private var musicOn = true
    private var soundOn = true
    private var cgaPalette = false
    private var hwDirMask = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)
        enableImmersiveMode()

        bindViews()
        setupSwipeController()
        setupMenuControls()
        buildInitialsKeypad()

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

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            enableImmersiveMode()
        }
    }

    private fun bindViews() {
        gameView = findViewById(R.id.gameView)
        btnMenu = findViewById(R.id.btnMenu)
        menuOverlay = findViewById(R.id.menuOverlay)
        initialsKeypadContainer = findViewById(R.id.initialsKeypadContainer)
        initialsRowsContainer = findViewById(R.id.initialsRowsContainer)

        btnStartPause = findViewById(R.id.btnStartPause)
        btnMode = findViewById(R.id.btnMode)
        btnMusic = findViewById(R.id.btnMusic)
        btnSfx = findViewById(R.id.btnSfx)
        btnPalette = findViewById(R.id.btnPalette)
        btnSpeedDown = findViewById(R.id.btnSpeedDown)
        btnSpeedUp = findViewById(R.id.btnSpeedUp)
        btnTitle = findViewById(R.id.btnTitle)
        btnCloseMenu = findViewById(R.id.btnCloseMenu)
    }

    private fun setupSwipeController() {
        val density = resources.displayMetrics.density
        // ~9dp swipe threshold gives instant flick recognition while cleanly separating taps
        val thresholdPx = 9f * density

        swipeController = SwipeController(
            thresholdPx = thresholdPx,
            onDirectionChanged = { dirMask ->
                DiggerNative.nativeSetDirection(dirMask)
                gameView.updateActiveDirection(dirMask)
                // Swiping on Title or Paused screen immediately starts/resumes gameplay
                if (dirMask != DiggerNative.DIR_NONE &&
                    (currentPhase == DiggerNative.PHASE_TITLE || currentPhase == DiggerNative.PHASE_PAUSED)
                ) {
                    DiggerNative.nativePushKey(DiggerNative.AK_START, ' '.code)
                }
            },
            onSwipeFeedback = { dirMask, x, y ->
                gameView.showSwipeFeedback(dirMask, x, y)
            },
            onFirePress = { x, y ->
                when (currentPhase) {
                    DiggerNative.PHASE_TITLE, DiggerNative.PHASE_PAUSED -> {
                        gameView.showFireFeedback(x, y, true)
                        DiggerNative.nativePushKey(DiggerNative.AK_START, ' '.code)
                    }
                    DiggerNative.PHASE_PLAYING -> {
                        val ready = DiggerNative.nativeIsFireReady()
                        gameView.showFireFeedback(x, y, ready)
                        DiggerNative.nativeFirePulse()
                    }
                }
            }
        )

        gameView.swipeController = swipeController
        gameView.onPhasePolled = { phase ->
            runOnUiThread { onPhaseChanged(phase) }
        }
    }

    private fun setupMenuControls() {
        btnMenu.setOnClickListener {
            setMenuOpen(true)
        }
        btnCloseMenu.setOnClickListener {
            setMenuOpen(false)
        }
        menuOverlay.setOnClickListener {
            setMenuOpen(false)
        }

        btnStartPause.setOnClickListener {
            setMenuOpen(false)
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
                setMenuOpen(false)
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
            setMenuOpen(false)
            if (currentPhase == DiggerNative.PHASE_PLAYING || currentPhase == DiggerNative.PHASE_PAUSED) {
                swipeController.stopMovement()
                if (currentPhase == DiggerNative.PHASE_PAUSED) {
                    DiggerNative.nativePushKey(DiggerNative.AK_START, ' '.code)
                }
                DiggerNative.nativePushKey(DiggerNative.AK_EXIT, 27)
            }
        }
    }

    private fun setMenuOpen(open: Boolean) {
        menuOpen = open
        menuOverlay.visibility = if (open) View.VISIBLE else View.GONE
        btnMenu.visibility = if (open || currentPhase == DiggerNative.PHASE_INITIALS) View.GONE else View.VISIBLE
        if (open) {
            swipeController.stopMovement()
            musicOn = DiggerNative.nativeIsMusicOn()
            soundOn = DiggerNative.nativeIsSoundOn()
            refreshAudioChipLabels()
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
        val keyHeight = (34 * density).toInt()

        initialsRowsContainer.removeAllViews()
        for (row in rows) {
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (3 * density).toInt()
                }
            }
            for (ch in row) {
                val label = if (ch == '\b') "DEL" else ch.toString()
                val btn = Button(this).apply {
                    text = label
                    textSize = if (ch == '\b') 10f else 12f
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
                initialsKeypadContainer.visibility = View.GONE
                btnMenu.visibility = if (menuOpen) View.GONE else View.VISIBLE
            }
            DiggerNative.PHASE_PLAYING -> {
                btnStartPause.setText(R.string.btn_pause)
                btnMode.visibility = View.GONE
                btnTitle.visibility = View.VISIBLE
                initialsKeypadContainer.visibility = View.GONE
                btnMenu.visibility = if (menuOpen) View.GONE else View.VISIBLE
            }
            DiggerNative.PHASE_PAUSED -> {
                swipeController.stopMovement()
                btnStartPause.setText(R.string.btn_resume)
                btnMode.visibility = View.GONE
                btnTitle.visibility = View.VISIBLE
                initialsKeypadContainer.visibility = View.GONE
                btnMenu.visibility = if (menuOpen) View.GONE else View.VISIBLE
            }
            DiggerNative.PHASE_INITIALS -> {
                swipeController.stopMovement()
                setMenuOpen(false)
                initialsKeypadContainer.visibility = View.VISIBLE
                btnMenu.visibility = View.GONE
            }
        }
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

    // Physical keyboard / Bluetooth gamepad support in addition to fullscreen swipes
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
                if (menuOpen) {
                    setMenuOpen(false)
                    return true
                }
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
