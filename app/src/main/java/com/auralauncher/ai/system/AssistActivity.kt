package com.auralauncher.ai.system

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.auralauncher.ai.AuraApplication
import com.auralauncher.ai.ui.ai.AiAssistantOverlay
import com.auralauncher.ai.ui.settings.SettingsActivity
import com.auralauncher.ai.ui.theme.AuraTheme

class AssistActivity : FragmentActivity() {

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val app = AuraApplication.instance
            val lang = app.settingsRepository.aiConfig.value.speechLanguage
            app.voiceController.startListening(lang) { text ->
                app.aiOrchestrator.submitUserMessage(text, fromVoice = true)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = AuraApplication.instance
        val autoListen = intent?.getBooleanExtra("auto_listen", true) ?: true
        if (autoListen && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }

        setContent {
            AuraTheme {
                AiAssistantOverlay(
                    orchestrator = app.aiOrchestrator,
                    voiceController = app.voiceController,
                    settingsRepository = app.settingsRepository,
                    appsByPackage = app.appRepository.appsByPackage,
                    autoListenOnOpen = autoListen,
                    onDismiss = { finish() },
                    onOpenSettings = {
                        startActivity(Intent(this, SettingsActivity::class.java))
                        finish()
                    }
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        AuraApplication.instance.voiceController.cancelListening()
    }
}
