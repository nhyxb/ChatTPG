package com.chatgpt.chattpg.ui.more

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.chatgpt.chattpg.data.model.Attachment
import com.chatgpt.chattpg.data.model.AttachmentKind
import com.chatgpt.chattpg.data.model.Conversation
import com.chatgpt.chattpg.ui.components.FileAttachmentCard
import com.chatgpt.chattpg.ui.components.pressBounce
import com.chatgpt.chattpg.ui.settings.SettingsTopBar
import com.chatgpt.chattpg.ui.theme.LocalChatColors

@Composable
internal fun LibraryScreen(
    kind: AttachmentKind,
    conversations: List<Conversation>,
    onBack: () -> Unit,
    onImage: (List<Attachment>, Int) -> Unit,
    onFile: (Attachment) -> Unit
) {
    val colors = LocalChatColors.current
    val images = kind == AttachmentKind.IMAGE
    val entries = remember(conversations, kind) { conversations.libraryItems(kind) }
    Column(Modifier.fillMaxSize().background(colors.background).navigationBarsPadding()) {
        SettingsTopBar(if (images) MoreAction.IMAGES.title else MoreAction.FILES.title, onBack)
        if (entries.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    if (images) "聊天中的图片会显示在这里" else "聊天中的文件会显示在这里",
                    fontSize = 16.sp, color = colors.textSecondary
                )
            }
        } else {
            LazyVerticalGrid(
                columns = if (images) GridCells.Adaptive(104.dp) else GridCells.Fixed(1),
                contentPadding = PaddingValues(20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(entries, key = { _, item -> item.uri }) { index, item ->
                    if (images) {
                        AsyncImage(
                            model = item.uri, contentDescription = item.name, contentScale = ContentScale.Crop,
                            modifier = Modifier.aspectRatio(1f).pressBounce { onImage(entries, index) }
                                .clip(RoundedCornerShape(16.dp)).background(colors.card)
                        )
                    } else {
                        FileAttachmentCard(item, onClick = { onFile(item) }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}
