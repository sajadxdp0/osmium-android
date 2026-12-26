package com.sajadxdp.osmium

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal fun urlHost(raw: String): String {
    if (raw.isBlank()) return ""
    val uri = Uri.parse(raw)
    return uri.host?.takeIf { it.isNotBlank() }?.removePrefix("www.") ?: raw.substringBefore('/')
}

internal fun urlScheme(raw: String): String = Uri.parse(raw).scheme?.lowercase().orEmpty()

internal fun entryLabel(entry: OsmiumEntry): String = entry.title.ifBlank { urlHost(entry.url).ifBlank { entry.url } }

@Composable
internal fun SiteGlyph(label: String, size: Int = 40) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.size(size.dp).clearAndSetSemantics {},
    ) {
        Box(contentAlignment = Alignment.Center) {
            SiteInitial(label, MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
internal fun SiteInitial(label: String, color: Color) {
    // A decorative initial must not split a supplementary Unicode character or
    // contribute an extra, out-of-order syllable to the parent TalkBack label.
    val initial = remember(label) {
        val start = label.indexOfFirst { !it.isWhitespace() }
        if (start < 0) "•" else String(Character.toChars(Character.toUpperCase(label.codePointAt(start))))
    }
    Text(
        initial, Modifier.clearAndSetSemantics {}, maxLines = 1,
        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color,
    )
}

@Composable
internal fun CollectionRow(
    index: Int,
    count: Int,
    label: String,
    summary: String,
    leading: @Composable () -> Unit,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    selected: Boolean? = null,
    fileSize: String? = null,
) {
    val shapes = ListItemDefaults.segmentedShapes(index, count)
    val colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    val headline: @Composable () -> Unit = {
        Text(label, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
    }
    val supporting: @Composable () -> Unit = {
        val style = MaterialTheme.typography.bodyMedium
        if (fileSize == null) {
            Text(
                summary, style = style.copy(textDirection = TextDirection.Ltr),
                maxLines = 1, overflow = TextOverflow.MiddleEllipsis,
            )
        } else {
            // Wrap at the field boundary, never inside a file type or size.
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(summary, Modifier.padding(end = 8.dp).alignByBaseline(), style = style)
                Text(fileSize, Modifier.alignByBaseline(), style = style.copy(fontFeatureSettings = "tnum"))
            }
        }
    }
    if (selected == null) {
        SegmentedListItem(
            onClick = onClick, shapes = shapes, colors = colors, leadingContent = leading,
            supportingContent = supporting, trailingContent = trailing, content = headline,
        )
    } else {
        SegmentedListItem(
            selected = selected, onClick = onClick, shapes = shapes, colors = colors,
            leadingContent = leading, supportingContent = supporting, content = headline,
        )
    }
}

@Composable
internal fun OsmiumSearchField(
    state: TextFieldState,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    description: String = placeholder,
    focusRequester: FocusRequester? = null,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    Surface(
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
        shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                Icon(
                    leadingIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(12.dp))
            }
            BasicTextField(
                state = state,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).then(
                    if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier,
                ).semantics { this.contentDescription = description },
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = TextStyle(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onKeyboardAction = {
                    keyboard?.hide()
                    focusManager.clearFocus()
                },
                decorator = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (state.text.isEmpty()) {
                            Text(
                                placeholder,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clearAndSetSemantics {},
                            )
                        }
                        inner()
                    }
                },
            )
            if (state.text.isNotEmpty()) {
                IconButton(onClick = { state.setTextAndPlaceCursorAtEnd("") }, modifier = Modifier.size(48.dp)) {
                    Icon(OsmiumIcons.Close, "Clear search", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
internal fun PanelHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
            Icon(OsmiumIcons.Back, "Back", modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(4.dp))
        Column(Modifier.weight(1f).semantics { heading() }) {
            Text(
                title,
                style = MaterialTheme.typography.titleLargeEmphasized,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        trailing()
    }
}

@Composable
internal fun DialogCancelButton(onDismiss: () -> Unit) {
    TextButton(onClick = onDismiss) { Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
internal fun SectionLabel(label: String, modifier: Modifier = Modifier) {
    Text(
        label,
        modifier = modifier.padding(start = 6.dp, top = 10.dp, bottom = 7.dp).semantics { heading() },
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
internal fun SettingTile(
    icon: ImageVector,
    title: String,
    detail: String,
    enabled: Boolean = true,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: (() -> Unit)? = null,
) {
    val action = if (onClick == null) Modifier else Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    SettingRow(icon, title, detail, action, iconTint) {
        if (onClick != null) Icon(OsmiumIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun SettingSwitch(
    icon: ImageVector,
    title: String,
    detail: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val action = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
    SettingRow(icon, title, detail, action, MaterialTheme.colorScheme.onSurfaceVariant) {
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    detail: String,
    modifier: Modifier,
    iconTint: Color,
    trailing: @Composable () -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    val width = LocalPaneWidth.current.takeIf { it > 0.dp } ?: LocalWindowInfo.current.containerDpSize.width
    Row(
        modifier = Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceContainerLow)
            .then(modifier).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Share the same text column for actions and switches. On narrow panes
        // give the decorative icon's space to large text, not to a smaller switch.
        if (width >= 320.dp * LocalDensity.current.fontScale) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.size(40.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = iconTint) }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLargeEmphasized)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}

@Composable
internal fun ChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    detail: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        ) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = CircleShape, modifier = Modifier.size(76.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(30.dp))
                }
            }
            Text(
                title,
                style = MaterialTheme.typography.titleLargeEmphasized,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                androidx.compose.material3.FilledTonalButton(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}
