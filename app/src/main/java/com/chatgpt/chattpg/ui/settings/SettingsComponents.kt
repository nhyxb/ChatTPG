package com.chatgpt.chattpg.ui.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chatgpt.chattpg.ui.components.CircleIconButton
import com.chatgpt.chattpg.ui.components.RoundedTabs
import com.chatgpt.chattpg.ui.theme.LocalChatColors

@Composable
fun SettingsTopBar(
    title: String,
    onBack: () -> Unit,
    onInfo: (() -> Unit)? = null
) {
    val colors = LocalChatColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(80.dp)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        CircleIconButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "返回",
            onClick = onBack,
            size = 54.dp,
            iconSize = 28.dp,
            modifier = Modifier.align(Alignment.CenterStart)
        )
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 56.dp)
        )
        if (onInfo != null) {
            CircleIconButton(
                icon = Icons.Outlined.Info,
                contentDescription = "关于",
                onClick = onInfo,
                size = 54.dp,
                iconSize = 28.dp,
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        } else {
            Spacer(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(54.dp)
            )
        }
    }
}

@Composable
fun SettingsGroupCard(
    modifier: Modifier = Modifier,
    corner: Int = 26,
    content: @Composable () -> Unit
) {
    val colors = LocalChatColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(corner.dp))
            .background(colors.card)
    ) {
        content()
    }
}

@Composable
fun SettingRow(
    icon: ImageVector? = null,
    iconColor: Color = LocalChatColors.current.primaryButton,
    title: String,
    subtitle: String? = null,
    showChevron: Boolean = true,
    trailing: @Composable (() -> Unit)? = null,
    showDivider: Boolean = false,
    onClick: () -> Unit = {}
) {
    val colors = LocalChatColors.current
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 20.dp, vertical = if (subtitle != null) 16.dp else 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                SettingIcon(icon, iconColor)
                Spacer(Modifier.width(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = subtitle,
                        color = colors.textSecondary,
                        fontSize = 15.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(10.dp))
                trailing()
            }
            if (showChevron) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        if (showDivider) {
            SettingDivider(hasIcon = icon != null)
        }
    }
}

@Composable
internal fun SettingIcon(icon: ImageVector, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.size(27.dp).drawBehind {
            drawCircle(color, radius = 16.dp.toPx())
        },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SettingDivider(hasIcon: Boolean = false) {
    Box(
        Modifier.fillMaxWidth().padding(start = if (hasIcon) 67.dp else 20.dp, end = 20.dp)
            .height(0.5.dp).background(LocalChatColors.current.divider)
    )
}

@Composable
fun SettingSwitchRow(
    icon: ImageVector? = null,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    showDivider: Boolean = true
) {
    val colors = LocalChatColors.current
    SettingRow(
        icon = icon,
        title = title,
        subtitle = subtitle,
        showChevron = false,
        showDivider = showDivider,
        trailing = {
            Switch(
                checked = checked,
                modifier = Modifier.graphicsLayer { scaleX = 0.88f; scaleY = 0.83f },
                thumbContent = {},
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = colors.primaryButton,
                    uncheckedThumbColor = Color.White,
                    uncheckedTrackColor = if (colors.isDark) Color(0xFF65656A) else Color(0xFFACADB5),
                    uncheckedBorderColor = Color.Transparent
                )
            )
        },
        onClick = { onCheckedChange(!checked) }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingSliderRow(
    title: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit,
    showDivider: Boolean = true
) {
    val colors = LocalChatColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = colors.textPrimary, fontSize = 17.sp, modifier = Modifier.weight(1f))
            Text(valueText, color = colors.accent, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
        val interaction = remember { MutableInteractionSource() }
        Slider(
            interactionSource = interaction,
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            thumb = {
                val pressed by interaction.collectIsPressedAsState()
                val dragging by interaction.collectIsDraggedAsState()
                val scale by animateFloatAsState(
                    if (dragging || pressed) 1.26f else 1f, spring(0.68f, 520f), label = "sliderThumb"
                )
                Box(
                    Modifier.size(20.dp).graphicsLayer { scaleX = scale; scaleY = scale }
                        .background(colors.primaryButton, CircleShape)
                )
            },
            track = {
                val fraction = (value - valueRange.start) / (valueRange.endInclusive - valueRange.start)
                Box(Modifier.fillMaxWidth().height(5.dp).background(colors.divider, CircleShape)) {
                    Box(
                        Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(5.dp)
                            .background(colors.primaryButton, CircleShape)
                    )
                }
            }
        )
    }
    if (showDivider) {
        SettingDivider()
    }
}

@Composable
fun SettingChoiceRow(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    showDivider: Boolean = true
) {
    val colors = LocalChatColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Text(title, color = colors.textPrimary, fontSize = 17.sp)
        Spacer(Modifier.height(10.dp))
        RoundedTabs(options, selectedIndex, onSelect)
    }
    if (showDivider) {
        SettingDivider()
    }
}

@Composable
fun SettingsSectionLabel(text: String) {
    Text(
        text = text,
        color = LocalChatColors.current.textSecondary,
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(start = 24.dp, top = 20.dp, bottom = 10.dp)
    )
}
