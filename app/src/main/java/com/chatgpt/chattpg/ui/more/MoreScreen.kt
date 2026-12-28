package com.chatgpt.chattpg.ui.more

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chatgpt.chattpg.R
import com.chatgpt.chattpg.data.model.Conversation
import com.chatgpt.chattpg.ui.components.floatingField
import com.chatgpt.chattpg.ui.components.pressBounce
import com.chatgpt.chattpg.ui.icons.micOutlineIcon
import com.chatgpt.chattpg.ui.singularity.SingularityController
import com.chatgpt.chattpg.ui.singularity.SingularitySwitchCanvas
import com.chatgpt.chattpg.ui.theme.LocalChatColors
import com.chatgpt.chattpg.ui.theme.rememberRevealTimeline
import com.chatgpt.chattpg.ui.theme.reveal

internal enum class MoreAction(val title: String, val icon: Int) {
    FILES("资料空间", R.drawable.more_files),
    IMAGES("图像", R.drawable.more_images),
    NEW_CHAT("新聊天", R.drawable.more_chat),
    SYNC("服务端同步", R.drawable.more_sync),
    CUSTOMIZE("自定义", R.drawable.more_customize),
    DATA("数据管理", R.drawable.more_data)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MoreScreen(
    conversations: List<Conversation>,
    onAction: (MoreAction) -> Unit,
    onOpenChat: (String) -> Unit,
    onToast: (String) -> Unit,
    singularity: SingularityController,
    darkTheme: Boolean,
    onSingularityDarkChange: (Boolean) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    BackHandler(query.isNotEmpty()) {
        query = ""
        focusManager.clearFocus()
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        AnimatedContent(
            targetState = query.isNotBlank() || (focused && WindowInsets.isImeVisible),
            transitionSpec = { fadeIn(tween(155, 15)) togetherWith fadeOut(tween(125)) },
            modifier = Modifier.weight(1f).fillMaxWidth(),
            label = "moreSearch"
        ) { searching ->
            if (searching) {
                val results = remember(conversations, query) { conversations.searchChats(query) }
                if (results.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(if (query.isBlank()) "还没有聊天记录" else "没有找到相关聊天", color = LocalChatColors.current.textSecondary)
                    }
                } else {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 12.dp)) {
                        if (query.isBlank()) {
                            item {
                                Text("聊天记录", color = LocalChatColors.current.textSecondary, fontSize = 14.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp))
                            }
                        }
                        items(results, key = { it.id }) { chat ->
                            Text(
                                chat.title, color = LocalChatColors.current.textPrimary, fontSize = 17.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.animateItem().fillMaxWidth().pressBounce(pressedScale = 0.98f) {
                                    focusManager.clearFocus()
                                    onOpenChat(chat.id)
                                }.padding(horizontal = 10.dp, vertical = 15.dp)
                            )
                        }
                    }
                }
            } else {
                ActionGrid(onAction, singularity, darkTheme, onSingularityDarkChange)
            }
        }
        SearchBar(query, { query = it }, focused, { focused = it }, onToast)
    }
}

private sealed interface MoreTile {
    data class Action(val action: MoreAction) : MoreTile
    data object Singularity : MoreTile
}

private fun buildMoreRows(columns: Int): List<List<MoreTile>> {
    val tiles: List<MoreTile> = MoreAction.entries.map { MoreTile.Action(it) } + MoreTile.Singularity
    val rows = mutableListOf<MutableList<MoreTile>>()
    var used = 0
    for (tile in tiles) {
        val span = if (tile is MoreTile.Singularity) 2 else 1
        if (rows.isEmpty() || used + span > columns) {
            rows += mutableListOf<MoreTile>()
            used = 0
        }
        rows.last() += tile
        used += span
    }
    return rows
}

