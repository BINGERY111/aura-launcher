package com.auralauncher.ai.ui.launcher

import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.auralauncher.ai.AuraApplication
import com.auralauncher.ai.data.DesktopRepository
import com.auralauncher.ai.model.AiConfig
import com.auralauncher.ai.model.AiProviderMode
import com.auralauncher.ai.model.AppGridItem
import com.auralauncher.ai.model.AppInfo
import com.auralauncher.ai.model.AssistantMode
import com.auralauncher.ai.model.DesktopItem
import com.auralauncher.ai.model.FolderGridItem
import com.auralauncher.ai.model.OrganizePreviewState
import com.auralauncher.ai.model.SwipeAction
import com.auralauncher.ai.model.ThinkingDepth
import com.auralauncher.ai.model.WidgetGridItem
import com.auralauncher.ai.system.AuraNotificationListener
import com.auralauncher.ai.system.ReleaseInfo
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class OpenFolderRef(
    val pageIndex: Int,
    val folderId: String
)

enum class EdgeFlipDirection { NONE, LEFT, RIGHT }

sealed interface CrossPageDragOrigin {
    data class DesktopItemOrigin(val sourcePageIndex: Int, val item: DesktopItem) : CrossPageDragOrigin
    data class FolderAppOrigin(
        val folderPageIndex: Int,
        val folderId: String,
        val appInfo: AppInfo
    ) : CrossPageDragOrigin
}

data class CrossPageDragSession(
    val origin: CrossPageDragOrigin,
    val fingerRootPos: Offset,
    val createdTrailingPage: Boolean = false,
    val stillInsideFolder: Boolean = false
)

sealed interface LauncherUiEvent {
    data class ShowToast(val message: String) : LauncherUiEvent
    data class LaunchWidgetBind(val appWidgetId: Int, val provider: AppWidgetProviderInfo, val pageIndex: Int) : LauncherUiEvent
    data class LaunchWidgetConfigure(val appWidgetId: Int, val provider: AppWidgetProviderInfo, val pageIndex: Int) : LauncherUiEvent
    data object RequestPrivacyAuth : LauncherUiEvent
    data class OpenSettings(val initialSection: Int = -1) : LauncherUiEvent
    data class RequestAudioPermissionAndListen(val openOverlay: Boolean) : LauncherUiEvent
}

class LauncherViewModel : ViewModel() {

    val app: AuraApplication = AuraApplication.instance
    val appRepository = app.appRepository
    val desktopRepository = app.desktopRepository
    val settingsRepository = app.settingsRepository
    val iconPackManager = app.iconPackManager
    val widgetHostManager = app.widgetHostManager
    val systemActions = app.systemActions
    val gitHubUpdater = app.gitHubUpdater
    val deepSeekClient = app.deepSeekClient
    val aiOrchestrator = app.aiOrchestrator
    val desktopOrganizer = app.desktopOrganizer
    val voiceController = app.voiceController

    val apps = appRepository.apps
    val appsByPackage = appRepository.appsByPackage
    val layout = desktopRepository.layout
    val snapshots = desktopRepository.snapshots
    val settings = settingsRepository.settings
    val aiConfig = settingsRepository.aiConfig
    val memos = settingsRepository.memos
    val iconVersion = iconPackManager.iconVersion
    val badgeCounts = AuraNotificationListener.badgeCounts
    val activeNotifications = AuraNotificationListener.notifications
    val updateState = gitHubUpdater.state
    val organizePreview: StateFlow<OrganizePreviewState?> = aiOrchestrator.organizePreview

    private val _currentPage = MutableStateFlow(0)
    val currentPage: StateFlow<Int> = _currentPage.asStateFlow()

    private val _isEditMode = MutableStateFlow(false)
    val isEditMode: StateFlow<Boolean> = _isEditMode.asStateFlow()

    private val _showAppDrawer = MutableStateFlow(false)
    val showAppDrawer: StateFlow<Boolean> = _showAppDrawer.asStateFlow()

