package com.auralauncher.ai.system

import android.app.assist.AssistContent
import android.app.assist.AssistStructure
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.view.View
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.auralauncher.ai.AuraApplication
import com.auralauncher.ai.ui.ai.AiAssistantOverlay
import com.auralauncher.ai.ui.settings.SettingsActivity
import com.auralauncher.ai.ui.theme.AuraTheme

class AuraVoiceInteractionSession(context: Context) : VoiceInteractionSession(context) {

    private class SessionTreeOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
        val lifecycleRegistry = LifecycleRegistry(this)
        val savedStateController = SavedStateRegistryController.create(this)
        override val viewModelStore: ViewModelStore = ViewModelStore()
        override val lifecycle: Lifecycle get() = lifecycleRegistry
        override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

        fun onCreate() {
            savedStateController.performRestore(null)
            lifecycleRegistry.currentState = Lifecycle.State.CREATED
        }

        fun onResume() {
            lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        }

        fun onStop() {
            lifecycleRegistry.currentState = Lifecycle.State.CREATED
        }

        fun onDestroy() {
            lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
            viewModelStore.clear()
        }
    }

    private val treeOwner = SessionTreeOwner()

    override fun onCreate() {
        super.onCreate()
        treeOwner.onCreate()
    }

    override fun onCreateContentView(): View {
        val app = AuraApplication.instance
        val composeView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(treeOwner)
            setViewTreeSavedStateRegistryOwner(treeOwner)
            setViewTreeViewModelStoreOwner(treeOwner)
            setContent {
                AuraTheme {
                    AiAssistantOverlay(
                        orchestrator = app.aiOrchestrator,
                        voiceController = app.voiceController,
                        settingsRepository = app.settingsRepository,
                        appsByPackage = app.appRepository.appsByPackage,
                        autoListenOnOpen = true,
                        onDismiss = { hide() },
                        onOpenSettings = {
                            hide()
                            val intent = Intent(context, SettingsActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }
                    )
                }
            }
        }
        window?.window?.decorView?.let { decor ->
            decor.setViewTreeLifecycleOwner(treeOwner)
            decor.setViewTreeSavedStateRegistryOwner(treeOwner)
            decor.setViewTreeViewModelStoreOwner(treeOwner)
        }
        return composeView
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        treeOwner.onResume()
    }

    override fun onHide() {
        super.onHide()
        AuraApplication.instance.voiceController.cancelListening()
        treeOwner.onStop()
    }

    override fun onDestroy() {
        AuraApplication.instance.voiceController.cancelListening()
        treeOwner.onDestroy()
        super.onDestroy()
    }

    override fun onHandleAssist(state: AssistState) {
        super.onHandleAssist(state)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            extractAssistText(state.assistStructure)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onHandleAssist(data: Bundle?, structure: AssistStructure?, content: AssistContent?) {
        @Suppress("DEPRECATION")
        super.onHandleAssist(data, structure, content)
        extractAssistText(structure)
    }

    private fun extractAssistText(structure: AssistStructure?) {
        if (structure == null) return
        val lines = LinkedHashSet<String>()
        var chars = 0
        val maxChars = 3200
        val pkg = structure.activityComponent?.packageName.orEmpty()

        fun walk(node: AssistStructure.ViewNode?) {
            if (node == null || chars >= maxChars) return
            val t = node.text?.toString()?.trim().orEmpty()
            val d = node.contentDescription?.toString()?.trim().orEmpty()
            val candidate = t.ifEmpty { d }
            if (candidate.isNotEmpty() && lines.add(candidate)) {
                chars += candidate.length + 1
            }
            for (i in 0 until node.childCount) {
                walk(node.getChildAt(i))
            }
        }

        for (i in 0 until structure.windowNodeCount) {
            walk(structure.getWindowNodeAt(i).rootViewNode)
        }
        if (lines.isNotEmpty()) {
            AuraApplication.instance.systemActions.latestAssistStructureText =
                "当前应用($pkg):\n" + lines.joinToString("\n").take(maxChars)
        }
    }
}
