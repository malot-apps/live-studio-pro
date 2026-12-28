package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.BrandingWatermark
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.ViewCarousel
import com.example.model.LayerAnimation
import com.example.model.LayerType
import com.example.model.OutputFormat
import com.example.model.RtmpSettings
import com.example.model.StreamPreset
import com.example.model.StudioLayer
import com.example.ui.theme.ConsoleBorder
import com.example.ui.theme.ConsoleSurface
import com.example.ui.theme.ConsoleSurfaceHigh
import com.example.ui.theme.ConsoleSurfaceHighest
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalCyanDim
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.ui.theme.TallyLive
import com.example.util.StudioGraphicsMath
import kotlin.math.roundToInt

@Composable
fun LayersPanel(
    layers: List<StudioLayer>,
    selectedLayerId: String?,
    onSelectLayer: (String) -> Unit,
    onAddLayer: (LayerType) -> Unit,
    onPickImageForLayer: (LayerType) -> Unit,
    onUpdateLayer: (StudioLayer) -> Unit,
    onToggleVisibility: (String) -> Unit,
    onToggleLock: (String) -> Unit,
    onMoveOrder: (String, Boolean) -> Unit,
    onDuplicateLayer: (String) -> Unit,
    onDeleteLayer: (String) -> Unit,
    activeSceneName: String = "",
    onAlignLayer: (String, StudioGraphicsMath.LayerAlignPreset) -> Unit = { _, _ -> },
    onApplyTemplate: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val selectedLayer = layers.firstOrNull { it.id == selectedLayerId }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (activeSceneName.isNotBlank()) {
            item {
                Surface(
                    color = SignalCyanDim,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SignalCyan.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(SignalCyan),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "SCENE GRAPHICS • ${activeSceneName.uppercase()}",
                                style = MaterialTheme.typography.labelMedium,
                                color = SignalCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Auto-saved per scene • Rendered directly into encoded RTMP & MP4",
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioTextSecondary,
                            )
                        }
                    }
                }
            }
        }

        item {
            StudioSectionHeader(
                title = "ADD OVERLAY LAYER",
                subtitle = "Drag, pinch-zoom & rotate layers directly on the stage",
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val addButtons = listOf(
                    Triple(LayerType.TEXT, Icons.Rounded.TextFields, "Text"),
                    Triple(LayerType.LOWER_THIRD, Icons.Rounded.Subtitles, "Lower 3rd"),
                    Triple(LayerType.TICKER, Icons.Rounded.ViewCarousel, "Ticker"),
                    Triple(LayerType.WATERMARK, Icons.Rounded.BrandingWatermark, "Watermark"),
                    Triple(LayerType.LOGO, Icons.Rounded.Badge, "Logo"),
                    Triple(LayerType.IMAGE, Icons.Rounded.Image, "Image"),
                )
                items(addButtons, key = { it.first.id }) { (type, icon, label) ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ConsoleSurfaceHigh,
                        border = BorderStroke(1.dp, ConsoleBorder),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable {
                                if (type == LayerType.LOGO || type == LayerType.IMAGE) {
                                    onPickImageForLayer(type)
                                } else {
                                    onAddLayer(type)
                                }
                            }
                            .testTag("add_layer_${type.id}"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Icon(icon, contentDescription = null, tint = SignalCyan, modifier = Modifier.size(18.dp))
                            Text(label, style = MaterialTheme.typography.labelLarge, color = StudioTextPrimary)
                        }
                    }
                }
            }
        }

        item {
            StudioSectionHeader(
                title = "BROADCAST TEMPLATES",
                subtitle = "One-tap pro overlays styled for live RTMP output",
            )
            Spacer(modifier = Modifier.height(8.dp))
            val templates = listOf(
                Triple("breaking", "Breaking", Color(0xFFFF3B4E)),
                Triple("presenter", "Presenter", SignalCyan),
                Triple("channel_bug", "LIVE Bug", Color(0xFFFF3B4E)),
                Triple("promo", "Promo", Color(0xFF00D4FF)),
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(templates, key = { it.first }) { (id, label, dotColor) ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ConsoleSurfaceHigh,
                        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable { onApplyTemplate(id) }
                            .testTag("graphic_template_$id"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(dotColor),
                            )
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = dotColor, modifier = Modifier.size(16.dp))
                            Text(label, style = MaterialTheme.typography.labelLarge, color = StudioTextPrimary)
                        }
                    }
                }
            }
        }

        // Layer stack (reversed so top-most rendered layer is listed first like OBS)
        item {
            StudioSectionHeader(
                title = "LAYER STACK (${layers.size})",
                subtitle = "Top layer renders in front of lower layers",
            )
        }

        if (layers.isEmpty()) {
            item {
                Surface(
                    color = ConsoleSurfaceHigh,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ConsoleBorder),
                ) {
                    Text(
                        text = "No overlays yet. Tap Text, Lower 3rd, Ticker, Watermark, Logo, Image, or a Broadcast Template above.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioTextSecondary,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        } else {
            items(layers.asReversed(), key = { it.id }) { layer ->
                val isSelected = layer.id == selectedLayerId
                LayerRowCard(
                    layer = layer,
                    isSelected = isSelected,
                    onClick = { onSelectLayer(layer.id) },
                    onToggleVisibility = { onToggleVisibility(layer.id) },
                    onToggleLock = { onToggleLock(layer.id) },
                    onMoveUp = { onMoveOrder(layer.id, true) },
                    onMoveDown = { onMoveOrder(layer.id, false) },
                    onDuplicate = { onDuplicateLayer(layer.id) },
                    onDelete = { onDeleteLayer(layer.id) },
                )
            }
        }

        if (selectedLayer != null) {
            item {
                LayerInspectorCard(
                    layer = selectedLayer,
                    onUpdate = onUpdateLayer,
                    onAlign = { preset -> onAlignLayer(selectedLayer.id, preset) },
                    onChangeImage = {
                        onPickImageForLayer(selectedLayer.type)
                    },
                )
            }
        }
    }
}

