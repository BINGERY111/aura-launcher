package com.auralauncher.ai.ui.launcher

import android.Manifest
import android.app.DirectAction
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.widget.Toast
import java.util.function.Consumer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.auralauncher.ai.AuraApplication
import com.auralauncher.ai.model.FolderGridItem
import com.auralauncher.ai.model.WidgetGridItem
import com.auralauncher.ai.system.ExternalAiBridge
import com.auralauncher.ai.ui.ai.AiAssistantOverlay
import com.auralauncher.ai.ui.ai.AiOrganizerSheet
import com.auralauncher.ai.ui.settings.SettingsActivity
import com.auralauncher.ai.ui.theme.AuraTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LauncherActivity : FragmentActivity() {

    private val viewModel: LauncherViewModel by viewModels()

    private var pendingWidgetId: Int = -1
    private var pendingWidgetProvider: AppWidgetProviderInfo? = null
    private var pendingWidgetPage: Int = 0
    private var showPinDialog by mutableStateOf(false)
    private var resumeTick by mutableIntStateOf(0)

    private val defaultHomeRoleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        resumeTick++
    }

    private val widgetBindLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val provider = pendingWidgetProvider
        val wid = pendingWidgetId
        val page = pendingWidgetPage
        pendingWidgetProvider = null
        if (provider != null && wid != -1) {
            viewModel.onWidgetBindResult(result.resultCode == RESULT_OK, wid, provider, page)
        }
    }

    private val widgetConfigureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val provider = pendingWidgetProvider
        val wid = pendingWidgetId
        val page = pendingWidgetPage
        pendingWidgetProvider = null
        if (provider != null && wid != -1) {
            viewModel.onWidgetConfigureResult(result.resultCode == RESULT_OK, wid, provider, page)
        }
    }

    private val audioPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val lang = viewModel.aiConfig.value.speechLanguage
            viewModel.voiceController.startListening(lang) { text ->
                viewModel.aiOrchestrator.submitUserMessage(text, fromVoice = true)
            }
        } else {
            Toast.makeText(this, "未授予麦克风权限，仍可文字对话", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            AuraTheme(forceDark = true) {
                val layout by viewModel.layout.collectAsState()
                val allApps by viewModel.apps.collectAsState()
                val appsByPackage by viewModel.appsByPackage.collectAsState()
                val settings by viewModel.settings.collectAsState()
                val badgeCounts by viewModel.badgeCounts.collectAsState()
                val iconVersion by viewModel.iconVersion.collectAsState()

                val showAppDrawer by viewModel.showAppDrawer.collectAsState()
                val showSpotlight by viewModel.showSpotlight.collectAsState()
                val showAiOverlay by viewModel.showAiOverlay.collectAsState()
                val aiAutoListen by viewModel.aiAutoListen.collectAsState()
                val showOrganizerSheet by viewModel.showOrganizerSheet.collectAsState()
                val showWidgetPicker by viewModel.showWidgetPicker.collectAsState()
                val showPrivacySpace by viewModel.showPrivacySpace.collectAsState()
                val openFolderRef by viewModel.openFolder.collectAsState()
                val isEditMode by viewModel.isEditMode.collectAsState()

                LaunchedEffect(Unit) {
                    viewModel.events.collect { event ->
                        when (event) {
                            is LauncherUiEvent.ShowToast -> {
                                Toast.makeText(this@LauncherActivity, event.message, Toast.LENGTH_SHORT).show()
                            }
                            is LauncherUiEvent.LaunchWidgetBind -> {
                                pendingWidgetId = event.appWidgetId
                                pendingWidgetProvider = event.provider
                                pendingWidgetPage = event.pageIndex
                                val bindIntent = viewModel.widgetHostManager.createBindIntent(
                                    event.appWidgetId,
                                    event.provider.provider
                                )
                                widgetBindLauncher.launch(bindIntent)
                            }
                            is LauncherUiEvent.LaunchWidgetConfigure -> {
                                pendingWidgetId = event.appWidgetId
                                pendingWidgetProvider = event.provider
                                pendingWidgetPage = event.pageIndex
                                val cfgIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
                                    component = event.provider.configure
                                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, event.appWidgetId)
                                }
                                runCatching { widgetConfigureLauncher.launch(cfgIntent) }
                                    .onFailure {
                                        viewModel.onWidgetConfigureResult(true, event.appWidgetId, event.provider, event.pageIndex)
                                    }
                            }
                            LauncherUiEvent.RequestPrivacyAuth -> authenticatePrivacySpace()
                            is LauncherUiEvent.OpenSettings -> {
                                val intent = Intent(this@LauncherActivity, SettingsActivity::class.java).apply {
                                    putExtra("initial_section", event.initialSection)
                                }
                                startActivity(intent)
                            }
                            is LauncherUiEvent.RequestAudioPermissionAndListen -> {
                                audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    }
                }

                // Smooth hierarchical Back handling (launcher never accidentally finishes)
                BackHandler {
                    when {
                        openFolderRef != null -> viewModel.closeFolder()
                        showOrganizerSheet -> viewModel.openOrganizerSheet(false)
                        showAiOverlay -> viewModel.closeAiOverlay()
                        showSpotlight -> viewModel.openSpotlight(false)
                        showWidgetPicker -> viewModel.openWidgetPicker(false)
                        showPrivacySpace -> viewModel.setPrivacySpaceUnlocked(false)
                        showAppDrawer -> viewModel.openAppDrawer(false)
                        isEditMode -> viewModel.toggleEditMode(false)
                        viewModel.currentPage.value != 0 -> viewModel.setCurrentPage(0)
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    var isDefaultLauncher by remember { mutableStateOf(true) }
                    LaunchedEffect(resumeTick) {
                        isDefaultLauncher = withContext(Dispatchers.IO) {
                            viewModel.systemActions.isDefaultLauncherFast()
                        }
                    }
                    // Main Multi-page Home Screen
                    HomeScreen(
                        viewModel = viewModel,
                        isDefaultLauncher = isDefaultLauncher,
                        onRequestDefaultHome = {
                            runCatching {
                                defaultHomeRoleLauncher.launch(viewModel.systemActions.createDefaultHomeIntent())
                            }
                        }
                    )

                    // Expanded Folder Modal (cached across exit so smooth zoom-out animation plays completely)
                    val activeFolder = openFolderRef?.let { ref ->
                        layout.pages.getOrNull(ref.pageIndex)?.items
                            ?.firstOrNull { it is FolderGridItem && it.id == ref.folderId } as? FolderGridItem
                    }
                    var cachedFolder by remember { mutableStateOf<Pair<Int, FolderGridItem>?>(null) }
                    if (activeFolder != null && openFolderRef != null) {
                        cachedFolder = openFolderRef!!.pageIndex to activeFolder
                    }
                    AnimatedVisibility(
                        visible = activeFolder != null,
                        enter = fadeIn(tween(190)) + scaleIn(initialScale = 0.88f, animationSpec = tween(220)),
                        exit = fadeOut(tween(170)) + scaleOut(targetScale = 0.86f, animationSpec = tween(170))
                    ) {
                        val pair = cachedFolder
                        if (pair != null) {
                            val (folderPageIdx, folderItem) = pair
                            FolderOverlay(
                                folder = folderItem,
                                allApps = allApps.filterNot { it.packageName in layout.hiddenPackages },
                                appsByPackage = appsByPackage,
                                badgeCounts = if (settings.showNotificationBadges) badgeCounts else emptyMap(),
                                grid = settings.grid,
                                iconPackManager = viewModel.iconPackManager,
                                iconVersion = iconVersion,
                                appRepository = viewModel.appRepository,
                                onDismiss = { viewModel.closeFolder() },
                                onLaunchApp = { pkg, act -> viewModel.launchApp(pkg, act, this@LauncherActivity) },
                                onRename = { newName ->
                                    viewModel.desktopRepository.renameFolder(folderPageIdx, folderItem.id, newName)
                                },
                                onRemoveApp = { pkg ->
                                    viewModel.desktopRepository.removeAppFromFolder(folderPageIdx, folderItem.id, pkg)
                                },
                                onAddApp = { pkg ->
                                    viewModel.desktopRepository.addAppToFolder(folderPageIdx, folderItem.id, pkg)
                                },
                                onPinToDock = { app -> viewModel.pinToDock(app) },
                                onHideApp = { app -> viewModel.hideApp(app) },
                                onDragOutStart = { appInfo, rootPos ->
                                    viewModel.startFolderDragOut(folderPageIdx, folderItem.id, appInfo, rootPos, stillInsideFolder = true)
                                },
                                onDragOutExitedBounds = {
                                    viewModel.markFolderDragExited()
                                },
                                onDragOutMove = { rootPos ->
                                    viewModel.updateDragFingerPos(rootPos)
                                },
                                onDragOutEnd = { rootPos ->
                                    val targetPage = viewModel.currentPage.value
                                    val gridCfg = viewModel.settings.value.grid
                                    val minRow = if (targetPage == 0) {
                                        com.auralauncher.ai.data.DesktopRepository.protectedPageZeroRows(
                                            gridCfg,
                                            viewModel.settings.value.showClockHeader
                                        )
                                    } else 0
                                    val (col, row, _) = mapRootPosToGridCell(
                                        fingerRootPos = rootPos,
                                        gridBounds = viewModel.gridBoundsInRoot,
                                        columns = gridCfg.columns,
                                        rows = gridCfg.rows,
                                        minRow = minRow
                                    )
                                    viewModel.finishCrossPageDrag(
                                        targetPageIndex = targetPage,
                                        targetCol = col,
                                        targetRow = row
                                    )
                                },
                                onDragOutCancel = {
                                    viewModel.cancelCrossPageDrag()
                                }
                            )
                        }
                    }

                    // Unified Cross-Page & Folder-Exit Floating Drag Ghost Overlay (always on top!)
                    CrossPageDragOverlay(viewModel = viewModel)

                    // Swipe-up App Drawer
                    AnimatedVisibility(
                        visible = showAppDrawer,
                        enter = slideInVertically { it / 2 } + fadeIn(),
                        exit = slideOutVertically { it / 2 } + fadeOut()
                    ) {
                        AppDrawerSheet(
                            viewModel = viewModel,
                            onDismiss = { viewModel.openAppDrawer(false) }
                        )
                    }

                    // Universal Spotlight Search
                    AnimatedVisibility(visible = showSpotlight, enter = fadeIn(), exit = fadeOut()) {
                        SpotlightSearchSheet(
                            viewModel = viewModel,
                            onDismiss = { viewModel.openSpotlight(false) }
                        )
                    }

                    // Native AppWidget Picker
                    AnimatedVisibility(visible = showWidgetPicker, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                        WidgetPickerSheet(
                            viewModel = viewModel,
                            onDismiss = { viewModel.openWidgetPicker(false) }
                        )
                    }

                    // Privacy Space Vault
                    AnimatedVisibility(visible = showPrivacySpace, enter = fadeIn(), exit = fadeOut()) {
                        PrivacySpaceOverlay(
                            viewModel = viewModel,
                            onDismiss = { viewModel.setPrivacySpaceUnlocked(false) }
                        )
                    }

                    // AI Desktop Organizer Preview Sheet
                    AnimatedVisibility(visible = showOrganizerSheet, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                        AiOrganizerSheet(
                            viewModel = viewModel,
                            onDismiss = { viewModel.openOrganizerSheet(false) }
                        )
                    }

                    // Floating AI Voice & Command Overlay
                    AnimatedVisibility(visible = showAiOverlay, enter = fadeIn(), exit = fadeOut()) {
                        AiAssistantOverlay(
                            orchestrator = viewModel.aiOrchestrator,
                            voiceController = viewModel.voiceController,
                            settingsRepository = viewModel.settingsRepository,
                            appsByPackage = viewModel.appsByPackage,
                            autoListenOnOpen = aiAutoListen,
                            onDismiss = { viewModel.closeAiOverlay() },
                            onOpenSettings = {
                                viewModel.closeAiOverlay()
                                viewModel.openSettings()
                            }
                        )
                    }

                    // Privacy PIN Fallback Dialog
                    if (showPinDialog) {
                        PrivacyPinPromptDialog(
                            onVerify = { pin -> viewModel.settingsRepository.verifyPrivacyPin(pin) },
                            onSuccess = {
                                showPinDialog = false
                                viewModel.setPrivacySpaceUnlocked(true)
                            },
                            onDismiss = { showPinDialog = false }
                        )
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Only start AppWidgetHost listening asynchronously if widgets actually exist,
        // eliminating synchronous Binder IPC delay when returning to desktop!
        val hasWidgets = AuraApplication.instance.desktopRepository.layout.value.pages.any { p ->
            p.items.any { it is WidgetGridItem }
        }
        if (hasWidgets) {
            lifecycleScope.launch(Dispatchers.IO) {
                AuraApplication.instance.widgetHostManager.startListening()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick++
    }

    override fun onStop() {
        super.onStop()
        val hasWidgets = AuraApplication.instance.desktopRepository.layout.value.pages.any { p ->
            p.items.any { it is WidgetGridItem }
        }
        if (hasWidgets) {
            lifecycleScope.launch(Dispatchers.IO) {
                AuraApplication.instance.widgetHostManager.stopListening()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            viewModel.onHomeButtonPressed()
        }
    }

    /**
     * Standard Android Direct Actions (API 29+) so authorized system digital assistants
     * (Gemini / Qwen / Muse / etc.) can inspect apps, read layout, apply layout JSON,
     * undo changes, and toggle flashlight directly without AccessibilityService.
     */
    override fun onGetDirectActions(
        cancellationSignal: CancellationSignal,
        callback: Consumer<MutableList<DirectAction>>
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val actions = mutableListOf(
                DirectAction.Builder("apply_layout").build(),
                DirectAction.Builder("organize_desktop").build(),
                DirectAction.Builder("get_installed_apps").build(),
                DirectAction.Builder("get_current_layout").build(),
                DirectAction.Builder("undo_layout").build(),
                DirectAction.Builder("set_flashlight").build()
            )
            callback.accept(actions)
        } else {
            super.onGetDirectActions(cancellationSignal, callback)
        }
    }

    override fun onPerformDirectAction(
        actionId: String,
        arguments: Bundle,
        cancellationSignal: CancellationSignal,
        resultListener: Consumer<Bundle>
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            super.onPerformDirectAction(actionId, arguments, cancellationSignal, resultListener)
            return
        }
        val app = AuraApplication.instance
        val settings = app.settingsRepository.settings.value
        val result = Bundle()
        when (actionId) {
            "get_installed_apps" -> {
                result.putBoolean("ok", true)
                result.putString("apps", ExternalAiBridge.exportInstalledAppsCompact(app.appRepository.apps.value))
                resultListener.accept(result)
            }
            "get_current_layout" -> {
                result.putBoolean("ok", true)
                result.putString("layout_json", app.desktopRepository.exportLayoutJson())
                resultListener.accept(result)
            }
            "apply_layout" -> {
                val rawJson = arguments.getString("json").orEmpty()
                val previewRes = ExternalAiBridge.buildPreview(
                    rawJson = rawJson,
                    sourceLabel = "DirectAction 外部布局",
                    installedApps = app.appRepository.apps.value,
                    grid = settings.grid,
                    existingLayout = app.desktopRepository.layout.value,
                    showClockHeader = settings.showClockHeader,
                    organizer = app.desktopOrganizer
                )
                previewRes.fold(
                    onSuccess = { p ->
                        app.desktopOrganizer.applyPreview(p)
                        result.putBoolean("ok", true)
                        result.putString("summary", "已应用布局：${p.totalPages} 页 · ${p.folderCount} 个文件夹（已自动备份）")
                    },
                    onFailure = { e ->
                        result.putBoolean("ok", false)
                        result.putString("error", e.message ?: "解析失败")
                    }
                )
                resultListener.accept(result)
            }
            "organize_desktop" -> {
                val prompt = arguments.getString("prompt").orEmpty().ifBlank { "智能分类整理，保留首页组件" }
                lifecycleScope.launch {
                    val res = app.desktopOrganizer.generatePlan(prompt)
                    res.fold(
                        onSuccess = { p ->
                            app.desktopOrganizer.applyPreview(p)
                            result.putBoolean("ok", true)
                            result.putString("summary", p.plan.summary)
                        },
                        onFailure = { e ->
                            result.putBoolean("ok", false)
                            result.putString("error", e.message ?: "整理失败")
                        }
                    )
                    resultListener.accept(result)
                }
            }
            "undo_layout" -> {
                val latest = app.desktopRepository.snapshots.value.firstOrNull()
                val ok = latest != null && app.desktopRepository.restoreSnapshot(latest.id)
                result.putBoolean("ok", ok)
                result.putString("summary", if (ok) "已恢复：${latest?.label}" else "无可用快照")
                resultListener.accept(result)
            }
            "set_flashlight" -> {
                val enabled = if (arguments.containsKey("enabled")) arguments.getBoolean("enabled") else null
                val (ok, msg) = app.systemActions.toggleFlashlight(enabled)
                result.putBoolean("ok", ok)
                result.putString("summary", msg)
                resultListener.accept(result)
            }
            else -> {
                result.putBoolean("ok", false)
                result.putString("error", "Unknown DirectAction: $actionId")
                resultListener.accept(result)
            }
        }
    }

    private fun authenticatePrivacySpace() {
        val cfg = viewModel.settings.value
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val canBiometric = cfg.useBiometricForPrivacy &&
            BiometricManager.from(this).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS

        if (canBiometric) {
            val prompt = BiometricPrompt(
                this,
                ContextCompat.getMainExecutor(this),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        viewModel.setPrivacySpaceUnlocked(true)
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        if (cfg.privacyPinHash != null) {
                            showPinDialog = true
                        }
                    }
                }
            )
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle("解锁灵枢隐私空间")
                .setSubtitle("验证身份以查看隐藏应用")
                .setAllowedAuthenticators(authenticators)
                .build()
            prompt.authenticate(info)
        } else if (cfg.privacyPinHash != null) {
            showPinDialog = true
        } else {
            viewModel.setPrivacySpaceUnlocked(true)
        }
    }
}
