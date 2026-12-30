package com.morezageek.swiftsms.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.morezageek.swiftsms.data.local.FilterCategory
import com.morezageek.swiftsms.data.local.FilterMatchType
import com.morezageek.swiftsms.data.model.SimInfo
import com.morezageek.swiftsms.data.preferences.BubbleStyle
import com.morezageek.swiftsms.ui.strings.AppStrings
import com.morezageek.swiftsms.util.LinkExtractor
import com.morezageek.swiftsms.util.PhoneNumberMatcher
import com.morezageek.swiftsms.util.TextDirectionHelper
import kotlin.math.absoluteValue

private val avatarPalette = listOf(
    Color(0xFF0F6CBD),
    Color(0xFF0D8A6A),
    Color(0xFF6B4EFF),
    Color(0xFFD95338),
    Color(0xFFC57B00),
    Color(0xFFC62F6B),
    Color(0xFF00838F),
    Color(0xFF558B2F)
)

@Composable
fun AvatarCircle(
    displayName: String,
    address: String,
    size: Dp = 46.dp,
    modifier: Modifier = Modifier
) {
    val seed = (address.ifBlank { displayName }).hashCode().absoluteValue
    val bgColor = avatarPalette[seed % avatarPalette.size]
    val isDarkSurface = MaterialTheme.colorScheme.background.red * 0.299f +
        MaterialTheme.colorScheme.background.green * 0.587f +
        MaterialTheme.colorScheme.background.blue * 0.114f < 0.5f
    val fgColor = if (isDarkSurface) {
        androidx.compose.ui.graphics.lerp(bgColor, Color.White, 0.32f)
    } else {
        bgColor
    }
    val firstChar = displayName.trim().firstOrNull { it.isLetter() }?.uppercaseChar()?.toString()

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor.copy(alpha = if (isDarkSurface) 0.24f else 0.18f))
            .then(
                Modifier.drawBehind {
                    drawCircle(
                        color = fgColor.copy(alpha = if (isDarkSurface) 0.42f else 0.32f),
                        radius = size.toPx() / 2f - 0.75.dp.toPx(),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                    )
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        if (firstChar != null) {
            Text(
                text = firstChar,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = fgColor
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(size * 0.52f)
            )
        }
    }
}

