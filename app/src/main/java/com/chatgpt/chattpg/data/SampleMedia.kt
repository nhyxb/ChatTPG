package com.chatgpt.chattpg.data

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.provider.OpenableColumns
import com.chatgpt.chattpg.data.model.Attachment
import com.chatgpt.chattpg.data.model.AttachmentKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * 本地示例插画与附件导入工具。
 * 所有示例插画由 Canvas 程序化绘制并落盘为 PNG，可离线演示图片附件与全屏缩放预览。
 */
object SampleMedia {
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private fun context(): Context = appContext ?: error("SampleMedia 尚未初始化")

    private fun mediaDir(): File = File(context().filesDir, "sample_media").apply { mkdirs() }
    private fun importDir(): File = File(context().filesDir, "attachments").apply { mkdirs() }

    private fun saveBitmap(name: String, bitmap: Bitmap): File {
        val out = File(mediaDir(), name)
        if (!out.exists() || out.length() == 0L) {
            FileOutputStream(out).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return out
    }

    fun formatSize(bytes: Long): String = when {
        bytes <= 0L -> ""
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(java.util.Locale.CHINESE, "%.1f KB", bytes / 1024f)
        else -> String.format(java.util.Locale.CHINESE, "%.1f MB", bytes / (1024f * 1024f))
    }

    fun generateNightRainCatArt(): Attachment {
        val bitmap = Bitmap.createBitmap(960, 1200, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val random = Random(42)

        // 夜空与街景渐变
        val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, 1200f,
                intArrayOf(Color.parseColor("#0B1026"), Color.parseColor("#1A1B4B"), Color.parseColor("#3B1D5E"), Color.parseColor("#120E24")),
                floatArrayOf(0f, 0.45f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, 960f, 1200f, skyPaint)

        // 远景建筑剪影
        val buildingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#11122B") }
        var x = 0f
        while (x < 960f) {
            val w = random.nextInt(70, 150).toFloat()
            val top = random.nextInt(300, 640).toFloat()
            canvas.drawRect(x, top, x + w, 880f, buildingPaint)
            // 亮灯窗户
            val winPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            for (wy in (top + 20f).toInt() until 850 step 34) {
                for (wx in (x + 12f).toInt() until (x + w - 14f).toInt() step 26) {
                    if (random.nextFloat() < 0.22f) {
                        winPaint.color = if (random.nextBoolean()) Color.parseColor("#F6C177") else Color.parseColor("#5EEAD4")
                        winPaint.alpha = random.nextInt(50, 150)
                        canvas.drawRoundRect(wx.toFloat(), wy.toFloat(), wx + 12f, wy + 18f, 2f, 2f, winPaint)
                    }
                }
            }
            x += w + random.nextInt(6, 22)
        }

        // 霓虹光斑（虚化散景）
        val bokehColors = listOf("#FF4D8D", "#22D3EE", "#A855F7", "#FBBF24", "#38BDF8")
        for (i in 0 until 46) {
            val cx = random.nextFloat() * 960f
            val cy = random.nextInt(380, 860).toFloat()
            val r = random.nextInt(22, 88).toFloat()
            val col = Color.parseColor(bokehColors.random(random))
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(cx, cy, r, Color.argb(95, Color.red(col), Color.green(col), Color.blue(col)), Color.argb(0, Color.red(col), Color.green(col), Color.blue(col)), Shader.TileMode.CLAMP)
            }
            canvas.drawCircle(cx, cy, r, p)
        }

        // 湿漉漉的地面反光
        val roadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 820f, 0f, 1200f, Color.parseColor("#18162E"), Color.parseColor("#0A0916"), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 820f, 960f, 1200f, roadPaint)
        for (i in 0 until 65) {
            val cx = random.nextFloat() * 960f
            val cy = random.nextInt(835, 1190).toFloat()
            val rw = random.nextInt(30, 150).toFloat()
            val col = Color.parseColor(bokehColors.random(random))
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(random.nextInt(30, 80), Color.red(col), Color.green(col), Color.blue(col))
            }
            canvas.drawRoundRect(RectF(cx - rw / 2, cy, cx + rw / 2, cy + random.nextInt(3, 9)), 4f, 4f, p)
        }

