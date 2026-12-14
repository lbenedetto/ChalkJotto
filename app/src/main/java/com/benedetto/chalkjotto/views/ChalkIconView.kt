package com.benedetto.chalkjotto.views

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatImageView
import com.benedetto.chalkjotto.R
import com.benedetto.chalkjotto.definitions.DataManager

class ChalkIconView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AppCompatImageView(context, attrs, defStyleAttr) {

    private val params: ChalkTexture.Params
    private var chalkBitmap: Bitmap? = null
    /** Identifies the latest request, so a slow render for an old size is ignored. */
    private var pendingRequest: Any? = null
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        context.theme.obtainStyledAttributes(attrs, R.styleable.ChalkIconView, 0, 0).apply {
            try {
                params = ChalkTexture.Params(
                    seed = getInt(R.styleable.ChalkIconView_chalkSeed, 42),
                    scale = getFloat(R.styleable.ChalkIconView_chalkScale, 10f),
                    octaves = getInt(R.styleable.ChalkIconView_chalkOctaves, 6),
                    persistence = getFloat(R.styleable.ChalkIconView_chalkPersistence, 0.5f),
                    lacunarity = getFloat(R.styleable.ChalkIconView_chalkLacunarity, 2.0f),
                )
            } finally {
                recycle()
            }
        }
        scaleType = ScaleType.FIT_CENTER
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        chalkBitmap = null
        requestChalk(w, h)
    }

    private fun requestChalk(w: Int, h: Int) {
        if (isInEditMode || DataManager.highContrastModeEnabled) return
        val d = drawable ?: return
        val request = Any()
        pendingRequest = request
        // A cached bitmap arrives synchronously, before the first draw, so revisited screens never flash
        ChalkTexture.request(resources, d, w - paddingLeft - paddingRight, h - paddingTop - paddingBottom, params) {
            if (pendingRequest !== request) return@request
            chalkBitmap = it
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val bmp = chalkBitmap
        if (bmp != null) {
            canvas.drawBitmap(bmp, paddingLeft.toFloat(), paddingTop.toFloat(), bitmapPaint)
        } else {
            super.onDraw(canvas)
        }
    }
}
