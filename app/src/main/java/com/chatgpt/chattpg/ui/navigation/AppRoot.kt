package com.chatgpt.chattpg.ui.navigation

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.chatgpt.chattpg.data.model.Attachment
import com.chatgpt.chattpg.data.model.AttachmentKind
import com.chatgpt.chattpg.data.model.ChatMessage
import com.chatgpt.chattpg.data.model.MessageRole
import com.chatgpt.chattpg.data.model.MessageStatus
import com.chatgpt.chattpg.data.model.ThemeMode
import com.chatgpt.chattpg.ui.chat.AttachAction
import com.chatgpt.chattpg.ui.chat.PluginBottomSheet
import com.chatgpt.chattpg.ui.chat.ChatScreen
import com.chatgpt.chattpg.ui.chat.ChatViewModel
import com.chatgpt.chattpg.ui.chat.VoiceOverlay
import com.chatgpt.chattpg.ui.components.AttachmentImageViewer
import com.chatgpt.chattpg.ui.components.FilePreviewDialog
import com.chatgpt.chattpg.ui.drawer.AppDrawerContent
import com.chatgpt.chattpg.ui.drawer.DrawerContainer
import com.chatgpt.chattpg.ui.more.LibraryScreen
import com.chatgpt.chattpg.ui.more.MoreAction
import com.chatgpt.chattpg.ui.more.MoreScreen
import com.chatgpt.chattpg.ui.settings.SettingsDetailScreen
import com.chatgpt.chattpg.ui.settings.SettingsHomeScreen
import com.chatgpt.chattpg.ui.singularity.SingularityBackdrop
import com.chatgpt.chattpg.ui.singularity.rememberSingularityController
import com.chatgpt.chattpg.ui.theme.ChatTheme
import com.chatgpt.chattpg.ui.theme.LocalChatColors
import com.chatgpt.chattpg.ui.theme.OneUiEmphasized
import com.chatgpt.chattpg.ui.theme.OneUiStandard
import com.chatgpt.chattpg.util.TtsHelper
import kotlinx.coroutines.launch

sealed interface AppRoute {
    data object Chat : AppRoute
    data object Settings : AppRoute
    data class Library(val kind: AttachmentKind) : AppRoute
    data class SettingDetail(val detailKey: String) : AppRoute
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val vm: ChatViewModel = viewModel()
    LifecycleResumeEffect(vm) {
        vm.onForeground()
        onPauseOrDispose { }
    }
    val state by vm.uiState.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val focusRequester = remember { FocusRequester() }
    val tts = remember { TtsHelper(context) }
    val speakingId by tts.speakingId.collectAsState()

    DisposableEffect(Unit) {
        onDispose { tts.shutdown() }
    }