    private val _showSpotlight = MutableStateFlow(false)
    val showSpotlight: StateFlow<Boolean> = _showSpotlight.asStateFlow()

    private val _showAiOverlay = MutableStateFlow(false)
    val showAiOverlay: StateFlow<Boolean> = _showAiOverlay.asStateFlow()

    private val _aiAutoListen = MutableStateFlow(false)
    val aiAutoListen: StateFlow<Boolean> = _aiAutoListen.asStateFlow()

    private val _showOrganizerSheet = MutableStateFlow(false)
    val showOrganizerSheet: StateFlow<Boolean> = _showOrganizerSheet.asStateFlow()

    private val _isOrganizing = MutableStateFlow(false)
    val isOrganizing: StateFlow<Boolean> = _isOrganizing.asStateFlow()

    private val _organizerError = MutableStateFlow<String?>(null)
    val organizerError: StateFlow<String?> = _organizerError.asStateFlow()

    private val _showWidgetPicker = MutableStateFlow(false)
    val showWidgetPicker: StateFlow<Boolean> = _showWidgetPicker.asStateFlow()

    private val _showPrivacySpace = MutableStateFlow(false)
    val showPrivacySpace: StateFlow<Boolean> = _showPrivacySpace.asStateFlow()

    private val _openFolder = MutableStateFlow<OpenFolderRef?>(null)
    val openFolder: StateFlow<OpenFolderRef?> = _openFolder.asStateFlow()

    private val _localOrganizePreview = MutableStateFlow<OrganizePreviewState?>(null)
    val localOrganizePreview: StateFlow<OrganizePreviewState?> = _localOrganizePreview.asStateFlow()

    private val _dismissedUpdateTag = MutableStateFlow<String?>(null)
    val dismissedUpdateTag: StateFlow<String?> = _dismissedUpdateTag.asStateFlow()

    // Unified cross-page & folder-exit drag session (single source of truth across FolderOverlay + HorizontalPager!)
    private val _activeDrag = MutableStateFlow<CrossPageDragSession?>(null)
    val activeDrag: StateFlow<CrossPageDragSession?> = _activeDrag.asStateFlow()

    @Volatile
    var gridBoundsInRoot: Rect = Rect.Zero

    private val _events = MutableSharedFlow<LauncherUiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<LauncherUiEvent> = _events.asSharedFlow()

    init {
        // Hardcoded silent OTA check on startup — automatically pops up dialog if a new release exists!
        viewModelScope.launch {
            gitHubUpdater.checkForUpdates(silent = true)
        }
    }

    fun dismissUpdateDialog(tag: String) {
        _dismissedUpdateTag.value = tag
    }

    fun downloadAndInstallUpdate(release: ReleaseInfo) {
        viewModelScope.launch {
            gitHubUpdater.downloadAndInstall(release)
        }
    }

    fun setCurrentPage(page: Int) {
        _currentPage.value = page.coerceAtLeast(0)
    }

    fun toggleEditMode(enabled: Boolean = !_isEditMode.value) {
        _isEditMode.value = enabled
        if (!enabled) {
            desktopRepository.removeEmptyTrailingPages()
        }
    }

    fun openAppDrawer(open: Boolean = true) {
        _showAppDrawer.value = open
        if (open) _isEditMode.value = false
    }

    fun openSpotlight(open: Boolean = true) {
        _showSpotlight.value = open
    }