@Composable
fun SimBadgeChip(
    simSlot: Int?,
    simDisplayName: String?,
    isPersian: Boolean,
    showCarrier: Boolean = false,
    compactNumberOnly: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (simSlot == null) return
    val isSim1 = simSlot == 1
    val isDarkSurface = MaterialTheme.colorScheme.background.red * 0.299f +
        MaterialTheme.colorScheme.background.green * 0.587f +
        MaterialTheme.colorScheme.background.blue * 0.114f < 0.5f
    val badgeColor = if (isDarkSurface) {
        if (isSim1) Color(0xFF4EE4B8) else Color(0xFFB79CFF)
    } else {
        if (isSim1) Color(0xFF0D8A6A) else Color(0xFF7A4CE0)
    }
    val label = if (compactNumberOnly) {
        simSlot.toString()
    } else {
        buildString {
            append(if (isPersian) "سیم $simSlot" else "SIM $simSlot")
            if (showCarrier && !simDisplayName.isNullOrBlank() &&
                !simDisplayName.equals("SIM $simSlot", ignoreCase = true)
            ) {
                append(" • ")
                append(simDisplayName.take(12))
            }
        }
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = badgeColor.copy(alpha = if (isDarkSurface) 0.18f else 0.14f)
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compactNumberOnly) 5.dp else 6.dp,
                vertical = 1.5.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.SimCard,
                contentDescription = null,
                tint = badgeColor,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun HighlightedText(
    text: String,
    query: String,
    style: TextStyle,
    color: Color,
    highlightColor: Color = MaterialTheme.colorScheme.primaryContainer,
    highlightTextColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    linkColor: Color = MaterialTheme.colorScheme.primary,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    autoRtl: Boolean = false,
    clickableLinks: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val annotated: AnnotatedString = remember(text, query, highlightColor, highlightTextColor, linkColor, clickableLinks) {
        val trimmed = query.trim()
        val links = if (clickableLinks) LinkExtractor.extractLinks(text) else emptyList()
        if (trimmed.isBlank() && links.isEmpty()) {
            AnnotatedString(text)
        } else {
            buildAnnotatedString {
                append(text)
                if (links.isNotEmpty()) {
                    val linkStyles = TextLinkStyles(
                        style = SpanStyle(
                            color = linkColor,
                            textDecoration = TextDecoration.Underline,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    for (link in links) {
                        addLink(
                            url = LinkAnnotation.Url(
                                url = link.url,
                                styles = linkStyles,
                                linkInteractionListener = {
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link.url)).apply {
                                            addCategory(Intent.CATEGORY_BROWSABLE)
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(intent)
                                    }
                                }
                            ),
                            start = link.start,
                            end = link.end
                        )
                    }
                }
                if (trimmed.isNotBlank()) {
                    val lowerText = PhoneNumberMatcher.toLatinDigits(text).lowercase()
                    val lowerQuery = PhoneNumberMatcher.toLatinDigits(trimmed).lowercase()
                    var startIndex = 0
                    while (startIndex < lowerText.length) {
                        val found = lowerText.indexOf(lowerQuery, startIndex)
                        if (found < 0) break
                        val end = (found + lowerQuery.length).coerceAtMost(text.length)
                        addStyle(
                            style = SpanStyle(
                                background = highlightColor,
                                color = highlightTextColor,
                                fontWeight = FontWeight.Bold
                            ),
                            start = found,
                            end = end
                        )
                        startIndex = end.coerceAtLeast(found + 1)
                    }
                }
            }
        }
    }

    if (autoRtl) {
        val isRtl = remember(text) { TextDirectionHelper.isRtlText(text) }
        val resolvedDirection = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
        val resolvedStyle = style.copy(
            textDirection = if (isRtl) TextDirection.Rtl else TextDirection.Ltr,
            textAlign = if (isRtl) TextAlign.Right else TextAlign.Left
        )
        CompositionLocalProvider(LocalLayoutDirection provides resolvedDirection) {
            Text(
                text = annotated,
                style = resolvedStyle,
                color = color,
                maxLines = maxLines,
                overflow = overflow,
                modifier = modifier
            )
        }
    } else {
        Text(
            text = annotated,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = overflow,
            modifier = modifier
        )
    }
}

fun bubbleShapeFor(style: BubbleStyle, isIncoming: Boolean): Shape = when (style) {
    BubbleStyle.MODERN_ROUNDED -> if (isIncoming) {
        RoundedCornerShape(topStart = 6.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 20.dp)
    } else {
        RoundedCornerShape(topStart = 20.dp, topEnd = 6.dp, bottomEnd = 20.dp, bottomStart = 20.dp)
    }

    BubbleStyle.MESSENGER_TAIL -> if (isIncoming) {
        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 4.dp)
    } else {
        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 4.dp, bottomStart = 20.dp)
    }

    BubbleStyle.CLASSIC -> if (isIncoming) {
        RoundedCornerShape(topStart = 2.dp, topEnd = 6.dp, bottomEnd = 6.dp, bottomStart = 6.dp)
    } else {
        RoundedCornerShape(topStart = 6.dp, topEnd = 2.dp, bottomEnd = 6.dp, bottomStart = 6.dp)
    }

    BubbleStyle.MINIMAL_OUTLINED -> RoundedCornerShape(14.dp)
    BubbleStyle.PILL -> RoundedCornerShape(28.dp)
    BubbleStyle.GRADIENT -> if (isIncoming) {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 6.dp)
    } else {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 6.dp, bottomStart = 18.dp)
    }
    BubbleStyle.ELEVATED_CARD -> RoundedCornerShape(14.dp)
    BubbleStyle.FLAT_ACCENT -> RoundedCornerShape(4.dp)
}

/**
 * Shared styled chat bubble container used in both ChatScreen and Appearance Live Preview
 * so every BubbleStyle looks genuinely distinct and 100% consistent.
 */
