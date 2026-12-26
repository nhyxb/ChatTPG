package com.chatgpt.chattpg.ui.navigation

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chatgpt.chattpg.data.model.Attachment
import com.chatgpt.chattpg.data.model.ChatMessage
import com.chatgpt.chattpg.data.model.MessageRole
import com.chatgpt.chattpg.data.model.MessageStatus
import com.chatgpt.chattpg.data.model.ThemeMode
import com.chatgpt.chattpg.ui.chat.AttachBottomSheet
import com.chatgpt.chattpg.ui.chat.ChatScreen
import com.chatgpt.chattpg.ui.chat.ChatViewModel
import com.chatgpt.chattpg.ui.chat.ModelBottomSheet
import com.chatgpt.chattpg.ui.chat.MoreBottomSheet
import com.chatgpt.chattpg.ui.chat.VoiceOverlay
import com.chatgpt.chattpg.ui.components.AttachmentImageViewer
import com.chatgpt.chattpg.ui.components.FilePreviewDialog
import com.chatgpt.chattpg.ui.drawer.AppDrawerContent
import com.chatgpt.chattpg.ui.drawer.DrawerContainer
import com.chatgpt.chattpg.ui.settings.SettingsDetailScreen
import com.chatgpt.chattpg.ui.settings.SettingsHomeScreen
import com.chatgpt.chattpg.ui.theme.ChatTheme
import com.chatgpt.chattpg.ui.theme.LocalChatColors
import com.chatgpt.chattpg.util.TtsHelper
import kotlinx.coroutines.launch

sealed interface AppRoute {
    data object Chat : AppRoute
    data object Settings : AppRoute
    data class SettingDetail(val detailKey: String) : AppRoute
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val vm: ChatViewModel = viewModel()
    val state by vm.uiState.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val focusRequester = remember { FocusRequester() }
    val tts = remember { TtsHelper(context) }
    val speakingId by tts.speakingId.collectAsState()

    DisposableEffect(Unit) {
        onDispose { tts.shutdown() }
    }

    val darkTheme = when (state.settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val routeStack = remember { mutableStateListOf<AppRoute>(AppRoute.Chat) }
    var isBackTransition by remember { mutableStateOf(false) }

    fun pushRoute(route: AppRoute) {
        isBackTransition = false
        routeStack.add(route)
    }

    fun popRoute(): Boolean {
        return if (routeStack.size > 1) {
            isBackTransition = true
            routeStack.removeAt(routeStack.lastIndex)
            true
        } else false
    }

    fun popToChat() {
        isBackTransition = routeStack.size > 1
        while (routeStack.size > 1) routeStack.removeAt(routeStack.lastIndex)
    }

    val currentRoute = routeStack.last()

    var drawerOpen by remember { mutableStateOf(false) }
    var drawerSearchMode by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showModelSheet by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var voiceOverlayOpen by remember { mutableStateOf(false) }
    var imageViewer by remember { mutableStateOf<Pair<List<Attachment>, Int>?>(null) }
    var previewFile by remember { mutableStateOf<Attachment?>(null) }

    fun showSnack(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(Unit) {
        vm.snackbarEvents.collect { msg -> showSnack(msg) }
    }

    // 自动朗读最新回复（若开启）
    LaunchedEffect(state.activeMessages.lastOrNull()?.status) {
        val last = state.activeMessages.lastOrNull()
        if (state.settings.autoSpeakReplies && last?.role == MessageRole.ASSISTANT && last.status == MessageStatus.DONE && last.content.isNotBlank()) {
            tts.speak(last.id, last.content, state.settings.voiceSpeed, state.settings.voicePitch)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8)
    ) { uris ->
        if (uris.isNotEmpty()) vm.importImageUris(context, uris)
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) vm.importFileUris(context, uris)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) vm.addCapturedBitmap(context, bitmap) else showSnack("未获取到照片")
    }

    BackHandler(enabled = currentRoute != AppRoute.Chat && !drawerOpen) {
        popRoute()
    }

