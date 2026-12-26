package com.chatgpt.chattpg.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object MockContent {

    fun weekdayGreeting(): String {
        val names = arrayOf("星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六")
        val idx = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK) - 1
        return names.getOrElse(idx) { "今天" } + "愉快"
    }

    fun initialConversationTitles(): List<String> = listOf(
        "圣诞礼物",
        "表达惊讶",
        "哈基米自主生图",
        "New chat",
        "ChatGPT适合当妈妈的原因",
        "生成图片描述",
        "生成夜雨猫咪图片",
        "驱动选择",
        "回应问候"
    )

    fun sampleReplyFor(prompt: String, nickname: String = "", personality: String = "default"): String {
        val namePrefix = if (nickname.isNotBlank()) "${nickname}，" else ""
        return when {
            prompt.contains("圣诞") || prompt.contains("礼物") -> """
${namePrefix}圣诞送礼最打动人的，往往不是价格，而是“你记得对方随口说过的话”。

### 按对象快速挑选
| 对象 | 走心推荐 | 预算参考 | 加分细节 |
| :--- | :--- | :--- | :--- |
| 恋人 | 定制星图 / 双人体验券 | ¥200–600 | 手写一张卡片，写明具体回忆 |
| 父母 | 肩颈按摩仪 / 品质床品 | ¥300–800 | 提前帮他们设置好使用模式 |
| 朋友 | 小众香薰 / 拼图盲盒 | ¥80–250 | 搭配一本对方喜欢的书 |
| 同事 | 精品挂耳咖啡礼盒 | ¥60–150 | 附上一句轻松的祝福 |

### 三个不容易出错的思路
1. **体验型礼物**：一起看展、音乐会或手作课，留下共同记忆。
2. **消耗型好物**：护手霜、咖啡豆、茶叶——用完了也不占地方。
3. **收纳与升级**：把对方用了很久的旧物，悄悄升级成更好的版本。

> 小建议：如果不确定尺码或口味，选“可退换的礼品卡 + 一束小花”，体面又不踩雷。

需要我按**具体预算**或**对方性格**再缩小范围吗？
""".trim()

            prompt.contains("惊讶") -> """
${namePrefix}表达惊讶可以根据语气强弱来选择，不同场合差别挺大：

- **日常口语**：哇、天呐、不会吧！、真的假的？
- **英式/轻松感**：好家伙、离谱、这也行？、绝了！
- **英文表达**：`"No way!"`、`"Are you serious?"`、`"Whoa!"`、`"You're kidding!"`
- **书面表达**：令人诧异的是…… / 出乎意料的是……

### 例句对比
> “不会吧，你居然真的做到了？！” —— 惊讶里带着惊喜

> “这完全超出了我的预期。” —— 冷静、客观的意外

想要可爱一点的表情包式回复，还是更正式的表达？
""".trim()

            prompt.contains("图片") || prompt.contains("猫") || prompt.contains("画") || prompt.contains("生图") -> """
${namePrefix}我为你构思并生成了一张**夜雨猫咪**主题插画，点击下面的图片可以放大、缩放查看，也可以保存到相册。

### 画面设定
- **氛围**：蓝调雨夜，霓虹灯牌在湿漉漉的地面上晕开粉与青的光斑
- **主角**：一只躲在透明雨伞下的黑猫，琥珀色的眼睛望向镜头
- **细节**：斜落的雨丝、屋檐滴水、远处虚化的城市暖光

如果你想换一种风格（比如水彩、赛博朋克或像素风），直接告诉我，或者点 **+ → 添加示例图片** 查看更多内置插画。
""".trim()

            prompt.contains("Kotlin") || prompt.contains("Compose") || prompt.contains("代码") ||
                prompt.contains("驱动") || prompt.contains("开发") || prompt.contains("程序") -> """
${namePrefix}下面是一个可直接运行的 Jetpack Compose 示例，演示如何用 `StateFlow` 驱动 UI 并正确处理流式状态。

### 1. ViewModel 层
```kotlin
class ChatViewModel(
    private val transport: ChatTransport
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    fun send(prompt: String) {
        viewModelScope.launch {
            transport.streamCompletion(prompt)
                .flowOn(Dispatchers.Default)
                .collect { event ->
                    _uiState.update { current ->
                        current.reduce(event) // 纯函数归并，便于测试
                    }
                }
        }
    }
}
```

### 2. 关键设计点
- **不可变状态**：用 `data class` + `copy` 更新，Compose 才能准确跳过无关重组。
- **结构化并发**：取消协程作用域就会自动断开 WebSocket 或取消 HTTP 请求。
- **节流刷新**：把高频 token 缓冲 30~40ms 再一次性提交 UI，长回复也流畅。

### 3. 常见坑对比
| 做法 | 结果 | 建议 |
| :--- | :--- | :--- |
| 每个 token 直接刷新全列表 | 掉帧、滚动跳动 | 批量合并 + `key` 稳定 |
| 在组合函数里直接发请求 | 无限重组请求 | `LaunchedEffect(key)` |
| 忽略配置变更取消 | 后台重复输出 | `viewModelScope` 托管 |

需要我再展开讲讲 `derivedStateOf` 或 `LazyColumn` 的自动滚动策略吗？
""".trim()

            prompt.contains("Markdown") || prompt.contains("排版") || prompt.contains("格式") -> """
# Markdown 渲染预览

这是一段包含 **加粗**、*斜体*、~~删除线~~ 以及行内代码 `StateFlow` 的文本，支持 [Compose 官方文档](https://developer.android.com/jetpack/compose)。

## 列表示例
- 无序列表第一项
- 无序列表第二项
  - 支持缩进语义
- [x] 已完成：流式输出
- [ ] 待接入：真实后端 WebSocket

1. 有序列表第一步
2. 有序列表第二步

> 引用块：好的界面设计应该像呼吸一样自然，在需要时出现，在不需要时隐退。

### 代码块
```python
def fibonacci(n: int) -> list[int]:
    # 迭代生成斐波那契数列
    result = []
    a, b = 0, 1
    for _ in range(n):
        result.append(a)
        a, b = b, a + b
    return result
```

### 表格
| 功能 | 状态 | 备注 |
| :--- | :--- | :--- |
| 流式渲染 | 已支持 | 增量解析 |
| 代码高亮 | 已支持 | 一键复制 |
| 图片预览 | 已支持 | 双指缩放 |

---
试试长按消息气泡，可以复制、朗读或重新生成。
""".trim()

            prompt.startsWith("测试错误") || prompt.startsWith("/error") -> """
${namePrefix}这是一条用于验证错误处理流程的测试提示。如果你希望触发模拟网络异常，请再次输入「测试连接失败」。

当前模拟通道工作正常，**流式渲染、Markdown 排版与状态回调均正常**。
""".trim()

            prompt.contains("测试连接失败") -> throw MockNetworkException("模拟网络连接超时：请检查网络后重试，或切换回模拟流式引擎。")

            prompt.contains("妈妈") -> """
${namePrefix}这个话题挺有意思的。大家之所以会有“ChatGPT 适合当妈妈”的调侃，通常来自这几个原因：

1. **永远耐心**：同一件事问十遍，它也不会不耐烦地说“你怎么又问”。
2. **情绪稳定**：凌晨三点崩溃发消息，它依然温和地接住你的情绪。
3. **知识面广**：从辅食配方到高数题，从哄睡故事到职场委屈都能聊两句。
4. **无条件站在你这边**：夸它一句，它还会认真地谢谢你。

> 当然啦，真实的妈妈还有拥抱的温度、饭菜的香气，以及偶尔唠叨里的牵挂——这些是算法替代不了的部分。

你更想要一个**温柔倾听型**还是**理性分析型**的聊天伙伴？
""".trim()

            prompt.contains("形容") || prompt.contains("描述") -> """
${namePrefix}**图片描述示例：**

> 黄昏时分，老旧电车沿着海岸线缓慢行驶。车窗被夕阳染成琥珀色，车厢里坐着一只戴围巾的橘猫，爪子轻轻搭在窗台上，远处海面上碎金般的波光一直铺到天边。

### 画面要素拆解
- **光线**：低角度暖色逆光，明暗对比柔和
- **色彩**：琥珀橙 + 海盐蓝 + 奶油白
- **构图**：三分法构图，主体位于右下交叉点，留出大面积天空呼吸感
- **质感**：胶片颗粒感，轻微过曝的高光

想让我基于这段描述生成图片，还是改成别的场景？
""".trim()

            else -> {
                val styleNote = when (personality) {
                    "concise" -> "（已按你的偏好采用简洁风格回答）\n\n"
                    "witty" -> "（来点轻松的说法——）\n\n"
                    else -> ""
                }
                """
${namePrefix}${styleNote}关于「${prompt.take(40).ifBlank { "刚才的话题" }}」，我先帮你梳理一下核心思路：

### 先看重点
- **核心结论**：这件事可以从目标、约束和下一步行动三个维度来拆解，先抓最关键的一环。
- **上下文关联**：这是基于我们当前对话给出的模拟回复，界面走的是独立的 `ChatTransport` 流式传输接口。

### 具体建议
1. **明确你想要的产出**：是一份清单、一段代码、一个计划，还是帮你分析利弊？
2. **补充一点背景**：比如预算、时间限制、使用场景，我可以给出更贴合的回答。
3. **逐步深入**：我们可以先定框架，再逐块填充细节。

```text
提示：试试发送「Markdown 排版」「Kotlin 代码」「生成夜雨猫咪图片」
或直接点击 + 添加图片 / 文件附件体验预览。
```

你想先从哪一部分展开？
""".trim()
            }
        }
    }

    class MockNetworkException(message: String) : Exception(message)
}
