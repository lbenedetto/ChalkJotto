package com.benedetto.chalkjotto.definitions

import android.view.MotionEvent
import android.view.View
import com.benedetto.chalkjotto.definitions.Sound.penClickDownSound
import com.benedetto.chalkjotto.definitions.Sound.penClickUpSound

object PenClickOnTouch : View.OnTouchListener {
    private var isPressed = false

    override fun onTouch(v: View?, event: MotionEvent?): Boolean {
        v!!
        event!!
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isPressed = true
                penClickDownSound()
            }

            MotionEvent.ACTION_MOVE -> if (!event.isInside(v)) release()

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> release()
        }
        return false
    }

    private fun release() {
        if (!isPressed) return
        isPressed = false
        penClickUpSound()
    }
}