@Composable
fun ChatBubbleSurface(
    style: BubbleStyle,
    isIncoming: Boolean,
    isFocusedHighlight: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable (contentColor: Color, linkColor: Color) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val shape = bubbleShapeFor(style, isIncoming)

    val containerColor = when (style) {
        BubbleStyle.MODERN_ROUNDED -> if (isIncoming) scheme.surfaceContainerHigh else scheme.primary
        BubbleStyle.MESSENGER_TAIL -> if (isIncoming) scheme.surfaceContainer else scheme.primary
        BubbleStyle.CLASSIC -> if (isIncoming) scheme.surfaceContainer else scheme.primary
        BubbleStyle.MINIMAL_OUTLINED -> scheme.surface
        BubbleStyle.PILL -> if (isIncoming) scheme.secondaryContainer else scheme.primaryContainer
        BubbleStyle.GRADIENT -> Color.Transparent
        BubbleStyle.ELEVATED_CARD -> scheme.surfaceContainer
        BubbleStyle.FLAT_ACCENT -> if (isIncoming) scheme.surfaceContainer else scheme.primaryContainer.copy(alpha = 0.65f)
    }

    val contentColor = when (style) {
        BubbleStyle.MODERN_ROUNDED, BubbleStyle.MESSENGER_TAIL, BubbleStyle.CLASSIC, BubbleStyle.GRADIENT ->
            if (isIncoming) scheme.onSurface else scheme.onPrimary
        BubbleStyle.MINIMAL_OUTLINED ->
            if (isIncoming) scheme.onSurface else scheme.primary
        BubbleStyle.PILL ->
            if (isIncoming) scheme.onSecondaryContainer else scheme.onPrimaryContainer
        BubbleStyle.ELEVATED_CARD -> scheme.onSurface
        BubbleStyle.FLAT_ACCENT ->
            if (isIncoming) scheme.onSurface else scheme.onPrimaryContainer
    }

    val linkColor = when (style) {
        BubbleStyle.MODERN_ROUNDED, BubbleStyle.MESSENGER_TAIL, BubbleStyle.CLASSIC, BubbleStyle.GRADIENT ->
            if (isIncoming) scheme.primary else scheme.onPrimary
        else -> scheme.primary
    }

    val border = when {
        isFocusedHighlight -> BorderStroke(2.dp, scheme.tertiary)
        style == BubbleStyle.MINIMAL_OUTLINED -> BorderStroke(
            width = 1.8.dp,
            color = if (isIncoming) scheme.outline else scheme.primary
        )
        style == BubbleStyle.CLASSIC -> BorderStroke(
            width = 1.dp,
            color = if (isIncoming) scheme.outlineVariant else scheme.primary
        )
        style == BubbleStyle.MESSENGER_TAIL && isIncoming -> BorderStroke(1.dp, scheme.outlineVariant)
        style == BubbleStyle.GRADIENT && isIncoming -> BorderStroke(1.dp, scheme.outlineVariant)
        style == BubbleStyle.ELEVATED_CARD -> BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.85f))
        style == BubbleStyle.FLAT_ACCENT -> BorderStroke(0.8.dp, scheme.outlineVariant.copy(alpha = 0.6f))
        else -> null
    }

    val shadowElevation = when (style) {
        BubbleStyle.ELEVATED_CARD -> 4.dp
        BubbleStyle.MODERN_ROUNDED, BubbleStyle.MESSENGER_TAIL -> 1.dp
        else -> 0.dp
    }

    val gradientBrush = if (style == BubbleStyle.GRADIENT) {
        if (isIncoming) {
            androidx.compose.ui.graphics.Brush.linearGradient(
                colors = listOf(scheme.surfaceContainer, scheme.surfaceContainerHigh)
            )
        } else {
            androidx.compose.ui.graphics.Brush.linearGradient(
                colors = listOf(scheme.primary, scheme.tertiary)
            )
        }
    } else null

    Surface(
        modifier = modifier,
        shape = shape,
        color = containerColor,
        border = border,
        shadowElevation = shadowElevation,
        tonalElevation = 0.dp
    ) {
        val bgModifier = if (gradientBrush != null) {
            Modifier.background(gradientBrush)
        } else {
            Modifier
        }

        val hasAccentBar = style == BubbleStyle.ELEVATED_CARD || style == BubbleStyle.FLAT_ACCENT
        val stripeColor = if (isIncoming) scheme.secondary else scheme.primary
        val stripeWidth = if (style == BubbleStyle.FLAT_ACCENT) 4.dp else 3.5.dp
        val layoutDir = LocalLayoutDirection.current

        val innerModifier = bgModifier.then(
            if (hasAccentBar) {
                Modifier
                    .drawBehind {
                        val pxWidth = stripeWidth.toPx()
                        val drawOnLeft = if (layoutDir == LayoutDirection.Rtl) !isIncoming else isIncoming
                        val x = if (drawOnLeft) 0f else size.width - pxWidth
                        drawRect(
                            color = stripeColor,
                            topLeft = androidx.compose.ui.geometry.Offset(x, 0f),
                            size = androidx.compose.ui.geometry.Size(pxWidth, size.height)
                        )
                    }
                    .padding(
                        start = if (isIncoming) stripeWidth else 0.dp,
                        end = if (!isIncoming) stripeWidth else 0.dp
                    )
            } else {
                Modifier
            }
        )

        Box(modifier = innerModifier) {
            content(contentColor, linkColor)
        }
    }
}

