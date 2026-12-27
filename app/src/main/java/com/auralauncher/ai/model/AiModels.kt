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
enum class AssistantMode(val displayName: String, val subtitle: String) {
    AURA_BUILTIN(
        displayName = "灵枢内置 AI (DeepSeek/API)",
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
    val externalAssistantPackage: String = "",
    val externalAssistantLabel: String = "",
    val apiKey: String = "",
    val baseUrl: String = "https://api.deepseek.com",
    val model: String = "deepseek-chat",
    val thinkingDepth: ThinkingDepth = ThinkingDepth.AUTO,
    val systemPromptExtra: String = "",
    val enableTts: Boolean = true,
    val continuousConversation: Boolean = false,
    val speechLanguage: String = "zh-CN",
    val temperature: Float = 0.4f
) {
    val isConfigured: Boolean get() = apiKey.isNotBlank() && baseUrl.isNotBlank()
    val usesExternalAssistant: Boolean get() = assistantMode != AssistantMode.AURA_BUILTIN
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
