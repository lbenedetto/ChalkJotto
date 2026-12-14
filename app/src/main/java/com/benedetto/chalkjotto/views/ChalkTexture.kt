package com.benedetto.chalkjotto.views

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.LruCache
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.math.floor

/**
 * Renders drawables with a chalk texture, sharing the results: the same drawable, size and parameters are rendered
 * once and reused by every view that asks. Rendering runs on two low-priority threads so a screen full of icons
 * cannot starve the UI thread. Call from the main thread only.
 */
object ChalkTexture {
    data class Params(
        val seed: Int = 42,
        val scale: Float = 10f,
        val octaves: Int = 6,
        val persistence: Float = 0.5f,
        val lacunarity: Float = 2.0f,
        /** How much the smooth Perlin trend counts against per-pixel grain, 0..1. */
        val trendWeight: Float = 0.7f,
        /** Alpha multiplier = clamp(mix * gain + bias, 0, maxFactor), where mix blends trend and grain. */
        val gain: Float = 3.75f,
        val bias: Float = -1.125f,
        val maxFactor: Float = 1.5f,
        /** Pixels over which alpha fades in from a transparent edge. */
        val erosion: Int = 4,
    )

    /** ConstantState identifies the drawable: Resources hands out the same one for the same resource. */
    private data class Key(val source: Drawable.ConstantState, val w: Int, val h: Int, val params: Params)

