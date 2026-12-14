package com.benedetto.chalkjotto.views

import android.content.Context
import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.concurrent.Executors

/** Rendered chalk bitmaps persisted as raw pixels, so they load without decoding. */
object ChalkDiskCache {
    private var dir: File? = null
    private val writer = Executors.newSingleThreadExecutor { task ->
        Thread({
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
            task.run()
        }, "ChalkDiskCache").apply { isDaemon = true }
    }

    /** Call before anything draws. Files from other [version]s are deleted. */
    @Synchronized
    fun init(context: Context, version: Int) {
        if (dir != null) return
        val root = File(context.cacheDir, "chalk")
        val current = File(root, "v$version")
        dir = current
        writer.execute {
            current.mkdirs()
            root.listFiles()?.filter { it != current }?.forEach { it.deleteRecursively() }
        }
    }

    /** A file name for [description], which must capture everything that affects the pixels. */
    fun name(description: String): String =
        MessageDigest.getInstance("SHA-1").digest(description.toByteArray()).joinToString("") { "%02x".format(it) }

    /** The bitmap saved under [name] at [w]x[h], or null. Any thread. */
    fun read(name: String, w: Int, h: Int): Bitmap? {
        val f = File(dir ?: return null, name)
        val bytes = try {
            f.readBytes()
        } catch (_: Exception) {
            return null
        }
        if (bytes.size != w * h * 4) return null
        return createBitmap(w, h).apply { copyPixelsFromBuffer(ByteBuffer.wrap(bytes)) }
    }

    /** Saves [bmp] under [name] in the background. [bmp] must not change afterwards. */
    fun write(name: String, bmp: Bitmap) {
        val d = dir ?: return
        writer.execute {
            val buf = ByteBuffer.allocate(bmp.byteCount)
            bmp.copyPixelsToBuffer(buf)
            // Written aside and renamed, so a read never sees half a file
            val tmp = File(d, "$name.tmp")
            try {
                tmp.writeBytes(buf.array())
                tmp.renameTo(File(d, name))
            } catch (_: Exception) {
                tmp.delete()
            }
        }
    }
}
