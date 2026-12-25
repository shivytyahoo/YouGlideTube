package io.github.shivytyahoo.glidetube.ui.components.shared

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyEvent
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.shivytyahoo.glidetube.R
import kotlinx.coroutines.delay

/**
 * True where a remote's D-pad moves focus instead of a finger, as on Android TV. Shared components
 * read it to lift the focused item and to keep one focus stop per item. It is false on phones and
 * tablets, so nothing there changes.
 */
val LocalDpadNavigation = staticCompositionLocalOf { false }

/**
 * True while the full battery saver is on: ambient animations, the glass blur, feed previews
 * and speculative prefetch are all off, and the app runs on its plain, fastest path. Provided
 * at the app root from the battery-saver preference; false by default.
 */
val LocalBatterySaver = staticCompositionLocalOf { false }

object FocusLiftDefaults {
    /** Cards and tiles: Google's TV focus scale for medium-sized items. */
    const val CARD_SCALE = 1.05f

    /** Icon buttons and other small targets, which need a larger step to read as focused. */
    const val SMALL_SCALE = 1.1f
}

/** The focused row's tint: strong enough to read across a room, light enough to keep text clear. */
private const val FOCUS_HIGHLIGHT_TINT_ALPHA = 0.16f

/** The focused row's ring width: a hairline disappears at ten feet. */
private val FocusHighlightRingWidth = 2.dp

/**
 * Makes D-pad focus unmistakable on a row or chip: a tinted fill and a ring in the theme's
 * on-surface colour, drawn the instant focus lands — no animation, so a 2 GB TV pays nothing
 * for it. A no-op unless [LocalDpadNavigation] is on, so phones render exactly as before.
 *
 * Material 3's list items draw no focus ring of their own — only a faint state-layer tint —
 * which is why selection dialogs and quality lists left the remote's cursor invisible. Rows
 * that cannot lift like cards (full-width options in a dialog or sheet) carry this instead.
 * [shape] is the row's own shape; a square row gets the theme's medium corners so the
 * highlight reads as a rounded band rather than a hard rectangle.
 */
@Composable
fun Modifier.dpadFocusHighlight(shape: Shape = RectangleShape): Modifier {
    if (!LocalDpadNavigation.current) return this
    var focused by remember { mutableStateOf(false) }
    val highlightShape = if (shape == RectangleShape) MaterialTheme.shapes.medium else shape
    val ringColor = MaterialTheme.colorScheme.onSurface
    val tintColor = ringColor.copy(alpha = FOCUS_HIGHLIGHT_TINT_ALPHA)
    return onFocusChanged { focused = it.hasFocus }
        .background(if (focused) tintColor else Color.Transparent, highlightShape)
        .border(
            width = FocusHighlightRingWidth,
            color = if (focused) ringColor else Color.Transparent,
            shape = highlightShape,
        )
}

/**
 * A focus ring drawn over the item's own fill, for opaque Surfaces (TV icon buttons,
 * letter keys, tabs) where [dpadFocusHighlight]'s tint and border paint underneath the
 * surface colour and stay invisible. Draw-phase only: focus flips repaint, never
 * relayout. A no-op unless [LocalDpadNavigation] is on.
 */
@Composable
fun Modifier.dpadFocusRing(shape: Shape = RectangleShape): Modifier {
    if (!LocalDpadNavigation.current) return this
    var focused by remember { mutableStateOf(false) }
    val ringShape = if (shape == RectangleShape) MaterialTheme.shapes.medium else shape
    val ringColor = MaterialTheme.colorScheme.onSurface
    return onFocusChanged { focused = it.hasFocus }
        .drawWithContent {
            drawContent()
            if (focused) {
                val strokeWidth = FocusHighlightRingWidth.toPx()
                val outline = ringShape.createOutline(size, layoutDirection, this)
                drawOutline(outline = outline, color = ringColor, style = Stroke(width = strokeWidth))
            }
        }
}

/**
 * The fraction of a focused item's width its text may span and stay whole: the item scales to
 * [scale] around its centre while the text is clipped to the item's layout bounds, so text wider
 * than this loses half the scale growth at each edge when focused. A centred text column this
 * wide scales to exactly the item's width, with a hair to spare.
 */
internal fun focusSafeTextWidthFraction(scale: Float): Float = 2f - scale

