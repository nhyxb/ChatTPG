package com.chatgpt.chattpg.ui.components

import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.chatgpt.chattpg.data.model.Attachment
import com.chatgpt.chattpg.ui.theme.OneUiEmphasized
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 全屏图片查看器：支持左右翻页、双指捏合缩放、单指平移、双击放大/还原、下拉关闭、保存相册与分享。
 */
@Composable
fun AttachmentImageViewer(
    images: List<Attachment>,
    initialIndex: Int,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = initialIndex.coerceIn(0, (images.size - 1).coerceAtLeast(0))) { images.size }
    val bgAlpha = remember { Animatable(0f) }
    var chromeVisible by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        bgAlpha.animateTo(1f, tween(300, easing = OneUiEmphasized))
    }

    fun saveToGallery(att: Attachment) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val source = File(Uri.parse(att.uri).path ?: return@runCatching false)
                    if (!source.isFile) return@runCatching false
                    val mime = att.mimeType.takeIf { it.startsWith("image/") && it != "image/*" } ?: "image/png"
                    val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "png"
                    // 原样写入，保留生成图片的真实格式（JPEG、WebP、GIF 等）
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, att.name.takeIf { it.contains('.') } ?: "ChatTPG_${System.currentTimeMillis()}.$ext")
                        put(MediaStore.Images.Media.MIME_TYPE, mime)
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ChatTPG")
                    }
                    val inserted = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: return@runCatching false
                    context.contentResolver.openOutputStream(inserted)?.use { out ->
                        source.inputStream().use { it.copyTo(out) }
                    } ?: return@runCatching false
                    true
                }.getOrDefault(false)
            }
            Toast.makeText(context, if (ok) "已保存到相册 Pictures/ChatTPG" else "保存失败", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareImage(att: Attachment) {
        runCatching {
            val source = File(Uri.parse(att.uri).path ?: return)
            // 通过 FileProvider 授予读取权限，避免 file:// Uri 在新系统上被拦截
            val content = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.files", source)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = att.mimeType.takeIf { it.startsWith("image/") && it != "image/*" } ?: "image/*"
                putExtra(Intent.EXTRA_STREAM, content)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, "分享图片"))
        }.onFailure {
            // 回退为文字分享
            runCatching {
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "分享图片：${att.name}")
                }, "分享"))
            }
        }
    }

    Dialog(
        onDismissRequest = {
            scope.launch { bgAlpha.animateTo(0f, tween(160)); onDismiss() }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        FullScreenDialogBars(dark = true)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = bgAlpha.value }
                .background(Color.Black)
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = true
            ) { page ->
                val item = images[page]
                var scale by remember { mutableFloatStateOf(1f) }
                var offsetX by remember { mutableFloatStateOf(0f) }
                var offsetY by remember { mutableFloatStateOf(0f) }
                var dismissDragY by remember { mutableFloatStateOf(0f) }

                LaunchedEffect(pagerState.currentPage) {
                    if (pagerState.currentPage != page) {
                        scale = 1f
                        offsetX = 0f
                        offsetY = 0f
                        dismissDragY = 0f
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                var verticalTotal = 0f
                                var horizontalTotal = 0f
                                do {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break
                                    if (pressed.size >= 2 || scale > 1.01f) {
                                        val zoom = event.calculateZoom()
                                        val pan = event.calculatePan()
                                        scale = (scale * zoom).coerceIn(1f, 5f)
                                        val maxX = 540f * (scale - 1f)
                                        val maxY = 640f * (scale - 1f)
                                        offsetX = (offsetX + pan.x).coerceIn(-maxX, maxX)
                                        offsetY = (offsetY + pan.y).coerceIn(-maxY, maxY)
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                        verticalTotal = 0f
                                    } else {
                                        val change = pressed.first()
                                        val dy = change.position.y - change.previousPosition.y
                                        val dx = change.position.x - change.previousPosition.x
                                        verticalTotal += dy
                                        horizontalTotal += dx
                                        if (abs(verticalTotal) > abs(horizontalTotal) && abs(verticalTotal) > 18f) {
                                            dismissDragY = (dismissDragY + dy).coerceAtLeast(-200f)
                                            if (itChanged(dy)) change.consume()
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                                if (abs(dismissDragY) > 190f) {
                                    onDismiss()
                                } else if (dismissDragY != 0f) {
                                    val start = dismissDragY
                                    scope.launch {
                                        androidx.compose.animation.core.animate(
                                            initialValue = start,
                                            targetValue = 0f,
                                            animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium)
                                        ) { v, _ -> dismissDragY = v }
                                    }
                                }
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { chromeVisible = !chromeVisible },
                                onDoubleTap = { tapOffset ->
                                    scope.launch {
                                        if (scale > 1.1f) {
                                            scale = 1f
                                            offsetX = 0f
                                            offsetY = 0f
                                        } else {
                                            scale = 2.4f
                                            offsetX = ((size.width / 2f - tapOffset.x) * 1.4f).coerceIn(-480f, 480f)
                                            offsetY = ((size.height / 2f - tapOffset.y) * 1.4f).coerceIn(-580f, 580f)
                                        }
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = item.uri,
                        contentDescription = item.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale * (0.93f + 0.07f * bgAlpha.value)
                                scaleY = scaleX
                                translationX = offsetX
                                translationY = offsetY + dismissDragY
                                alpha = (1f - (abs(dismissDragY) / 420f)).coerceIn(0.25f, 1f)
                            }
                    )
                }
            }

            if (chromeVisible) {
                val current = images.getOrNull(pagerState.currentPage) ?: images.first()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .background(Color.Black.copy(alpha = 0.35f), CircleShape),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    CircleActionButton(icon = Icons.Rounded.Close, desc = "关闭预览") { onDismiss() }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        androidx.compose.material3.Text(
                            text = if (images.size > 1) "${pagerState.currentPage + 1} / ${images.size}" else current.name,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        if (images.size > 1 && current.name.isNotEmpty()) {
                            androidx.compose.material3.Text(text = current.name, color = Color(0xFFB5B5B5), fontSize = 11.sp)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircleActionButton(icon = Icons.Rounded.Share, desc = "分享") { shareImage(current) }
                        CircleActionButton(icon = Icons.Rounded.Download, desc = "保存到相册") { saveToGallery(current) }
                    }
                }

                if (current.caption.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 28.dp)
                                .padding(bottom = 44.dp)
                                .background(Color(0x592A2A2E), RoundedCornerShape(24.dp))
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                        ) {
                            androidx.compose.material3.Text(text = current.caption, color = Color(0xFFD8D8D8), fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CircleActionButton(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .pressBounce(onClick = onClick)
            .background(Color(0xFF252528), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = desc, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

private fun itChanged(dy: Float): Boolean = abs(dy) > 0f
