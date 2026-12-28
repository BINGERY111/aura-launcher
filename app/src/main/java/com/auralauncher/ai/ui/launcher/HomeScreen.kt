package com.auralauncher.ai.ui.launcher

import android.app.WallpaperManager
import android.content.Intent
import android.provider.AlarmClock
import android.provider.CalendarContract
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralauncher.ai.ai.DeepSeekClient
import com.auralauncher.ai.data.DesktopRepository
import com.auralauncher.ai.model.AssistantMode
import com.auralauncher.ai.model.ThinkingDepth
import com.auralauncher.ai.model.WallpaperPreset
import com.auralauncher.ai.system.HomeQuickMetrics
import com.auralauncher.ai.system.ReleaseInfo
import com.auralauncher.ai.system.UpdateUiState
import com.auralauncher.ai.ui.ai.DeepSeekModelAndThinkingSection
import com.auralauncher.ai.ui.theme.AiGlowPillSurface
import com.auralauncher.ai.ui.theme.AmbientStarlightLayer
import com.auralauncher.ai.ui.theme.AuraAmber
import com.auralauncher.ai.ui.theme.AuraBlue
import com.auralauncher.ai.ui.theme.AuraCyan
import com.auralauncher.ai.ui.theme.AuraMint
import com.auralauncher.ai.ui.theme.AuraViolet
import com.auralauncher.ai.ui.theme.DesktopLiveWallpaperLayer
import com.auralauncher.ai.ui.theme.GlassSurface
import com.auralauncher.ai.ui.theme.ProvideSharedIconFrameAnimation
import com.auralauncher.ai.ui.theme.pagerTransitionEffect
import com.auralauncher.ai.ui.theme.touchSparkEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    viewModel: LauncherViewModel,
    isDefaultLauncher: Boolean = true,
    onRequestDefaultHome: () -> Unit = {}
) {
    val layout by viewModel.layout.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val aiConfig by viewModel.aiConfig.collectAsState()
    val memos by viewModel.memos.collectAsState()
    val appsByPackage by viewModel.appsByPackage.collectAsState()
    val badgeCounts by viewModel.badgeCounts.collectAsState()
    val isFlashlightOn by viewModel.systemActions.isFlashlightOn.collectAsState()
    val iconVersion by viewModel.iconVersion.collectAsState()
    val isEditMode by viewModel.isEditMode.collectAsState()
    val currentPageState by viewModel.currentPage.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val dismissedUpdateTag by viewModel.dismissedUpdateTag.collectAsState()
    val activeDrag by viewModel.activeDrag.collectAsState()

    val pageCount = layout.pages.size.coerceAtLeast(1)
    val pagerState = rememberPagerState(initialPage = currentPageState.coerceIn(0, pageCount - 1)) { pageCount }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val density = LocalDensity.current
    val rootView = LocalView.current

    var showQuickApiDialog by remember { mutableStateOf(false) }
    var isDraggingItem by remember { mutableStateOf(false) }
    var isItemPressActive by remember { mutableStateOf(false) }

    LaunchedEffect(pagerState.currentPage) {
        viewModel.setCurrentPage(pagerState.currentPage)
    }
    LaunchedEffect(currentPageState, pageCount) {
        val target = currentPageState.coerceIn(0, pageCount - 1)
        if (pagerState.currentPage != target) {
            pagerState.animateScrollToPage(target)
        }
    }

    val parallaxProvider: () -> Float = remember(pagerState, pageCount) {
        {
            if (pageCount > 1) {
                ((pagerState.currentPage + pagerState.currentPageOffsetFraction) / (pageCount - 1).toFloat()).coerceIn(0f, 1f)
            } else 0.5f
        }
    }

    // Native live wallpaper horizontal parallax driven cleanly via snapshotFlow (zero recomposition!)
    LaunchedEffect(pagerState, pageCount, settings.wallpaperParallax, settings.wallpaperPreset) {
        if (!settings.wallpaperParallax || settings.wallpaperPreset != WallpaperPreset.SYSTEM_WALLPAPER || pageCount <= 1) return@LaunchedEffect
        snapshotFlow {
            val raw = ((pagerState.currentPage + pagerState.currentPageOffsetFraction) / (pageCount - 1).toFloat()).coerceIn(0f, 1f)
            (raw * 200f).toInt() / 200f
        }
            .distinctUntilChanged()
            .collect { fraction ->
                val token = rootView.windowToken ?: return@collect
                runCatching {
                    val wm = WallpaperManager.getInstance(context)
                    wm.setWallpaperOffsetSteps(1f / (pageCount - 1).coerceAtLeast(1), 1f)
                    wm.setWallpaperOffsets(token, fraction, 0.5f)
                }
            }
    }

    var accumulatedVerticalDrag by remember { mutableFloatStateOf(0f) }
    var verticalGestureHandled by remember { mutableStateOf(false) }

    ProvideSharedIconFrameAnimation(
        frameStyle = settings.grid.iconFrame,
        pauseAnimation = pagerState.isScrollInProgress || activeDrag != null
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                // Parent-attached touch spark modifier: ZERO touch blocking + sparks draw cleanly on top!
                .touchSparkEffect(enabled = settings.enableTouchParticles)
        ) {
            // 1. Live / Custom / System Wallpaper Layer (pauses ambient phase while swiping pages for silky 120Hz!)
            DesktopLiveWallpaperLayer(
                preset = settings.wallpaperPreset,
                customImagePath = settings.customWallpaperPath,
                parallaxProvider = parallaxProvider,
                animate = !pagerState.isScrollInProgress && activeDrag == null
            )

            // 2. Gentle Ambient Floating Starlight Particles
            AmbientStarlightLayer(enabled = settings.enableAmbientParticles)

            // 3. Main Interactive Desktop Layer
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0x38050A18),
                                Color.Transparent,
                                Color.Transparent,
                                Color(0x60050A18)
                            )
                        )
                    )
                    .pointerInput(settings.doubleTapAction, isEditMode) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (!isEditMode && !isItemPressActive && !isDraggingItem) {
                                    viewModel.executeGesture(settings.doubleTapAction, context)
                                }
                            },
                            onLongPress = {
                                if (!isItemPressActive && !isDraggingItem) {
                                    viewModel.toggleEditMode(!isEditMode)
                                }
                            }
                        )
                    }
                    .pointerInput(settings.swipeUpAction, settings.swipeDownAction, isEditMode) {
                        detectVerticalDragGestures(
                            onDragStart = {
                                accumulatedVerticalDrag = 0f
                                verticalGestureHandled = false
                            },
                            onVerticalDrag = { _, dragAmount ->
                                if (isEditMode || isDraggingItem || verticalGestureHandled) return@detectVerticalDragGestures
                                accumulatedVerticalDrag += dragAmount
                                if (accumulatedVerticalDrag < -95f) {
                                    verticalGestureHandled = true
                                    viewModel.executeGesture(settings.swipeUpAction, context)
                                } else if (accumulatedVerticalDrag > 115f) {
                                    verticalGestureHandled = true
                                    viewModel.executeGesture(settings.swipeDownAction, context)
                                }
                            }
                        )
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    AnimatedVisibility(visible = isEditMode, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                        EditModeTopBar(
                            onAddPage = {
                                val idx = viewModel.desktopRepository.addEmptyPage()
                                coroutineScope.launch { pagerState.animateScrollToPage(idx) }
                            },
                            onAddWidget = { viewModel.openWidgetPicker(true) },
                            onOrganize = { viewModel.openOrganizerSheet(true) },
                            onSettings = { viewModel.openSettings() },
                            onDone = { viewModel.toggleEditMode(false) }
                        )
                    }

                    // Multi-Page Desktop Pager with zero-recomposition 3D / Cube / Zoom Transitions
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                val b = coords.boundsInRoot()
                                val padX = with(density) { 10.dp.toPx() }
                                val padY = with(density) { 6.dp.toPx() }
                                viewModel.gridBoundsInRoot = Rect(
                                    left = b.left + padX,
                                    top = b.top + padY,
                                    right = (b.right - padX).coerceAtLeast(b.left + padX + 1f),
                                    bottom = (b.bottom - padY).coerceAtLeast(b.top + padY + 1f)
                                )
                            }
                    ) {
                        HorizontalPager(
                            state = pagerState,
                            userScrollEnabled = !isDraggingItem && activeDrag == null,
                            // Keep source page composed across ALL pages while dragging so cross-page gestures never cancel!
                            beyondViewportPageCount = if (activeDrag != null) pageCount.coerceAtMost(8) else 1,
                            modifier = Modifier.fillMaxSize()
                        ) { pageIdx ->
                            val page = layout.pages.getOrNull(pageIdx) ?: return@HorizontalPager
                            val protectedTopRows = if (pageIdx == 0) {
                                DesktopRepository.protectedPageZeroRows(settings.grid, settings.showClockHeader)
                            } else 0

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pagerTransitionEffect(settings.pageTransition) {
                                        (pagerState.currentPage - pageIdx) + pagerState.currentPageOffsetFraction
                                    }
                            ) {
                            // Page 1 Permanent Protected Smart Hub (Clock, Flashlight, Settings, Next Alarm, Battery/Status, Auto-hiding DeepSeek API Prompt)
                            // NEVER disappears after AI organize!
                            if (pageIdx == 0 && settings.showClockHeader && !isEditMode && !isDraggingItem) {
                                PageOneSmartHub(
                                    viewModel = viewModel,
                                    isDefaultLauncher = isDefaultLauncher,
                                    isFlashlightOn = isFlashlightOn,
                                    isDeepSeekConfigured = aiConfig.isConfigured || aiConfig.usesExternalAssistant,
                                    unreadCount = badgeCounts.values.sum(),
                                    latestMemoTitle = memos.firstOrNull()?.title,
                                    updateState = updateState,
                                    onRequestDefaultHome = onRequestDefaultHome,
                                    onConfigureDeepSeek = { showQuickApiDialog = true },
                                    onOpenUpdateSettings = { viewModel.openSettings(initialSection = 3) },
                                    onSummarizeNotifications = { viewModel.askAiSummarizeNotifications() },
                                    onQuickFlashlight = { viewModel.toggleFlashlightQuick() },
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 10.dp, start = 16.dp, end = 16.dp)
                                )
                            }

                            DesktopPageGrid(
                                page = page,
                                pageIndex = pageIdx,
                                totalPages = pageCount,
                                protectedTopRows = protectedTopRows,
                                grid = settings.grid,
                                appsByPackage = appsByPackage,
                                badgeCounts = badgeCounts,
                                showNotificationBadges = settings.showNotificationBadges,
                                iconPackManager = viewModel.iconPackManager,
                                iconVersion = iconVersion,
                                appRepository = viewModel.appRepository,
                                widgetHostManager = viewModel.widgetHostManager,
                                isEditMode = isEditMode,
                                onDraggingChanged = { dragging -> isDraggingItem = dragging },
                                onItemPressChanged = { active -> isItemPressActive = active },
                                onCrossPageDragStart = { item, rootPos ->
                                    viewModel.startDesktopDrag(pageIdx, item, rootPos)
                                },
                                onCrossPageDragMove = { rootPos ->
                                    viewModel.updateDragFingerPos(rootPos)
                                },
                                onCrossPageDragEnd = { item, topActionName, rootPos ->
                                    val targetPage = viewModel.currentPage.value
                                    val gridCfg = settings.grid
                                    val minRow = if (targetPage == 0) {
                                        DesktopRepository.protectedPageZeroRows(gridCfg, settings.showClockHeader)
                                    } else 0
                                    val (col, row, _) = mapRootPosToGridCell(
                                        fingerRootPos = rootPos,
                                        gridBounds = viewModel.gridBoundsInRoot,
                                        columns = gridCfg.columns,
                                        rows = gridCfg.rows,
                                        minRow = minRow
                                    )
                                    val targetPageObj = layout.pages.getOrNull(targetPage)
                                    val occupant = targetPageObj?.items?.firstOrNull {
                                        it.id != item.id && col >= it.col && col < it.col + it.spanX &&
                                            row >= it.row && row < it.row + it.spanY
                                    }
                                    val suggestedFolder = if (item is com.auralauncher.ai.model.AppGridItem && occupant is com.auralauncher.ai.model.AppGridItem) {
                                        appsByPackage[occupant.packageName]?.category?.displayName
                                            ?: appsByPackage[item.packageName]?.category?.displayName
                                            ?: "新分类"
                                    } else "新分类"
                                    viewModel.finishCrossPageDrag(
                                        targetPageIndex = targetPage,
                                        targetCol = col,
                                        targetRow = row,
                                        topAction = topActionName,
                                        suggestedFolderName = suggestedFolder
                                    )
                                },
                                onCrossPageDragCancel = {
                                    viewModel.cancelCrossPageDrag()
                                },
                                onLaunchApp = { pkg, act -> viewModel.launchApp(pkg, act, context) },
                                onOpenFolder = { folder -> viewModel.openFolder(pageIdx, folder) },
                                onMoveOrMergeItem = { id, c, r, folderName ->
                                    viewModel.moveOrMergeItem(pageIdx, id, c, r, folderName)
                                },
                                onMoveItemToAdjacentPage = { id, delta ->
                                    viewModel.moveItemToAdjacentPage(pageIdx, id, delta)
                                },
                                onDissolveFolder = { folderId ->
                                    viewModel.dissolveFolder(pageIdx, folderId)
                                },
                                onRemoveItem = { id ->
                                    viewModel.desktopRepository.removeItemFromPage(pageIdx, id)
                                },
                                onRemoveWidget = { id, widgetId ->
                                    viewModel.removeWidget(pageIdx, id, widgetId)
                                },
                                onResizeWidget = { id, sx, sy ->
                                    viewModel.desktopRepository.resizeWidget(pageIdx, id, sx, sy, settings.grid)
                                },
                                onPinToDock = { app -> viewModel.pinToDock(app) },
                                onHideApp = { app -> viewModel.hideApp(app) },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Page Indicator Dots
                if (pageCount > 1 || isEditMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(pageCount) { idx ->
                            val active = idx == pagerState.currentPage
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .height(6.dp)
                                    .width(if (active) 22.dp else 6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (active) AuraCyan else Color.White.copy(alpha = 0.4f)
                                    )
                                    .clickable {
                                        coroutineScope.launch { pagerState.animateScrollToPage(idx) }
                                    }
                            )
                        }
                    }
                }

                // Floating AI Voice & Search Capsule
                if (settings.showAiCapsule) {
                    val capsulePlaceholder = when (aiConfig.assistantMode) {
                        AssistantMode.AURA_BUILTIN -> "问灵枢 AI 或上滑搜索应用..."
                        AssistantMode.SYSTEM_ASSISTANT -> "唤起系统默认 AI 助手..."
                        AssistantMode.EXTERNAL_APP -> "唤起 ${aiConfig.externalAssistantLabel.ifBlank { "外部 AI 助手" }}..."
                    }
                    AiBottomCapsule(
                        placeholderText = capsulePlaceholder,
                        onSearchClick = { viewModel.openAppDrawer(true) },
                        onAiChatClick = { viewModel.openAiOverlay(autoListen = false, hostActivity = context) },
                        onAiOrganizeClick = { viewModel.openOrganizerSheet(true) },
                        onAiVoiceClick = { viewModel.openAiOverlay(autoListen = true, hostActivity = context) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 6.dp)
                    )
                }

                // Persistent Translucent Glass Dock Bar
                if (layout.dock.isNotEmpty()) {
                    GlassSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, bottom = 10.dp, top = 2.dp),
                        shape = RoundedCornerShape(28.dp),
                        tint = Color(0x7A0C1324)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            layout.dock.forEach { dockItem ->
                                val appInfo = appsByPackage[dockItem.packageName]
                                if (appInfo != null) {
                                    val bmp = remember(appInfo.packageName, iconVersion) {
                                        viewModel.iconPackManager.getOrLoadIconAsync(appInfo.packageName, appInfo.activityName)
                                    }
                                    val badge = if (settings.showNotificationBadges) (badgeCounts[appInfo.packageName] ?: 0) else 0
                                    AppIconTile(
                                        appInfo = appInfo,
                                        iconBitmap = bmp,
                                        iconSize = (settings.grid.iconSizeDp - 2).coerceAtLeast(44).dp,
                                        iconShape = settings.grid.iconShape,
                                        frameStyle = settings.grid.iconFrame,
                                        showLabel = false,
                                        badgeCount = badge,
                                        showRemoveFromDock = true,
                                        appRepository = viewModel.appRepository,
                                        onClick = { viewModel.launchApp(appInfo.packageName, appInfo.activityName, context) },
                                        onRemoveFromDock = { viewModel.desktopRepository.removeFromDock(appInfo.packageName) },
                                        onHideApp = { viewModel.hideApp(appInfo) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }

    if (showQuickApiDialog) {
        QuickDeepSeekKeyDialog(
            deepSeekClient = viewModel.deepSeekClient,
            currentBaseUrl = aiConfig.baseUrl,
            currentModel = aiConfig.model,
            currentThinkingDepth = aiConfig.thinkingDepth,
            onSave = { key, url, model, depth ->
                viewModel.saveQuickDeepSeekKey(key, url, model, depth)
                showQuickApiDialog = false
            },
            onOpenFullSettings = {
                showQuickApiDialog = false
                viewModel.openSettings(initialSection = 1)
            },
            onDismiss = { showQuickApiDialog = false }
        )
    }

    // Automatic OTA Update Popup Dialog — automatically pops up on desktop whenever a new release is pushed!
    val showAutoUpdateDialog = when (val st = updateState) {
        is UpdateUiState.Available -> dismissedUpdateTag != st.release.tagName
        is UpdateUiState.Downloading -> true
        is UpdateUiState.ReadyToInstall -> true
        else -> false
    }
    if (showAutoUpdateDialog) {
        AutoUpdatePopupDialog(
            updateState = updateState,
            onDownload = { release -> viewModel.downloadAndInstallUpdate(release) },
            onInstallReady = { file -> viewModel.gitHubUpdater.launchApkInstaller(file) },
            onDismiss = { tag -> viewModel.dismissUpdateDialog(tag) }
        )
    }
}

@Composable
private fun AutoUpdatePopupDialog(
    updateState: UpdateUiState,
    onDownload: (ReleaseInfo) -> Unit,
    onInstallReady: (java.io.File) -> Unit,
    onDismiss: (String) -> Unit
) {
    when (updateState) {
        is UpdateUiState.Available -> {
            val rel = updateState.release
            AlertDialog(
                onDismissRequest = { onDismiss(rel.tagName) },
                title = { Text("🎉 发现灵枢桌面新版本 ${rel.tagName}") },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(rel.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(rel.changelog.take(500), fontSize = 12.5.sp, lineHeight = 18.sp)
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { onDownload(rel) },
                        colors = ButtonDefaults.buttonColors(containerColor = AuraBlue)
                    ) { Text("立即下载更新") }
                },
                dismissButton = {
                    TextButton(onClick = { onDismiss(rel.tagName) }) { Text("稍后提醒") }
                }
            )
        }
        is UpdateUiState.Downloading -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("正在下载 ${updateState.release.tagName}...") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("下载进度：${(updateState.progress * 100).toInt()}%", fontSize = 13.sp)
                        LinearProgressIndicator(
                            progress = { updateState.progress },
                            color = AuraCyan,
                            modifier = Modifier.fillMaxWidth().clip(CircleShape)
                        )
                    }
                },
                confirmButton = {}
            )
        }
        is UpdateUiState.ReadyToInstall -> {
            AlertDialog(
                onDismissRequest = { onDismiss(updateState.release.tagName) },
                title = { Text("新版本 ${updateState.release.tagName} 已就绪") },
                text = { Text("安装包已下载完成，点击立即拉起系统安装覆盖升级。", fontSize = 13.sp) },
                confirmButton = {
                    Button(
                        onClick = { onInstallReady(updateState.apkFile) },
                        colors = ButtonDefaults.buttonColors(containerColor = AuraMint, contentColor = Color(0xFF061A18))
                    ) { Text("立即安装", fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = { onDismiss(updateState.release.tagName) }) { Text("稍后") }
                }
            )
        }
        else -> Unit
    }
}

