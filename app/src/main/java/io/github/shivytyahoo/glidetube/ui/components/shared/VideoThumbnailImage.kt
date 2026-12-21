package io.github.shivytyahoo.glidetube.ui.components.shared

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import io.github.shivytyahoo.glidetube.data.local.ThumbnailQuality
import io.github.shivytyahoo.glidetube.player.TvMemoryPolicy
import io.github.shivytyahoo.glidetube.utils.ShivLog
import io.github.shivytyahoo.glidetube.utils.ThumbnailUrlResolver

/**
 * The thumbnail size the viewer chose for the network they are on. Null until the preference has
 * been read, so the first frame never fetches a size that is about to be replaced.
 */
val LocalThumbnailQuality = staticCompositionLocalOf<ThumbnailQuality?> { ThumbnailQuality.HIGH }

/** [portrait] marks a card that crops the frame to 9:16, which keeps it from the smallest tier. */
@Composable
fun VideoThumbnailImage(
    videoId: String,
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    portrait: Boolean = false,
    placeholderKey: MemoryCache.Key? = null,
    onImageKey: ((MemoryCache.Key?) -> Unit)? = null,
    onModelLoaded: ((Any) -> Unit)? = null,
) {
    val quality = LocalThumbnailQuality.current
    // On TV the HIGH tier is wasted pixels: a TV card is about 576 px wide,
    // so MEDIUM (sddefault, 640x360) already covers it with roughly four
    // times fewer pixels to decode per scroll frame, and more bitmaps fit the
    // same memory cache. Mobile keeps exactly the quality it chose.
    val context = LocalPlatformContext.current
    val effectiveQuality =
        remember(quality, context) {
            quality?.let { if (TvMemoryPolicy.isTv(context)) TvMemoryPolicy.thumbnailQualityForTv(it) else it }
        }
    val models =
        remember(videoId, model, effectiveQuality, portrait) {
            when {
                effectiveQuality == null -> {
                    emptyList()
                }

                model is String || model == null -> {
                    ThumbnailUrlResolver.resolveVideoThumbnailCandidates(videoId, model as? String, effectiveQuality, portrait)
                }

                else -> {
                    listOf(model)
                }
            }
        }

    // Off draws nothing rather than the fallback fill, so the card's own container and badges show.
    if (models.isEmpty() && effectiveQuality == ThumbnailQuality.OFF) return
    SafeAsyncImage(
        models = models,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
        placeholderKey = placeholderKey,
        onImageKey = onImageKey,
        onModelLoaded = onModelLoaded,
    )
}

/** [url] when the viewer's thumbnail setting allows loading it here, else null. Device covers always load. */
@Composable
@ReadOnlyComposable
fun thumbnailUrlOrNull(url: String?): String? {
    val raw = url?.takeIf { it.isNotBlank() } ?: return null
    return raw.takeUnless { LocalThumbnailQuality.current == ThumbnailQuality.OFF && !ThumbnailUrlResolver.isDeviceUri(raw) }
}

@Composable
private fun SafeAsyncImage(
    models: List<Any>,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    placeholderKey: MemoryCache.Key? = null,
    onImageKey: ((MemoryCache.Key?) -> Unit)? = null,
    onModelLoaded: ((Any) -> Unit)? = null,
) {
    var index by remember(models) { mutableStateOf(0) }
    val currentModel = models.getOrNull(index)

    when {
        currentModel is ImageVector -> {
            Image(
                imageVector = currentModel,
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale,
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurfaceVariant),
            )
        }

        (currentModel is String && currentModel.isNotEmpty()) || currentModel is Int -> {
            val context = LocalPlatformContext.current
            val request =
                remember(currentModel, placeholderKey) {
                    if (placeholderKey == null) {
                        currentModel
                    } else {
                        ImageRequest
                            .Builder(context)
                            .data(currentModel)
                            .placeholderMemoryCacheKey(placeholderKey)
                            .build()
                    }
                }
            // Diagnostics: a thumbnail that takes over a second, or fails, leaves one line
            // naming where its bytes came from, so a slow-thumbnail report can be read
            // instead of guessed at. Fast loads stay silent.
            val startedAt = remember(currentModel) { System.currentTimeMillis() }
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale,
                onSuccess = { state ->
                    val elapsed = System.currentTimeMillis() - startedAt
                    if (elapsed > 1_000) {
                        ShivLog.i("thumb slow ms=$elapsed src=${state.result.dataSource} model=$currentModel")
                    }
                    onImageKey?.invoke(state.result.memoryCacheKey)
                    onModelLoaded?.invoke(currentModel)
                },
                onError = {
                    val elapsed = System.currentTimeMillis() - startedAt
                    ShivLog.i("thumb error ms=$elapsed idx=$index of=${models.size} model=$currentModel")
                    index = if (index < models.lastIndex) index + 1 else models.size
                },
            )
        }

        else -> {
            Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant))
        }
    }
}