@Composable
fun SimPickerDialog(
    sims: List<SimInfo>,
    strings: AppStrings,
    onSelectSim: (SimInfo) -> Unit,
    onDismiss: () -> Unit
) {
    // Always present SIM 1 and SIM 2 clearly if dual SIM, or the detected SIM list
    val displaySims = remember(sims) {
        if (sims.isEmpty()) {
            listOf(
                SimInfo(-1, 1, "SIM 1", ""),
                SimInfo(-1, 2, "SIM 2", "")
            )
        } else {
            sims
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.SimCard,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = strings.chooseSimTitle,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = strings.chooseSimSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                displaySims.forEach { sim ->
                    val simColor = if (sim.slotNumber == 1) Color(0xFF0D8A6A) else Color(0xFF7A4CE0)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectSim(sim) },
                        shape = RoundedCornerShape(14.dp),
                        color = simColor.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, simColor.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(simColor.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${sim.slotNumber}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = simColor
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sim.shortLabel(strings.isPersian),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (sim.phoneNumber.isNotBlank()) {
                                    Text(
                                        text = sim.phoneNumber,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}

@Composable
fun AddFilterRuleDialog(
    strings: AppStrings,
    initialAddress: String = "",
    initialCategory: FilterCategory = FilterCategory.SPAM,
    onConfirm: (pattern: String, matchType: FilterMatchType, category: FilterCategory, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    val suggestedPrefix = remember(initialAddress) {
        if (initialAddress.isNotBlank()) PhoneNumberMatcher.extractSuggestedPrefix(initialAddress) else ""
    }
    var category by remember { mutableStateOf(initialCategory) }
    var matchType by remember {
        mutableStateOf(
            if (initialAddress.isBlank() || suggestedPrefix != PhoneNumberMatcher.normalize(initialAddress)) {
                FilterMatchType.PREFIX
            } else {
                FilterMatchType.EXACT
            }
        )
    }
    var pattern by remember {
        mutableStateOf(
            if (matchType == FilterMatchType.PREFIX && suggestedPrefix.isNotBlank()) suggestedPrefix else initialAddress
        )
    }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (category == FilterCategory.BLOCKED) Icons.Rounded.Block else Icons.Rounded.Report,
                contentDescription = null,
                tint = if (category == FilterCategory.BLOCKED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(strings.addPrefixRule) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = category == FilterCategory.SPAM,
                        onClick = { category = FilterCategory.SPAM },
                        label = { Text(strings.spam) }
                    )
                    FilterChip(
                        selected = category == FilterCategory.BLOCKED,
                        onClick = { category = FilterCategory.BLOCKED },
                        label = { Text(strings.blocked) }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterMatchType.entries.forEach { type ->
                        FilterChip(
                            selected = matchType == type,
                            onClick = {
                                matchType = type
                                if (initialAddress.isNotBlank()) {
                                    pattern = if (type == FilterMatchType.PREFIX) {
                                        suggestedPrefix
                                    } else {
                                        initialAddress
                                    }
                                }
                            },
                            label = {
                                Text(
                                    text = when (type) {
                                        FilterMatchType.PREFIX -> if (strings.isPersian) "سرشماره" else "Prefix"
                                        FilterMatchType.EXACT -> if (strings.isPersian) "دقیق" else "Exact"
                                        FilterMatchType.CONTAINS -> if (strings.isPersian) "شامل" else "Contains"
                                    },
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }

                OutlinedTextField(
                    value = pattern,
                    onValueChange = { pattern = it },
                    label = { Text(strings.patternHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(strings.noteHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = pattern.trim().isNotEmpty(),
                onClick = {
                    onConfirm(pattern.trim(), matchType, category, note.trim())
                    onDismiss()
                }
            ) {
                Text(strings.add)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}
