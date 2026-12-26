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
import com.chatgpt.chattpg.ui.theme.LocalChatColors
import com.chatgpt.chattpg.ui.theme.rememberRevealTimeline
import com.chatgpt.chattpg.ui.theme.reveal

internal enum class MoreAction(val title: String, val icon: Int) {
    FILES("资料空间", R.drawable.more_files),
    IMAGES("图像", R.drawable.more_images),
    NEW_CHAT("新聊天", R.drawable.more_chat),
    VOICE("语音对话", R.drawable.more_voice),
    MODEL("切换模型", R.drawable.more_model),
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
    onToast: (String) -> Unit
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
                ActionGrid(onAction)
            }
        }
        SearchBar(query, { query = it }, focused, { focused = it }, onToast)
    }
}

@Composable
private fun ActionGrid(onAction: (MoreAction) -> Unit) {
    val colors = LocalChatColors.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = if (maxWidth >= 600.dp) 4 else 2
        val gap = (maxHeight * 0.036f).coerceIn(12.dp, 22.dp)
        val timeline = rememberRevealTimeline(lastDelay = 18 * MoreAction.entries.lastIndex)
        val rows = remember(columns) { MoreAction.entries.chunked(columns) }
        val height = ((maxHeight - gap * (rows.size + 2)) / rows.size).coerceIn(100.dp, 132.dp)
        val inset = (height * 0.17f).coerceIn(14.dp, 21.dp)
        val shape = RoundedCornerShape(25.dp)
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = gap, bottom = gap),
            verticalArrangement = Arrangement.spacedBy(gap)
        ) {
            for (row in rows) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (action in row) {
                        Column(
                            Modifier.weight(1f).heightIn(min = height).fillMaxHeight()
                                .reveal(delay = action.ordinal * 18, lift = 16.dp, timeline = timeline)
                                .pressBounce(pressedScale = 0.955f) { onAction(action) }
                                .background(colors.card, shape)
                                .padding(inset),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                action.title, fontSize = 17.sp, lineHeight = 22.sp,
                                fontWeight = FontWeight.SemiBold, color = colors.textPrimary
                            )
                            Image(painterResource(action.icon), contentDescription = null, modifier = Modifier.size(32.dp))
                        }
                    }
                }
            }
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