        // 地面积水中央暖色倒影
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(480f, 990f, 300f, Color.argb(120, 255, 170, 90), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        }
        canvas.drawOval(RectF(160f, 900f, 800f, 1110f), glowPaint)

        // 猫的身体剪影
        val catPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#13101C") }
        val bodyPath = Path().apply {
            moveTo(360f, 990f)
            cubicTo(350f, 850f, 395f, 775f, 480f, 775f)
            cubicTo(565f, 775f, 610f, 850f, 600f, 990f)
            close()
        }
        canvas.drawPath(bodyPath, catPaint)
        // 尾巴
        val tailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#13101C")
            strokeWidth = 30f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        val tailPath = Path().apply {
            moveTo(575f, 970f)
            cubicTo(690f, 975f, 715f, 880f, 665f, 862f)
        }
        canvas.drawPath(tailPath, tailPaint)

        // 猫头与耳朵
        canvas.drawCircle(480f, 722f, 86f, catPaint)
        val earPath = Path().apply {
            moveTo(408f, 682f); lineTo(396f, 598f); lineTo(462f, 648f); close()
            moveTo(552f, 682f); lineTo(564f, 598f); lineTo(498f, 648f); close()
        }
        canvas.drawPath(earPath, catPaint)

        // 发光琥珀色眼睛
        val eyeGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(0f, 0f, 26f, Color.parseColor("#FFCF56"), Color.parseColor("#E08B00"), Shader.TileMode.CLAMP)
        }
        val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFD15C") }
        val pupilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1A1208") }
        val hlPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        listOf(446f to 722f, 514f to 722f).forEach { (ex, ey) ->
            canvas.drawOval(RectF(ex - 22f, ey - 16f, ex + 22f, ey + 16f), eyePaint)
            canvas.drawOval(RectF(ex - 6f, ey - 15f, ex + 6f, ey + 15f), pupilPaint)
            canvas.drawCircle(ex - 7f, ey - 6f, 4.5f, hlPaint)
        }
        // 鼻头与胡须
        val nosePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E5989B") }
        canvas.drawCircle(480f, 744f, 5.5f, nosePaint)
        val whiskerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#7E7A99")
            strokeWidth = 2.5f
            alpha = 180
        }
        listOf(-1f, 1f).forEach { side ->
            for (dy in listOf(-6f, 4f, 14f)) {
                canvas.drawLine(480f + side * 45f, 742f + dy, 480f + side * 118f, 734f + dy * 1.8f, whiskerPaint)
            }
        }

        // 伞杆（猫爪扶着）
        val polePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C0CAF5")
            strokeWidth = 6f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(480f, 445f, 480f, 840f, polePaint)

        // 透明雨伞面（带霓虹紫粉描边）
        val umbrellaFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(200f, 380f, 760f, 580f, Color.argb(170, 186, 104, 255), Color.argb(120, 56, 189, 248), Shader.TileMode.CLAMP)
        }
        val umbPath = Path().apply {
            moveTo(195f, 565f)
            cubicTo(220f, 420f, 350f, 355f, 480f, 355f)
            cubicTo(610f, 355f, 740f, 420f, 765f, 565f)
            cubicTo(720f, 535f, 675f, 535f, 630f, 565f)
            cubicTo(585f, 535f, 525f, 535f, 480f, 565f)
            cubicTo(435f, 535f, 375f, 535f, 330f, 565f)
            cubicTo(285f, 535f, 240f, 535f, 195f, 565f)
            close()
        }
        canvas.drawPath(umbPath, umbrellaFill)
        val umbStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F472B6")
            strokeWidth = 5f
            style = Paint.Style.STROKE
        }
        canvas.drawPath(umbPath, umbStroke)
        canvas.drawLine(480f, 355f, 480f, 330f, polePaint)

        // 斜落雨丝（避开猫脸区域）
        val rainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B7C9FF")
            strokeWidth = 2.4f
            strokeCap = Paint.Cap.ROUND
        }
        for (i in 0 until 240) {
            val rx = random.nextFloat() * 1000f - 30f
            val ry = random.nextFloat() * 1180f
            val len = random.nextInt(24, 64).toFloat()
            rainPaint.alpha = random.nextInt(35, 105)
            // 伞下保持干爽
            if (ry in 555f..980f && rx in (480f - (ry - 555f) * 0.75f)..(480f + (ry - 555f) * 0.75f)) continue
            canvas.drawLine(rx, ry, rx - len * 0.26f, ry + len, rainPaint)
        }

        val file = saveBitmap("night_rain_cat.png", bitmap)
        return Attachment(
            id = "art_cat_${System.currentTimeMillis()}",
            kind = AttachmentKind.IMAGE,
            uri = Uri.fromFile(file).toString(),
            name = "夜雨猫咪.png",
            mimeType = "image/png",
            sizeBytes = file.length(),
            caption = "夜雨霓虹下的黑猫 · 程序化插画"
        )
    }

    private fun drawGiftArt(): File {
        val bmp = Bitmap.createBitmap(960, 1080, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, 1080f, intArrayOf(Color.parseColor("#4A0E17"), Color.parseColor("#8B1E2D"), Color.parseColor("#2A0910")), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 960f, 1080f, p)
        p.shader = null

        val random = Random(7)
        // 暖光散景
        for (i in 0 until 38) {
            val cx = random.nextFloat() * 960f
            val cy = random.nextFloat() * 1080f
            val r = random.nextInt(18, 70).toFloat()
            p.shader = RadialGradient(cx, cy, r, Color.argb(90, 255, 214, 130), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, r, p)
        }
        p.shader = null

        // 雪花
        p.color = Color.argb(170, 255, 255, 255)
        for (i in 0 until 90) {
            c.drawCircle(random.nextFloat() * 960f, random.nextFloat() * 1080f, random.nextInt(2, 6).toFloat(), p)
        }

        fun drawBox(left: Float, top: Float, right: Float, bottom: Float, boxColor: Int, ribbonColor: Int) {
            p.color = boxColor
            c.drawRoundRect(RectF(left, top, right, bottom), 24f, 24f, p)
            p.color = ribbonColor
            val rw = (right - left) * 0.14f
            c.drawRect((left + right) / 2 - rw / 2, top, (left + right) / 2 + rw / 2, bottom, p)
            c.drawRect(left, top + (bottom - top) * 0.22f, right, top + (bottom - top) * 0.22f + rw * 0.8f, p)
            // 蝴蝶结
            val cx = (left + right) / 2
            c.drawOval(RectF(cx - 75f, top - 46f, cx - 4f, top + 6f), p)
            c.drawOval(RectF(cx + 4f, top - 46f, cx + 75f, top + 6f), p)
            p.color = Color.argb(55, 0, 0, 0)
            c.drawRoundRect(RectF(left + 12f, top + 12f, left + 34f, bottom - 12f), 10f, 10f, p)
        }

        drawBox(120f, 560f, 500f, 900f, Color.parseColor("#1F7A5C"), Color.parseColor("#F4D58D"))
        drawBox(470f, 470f, 850f, 900f, Color.parseColor("#D64550"), Color.parseColor("#FFF3D6"))
        drawBox(300f, 320f, 630f, 565f, Color.parseColor("#F4D58D"), Color.parseColor("#B3122E"))

        val file = saveBitmap("christmas_gift.png", bmp)
        return file
    }

    private fun drawAuroraArt(): File {
        val bmp = Bitmap.createBitmap(960, 1200, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, 1200f, intArrayOf(Color.parseColor("#050B1A"), Color.parseColor("#0D2240"), Color.parseColor("#113A4A"), Color.parseColor("#081426")), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 960f, 1200f, p)
        p.shader = null

        // 极光幕帘
        val path = Path()
        for (i in 0..24) {
            val x = i * 40f
            val y = 280f + sin(i * 0.45f) * 85f + cos(i * 0.2f) * 40f
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.lineTo(960f, 620f)
        path.lineTo(0f, 640f)
        path.close()
        p.shader = LinearGradient(0f, 220f, 0f, 650f, intArrayOf(Color.argb(185, 52, 211, 153), Color.argb(80, 168, 85, 247), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        c.drawPath(path, p)
        p.shader = null

        // 星空
        val random = Random(99)
        p.color = Color.WHITE
        for (i in 0 until 180) {
            p.alpha = random.nextInt(80, 230)
            c.drawCircle(random.nextFloat() * 960f, random.nextFloat() * 650f, random.nextFloat() * 2.4f + 0.8f, p)
        }
        p.alpha = 255

        // 雪山
        fun mountain(points: List<Pair<Float, Float>>, color: Int) {
            val m = Path()
            m.moveTo(points.first().first, 900f)
            points.forEach { m.lineTo(it.first, it.second) }
            m.lineTo(points.last().first, 900f)
            m.close()
            p.color = color
            c.drawPath(m, p)
        }
        mountain(listOf(0f to 780f, 160f to 560f, 300f to 740f, 470f to 500f, 650f to 720f, 800f to 600f, 960f to 760f), Color.parseColor("#162E4D"))
        mountain(listOf(0f to 840f, 230f to 670f, 420f to 820f, 610f to 640f, 820f to 810f, 960f to 700f), Color.parseColor("#0B1B30"))

        // 湖面倒影
        p.shader = LinearGradient(0f, 870f, 0f, 1200f, Color.parseColor("#123B4A"), Color.parseColor("#040B16"), Shader.TileMode.CLAMP)
        c.drawRect(0f, 870f, 960f, 1200f, p)
        p.shader = null
        p.color = Color.argb(50, 52, 211, 153)
        for (i in 0 until 28) {
            val y = 885f + i * 11f
            c.drawRect(120f + (i % 3) * 20f, y, 840f - (i % 4) * 25f, y + 4f, p)
        }

        return saveBitmap("aurora_mountains.png", bmp)
    }

    private fun drawBauhausArt(): File {
        val bmp = Bitmap.createBitmap(1000, 1200, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.parseColor("#F4EBDD")
        c.drawRect(0f, 0f, 1000f, 1200f, p)

        p.color = Color.parseColor("#E4572E")
        c.drawCircle(360f, 360f, 210f, p)

        p.color = Color.parseColor("#29335C")
        c.drawCircle(660f, 520f, 150f, p)

        p.color = Color.parseColor("#E9B44C")
        val rect = RectF(200f, 620f, 800f, 1030f)
        c.drawArc(rect, 180f, 180f, true, p)

        p.color = Color.parseColor("#F4EBDD")
        c.drawRect(0f, 830f, 1000f, 850f, p)
        p.strokeWidth = 14f
        p.style = Paint.Style.STROKE
        p.color = Color.parseColor("#29335C")
        c.drawCircle(360f, 360f, 245f, p)
        p.style = Paint.Style.FILL

        // 海报文字装饰线
        p.color = Color.parseColor("#29335C")
        c.drawRoundRect(RectF(120f, 1080f, 620f, 1104f), 12f, 12f, p)
        c.drawRoundRect(RectF(120f, 1120f, 420f, 1134f), 7f, 7f, p)

        return saveBitmap("bauhaus_poster.png", bmp)
    }

    private fun drawSunsetArt(): File {
        val bmp = Bitmap.createBitmap(1000, 1200, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, 760f, intArrayOf(Color.parseColor("#2B1055"), Color.parseColor("#E65C4F"), Color.parseColor("#F9B572")), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 1000f, 760f, p)
        p.shader = LinearGradient(0f, 760f, 0f, 1200f, Color.parseColor("#5A1E4D"), Color.parseColor("#140B29"), Shader.TileMode.CLAMP)
        c.drawRect(0f, 760f, 1000f, 1200f, p)
        p.shader = null

        // 落日（条纹切割复古风）
        p.color = Color.parseColor("#FFD88A")
        c.drawCircle(500f, 660f, 220f, p)
        p.color = Color.parseColor("#E56B5D")
        for (i in 0 until 6) {
            val y = 640f + i * 38f
            c.drawRect(260f, y, 740f, y + 8f + i * 2f, p)
        }

        // 海面波光
        for (i in 0 until 34) {
            p.color = Color.argb(150 - i * 3, 255, 205, 130)
            val w = 240f - i * 5f
            c.drawRoundRect(RectF(500f - w / 2 + (i % 3 - 1) * 28f, 775f + i * 12f, 500f + w / 2, 780f + i * 12f), 3f, 3f, p)
        }

        // 帆船剪影
        p.color = Color.parseColor("#1A0B2E")
        val sail = Path().apply {
            moveTo(310f, 845f); lineTo(310f, 700f); lineTo(385f, 825f); close()
            moveTo(298f, 720f); lineTo(298f, 835f); lineTo(238f, 832f); close()
        }
        c.drawPath(sail, p)
        c.drawRoundRect(RectF(225f, 842f, 400f, 862f), 10f, 10f, p)

        return saveBitmap("sunset_sailboat.png", bmp)
    }

    fun ensureSampleImages(): List<Attachment> {
        val catFile = File(generateNightRainCatArt().uri.removePrefix("file://"))
        val files = listOf(
            catFile to Pair("夜雨猫咪.png", "夜雨霓虹下的黑猫 · 程序化插画"),
            drawGiftArt() to Pair("圣诞礼物插画.png", "暖冬礼物与蝴蝶结 · 程序化插画"),
            drawAuroraArt() to Pair("极光雪山.png", "极地极光与雪山湖面 · 程序化插画"),
            drawBauhausArt() to Pair("包豪斯几何海报.png", "几何色块构成练习 · 程序化插画"),
            drawSunsetArt() to Pair("落日帆船.png", "复古蒸汽波落日与帆船 · 程序化插画")
        )
        return files.mapIndexed { index, (f, meta) ->
            Attachment(
                id = "sample_img_$index",
                kind = AttachmentKind.IMAGE,
                uri = Uri.fromFile(f).toString(),
                name = meta.first,
                mimeType = "image/png",
                sizeBytes = f.length(),
                caption = meta.second
            )
        }
    }

    fun ensureSampleFiles(): List<Attachment> {
        val notes = """
# 北海道五天四晚旅行计划

## 行程概览
- Day 1：抵达札幌 → 狸小路晚餐 → 大通公园夜景
- Day 2：小樽运河 → 天狗山缆车 → 音乐盒博物馆
- Day 3：旭山动物园 → 美瑛青池
- Day 4：富良野花海 → 返回札幌
- Day 5：白色恋人公园 → 返程

## 行李清单
1. 防水雪地靴、暖宝宝、触屏手套
2. 相机备用电池与充电宝
3. 护照、JR Pass 兑换券

> 由 ChatTPG 前端内置生成的示例文档，用于体验文件附件卡片与文本预览。
""".trimIndent()
        val file1 = File(importDir(), "北海道旅行计划.md").apply { writeText(notes, Charsets.UTF_8) }
        val codeSample = """
// ChatTransport 接入示例（伪代码）
interface MessageTransport {
    fun stream(request: ChatRequest): Flow<ChatEvent>
}

// 支持实现：Mock / WebSocket / Webhook / LongPolling / AstrBot
""".trimIndent()
        val file2 = File(importDir(), "transport_example.kt").apply { writeText(codeSample, Charsets.UTF_8) }
        return listOf(
            Attachment(
                id = "sample_doc_md",
                kind = AttachmentKind.FILE,
                uri = Uri.fromFile(file1).toString(),
                name = file1.name,
                mimeType = "text/markdown",
                sizeBytes = file1.length(),
                caption = "示例 Markdown 文档"
            ),
            Attachment(
                id = "sample_doc_kt",
                kind = AttachmentKind.FILE,
                uri = Uri.fromFile(file2).toString(),
                name = file2.name,
                mimeType = "text/x-kotlin",
                sizeBytes = file2.length(),
                caption = "示例 Kotlin 文件"
            )
        )
    }

    suspend fun importUri(context: Context, uri: Uri, kind: AttachmentKind): Attachment? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver: ContentResolver = context.contentResolver
            var name = "附件_${System.currentTimeMillis()}"
            var size = 0L
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
            val mime = resolver.getType(uri).orEmpty()
            val ext = when {
                name.contains('.') -> name.substringAfterLast('.')
                kind == AttachmentKind.IMAGE -> "jpg"
                else -> "bin"
            }
            val dest = File(importDir(), "${UUID.randomUUID().toString().take(8)}_$name")
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            } ?: return@runCatching null
            if (size == 0L) size = dest.length()
            val finalKind = if (kind == AttachmentKind.IMAGE || mime.startsWith("image/")) AttachmentKind.IMAGE else AttachmentKind.FILE
            Attachment(
                id = UUID.randomUUID().toString(),
                kind = finalKind,
                uri = Uri.fromFile(dest).toString(),
                name = name,
                mimeType = mime.ifBlank { if (finalKind == AttachmentKind.IMAGE) "image/*" else "application/octet-stream" },
                sizeBytes = size
            )
        }.getOrNull()
    }

    fun readTextPreview(uriString: String, maxChars: Int = 16000): String? {
        val path = runCatching { Uri.parse(uriString).path }.getOrNull() ?: return null
        val file = File(path)
        if (!file.exists() || file.length() > 2 * 1024 * 1024) return null
        return runCatching { file.readText(Charsets.UTF_8).take(maxChars) }.getOrNull()
    }

    fun clearGeneratedCache(): Long {
        var freed = 0L
        importDir().listFiles()?.forEach { f ->
            if (!f.name.startsWith("sample_") && !f.name.endsWith("北海道旅行计划.md") && f.name != "transport_example.kt") {
                freed += f.length()
                f.delete()
            }
        }
        mediaDir().listFiles()?.filter { it.name.startsWith("night_rain_cat_") }?.forEach { freed += it.length(); it.delete() }
        return freed
    }

    fun storageUsageBytes(): Long {
        fun dirSize(dir: File): Long = dir.listFiles()?.sumOf { if (it.isDirectory) dirSize(it) else it.length() } ?: 0L
        return dirSize(mediaDir()) + dirSize(importDir()) + dirSize(File(context().filesDir, "synced_files"))
    }

    fun cacheDirUsageBytes(context: Context): Long {
        fun dirSize(dir: File?): Long {
            if (dir == null) return 0L
            return dir.listFiles()?.sumOf { if (it.isDirectory) dirSize(it) else it.length() } ?: 0L
        }
        return dirSize(context.cacheDir)
    }

    fun clearAppCache(context: Context): Long {
        fun deleteDir(dir: File?): Long {
            if (dir == null || !dir.exists()) return 0L
            var freed = 0L
            dir.listFiles()?.forEach { f ->
                if (f.isDirectory) freed += deleteDir(f) else { freed += f.length(); f.delete() }
            }
            return freed
        }
        return deleteDir(context.cacheDir)
    }
}
