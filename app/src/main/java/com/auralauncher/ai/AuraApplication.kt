package com.auralauncher.ai

import android.app.Application
import com.auralauncher.ai.ai.AiAgentOrchestrator
import com.auralauncher.ai.ai.AiDesktopOrganizer
import com.auralauncher.ai.ai.DeepSeekClient
import com.auralauncher.ai.data.AppRepository
import com.auralauncher.ai.data.DesktopRepository
import com.auralauncher.ai.data.IconPackManager
import com.auralauncher.ai.data.SettingsRepository
import com.auralauncher.ai.system.GitHubUpdater
import com.auralauncher.ai.system.SystemActionExecutor
import com.auralauncher.ai.system.VoiceController
import com.auralauncher.ai.system.WidgetHostManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class AuraApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var desktopRepository: DesktopRepository
        private set
    lateinit var iconPackManager: IconPackManager
        private set
    lateinit var appRepository: AppRepository
        private set
    lateinit var widgetHostManager: WidgetHostManager
        private set
    lateinit var voiceController: VoiceController
        private set
    lateinit var systemActions: SystemActionExecutor
        private set
    lateinit var gitHubUpdater: GitHubUpdater
        private set
    lateinit var deepSeekClient: DeepSeekClient
        private set
    lateinit var desktopOrganizer: AiDesktopOrganizer
        private set
    lateinit var aiOrchestrator: AiAgentOrchestrator
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this

        settingsRepository = SettingsRepository(this)
        desktopRepository = DesktopRepository(this)
        iconPackManager = IconPackManager(this)
        appRepository = AppRepository(
            context = this,
            iconPackManager = iconPackManager,
            desktopRepository = desktopRepository,
            settingsRepository = settingsRepository
        )
        widgetHostManager = WidgetHostManager(this)
        voiceController = VoiceController(this)
        systemActions = SystemActionExecutor(
            context = this,
            appRepository = appRepository,
            desktopRepository = desktopRepository,
            settingsRepository = settingsRepository
        )
        gitHubUpdater = GitHubUpdater(this)
        deepSeekClient = DeepSeekClient()
        desktopOrganizer = AiDesktopOrganizer(
            deepSeekClient = deepSeekClient,
            appRepository = appRepository,
            desktopRepository = desktopRepository,
            settingsRepository = settingsRepository
        )
        aiOrchestrator = AiAgentOrchestrator(
            deepSeekClient = deepSeekClient,
            appRepository = appRepository,
            desktopRepository = desktopRepository,
            settingsRepository = settingsRepository,
            systemActions = systemActions,
            desktopOrganizer = desktopOrganizer,
            voiceController = voiceController
        )

        // Sync icon pack changes automatically
        appScope.launch {
            settingsRepository.settings
                .map { it.iconPackPackage }
                .distinctUntilChanged()
                .collect { packPkg ->
                    iconPackManager.applyIconPack(packPkg)
                    iconPackManager.preloadApps(appRepository.apps.value)
                }
        }
    }

    override fun onTerminate() {
        super.onTerminate()
        voiceController.shutdown()
    }

    companion object {
        @Volatile
        lateinit var instance: AuraApplication
            private set
    }
}
