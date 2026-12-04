package com.agentshelf.app.ui

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalDensity
import com.agentshelf.app.R
import com.agentshelf.app.model.StudioImageSources
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun StudioImage(
    sourceId: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier) {
        val requestedWidth = if (constraints.hasBoundedWidth) {
            with(density) { maxWidth.roundToPx() }.coerceIn(1, MAX_DECODE_EDGE_PX)
        } else {
            DEFAULT_DECODE_EDGE_PX
        }
        val requestedHeight = if (constraints.hasBoundedHeight) {
            with(density) { maxHeight.roundToPx() }.coerceIn(1, MAX_DECODE_EDGE_PX)
        } else {
            DEFAULT_DECODE_EDGE_PX
        }
        val drawableId = studioDrawable(sourceId)
        val bitmap by produceState<Bitmap?>(
            initialValue = null,
            key1 = drawableId,
            key2 = requestedWidth,
            key3 = requestedHeight,
        ) {
            value = withContext(Dispatchers.IO) {
                decodeStudioBitmap(
                    resources = resources,
                    drawableId = drawableId,
                    requestedWidth = requestedWidth,
                    requestedHeight = requestedHeight,
                )
            }
        }

        val decoded = bitmap
        if (decoded == null) {
            androidx.compose.foundation.layout.Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        } else {
            Image(
                bitmap = decoded.asImageBitmap(),
                contentDescription = description.takeIf { it.isNotBlank() },
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

/**
 * Chooses one of the bundled studio photographs from a mini-app title.
 * Exact subject words win; an unknown title falls back deterministically.
 */
fun studioCover(title: String): String {
    val normalized = title.trim().lowercase(Locale.ROOT)
    val words = WORD_PATTERN.findAll(normalized).map { it.value }.toSet()
    fun score(vararg terms: String): Int = terms.sumOf { term ->
        when {
            term in words -> 4
            words.any { it.startsWith(term) } -> 3
            normalized.contains(term) -> 1
            else -> 0
        }
    }

    val matches = listOf(
        StudioImageSources.STADIUM to score(
            "football", "soccer", "stadium", "match", "league", "score", "team", "cup", "training",
        ),
        StudioImageSources.BOTANICAL to score(
            "garden", "plant", "flower", "botanical", "greenhouse", "nature", "bloom", "herb",
        ),
        StudioImageSources.NEWSROOM to score(
            "news", "headline", "press", "media", "briefing", "story",
        ),
        StudioImageSources.MOUNTAINS to score(
            "travel", "trip", "journey", "mountain", "hike", "trail", "outdoor", "adventure",
        ),
        StudioImageSources.OCEAN to score(
            "ocean", "sea", "beach", "coast", "sail", "surf", "marine", "water",
        ),
        StudioImageSources.CITY to score(
            "city", "urban", "street", "architecture", "art", "gallery", "museum", "design",
            "poster", "illustration",
        ),
        StudioImageSources.LIBRARY to score(
            "book", "books", "library", "reading", "read", "shelf", "poetry", "writer",
        ),
        StudioImageSources.KITCHEN to score(
            "food", "recipe", "cook", "kitchen", "meal", "restaurant", "coffee", "bake",
        ),
        StudioImageSources.SPACE to score(
            "space", "astronomy", "planet", "star", "rocket", "orbit", "science", "cosmos",
        ),
    )
    val best = matches.maxByOrNull { it.second }
    if (best != null && best.second > 0) return best.first
    return StudioImageSources.all[Math.floorMod(normalized.hashCode(), StudioImageSources.all.size)]
}

internal fun calculateStudioSampleSize(
    width: Int,
    height: Int,
    requestedWidth: Int,
    requestedHeight: Int,
): Int {
    var sample = 1
    var candidateWidth = width
    var candidateHeight = height
    while (
        candidateWidth / 2 >= requestedWidth.coerceAtLeast(1) &&
        candidateHeight / 2 >= requestedHeight.coerceAtLeast(1)
    ) {
        sample *= 2
        candidateWidth /= 2
        candidateHeight /= 2
    }
    return sample
}

private fun decodeStudioBitmap(
    resources: Resources,
    drawableId: Int,
    requestedWidth: Int,
    requestedHeight: Int,
): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeResource(resources, drawableId, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    val options = BitmapFactory.Options().apply {
        inSampleSize = calculateStudioSampleSize(
            width = bounds.outWidth,
            height = bounds.outHeight,
            requestedWidth = requestedWidth,
            requestedHeight = requestedHeight,
        )
        inPreferredConfig = Bitmap.Config.RGB_565
        inScaled = false
    }
    val key = drawableId to options.inSampleSize
    photoCache.get(key)?.let { return it }
    val bitmap = BitmapFactory.decodeResource(resources, drawableId, options) ?: return null
    if (bitmap.byteCount <= MAX_DECODED_BYTES) {
        photoCache.put(key, bitmap)
        return bitmap
    }
    bitmap.recycle()
    return null
}

private fun studioDrawable(sourceId: String): Int {
    val normalized = if (StudioImageSources.isSupported(sourceId)) sourceId else studioCover(sourceId)
    return when (normalized) {
        StudioImageSources.STADIUM -> R.drawable.studio_stadium
        StudioImageSources.BOTANICAL -> R.drawable.studio_botanical
        StudioImageSources.NEWSROOM -> R.drawable.studio_newsroom
        StudioImageSources.MOUNTAINS -> R.drawable.studio_mountains
        StudioImageSources.OCEAN -> R.drawable.studio_ocean
        StudioImageSources.CITY -> R.drawable.studio_city
        StudioImageSources.LIBRARY -> R.drawable.studio_library
        StudioImageSources.KITCHEN -> R.drawable.studio_kitchen
        StudioImageSources.SPACE -> R.drawable.studio_space
        else -> R.drawable.studio_library
    }
}

private val WORD_PATTERN = Regex("[a-z0-9]+")
private const val DEFAULT_DECODE_EDGE_PX = 1_024
private const val MAX_DECODE_EDGE_PX = 1_600
private const val MAX_DECODED_BYTES = 6 * 1_024 * 1_024


private val photoCache by lazy {
    object : android.util.LruCache<Pair<Int, Int>, Bitmap>(4 * 1024 * 1024) {
        override fun sizeOf(key: Pair<Int, Int>, value: Bitmap): Int = value.byteCount
    }
}