@Composable
private fun LayerRowCard(
    layer: StudioLayer,
    isSelected: Boolean,
    onClick: () -> Unit,
    onToggleVisibility: () -> Unit,
    onToggleLock: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        color = if (isSelected) SignalCyanDim else ConsoleSurfaceHigh,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (isSelected) SignalCyan else ConsoleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("layer_item_${layer.id}"),
    ) {
        Column(modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = layer.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (layer.visible) StudioTextPrimary else StudioTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${layer.type.label} • ${(layer.scale * 100).roundToInt()}% • ${layer.rotationDeg.roundToInt()}°" +
                            if (layer.animation != LayerAnimation.NONE) " • ${layer.animation.label}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioTextSecondary,
                    )
                }
                IconButton(onClick = onToggleVisibility) {
                    Icon(
                        imageVector = if (layer.visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        contentDescription = if (layer.visible) "Hide layer" else "Show layer",
                        tint = if (layer.visible) SignalCyan else StudioTextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onToggleLock) {
                    Icon(
                        imageVector = if (layer.locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = if (layer.locked) "Unlock layer" else "Lock layer",
                        tint = if (layer.locked) SignalAmber else StudioTextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (isSelected) {
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    IconButton(onClick = onMoveUp) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move layer forward", tint = StudioTextPrimary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onMoveDown) {
                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move layer backward", tint = StudioTextPrimary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDuplicate) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate layer", tint = StudioTextPrimary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete layer", tint = TallyLive, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun LayerInspectorCard(
    layer: StudioLayer,
    onUpdate: (StudioLayer) -> Unit,
    onAlign: (StudioGraphicsMath.LayerAlignPreset) -> Unit,
    onChangeImage: () -> Unit,
) {
    val accentSwatches = listOf(0xFF00D4FFL, 0xFFFF3B4EL, 0xFF16C784L, 0xFFFFB020L, 0xFFFFFFFFL)
    val backdropSwatches = listOf(
        0xE60A0D12L to "Obsidian",
        0xE60A3040L to "Cyan",
        0xCCFF3B4EL to "Crimson",
        0xE60F291EL to "Emerald",
        0xE61F2937L to "Slate",
    )

    Surface(
        color = ConsoleSurfaceHigh,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, ConsoleBorder),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "INSPECTOR • ${layer.name.uppercase()}",
                style = MaterialTheme.typography.labelMedium,
                color = SignalCyan,
            )

            // Quick Position Alignment row
            Text("Quick Position", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val alignPresets = if (layer.type == LayerType.TICKER) {
                    listOf(
                        StudioGraphicsMath.LayerAlignPreset.TOP_CENTER,
                        StudioGraphicsMath.LayerAlignPreset.CENTER,
                        StudioGraphicsMath.LayerAlignPreset.BOTTOM_CENTER,
                    )
                } else {
                    StudioGraphicsMath.LayerAlignPreset.entries
                }
                items(alignPresets, key = { it.id }) { preset ->
                    val isNear = kotlin.math.abs(layer.offsetY - preset.offsetY) < 0.04f &&
                        (layer.type == LayerType.TICKER || kotlin.math.abs(layer.offsetX - preset.offsetX) < 0.04f)
                    Surface(
                        color = if (isNear) SignalCyan else ConsoleSurface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, if (isNear) SignalCyan else ConsoleBorder),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable { onAlign(preset) }
                            .testTag("align_layer_${preset.id}"),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isNear) FontWeight.Bold else FontWeight.Normal,
                                color = if (isNear) ObsidianBg else StudioTextPrimary,
                            )
                        }
                    }
                }
            }

            if (layer.type == LayerType.TEXT || layer.type == LayerType.WATERMARK ||
                layer.type == LayerType.LOWER_THIRD || layer.type == LayerType.TICKER
            ) {
                OutlinedTextField(
                    value = layer.text,
                    onValueChange = { onUpdate(layer.copy(text = it)) },
                    label = {
                        Text(
                            when (layer.type) {
                                LayerType.LOWER_THIRD -> "Headline"
                                LayerType.TICKER -> "Ticker Message"
                                else -> "Overlay Text"
                            },
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SignalCyan,
                        unfocusedBorderColor = ConsoleBorder,
                        focusedContainerColor = ObsidianBg,
                        unfocusedContainerColor = ObsidianBg,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (layer.type == LayerType.LOWER_THIRD || layer.type == LayerType.TICKER) {
                    OutlinedTextField(
                        value = layer.subtitle,
                        onValueChange = { onUpdate(layer.copy(subtitle = it)) },
                        label = { Text(if (layer.type == LayerType.TICKER) "Badge Label (e.g. LIVE)" else "Subtitle") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SignalCyan,
                            unfocusedBorderColor = ConsoleBorder,
                            focusedContainerColor = ObsidianBg,
                            unfocusedContainerColor = ObsidianBg,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Backdrop pill", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
                    Switch(
                        checked = layer.showBackground,
                        onCheckedChange = { onUpdate(layer.copy(showBackground = it)) },
                        colors = SwitchDefaults.colors(checkedTrackColor = SignalCyan),
                    )
                }

                // Accent color picker for Lower Third & Ticker
                if (layer.type == LayerType.LOWER_THIRD || layer.type == LayerType.TICKER) {
                    ColorSwatchRow(
                        label = "Accent",
                        swatches = accentSwatches,
                        selectedArgb = layer.accentColorArgb,
                        testTagPrefix = "accent_swatch",
                        onSelect = { onUpdate(layer.copy(accentColorArgb = it)) },
                    )
                }

                // Text color picker for all text layers
                ColorSwatchRow(
                    label = "Text",
                    swatches = accentSwatches,
                    selectedArgb = layer.textColorArgb,
                    testTagPrefix = "text_swatch",
                    onSelect = { onUpdate(layer.copy(textColorArgb = it)) },
                )

                // Backdrop color presets when backdrop is enabled
                if (layer.showBackground) {
                    Text("Backdrop color", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(backdropSwatches, key = { it.second }) { (argb, name) ->
                            val active = layer.bgColorArgb == argb
                            Surface(
                                color = Color(argb),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(if (active) 2.dp else 1.dp, if (active) SignalCyan else ConsoleBorder),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clickable { onUpdate(layer.copy(bgColorArgb = argb)) }
                                    .testTag("bg_swatch_${name.lowercase()}"),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                ) {
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                        color = Color(StudioGraphicsMath.pickContrastForeground(argb.toInt())),
                                    )
                                }
                            }
                        }
                    }
                }

                LabeledSlider(
                    label = "Font Size",
                    valueText = "${layer.fontSizeSp.roundToInt()} sp",
                    value = layer.fontSizeSp,
                    valueRange = 10f..44f,
                    onValueChange = { onUpdate(layer.copy(fontSizeSp = it)) },
                )
            } else {
                Surface(
                    onClick = onChangeImage,
                    shape = RoundedCornerShape(8.dp),
                    color = ConsoleSurfaceHighest,
                    border = BorderStroke(1.dp, ConsoleBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("Replace Image via Photo Picker", style = MaterialTheme.typography.labelLarge, color = SignalCyan)
                    }
                }

                // Image / Logo Edge Crop sliders (rendered in both preview & RTMP FrameCompositor)
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Crop, contentDescription = null, tint = SignalCyan, modifier = Modifier.size(16.dp))
                    Text("Edge Crop", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
                }
                LabeledSlider(
                    label = "Crop Left",
                    valueText = "${(layer.cropLeft * 100).roundToInt()}%",
                    value = layer.cropLeft,
                    valueRange = 0f..0.42f,
                    onValueChange = { onUpdate(layer.copy(cropLeft = it)) },
                )
                LabeledSlider(
                    label = "Crop Right",
                    valueText = "${(layer.cropRight * 100).roundToInt()}%",
                    value = layer.cropRight,
                    valueRange = 0f..0.42f,
                    onValueChange = { onUpdate(layer.copy(cropRight = it)) },
                )
                LabeledSlider(
                    label = "Crop Top",
                    valueText = "${(layer.cropTop * 100).roundToInt()}%",
                    value = layer.cropTop,
                    valueRange = 0f..0.42f,
                    onValueChange = { onUpdate(layer.copy(cropTop = it)) },
                )
                LabeledSlider(
                    label = "Crop Bottom",
                    valueText = "${(layer.cropBottom * 100).roundToInt()}%",
                    value = layer.cropBottom,
                    valueRange = 0f..0.42f,
                    onValueChange = { onUpdate(layer.copy(cropBottom = it)) },
                )
            }

            LabeledSlider(
                label = "Opacity",
                valueText = "${(layer.opacity * 100).roundToInt()}%",
                value = layer.opacity,
                valueRange = 0.1f..1f,
                onValueChange = { onUpdate(layer.copy(opacity = it)) },
            )
            LabeledSlider(
                label = "Scale",
                valueText = "${String.format(java.util.Locale.US, "%.2f", layer.scale)}×",
                value = layer.scale,
                valueRange = 0.25f..3.0f,
                onValueChange = { onUpdate(layer.copy(scale = it)) },
            )
            LabeledSlider(
                label = "Rotation",
                valueText = "${layer.rotationDeg.roundToInt()}°",
                value = layer.rotationDeg,
                valueRange = -180f..180f,
                onValueChange = { onUpdate(layer.copy(rotationDeg = it)) },
            )
            // Layer Animation selector
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.Animation, contentDescription = null, tint = SignalCyan, modifier = Modifier.size(16.dp))
                Text("Animation", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
            }
            val animOptions = if (layer.type == LayerType.TICKER) {
                listOf(LayerAnimation.SCROLL, LayerAnimation.NONE, LayerAnimation.FADE_CYCLE)
            } else {
                listOf(LayerAnimation.NONE, LayerAnimation.PULSE, LayerAnimation.SLIDE_IN, LayerAnimation.FADE_CYCLE)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                animOptions.forEach { anim ->
                    val selected = layer.animation == anim
                    Surface(
                        color = if (selected) SignalCyan else ConsoleSurface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, if (selected) SignalCyan else ConsoleBorder),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable { onUpdate(layer.copy(animation = anim)) }
                            .testTag("layer_anim_${anim.id}"),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                            Text(
                                text = anim.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) ObsidianBg else StudioTextPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            if (layer.animation != LayerAnimation.NONE) {
                LabeledSlider(
                    label = "Animation Speed",
                    valueText = "${String.format(java.util.Locale.US, "%.1f", layer.animationSpeed)}×",
                    value = layer.animationSpeed,
                    valueRange = 0.5f..2.5f,
                    onValueChange = { onUpdate(layer.copy(animationSpeed = it)) },
                )
            }
        }
    }
}

@Composable
private fun ColorSwatchRow(
    label: String,
    swatches: List<Long>,
    selectedArgb: Long,
    testTagPrefix: String,
    onSelect: (Long) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = StudioTextSecondary,
            modifier = Modifier.width(52.dp),
        )
        swatches.forEachIndexed { idx, argb ->
            val active = selectedArgb == argb
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable { onSelect(argb) }
                    .testTag("${testTagPrefix}_$idx"),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (active) 2.5.dp else 1.dp,
                            color = if (active) SignalCyan else ConsoleBorder,
                            shape = CircleShape,
                        ),
                )
            }
        }
    }
}