    private val cache = object : LruCache<Key, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 16).toInt().coerceIn(8 * 1024 * 1024, 32 * 1024 * 1024)
    ) {
        override fun sizeOf(key: Key, value: Bitmap) = value.byteCount
    }
    private val waiting = HashMap<Key, MutableList<(Bitmap) -> Unit>>()
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newFixedThreadPool(2) { task ->
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            task.run()
        }, "ChalkTexture").apply { isDaemon = true }
    }

    private fun keyFor(d: Drawable, w: Int, h: Int, params: Params): Key? =
        d.constantState?.let { Key(it, w, h, params) }

    /** The finished bitmap, if this drawable has already been rendered at this size. */
    fun peek(d: Drawable, w: Int, h: Int, params: Params = Params()): Bitmap? =
        keyFor(d, w, h, params)?.let { cache.get(it) }

    /**
     * Calls [onReady] with the chalk version of [d] at [w]x[h]: right away if it is cached, otherwise on the main
     * thread once it is rendered. Callers check for themselves whether they still want it.
     */
    fun request(resources: Resources, d: Drawable, w: Int, h: Int, params: Params, onReady: (Bitmap) -> Unit) {
        if (w <= 0 || h <= 0) return
        val key = keyFor(d, w, h, params) ?: return
        cache.get(key)?.let { onReady(it); return }
        waiting[key]?.let { it += onReady; return }
        waiting[key] = mutableListOf(onReady)
        val copy = key.source.newDrawable(resources).mutate()
        worker.execute {
            val bmp = render(copy, w, h, params)
            main.post {
                cache.put(key, bmp)
                waiting.remove(key)?.forEach { it(bmp) }
            }
        }
    }

    suspend fun await(resources: Resources, d: Drawable, w: Int, h: Int, params: Params = Params()): Bitmap? =
        suspendCancellableCoroutine { cont ->
            if (keyFor(d, w, h, params) == null || w <= 0 || h <= 0) {
                cont.resume(null)
            } else {
                request(resources, d, w, h, params) { if (cont.isActive) cont.resume(it) }
            }
        }

    private fun render(d: Drawable, w: Int, h: Int, p: Params): Bitmap {
        val bmp = createBitmap(w, h)
        val offCanvas = Canvas(bmp)
        d.setBounds(0, 0, w, h)
        d.draw(offCanvas)
        chalkify(bmp, p)
        return bmp
    }

    /** Textures [bmp] in place: grain and Perlin trend in its alpha, eroded towards transparent edges. Thread-safe. */
    fun chalkify(bmp: Bitmap, p: Params) {
        val w = bmp.width
        val h = bmp.height
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)

        // Edge erosion: find pixels near transparent boundaries
        val edgeDist = IntArray(w * h)
        val erosion = p.erosion.coerceAtLeast(1)
        val wm1 = w - 1
        val hm1 = h - 1
        // Forward pass
        var idx = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                if ((pixels[idx] ushr 24) == 0 || x == 0 || y == 0 || x == wm1 || y == hm1) {
                    edgeDist[idx] = 0
                } else {
                    edgeDist[idx] = minOf(erosion + 1, edgeDist[idx - 1] + 1, edgeDist[idx - w] + 1)
                }
                idx++
            }
        }
        // Backward pass
        idx = w * h - 1
        for (y in hm1 downTo 0) {
            for (x in wm1 downTo 0) {
                if (edgeDist[idx] != 0) {
                    if (x < wm1) edgeDist[idx] = minOf(edgeDist[idx], edgeDist[idx + 1] + 1)
                    if (y < hm1) edgeDist[idx] = minOf(edgeDist[idx], edgeDist[idx + w] + 1)
                }
                idx--
            }
        }

        val perm = buildPermutation(p.seed)
        val seedOffset = p.seed * 31.7f
        val invPixelScale = p.scale / maxOf(w, h)
        val invErosion = 1f / erosion
        val invMaxInt = 1f / Int.MAX_VALUE.toFloat()

        // Compute Perlin noise at reduced resolution, then bilinear interpolate
        val noiseStep = 4
        val nw = (w + noiseStep - 1) / noiseStep + 1
        val nh = (h + noiseStep - 1) / noiseStep + 1
        val noiseGrid = FloatArray(nw * nh)
        for (ny in 0 until nh) {
            val sy = ny * noiseStep
            val pyVal = sy * invPixelScale + seedOffset
            for (nx in 0 until nw) {
                val sx = nx * noiseStep
                val n = perlin2d(
                    sx * invPixelScale + seedOffset, pyVal,
                    p.octaves, p.persistence, p.lacunarity, perm
                )
                noiseGrid[ny * nw + nx] = (n + 1f) * 0.5f
            }
        }

        val invStep = 1f / noiseStep

        // Fast xorshift32 RNG
        var rngState = p.seed.toLong() * 2654435761L
        if (rngState == 0L) rngState = 1L
        var rngInt = rngState.toInt()
        if (rngInt == 0) rngInt = 1

        idx = 0
        for (y in 0 until h) {
            val gy = y * invStep
            val gy0 = gy.toInt().coerceAtMost(nh - 2)
            val fy = gy - gy0
            val rowOff0 = gy0 * nw
            val rowOff1 = rowOff0 + nw
            for (x in 0 until w) {
                val alpha = pixels[idx] ushr 24
                if (alpha == 0) {
                    idx++; continue
                }

                val gx = x * invStep
                val gx0 = gx.toInt().coerceAtMost(nw - 2)
                val fx = gx - gx0
                val trend = (lerp(
                    lerp(noiseGrid[rowOff0 + gx0], noiseGrid[rowOff0 + gx0 + 1], fx),
                    lerp(noiseGrid[rowOff1 + gx0], noiseGrid[rowOff1 + gx0 + 1], fx),
                    fy
                )).coerceIn(0f, 1f)

                // Xorshift32 for fast grain
                rngInt = rngInt xor (rngInt shl 13)
                rngInt = rngInt xor (rngInt shr 17)
                rngInt = rngInt xor (rngInt shl 5)
                val grain = (rngInt ushr 1).toFloat() * invMaxInt

                val combined = trend * p.trendWeight + grain * (1f - p.trendWeight)
                var factor = (combined * p.gain + p.bias).coerceIn(0f, p.maxFactor)

                val dist = edgeDist[idx]
                if (dist <= erosion) {
                    factor *= dist * invErosion
                }

                val newAlpha = minOf(255, (alpha * factor).toInt())
                pixels[idx] = (pixels[idx] and 0x00FFFFFF) or (newAlpha shl 24)
                idx++
            }
        }

        bmp.setPixels(pixels, 0, w, 0, 0, w, h)
    }

        private fun buildPermutation(seed: Int): IntArray {
            val p = IntArray(256) { it }
            val rng = java.util.Random(seed.toLong())
            for (i in 255 downTo 1) {
                val j = rng.nextInt(i + 1)
                val tmp = p[i]; p[i] = p[j]; p[j] = tmp
            }
            return IntArray(512) { p[it and 255] }
        }

        private fun fade(t: Float): Float = t * t * t * (t * (t * 6f - 15f) + 10f)

        private fun lerp(a: Float, b: Float, t: Float): Float = a + t * (b - a)

        private fun grad(hash: Int, x: Float, y: Float): Float {
            return when (hash and 3) {
                0 -> x + y
                1 -> -x + y
                2 -> x - y
                else -> -x - y
            }
        }

        private fun perlinNoise(x: Float, y: Float, perm: IntArray): Float {
            val floorX = floor(x)
            val floorY = floor(y)
            val xi = floorX.toInt() and 255
            val yi = floorY.toInt() and 255
            val xf = x - floorX
            val yf = y - floorY
            val u = fade(xf)
            val v = fade(yf)

            val pi = perm[xi]
            val pi1 = perm[xi + 1]
            val aa = perm[pi + yi]
            val ab = perm[pi + yi + 1]
            val ba = perm[pi1 + yi]
            val bb = perm[pi1 + yi + 1]

            return lerp(
                lerp(grad(aa, xf, yf), grad(ba, xf - 1f, yf), u),
                lerp(grad(ab, xf, yf - 1f), grad(bb, xf - 1f, yf - 1f), u),
                v
            )
        }

        private fun perlin2d(
            x: Float, y: Float,
            octaves: Int, persistence: Float, lacunarity: Float,
            perm: IntArray
        ): Float {
            var total = 0f
            var amplitude = 1f
            var frequency = 1f
            var maxAmplitude = 0f

            repeat(octaves) {
                total += perlinNoise(x * frequency, y * frequency, perm) * amplitude
                maxAmplitude += amplitude
                amplitude *= persistence
                frequency *= lacunarity
            }

            return total / maxAmplitude
        }
}
