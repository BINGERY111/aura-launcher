package com.auralauncher.ai.system

import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession

class AuraVoiceInteractionService : VoiceInteractionService() {

    override fun onReady() {
        super.onReady()
    }

    fun triggerAssistantOverlay(args: Bundle = Bundle()) {
        runCatching {
            showSession(
                args,
                VoiceInteractionSession.SHOW_WITH_ASSIST or VoiceInteractionSession.SHOW_WITH_SCREENSHOT
            )
        }
    }
}
