package com.benedetto.chalkjotto.views

import android.content.res.ColorStateList
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.CornerPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.AttributeSet
import android.util.LruCache
import androidx.core.graphics.createBitmap
import com.benedetto.chalkjotto.R
import org.xmlpull.v1.XmlPullParser
import java.util.Random
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Hand-scribbled chalk button background: a wobbly outline over a fill of diagonal pen strokes, with an optional drop
 * shadow. Rendered once per shape, size and colours into a shared bitmap. Single-coloured states render white and are
 * tinted, so all key colours share renders.
 */
class ScribbleDrawable private constructor(private var state: State) : Drawable() {
    constructor() : this(State())

    companion object {
        /** Fine per-pixel speckle, roughly uniform 0-2x around the drawn alpha. */
        val CHALK = ChalkTexture.Params(trendWeight = 0.15f, gain = 2f, bias = 0f, maxFactor = 2.2f, erosion = 2)
        private const val WHITE = 0xFFFFFFFF.toInt()

        /** Shapes buttons rotate through; each is a separate render per size. */
        private const val VARIANTS = 4
        private var nextVariant = 0

        private data class Key(val state: State, val w: Int, val h: Int)

        /** Main thread only. */
        private val cache = object : LruCache<Key, Bitmap>(16 * 1024 * 1024) {
            override fun sizeOf(key: Key, value: Bitmap) = value.byteCount
        }

        private val main = Handler(Looper.getMainLooper())
        private val worker = Executors.newSingleThreadExecutor { task ->
            Thread({
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
                task.run()
            }, "ScribblePrewarm").apply { isDaemon = true }
        }
        /** Renders under way on [worker], so asking twice doesn't render twice. */
        private val pending = HashSet<Key>()

        /**
         * Renders every shape variant of [drawable] at each of [sizes] in the background, so that views drawing it at
         * those sizes later find it ready. Does nothing for anything but a ScribbleDrawable (as in high contrast,
         * whose keys are plain colours). Main thread only.
         */
        fun prewarm(drawable: Drawable?, sizes: Collection<Pair<Int, Int>>) {
            val base = (drawable as? ScribbleDrawable)?.renderState ?: return
            for ((w, h) in sizes) {
                if (w <= 0 || h <= 0) continue
                for (v in 0 until VARIANTS) {
                    val key = Key(base.copy(seed = base.baseSeed + v), w, h)
                    if (cache.get(key) != null || !pending.add(key)) continue
                    worker.execute {
                        val bmp = load(key)
                        main.post {
                            pending.remove(key)
                            if (cache.get(key) == null) cache.put(key, bmp)
                        }
                    }
                }
            }
        }

        /**
         * Bump whenever a change to the drawing code or [CHALK] changes the pixels, so the disk cache drops renders
         * made the old way.
         */
        const val RENDER_VERSION = 1

        /** From disk if this was rendered before, at any launch; otherwise rendered now and saved. Any thread. */
        private fun load(key: Key): Bitmap {
            val density = Resources.getSystem().displayMetrics.density
            val name = ChalkDiskCache.name("scribble|$density|${key.state}|${key.w}x${key.h}")
            return ChalkDiskCache.read(name, key.w, key.h)
                ?: render(key.state, key.w, key.h).also { ChalkDiskCache.write(name, it) }
        }

        /** Draws [s] at [w]x[h] into a new bitmap and chalk-textures it. A few milliseconds for a key. */
        private fun render(s: State, w: Int, h: Int): Bitmap {
            val d = Resources.getSystem().displayMetrics.density
            val wf = w.toFloat()
            val hf = h.toFloat()
            val shape = Path()
            val shadow = Path()
            buildShape(s, wf, hf, d, shape, shadow)
            val outline = s.outlineDp * d
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val clear = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)

            // Fill: crisp strokes, softened together in one pass (the overlaps are faint, so blurring the sum looks like
            // blurring each stroke), then cut to the shape
            val fill = createBitmap(w, h)
            val fillCanvas = Canvas(fill)
            drawScribble(fillCanvas, s, wf, hf, d)
            // BlurMaskFilter's sigma for a radius of a quarter of the average pen, as two box passes
            val sigma = 0.57735f * ((s.penMinDp + s.penMaxDp) / 2f * d * 0.25f) + 0.5f
            val box = max(1, ((kotlin.math.sqrt(1f + 6f * sigma * sigma) - 1f) / 2f).roundToInt())
            blurAlpha(fill, s.fillColor, box)
            // Clear everything outside the shape. DST_IN with the shape itself would do nothing: a draw only touches
            // pixels its geometry covers, so it has to be the inverse of the shape that clears
            val outside = Path(shape).apply { fillType = Path.FillType.INVERSE_WINDING }
            paint.style = Paint.Style.FILL
            paint.color = Color.BLACK
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            fillCanvas.drawPath(outside, paint)

            val out = createBitmap(w, h)
            val canvas = Canvas(out)
            // Drop shadow, then clear the button's whole area so it only shows outside the outline
            if (s.shadowOffsetDp > 0f) {
                paint.xfermode = null
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = outline
                paint.color = s.shadowColor
                paint.alpha = s.shadowAlpha
                canvas.drawPath(shadow, paint)
                paint.xfermode = clear
                paint.alpha = 255
                paint.style = Paint.Style.FILL_AND_STROKE
                canvas.drawPath(shape, paint)
            }
            canvas.drawBitmap(fill, 0f, 0f, null)
            fill.recycle()

            // Outline: clear the fill beneath it first so their alphas don't stack, then draw it
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = outline
            paint.xfermode = clear
            paint.alpha = 255
            canvas.drawPath(shape, paint)
            paint.xfermode = null
            paint.color = s.outlineColor
            paint.alpha = s.outlineAlpha
            canvas.drawPath(shape, paint)

            ChalkTexture.chalkify(out, CHALK)
            return out
        }