    fun openAiOverlay(autoListen: Boolean = false, hostActivity: Context? = null) {
        val cfg = aiConfig.value
        when (cfg.assistantMode) {
            AssistantMode.SYSTEM_ASSISTANT -> {
                val (ok, msg) = systemActions.launchSystemDefaultAssistant(hostActivity)
                if (!ok) _events.tryEmit(LauncherUiEvent.ShowToast(msg))
                return
            }
            AssistantMode.EXTERNAL_APP -> {
                val (ok, msg) = systemActions.launchExternalAssistantApp(cfg.externalAssistantPackage, hostActivity)
                if (!ok) _events.tryEmit(LauncherUiEvent.ShowToast(msg))
                return
            }
            AssistantMode.AURA_BUILTIN -> {
                _aiAutoListen.value = autoListen
                _showAiOverlay.value = true
                if (autoListen && !voiceController.hasRecordPermission()) {
                    _events.tryEmit(LauncherUiEvent.RequestAudioPermissionAndListen(openOverlay = true))
                }
            }
        }
    }

    fun closeAiOverlay() {
        voiceController.cancelListening()
        _showAiOverlay.value = false
    }

    fun openOrganizerSheet(open: Boolean = true) {
        _organizerError.value = null
        _showOrganizerSheet.value = open
    }

    fun openWidgetPicker(open: Boolean = true) {
        _showWidgetPicker.value = open
    }

    fun requestOpenPrivacySpace() {
        val cfg = settings.value
        if (cfg.privacyPinHash != null || cfg.useBiometricForPrivacy) {
            _events.tryEmit(LauncherUiEvent.RequestPrivacyAuth)
        } else {
            _showPrivacySpace.value = true
        }
    }

    fun setPrivacySpaceUnlocked(unlocked: Boolean) {
        _showPrivacySpace.value = unlocked
    }

    fun openFolder(pageIndex: Int, folder: FolderGridItem) {
        _openFolder.value = OpenFolderRef(pageIndex, folder.id)
    }

    fun closeFolder() {
        _openFolder.value = null
    }

    fun onHomeButtonPressed() {
        _activeDrag.value = null
        desktopRepository.removeEmptyTrailingPages()
        _openFolder.value = null
        _showAppDrawer.value = false
        _showSpotlight.value = false
        _showWidgetPicker.value = false
        _showPrivacySpace.value = false
        _showOrganizerSheet.value = false
        _isEditMode.value = false
        _currentPage.value = 0
    }

    fun openSettings(initialSection: Int = -1) {
        _events.tryEmit(LauncherUiEvent.OpenSettings(initialSection))
    }

    fun launchApp(packageName: String, activityName: String = "", hostActivity: Context? = null) {
        _openFolder.value = null
        _showAppDrawer.value = false
        _showSpotlight.value = false
        val ok = appRepository.launchApp(packageName, activityName, hostActivity)
        if (!ok) {
            _events.tryEmit(LauncherUiEvent.ShowToast("无法启动该应用"))
        }
    }

    fun executeGesture(action: SwipeAction, hostActivity: Context? = null) {
        when (action) {
            SwipeAction.NONE -> Unit
            SwipeAction.APP_DRAWER -> openAppDrawer(true)
            SwipeAction.SEARCH -> openSpotlight(true)
            SwipeAction.AI_VOICE -> openAiOverlay(autoListen = true, hostActivity = hostActivity)
            SwipeAction.FLASHLIGHT -> {
                val (_, msg) = systemActions.toggleFlashlight()
                _events.tryEmit(LauncherUiEvent.ShowToast(msg))
            }
            SwipeAction.SETTINGS -> openSettings()
        }
    }

    fun saveQuickDeepSeekKey(apiKey: String, baseUrl: String, model: String, thinkingDepth: ThinkingDepth) {
        settingsRepository.updateAiConfig {
            it.copy(
                providerMode = AiProviderMode.CUSTOM_API,
                apiKey = apiKey.trim(),
                baseUrl = baseUrl.trim().ifBlank { "https://api.deepseek.com" },
                model = model.trim().ifBlank { "deepseek-chat" },
                thinkingDepth = thinkingDepth
            )
        }
        _events.tryEmit(LauncherUiEvent.ShowToast("自定义 API 配置已加密保存（${model.ifBlank { "deepseek-chat" }} · ${thinkingDepth.displayName}）"))
    }

