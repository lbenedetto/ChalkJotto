package com.benedetto.chalkjotto.definitions

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.benedetto.chalkjotto.R
import com.benedetto.chalkjotto.database.achievement.AchievementId
import com.benedetto.chalkjotto.views.ChalkTexture
import androidx.annotation.DrawableRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.platform.LocalResources
import android.graphics.drawable.Drawable
import android.util.LruCache
import android.util.TypedValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity

// difficulty color: 0=Normal(green), 1=Hard(orange), 2=Insane(red)
private val difficultyTierColor = mapOf(
    0 to R.color.colorLetterYes,
    1 to R.color.colorLetterMaybe,
    2 to R.color.colorLetterNo,
)

private val coloredTierLayers = listOf(
    R.drawable.achievement_t1,
    R.drawable.achievement_t2,
    R.drawable.achievement_t3,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AchievementCell(
    achievementId: AchievementId,
    difficulty: Int,
    length: Int,
    isUnlocked: Boolean,
    modifier: Modifier = Modifier,
    tier: Int = -1,
    onClick: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
) {
    val alpha = if (isUnlocked) 1f else 0.25f
    val clickModifier = if (onClick != null || onLongPress != null) {
        modifier.combinedClickable(onClick = { onClick?.invoke() }, onLongClick = onLongPress)
    } else modifier
    Box(
        modifier = clickModifier,
        contentAlignment = Alignment.Center
    ) {
        // Background
        Image(
            painter = rememberScribblePainter(),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize()
        )
        // Base achievement image
        val iconScale = Modifier.fillMaxSize(0.90f)
        val baseIcon = if (isUnlocked) achievementId.baseDrawable else R.drawable.achievement_unknown
        Image(
            painter = cachedPainter(baseIcon),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            alpha = alpha,
            modifier = iconScale
        )

        if (achievementId.isUnique || !isUnlocked) return@Box
        // Colored tier layers: length 5 → t1, length 6 → t1+t2, length 7 → t1+t2+t3
        val numColoredTiers = (length - 3).coerceIn(1, 3)
        val tierColor = difficultyTierColor[difficulty]?.let { colorResource(it) } ?: Color.Unspecified
        for (i in 0 until numColoredTiers) {
            Image(
                painter = cachedPainter(coloredTierLayers[i]),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                colorFilter = ColorFilter.tint(tierColor),
                alpha = alpha,
                modifier = iconScale
            )
        }
        if (length == 7) {
            // Top cap layer (t4)
            Image(
                painter = cachedPainter(R.drawable.achievement_t4),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                alpha = alpha,
                modifier = iconScale
            )
        }
        if (tier >= 0) {
            ChalkStars(
                count = tier + 1,
                starSize = 10.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 5.dp)
            )
        }
    }
}

@Composable
private fun rememberScribblePainter(): Painter {
    val context = LocalContext.current
    return remember(context) {
        val background = TypedValue().also { context.theme.resolveAttribute(R.attr.chalkKeyWhite, it, true) }
        ScribblePainter(AppCompatResources.getDrawable(context, background.resourceId)!!)
    }
}

private class ScribblePainter(private val drawable: Drawable) : Painter() {
    override val intrinsicSize = Size.Unspecified

    override fun DrawScope.onDraw() {
        drawable.setBounds(0, 0, size.width.roundToInt(), size.height.roundToInt())
        drawIntoCanvas { drawable.draw(it.nativeCanvas) }
    }
}

/** painterResource decodes per call site; decode each raster once and share it. */
private val bitmapCache = object : LruCache<Int, ImageBitmap>(16 * 1024 * 1024) {
    override fun sizeOf(key: Int, value: ImageBitmap) = value.width * value.height * 4
}

@Composable
private fun cachedPainter(@DrawableRes id: Int): Painter {
    val resources = LocalResources.current
    return remember(id) {
        val bitmap = bitmapCache.get(id) ?: ImageBitmap.imageResource(resources, id).also { bitmapCache.put(id, it) }
        BitmapPainter(bitmap)
    }
}

@Composable
fun ChalkStars(count: Int, starSize: Dp, modifier: Modifier = Modifier) {
    val star = rememberChalkPainter(R.drawable.star_24px, starSize)
    Row(modifier = modifier, horizontalArrangement = Arrangement.Center) {
        repeat(count) {
            Image(painter = star, contentDescription = null, modifier = Modifier.size(starSize))
        }
    }
}

/** [id] drawn as chalk at [size], from the cache [ChalkTexture] shares with every ChalkIconView. */
@Composable
private fun rememberChalkPainter(@DrawableRes id: Int, size: Dp): Painter {
    val plain = painterResource(id)
    if (DataManager.highContrastModeEnabled) return plain
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val drawable = remember(id) { AppCompatResources.getDrawable(context, id) } ?: return plain
    val chalk by produceState(remember(drawable, px) { ChalkTexture.peek(drawable, px, px) }, drawable, px) {
        if (value == null) value = ChalkTexture.await(context.resources, drawable, px, px)
    }
    return remember(chalk) { chalk?.let { BitmapPainter(it.asImageBitmap()) } } ?: plain
}