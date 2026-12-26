package com.chatgpt.chattpg.ui.components

import android.graphics.drawable.AnimatedVectorDrawable
import android.os.Build
import android.widget.ImageView
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.chatgpt.chattpg.R
import com.chatgpt.chattpg.ui.theme.LocalChatColors
import com.chatgpt.chattpg.ui.theme.OneUiStandard

/** Floating windows on Android 15 otherwise fit the frame to the bars a second time. */
@Composable
internal fun FullScreenDialogBars(dark: Boolean) {
    val view = LocalView.current
    val window = (view.parent as? DialogWindowProvider)?.window ?: return
    LaunchedEffect(window, dark) {
        if (Build.VERSION.SDK_INT >= 30) {
            window.attributes = window.attributes.apply { setFitInsetsTypes(0) }
        }
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
}

@Composable
internal fun Modifier.floatingField(focused: Boolean, shape: Shape = CircleShape): Modifier {
    val colors = LocalChatColors.current
    val outline by animateColorAsState(
        if (focused) colors.accent else colors.border.copy(alpha = 0.45f),
        tween(190, easing = OneUiStandard), label = "fieldOutline"
    )
    return shadow(if (colors.isDark) 0.dp else 3.dp, shape, clip = false)
        .clip(shape).background(colors.composer).border(1.dp, outline, shape)
}

/** Use the library's two-part path animation directly, with a fresh drawable per selection. */
@Composable
internal fun OneUiCheck() {
    val colors = LocalChatColors.current
    AndroidView(
        modifier = Modifier.size(23.dp).background(colors.primaryButton, CircleShape),
        factory = { context ->
            ImageView(context).apply {
                contentDescription = "已选择"
                setImageResource(R.drawable.oui_des_list_item_selected_avd)
                if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
                    (drawable as AnimatedVectorDrawable).start()
                }
            }
        }
    )
}

/** Compose adaptation of oneui-design's RoundedTabLayout (40dp track, 2dp inset). */
@Composable
internal fun RoundedTabs(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    val colors = LocalChatColors.current
    val layoutDirection = LocalLayoutDirection.current
    val position by animateFloatAsState(
        selectedIndex.toFloat(), spring(dampingRatio = 0.82f, stiffness = 480f), label = "roundedTab"
    )
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(if (colors.isDark) Color(0xFF47474A) else Color(0xFFE4E4E7))
            .padding(2.dp).selectableGroup()
    ) {
        Box(Modifier.matchParentSize()) {
            Box(
                Modifier.fillMaxWidth(1f / options.size).fillMaxHeight()
                    .graphicsLayer {
                        translationX = size.width * position * if (layoutDirection == LayoutDirection.Ltr) 1f else -1f
                    }
                    .background(colors.primaryButton, RoundedCornerShape(18.dp))
            )
        }
        Row {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val ink by animateColorAsState(
                    if (selected) Color.White else colors.textPrimary,
                    tween(160), label = "tabText"
                )
                Box(
                    Modifier.weight(1f).defaultMinSize(minHeight = 36.dp)
                        .clip(CircleShape).selectable(selected, role = Role.Tab) { onSelect(index) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label, color = ink, fontSize = 14.sp, textAlign = TextAlign.Center,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
    }
}