    fun addAppToCurrentPage(appInfo: AppInfo) {
        desktopRepository.addAppToPage(
            app = appInfo,
            pageIndex = _currentPage.value,
            grid = settings.value.grid,
            showClockHeader = settings.value.showClockHeader
        )
        _events.tryEmit(LauncherUiEvent.ShowToast("已将 ${appInfo.label} 添加到桌面"))
    }

    fun moveOrMergeItem(pageIndex: Int, itemId: String, targetCol: Int, targetRow: Int, suggestedFolderName: String) {
        val minRow = if (pageIndex == 0) {
            DesktopRepository.protectedPageZeroRows(settings.value.grid, settings.value.showClockHeader)
        } else 0
        val feedback = desktopRepository.moveOrMergeItem(
            pageIndex = pageIndex,
            itemId = itemId,
            targetCol = targetCol,
            targetRow = targetRow,
            grid = settings.value.grid,
            minRow = minRow,
            suggestedFolderName = suggestedFolderName
        )
        if (!feedback.isNullOrBlank()) {
            _events.tryEmit(LauncherUiEvent.ShowToast(feedback))
        }
    }

    fun moveItemToAdjacentPage(fromPageIndex: Int, itemId: String, deltaPage: Int) {
        val movedTo = desktopRepository.moveItemToAdjacentPage(
            fromPageIndex = fromPageIndex,
            itemId = itemId,
            deltaPage = deltaPage,
            grid = settings.value.grid,
            showClockHeader = settings.value.showClockHeader
        )
        if (movedTo != null) {
            _currentPage.value = movedTo
            _events.tryEmit(LauncherUiEvent.ShowToast("已移至第 ${movedTo + 1} 页"))
        } else {
            _events.tryEmit(LauncherUiEvent.ShowToast("目标页面已满，无法移入"))
        }
    }

    fun dissolveFolder(pageIndex: Int, folderId: String) {
        desktopRepository.dissolveFolder(
            pageIndex = pageIndex,
            folderId = folderId,
            grid = settings.value.grid,
            showClockHeader = settings.value.showClockHeader
        )
        _events.tryEmit(LauncherUiEvent.ShowToast("已解散文件夹"))
    }

    fun startDesktopDrag(sourcePageIndex: Int, item: DesktopItem, fingerRootPos: Offset) {
        if (item is WidgetGridItem) return
        _activeDrag.value = CrossPageDragSession(
            origin = CrossPageDragOrigin.DesktopItemOrigin(sourcePageIndex, item),
            fingerRootPos = fingerRootPos,
            createdTrailingPage = false
        )
    }

    fun startFolderDragOut(
        folderPageIndex: Int,
        folderId: String,
        appInfo: AppInfo,
        fingerRootPos: Offset,
        stillInsideFolder: Boolean = true
    ) {
        _activeDrag.value = CrossPageDragSession(
            origin = CrossPageDragOrigin.FolderAppOrigin(folderPageIndex, folderId, appInfo),
            fingerRootPos = fingerRootPos,
            createdTrailingPage = false,
            stillInsideFolder = stillInsideFolder
        )
    }

    fun markFolderDragExited() {
        val cur = _activeDrag.value ?: return
        if (cur.stillInsideFolder) {
            _activeDrag.value = cur.copy(stillInsideFolder = false)
        }
    }

    fun updateDragFingerPos(fingerRootPos: Offset) {
        val cur = _activeDrag.value ?: return
        _activeDrag.value = cur.copy(fingerRootPos = fingerRootPos)
    }

