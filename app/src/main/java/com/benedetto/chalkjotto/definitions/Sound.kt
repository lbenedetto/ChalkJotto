package com.benedetto.chalkjotto.definitions

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.benedetto.chalkjotto.R

object Sound {
    /** SoundPool decodes the clips up front and can overlap them, so rapid taps neither lag nor go silent. */
    private var pool: SoundPool? = null
    private var penClick = 0
    private var penClickUp = 0
    private var penClickDown = 0
    private var tap = 0
    private var Vibrator: Vibrator? = null
    private var initialized = false

    fun init(context: Context) {
        if (initialized) {
            return
        }

        val pool = SoundPool.Builder()
            .setMaxStreams(4)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
        val app = context.applicationContext
        penClick = pool.load(app, R.raw.pen_click, 1)
        penClickUp = pool.load(app, R.raw.pen_click_up, 1)
        penClickDown = pool.load(app, R.raw.pen_click_down, 1)
        tap = pool.load(app, R.raw.tap, 1)
        this.pool = pool
        Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager =
                context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        initialized = true
    }

    fun penClickSound() {
        playSound(penClick)
    }

    fun penClickDownSound() {
        playSound(penClickDown)
    }

    fun penClickUpSound() {
        playSound(penClickUp)
    }

    fun tapSound() {
        playSound(tap, volume = .5f)
    }

    private fun playSound(sound: Int, volume: Float = 1f) {
        if (shouldPlaySound()) {
            pool?.play(sound, volume, volume, 1, 0, 1f)
        }
    }

    private fun shouldPlaySound(): Boolean {
        return DataManager.soundEnabled && initialized
    }

    fun vibrate() {
        if (!DataManager.vibrationEnabled || !initialized) {
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Vibrator?.vibrate(VibrationEffect.createOneShot(25, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            Vibrator?.vibrate(25)
        }

    }
}