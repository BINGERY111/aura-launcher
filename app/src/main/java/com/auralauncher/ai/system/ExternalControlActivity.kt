package com.auralauncher.ai.system

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.auralauncher.ai.AuraApplication
import com.auralauncher.ai.model.OrganizePreviewState
import com.auralauncher.ai.ui.theme.AuraAmber
import com.auralauncher.ai.ui.theme.AuraBlue
import com.auralauncher.ai.ui.theme.AuraCoral
import com.auralauncher.ai.ui.theme.AuraCyan
import com.auralauncher.ai.ui.theme.AuraMint
import com.auralauncher.ai.ui.theme.AuraTheme
import com.auralauncher.ai.ui.theme.AuraViolet
import kotlinx.coroutines.launch

private sealed interface ExternalControlUiState {
    data class ConfirmLayout(val preview: OrganizePreviewState) : ExternalControlUiState
    data class CopyableInfo(val title: String, val subtitle: String, val content: String) : ExternalControlUiState
    data class ConfirmAction(val title: String, val detail: String, val onConfirm: () -> String) : ExternalControlUiState
    data class Error(val message: String) : ExternalControlUiState
}

/**
 * Lightweight exported deep-link gateway for third-party AI assistants (Muse, Gemini, Qwen, etc.)
 * Handles:
 *   lingshu://layout?json=<json> | lingshu://layout?b64=<base64url>
 *   lingshu://organize?prompt=<instruction>
 *   lingshu://action?cmd=<cmd>&pkg=<packageName>
 *   lingshu://apps
 *   lingshu://schema
 */
class ExternalControlActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.data
        if (uri == null || uri.scheme != ExternalAiBridge.SCHEME) {
            finish()
            return
        }

        val app = AuraApplication.instance
        val state = resolveUri(uri, app) ?: run {
            finish()
            return
        }

        setContent {
            AuraTheme(forceDark = true) {
                ExternalControlSheet(
                    state = state,
                    onCopy = { label, text ->
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText(label, text))
                        Toast.makeText(this, "已复制到剪贴板", Toast.LENGTH_SHORT).show()
                    },
                    onApplyLayout = { preview ->
                        app.desktopOrganizer.applyPreview(preview)
                        Toast.makeText(this, "已应用外部 AI 布局（首页组件已保留，并已自动备份）", Toast.LENGTH_LONG).show()
                        finish()
                    },
                    onConfirmAction = { action ->
                        val msg = action()
                        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                        finish()
                    },
                    onDismiss = { finish() }
                )
            }
        }
    }

    private fun resolveUri(uri: Uri, app: AuraApplication): ExternalControlUiState? {
        val host = uri.host?.lowercase().orEmpty()
        val settings = app.settingsRepository.settings.value
        val apps = app.appRepository.apps.value

        return when (host) {
            "layout" -> {
                val rawJson = uri.getQueryParameter("b64")?.let {
                    ExternalAiBridge.decodeBase64Url(it).getOrElse { err ->
                        return ExternalControlUiState.Error("Base64 解码失败：${err.message}")
                    }
                } ?: uri.getQueryParameter("json")
                    ?: return ExternalControlUiState.Error("缺少 json 或 b64 参数，例如：lingshu://layout?json={...}")

                val preview = ExternalAiBridge.buildPreview(
                    rawJson = rawJson,
                    sourceLabel = "外部 AI 链接布局",
                    installedApps = apps,
                    grid = settings.grid,
                    existingLayout = app.desktopRepository.layout.value,
                    showClockHeader = settings.showClockHeader,
                    organizer = app.desktopOrganizer
                ).getOrElse { err ->
                    return ExternalControlUiState.Error("布局 JSON 解析失败：${err.message}")
                }

                if (settings.autoApplyExternalLayout) {
                    app.desktopOrganizer.applyPreview(preview)
                    Toast.makeText(
                        this,
                        "已应用外部 AI 布局（${preview.totalPages} 页 · ${preview.folderCount} 个文件夹）",
                        Toast.LENGTH_LONG
                    ).show()
                    return null
                }
                ExternalControlUiState.ConfirmLayout(preview)
            }

            "organize" -> {
                val prompt = uri.getQueryParameter("prompt").orEmpty().ifBlank { "智能分类整理，保留首页顶部组件" }
                lifecycleScope.launch {
                    val res = app.desktopOrganizer.generatePlan(prompt)
                    res.fold(
                        onSuccess = { p ->
                            app.desktopOrganizer.applyPreview(p)
                            Toast.makeText(this@ExternalControlActivity, "已完成整理：${p.plan.summary}", Toast.LENGTH_LONG).show()
                        },
                        onFailure = { e ->
                            Toast.makeText(this@ExternalControlActivity, "整理失败：${e.message}", Toast.LENGTH_LONG).show()
                        }
                    )
                    finish()
                }
                ExternalControlUiState.CopyableInfo("正在整理桌面…", "指令：$prompt", "即将生成并应用整理方案，已自动备份原桌面。")
            }

            "apps" -> {
                val summary = ExternalAiBridge.exportInstalledAppsCompact(apps)
                ExternalControlUiState.CopyableInfo(
                    title = "已安装应用清单 (${apps.size})",
                    subtitle = "可一键复制发给 Muse / Gemini / 千问，让 AI 按真实包名生成布局",
                    content = summary
                )
            }

            "schema" -> {
                val guide = ExternalAiBridge.buildMuseIntegrationPrompt(apps, settings.grid, includeAppList = true)
                ExternalControlUiState.CopyableInfo(
                    title = "第三方 AI 接管协议说明",
                    subtitle = "包含 lingshu:// 深链、JSON 导入格式与 Direct Actions",
                    content = guide
                )
            }

            "action" -> {
                val cmd = uri.getQueryParameter("cmd")?.lowercase().orEmpty()
                val pkg = uri.getQueryParameter("pkg").orEmpty()
                when (cmd) {
                    "flashlight_on" -> {
                        val (_, msg) = app.systemActions.toggleFlashlight(true)
                        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                        null
                    }
                    "flashlight_off" -> {
                        val (_, msg) = app.systemActions.toggleFlashlight(false)
                        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                        null
                    }
                    "flashlight_toggle" -> {
                        val (_, msg) = app.systemActions.toggleFlashlight(null)
                        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                        null
                    }
                    "undo" -> ExternalControlUiState.ConfirmAction("恢复上一次桌面快照？", "将回滚至最近一次自动保存的桌面布局。") {
                        val latest = app.desktopRepository.snapshots.value.firstOrNull()
                        if (latest != null && app.desktopRepository.restoreSnapshot(latest.id)) {
                            "已恢复快照：${latest.label}"
                        } else "暂无可恢复的历史快照"
                    }
                    "hide" -> if (pkg.isBlank()) {
                        ExternalControlUiState.Error("hide 命令缺少 pkg 参数")
                    } else ExternalControlUiState.ConfirmAction("隐藏应用到隐私空间？", "包名：$pkg") {
                        app.desktopRepository.setPackageHidden(pkg, true)
                        "已隐藏：$pkg"
                    }
                    "unhide" -> if (pkg.isBlank()) {
                        ExternalControlUiState.Error("unhide 命令缺少 pkg 参数")
                    } else ExternalControlUiState.ConfirmAction("从隐私空间恢复显示？", "包名：$pkg") {
                        app.desktopRepository.setPackageHidden(pkg, false)
                        "已恢复显示：$pkg"
                    }
                    "launch" -> if (pkg.isBlank()) {
                        ExternalControlUiState.Error("launch 命令缺少 pkg 参数")
                    } else ExternalControlUiState.ConfirmAction("外部 AI 请求打开应用", "包名：$pkg") {
                        val ok = app.appRepository.launchApp(pkg, "", this)
                        if (ok) "正在打开 $pkg" else "未找到该应用：$pkg"
                    }
                    "settings" -> {
                        app.systemActions.openSelfAppDetails()
                        null
                    }
                    else -> ExternalControlUiState.Error(
                        "未知命令：$cmd\n支持：flashlight_on / flashlight_off / flashlight_toggle / undo / hide / unhide / launch"
                    )
                }
            }

            else -> ExternalControlUiState.Error("未知接口：lingshu://$host\n支持：layout / organize / action / apps / schema")
        }
    }
}