@Composable
private fun PageOneSmartHub(
    viewModel: LauncherViewModel,
    isDefaultLauncher: Boolean,
    isFlashlightOn: Boolean,
    isDeepSeekConfigured: Boolean,
    unreadCount: Int,
    latestMemoTitle: String?,
    updateState: UpdateUiState,
    onRequestDefaultHome: () -> Unit,
    onConfigureDeepSeek: () -> Unit,
    onOpenUpdateSettings: () -> Unit,
    onSummarizeNotifications: () -> Unit,
    onQuickFlashlight: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var metrics by remember {
        mutableStateOf(
            HomeQuickMetrics(
                batteryPercent = 100,
                isCharging = false,
                networkLabel = "在线",
                nextAlarmLabel = "读取闹钟…",
                hasAlarm = false
            )
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                nowMillis = System.currentTimeMillis()
                metrics = withContext(Dispatchers.IO) { viewModel.systemActions.getHomeQuickMetrics() }
                delay(15_000L)
            }
        }
    }

    val timeText = remember(nowMillis) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nowMillis))
    }
    val dateText = remember(nowMillis) {
        SimpleDateFormat("M月d日 EEEE", Locale.CHINA).format(Date(nowMillis))
    }
    val greeting = remember(nowMillis) {
        val h = Calendar.getInstance().apply { timeInMillis = nowMillis }.get(Calendar.HOUR_OF_DAY)
        when (h) {
            in 5..10 -> "早安 · 新的一天充满灵感"
            in 11..13 -> "午安 · 记得小憩片刻"
            in 14..18 -> "下午好 · 保持高效专注"
            in 19..22 -> "晚上好 · 享受轻松时光"
            else -> "夜深了 · 注意保护眼睛"
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Large Glass Clock + Date + Greeting
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = timeText,
                    color = Color.White,
                    fontSize = 54.sp,
                    fontWeight = FontWeight.ExtraLight,
                    letterSpacing = (-1.5).sp,
                    style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.5f), Offset(0f, 3f), 12f)),
                    modifier = Modifier.clickable {
                        runCatching {
                            context.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                )
                Text(
                    text = "$dateText  ·  $greeting",
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 12.5.sp,
                    style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 1.5f), 6f)),
                    modifier = Modifier.clickable {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build())
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                )
            }

            // Quick Flashlight (bright glowing when ON, dimmed when OFF) & Settings icon pills
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (isFlashlightOn) {
                                Brush.radialGradient(listOf(Color(0xEEFFE082), AuraAmber.copy(alpha = 0.75f)))
                            } else {
                                Brush.radialGradient(listOf(Color(0x400E1629), Color(0x400E1629)))
                            }
                        )
                        .border(
                            width = if (isFlashlightOn) 1.4.dp else 0.7.dp,
                            color = if (isFlashlightOn) Color(0xFFFFF3C4) else Color.White.copy(alpha = 0.14f),
                            shape = CircleShape
                        )
                        .clickable(onClick = onQuickFlashlight),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isFlashlightOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                        contentDescription = if (isFlashlightOn) "关闭手电筒" else "打开手电筒",
                        tint = if (isFlashlightOn) Color(0xFF2B1800) else Color.White.copy(alpha = 0.36f),
                        modifier = Modifier.size(17.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(0x5512203E))
                        .border(0.8.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                        .clickable { viewModel.openSettings() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "设置", tint = Color.White, modifier = Modifier.size(17.dp))
                }
            }
        }

        // 2-Column Smart Info Cards: Next Alarm + Device/Notifications Status
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Alarm Card
            GlassSurface(
                modifier = Modifier
                    .weight(1f)
                    .clickable {
                        runCatching {
                            context.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    },
                shape = RoundedCornerShape(20.dp),
                tint = Color(0x780D1830)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Alarm,
                        contentDescription = null,
                        tint = if (metrics.hasAlarm) AuraCyan else Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("闹钟提醒", color = Color.White.copy(alpha = 0.6f), fontSize = 10.5.sp)
                        Text(
                            text = metrics.nextAlarmLabel,
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Battery + Notifications / Memo Card
            GlassSurface(
                modifier = Modifier
                    .weight(1f)
                    .clickable {
                        if (unreadCount > 0) onSummarizeNotifications()
                        else viewModel.openAiOverlay(autoListen = false)
                    },
                shape = RoundedCornerShape(20.dp),
                tint = Color(0x780D1830)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = when {
                            unreadCount > 0 -> Icons.Rounded.NotificationsActive
                            !latestMemoTitle.isNullOrBlank() -> Icons.AutoMirrored.Rounded.StickyNote2
                            metrics.isCharging -> Icons.Rounded.BatteryChargingFull
                            else -> Icons.Rounded.BatteryStd
                        },
                        contentDescription = null,
                        tint = if (unreadCount > 0) AuraMint else AuraCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "电量 ${metrics.batteryPercent}% · ${metrics.networkLabel}",
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = 10.5.sp,
                            maxLines = 1
                        )
                        Text(
                            text = when {
                                unreadCount > 0 -> "$unreadCount 条未读 · AI摘要"
                                !latestMemoTitle.isNullOrBlank() -> "备忘：$latestMemoTitle"
                                else -> "上滑搜索 · 问灵枢 AI"
                            },
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Auto-Hiding DeepSeek API Setup Prompt Card (disappears automatically once API Key is entered!)
        AnimatedVisibility(
            visible = !isDeepSeekConfigured,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xCC2C1F0E), Color(0xCC1A2442))
                        )
                    )
                    .border(
                        1.dp,
                        Brush.horizontalGradient(listOf(AuraAmber, AuraCyan)),
                        RoundedCornerShape(20.dp)
                    )
                    .clickable(onClick = onConfigureDeepSeek)
                    .padding(horizontal = 14.dp, vertical = 11.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Key, contentDescription = null, tint = AuraAmber, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("尚未添加 DeepSeek API Key", color = AuraAmber, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("点击立即输入，解锁 AI 智能整理与全能语音命令（输入后自动隐藏）", color = Color.White.copy(alpha = 0.82f), fontSize = 11.sp)
                    }
                    Text("配置 →", color = AuraCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Auto-Hiding Default Launcher Reminder (prevents returning to stock launcher when exiting apps)
        AnimatedVisibility(
            visible = !isDefaultLauncher,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xCC132445))
                    .border(1.dp, AuraCyan.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                    .clickable(onClick = onRequestDefaultHome)
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Home, contentDescription = null, tint = AuraCyan, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "尚未设为系统默认桌面，退出 App 可能切回原桌面 · 点此锁定",
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // GitHub Remote Update Ready Banner (appears automatically if newer release pushed to GitHub!)
        if (updateState is UpdateUiState.Available) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xCC112A3E))
                    .border(1.dp, AuraMint.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                    .clickable(onClick = onOpenUpdateSettings)
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = AuraMint, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "发现 GitHub 新版本 ${updateState.release.tagName}，点击一键下载更新",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickDeepSeekKeyDialog(
    deepSeekClient: DeepSeekClient,
    currentBaseUrl: String,
    currentModel: String,
    currentThinkingDepth: ThinkingDepth,
    onSave: (String, String, String, ThinkingDepth) -> Unit,
    onOpenFullSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    var apiKey by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf(currentBaseUrl.ifBlank { "https://api.deepseek.com" }) }
    var model by remember { mutableStateOf(currentModel.ifBlank { "deepseek-chat" }) }
    var thinkingDepth by remember { mutableStateOf(currentThinkingDepth) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("快速配置 DeepSeek AI") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("输入地址与 API Key 后将自动拉取并弹出可用模型列表；保存后首屏提示卡片自动隐藏。", fontSize = 12.sp)
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("API Base URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("DeepSeek API Key (sk-...)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                DeepSeekModelAndThinkingSection(
                    deepSeekClient = deepSeekClient,
                    baseUrl = baseUrl,
                    apiKey = apiKey,
                    selectedModel = model,
                    onModelSelected = { model = it },
                    thinkingDepth = thinkingDepth,
                    onThinkingDepthSelected = { thinkingDepth = it },
                    compactMode = true
                )
            }
        },
        confirmButton = {
            Button(
                enabled = apiKey.trim().isNotEmpty(),
                onClick = { onSave(apiKey, baseUrl, model, thinkingDepth) }
            ) { Text("保存并启用") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onOpenFullSettings) { Text("更多设置") }
                TextButton(onClick = onDismiss) { Text("稍后") }
            }
        }
    )
}