    ChatTheme(darkTheme = darkTheme, fontScale = state.settings.fontScale) {
        val colors = LocalChatColors.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            AnimatedContent(
                targetState = currentRoute,
                transitionSpec = {
                    if (isBackTransition) {
                        (slideInHorizontally(initialOffsetX = { -it / 3 }) + fadeIn())
                            .togetherWith(slideOutHorizontally(targetOffsetX = { it }) + fadeOut())
                    } else {
                        (slideInHorizontally(initialOffsetX = { it }) + fadeIn())
                            .togetherWith(slideOutHorizontally(targetOffsetX = { -it / 4 }) + fadeOut())
                    }
                },
                label = "routeTransition",
                modifier = Modifier.fillMaxSize()
            ) { route ->
                when (route) {
                    is AppRoute.Chat -> {
                        DrawerContainer(
                            drawerOpen = drawerOpen,
                            onDrawerOpenChange = { open ->
                                drawerOpen = open
                                if (!open) drawerSearchMode = false
                            },
                            drawerContent = { closeDrawer ->
                                AppDrawerContent(
                                    conversations = state.conversations,
                                    activeConversationId = state.activeConversationId,
                                    openSearchInitially = drawerSearchMode,
                                    onHome = {
                                        closeDrawer()
                                        vm.newChat()
                                        popToChat()
                                    },
                                    onMore = {
                                        closeDrawer()
                                        showMoreSheet = true
                                    },
                                    onSelectConversation = { id ->
                                        closeDrawer()
                                        vm.selectConversation(id)
                                        popToChat()
                                    },
                                    onNewChat = {
                                        closeDrawer()
                                        vm.newChat()
                                        popToChat()
                                    },
                                    onOpenSettings = {
                                        closeDrawer()
                                        pushRoute(AppRoute.Settings)
                                    },
                                    onRename = { id, title -> vm.renameConversation(id, title) },
                                    onTogglePin = { id -> vm.togglePinConversation(id) },
                                    onDelete = { id -> vm.deleteConversation(id) },
                                    onShare = { conv -> shareText(context, vm.formatConversationForShare(conv)) }
                                )
                            }
                        ) {
                            ChatScreen(
                                state = state,
                                vm = vm,
                                focusRequester = focusRequester,
                                isAttachSheetOpen = showAttachSheet,
                                speakingId = speakingId,
                                onOpenDrawer = { drawerOpen = true },
                                onOpenVoice = { voiceOverlayOpen = true },
                                onOpenAttachSheet = { showAttachSheet = true },
                                onOpenModelSheet = { showModelSheet = true },
                                onOpenMore = { showMoreSheet = true },
                                onImageViewer = { imgs, idx -> imageViewer = imgs to idx },
                                onPreviewFile = { att -> previewFile = att },
                                onSpeakMessage = { msg ->
                                    tts.speak(msg.id, msg.content, state.settings.voiceSpeed, state.settings.voicePitch)
                                },
                                onStopSpeak = { tts.stop() },
                                onToast = { msg -> showSnack(msg) },
                                onShareMessage = { msg: ChatMessage ->
                                    shareText(context, msg.content)
                                }
                            )
                        }
                    }

                    AppRoute.Settings -> {
                        SettingsHomeScreen(
                            onBack = { popRoute() },
                            onOpenDetail = { detailKey -> pushRoute(AppRoute.SettingDetail(detailKey)) },
                            onToast = { msg -> showSnack(msg) }
                        )
                    }

                    is AppRoute.SettingDetail -> {
                        SettingsDetailScreen(
                            route = route.detailKey,
                            state = state,
                            vm = vm,
                            onBack = { popRoute() },
                            onNavigate = { nextKey -> pushRoute(AppRoute.SettingDetail(nextKey)) },
                            onToast = { msg -> showSnack(msg) },
                            onPreviewVoice = {
                                tts.speak(
                                    "voice_preview",
                                    "你好，我是你的智能助手。今天想聊些什么？很高兴在这里见到你。",
                                    state.settings.voiceSpeed,
                                    state.settings.voicePitch
                                )
                            },
                            onShareExport = {
                                val all = state.conversations.joinToString("\n\n---\n\n") { vm.formatConversationForShare(it) }
                                if (all.isBlank()) showSnack("暂无聊天记录可导出")
                                else shareText(context, all)
                            }
                        )
                    }
                }
            }

            // 全局 Snackbar
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 92.dp, start = 24.dp, end = 24.dp)
            ) { data ->
                Snackbar(
                    containerColor = colors.composer,
                    contentColor = colors.textPrimary,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
                ) {
                    Text(data.visuals.message, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }

            // 底部弹层与全屏覆盖层
            if (showAttachSheet) {
                AttachBottomSheet(
                    onDismiss = { showAttachSheet = false },
                    onPickImages = {
                        photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onTakePhoto = {
                        try {
                            cameraLauncher.launch(null)
                        } catch (e: ActivityNotFoundException) {
                            showSnack("设备上未找到相机应用，可试用示例图片")
                        }
                    },
                    onPickFiles = {
                        filePickerLauncher.launch(arrayOf("*/*"))
                    },
                    onAddSampleImages = { vm.addSampleImageAttachments() },
                    onAddSingleSampleImage = { vm.addSingleSampleImage(0) },
                    onAddSampleFiles = { vm.addSampleFileAttachments() },
                    onPromptSelected = { prompt -> vm.sendCurrent(overrideText = prompt) }
                )
            }

            if (showModelSheet) {
                ModelBottomSheet(
                    selectedName = state.settings.selectedModel,
                    transportLabel = state.transportStatus?.label ?: "正在同步",
                    onSelect = { modelName ->
                        vm.updateSettings(state.settings.copy(selectedModel = modelName))
                    },
                    onOpenTransport = { pushRoute(AppRoute.SettingDetail("transport")) },
                    onDismiss = { showModelSheet = false }
                )
            }

            if (showMoreSheet) {
                MoreBottomSheet(
                    transportLabel = state.transportStatus?.label ?: "正在同步",
                    onNewChat = { vm.newChat(); popToChat() },
                    onSearchChats = {
                        popToChat()
                        drawerSearchMode = true
                        drawerOpen = true
                    },
                    onVoice = { voiceOverlayOpen = true },
                    onTransport = { pushRoute(AppRoute.SettingDetail("transport")) },
                    onSettings = { pushRoute(AppRoute.Settings) },
                    onDismiss = { showMoreSheet = false }
                )
            }

            imageViewer?.let { (images, index) ->
                AttachmentImageViewer(
                    images = images,
                    initialIndex = index,
                    onDismiss = { imageViewer = null }
                )
            }

            previewFile?.let { att ->
                FilePreviewDialog(attachment = att, onDismiss = { previewFile = null })
            }

            if (voiceOverlayOpen) {
                VoiceOverlay(
                    tts = tts,
                    voiceName = state.settings.voiceName,
                    voiceSpeed = state.settings.voiceSpeed,
                    onDismiss = {
                        voiceOverlayOpen = false
                        tts.stop()
                    }
                )
            }
        }
    }
}

private fun shareText(context: Context, text: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "分享对话"))
    }
}
