package io.github.shivytyahoo.glidetube.ui.components.shared

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.model.RichTextTarget
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.data.model.plainRichText
import io.github.shivytyahoo.glidetube.innertube.pages.VideoDescriptionFactoid
import io.github.shivytyahoo.glidetube.innertube.pages.VideoDescriptionPage
import io.github.shivytyahoo.glidetube.innertube.pages.VideoMusicTrack
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.LocalMediaNavigator
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideBottomSheet
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideSheetHeader
import io.github.shivytyahoo.glidetube.ui.components.shared.card.LocalVideoCardPreferences
import io.github.shivytyahoo.glidetube.ui.components.shared.defaultSheetExpandedHeight
import io.github.shivytyahoo.glidetube.ui.components.shared.rememberDateDisplaySettings
import io.github.shivytyahoo.glidetube.ui.components.shared.rememberFlowBottomSheetState
import io.github.shivytyahoo.glidetube.ui.components.shared.rememberRichTextInlineContent
import io.github.shivytyahoo.glidetube.ui.openYouTubeUrl
import io.github.shivytyahoo.glidetube.utils.DateContext
import io.github.shivytyahoo.glidetube.utils.formatLikeCount
import io.github.shivytyahoo.glidetube.utils.formatViewCount
import io.github.shivytyahoo.glidetube.utils.toAnnotatedString
import io.github.shivytyahoo.glidetube.utils.youTubeBrowseLink
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GlideDescriptionBottomSheet(
    video: Video,
    onDismiss: () -> Unit,
    onSeekMs: (Long) -> Unit = {},
    onHashtagClick: ((String) -> Unit)? = null,
    onTagClick: ((String) -> Unit)? = null,
    descriptionPage: VideoDescriptionPage? = null,
    tags: List<String> = emptyList(),
    chapterCount: Int = 0,
    onChaptersClick: (() -> Unit)? = null,
    onTranscriptClick: (() -> Unit)? = null,
    onChannelClick: ((String) -> Unit)? = null,
    artworkUrl: String? = null,
    expandedHeight: Dp? = null,
    collapsedHeight: Dp = 0.dp,
    onSheetProgressChange: (Float) -> Unit = {},
    dismissOnOutsideTap: Boolean = false,
    enableVerticalDismiss: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    val navigator = LocalMediaNavigator.current
    val context = LocalContext.current
    val sheetState = rememberFlowBottomSheetState()
    val openLink: (String) -> Unit = { url ->
        if (navigator.openYouTubeUrl(url)) sheetState.dismiss() else runCatching { uriHandler.openUri(url) }
    }
    val descriptionScrollState = rememberScrollState()
    val dpadNavigation = LocalDpadNavigation.current
    val focusManager = LocalFocusManager.current
    val scrollScope = rememberCoroutineScope()
    var viewportHeightPx by remember { mutableIntStateOf(0) }
    var bodyCardFocused by remember { mutableStateOf(false) }
    var bodyCardTopPx by remember { mutableIntStateOf(0) }
    var bodyCardHeightPx by remember { mutableIntStateOf(0) }
    val tint = rememberMediaArtworkTint(artworkUrl ?: video.thumbnailUrl)
    val linkColor = tint.accent
    val textColor = MaterialTheme.colorScheme.onSurface

    // With original titles on, the description the player sent wins over the translated one (#1230).
    val showOriginal = LocalVideoCardPreferences.current.originalTitlesEnabled && video.description.isNotBlank()
    val richDescription =
        if (showOriginal) remember(video.description) { plainRichText(video.description) } else descriptionPage?.description
    val descriptionEmoji = rememberRichTextInlineContent(richDescription)
    val descriptionText =
        remember(richDescription, video.description, linkColor, textColor) {
            richDescription?.toAnnotatedString(linkColor = linkColor, textColor = textColor)
                ?: parseHtmlDescription(video.description, linkColor)
        }
    var descLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    // The server marks its own hashtags; a description that only arrived as HTML is still scanned.
    val hashtags =
        remember(richDescription, descriptionText.text) {
            richDescription
                ?.spans
                ?.mapNotNull { span -> (span.target as? RichTextTarget.Hashtag)?.tag }
                ?.map { tag -> if (tag.startsWith("#")) tag else "#$tag" }
                ?.distinct()
                ?.take(5)
                ?: Regex("""#\w+""")
                    .findAll(descriptionText.text)
                    .map { it.value }
                    .distinct()
                    .take(5)
                    .toList()
        }

    GlideBottomSheet(
        onDismiss = onDismiss,
        modifier = modifier,
        state = sheetState,
        expandedHeight = expandedHeight ?: defaultSheetExpandedHeight(),
        collapsedHeight = collapsedHeight,
        dismissible = enableVerticalDismiss,
        dismissOnOutsideTap = dismissOnOutsideTap,
        shape = RectangleShape,
        containerColor = MaterialTheme.colorScheme.surface,
        onProgressChange = onSheetProgressChange,
        header = { dragModifier ->
            GlideSheetHeader(
                inSidePane = !enableVerticalDismiss,
                title = stringResource(R.string.description),
                onClose = { sheetState.dismiss() },
                modifier = dragModifier,
                titleStyle =
                    MaterialTheme.typography.titleLarge.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                actions = {
                    IconButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText("description", descriptionText.text)
                            clipboard.setPrimaryClip(clip)
                            android.widget.Toast
                                .makeText(
                                    context,
                                    context.getString(R.string.description_copied),
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                        },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.copy_description))
                    }
                },
            )
        },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .onSizeChanged { viewportHeightPx = it.height }
                    .then(
                        if (dpadNavigation) {
                            Modifier.onPreviewKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                val direction =
                                    when (event.key) {
                                        Key.DirectionUp -> FocusDirection.Up
                                        Key.DirectionDown -> FocusDirection.Down
                                        else -> return@onPreviewKeyEvent false
                                    }
                                // The description card is taller than the panel: while it holds
                                // focus, Up/Down page-scrolls through the text first and only
                                // hands focus on once the card's edge is on screen. Without
                                // this the panel scrolled down and could never come back up.
                                if (bodyCardFocused && viewportHeightPx > 0) {
                                    val cardTop = bodyCardTopPx - descriptionScrollState.value
                                    val cardBottom = cardTop + bodyCardHeightPx
                                    val page = (viewportHeightPx * DESCRIPTION_PAGE_SCROLL_FRACTION).toInt()
                                    val scrollBy =
                                        when {
                                            direction == FocusDirection.Down && cardBottom > viewportHeightPx -> {
                                                minOf(page, cardBottom - viewportHeightPx)
                                            }

                                            direction == FocusDirection.Up && cardTop < 0 -> {
                                                -minOf(page, -cardTop)
                                            }

                                            else -> {
                                                0
                                            }
                                        }
                                    if (scrollBy != 0) {
                                        scrollScope.launch { descriptionScrollState.scrollBy(scrollBy.toFloat()) }
                                        return@onPreviewKeyEvent true
                                    }
                                }
                                if (focusManager.moveFocus(direction)) return@onPreviewKeyEvent true
                                // No focusable that way (a sparse panel): page-scroll instead of
                                // stranding the remote, so both ends stay reachable.
                                val page = (viewportHeightPx * DESCRIPTION_PAGE_SCROLL_FRACTION).toInt()
                                val scrollBy =
                                    when {
                                        direction == FocusDirection.Down && descriptionScrollState.canScrollForward -> page
                                        direction == FocusDirection.Up && descriptionScrollState.canScrollBackward -> -page
                                        else -> 0
                                    }
                                if (scrollBy == 0) {
                                    false
                                } else {
                                    scrollScope.launch { descriptionScrollState.scrollBy(scrollBy.toFloat()) }
                                    true
                                }
                            }
                        } else {
                            Modifier
                        },
                    ).verticalScroll(descriptionScrollState)
                    .padding(horizontal = SheetHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(SectionSpacing),
        ) {
            SelectionContainer {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            val dateSettings = rememberDateDisplaySettings()
            val stats =
                descriptionPage?.factoids?.takeIf { it.isNotEmpty() }
                    ?: listOf(
                        VideoDescriptionFactoid(
                            value = formatLikeCount(video.likeCount.toInt()),
                            label = stringResource(R.string.likes),
                        ),
                        VideoDescriptionFactoid(
                            value = formatViewCount(descriptionPage?.viewCount ?: video.viewCount),
                            label = stringResource(R.string.views),
                        ),
                        VideoDescriptionFactoid(
                            value =
                                dateSettings.format(
                                    descriptionPage?.publishedDateText ?: video.uploadDate,
                                    DateContext.DESCRIPTION,
                                    video.timestamp,
                                    video.timestampIsExact,
                                ),
                            label = stringResource(R.string.uploaded),
                        ),
                    )

            Row(
                horizontalArrangement = Arrangement.spacedBy(CardSpacing),
                modifier =
                    if (dpadNavigation) {
                        Modifier.dpadFocusHighlight(MaterialTheme.shapes.large).focusable()
                    } else {
                        Modifier
                    },
            ) {
                stats.forEach { factoid ->
                    FactoidCard(
                        factoid = factoid,
                        tint = tint,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            DescriptionBody(
                text = descriptionText,
                inlineContent = descriptionEmoji,
                tint = tint,
                onLayout = { descLayoutResult = it },
                onTap = { offset ->
                    descriptionText.handleDescriptionTap(
                        offset = offset,
                        onSeekMs = onSeekMs,
                        onHashtagClick = onHashtagClick,
                        onChannelClick = onChannelClick ?: navigator::openChannel,
                        onOpenUrl = openLink,
                    )
                },
                layoutResult = descLayoutResult,
                onTvFocusChanged = { bodyCardFocused = it },
                onTvBoundsChanged = { topPx, heightPx ->
                    bodyCardTopPx = topPx
                    bodyCardHeightPx = heightPx
                },
            )

            val aiDisclosure = descriptionPage?.aiDisclosure
            val autoDubbedDisclosure = descriptionPage?.autoDubbedDisclosure
            if (aiDisclosure != null || autoDubbedDisclosure != null) {
                Column(verticalArrangement = Arrangement.spacedBy(DescriptionChipSpacing)) {
                    Text(
                        text =
                            aiDisclosure?.sectionTitle ?: autoDubbedDisclosure?.sectionTitle
                                ?: stringResource(R.string.how_this_was_made),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    aiDisclosure?.let { disclosure ->
                        HowItWasMadeCard(
                            label = disclosure.label ?: stringResource(R.string.made_with_ai),
                            bodyText = disclosure.bodyText,
                            learnMoreUrl = disclosure.learnMoreUrl,
                            tint = tint,
                            onLearnMoreClick = openLink,
                        )
                    }
                    autoDubbedDisclosure?.let { disclosure ->
                        HowItWasMadeCard(
                            label = disclosure.label ?: stringResource(R.string.auto_dubbed),
                            bodyText = disclosure.bodyText,
                            learnMoreUrl = disclosure.learnMoreUrl,
                            tint = tint,
                            onLearnMoreClick = openLink,
                        )
                    }
                }
            }

            if (hashtags.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DescriptionChipSpacing),
                    verticalArrangement = Arrangement.spacedBy(DescriptionChipSpacing),
                ) {
                    hashtags.forEach { tag ->
                        Text(
                            text = tag,
                            color = tint.accent,
                            style = MaterialTheme.typography.labelLarge,
                            modifier =
                                if (onHashtagClick == null) {
                                    Modifier
                                } else {
                                    Modifier
                                        .clip(CircleShape)
                                        .dpadFocusHighlight(CircleShape)
                                        .clickable { onHashtagClick(tag.removePrefix("#")) }
                                },
                        )
                    }
                }
            }

            if (chapterCount > 0 && onChaptersClick != null) {
                DescriptionSectionRow(
                    title = stringResource(R.string.chapters),
                    subtitle = pluralStringResource(R.plurals.chapters_count_template, chapterCount, chapterCount),
                    tint = tint,
                    onClick = onChaptersClick,
                )
            }

            if (onTranscriptClick != null) {
                DescriptionSectionRow(
                    title = stringResource(R.string.transcript),
                    subtitle = stringResource(R.string.transcript_subtitle),
                    tint = tint,
                    onClick = onTranscriptClick,
                )
            }

            descriptionPage?.channel?.let { channel ->
                ChannelCard(
                    channel = channel,
                    tint = tint,
                    onChannelClick = onChannelClick,
                    onOpenLink = openLink,
                )
            }

            descriptionPage?.musicTracks?.takeIf { it.isNotEmpty() }?.let { tracks ->
                MusicTracksSection(
                    tracks = tracks,
                    tint = tint,
                    onSongClick = { track -> navigator.openSearch("${track.title} ${track.artist}") },
                    onArtistClick = { track ->
                        track.artistBrowseId?.let { browseId ->
                            youTubeBrowseLink(browseId)?.let { navigator.openLink(it) }
                        }
                    },
                )
            }

            if (tags.isNotEmpty()) {
                val sortedTags =
                    remember(tags) {
                        tags.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it })
                    }
                Column(verticalArrangement = Arrangement.spacedBy(DescriptionChipSpacing)) {
                    Text(
                        text = stringResource(R.string.tags),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DescriptionChipSpacing),
                        verticalArrangement = Arrangement.spacedBy(DescriptionChipSpacing),
                    ) {
                        sortedTags.forEach { tag ->
                            Surface(
                                shape = CircleShape,
                                color = tint.container,
                                contentColor = tint.onContainer,
                                modifier =
                                    if (onTagClick ==
                                        null
                                    ) {
                                        Modifier
                                    } else {
                                        Modifier.dpadFocusHighlight(CircleShape).clickable { onTagClick(tag) }
                                    },
                            ) {
                                Text(
                                    text = tag,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(SheetBottomSpacing))
        }
    }
}

private const val DESCRIPTION_PAGE_SCROLL_FRACTION = 0.8f
private val SheetHorizontalPadding = 16.dp
private val SheetBottomSpacing = 32.dp
private val SectionSpacing = 16.dp
private val CardSpacing = 8.dp

@Composable
private fun HowItWasMadeCard(
    label: String,
    bodyText: String?,
    learnMoreUrl: String?,
    tint: MediaArtworkTint,
    onLearnMoreClick: (String) -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = tint.container,
        contentColor = tint.onContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            bodyText?.let { body ->
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            learnMoreUrl?.let { url ->
                Text(
                    text = stringResource(R.string.learn_more),
                    color = tint.accent,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.clickable { onLearnMoreClick(url) },
                )
            }
        }
    }
}

@Composable
private fun MusicTracksSection(
    tracks: List<VideoMusicTrack>,
    tint: MediaArtworkTint,
    onSongClick: (VideoMusicTrack) -> Unit,
    onArtistClick: (VideoMusicTrack) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DescriptionChipSpacing)) {
        Text(
            text = stringResource(R.string.music_in_this_video),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        tracks.forEach { track ->
            Surface(
                shape = MaterialTheme.shapes.large,
                color = tint.container,
                contentColor = tint.onContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MusicNote,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.dpadFocusHighlight().clickable { onSongClick(track) },
                        )
                        val separator = " ${stringResource(R.string.metadata_separator)} "
                        val artistLine =
                            listOfNotNull(track.artist.takeIf { it.isNotBlank() }, track.album)
                                .joinToString(separator)
                        if (artistLine.isNotBlank()) {
                            Text(
                                text = artistLine,
                                style = MaterialTheme.typography.bodySmall,
                                modifier =
                                    if (track.artistBrowseId == null) {
                                        Modifier
                                    } else {
                                        Modifier.dpadFocusHighlight().clickable { onArtistClick(track) }
                                    },
                            )
                        }
                    }
                }
            }
        }
    }
}
