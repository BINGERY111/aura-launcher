package com.auralauncher.ai.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Serializable
enum class ThinkingDepth(
    val displayName: String,
    val shortBadge: String,
    val description: String
) {
    AUTO(
        displayName = "跟随模型默认",
        shortBadge = "默认",
        description = "由所选模型自动决定（如 deepseek-chat 极速直答，deepseek-reasoner / v4-pro 自动思考）"
    ),
    OFF(
        displayName = "关闭思考",
        shortBadge = "极速",
        description = "关闭思维链（thinking=disabled / reasoning_effort=none），极速响应、工具调用最快最省 Token"
    ),
    LOW(
        displayName = "轻度思考",
        shortBadge = "轻思",
        description = "开启轻度推理（thinking=enabled, reasoning_effort=low），兼顾速度与基础逻辑判断"
    ),
    HIGH(
        displayName = "深度思考",
        shortBadge = "深思",
        description = "开启强推理思维链（thinking=enabled, reasoning_effort=high），适合桌面整理规划、总结与复杂指令"
    ),
    MAX(
        displayName = "极致满血思考",
        shortBadge = "满血",
        description = "最大深度思维链（thinking=enabled, reasoning_effort=max），充分展开推理过程解决难题"
    )
}

@Immutable
data class RemoteModelInfo(
    val id: String,
    val ownedBy: String = "",
    val tag: String = "",
    val isThinkingCapable: Boolean = false
)

@Serializable
enum class AiProviderMode(val displayName: String, val subtitle: String) {
    BUILTIN_FREE(
        displayName = "内置免费模型（免 API Key）",
        subtitle = "来自 dsh-our-free-model 的 Kilo 公共免费池，开箱即用，默认最高思考，可自由切换模型"
    ),
    CUSTOM_API(
        displayName = "自定义 API Key（DeepSeek / OpenAI 兼容）",
        subtitle = "使用你自己的 DeepSeek 官方、硅基流动、千问或 Gemini API Key"
    )
}

@Serializable
enum class AssistantMode(val displayName: String, val subtitle: String) {
    AURA_BUILTIN(
        displayName = "灵枢内置 AI（免费模型 / 自定义 API）",
        subtitle = "支持直接整理桌面、读未读通知、25 项系统指令与思考深度调节"
    ),
    SYSTEM_ASSISTANT(
        displayName = "系统默认数字助理",
        subtitle = "联动你手机系统设定的 Gemini / 千问 / Muse / 豆包 / 厂商语音助手"
    ),
    EXTERNAL_APP(
        displayName = "指定第三方 AI 助手 App",
        subtitle = "点桌面语音球与 AI 胶囊时直接拉起你选中的第三方 AI 助手"
    )
}

@Immutable
data class ExternalAssistantApp(
    val packageName: String,
    val label: String,
    val isVoiceService: Boolean
)

@Immutable
@Serializable
data class AiConfig(
    val assistantMode: AssistantMode = AssistantMode.AURA_BUILTIN,
    val providerMode: AiProviderMode = AiProviderMode.BUILTIN_FREE,
    val freeModel: String = DEFAULT_FREE_MODEL,
    val externalAssistantPackage: String = "",
    val externalAssistantLabel: String = "",
    val apiKey: String = "",
    val baseUrl: String = "https://api.deepseek.com",
    val model: String = "deepseek-chat",
    val thinkingDepth: ThinkingDepth = ThinkingDepth.MAX,
    val systemPromptExtra: String = "",
    val enableTts: Boolean = true,
    val continuousConversation: Boolean = false,
    val speechLanguage: String = "zh-CN",
    val temperature: Float = 0.4f
) {
    val isUsingFreePool: Boolean get() = providerMode == AiProviderMode.BUILTIN_FREE
    val effectiveBaseUrl: String
        get() = if (isUsingFreePool) FREE_KILO_BASE_URL else baseUrl.trim().ifBlank { "https://api.deepseek.com" }
    val effectiveModel: String
        get() = if (isUsingFreePool) freeModel.trim().ifBlank { DEFAULT_FREE_MODEL } else model.trim().ifBlank { "deepseek-chat" }
    val effectiveApiKey: String
        get() = if (isUsingFreePool) "" else apiKey.trim()
    val isConfigured: Boolean
        get() = isUsingFreePool || (apiKey.isNotBlank() && baseUrl.isNotBlank())
    val usesExternalAssistant: Boolean get() = assistantMode != AssistantMode.AURA_BUILTIN

    companion object {
        const val FREE_KILO_BASE_URL = "https://ai-gateway.kilo.ai/api/v1"
        const val DEFAULT_FREE_MODEL = "kilo-auto/free"
    }
}

enum class ChatRole {
    SYSTEM, USER, ASSISTANT, TOOL
}

@Immutable
data class ToolCallRecord(
    val id: String,
    val name: String,
    val displayTitle: String,
    val argumentsJson: String,
    val resultSummary: String? = null,
    val success: Boolean? = null
)

@Immutable
data class UiChatMessage(
    val id: String,
    val role: ChatRole,
    val text: String,
    val reasoning: String = "",
    val toolCalls: List<ToolCallRecord> = emptyList(),
    val isStreaming: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Immutable
data class PendingConfirmation(
    val id: String,
    val toolName: String,
    val title: String,
    val description: String,
    val argumentsJson: String
)

@Serializable
data class AiOrganizePlan(
    val summary: String = "",
    val dockPackages: List<String> = emptyList(),
    val pages: List<AiOrganizePage> = emptyList(),
    val hiddenPackages: List<String> = emptyList()
)

@Serializable
data class AiOrganizePage(
    val title: String = "",
    val pinnedApps: List<String> = emptyList(),
    val folders: List<AiOrganizeFolder> = emptyList()
)

@Serializable
data class AiOrganizeFolder(
    val name: String,
    val apps: List<String> = emptyList()
)

@Immutable
data class OrganizePreviewState(
    val instruction: String,
    val plan: AiOrganizePlan,
    val resultingLayout: DesktopLayout,
    val folderCount: Int,
    val categorizedAppCount: Int,
    val totalPages: Int
)
