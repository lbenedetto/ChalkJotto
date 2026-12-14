package com.benedetto.chalkjotto.definitions

import android.view.MotionEvent
import android.view.View

fun MotionEvent.isInside(v: View) = x in 0f..v.width.toFloat() && y in 0f..v.height.toFloat()

object ScaleOnTouch : View.OnTouchListener {
    override fun onTouch(v: View?, event: MotionEvent?): Boolean {
        v!!
        event!!
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                v.scaleX = .9f
                v.scaleY = .9f
            }

            MotionEvent.ACTION_MOVE -> if (!event.isInside(v)) reset(v)

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> reset(v)
        }
        return false
    }

    private fun reset(v: View) {
        v.scaleX = 1f
        v.scaleY = 1f
    }
}
