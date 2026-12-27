package com.auralauncher.ai.ui.ai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralauncher.ai.ai.AiAgentOrchestrator
import com.auralauncher.ai.data.SettingsRepository
import com.auralauncher.ai.model.AppInfo
import com.auralauncher.ai.model.ChatRole
import com.auralauncher.ai.model.ThinkingDepth
import com.auralauncher.ai.model.ToolCallRecord
import com.auralauncher.ai.model.UiChatMessage
import com.auralauncher.ai.system.VoiceController
import com.auralauncher.ai.system.VoiceState
import com.auralauncher.ai.ui.theme.AuraAmber
import com.auralauncher.ai.ui.theme.AuraBlue
import com.auralauncher.ai.ui.theme.AuraCoral
import com.auralauncher.ai.ui.theme.AuraCyan
import com.auralauncher.ai.ui.theme.AuraMint
import com.auralauncher.ai.ui.theme.AuraViolet
import kotlinx.coroutines.flow.StateFlow

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiAssistantOverlay(
    orchestrator: AiAgentOrchestrator,
    voiceController: VoiceController,
    settingsRepository: SettingsRepository,
    appsByPackage: StateFlow<Map<String, AppInfo>>,
    autoListenOnOpen: Boolean = false,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val messages by orchestrator.messages.collectAsState()
    val isBusy by orchestrator.isBusy.collectAsState()
    val pendingConfirm by orchestrator.pendingConfirmation.collectAsState()
    val organizePreview by orchestrator.organizePreview.collectAsState()
    val aiConfig by settingsRepository.aiConfig.collectAsState()

    val voiceState by voiceController.voiceState.collectAsState()
    val partialTranscript by voiceController.partialTranscript.collectAsState()
    val audioLevel by voiceController.audioLevel.collectAsState()
    val voiceError by voiceController.errorMessage.collectAsState()

    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    fun startVoiceListen() {
        voiceController.startListening(aiConfig.speechLanguage) { finalText ->
            orchestrator.submitUserMessage(
                userText = finalText,
                fromVoice = true,
                onReListenRequested = { startVoiceListen() }
            )
        }
    }

    LaunchedEffect(autoListenOnOpen) {
        if (autoListenOnOpen && voiceController.hasRecordPermission()) {
            startVoiceListen()
        }
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x88040812))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        val sheetBorder = Brush.horizontalGradient(listOf(AuraCyan, AuraBlue, AuraViolet))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 340.dp, max = 650.dp)
                .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                .background(Color(0xF50B1120))
                .border(
                    width = 1.2.dp,
                    brush = sheetBorder,
                    shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .navigationBarsPadding()
                .imePadding()
                .padding(top = 14.dp, start = 16.dp, end = 16.dp, bottom = 12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(AuraCyan, AuraBlue, AuraViolet))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("灵枢 AI 助手", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = if (aiConfig.isConfigured) {
                            val lane = if (aiConfig.isUsingFreePool) "免费池" else "API"
                            "$lane · ${aiConfig.effectiveModel} · ${aiConfig.thinkingDepth.displayName}"
                        } else "离线快捷模式 · 点右上角配置 API",
                        color = if (aiConfig.isConfigured) AuraMint else AuraAmber,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }

                // 1-tap DeepSeek Thinking Depth live cycle pill right inside the AI chat header!
                if (aiConfig.isConfigured) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1A2542))
                            .border(0.8.dp, AuraViolet.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .clickable {
                                val entries = ThinkingDepth.entries
                                val next = entries[(entries.indexOf(aiConfig.thinkingDepth) + 1) % entries.size]
                                settingsRepository.updateAiConfig { it.copy(thinkingDepth = next) }
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "思考:${aiConfig.thinkingDepth.shortBadge}",
                            color = AuraCyan,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }

                IconButton(
                    onClick = {
                        val next = !aiConfig.enableTts
                        settingsRepository.updateAiConfig { it.copy(enableTts = next) }
                        if (!next) voiceController.stopSpeaking()
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        if (aiConfig.enableTts) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = "语音播报",
                        tint = if (aiConfig.enableTts) AuraCyan else Color.White.copy(alpha = 0.45f),
                        modifier = Modifier.size(19.dp)
                    )
                }

                IconButton(onClick = { orchestrator.clearConversation() }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = "清空", tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onOpenSettings, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Settings, contentDescription = "AI 设置", tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(20.dp))
                }
            }

            Spacer(Modifier.height(10.dp))

            // Inline Pending Organize Preview Banner (when triggered from AI tool call)
            organizePreview?.let { preview ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF142646))
                        .border(1.dp, AuraCyan.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                        .padding(12.dp)
                ) {
                    Text("✨ 桌面整理方案已就绪", color = AuraCyan, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${preview.plan.summary}\n共 ${preview.totalPages} 页 · ${preview.folderCount} 个文件夹 · 整理 ${preview.categorizedAppCount} 个应用",
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 12.5.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { orchestrator.applyOrganizePreview() },
                            colors = ButtonDefaults.buttonColors(containerColor = AuraCyan, contentColor = Color(0xFF061626)),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text("立即应用（自动备份）", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { orchestrator.dismissOrganizePreview() },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("暂不应用", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Inline Sensitive Tool Confirmation Card
            pendingConfirm?.let { confirm ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF2B1A24))
                        .border(1.dp, AuraAmber, RoundedCornerShape(18.dp))
                        .padding(12.dp)
                ) {
                    Text(confirm.title, color = AuraAmber, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(confirm.description, color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { orchestrator.resolveConfirmation(true) },
                            colors = ButtonDefaults.buttonColors(containerColor = AuraAmber, contentColor = Color(0xFF1B1206))
                        ) {
                            Text("允许执行", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(onClick = { orchestrator.resolveConfirmation(false) }) {
                            Text("拒绝", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Messages or Quick Command Chips
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (messages.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "有什么我可以帮你的？",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(14.dp))
                        val quickPrompts = listOf(
                            "帮我智能分类整理桌面",
                            "总结今天的未读通知",
                            "总结当前屏幕内容",
                            "打开手电筒",
                            "明早7点半设个闹钟",
                            "查看手机状态"
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            quickPrompts.forEach { p ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(Color(0xFF17223B))
                                        .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                                        .clickable { orchestrator.submitUserMessage(p) }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(p, color = Color.White.copy(alpha = 0.9f), fontSize = 12.5.sp)
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            ChatBubbleItem(msg)
                        }
                    }
                }
            }

            // Live Voice Listening / Error Banner
            AnimatedVisibility(visible = voiceState == VoiceState.LISTENING || partialTranscript.isNotEmpty() || voiceError != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (voiceError != null) Color(0x55FF5263) else Color(0x5518335C))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (voiceError != null) Icons.Rounded.ErrorOutline else Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = if (voiceError != null) AuraCoral else AuraCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = voiceError ?: partialTranscript.ifBlank { "正在聆听，请说出指令..." },
                        color = Color.White,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                    if (voiceError != null) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "关闭提示",
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(16.dp).clickable { voiceController.clearError() }
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Bottom Input & Glowing Voice Orb Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFF161F36))
                        .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp))
                        .padding(horizontal = 14.dp, vertical = 11.dp)
                ) {
                    if (inputText.isEmpty()) {
                        Text("输入指令，或点右侧语音球说话...", color = Color.White.copy(alpha = 0.45f), fontSize = 14.sp)
                    }
                    BasicTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        maxLines = 3,
                        cursorBrush = SolidColor(AuraCyan),
                        textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (inputText.isNotBlank() && !isBusy) {
                                    val txt = inputText
                                    inputText = ""
                                    orchestrator.submitUserMessage(txt, fromVoice = false)
                                }
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (inputText.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(AuraBlue)
                            .clickable(enabled = !isBusy) {
                                val txt = inputText
                                inputText = ""
                                orchestrator.submitUserMessage(txt, fromVoice = false)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "发送", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                } else {
                    VoicePulseOrb(
                        voiceState = voiceState,
                        audioLevel = audioLevel,
                        onClick = {
                            when (voiceState) {
                                VoiceState.LISTENING -> voiceController.stopListening()
                                VoiceState.SPEAKING -> voiceController.stopSpeaking()
                                else -> startVoiceListen()
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun VoicePulseOrb(
    voiceState: VoiceState,
    audioLevel: Float,
    onClick: () -> Unit
) {
    val listening = voiceState == VoiceState.LISTENING
    val infinite = rememberInfiniteTransition(label = "orbPulse")
    val idleBreath by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breath"
    )
    val dynamicScale by animateFloatAsState(
        targetValue = if (listening) 1.05f + audioLevel * 0.25f else 1f,
        label = "rmsScale"
    )

    Box(
        modifier = Modifier
            .size(48.dp)
            .scale(if (listening) dynamicScale else if (voiceState == VoiceState.SPEAKING) idleBreath else 1f)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    if (listening) listOf(AuraCoral, AuraViolet)
                    else listOf(AuraCyan, AuraBlue, AuraViolet)
                )
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = when (voiceState) {
                VoiceState.LISTENING, VoiceState.SPEAKING -> Icons.Rounded.Stop
                else -> Icons.Rounded.Mic
            },
            contentDescription = "语音输入",
            tint = Color.White,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun ChatBubbleItem(msg: UiChatMessage) {
    val isUser = msg.role == ChatRole.USER
    var showReasoning by remember(msg.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        if (!isUser && msg.toolCalls.isNotEmpty()) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                msg.toolCalls.forEach { tc -> ToolCallChip(tc) }
            }
        }

        if (!isUser && msg.reasoning.isNotBlank()) {
            Text(
                text = if (showReasoning) "▼ 收起思考过程" else "▶ 查看 DeepSeek 思考过程",
                color = AuraCyan.copy(alpha = 0.85f),
                fontSize = 11.5.sp,
                modifier = Modifier
                    .clickable { showReasoning = !showReasoning }
                    .padding(bottom = 4.dp)
            )
            if (showReasoning) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .padding(bottom = 6.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x661E293B))
                        .padding(10.dp)
                ) {
                    Text(msg.reasoning, color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp, lineHeight = 17.sp)
                }
            }
        }

        if (msg.text.isNotEmpty() || msg.isStreaming) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.88f)
                    .clip(
                        RoundedCornerShape(
                            topStart = 18.dp,
                            topEnd = 18.dp,
                            bottomStart = if (isUser) 18.dp else 4.dp,
                            bottomEnd = if (isUser) 4.dp else 18.dp
                        )
                    )
                    .background(
                        if (isUser) Brush.horizontalGradient(listOf(AuraBlue, AuraViolet))
                        else Brush.horizontalGradient(listOf(Color(0xFF17223B), Color(0xFF1B2642)))
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                if (msg.text.isEmpty() && msg.isStreaming) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = AuraCyan)
                        Text("灵枢思考中...", color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
                    }
                } else {
                    Text(
                        text = msg.text,
                        color = Color.White,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolCallChip(tc: ToolCallRecord) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x9913223F))
            .border(0.8.dp, AuraCyan.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        when (tc.success) {
            null -> CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.6.dp, color = AuraCyan)
            true -> Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AuraMint, modifier = Modifier.size(14.dp))
            false -> Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = AuraCoral, modifier = Modifier.size(14.dp))
        }
        Text(
            text = tc.displayTitle + (tc.resultSummary?.let { " · ${it.take(36)}" } ?: "…"),
            color = Color.White.copy(alpha = 0.88f),
            fontSize = 11.5.sp
        )
    }
}