        /** Box-blurs [bmp]'s alpha twice with [r] (close to a gaussian), and paints every pixel [colour]. */
        private fun blurAlpha(bmp: Bitmap, colour: Int, r: Int) {
            val w = bmp.width
            val h = bmp.height
            val px = IntArray(w * h)
            bmp.getPixels(px, 0, w, 0, 0, w, h)
            var a = IntArray(w * h) { px[it] ushr 24 }
            var t = IntArray(w * h)
            val div = 2 * r + 1
            repeat(2) {
                // Horizontal, edges clamped
                for (y in 0 until h) {
                    val row = y * w
                    var sum = 0
                    for (i in -r..r) sum += a[row + i.coerceIn(0, w - 1)]
                    for (x in 0 until w) {
                        t[row + x] = sum / div
                        sum += a[row + min(x + r + 1, w - 1)] - a[row + max(x - r, 0)]
                    }
                }
                // Vertical
                for (x in 0 until w) {
                    var sum = 0
                    for (i in -r..r) sum += t[i.coerceIn(0, h - 1) * w + x]
                    for (y in 0 until h) {
                        a[y * w + x] = sum / div
                        sum += t[min(y + r + 1, h - 1) * w + x] - t[max(y - r, 0) * w + x]
                    }
                }
            }
            val rgb = colour and 0x00FFFFFF
            for (i in px.indices) px[i] = (a[i] shl 24) or rgb
            bmp.setPixels(px, 0, w, 0, 0, w, h)
        }

        /**
         * A rectangle as drawn by hand: each corner lands a little off where it should, the sides between them bow
         * gently, and the corners are rounded. Room is left at the right and bottom for the shadow.
         */
        private fun buildShape(s: State, w: Float, h: Float, d: Float, shape: Path, shadow: Path) {
            val rng = Random(s.seed.toLong() * 31 + 1)
            val inset = (s.marginDp + s.outlineDp / 2 + s.cornerJitterDp) * d
            val far = inset + s.shadowOffsetDp * d
            fun jitter() = (rng.nextFloat() * 2f - 1f) * s.cornerJitterDp * d
            val corners = listOf(
                inset + jitter() to inset + jitter(),
                w - far + jitter() to inset + jitter(),
                w - far + jitter() to h - far + jitter(),
                inset + jitter() to h - far + jitter(),
            )
            val raw = Path()
            val step = 4f * d
            for (i in 0 until 4) {
                val (ax, ay) = corners[i]
                val (bx, by) = corners[(i + 1) % 4]
                val dx = bx - ax; val dy = by - ay
                val len = hypot(dx, dy)
                // Unit normal, and a wobble of one or two gentle waves along the side
                val nx = -dy / len; val ny = dx / len
                val waves = 0.5f + rng.nextFloat() * 1.5f
                val phase = rng.nextFloat() * 2f * PI.toFloat()
                val amp = s.wobbleDp * d * (0.5f + rng.nextFloat() * 0.5f)
                val n = max(2, (len / step).toInt())
                if (i == 0) raw.moveTo(ax, ay)
                for (k in 1..n) {
                    val t = k.toFloat() / n
                    // Zero at both corners so the sides meet
                    val off = amp * sin(t * waves * 2f * PI.toFloat() + phase) * sin(t * PI.toFloat())
                    raw.lineTo(ax + dx * t + nx * off, ay + dy * t + ny * off)
                }
            }
            raw.close()
            val cornerPaint = Paint().apply {
                style = Paint.Style.FILL
                pathEffect = CornerPathEffect(s.cornerDp * d)
            }
            cornerPaint.getFillPath(raw, shape)
            shape.offset(s.shadowOffsetDp * d, s.shadowOffsetDp * d, shadow)
        }