@Composable
private fun ActionGrid(
    onAction: (MoreAction) -> Unit,
    singularity: SingularityController,
    darkTheme: Boolean,
    onSingularityDarkChange: (Boolean) -> Unit
) {
    val colors = LocalChatColors.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = if (maxWidth >= 600.dp) 4 else 2
        val tileCount = MoreAction.entries.size + 1
        val timeline = rememberRevealTimeline(lastDelay = 18 * (tileCount - 1))
        val rows = remember(columns) { buildMoreRows(columns) }
        val gap = 12.dp
        val hasSwitchRow = rows.lastOrNull()?.any { it is MoreTile.Singularity } == true
        val rowCount = rows.size
        val normalHeight = ((maxHeight - gap * (rowCount + 1)) / (if (hasSwitchRow) rowCount.toFloat() + 0.32f else rowCount.toFloat())).coerceIn(92.dp, 126.dp)
        val switchRowHeight = (normalHeight * 1.32f).coerceIn(120.dp, 150.dp)
        val shape = RoundedCornerShape(25.dp)
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = gap),
            verticalArrangement = Arrangement.spacedBy(gap)
        ) {
            var tileIndex = 0
            for ((rowIdx, row) in rows.withIndex()) {
                val height = if (row.any { it is MoreTile.Singularity }) switchRowHeight else normalHeight
                val inset = (height * 0.16f).coerceIn(12.dp, 19.dp)
                Row(Modifier.fillMaxWidth().height(height), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (tile in row) {
                        val index = tileIndex++
                        val span = if (tile is MoreTile.Singularity) 2f else 1f
                        val tileModifier = Modifier.weight(span).fillMaxHeight()
                            .reveal(delay = index * 18, lift = 16.dp, timeline = timeline)
                        when (tile) {
                            is MoreTile.Action -> Column(
                                tileModifier
                                    .pressBounce(pressedScale = 0.955f) { onAction(tile.action) }
                                    .background(colors.card, shape)
                                    .padding(inset),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    tile.action.title, fontSize = 17.sp, lineHeight = 22.sp,
                                    fontWeight = FontWeight.SemiBold, color = colors.textPrimary
                                )
                                Image(painterResource(tile.action.icon), contentDescription = null, modifier = Modifier.size(32.dp))
                            }
                            MoreTile.Singularity -> SingularitySwitchCard(
                                controller = singularity,
                                darkTheme = darkTheme,
                                onDarkChange = onSingularityDarkChange,
                                modifier = tileModifier
                                    .background(colors.card, shape)
                                    .padding(horizontal = 18.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 「更多」页占两格的 WebGL 黑洞 × 白洞开关。
 * 使用与网页端实例相同的着色器和拖拽物理：点击切换，按住黑洞拖动，拖到一半松手引力回弹。
 */
@Composable
private fun SingularitySwitchCard(
    controller: SingularityController,
    darkTheme: Boolean,
    onDarkChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalChatColors.current
    val density = LocalDensity.current
    val latestOnChange by rememberUpdatedState(onDarkChange)
    val model = controller.model

    Column(modifier = modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "黑洞 × 白洞",
                fontSize = 17.sp, lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold, color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Text(
                if (darkTheme) "视界态" else "辐射态",
                fontSize = 12.5.sp, color = colors.textSecondary
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .onGloballyPositioned { coords ->
                    val rect = coords.boundsInWindow()
                    if (rect.width > 1f) {
                        model.setBurstOrigin(
                            (rect.left + rect.width * 0.5f) / density.density,
                            (rect.top + rect.height * 0.5f) / density.density
                        )
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            SingularitySwitchCanvas(
                controller = controller,
                onDarkChange = { dark -> latestOnChange(dark) },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun SearchBar(
    query: String,
    onQuery: (String) -> Unit,
    focused: Boolean,
    onFocus: (Boolean) -> Unit,
    onToast: (String) -> Unit
) {
    val colors = LocalChatColors.current
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val recognition = rememberLauncherForActivityResult(remember { ActivityResultContracts.StartActivityForResult() }) {
        it.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(onQuery)
    }
    fun startTyping() {
        focus.requestFocus()
        keyboard?.show()
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 62.dp)
            .floatingField(focused)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(48.dp).pressBounce { startTyping() }, contentAlignment = Alignment.Center) {
            Icon(ImageVector.vectorResource(R.drawable.oui_des_ic_ab_search), "搜索聊天", tint = if (focused) colors.accent else colors.textPrimary, modifier = Modifier.size(28.dp))
        }
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            modifier = Modifier.weight(1f).focusRequester(focus).onFocusChanged { onFocus(it.isFocused) },
            singleLine = true,
            textStyle = TextStyle(color = colors.textPrimary, fontSize = 18.sp),
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth().heightIn(min = 58.dp), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            if (focused) "搜索聊天" else "搜索",
                            modifier = Modifier.fillMaxWidth().padding(start = if (focused) 4.dp else 0.dp),
                            color = colors.textSecondary, fontSize = 18.sp,
                            textAlign = if (focused) TextAlign.Start else TextAlign.Center
                        )
                    }
                    inner()
                }
            }
        )
        Box(
            Modifier.size(48.dp).pressBounce {
                if (query.isNotEmpty()) {
                    onQuery("")
                } else {
                    try {
                        recognition.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "搜索聊天")
                        })
                    } catch (_: ActivityNotFoundException) {
                        startTyping()
                        onToast("设备未提供语音识别，请输入关键词")
                    }
                }
            },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (query.isEmpty()) remember(colors) { micOutlineIcon(colors.textPrimary) } else Icons.Rounded.Close,
                if (query.isEmpty()) "语音搜索" else "清空搜索",
                tint = colors.textPrimary, modifier = Modifier.size(28.dp)
            )
        }
    }
}