/**
 * Scales the item up while it holds D-pad focus and raises it over its neighbours, the TV
 * counterpart of [pressScale]. A no-op unless [LocalDpadNavigation] is on.
 *
 * Pass the same [interactionSource] as the item's clickable. The scale is read inside
 * [graphicsLayer], so the animation never recomposes; only the z-order flips in composition.
 */
@Composable
fun Modifier.focusLift(
    interactionSource: InteractionSource,
    liftedScale: Float = FocusLiftDefaults.CARD_SCALE,
): Modifier {
    if (!LocalDpadNavigation.current) return this
    val isFocused by interactionSource.collectIsFocusedAsState()
    val scale =
        animateFloatAsState(
            targetValue = if (isFocused) liftedScale else 1f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "focusLift",
        )
    return zIndex(if (isFocused) 1f else 0f)
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
}

/**
 * Keeps a secondary target inside an item, such as a card's avatar or ⋮ button, out of D-pad focus,
 * so the remote moves card to card. On TV the item's long press or the Menu key reaches the same
 * actions.
 */
@Composable
fun Modifier.skipDpadFocus(): Modifier = if (LocalDpadNavigation.current) focusProperties { canFocus = false } else this

/**
 * Sends Down from a button on a bar laid over scrolling content into [target], that content. The
 * content runs under the bar, so its focus area starts above the bar's buttons and the D-pad finds
 * nothing below them. A no-op unless [LocalDpadNavigation] is on.
 */
@Composable
fun Modifier.dpadDownTo(target: FocusRequester): Modifier = if (LocalDpadNavigation.current) focusProperties { down = target } else this

/**
 * Sends Down from any focusable inside this container into [target], by intercepting the key
 * before the focused child sees it. Unlike [dpadDownTo] on the container itself — whose
 * focusProperties only bind to a focus target in the same modifier chain, so a bar full of
 * chips never inherited them and Down fell back to a geometric search that landed on a
 * neighbouring pager page — this works for every control the container holds. A no-op
 * unless [LocalDpadNavigation] is on.
 */
@Composable
fun Modifier.dpadDownKeyTo(target: FocusRequester): Modifier =
    if (LocalDpadNavigation.current) {
        onPreviewKeyEvent { event ->
            if (event.key == Key.DirectionDown && event.type == KeyEventType.KeyDown) {
                // Only swallow the key when focus actually moved: a target that is not
                // attached yet (empty or loading content) must leave Down to the
                // geometric search instead of parking the remote on the bar.
                runCatching { target.requestFocus() }.getOrDefault(false)
            } else {
                false
            }
        }
    } else {
        this
    }

/**
 * Sends Up out of this focus group into [target] — the bar above the content — instead of
 * leaving the exit to a geometric search that can land on a neighbouring pager page.
 * A no-op unless [LocalDpadNavigation] is on.
 */
@Composable
fun Modifier.dpadUpExitTo(target: FocusRequester?): Modifier =
    if (LocalDpadNavigation.current && target != null) {
        focusProperties {
            onExit = { if (requestedFocusDirection == FocusDirection.Up) target.requestFocus() }
        }
    } else {
        this
    }

/**
 * Lets a remote reach a shelf's full-width header from the row of cards under it. The D-pad picks the
 * nearest item by centre, and a card always lines up better with the cards of the next shelf than with
 * a header spanning the page, so the header was skipped both ways. Down into the row from above stops
 * at [header] first, and Up out of the row goes to it. A no-op unless [LocalDpadNavigation] is on.
 */
@Composable
fun Modifier.dpadShelfRow(
    header: FocusRequester,
    headerHasFocus: () -> Boolean,
): Modifier =
    if (LocalDpadNavigation.current) {
        focusProperties {
            onEnter = { if (requestedFocusDirection == FocusDirection.Down && !headerHasFocus()) header.requestFocus() }
            onExit = { if (requestedFocusDirection == FocusDirection.Up) header.requestFocus() }
        }.focusGroup()
    } else {
        this
    }

/**
 * Runs [onMenu] for an item's quick actions on TV: the remote's Menu key, or holding
 * Center/Enter — most TV remotes have no Menu key and cards hide their ⋮ on TV, so a
 * held OK is the discoverable long-press. A short OK still clicks as before: the press
 * is only consumed once it has clearly become a hold, and the release after a hold is
 * swallowed so the menu does not also trigger the item. A no-op off a D-pad.
 */
