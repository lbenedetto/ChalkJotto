package com.benedetto.chalkjotto.views

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Shader
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatTextView
import com.benedetto.chalkjotto.definitions.DataManager
import java.util.Random

/** A TextView that can draw its text through an alpha speckle shader, to look like chalk. */
class ChalkTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = android.R.attr.textViewStyle,
) : AppCompatTextView(context, attrs, defStyleAttr) {

    var chalk = false
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        val shader = if (chalk && !isInEditMode && !DataManager.highContrastModeEnabled) Grain.shader else null
        if (paint.shader !== shader) paint.shader = shader
        super.onDraw(canvas)
    }

    private object Grain {
        /** Each pixel keeps between [MIN_KEEP] and all of its alpha: some speckle, never holes. */
        private const val MIN_KEEP = 0.35f
        private const val SIZE = 128

        val shader = BitmapShader(tile(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)

        private fun tile(): Bitmap {
            val rng = Random(1234)
            val pixels = IntArray(SIZE * SIZE) {
                val r = rng.nextFloat()
                val keep = 1f - (1f - MIN_KEEP) * r * r
                (keep * 255).toInt() shl 24
            }
            // Alpha-only, so the shader modulates the text colour instead of replacing it
            return Bitmap.createBitmap(pixels, SIZE, SIZE, Bitmap.Config.ARGB_8888).extractAlpha()
        }
    }
}
