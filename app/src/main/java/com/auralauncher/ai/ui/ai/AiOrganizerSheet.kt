package com.auralauncher.ai.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralauncher.ai.model.AppGridItem
import com.auralauncher.ai.model.FolderGridItem
import com.auralauncher.ai.model.OrganizePreviewState
import com.auralauncher.ai.ui.launcher.LauncherViewModel
import com.auralauncher.ai.ui.theme.AuraAmber
import com.auralauncher.ai.ui.theme.AuraBlue
import com.auralauncher.ai.ui.theme.AuraCoral
import com.auralauncher.ai.ui.theme.AuraCyan
import com.auralauncher.ai.ui.theme.AuraMint
import com.auralauncher.ai.ui.theme.AuraViolet
import com.auralauncher.ai.ui.theme.GlassSurface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiOrganizerSheet(
    viewModel: LauncherViewModel,
    onDismiss: () -> Unit
) {
    val appsByPackage by viewModel.appsByPackage.collectAsState()
    val aiConfig by viewModel.aiConfig.collectAsState()
    val snapshots by viewModel.snapshots.collectAsState()
    val isOrganizing by viewModel.isOrganizing.collectAsState()
    val errorMsg by viewModel.organizerError.collectAsState()
    val localPreview by viewModel.localOrganizePreview.collectAsState()
    val orchestratorPreview by viewModel.organizePreview.collectAsState()
    val preview: OrganizePreviewState? = localPreview ?: orchestratorPreview

    var customPrompt by remember { mutableStateOf("") }

    val presets = listOf(
        "✨ 旗舰智能分类" to "将最高频应用放到首页和 Dock，其余按通讯社交、效率办公、影音娱乐、金融支付、购物生活、出行导航、实用工具自动建立精美文件夹",
        "🎯 极简专注风" to "切为极简专注模式：首页只放 4 个最高频核心应用，其余应用全部分类收纳到第二页文件夹",
        "💼 效率办公优先" to "将办公、笔记、日历、邮件、通讯软件放第一页，购物影音和游戏全部整理收纳至第二页",
        "🛡️ 收纳隐藏游戏" to "智能整理桌面并把所有游戏应用隐藏至隐私空间，保持桌面干净高效"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF0070C18))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AuraCyan)
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("AI 智能整理桌面", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (aiConfig.isConfigured) {
                            val lane = if (aiConfig.isUsingFreePool) "免费池 · ${aiConfig.effectiveModel}" else aiConfig.effectiveModel
                            "由 $lane 驱动 · 保护首页组件与回滚快照"
                        } else "当前为离线智能引擎 · 在设置选择免费模型或填写 API",
                        color = if (aiConfig.isConfigured) AuraMint else AuraAmber,
                        fontSize = 11.sp
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = Color.White)
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                // Custom Instruction Input
                item {
                    GlassSurface(shape = RoundedCornerShape(22.dp), tint = Color(0xAA121D36)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                            Text("告诉 AI 你想要的桌面布局", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF0A1122))
                                    .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                                    .padding(12.dp)
                            ) {
                                if (customPrompt.isEmpty()) {
                                    Text(
                                        "例如：把摄影和修图放一个文件夹放第一页，微信支付宝放 Dock，其他按场景归类",
                                        color = Color.White.copy(alpha = 0.4f),
                                        fontSize = 13.sp
                                    )
                                }
                                BasicTextField(
                                    value = customPrompt,
                                    onValueChange = { customPrompt = it },
                                    minLines = 2,
                                    maxLines = 4,
                                    cursorBrush = SolidColor(AuraCyan),
                                    textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    val inst = customPrompt.ifBlank { presets.first().second }
                                    viewModel.runAiOrganize(inst)
                                },
                                enabled = !isOrganizing,
                                colors = ButtonDefaults.buttonColors(containerColor = AuraBlue),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (isOrganizing) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                                    Spacer(Modifier.width(8.dp))
                                    Text("正在规划最佳桌面布局...")
                                } else {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("生成整理方案预览")
                                }
                            }
                        }
                    }
                }

                // 1-tap Presets
                item {
                    Text("一键整理预设", color = Color.White.copy(alpha = 0.7f), fontSize = 12.5.sp)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        presets.forEach { (title, prompt) ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFF16233F))
                                    .border(0.8.dp, AuraCyan.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                    .clickable(enabled = !isOrganizing) {
                                        customPrompt = prompt
                                        viewModel.runAiOrganize(prompt)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                            ) {
                                Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }

                // Error Banner
                if (!errorMsg.isNullOrBlank()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0x44FF5263))
                                .padding(12.dp)
                        ) {
                            Text(errorMsg.orEmpty(), color = AuraCoral, fontSize = 13.sp)
                        }
                    }
                }

                // Interactive Layout Preview Diff
                if (preview != null) {
                    item {
                        GlassSurface(
                            shape = RoundedCornerShape(24.dp),
                            tint = Color(0xCC11203D),
                            borderWidth = 1.2.dp
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                                Text("整理方案预览", color = AuraCyan, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(4.dp))
                                Text(preview.plan.summary, color = Color.White, fontSize = 13.5.sp)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "共 ${preview.totalPages} 页 · ${preview.folderCount} 个文件夹 · 安排 ${preview.categorizedAppCount} 个应用" +
                                        if (preview.plan.hiddenPackages.isNotEmpty()) " · 隐藏 ${preview.plan.hiddenPackages.size} 个" else "",
                                    color = AuraMint,
                                    fontSize = 12.sp
                                )

                                Spacer(Modifier.height(12.dp))
                                // Dock Preview
                                if (preview.resultingLayout.dock.isNotEmpty()) {
                                    Text("底部 Dock 栏", color = Color.White.copy(alpha = 0.65f), fontSize = 11.5.sp)
                                    Spacer(Modifier.height(4.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        preview.resultingLayout.dock.forEach { d ->
                                            val name = appsByPackage[d.packageName]?.label ?: d.packageName
                                            PreviewBadgeChip(name, highlight = true)
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                }

                                // Pages Preview
                                preview.resultingLayout.pages.forEachIndexed { idx, page ->
                                    Text(
                                        "第 ${idx + 1} 页 · ${page.title}",
                                        color = Color.White.copy(alpha = 0.85f),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                                    )
                                    val standaloneApps = page.items.filterIsInstance<AppGridItem>()
                                    val folders = page.items.filterIsInstance<FolderGridItem>()

                                    if (standaloneApps.isNotEmpty()) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            standaloneApps.forEach { a ->
                                                PreviewBadgeChip(appsByPackage[a.packageName]?.label ?: a.packageName)
                                            }
                                        }
                                        Spacer(Modifier.height(6.dp))
                                    }
                                    folders.forEach { folder ->
                                        val appNames = folder.appPackages.mapNotNull { appsByPackage[it]?.label }.joinToString("、")
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 3.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color(0x55091020))
                                                .padding(horizontal = 10.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = Color(folder.accentHex), modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Column {
                                                Text("${folder.name} (${folder.appPackages.size})", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                                Text(appNames, color = Color.White.copy(alpha = 0.68f), fontSize = 11.5.sp)
                                            }
                                        }
                                    }
                                }

                                Spacer(Modifier.height(14.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = { viewModel.applyOrganizePlan(preview) },
                                        colors = ButtonDefaults.buttonColors(containerColor = AuraCyan, contentColor = Color(0xFF061626)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("确认应用布局", fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(onClick = { viewModel.clearLocalOrganizePreview() }) {
                                        Text("放弃", color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }

                // History Snapshots Rollback Section
                if (snapshots.isNotEmpty()) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                            Icon(Icons.Rounded.History, contentDescription = null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("历史快照（随时一键回滚）", color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                    items(snapshots.take(8), key = { it.id }) { snap ->
                        val timeStr = remember(snap.timestamp) {
                            SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(snap.timestamp))
                        }
                        GlassSurface(shape = RoundedCornerShape(16.dp), tint = Color(0x77121A2E)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(snap.label, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                                    Text("$timeStr · ${snap.layout.pages.size} 页", color = Color.White.copy(alpha = 0.55f), fontSize = 11.5.sp)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.restoreSnapshot(snap.id) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Rounded.Restore, contentDescription = null, tint = AuraCyan, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("恢复", color = AuraCyan, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewBadgeChip(text: String, highlight: Boolean = false) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (highlight) Brush.horizontalGradient(listOf(AuraBlue.copy(alpha = 0.5f), AuraViolet.copy(alpha = 0.5f)))
                else Brush.horizontalGradient(listOf(Color(0x33FFFFFF), Color(0x22FFFFFF)))
            )
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(text, color = Color.White, fontSize = 11.5.sp)
    }
}