@Composable
fun Modifier.onMenuKey(onMenu: () -> Unit): Modifier {
    if (!LocalDpadNavigation.current) return this
    var downAtMs by remember { mutableLongStateOf(0L) }
    var menuFiredForPress by remember { mutableStateOf(false) }
    return onPreviewKeyEvent { event ->
        val isOk = event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter
        when {
            event.key == Key.Menu && event.type == KeyEventType.KeyUp -> {
                onMenu()
                true
            }

            isOk && event.type == KeyEventType.KeyDown -> {
                val native = event.nativeKeyEvent
                if (native.repeatCount == 0) {
                    downAtMs = native.eventTime
                    menuFiredForPress = false
                    false
                } else if (!menuFiredForPress && native.eventTime - downAtMs >= MENU_HOLD_MS) {
                    menuFiredForPress = true
                    onMenu()
                    true
                } else {
                    // Repeats before the hold threshold pass through (the click
                    // machinery ignores them); repeats after it stay consumed.
                    menuFiredForPress
                }
            }

            isOk && event.type == KeyEventType.KeyUp -> {
                val native = event.nativeKeyEvent
                when {
                    menuFiredForPress -> {
                        menuFiredForPress = false
                        true
                    }

                    // A remote that sends no repeats still gets its hold, on release.
                    downAtMs != 0L && native.eventTime - downAtMs >= MENU_HOLD_MS -> {
                        downAtMs = 0L
                        onMenu()
                        true
                    }

                    else -> {
                        downAtMs = 0L
                        false
                    }
                }
            }

            else -> {
                false
            }
        }
    }
}

/** How long OK must be held on a card or row before its menu opens, matching touch long-press. */
private const val MENU_HOLD_MS = 500L

/**
 * Makes a row or grid one focus group that, on a D-pad, hands focus back to the item that last held
 * it when focus comes back in, falling back to [fallback] (by default the nearest item) the first
 * time. A no-op unless [LocalDpadNavigation] is on.
 */
@Composable
fun Modifier.dpadFocusGroup(fallback: FocusRequester = FocusRequester.Default): Modifier =
    if (LocalDpadNavigation.current) focusRestorer(fallback).focusGroup() else this

/**
 * Focus for content that enters an [androidx.compose.animation.AnimatedContent] after its first frame:
 * the content it replaces leaves with whatever a remote had focused in it, so the new content takes
 * focus instead of it falling back to the first field on screen. Content shown from the start leaves
 * focus where it is. A no-op unless [LocalDpadNavigation] is on.
 */
@Composable
fun AnimatedVisibilityScope.dpadFocusOnEnter(): Modifier {
    if (!LocalDpadNavigation.current) return Modifier
    val requester = remember { FocusRequester() }
    val entering = remember { transition.currentState == EnterExitState.PreEnter }
    LaunchedEffect(requester) {
        if (!entering) return@LaunchedEffect
        // Lazy lists inside place their items in the first layout pass, after this effect starts.
        withFrameNanos {}
        requester.requestFocus()
    }
    return Modifier.focusRequester(requester).focusGroup()
}

/**
 * Wraps the row a D-pad list opens on. The requester sits on a focus group around the row,
 * not on the row itself: a list item's own modifier chain carries the group and the
 * clickable on one node, and a request there never lands on the item. Entering the group
 * focuses the row inside it.
 */
@Composable
fun DpadInitialFocusBox(
    requester: FocusRequester,
    enabled: Boolean,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        content()
        return
    }
    Box(modifier = Modifier.focusRequester(requester).focusGroup()) {
        content()
    }
}

/**
 * Opens a D-pad selection list with focus on the row already selected, the quality list's
 * pattern for every settings page: choosing starts from the checkmark instead of the top.
 * Wrap each row in the returned lambda with its selected flag; a no-op off a D-pad.
 */