@Composable
fun CanvasPanel(
    outputFormat: OutputFormat,
    rtmpSettings: RtmpSettings,
    showSafeGrid: Boolean,
    onSelectFormat: (OutputFormat) -> Unit,
    onUpdateSettings: (RtmpSettings) -> Unit,
    onToggleSafeGrid: () -> Unit,
    onApplyStreamPreset: (StreamPreset) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            StudioSectionHeader(
                title = "OUTPUT FORMAT",
                subtitle = "Sets compositing stage & H.264 encoder resolution",
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutputFormat.entries.forEach { format ->
                    val selected = outputFormat == format
                    Surface(
                        color = if (selected) SignalCyanDim else ConsoleSurfaceHigh,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (selected) SignalCyan else ConsoleBorder),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 96.dp)
                            .clickable { onSelectFormat(format) }
                            .testTag("format_${format.id}"),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(
                                        when (format) {
                                            OutputFormat.LANDSCAPE_16_9 -> 44.dp
                                            OutputFormat.PORTRAIT_9_16 -> 20.dp
                                            OutputFormat.SQUARE_1_1 -> 30.dp
                                        },
                                    )
                                    .aspectRatio(format.aspectRatio)
                                    .border(
                                        width = 2.dp,
                                        color = if (selected) SignalCyan else StudioTextSecondary,
                                        shape = RoundedCornerShape(3.dp),
                                    ),
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = format.shortLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selected) StudioTextPrimary else StudioTextSecondary,
                            )
                            Text(
                                text = "${format.width}×${format.height}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextSecondary,
                            )
                        }
                    }
                }
            }
        }

        item {
            Surface(
                color = ConsoleSurfaceHigh,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ConsoleBorder),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("ENCODER PROFILE (H.264 / AAC)", style = MaterialTheme.typography.labelMedium, color = SignalCyan)

                    PresetRow(
                        label = "Video Bitrate",
                        options = listOf(1500, 2500, 3500, 4500, 6000),
                        selected = rtmpSettings.videoBitrateKbps,
                        formatOption = { "${it / 1000f}".trimEnd('0').trimEnd('.') + "M" },
                        onSelect = { onUpdateSettings(rtmpSettings.copy(videoBitrateKbps = it)) },
                    )
                    PresetRow(
                        label = "Frame Rate",
                        options = listOf(24, 30, 60),
                        selected = rtmpSettings.fps,
                        formatOption = { "$it fps" },
                        onSelect = { onUpdateSettings(rtmpSettings.copy(fps = it)) },
                    )
                    PresetRow(
                        label = "Audio Bitrate",
                        options = listOf(64, 96, 128, 192),
                        selected = rtmpSettings.audioBitrateKbps,
                        formatOption = { "${it}k" },
                        onSelect = { onUpdateSettings(rtmpSettings.copy(audioBitrateKbps = it)) },
                    )
                    PresetRow(
                        label = "Keyframe Interval (GOP)",
                        options = listOf(1, 2, 3, 4),
                        selected = rtmpSettings.safeKeyframeIntervalSec(),
                        formatOption = { "${it}s" },
                        onSelect = { onUpdateSettings(rtmpSettings.copy(keyframeIntervalSec = it)) },
                    )
                }
            }
        }

        // Facebook-Compatible Streaming Presets
        item {
            Surface(
                color = ConsoleSurfaceHigh,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ConsoleBorder),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("FACEBOOK LIVE PRESETS", style = MaterialTheme.typography.labelMedium, color = SignalCyan)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(StreamPreset.entries, key = { it.id }) { preset ->
                            val active = outputFormat == preset.format &&
                                rtmpSettings.videoBitrateKbps == preset.videoBitrateKbps &&
                                rtmpSettings.fps == preset.fps &&
                                rtmpSettings.safeKeyframeIntervalSec() == preset.keyframeIntervalSec
                            Surface(
                                color = if (active) SignalCyanDim else ConsoleSurface,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (active) SignalCyan else ConsoleBorder),
                                modifier = Modifier
                                    .heightIn(min = 56.dp)
                                    .clickable { onApplyStreamPreset(preset) }
                                    .testTag("stream_preset_${preset.id}"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = preset.shortLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (active) SignalCyan else StudioTextPrimary,
                                    )
                                    Text(
                                        text = preset.description,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StudioTextSecondary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Surface(
                color = ConsoleSurfaceHigh,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ConsoleBorder),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.GridOn, contentDescription = null, tint = SignalCyan, modifier = Modifier.size(18.dp))
                        Column {
                            Text("Safe-Area & Thirds Grid", style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
                            Text("Overlay only — never rendered into output stream", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
                        }
                    }
                    Switch(
                        checked = showSafeGrid,
                        onCheckedChange = { onToggleSafeGrid() },
                        colors = SwitchDefaults.colors(checkedTrackColor = SignalCyan),
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetRow(
    label: String,
    options: List<Int>,
    selected: Int,
    formatOption: (Int) -> String,
    onSelect: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            options.forEach { value ->
                val active = value == selected
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) SignalCyan else ConsoleSurface,
                    border = BorderStroke(1.dp, if (active) SignalCyan else ConsoleBorder),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable { onSelect(value) },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = formatOption(value),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) ObsidianBg else StudioTextPrimary,
                        )
                    }
                }
            }
        }
    }
}