@Composable
private fun AiBottomCapsule(
    placeholderText: String,
    onSearchClick: () -> Unit,
    onAiChatClick: () -> Unit,
    onAiOrganizeClick: () -> Unit,
    onAiVoiceClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AiGlowPillSurface(
        modifier = modifier.height(50.dp),
        shape = RoundedCornerShape(26.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onSearchClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Search, contentDescription = "搜索应用", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onAiChatClick)
                    .padding(horizontal = 6.dp, vertical = 10.dp)
            ) {
                Text(
                    text = placeholderText,
                    color = Color.White.copy(alpha = 0.74f),
                    fontSize = 13.5.sp,
                    maxLines = 1
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White.copy(alpha = 0.14f))
                    .clickable(onClick = onAiOrganizeClick)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = "AI 整理", tint = AuraCyan, modifier = Modifier.size(15.dp))
                    Text("整理", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }

            Spacer(Modifier.width(6.dp))

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(AuraCyan, AuraBlue, AuraViolet)))
                    .clickable(onClick = onAiVoiceClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Mic, contentDescription = "语音助手", tint = Color.White, modifier = Modifier.size(19.dp))
            }
        }
    }
}

@Composable
private fun EditModeTopBar(
    onAddPage: () -> Unit,
    onAddWidget: () -> Unit,
    onOrganize: () -> Unit,
    onSettings: () -> Unit,
    onDone: () -> Unit
) {
    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(22.dp),
        tint = Color(0xCC0D162B)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            EditActionChip(Icons.Rounded.Widgets, "小组件", onAddWidget)
            EditActionChip(Icons.Rounded.AutoAwesome, "AI整理", onOrganize)
            EditActionChip(Icons.Rounded.Add, "加页", onAddPage)
            EditActionChip(Icons.Rounded.Settings, "设置", onSettings)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(AuraCyan)
                    .clickable(onClick = onDone)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color(0xFF061524), modifier = Modifier.size(15.dp))
                    Text("完成", color = Color(0xFF061524), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun EditActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(18.dp))
        Text(label, color = Color.White.copy(alpha = 0.85f), fontSize = 10.5.sp)
    }
}