@Composable
fun rememberDpadSelectedFocus(): @Composable (Boolean, @Composable () -> Unit) -> Unit {
    val dpad = LocalDpadNavigation.current
    val selectedFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (dpad) {
            // The selected row may compose a few frames after the sheet's enter pass.
            repeat(SELECTED_FOCUS_ATTEMPTS) {
                if (runCatching { selectedFocusRequester.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
                kotlinx.coroutines.delay(SELECTED_FOCUS_RETRY_MS)
            }
        }
    }
    return { selected, content ->
        DpadInitialFocusBox(requester = selectedFocusRequester, enabled = dpad && selected, content = content)
    }
}

private const val SELECTED_FOCUS_ATTEMPTS = 30
private const val SELECTED_FOCUS_RETRY_MS = 50L

/**
 * Wraps the currently selected row of a dialog or sheet: on a D-pad it takes focus when
 * the dialog opens, so the remote's cursor starts on the current choice instead of
 * nowhere or on the first row. The requester sits on a focus group around the row, not
 * on the row itself (see [DpadInitialFocusBox]), and the request retries across the
 * dialog's enter pass until the row is attached. A no-op off TV and for unselected rows.
 */
@Composable
fun DpadSelectedFocus(
    selected: Boolean,
    content: @Composable () -> Unit,
) {
    val dpad = LocalDpadNavigation.current
    if (!dpad || !selected) {
        content()
        return
    }
    val requester = remember { FocusRequester() }
    LaunchedEffect(requester) {
        repeat(DPAD_SELECTED_FOCUS_ATTEMPTS) {
            if (runCatching { requester.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            delay(DPAD_SELECTED_FOCUS_RETRY_MS)
        }
    }
    DpadInitialFocusBox(requester = requester, enabled = true, content = content)
}

private const val DPAD_SELECTED_FOCUS_ATTEMPTS = 30
private const val DPAD_SELECTED_FOCUS_RETRY_MS = 50L

/**
 * Move up / Move down buttons for a reorderable row, shown only where a remote drives:
 * dragging by a handle is touch-only, so on TV these are how a row changes place.
 * Each button keeps its focus after the move, so repeated OK presses walk the row.
 */
@Composable
fun DpadMoveButtons(
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    if (!LocalDpadNavigation.current) return
    Row {
        // Kept enabled at the edge (the click is a no-op there) so focus stays on
        // the moved row instead of being dropped when the button disables itself.
        IconButton(onClick = { if (canMoveUp) onMoveUp() }) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = stringResource(R.string.move_up),
            )
        }
        IconButton(onClick = { if (canMoveDown) onMoveDown() }) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = stringResource(R.string.move_down),
            )
        }
    }
}

/**
 * Makes tall read-only content reachable by remote: the block becomes a focus stop (with the
 * usual ring) so D-pad up/down scrolls through it instead of jumping past a screenful.
 * Off TV it is a no-op — touch scrolls and text selection stay untouched.
 */
@Composable
fun Modifier.dpadReadableBlock(shape: Shape = RoundedCornerShape(12.dp)): Modifier =
    if (LocalDpadNavigation.current) {
        this
            .dpadFocusHighlight(shape)
            .focusable()
    } else {
        this
    }

/**
 * Editing state for a settings text field. On a phone it starts editable, as before. On TV it
 * starts read-only: merely landing focus on the field must not throw the on-screen keyboard
 * over the page — OK starts editing, Back stops.
 */
@Composable
fun rememberDpadTextFieldEditing(): MutableState<Boolean> {
    val dpad = LocalDpadNavigation.current
    return remember(dpad) { mutableStateOf(!dpad) }
}

/** Pairs with [rememberDpadTextFieldEditing]: pass `readOnly = !editing.value` to the field. */
fun Modifier.dpadEditOnOk(editing: MutableState<Boolean>): Modifier =
    composed {
        if (!LocalDpadNavigation.current) {
            this
        } else {
            val keyboard = LocalSoftwareKeyboardController.current
            LaunchedEffect(editing.value) {
                if (editing.value) keyboard?.show() else keyboard?.hide()
            }
            this.onPreviewKeyEvent { event ->
                val ok =
                    event.key == Key.DirectionCenter ||
                        event.key == Key.Enter ||
                        event.key == Key.NumPadEnter
                val back =
                    event.key == Key.Back ||
                        event.key == Key.Escape
                when {
                    !editing.value && ok && event.type == KeyEventType.KeyDown -> {
                        editing.value = true
                        true
                    }

                    editing.value && back && event.type == KeyEventType.KeyDown -> {
                        editing.value = false
                        true
                    }

                    else -> {
                        false
                    }
                }
            }
        }
    }