    val settings = state.settings
    val darkTheme = when (settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val singularity = rememberSingularityController(darkTheme)

    val routeStack = remember { mutableStateListOf<AppRoute>(AppRoute.Chat) }
    val focusManager = LocalFocusManager.current
    var moreSelected by rememberSaveable { mutableStateOf(false) }
    var isBackTransition by remember { mutableStateOf(false) }

    fun pushRoute(route: AppRoute) {
        if (routeStack.last() == route) return
        focusManager.clearFocus()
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
        moreSelected = false
        isBackTransition = routeStack.size > 1
        while (routeStack.size > 1) routeStack.removeAt(routeStack.lastIndex)
    }

    val currentRoute = routeStack.last()

    var drawerOpen by remember { mutableStateOf(false) }
    var showPlugins by remember { mutableStateOf(false) }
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
            tts.speak(last.id, last.content, settings.voiceSpeed, settings.voicePitch)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = remember { ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8) }
    ) { uris ->
        if (uris.isNotEmpty()) vm.importImageUris(context, uris)
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = remember { ActivityResultContracts.OpenMultipleDocuments() }
    ) { uris ->
        if (uris.isNotEmpty()) vm.importFileUris(context, uris)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = remember { ActivityResultContracts.TakePicturePreview() }
    ) { bitmap ->
        if (bitmap != null) vm.addCapturedBitmap(context, bitmap) else showSnack("未获取到照片")
    }

    BackHandler(enabled = (currentRoute != AppRoute.Chat || moreSelected) && !drawerOpen) {
        if (!popRoute()) moreSelected = false
    }

    ChatTheme(darkTheme = darkTheme, fontScale = state.settings.fontScale) {
        val colors = LocalChatColors.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            SingularityBackdrop(controller = singularity, modifier = Modifier.matchParentSize())
            AnimatedContent(
                targetState = currentRoute,
                transitionSpec = {
                    val direction = if (isBackTransition) -1 else 1
                    val enter = slideInHorizontally(tween(345, easing = OneUiEmphasized)) {
                        direction * it / 5
                    }
                    val exit = slideOutHorizontally(tween(200, easing = OneUiStandard)) { -direction * it / 9 }
                    val lift = scaleIn(tween(345, easing = OneUiEmphasized), initialScale = 0.96f)
                    ((enter + lift + fadeIn(tween(200, 15, OneUiStandard))) togetherWith
                        (exit + fadeOut(tween(155)))).using(null)
                },
                label = "routeTransition",
                modifier = Modifier.fillMaxSize()
            ) { route ->
                when (route) {
                    is AppRoute.Chat -> {
                        DrawerContainer(
                            drawerOpen = drawerOpen,
                            swipeEnabled = !moreSelected || drawerOpen,
                            onDrawerOpenChange = { open ->
                                drawerOpen = open
                                if (open) focusManager.clearFocus()
                            },
                            drawerContent = { closeDrawer ->
                                AppDrawerContent(
                                    conversations = state.conversations,
                                    activeConversationId = state.activeConversationId,
                                    onHome = {
                                        closeDrawer()
                                        if (state.activeConversationId != null) vm.newChat()
                                        popToChat()
                                    },
                                    onMore = {
                                        closeDrawer()
                                        moreSelected = true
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
                            MainTabs(
                                more = moreSelected,
                                drawerOpen = drawerOpen,
                                onTabChange = { more ->
                                    focusManager.clearFocus()
                                    moreSelected = more
                                },
                                onOpenDrawer = {
                                    focusManager.clearFocus()
                                    drawerOpen = true
                                },
                                onOpenSettings = { pushRoute(AppRoute.Settings) },
                                onOpenVoice = { voiceOverlayOpen = true },
                            ) { more ->
                                if (more) {
                                    MoreScreen(
                                        conversations = state.conversations,
                                        onAction = { action ->
                                            when (action) {
                                                MoreAction.FILES -> pushRoute(AppRoute.Library(AttachmentKind.FILE))
                                                MoreAction.IMAGES -> pushRoute(AppRoute.Library(AttachmentKind.IMAGE))
                                                MoreAction.NEW_CHAT -> {
                                                    vm.newChat()
                                                    popToChat()
                                                }
                                                MoreAction.SYNC -> pushRoute(AppRoute.SettingDetail("transport"))
                                                MoreAction.CUSTOMIZE -> pushRoute(AppRoute.SettingDetail("customize"))
                                                MoreAction.DATA -> pushRoute(AppRoute.SettingDetail("data"))
                                            }
                                        },
                                        onOpenChat = { id ->
                                            vm.selectConversation(id)
                                            popToChat()
                                        },
                                        onToast = ::showSnack,
                                        singularity = singularity,
                                        darkTheme = darkTheme,
                                        onSingularityDarkChange = { dark ->
                                            vm.updateSettings(
                                                settings.copy(
                                                    themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT
                                                )
                                            )
                                        }
                                    )
                                } else {
                                    ChatScreen(
                                        state = state,
                                        vm = vm,
                                        focusRequester = focusRequester,
                                        speakingId = speakingId,
                                        onOpenVoice = { voiceOverlayOpen = true },
                                        onAttachAction = { action ->
                                            when (action) {
                                                AttachAction.CAMERA -> try {
                                                    cameraLauncher.launch(null)
                                                } catch (e: ActivityNotFoundException) {
                                                    showSnack("设备上未找到相机应用，可在插件中试用示例图片")
                                                }
                                                AttachAction.PHOTOS -> photoPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                                AttachAction.FILES -> filePickerLauncher.launch(arrayOf("*/*"))
                                                AttachAction.PLUGINS -> showPlugins = true
                                            }
                                        },
                                        onImageViewer = { imgs, idx -> imageViewer = imgs to idx },
                                        onPreviewFile = { att -> previewFile = att },
                                        onSpeakMessage = { msg ->
                                            tts.speak(msg.id, msg.content, settings.voiceSpeed, settings.voicePitch)
                                        },
                                        onStopSpeak = { tts.stop() },
                                        onToast = { msg -> showSnack(msg) },
                                        onShareMessage = { msg: ChatMessage ->
                                            shareText(context, msg.content)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    is AppRoute.Library -> LibraryScreen(
                        kind = route.kind,
                        conversations = state.conversations,
                        onBack = { popRoute() },
                        onImage = { images, index -> imageViewer = images to index },
                        onFile = { previewFile = it }
                    )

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
                                    settings.voiceSpeed,
                                    settings.voicePitch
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
                    .imePadding()
                    .padding(bottom = 92.dp, start = 24.dp, end = 24.dp)
            ) { data ->
                Snackbar(
                    containerColor = if (colors.isDark) colors.inset else colors.textPrimary,
                    contentColor = androidx.compose.ui.graphics.Color.White,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp)
                ) {
                    Text(data.visuals.message, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }

            // 底部弹层与全屏覆盖层
            if (showPlugins) {
                PluginBottomSheet(
                    onDismiss = { showPlugins = false },
                    onAddSampleImages = { vm.addSampleImageAttachments() },
                    onAddSingleSampleImage = { vm.addSingleSampleImage(0) },
                    onAddSampleFiles = { vm.addSampleFileAttachments() },
                    onPromptSelected = { prompt -> vm.sendCurrent(overrideText = prompt) }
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
                    voiceName = settings.voiceName,
                    voiceSpeed = settings.voiceSpeed,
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