    /**
     * Handles edge auto-flip while dragging:
     * - LEFT on page > 0 -> flips to page - 1
     * - RIGHT on page < last -> flips to page + 1
     * - RIGHT on last page -> creates AT MOST 1 new trailing page per drag session!
     */
    fun triggerEdgeFlip(direction: EdgeFlipDirection): Int? {
        val session = _activeDrag.value ?: return null
        if (session.stillInsideFolder) return null
        val curPage = _currentPage.value
        val pageCount = layout.value.pages.size.coerceAtLeast(1)
        return when (direction) {
            EdgeFlipDirection.LEFT -> {
                if (curPage > 0) {
                    val target = curPage - 1
                    _currentPage.value = target
                    target
                } else null
            }
            EdgeFlipDirection.RIGHT -> {
                if (curPage + 1 < pageCount) {
                    val target = curPage + 1
                    _currentPage.value = target
                    target
                } else if (!session.createdTrailingPage) {
                    val newIdx = desktopRepository.addEmptyPage()
                    _activeDrag.value = session.copy(createdTrailingPage = true)
                    _currentPage.value = newIdx
                    newIdx
                } else {
                    null
                }
            }
            EdgeFlipDirection.NONE -> null
        }
    }

    fun cancelCrossPageDrag() {
        val hadSession = _activeDrag.value != null
        _activeDrag.value = null
        if (hadSession) {
            desktopRepository.removeEmptyTrailingPages()
        }
    }

    fun finishCrossPageDrag(
        targetPageIndex: Int,
        targetCol: Int,
        targetRow: Int,
        topAction: String = "NONE",
        suggestedFolderName: String = "新分类"
    ) {
        val session = _activeDrag.value ?: return
        _activeDrag.value = null

        val grid = settings.value.grid
        val showClock = settings.value.showClockHeader
        val minRow = if (targetPageIndex == 0) DesktopRepository.protectedPageZeroRows(grid, showClock) else 0

        when (val origin = session.origin) {
            is CrossPageDragOrigin.DesktopItemOrigin -> {
                when (topAction) {
                    "PREV_PAGE" -> moveItemToAdjacentPage(origin.sourcePageIndex, origin.item.id, -1)
                    "NEXT_PAGE" -> moveItemToAdjacentPage(origin.sourcePageIndex, origin.item.id, +1)
                    "REMOVE" -> desktopRepository.removeItemFromPage(origin.sourcePageIndex, origin.item.id)
                    else -> {
                        desktopRepository.moveItemToPageAndCell(
                            fromPageIndex = origin.sourcePageIndex,
                            itemId = origin.item.id,
                            toPageIndex = targetPageIndex,
                            targetCol = targetCol,
                            targetRow = targetRow,
                            grid = grid,
                            minRow = minRow,
                            suggestedFolderName = suggestedFolderName
                        )
                    }
                }
            }
            is CrossPageDragOrigin.FolderAppOrigin -> {
                _openFolder.value = null
                desktopRepository.extractAppFromFolderToPage(
                    folderPageIndex = origin.folderPageIndex,
                    folderId = origin.folderId,
                    app = origin.appInfo,
                    targetPageIndex = targetPageIndex,
                    targetCol = targetCol,
                    targetRow = targetRow,
                    grid = grid,
                    minRow = minRow,
                    suggestedFolderName = suggestedFolderName
                )
            }
        }
        desktopRepository.removeEmptyTrailingPages()
    }

    fun pinToDock(appInfo: AppInfo) {
        desktopRepository.pinToDock(appInfo.packageName, appInfo.activityName, settings.value.grid.dockSize)
        _events.tryEmit(LauncherUiEvent.ShowToast("已固定 ${appInfo.label} 到 Dock"))
    }

    fun hideApp(appInfo: AppInfo) {
        desktopRepository.setPackageHidden(appInfo.packageName, true)
        _events.tryEmit(LauncherUiEvent.ShowToast("已将 ${appInfo.label} 隐藏至隐私空间"))
    }

    fun unhideApp(packageName: String) {
        desktopRepository.setPackageHidden(packageName, false)
        _events.tryEmit(LauncherUiEvent.ShowToast("已从隐私空间恢复"))
    }

