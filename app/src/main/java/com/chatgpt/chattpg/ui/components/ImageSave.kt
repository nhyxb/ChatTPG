package com.chatgpt.chattpg.ui.components

import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.chatgpt.chattpg.data.model.Attachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private fun copyOriginal(resolver: ContentResolver, source: File, destination: Uri) {
    val bytes = checkNotNull(resolver.openOutputStream(destination)).use { out ->
        source.inputStream().use { it.copyTo(out) }
    }
    check(bytes > 0 && bytes == source.length())
}

@RequiresApi(29)
private fun saveInPictures(resolver: ContentResolver, source: File, name: String, mime: String) {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, mime)
        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ChatTPG")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
    try {
        copyOriginal(resolver, source, uri)
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        check(resolver.update(uri, values, null, null) == 1)
    } catch (e: Exception) {
        resolver.delete(uri, null, null)
        throw e
    }
}

@Composable
internal fun rememberImageSaver(): (Attachment) -> Unit {
    val context = LocalContext.current.applicationContext
    val scope = LocalLifecycleOwner.current.lifecycleScope
    var pending by rememberSaveable { mutableStateOf<String?>(null) }

    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    fun save(path: String, destination: Uri? = null, name: String = "", mime: String = "") {
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(path)
                    check(file.isFile && file.length() > 0)
                    if (destination != null) copyOriginal(context.contentResolver, file, destination)
                    else if (Build.VERSION.SDK_INT >= 29) saveInPictures(context.contentResolver, file, name, mime)
                    else error("缺少保存位置")
                }.isSuccess
            }
            pending = null
            toast(when {
                !ok -> "保存失败，请检查图片和存储空间"
                destination != null -> "已保存图片"
                else -> "已保存到相册 Pictures/ChatTPG"
            })
        }
    }

    val choose = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/*")) { uri ->
        val path = pending
        if (uri != null && path != null) save(path, uri) else pending = null
    }
    return { image ->
        val uri = Uri.parse(image.uri)
        val path = uri.path
        if (uri.scheme != "file" || path.isNullOrEmpty()) {
            toast("原图尚未下载，请稍后重试")
        } else if (pending == null) {
            val mime = image.mimeType.takeIf { it.startsWith("image/") && it != "image/*" }
                ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(image.name.substringAfterLast('.').lowercase())
                ?: "image/png"
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "png"
            val name = image.name.takeIf { it.contains('.') } ?: "ChatTPG_${System.currentTimeMillis()}.$ext"
            pending = path
            if (Build.VERSION.SDK_INT >= 29) save(path, name = name, mime = mime)
            else choose.launch(name)
        }
    }
}
