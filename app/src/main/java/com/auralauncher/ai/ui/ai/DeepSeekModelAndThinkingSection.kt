package com.auralauncher.ai.ui.ai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralauncher.ai.ai.DeepSeekClient
import com.auralauncher.ai.model.RemoteModelInfo
import com.auralauncher.ai.model.ThinkingDepth
import com.auralauncher.ai.ui.theme.AuraAmber
import com.auralauncher.ai.ui.theme.AuraCyan
import com.auralauncher.ai.ui.theme.AuraMint
import com.auralauncher.ai.ui.theme.AuraViolet
import kotlinx.coroutines.delay

/**
 * Smart DeepSeek / OpenAI-compatible Model Auto-Discovery Picker + DeepSeek Thinking Depth Selector.
 * Automatically queries GET /models when Base URL + API Key are entered and pops open the model list!
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeepSeekModelAndThinkingSection(
    deepSeekClient: DeepSeekClient,
    baseUrl: String,
    apiKey: String,
    selectedModel: String,
    onModelSelected: (String) -> Unit,
    thinkingDepth: ThinkingDepth,
    onThinkingDepthSelected: (ThinkingDepth) -> Unit,
    compactMode: Boolean = false
) {
    var models by remember { mutableStateOf<List<RemoteModelInfo>>(emptyList()) }
    var loadingModels by remember { mutableStateOf(false) }
    var fetchError by remember { mutableStateOf<String?>(null) }
    var pickerExpanded by remember { mutableStateOf(false) }
    var filterText by remember { mutableStateOf("") }
    var manualRefreshTick by remember { mutableIntStateOf(0) }

    // Automatically fetch models from Base URL + API Key (debounced 650ms) and auto-popup list!
    LaunchedEffect(baseUrl, apiKey, manualRefreshTick) {
        val url = baseUrl.trim()
        val key = apiKey.trim()
        if (!url.startsWith("http") || key.length < 8) {
            return@LaunchedEffect
        }
        if (manualRefreshTick == 0) {
            delay(650L)
        }
        loadingModels = true
        fetchError = null
        deepSeekClient.fetchModels(url, key).fold(
            onSuccess = { list ->
                models = list
                fetchError = null
                if (list.isNotEmpty()) {
                    pickerExpanded = true
                    // If current model isn't in the returned list and user hasn't picked one, keep current or hint
                }
            },
            onFailure = { e ->
                fetchError = e.message
            }
        )
        loadingModels = false
    }

    val filteredModels = remember(models, filterText) {
        val q = filterText.trim().lowercase()
        if (q.isEmpty()) models else models.filter { it.id.lowercase().contains(q) || it.tag.lowercase().contains(q) }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Model TextField with Auto-Fetch Refresh & Expand Toggle
        OutlinedTextField(
            value = selectedModel,
            onValueChange = onModelSelected,
            label = {
                Text(
                    if (models.isNotEmpty()) "当前模型（已自动拉取 ${models.size} 个可用模型）"
                    else "模型名称（填好地址和 Key 后自动弹出可选列表）"
                )
            },
            singleLine = true,
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (loadingModels) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = AuraCyan)
                        Spacer(Modifier.width(6.dp))
                    } else {
                        IconButton(
                            onClick = { manualRefreshTick++ },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "拉取模型", tint = AuraCyan, modifier = Modifier.size(19.dp))
                        }
                    }
                    if (models.isNotEmpty()) {
                        IconButton(
                            onClick = { pickerExpanded = !pickerExpanded },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                if (pickerExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = "展开模型列表",
                                tint = Color.White
                            )
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        if (!fetchError.isNullOrBlank()) {
            Text(
                text = "自动拉取提示：$fetchError（仍可手动输入模型名，点击刷新可重试）",
                color = AuraAmber,
                fontSize = 11.5.sp
            )
        }

        // Auto-Expanded Live Model List Dropdown Panel
        AnimatedVisibility(
            visible = pickerExpanded && models.isNotEmpty(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0C1428))
                    .border(1.dp, AuraCyan.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AuraCyan, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "接口返回的可用模型 (${filteredModels.size})",
                            color = AuraCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        "收起",
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 11.5.sp,
                        modifier = Modifier.clickable { pickerExpanded = false }.padding(4.dp)
                    )
                }

                if (models.size > 6) {
                    OutlinedTextField(
                        value = filterText,
                        onValueChange = { filterText = it },
                        placeholder = { Text("筛选模型名（如 deepseek / r1 / pro）", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = if (compactMode) 150.dp else 210.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filteredModels, key = { it.id }) { m ->
                        val isSel = m.id == selectedModel
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSel) Color(0xFF193055) else Color(0xFF121C34))
                                .border(
                                    width = if (isSel) 1.dp else 0.dp,
                                    color = if (isSel) AuraCyan else Color.Transparent,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    onModelSelected(m.id)
                                    pickerExpanded = false
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = m.id,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                )
                                if (m.tag.isNotBlank()) {
                                    Text(
                                        text = m.tag,
                                        color = if (m.isThinkingCapable) AuraViolet else AuraMint,
                                        fontSize = 10.5.sp
                                    )
                                }
                            }
                            if (isSel) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AuraCyan, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        // DeepSeek Thinking Depth Selector (Tailored to DeepSeek thinking + reasoning_effort!)
        Spacer(Modifier.height(2.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF0E172C))
                .border(0.8.dp, AuraViolet.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Psychology, contentDescription = null, tint = AuraViolet, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("DeepSeek 思考深度（Thinking Mode）", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ThinkingDepth.entries.forEach { depth ->
                    val selected = thinkingDepth == depth
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                when {
                                    selected && depth == ThinkingDepth.OFF -> AuraMint
                                    selected && depth == ThinkingDepth.MAX -> AuraViolet
                                    selected -> AuraCyan
                                    else -> Color(0xFF1A2540)
                                }
                            )
                            .clickable { onThinkingDepthSelected(depth) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = depth.displayName,
                            color = if (selected) Color(0xFF061524) else Color.White.copy(alpha = 0.88f),
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }

            Text(
                text = thinkingDepth.description,
                color = Color.White.copy(alpha = 0.68f),
                fontSize = 11.5.sp,
                lineHeight = 16.sp
            )
        }
    }
}
