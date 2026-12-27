package com.auralauncher.ai.ai

import com.auralauncher.ai.data.AppRepository
import com.auralauncher.ai.data.DesktopRepository
import com.auralauncher.ai.data.SettingsRepository
import com.auralauncher.ai.model.ChatRole
import com.auralauncher.ai.model.FolderGridItem
import com.auralauncher.ai.model.OrganizePreviewState
import com.auralauncher.ai.model.PendingConfirmation
import com.auralauncher.ai.model.ToolCallRecord
import com.auralauncher.ai.model.UiChatMessage
import com.auralauncher.ai.system.AuraNotificationListener
import com.auralauncher.ai.system.SystemActionExecutor
import com.auralauncher.ai.system.VoiceController
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class AiAgentOrchestrator(
    private val deepSeekClient: DeepSeekClient,
    private val appRepository: AppRepository,
    private val desktopRepository: DesktopRepository,
    private val settingsRepository: SettingsRepository,
    private val systemActions: SystemActionExecutor,
    private val desktopOrganizer: AiDesktopOrganizer,
    private val voiceController: VoiceController
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val _messages = MutableStateFlow<List<UiChatMessage>>(emptyList())
    val messages: StateFlow<List<UiChatMessage>> = _messages.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _organizePreview = MutableStateFlow<OrganizePreviewState?>(null)
    val organizePreview: StateFlow<OrganizePreviewState?> = _organizePreview.asStateFlow()

    // Internal OpenAI-format message history for multi-turn continuity
    private val apiHistory = mutableListOf<JsonObject>()
    private var activeJob: Job? = null
    private var confirmationDeferred: CompletableDeferred<Boolean>? = null

    fun clearConversation() {
        activeJob?.cancel()
        voiceController.stopSpeaking()
        apiHistory.clear()
        _messages.value = emptyList()
        _isBusy.value = false
        _pendingConfirmation.value = null
    }

    fun dismissOrganizePreview() {
        _organizePreview.value = null
    }

    fun applyOrganizePreview() {
        val preview = _organizePreview.value ?: return
        desktopOrganizer.applyPreview(preview)
        _organizePreview.value = null
    }

    fun resolveConfirmation(approved: Boolean) {
        _pendingConfirmation.value = null
        confirmationDeferred?.complete(approved)
        confirmationDeferred = null
    }

    fun submitUserMessage(
        userText: String,
        fromVoice: Boolean = false,
        onReListenRequested: (() -> Unit)? = null
    ) {
        val clean = userText.trim()
        if (clean.isEmpty()) return

        activeJob?.cancel()
        voiceController.stopSpeaking()

        val userMsg = UiChatMessage(
            id = UUID.randomUUID().toString(),
            role = ChatRole.USER,
            text = clean
        )
        _messages.update { it + userMsg }

        activeJob = scope.launch {
            _isBusy.value = true
            try {
                val config = settingsRepository.aiConfig.value
                if (!config.isConfigured) {
                    val localReply = tryOfflineFastCommand(clean)
                    appendAssistantFinal(localReply, fromVoice, onReListenRequested)
                    return@launch
                }

                // Keep history window compact (~16 messages) to keep latency snappy
                if (apiHistory.size > 16) {
                    val trimmed = apiHistory.takeLast(12)
                    apiHistory.clear()
                    apiHistory.addAll(trimmed)
                }
                apiHistory.add(DeepSeekClient.buildSimpleMessage("user", clean))

                val assistantMsgId = UUID.randomUUID().toString()
                _messages.update {
                    it + UiChatMessage(
                        id = assistantMsgId,
                        role = ChatRole.ASSISTANT,
                        text = "",
                        isStreaming = true
                    )
                }

                var finalSpokenText = ""
                val toolRecords = mutableListOf<ToolCallRecord>()

                // ReAct / Tool-Calling loop (max 6 rounds per turn)
                for (round in 0 until 6) {
                    val fullMessages = JsonArray(listOf(buildSystemMessage(config.systemPromptExtra)) + apiHistory)
                    val turnResult = deepSeekClient.streamChatCompletion(
                        config = config,
                        messages = fullMessages,
                        tools = AiToolRegistry.toolsSchema,
                        onContentDelta = { delta ->
                            _messages.update { list ->
                                list.map { m ->
                                    if (m.id == assistantMsgId) m.copy(text = m.text + delta) else m
                                }
                            }
                        },
                        onReasoningDelta = { rDelta ->
                            _messages.update { list ->
                                list.map { m ->
                                    if (m.id == assistantMsgId) m.copy(reasoning = m.reasoning + rDelta) else m
                                }
                            }
                        }
                    )

                    val response = turnResult.getOrElse { err ->
                        _messages.update { list ->
                            list.map { m ->
                                if (m.id == assistantMsgId) {
                                    m.copy(
                                        text = "请求 DeepSeek 出错：${err.message ?: "网络异常"}",
                                        isStreaming = false
                                    )
                                } else m
                            }
                        }
                        return@launch
                    }

                    if (response.toolCalls.isEmpty()) {
                        apiHistory.add(DeepSeekClient.buildSimpleMessage("assistant", response.content))
                        finalSpokenText = response.content
                        break
                    }

                    // Record assistant tool_calls turn in API history (preserving DeepSeek reasoning_content)
                    apiHistory.add(
                        DeepSeekClient.buildAssistantToolCallMessage(
                            content = response.content,
                            toolCalls = response.toolCalls,
                            reasoningContent = response.reasoningContent
                        )
                    )

                    // Execute each requested tool and report results back to DeepSeek
                    for (tc in response.toolCalls) {
                        val pendingRec = ToolCallRecord(
                            id = tc.id,
                            name = tc.name,
                            displayTitle = AiToolRegistry.displayTitleFor(tc.name),
                            argumentsJson = tc.argumentsJson
                        )
                        toolRecords.add(pendingRec)
                        updateMessageTools(assistantMsgId, toolRecords.toList())

                        val (ok, output) = executeToolSafely(tc)
                        val idx = toolRecords.indexOfFirst { it.id == tc.id }
                        if (idx >= 0) {
                            toolRecords[idx] = pendingRec.copy(resultSummary = output.take(160), success = ok)
                            updateMessageTools(assistantMsgId, toolRecords.toList())
                        }
                        apiHistory.add(DeepSeekClient.buildToolResultMessage(tc.id, output))
                    }

                    // Clear interim text before final synthesized reply if multiple rounds
                    if (response.content.isNotBlank()) {
                        _messages.update { list ->
                            list.map { m ->
                                if (m.id == assistantMsgId) m.copy(text = m.text + "\n") else m
                            }
                        }
                    }
                }

                _messages.update { list ->
                    list.map { m ->
                        if (m.id == assistantMsgId) {
                            val resolvedText = m.text.trim().ifEmpty {
                                toolRecords.lastOrNull()?.resultSummary ?: "已完成操作"
                            }
                            finalSpokenText = resolvedText
                            m.copy(text = resolvedText, isStreaming = false)
                        } else m
                    }
                }

                if (fromVoice && settingsRepository.aiConfig.value.enableTts && finalSpokenText.isNotBlank()) {
                    val cont = settingsRepository.aiConfig.value.continuousConversation
                    voiceController.speak(
                        text = finalSpokenText,
                        languageTag = settingsRepository.aiConfig.value.speechLanguage,
                        onFinished = {
                            if (cont) onReListenRequested?.invoke()
                        }
                    )
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    private fun appendAssistantFinal(
        text: String,
        fromVoice: Boolean,
        onReListenRequested: (() -> Unit)?
    ) {
        _messages.update {
            it + UiChatMessage(
                id = UUID.randomUUID().toString(),
                role = ChatRole.ASSISTANT,
                text = text,
                isStreaming = false
            )
        }
        if (fromVoice && settingsRepository.aiConfig.value.enableTts) {
            voiceController.speak(
                text = text,
                languageTag = settingsRepository.aiConfig.value.speechLanguage,
                onFinished = {
                    if (settingsRepository.aiConfig.value.continuousConversation) {
                        onReListenRequested?.invoke()
                    }
                }
            )
        }
    }

    private fun updateMessageTools(msgId: String, records: List<ToolCallRecord>) {
        _messages.update { list ->
            list.map { if (it.id == msgId) it.copy(toolCalls = records) else it }
        }
    }

    private fun buildSystemMessage(extra: String): JsonObject {
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm EEEE", Locale.CHINA).format(Date())
        val prompt = buildString {
            appendLine("你是“灵枢 (Aura)”，深度集成在 Android 旗舰桌面中的系统级 AI 语音与桌面中枢助手。")
            appendLine("当前时间：$now。")
            appendLine("核心原则：")
            appendLine("1. 能调用工具解决的指令（打开应用、整理桌面、开关手电筒、设闹钟/倒计时、查联系人拨号、调音量亮度、总结通知、读取当前屏幕内容、系统操作等），优先直接调用工具执行，不要只给文字教程。")
            appendLine("2. 回复尽量精炼自然，适合语音播报和手机屏幕快速阅读（一般 1~3 句话，总结类内容可用清晰要点）。")
            appendLine("3. 当用户说“整理桌面”、“帮我分类图标”、“切换极简桌面”等，调用 organize_desktop 工具生成预览方案。")
            appendLine("4. 当用户说“总结一下通知/未读消息”，调用 get_unread_notifications；说“总结/翻译这个屏幕/页面”，调用 read_current_screen。")
            if (extra.isNotBlank()) {
                appendLine("用户自定义人设/偏好：$extra")
            }
        }
        return DeepSeekClient.buildSimpleMessage("system", prompt)
    }

    private suspend fun executeToolSafely(tc: LlmToolCall): Pair<Boolean, String> {
        val args = runCatching {
            json.parseToJsonElement(tc.argumentsJson).jsonObject
        }.getOrDefault(JsonObject(emptyMap()))

        val needsConfirm = settingsRepository.settings.value.confirmSensitiveAiActions && (
            tc.name in AiToolRegistry.sensitiveTools ||
                (tc.name == "make_phone_call" && args["direct_call"]?.jsonPrimitive?.booleanOrNull == true)
            )
        if (needsConfirm) {
            val deferred = CompletableDeferred<Boolean>()
            confirmationDeferred = deferred
            _pendingConfirmation.value = PendingConfirmation(
                id = tc.id,
                toolName = tc.name,
                title = "确认执行：${AiToolRegistry.displayTitleFor(tc.name)}",
                description = "参数：${tc.argumentsJson}",
                argumentsJson = tc.argumentsJson
            )
            val approved = deferred.await()
            if (!approved) {
                return false to "用户取消了该敏感操作"
            }
        }

        return when (tc.name) {
            "open_app" -> {
                val query = args.str("query")
                val match = appRepository.findBestMatch(query)
                    ?: return false to "未找到与“$query”匹配的已安装应用"
                val ok = appRepository.launchApp(match.packageName, match.activityName)
                ok to if (ok) "已打开应用：${match.label}" else "打开应用 ${match.label} 失败"
            }
            "list_installed_apps" -> {
                val q = args.str("query")
                val cat = args.str("category")
                val list = appRepository.searchApps(q, includeHidden = false)
                    .filter { cat.isBlank() || it.category.displayName.contains(cat, ignoreCase = true) }
                    .take(40)
                if (list.isEmpty()) true to "没有找到符合条件的应用"
                else true to list.joinToString("、") { "${it.label}(${it.category.displayName})" }
            }
            "search_contacts" -> {
                val q = args.str("query")
                val (hasPerm, matches) = systemActions.searchContacts(q)
                if (!hasPerm) false to "尚未授予读取通讯录权限"
                else if (matches.isEmpty()) true to "通讯录中未找到“$q”"
                else true to matches.joinToString("\n") { "${it.name}: ${it.phone}" }
            }
            "make_phone_call" -> {
                systemActions.dialOrCall(
                    target = args.str("target"),
                    directCall = args.bool("direct_call", false)
                )
            }
            "send_sms" -> systemActions.composeSms(args.str("recipient"), args.str("message"))
            "toggle_flashlight" -> systemActions.toggleFlashlight(args["enabled"]?.jsonPrimitive?.booleanOrNull)
            "set_volume" -> systemActions.setVolume(args.str("stream", "media"), args.int("level_percent", 50))
            "set_ringer_mode" -> systemActions.setRingerMode(args.str("mode", "normal"))
            "set_brightness" -> systemActions.setBrightness(args.int("level_percent", 60))
            "open_system_panel" -> systemActions.openSystemPanel(args.str("panel", "settings"))
            "set_alarm" -> systemActions.setAlarm(args.int("hour", 8), args.int("minute", 0), args.str("message", "灵枢闹钟"))
            "set_timer" -> systemActions.setTimer(args.int("seconds", 60), args.str("message", "灵枢倒计时"))
            "create_calendar_event" -> {
                val offsetMin = args.int("offset_minutes_from_now", 60)
                val startMs = System.currentTimeMillis() + offsetMin * 60_000L
                systemActions.createCalendarEvent(
                    title = args.str("title", "日程提醒"),
                    startMillis = startMs,
                    durationMinutes = args.int("duration_minutes", 60),
                    description = args.str("description")
                )
            }
            "media_control" -> systemActions.mediaControl(args.str("action", "toggle"))
            "open_navigation" -> systemActions.openNavigation(args.str("destination"))
            "web_search" -> systemActions.webSearch(args.str("query"))
            "open_url" -> systemActions.openUrl(args.str("url"))
            "get_device_status" -> true to systemActions.getDeviceStatusSummary()
            "get_unread_notifications" -> {
                if (!AuraNotificationListener.isConnected.value) {
                    false to "尚未启用通知监听权限，请在“灵枢桌面设置 → 系统接管”中开启通知访问权限。"
                } else {
                    val filter = args.str("app_filter").lowercase()
                    val notifs = AuraNotificationListener.notifications.value
                        .filter { !it.isOngoing }
                        .filter { filter.isBlank() || it.appName.lowercase().contains(filter) }
                        .take(25)
                    if (notifs.isEmpty()) {
                        true to "当前没有未读通知。"
                    } else {
                        val summary = notifs.joinToString("\n") { n ->
                            "[${n.appName}] ${n.title}: ${n.text}".take(140)
                        }
                        true to "共 ${notifs.size} 条活跃通知：\n$summary"
                    }
                }
            }
            "read_current_screen" -> systemActions.readCurrentScreenContext()
            "create_memo" -> {
                val memo = settingsRepository.addMemo(args.str("title", "速记"), args.str("content"))
                true to "已保存备忘《${memo.title}》"
            }
            "list_memos" -> {
                val memos = settingsRepository.memos.value.take(15)
                if (memos.isEmpty()) true to "当前没有任何备忘录"
                else true to memos.joinToString("\n") { "- ${it.title}: ${it.content}" }
            }
            "manage_desktop" -> executeDesktopManagement(args)
            "organize_desktop" -> {
                val inst = args.str("instruction", "智能分类整理桌面")
                val res = desktopOrganizer.generatePlan(inst)
                res.fold(
                    onSuccess = { preview ->
                        _organizePreview.value = preview
                        true to "已生成桌面整理方案（共 ${preview.totalPages} 页、${preview.folderCount} 个文件夹）：${preview.plan.summary}。已弹出可视化预览，请点击“应用布局”确认生效。"
                    },
                    onFailure = { e -> false to "生成整理方案失败：${e.message}" }
                )
            }
            "calculate" -> {
                val expr = args.str("expression")
                systemActions.evaluateMath(expr).fold(
                    onSuccess = { v ->
                        val formatted = if (v % 1.0 == 0.0) v.toLong().toString() else "%.6f".format(v).trimEnd('0').trimEnd('.')
                        true to "$expr = $formatted"
                    },
                    onFailure = { e -> false to "计算失败：${e.message}" }
                )
            }
            else -> false to "未知工具：${tc.name}"
        }
    }

    private fun executeDesktopManagement(args: JsonObject): Pair<Boolean, String> {
        val action = args.str("action")
        val grid = settingsRepository.settings.value.grid
        return when (action) {
            "pin_to_dock" -> {
                val app = appRepository.findBestMatch(args.str("app_query"))
                    ?: return false to "未找到该应用"
                desktopRepository.pinToDock(app.packageName, app.activityName, grid.dockSize)
                true to "已将 ${app.label} 固定到底部 Dock 栏"
            }
            "remove_from_dock" -> {
                val app = appRepository.findBestMatch(args.str("app_query"))
                    ?: return false to "未找到该应用"
                desktopRepository.removeFromDock(app.packageName)
                true to "已将 ${app.label} 从 Dock 栏移除"
            }
            "hide_app" -> {
                val app = appRepository.findBestMatch(args.str("app_query"))
                    ?: return false to "未找到该应用"
                desktopRepository.setPackageHidden(app.packageName, true)
                true to "已将 ${app.label} 隐藏至隐私空间"
            }
            "unhide_app" -> {
                val app = appRepository.findBestMatch(args.str("app_query"))
                    ?: return false to "未找到该应用"
                desktopRepository.setPackageHidden(app.packageName, false)
                true to "已取消隐藏 ${app.label}"
            }
            "create_folder" -> {
                val folderName = args.str("folder_name", "新文件夹")
                val queries = args["app_queries"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                val pkgs = queries.mapNotNull { appRepository.findBestMatch(it)?.packageName }.distinct()
                if (pkgs.isEmpty()) return false to "未匹配到要加入文件夹的应用"
                val minRow = DesktopRepository.protectedPageZeroRows(grid, settingsRepository.settings.value.showClockHeader)
                val cell = desktopRepository.findFirstFreeCell(0, 1, 1, grid, minRow) ?: (0 to minRow)
                desktopRepository.updateLayout { layout ->
                    val pages = layout.pages.toMutableList()
                    val p0 = pages[0]
                    val folder = FolderGridItem(
                        id = "folder_${UUID.randomUUID().toString().take(8)}",
                        name = folderName,
                        appPackages = pkgs,
                        col = cell.first,
                        row = cell.second
                    )
                    pages[0] = p0.copy(items = p0.items + folder)
                    layout.copy(pages = pages)
                }
                true to "已在主页创建文件夹“$folderName”（包含 ${pkgs.size} 个应用）"
            }
            "restore_last_snapshot" -> {
                val snap = desktopRepository.snapshots.value.firstOrNull()
                    ?: return false to "当前没有可回滚的历史桌面快照"
                desktopRepository.restoreSnapshot(snap.id)
                true to "已将桌面回滚至快照：${snap.label}"
            }
            else -> false to "不支持的桌面管理动作：$action"
        }
    }

    /**
     * Works immediately even before the user configures their DeepSeek API Key!
     */
    private suspend fun tryOfflineFastCommand(text: String): String {
        val lower = text.lowercase()
        return when {
            lower.startsWith("打开") || lower.startsWith("启动") -> {
                val target = text.removePrefix("打开").removePrefix("启动").trim()
                val match = appRepository.findBestMatch(target)
                if (match != null && appRepository.launchApp(match.packageName, match.activityName)) {
                    "已为你打开 ${match.label}（本地快捷指令）。配置 DeepSeek API Key 后可解锁完整自然语言对话与多步任务。"
                } else {
                    "未找到应用“$target”。请在“灵枢桌面设置 → DeepSeek AI 配置”中填入你的 API Key 解锁完整 AI 助手。"
                }
            }
            lower.contains("手电筒") -> {
                val enable = when {
                    lower.contains("关") -> false
                    lower.contains("开") -> true
                    else -> null
                }
                systemActions.toggleFlashlight(enable).second
            }
            lower.contains("整理桌面") || lower.contains("分类") -> {
                desktopOrganizer.generatePlan(text).fold(
                    onSuccess = { preview ->
                        _organizePreview.value = preview
                        "已用本地引擎生成桌面整理预览，点击上方“应用布局”即可生效（填入 DeepSeek API Key 后支持任意复杂自然语言定制）。"
                    },
                    onFailure = { "整理失败：${it.message}" }
                )
            }
            else -> "当前尚未配置 DeepSeek API Key。请前往「桌面设置 → DeepSeek AI 引擎」填入你的 API Key（支持 deepseek-chat / deepseek-reasoner 及任意 OpenAI 兼容接口）。\n提示：离线状态下我仍可执行“打开微信”、“打开手电筒”、“整理桌面”等本地快捷指令。"
        }
    }

    private fun JsonObject.str(key: String, default: String = ""): String =
        this[key]?.jsonPrimitive?.contentOrNull?.trim() ?: default

    private fun JsonObject.int(key: String, default: Int): Int =
        this[key]?.jsonPrimitive?.intOrNull ?: default

    private fun JsonObject.bool(key: String, default: Boolean): Boolean =
        this[key]?.jsonPrimitive?.booleanOrNull ?: default
}