@Composable
private fun ExternalControlSheet(
    state: ExternalControlUiState,
    onCopy: (String, String) -> Unit,
    onApplyLayout: (OrganizePreviewState) -> Unit,
    onConfirmAction: (() -> String) -> Unit,
    onDismiss: () -> Unit
) {
    val noInd = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99040812))
            .clickable(interactionSource = noInd, indication = null, onClick = onDismiss)
            .navigationBarsPadding()
            .padding(16.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xF50B1120))
                .border(1.2.dp, Brush.horizontalGradient(listOf(AuraCyan, AuraBlue, AuraViolet)), RoundedCornerShape(28.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (state) {
                is ExternalControlUiState.ConfirmLayout -> {
                    val preview = state.preview
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AuraCyan)
                        Spacer(Modifier.width(8.dp))
                        Text("收到外部 AI 桌面布局请求", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        preview.plan.summary.ifBlank { "外部 AI 整理方案" },
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 13.5.sp
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF11203B))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        StatBadge("页面", "${preview.totalPages}")
                        StatBadge("文件夹", "${preview.folderCount}")
                        StatBadge("应用", "${preview.categorizedAppCount}")
                        StatBadge("Dock", "${preview.resultingLayout.dock.size}")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = AuraMint, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("已自动保护首页时钟/手电筒/设置/闹钟/电量，并会创建回滚快照", color = AuraMint, fontSize = 11.5.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                            Text("取消", color = Color.White)
                        }
                        Button(
                            onClick = { onApplyLayout(preview) },
                            colors = ButtonDefaults.buttonColors(containerColor = AuraBlue),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("立即应用")
                        }
                    }
                }
                is ExternalControlUiState.CopyableInfo -> {
                    Text(state.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(state.subtitle, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0E1629))
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp)
                    ) {
                        Text(state.content, color = AuraCyan, fontSize = 11.5.sp, lineHeight = 16.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                            Text("关闭", color = Color.White)
                        }
                        Button(
                            onClick = { onCopy("LingShuAI", state.content) },
                            colors = ButtonDefaults.buttonColors(containerColor = AuraBlue),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("一键复制")
                        }
                    }
                }
                is ExternalControlUiState.ConfirmAction -> {
                    Text(state.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(state.detail, color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                            Text("取消", color = Color.White)
                        }
                        Button(
                            onClick = { onConfirmAction(state.onConfirm) },
                            colors = ButtonDefaults.buttonColors(containerColor = AuraAmber, contentColor = Color(0xFF231600)),
                            modifier = Modifier.weight(1f)
                        ) { Text("确认执行", fontWeight = FontWeight.Bold) }
                    }
                }
                is ExternalControlUiState.Error -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = AuraCoral)
                        Spacer(Modifier.width(8.dp))
                        Text("外部请求无效", color = AuraCoral, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(state.message, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
                    Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                        Text("知道了")
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBadge(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = AuraCyan, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp)
    }
}
