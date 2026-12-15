package io.github.shivytyahoo.glidetube.ui.components.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

data class MediaQualitySelectorOption<T>(
    val item: T,
    val height: Int,
    val label: String,
    val selected: Boolean,
    val supportingText: String? = null,
    val codecKey: String = "",
    val codecLabel: String = "",
)

@Composable
fun <T> MediaQualitySelectorContent(
    options: List<MediaQualitySelectorOption<T>>,
    groupedByResolution: Boolean,
    onOptionSelected: (T) -> Unit,
) {
    // On a D-pad the list opens with focus on the quality already playing, so choosing
    // 720p or 1080p starts from the checkmark instead of the top of the list.
    val dpad = LocalDpadNavigation.current
    val selectedFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (dpad) {
            // The selected row may compose a few frames after the sheet's enter pass.
            repeat(FOCUS_REQUEST_ATTEMPTS) {
                withFrameNanos {}
                if (runCatching { selectedFocusRequester.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            }
        }
    }
    val selectedModifier: (Boolean) -> Modifier = { selected ->
        if (dpad && selected) Modifier.focusRequester(selectedFocusRequester).focusGroup() else Modifier
    }
    if (!groupedByResolution) {
        val sorted = options.sortedByDescending { it.height }
        GlideRowGroup {
            sorted.forEachIndexed { index, option ->
                GlideSelectionRow(
                    title = option.label,
                    supportingText = option.supportingText,
                    selected = option.selected,
                    shape = flowRowGroupShape(index, sorted.size),
                    modifier = selectedModifier(option.selected),
                    onClick = { onOptionSelected(option.item) },
                )
            }
        }
        return
    }

    val auto = options.firstOrNull { it.height == 0 }
    val resolutions =
        options
            .filter { it.height != 0 }
            .groupBy { it.height }
            .entries
            .sortedByDescending { it.key }
            .map { it.value }
    val rowCount = resolutions.size + if (auto == null) 0 else 1
    GlideRowGroup {
        if (auto != null) {
            GlideSelectionRow(
                title = auto.label,
                selected = auto.selected,
                shape = flowRowGroupShape(0, rowCount),
                modifier = selectedModifier(auto.selected),
                onClick = { onOptionSelected(auto.item) },
            )
        }
        resolutions.forEachIndexed { index, group ->
            val rowIndex = index + if (auto == null) 0 else 1
            val codecOptions = group.filter { it.codecKey.isNotBlank() || it.codecLabel.isNotBlank() }
            if (codecOptions.isEmpty()) {
                val option = group.first()
                GlideSelectionRow(
                    title = option.label,
                    supportingText = option.supportingText,
                    selected = option.selected,
                    shape = flowRowGroupShape(rowIndex, rowCount),
                    modifier = selectedModifier(option.selected),
                    onClick = { onOptionSelected(option.item) },
                )
            } else {
                MediaQualitySelectorCodecRow(
                    qualityLabel = group.first().resolutionLabel(),
                    codecOptions = codecOptions,
                    shape = flowRowGroupShape(rowIndex, rowCount),
                    selectedModifier = selectedModifier,
                    onOptionSelected = onOptionSelected,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> MediaQualitySelectorCodecRow(
    qualityLabel: String,
    codecOptions: List<MediaQualitySelectorOption<T>>,
    shape: Shape,
    selectedModifier: (Boolean) -> Modifier,
    onOptionSelected: (T) -> Unit,
) {
    val rowSelected = codecOptions.any { it.selected }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = qualityLabel,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (rowSelected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (rowSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.width(84.dp),
        )
        Spacer(Modifier.width(12.dp))
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            codecOptions.forEach { option ->
                GlideFilterChip(
                    label = option.codecLabel.ifBlank { option.label },
                    selected = option.selected,
                    onClick = { onOptionSelected(option.item) },
                    modifier = selectedModifier(option.selected),
                )
            }
        }
    }
}

private fun MediaQualitySelectorOption<*>.resolutionLabel(): String =
    if (codecLabel.isNotBlank() && label.endsWith(" $codecLabel")) {
        label.removeSuffix(" $codecLabel")
    } else {
        label
    }

private const val FOCUS_REQUEST_ATTEMPTS = 30