    fun requestAddWidget(provider: AppWidgetProviderInfo) {
        _showWidgetPicker.value = false
        val widgetId = widgetHostManager.allocateWidgetId()
        val pageIdx = _currentPage.value
        val bound = widgetHostManager.bindWidgetIfAllowed(widgetId, provider.provider)
        if (bound) {
            completeWidgetAddition(widgetId, provider, pageIdx)
        } else {
            _events.tryEmit(LauncherUiEvent.LaunchWidgetBind(widgetId, provider, pageIdx))
        }
    }

    fun onWidgetBindResult(granted: Boolean, widgetId: Int, provider: AppWidgetProviderInfo, pageIndex: Int) {
        if (!granted) {
            widgetHostManager.deleteWidgetId(widgetId)
            _events.tryEmit(LauncherUiEvent.ShowToast("未授予小组件绑定权限"))
            return
        }
        if (provider.configure != null) {
            _events.tryEmit(LauncherUiEvent.LaunchWidgetConfigure(widgetId, provider, pageIndex))
        } else {
            completeWidgetAddition(widgetId, provider, pageIndex)
        }
    }

    fun onWidgetConfigureResult(ok: Boolean, widgetId: Int, provider: AppWidgetProviderInfo, pageIndex: Int) {
        if (!ok) {
            widgetHostManager.deleteWidgetId(widgetId)
            return
        }
        completeWidgetAddition(widgetId, provider, pageIndex)
    }

    private fun completeWidgetAddition(widgetId: Int, provider: AppWidgetProviderInfo, pageIndex: Int) {
        val grid = settings.value.grid
        val (spanX, spanY) = widgetHostManager.estimateGridSpan(provider, grid)
        val label = runCatching { provider.loadLabel(app.packageManager) }.getOrDefault("小组件")
        desktopRepository.addWidgetToPage(
            appWidgetId = widgetId,
            providerComponent = provider.provider.flattenToString(),
            label = label,
            spanX = spanX,
            spanY = spanY,
            pageIndex = pageIndex,
            grid = grid
        )
        _events.tryEmit(LauncherUiEvent.ShowToast("已添加小组件：$label"))
    }

    fun removeWidget(pageIndex: Int, itemId: String, appWidgetId: Int) {
        desktopRepository.removeItemFromPage(pageIndex, itemId)
        widgetHostManager.deleteWidgetId(appWidgetId)
    }

    fun runAiOrganize(instruction: String) {
        if (_isOrganizing.value) return
        viewModelScope.launch {
            _isOrganizing.value = true
            _organizerError.value = null
            val res = desktopOrganizer.generatePlan(instruction)
            res.fold(
                onSuccess = { preview -> _localOrganizePreview.value = preview },
                onFailure = { err -> _organizerError.value = err.message ?: "生成桌面方案失败" }
            )
            _isOrganizing.value = false
        }
    }

    fun clearLocalOrganizePreview() {
        _localOrganizePreview.value = null
        aiOrchestrator.dismissOrganizePreview()
    }

    fun applyOrganizePlan(preview: OrganizePreviewState) {
        desktopOrganizer.applyPreview(preview)
        _localOrganizePreview.value = null
        aiOrchestrator.dismissOrganizePreview()
        _showOrganizerSheet.value = false
        _currentPage.value = 0
        _events.tryEmit(LauncherUiEvent.ShowToast("桌面整理已应用（已自动保存回滚快照）"))
    }

    fun restoreSnapshot(snapshotId: String) {
        val ok = desktopRepository.restoreSnapshot(snapshotId)
        if (ok) {
            _events.tryEmit(LauncherUiEvent.ShowToast("已恢复历史桌面布局"))
        }
    }

    fun askAiSummarizeNotifications() {
        openAiOverlay(autoListen = false)
        aiOrchestrator.submitUserMessage("帮我总结一下现在的重要未读通知，按紧急程度排一下", fromVoice = false)
    }

    fun toggleFlashlightQuick() {
        val (_, msg) = systemActions.toggleFlashlight()
        _events.tryEmit(LauncherUiEvent.ShowToast(msg))
    }
}
