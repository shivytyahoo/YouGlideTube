package io.github.shivytyahoo.glidetube.ui.components.channel

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.PostAttachment
import io.github.shivytyahoo.glidetube.ui.components.shared.FullSizeImageDialog
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalDpadNavigation
import io.github.shivytyahoo.glidetube.ui.components.shared.VideoThumbnailImage
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusHighlight
import io.github.shivytyahoo.glidetube.ui.components.shared.toHighQualityAvatarUrl
import io.github.shivytyahoo.glidetube.ui.theme.extendedColors
import io.github.shivytyahoo.glidetube.utils.ImageGallerySaver
import io.github.shivytyahoo.glidetube.utils.ThumbnailUrlResolver
import io.github.shivytyahoo.glidetube.utils.formatDuration
import io.github.shivytyahoo.glidetube.utils.formatViewCount
import kotlinx.coroutines.launch

@Composable
internal fun CommunityPostAttachment(
    attachment: PostAttachment,
    onVideoClick: (Video) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    when (attachment) {
        is PostAttachment.Images -> PostImages(attachment.urls, modifier, compact)
        is PostAttachment.Poll -> PostPoll(attachment, modifier)
        is PostAttachment.SharedVideo -> PostSharedVideo(attachment.video, onVideoClick, modifier)
    }
}

@Composable
private fun PostImages(
    urls: List<String>,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val resolved = remember(urls) { urls.map { ThumbnailUrlResolver.resolveCommunityPostImage(it) } }
    if (resolved.isEmpty()) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var fullSizeIndex by rememberSaveable { mutableIntStateOf(-1) }
    if (fullSizeIndex in resolved.indices) {
        FullSizeImageDialog(
            imageUrl = resolved[fullSizeIndex],
            onDismiss = { fullSizeIndex = -1 },
            onDownload = {
                // Save the same high-quality picture the dialog shows.
                val url = toHighQualityAvatarUrl(resolved[fullSizeIndex])
                scope.launch {
                    val saved = ImageGallerySaver.save(context, url)
                    Toast
                        .makeText(
                            context,
                            context.getString(
                                if (saved != null) {
                                    R.string.post_image_saved
                                } else {
                                    R.string.post_image_save_failed
                                },
                            ),
                            Toast.LENGTH_SHORT,
                        ).show()
                }
            },
        )
    }

    // A lone image runs edge to edge; a gallery insets so the next page peeks, which is the only cue
    // that there is one.
    val dpad = LocalDpadNavigation.current
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    // On a short TV panel a 520dp image pushes the post's actions off screen; cap it
    // to a share of the panel so text, image and actions stay reachable together.
    val imageMaxHeight = if (dpad) minOf(520.dp, screenHeight * 0.55f) else 520.dp
    if (resolved.size == 1) {
        AsyncImage(
            model = resolved.first(),
            contentDescription = stringResource(R.string.community_post_image_content_description),
            modifier =
                modifier
                    .fillMaxWidth()
                    .then(
                        if (compact) {
                            Modifier.aspectRatio(VIDEO_ASPECT_RATIO)
                        } else {
                            Modifier.heightIn(min = 120.dp, max = imageMaxHeight)
                        },
                    ).background(MaterialTheme.colorScheme.surfaceVariant)
                    .dpadFocusHighlight()
                    .clickable { fullSizeIndex = 0 },
            contentScale = if (compact) ContentScale.Crop else ContentScale.Fit,
        )
        return
    }

    val pagerState = rememberPagerState(pageCount = { resolved.size })
    val galleryMaxHeight = if (dpad) minOf(420.dp, screenHeight * 0.5f) else 420.dp
    Box(modifier = modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = PostHorizontalPadding, end = GalleryPeek),
            pageSpacing = 8.dp,
        ) { page ->
            AsyncImage(
                model = resolved[page],
                contentDescription = stringResource(R.string.community_post_image_content_description),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = galleryMaxHeight)
                        .aspectRatio(1f)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .dpadFocusHighlight()
                        .then(
                            if (dpad) {
                                Modifier.onPreviewKeyEvent { event ->
                                    // Left/Right page the gallery itself; at either end
                                    // the key falls through so focus can leave the post.
                                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    val target =
                                        when (event.key) {
                                            Key.DirectionRight -> page + 1
                                            Key.DirectionLeft -> page - 1
                                            else -> return@onPreviewKeyEvent false
                                        }
                                    if (target !in resolved.indices) {
                                        false
                                    } else {
                                        scope.launch { pagerState.animateScrollToPage(target) }
                                        true
                                    }
                                }
                            } else {
                                Modifier
                            },
                        ).clickable { fullSizeIndex = page },
                contentScale = ContentScale.Crop,
            )
        }

        Surface(
            color = MaterialTheme.colorScheme.scrim,
            shape = MaterialTheme.shapes.large,
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = GalleryPeek + 12.dp, top = 12.dp),
        ) {
            Text(
                text = stringResource(R.string.channel_post_image_count, pagerState.currentPage + 1, resolved.size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.inverseOnSurface,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun PostPoll(
    poll: PostAttachment.Poll,
    modifier: Modifier = Modifier,
) {
    // No vote endpoint is parsed from the poll payload, so a choice cannot
    // honestly cast a vote yet. Choices stay focusable and say so on tap,
    // instead of looking tappable and doing nothing.
    val context = LocalContext.current
    val unavailable = stringResource(R.string.poll_voting_unavailable)
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = PostHorizontalPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        poll.choices.forEach { choice ->
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .dpadFocusHighlight(MaterialTheme.shapes.medium)
                        .clickable {
                            Toast.makeText(context, unavailable, Toast.LENGTH_SHORT).show()
                        }.padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = choice.text,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f, fill = false),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    choice.voteCountText?.takeIf { it.isNotBlank() }?.let { votes ->
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = votes,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.extendedColors.textSecondary,
                        )
                    }
                }
                choice.voteRatio?.let { ratio ->
                    LinearProgressIndicator(
                        progress = { ratio.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        poll.totalVotesText?.takeIf { it.isNotBlank() }?.let { total ->
            Text(
                text = total,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.extendedColors.textSecondary,
            )
        }
    }
}

@Composable
private fun PostSharedVideo(
    video: Video,
    onVideoClick: (Video) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = PostHorizontalPadding)
                .clip(MaterialTheme.shapes.medium)
                .dpadFocusHighlight(MaterialTheme.shapes.medium)
                .clickable { onVideoClick(video) },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(VIDEO_ASPECT_RATIO)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            VideoThumbnailImage(
                videoId = video.id,
                model = video.thumbnailUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            if (video.duration > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.scrim,
                    shape = MaterialTheme.shapes.extraSmall,
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp),
                ) {
                    Text(
                        text = formatDuration(video.duration),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle =
                listOfNotNull(
                    video.viewCount.takeIf { it > 0L }?.let(::formatViewCount),
                    video.uploadDate.takeIf { it.isNotBlank() },
                ).joinToString(" • ")
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.extendedColors.textSecondary,
                )
            }
        }
    }
}

private const val VIDEO_ASPECT_RATIO = 16f / 9f

/** Enough of the next image to read as a gallery rather than a cropped photo. */
private val GalleryPeek = 48.dp