        /**
         * The fill as pen strokes running lower left to upper right, each drawn over the last at low alpha. They mostly
         * overlap, which builds up density; where two happen to land further apart than the pen is wide, the board shows
         * through. The angle drifts slightly across the button the way a hand turns, and each stroke strays a little more.
         */
        private fun drawScribble(canvas: Canvas, s: State, w: Float, h: Float, d: Float) {
            val rng = Random(s.seed.toLong())
            val midY = h / 2
            val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                color = s.fillColor
            }
            // Where each stroke crosses the middle row; far enough either side to catch strokes that only clip a corner
            var x = -h - s.penMaxDp * d
            var drift = (rng.nextFloat() * 2f - 1f) * s.angleDriftDeg
            while (x < w + h + s.penMaxDp * d) {
                drift = (drift + rng.nextGaussian().toFloat() * s.angleStepDeg).coerceIn(-s.angleDriftDeg, s.angleDriftDeg)
                val angle = (45f + drift + (rng.nextFloat() * 2f - 1f) * s.angleJitterDeg) * (PI.toFloat() / 180f)
                val dx = cos(angle)
                val dy = -sin(angle)
                val width = (s.penMinDp + rng.nextFloat() * (s.penMaxDp - s.penMinDp)) * d
                val pressure = 0.75f + 0.5f * rng.nextFloat()
                // Sometimes the pen turns before reaching the edge
                val from = if (rng.nextFloat() < s.shortChance) rng.nextFloat() * s.shortMax else 0f
                val to = if (rng.nextFloat() < s.shortChance) 1f - rng.nextFloat() * s.shortMax else 1f
                val span = clipToRect(x, midY, dx, dy, w, h)
                if (span != null) {
                    val (t0, t1) = span
                    val a = t0 + (t1 - t0) * from
                    val b = t0 + (t1 - t0) * to
                    pen.strokeWidth = width
                    pen.alpha = (s.strokeAlpha * pressure).toInt().coerceIn(0, 255)
                    canvas.drawLine(x + dx * a, midY + dy * a, x + dx * b, midY + dy * b, pen)
                }
                x += (s.spacingMinDp + rng.nextFloat() * (s.spacingMaxDp - s.spacingMinDp)) * d
            }
        }

        /** The range of t for which (x, y) + t(dx, dy) lies within 0..w, 0..h, or null if the line misses it. */
        private fun clipToRect(x: Float, y: Float, dx: Float, dy: Float, w: Float, h: Float): Pair<Float, Float>? {
            var t0 = Float.NEGATIVE_INFINITY
            var t1 = Float.POSITIVE_INFINITY
            fun clip(p: Float, dp: Float, max: Float): Boolean {
                if (dp == 0f) return p in 0f..max
                val a = (0f - p) / dp
                val b = (max - p) / dp
                t0 = max(t0, min(a, b))
                t1 = min(t1, max(a, b))
                return true
            }
            if (!clip(x, dx, w) || !clip(y, dy, h) || t0 >= t1) return null
            return t0 to t1
        }
    }

    private var tint: ColorStateList? = null
    private var tintMode = PorterDuff.Mode.SRC_IN
    private var externalFilter: ColorFilter? = null
    private var tintFilter: ColorFilter? = null
    private var alphaValue = 255

    /** A single-coloured state renders white and is coloured by this, unless a tint or filter overrides it. */
    private var colourFilter: ColorFilter? = null
    private var renderState = state

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var bitmap: Bitmap? = null

    init {
        updateRenderState()
    }

    override fun inflate(r: Resources, parser: XmlPullParser, attrs: AttributeSet, theme: Resources.Theme?) {
        super.inflate(r, parser, attrs, theme)
        val a = theme?.obtainStyledAttributes(attrs, R.styleable.ScribbleDrawable, 0, 0)
            ?: r.obtainAttributes(attrs, R.styleable.ScribbleDrawable)
        try {
            val d = r.displayMetrics.density
            val s = state
            state = s.copy(
                fillColor = a.getColor(R.styleable.ScribbleDrawable_fillColor, s.fillColor),
                outlineColor = a.getColor(R.styleable.ScribbleDrawable_outlineColor, s.outlineColor),
                shadowColor = a.getColor(R.styleable.ScribbleDrawable_shadowColor, s.shadowColor),
                fillAlpha = a.getInt(R.styleable.ScribbleDrawable_fillAlpha, s.fillAlpha),
                outlineAlpha = a.getInt(R.styleable.ScribbleDrawable_outlineAlpha, s.outlineAlpha),
                shadowAlpha = a.getInt(R.styleable.ScribbleDrawable_shadowAlpha, s.shadowAlpha),
                outlineDp = a.getDimension(R.styleable.ScribbleDrawable_outlineWidth, s.outlineDp * d) / d,
                shadowOffsetDp = a.getDimension(R.styleable.ScribbleDrawable_shadowOffset, s.shadowOffsetDp * d) / d,
            )
        } finally {
            a.recycle()
        }
        updateRenderState()
    }

    private fun updateRenderState() {
        val s = state
        val single = s.fillColor == s.outlineColor && (s.shadowOffsetDp <= 0f || s.shadowColor == s.fillColor)
        if (single && s.fillColor != WHITE) {
            renderState = s.copy(fillColor = WHITE, outlineColor = WHITE, shadowColor = WHITE)
            colourFilter = PorterDuffColorFilter(s.fillColor or 0xFF000000.toInt(), PorterDuff.Mode.SRC_IN)
        } else {
            renderState = s
            colourFilter = null
        }
        bitmap = null
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        val w = b.width()
        val h = b.height()
        val bmp = bitmap?.takeIf { it.width == w && it.height == h }
            ?: Key(renderState, w, h).let { key ->
                cache.get(key) ?: load(key).also { cache.put(key, it) }
            }.also { bitmap = it }
        bitmapPaint.colorFilter = externalFilter ?: tintFilter ?: colourFilter
        bitmapPaint.alpha = alphaValue
        canvas.drawBitmap(bmp, b.left.toFloat(), b.top.toFloat(), bitmapPaint)
    }

    override fun setAlpha(alpha: Int) {
        if (alphaValue == alpha) return
        alphaValue = alpha
        invalidateSelf()
    }

    override fun getAlpha() = alphaValue

    override fun setColorFilter(colorFilter: ColorFilter?) {
        externalFilter = colorFilter
        invalidateSelf()
    }

    override fun setTintList(tint: ColorStateList?) {
        this.tint = tint
        updateTint()
    }

    override fun setTintMode(tintMode: PorterDuff.Mode?) {
        this.tintMode = tintMode ?: PorterDuff.Mode.SRC_IN
        updateTint()
    }

    override fun isStateful() = tint?.isStateful == true

    override fun onStateChange(state: IntArray): Boolean = updateTint()

    private fun updateTint(): Boolean {
        val t = tint
        tintFilter = t?.let { PorterDuffColorFilter(it.getColorForState(getState(), it.defaultColor), tintMode) }
        invalidateSelf()
        return true
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT

    override fun getConstantState(): ConstantState = state

    /** Tint, alpha and the bitmap live on the drawable, so mutating needs no copy of the shared state. */
    override fun mutate() = this

    private data class State(
        val seed: Int = 7,
        /** The seed the variants count up from; seed is the one this drawable draws with. */
        val baseSeed: Int = seed,
        val fillColor: Int = WHITE,
        val outlineColor: Int = WHITE,
        val shadowColor: Int = WHITE,
        /** Transparent border outside the outline, as in the scans */
        val marginDp: Float = 1f,
        val outlineDp: Float = 2.5f,
        val cornerDp: Float = 6f,
        /** How far each corner may land from where it belongs */
        val cornerJitterDp: Float = 1f,
        /** How far the sides bow in or out between corners */
        val wobbleDp: Float = 0.6f,
        val outlineAlpha: Int = 80,
        /** Overall fill strength; each stroke is drawn a little lighter so the overlaps build up to about this */
        val fillAlpha: Int = 38,
        /** 0 for no drop shadow */
        val shadowOffsetDp: Float = 0f,
        val shadowAlpha: Int = 85,
        /** Pen width range; strokes mostly overlap, so this against the spacing decides how gappy the fill is */
        val penMinDp: Float = 3f,
        val penMaxDp: Float = 5f,
        /** Gap between neighbouring strokes, measured along the middle of the button */
        val spacingMinDp: Float = 2f,
        val spacingMaxDp: Float = 5.5f,
        /** How often, and by how much of its length, a stroke stops short of an edge */
        val shortChance: Float = 0.3f,
        val shortMax: Float = 0.2f,
        /** How far the scribbling angle may wander from 45 degrees across the button */
        val angleDriftDeg: Float = 4f,
        /** How much that angle moves from one stroke to the next (standard deviation) */
        val angleStepDeg: Float = 1.2f,
        /** How far a single stroke strays from the drifting angle */
        val angleJitterDeg: Float = 1.5f,
    ) : ConstantState() {
        val strokeAlpha get() = fillAlpha * 0.8f

        /** Each new background takes the next shape in turn, so buttons side by side are drawn differently. */
        override fun newDrawable(): Drawable {
            nextVariant = (nextVariant + 1) % VARIANTS
            return ScribbleDrawable(copy(seed = baseSeed + nextVariant))
        }
        override fun getChangingConfigurations() = 0
    }
}

