package com.auralauncher.ai.ui.settings

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralauncher.ai.AuraApplication
import com.auralauncher.ai.BuildConfig
import com.auralauncher.ai.ai.DeepSeekClient
import com.auralauncher.ai.model.AiProviderMode
import com.auralauncher.ai.model.AssistantMode
import com.auralauncher.ai.model.IconFrameStyle
import com.auralauncher.ai.model.IconShape
import com.auralauncher.ai.model.PageTransitionStyle
import com.auralauncher.ai.model.RemoteModelInfo
import com.auralauncher.ai.model.SwipeAction
import com.auralauncher.ai.model.ThinkingDepth
import com.auralauncher.ai.model.WallpaperPreset
import com.auralauncher.ai.system.ExternalAiBridge
import com.auralauncher.ai.system.UpdateUiState
import com.auralauncher.ai.ui.ai.DeepSeekModelAndThinkingSection
import com.auralauncher.ai.ui.launcher.FramedIconSurface
import com.auralauncher.ai.ui.theme.AuraAmber
import com.auralauncher.ai.ui.theme.AuraBlue
import com.auralauncher.ai.ui.theme.AuraCardBg
import com.auralauncher.ai.ui.theme.AuraCoral
import com.auralauncher.ai.ui.theme.AuraCyan
import com.auralauncher.ai.ui.theme.AuraDeepBg
import com.auralauncher.ai.ui.theme.AuraMint
import com.auralauncher.ai.ui.theme.AuraViolet
import com.auralauncher.ai.ui.theme.DesktopLiveWallpaperLayer
import com.auralauncher.ai.ui.theme.WallpaperBitmapRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreenRoot(
    app: AuraApplication,
    initialSection: Int,
    resumeTick: Int,
    onBack: () -> Unit,
    onRequestDefaultHome: () -> Unit,
    onRequestRuntimePermissions: () -> Unit,
    onPickGalleryWallpaper: () -> Unit,
    onImportLayoutFile: () -> Unit = {},
    onExportLayoutFile: () -> Unit = {},
    onCopyToClipboard: (String, String) -> Unit,
    onReadClipboard: () -> String,
    onShowToast: (String) -> Unit
) {
    // -1 = Four-Grid Control Hub; 0 = System Takeover; 1 = DeepSeek AI; 2 = Frames & Wallpapers; 3 = Gestures, Privacy & GitHub OTA
    var activeSection by remember { mutableIntStateOf(initialSection) }

    BackHandler(enabled = activeSection != -1) {
        activeSection = -1
    }

    val title = when (activeSection) {
        0 -> "系统接管与权限中心"
        1 -> "AI 助手与引擎切换"
        2 -> "炫酷外框、特效与壁纸"
        3 -> "手势、隐私与版本更新"
        else -> "灵枢桌面控制中心"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AuraDeepBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Navigation Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                if (activeSection != -1) activeSection = -1 else onBack()
            }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                if (activeSection == -1) {
                    Text(
                        "v${BuildConfig.VERSION_NAME} · 零无障碍权限更安全",
                        color = AuraMint.copy(alpha = 0.85f),
                        fontSize = 11.5.sp
                    )
                }
            }
        }

        when (activeSection) {
            -1 -> FourGridSettingsHub(
                app = app,
                resumeTick = resumeTick,
                onSelectSection = { activeSection = it }
            )
            0 -> SystemTakeoverScreen(
                app = app,
                resumeTick = resumeTick,
                onRequestDefaultHome = onRequestDefaultHome,
                onRequestRuntimePermissions = onRequestRuntimePermissions
            )
            1 -> DeepSeekAiConfigScreen(
                app = app,
                onImportLayoutFile = onImportLayoutFile,
                onExportLayoutFile = onExportLayoutFile,
                onCopyToClipboard = onCopyToClipboard,
                onReadClipboard = onReadClipboard,
                onShowToast = onShowToast
            )
            2 -> FramesWallpapersEffectsScreen(
                app = app,
                onPickGalleryWallpaper = onPickGalleryWallpaper,
                onShowToast = onShowToast
            )
            3 -> GesturesPrivacyUpdateScreen(
                app = app,
                onCopyToClipboard = onCopyToClipboard,
                onReadClipboard = onReadClipboard,
                onShowToast = onShowToast
            )
        }
    }
}

/**
 * 2x2 Four-Grid Settings Hub requested by the user.
 */
@Composable
private fun FourGridSettingsHub(
    app: AuraApplication,
    resumeTick: Int,
    onSelectSection: (Int) -> Unit
) {
    val status = remember(resumeTick) { app.systemActions.getPermissionStatus() }
    val settings by app.settingsRepository.settings.collectAsState()
    val aiConfig by app.settingsRepository.aiConfig.collectAsState()
    val updateState by app.gitHubUpdater.state.collectAsState()

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 2x2 Four-Grid Matrix Row 1 (IntrinsicSize.Max guarantees equal height & zero bottom badge clipping!)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HubGridTile(
                    icon = Icons.Rounded.PhoneAndroid,
                    title = "系统接管",
                    subtitle = "默认桌面、秒回防杀后台、默认语音与角标",
                    badge = if (status.isDefaultLauncher) "默认桌面已接管" else "待开启",
                    badgePositive = status.isDefaultLauncher,
                    gradient = listOf(Color(0xFF0E2B3E), Color(0xFF101C36)),
                    accent = AuraMint,
                    onClick = { onSelectSection(0) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                val aiBadgeText = when (aiConfig.assistantMode) {
                    AssistantMode.AURA_BUILTIN -> if (aiConfig.isUsingFreePool) "免费 · ${aiConfig.effectiveModel}" else if (aiConfig.isConfigured) aiConfig.model else "未配置 Key"
                    AssistantMode.SYSTEM_ASSISTANT -> "联动系统助理"
                    AssistantMode.EXTERNAL_APP -> aiConfig.externalAssistantLabel.ifBlank { "第三方助手" }
                }
                HubGridTile(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "AI 助手中心",
                    subtitle = "内置免费池 / DeepSeek API / 联动系统助理",
                    badge = aiBadgeText,
                    badgePositive = aiConfig.isConfigured || aiConfig.usesExternalAssistant,
                    gradient = listOf(Color(0xFF1A1E47), Color(0xFF121833)),
                    accent = AuraBlue,
                    onClick = { onSelectSection(1) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
        }

        // 2x2 Four-Grid Matrix Row 2
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HubGridTile(
                    icon = Icons.Rounded.Palette,
                    title = "外框与壁纸",
                    subtitle = "10 款炫酷 App 外框、动态壁纸、3D 动效与图标包",
                    badge = "${settings.grid.iconFrame.displayName} · ${settings.wallpaperPreset.displayName}",
                    badgePositive = true,
                    gradient = listOf(Color(0xFF33163B), Color(0xFF171834)),
                    accent = Color(0xFFFF7EB6),
                    onClick = { onSelectSection(2) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                HubGridTile(
                    icon = Icons.Rounded.SystemUpdate,
                    title = "手势与更新",
                    subtitle = "手势、隐私锁、桌面快照备份与版本更新",
                    badge = when (val st = updateState) {
                        is UpdateUiState.Available -> "新版 ${st.release.tagName}"
                        else -> "v${BuildConfig.VERSION_NAME}"
                    },
                    badgePositive = updateState !is UpdateUiState.Available,
                    gradient = listOf(Color(0xFF2B2212), Color(0xFF151B30)),
                    accent = AuraAmber,
                    onClick = { onSelectSection(3) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
        }

        // Quick live preview card of current frame + wallpaper right on the hub!
        item {
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FramedIconSurface(
                        iconSize = 46.dp,
                        iconShape = settings.grid.iconShape,
                        frameStyle = settings.grid.iconFrame,
                        animate = false
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Brush.linearGradient(listOf(AuraCyan, AuraBlue, AuraViolet))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("当前视觉主题预览", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "外框：${settings.grid.iconFrame.displayName}  |  翻页：${settings.pageTransition.displayName}\n壁纸：${settings.wallpaperPreset.displayName}",
                            color = Color.White.copy(alpha = 0.68f),
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                    Text(
                        "换装 →",
                        color = AuraCyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { onSelectSection(2) }.padding(6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HubGridTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: String,
    badgePositive: Boolean,
    gradient: List<Color>,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .heightIn(min = 186.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(gradient))
            .border(1.dp, accent.copy(alpha = 0.42f), RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .padding(15.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(accent.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(23.dp))
        }

        Spacer(Modifier.height(10.dp))

        Column {
            Text(
                text = title,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (badgePositive) accent.copy(alpha = 0.20f) else AuraAmber.copy(alpha = 0.24f))
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = badge,
                    color = if (badgePositive) accent else AuraAmber,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
                )
            }
        }
    }
}

@Composable
private fun SystemTakeoverScreen(
    app: AuraApplication,
    resumeTick: Int,
    onRequestDefaultHome: () -> Unit,
    onRequestRuntimePermissions: () -> Unit
) {
    val status = remember(resumeTick) { app.systemActions.getPermissionStatus() }
    val settings by app.settingsRepository.settings.collectAsState()

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SettingsCard {
                Text("🛡️ 隐私与安全承诺", color = AuraMint, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "本版本已彻底移除“系统无障碍服务”声明与权限，绝不监听其他 App 界面操作。读屏总结仅通过 Android 官方默认数字助理机制在主动唤起时安全触发。",
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            }
        }

        item {
            TakeoverStatusCard(
                title = "1. 接管原手机桌面（默认主屏幕）",
                desc = "设为默认桌面后，按 Home 键直接回灵枢桌面，同时绝大多数国产系统将自动消除“灵枢桌面想要打开xxx”的拦截提示！",
                active = status.isDefaultLauncher,
                actionLabel = if (status.isDefaultLauncher) "已设为默认桌面" else "立即接管桌面",
                onAction = onRequestDefaultHome
            )
        }

        item {
            TakeoverStatusCard(
                title = "2. 电池无限制与防杀后台（解决退回桌面慢）",
                desc = "将灵枢桌面设为「无限制/允许自启动」，可防止进入其他 App 后系统冻结灵枢进程，大幅加快退出软件返回桌面的速度。",
                active = status.isBatteryUnrestricted,
                actionLabel = if (status.isBatteryUnrestricted) "已关闭省电限制" else "去设置无限制",
                onAction = { app.systemActions.openBatteryOptimizationSettings() }
            )
        }

        item {
            TakeoverStatusCard(
                title = "3. 消除“想要打开xxx”弹窗（国产 ROM 补充）",
                desc = "如小米澎湃 OS / OPPO / vivo 仍有极少数拦截提示，点击进入本应用详情 → 权限管理 → 开启「允许关联启动 / 后台弹出界面」即可彻底告别弹窗。",
                active = status.isDefaultLauncher,
                actionLabel = "打开灵枢应用权限详情",
                onAction = { app.systemActions.openSelfAppDetails() }
            )
        }

        item {
            TakeoverStatusCard(
                title = "4. 默认数字助理设置（灵枢 / Gemini / 千问 / Muse）",
                desc = "你可以选择灵枢接管系统助理，也可以保持 Gemini / 千问 / Muse 为系统默认助理并在「AI 助手中心」切换联动。",
                active = status.isDefaultAssistant,
                actionLabel = "打开默认数字助理设置",
                onAction = { app.systemActions.openDefaultAssistantSettings() }
            )
        }

        item {
            TakeoverStatusCard(
                title = "4. 通知使用权（图标角标 + AI 通知摘要）",
                desc = "实时显示未读消息角标，支持让 AI 一键总结今日未读通知。",
                active = status.isNotificationAccessEnabled,
                actionLabel = if (status.isNotificationAccessEnabled) "已开启" else "前往授权",
                onAction = { app.systemActions.openNotificationListenerSettings() }
            )
        }

        item {
            TakeoverStatusCard(
                title = "5. 应用使用情况权限（AI 排序依据）",
                desc = "用于识别你的高频常用 App，让首屏只放最重要应用且自动优化排序。",
                active = status.hasUsageStatsAccess,
                actionLabel = if (status.hasUsageStatsAccess) "已授权" else "前往授权",
                onAction = { app.systemActions.openUsageAccessSettings() }
            )
        }

        item {
            TakeoverStatusCard(
                title = "6. 麦克风、通讯录与修改系统亮度权限",
                desc = "用于语音对话、语音查联系人拨号以及 AI 调节屏幕亮度。",
                active = status.hasRecordAudio && status.hasReadContacts,
                actionLabel = if (status.hasRecordAudio && status.hasReadContacts) "基础权限已齐" else "一键申请权限",
                onAction = onRequestRuntimePermissions
            )
        }

        item {
            SettingsCard {
                SwitchRow(
                    title = "敏感操作二次确认",
                    subtitle = "AI 执行直接拨打电话等操作前弹窗确认",
                    checked = settings.confirmSensitiveAiActions,
                    onCheckedChange = { v -> app.settingsRepository.updateSettings { it.copy(confirmSensitiveAiActions = v) } }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeepSeekAiConfigScreen(
    app: AuraApplication,
    onImportLayoutFile: () -> Unit = {},
    onExportLayoutFile: () -> Unit = {},
    onCopyToClipboard: (String, String) -> Unit = { _, _ -> },
    onReadClipboard: () -> String = { "" },
    onShowToast: (String) -> Unit
) {
    val config by app.settingsRepository.aiConfig.collectAsState()
    val settings by app.settingsRepository.settings.collectAsState()
    val scope = rememberCoroutineScope()

    var apiKey by remember(config.apiKey) { mutableStateOf(config.apiKey) }
    var showKey by remember { mutableStateOf(false) }
    var baseUrl by remember(config.baseUrl) { mutableStateOf(config.baseUrl) }
    var model by remember(config.model) { mutableStateOf(config.model) }
    var freeModel by remember(config.freeModel) { mutableStateOf(config.freeModel) }
    var thinkingDepth by remember(config.thinkingDepth) { mutableStateOf(config.thinkingDepth) }
    var systemPromptExtra by remember(config.systemPromptExtra) { mutableStateOf(config.systemPromptExtra) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }

    var freeModels by remember { mutableStateOf<List<RemoteModelInfo>>(DeepSeekClient.defaultFreeModels()) }
    var loadingFreeModels by remember { mutableStateOf(false) }
    var freeRefreshTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(freeRefreshTick) {
        loadingFreeModels = true
        app.deepSeekClient.fetchFreeModels().onSuccess { list ->
            freeModels = list
        }
        loadingFreeModels = false
    }

    val installedAssistants = remember { app.systemActions.getInstalledExternalAssistants() }
    val currentSysAssistLabel = remember { app.systemActions.getCurrentSystemAssistantLabel() }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 0. Assistant Mode Switcher (Built-in DeepSeek vs System Digital Assistant Gemini/Qwen/Muse vs External AI App!)
        item {
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AuraMint)
                    Spacer(Modifier.width(8.dp))
                    Text("助手引擎切换（支持联动 Gemini / 千问 / Muse）", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "当前系统默认数字助理：$currentSysAssistLabel。切换为系统助理或第三方 AI 后，点桌面语音球/AI 胶囊可直接唤起它们（注：桌面图标智能整理仍由灵枢本地/API 引擎安全完成）。",
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Spacer(Modifier.height(10.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistantMode.entries.forEach { mode ->
                        val selected = config.assistantMode == mode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) Color(0xFF192F54) else Color(0xFF0E1526))
                                .border(
                                    width = if (selected) 1.4.dp else 0.7.dp,
                                    color = if (selected) AuraCyan else Color.White.copy(alpha = 0.1f),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    app.settingsRepository.updateAiConfig { it.copy(assistantMode = mode) }
                                    onShowToast("已切换至：${mode.displayName}")
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mode.displayName, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(2.dp))
                                Text(mode.subtitle, color = Color.White.copy(alpha = 0.65f), fontSize = 11.5.sp, lineHeight = 16.sp)
                            }
                            if (selected) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AuraCyan, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }

                if (config.assistantMode == AssistantMode.SYSTEM_ASSISTANT) {
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { app.systemActions.openDefaultAssistantSettings() },
                            modifier = Modifier.weight(1f)
                        ) { Text("选系统助理", color = AuraCyan, fontSize = 12.5.sp) }
                        Button(
                            onClick = {
                                val (_, msg) = app.systemActions.launchSystemDefaultAssistant()
                                onShowToast(msg)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AuraBlue),
                            modifier = Modifier.weight(1f)
                        ) { Text("立即测试唤起", fontSize = 12.5.sp) }
                    }
                }

                if (config.assistantMode == AssistantMode.EXTERNAL_APP) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "已扫描到手机里的 AI 助手 (${installedAssistants.size})：",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    if (installedAssistants.isEmpty()) {
                        Text("未检测到常见第三方 AI 助手，请先安装 Gemini / 千问 / Muse / 豆包等。", color = AuraAmber, fontSize = 12.sp)
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            installedAssistants.forEach { ext ->
                                QuickChip(
                                    label = ext.label + if (ext.isVoiceService) " · 语音" else "",
                                    selected = config.externalAssistantPackage == ext.packageName
                                ) {
                                    app.settingsRepository.updateAiConfig {
                                        it.copy(
                                            assistantMode = AssistantMode.EXTERNAL_APP,
                                            externalAssistantPackage = ext.packageName,
                                            externalAssistantLabel = ext.label
                                        )
                                    }
                                    onShowToast("已绑定外部助手：${ext.label}")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 0.5 External AI Control Bridge (solves Muse / Gemini / Qwen "操作不了灵枢内部布局"!)
        item {
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Security, contentDescription = null, tint = AuraCyan)
                    Spacer(Modifier.width(8.dp))
                    Text("第三方 AI 接管接口（Muse / Gemini / 千问）", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "已开放 3 种安全标准入口，零无障碍权限即可让 Muse 等第三方 AI 直接帮灵枢整理桌面：\n" +
                        "① 深链接口：lingshu://layout?json=... 或 ?b64=...、lingshu://action?cmd=...\n" +
                        "② JSON 导入/导出：支持文件或剪贴板导入（自动识别 Markdown 代码块）\n" +
                        "③ Android Direct Actions：apply_layout / organize_desktop / get_installed_apps / undo_layout",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 11.5.sp,
                    lineHeight = 16.5.sp
                )
                Spacer(Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            val prompt = ExternalAiBridge.buildMuseIntegrationPrompt(
                                apps = app.appRepository.apps.value,
                                grid = settings.grid,
                                includeAppList = true
                            )
                            onCopyToClipboard("LingShuMuseGuide", prompt)
                            onShowToast("已复制对接协议 + 应用清单，直接发给 Muse 即可！")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AuraBlue),
                        modifier = Modifier.weight(1f)
                    ) { Text("复制给 Muse 的指令", fontSize = 12.sp) }

                    OutlinedButton(
                        onClick = {
                            val appsTxt = ExternalAiBridge.exportInstalledAppsCompact(app.appRepository.apps.value)
                            onCopyToClipboard("LingShuApps", appsTxt)
                            onShowToast("已复制 ${app.appRepository.apps.value.size} 个应用包名清单")
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("复制应用清单", color = AuraCyan, fontSize = 12.sp) }
                }

                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onImportLayoutFile,
                        modifier = Modifier.weight(1f)
                    ) { Text("导入 JSON 文件", color = AuraMint, fontSize = 12.sp) }

                    OutlinedButton(
                        onClick = onExportLayoutFile,
                        modifier = Modifier.weight(1f)
                    ) { Text("导出 JSON 文件", color = Color.White, fontSize = 12.sp) }
                }

                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        val clip = onReadClipboard()
                        if (clip.isBlank()) {
                            onShowToast("剪贴板为空，请先复制 Muse 生成的 JSON")
                        } else {
                            ExternalAiBridge.buildPreview(
                                rawJson = clip,
                                sourceLabel = "剪贴板外部 AI 布局",
                                installedApps = app.appRepository.apps.value,
                                grid = settings.grid,
                                existingLayout = app.desktopRepository.layout.value,
                                showClockHeader = settings.showClockHeader,
                                organizer = app.desktopOrganizer
                            ).fold(
                                onSuccess = { preview ->
                                    app.desktopOrganizer.applyPreview(preview)
                                    onShowToast("已应用布局：${preview.totalPages} 页 · ${preview.folderCount} 个文件夹（首页组件已保留并备份）")
                                },
                                onFailure = { err ->
                                    onShowToast("导入失败：${err.message}")
                                }
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, tint = AuraCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("从剪贴板一键应用 AI 布局 JSON", color = AuraCyan, fontSize = 12.5.sp)
                }

                Spacer(Modifier.height(8.dp))
                SwitchRow(
                    title = "允许外部深链免确认直接应用布局",
                    subtitle = "默认关闭（弹窗确认更安全）；开启后 Muse 调用 lingshu://layout 可立即生效，仍保留首页组件并自动备份快照",
                    checked = settings.autoApplyExternalLayout,
                    onCheckedChange = { v ->
                        app.settingsRepository.updateSettings { it.copy(autoApplyExternalLayout = v) }
                    }
                )
            }
        }

        // 1. Primary Built-in Free Model Pool (dsh-our-free-model Kilo public free pool — zero API key!)
        item {
            SettingsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AuraCyan)
                        Spacer(Modifier.width(8.dp))
                        Text("灵枢内置模型来源", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                    }
                    if (config.isUsingFreePool) {
                        IconButton(
                            onClick = { freeRefreshTick++ },
                            modifier = Modifier.size(34.dp)
                        ) {
                            if (loadingFreeModels) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AuraCyan)
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = "刷新免费模型", tint = AuraCyan, modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    AiProviderMode.entries.forEach { pm ->
                        val active = config.providerMode == pm
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (active) Color(0xFF19325A) else Color(0xFF0E1526))
                                .border(
                                    width = if (active) 1.4.dp else 0.7.dp,
                                    color = if (active) AuraCyan else Color.White.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    app.settingsRepository.updateAiConfig { it.copy(providerMode = pm) }
                                    onShowToast("已切换至：${pm.displayName}")
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (pm == AiProviderMode.BUILTIN_FREE) "免费免 Key 池" else "自定义 API",
                                color = if (active) AuraCyan else Color.White.copy(alpha = 0.8f),
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (config.isUsingFreePool) {
                    Text(
                        "已固化来自 dsh-our-free-model 的 Kilo 公共免费池（开箱即用、无需 API Key，默认最高思考）。注：OpenCode 免密通道的 deepseek-v4.1-flash-free 受官方客户端校验与 429 限流限制，本版不伪造指纹；如需官方 DeepSeek 可切至「自定义 API」。",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "⚠️ 隐私提示：免费公共池上游可能记录对话用于改进服务，请勿发送密码、密钥或敏感个人信息。",
                        color = AuraAmber,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                    Spacer(Modifier.height(10.dp))

                    Text("选择免费模型（共 ${freeModels.size} 个）：", color = Color.White.copy(alpha = 0.85f), fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        freeModels.take(12).forEach { m ->
                            val isSel = freeModel == m.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSel) Color(0xFF193055) else Color(0xFF0E1526))
                                    .border(
                                        width = if (isSel) 1.2.dp else 0.6.dp,
                                        color = if (isSel) AuraCyan else Color.White.copy(alpha = 0.1f),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        freeModel = m.id
                                        app.settingsRepository.updateAiConfig {
                                            it.copy(providerMode = AiProviderMode.BUILTIN_FREE, freeModel = m.id)
                                        }
                                        onShowToast("已切换免费模型：${m.id}")
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.id, color = Color.White, fontSize = 13.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium)
                                    if (m.tag.isNotBlank()) {
                                        Text(m.tag, color = AuraMint, fontSize = 10.5.sp)
                                    }
                                }
                                if (isSel) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AuraCyan, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Text("默认思考深度（当前：${thinkingDepth.displayName}）：", color = Color.White.copy(alpha = 0.85f), fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ThinkingDepth.entries.forEach { d ->
                            QuickChip(d.shortBadge + " · " + d.displayName.take(4), selected = thinkingDepth == d) {
                                thinkingDepth = d
                                app.settingsRepository.updateAiConfig { it.copy(thinkingDepth = d) }
                                onShowToast("思考深度已切换：${d.displayName}")
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            enabled = !testing,
                            onClick = {
                                val candidate = config.copy(
                                    providerMode = AiProviderMode.BUILTIN_FREE,
                                    freeModel = freeModel,
                                    thinkingDepth = thinkingDepth
                                )
                                testing = true
                                testResult = null
                                scope.launch {
                                    val res = app.deepSeekClient.testConnection(candidate)
                                    testResult = res.fold(
                                        onSuccess = { "✅ $it" },
                                        onFailure = { "❌ ${it.message}" }
                                    )
                                    testing = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (testing) CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            else Text("测试免费模型连通性", color = AuraCyan)
                        }
                    }
                    if (!testResult.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(testResult.orEmpty(), color = Color.White.copy(alpha = 0.9f), fontSize = 12.5.sp)
                    }
                } else {
                    Text(
                        "输入并保存自定义 DeepSeek / OpenAI 兼容 API Key 后立即生效。密钥通过系统 Keystore 加密仅存在你本机。",
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(12.dp))

                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("DeepSeek / OpenAI API Key (sk-...)") },
                        singleLine = true,
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showKey = !showKey }) {
                                Icon(if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "显示密钥")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text("API Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        QuickChip("DeepSeek 官方") { baseUrl = "https://api.deepseek.com" }
                        QuickChip("通义千问") { baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1" }
                        QuickChip("Gemini") { baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai/" }
                        QuickChip("硅基流动") { baseUrl = "https://api.siliconflow.cn/v1" }
                        QuickChip("OpenRouter") { baseUrl = "https://openrouter.ai/api/v1" }
                    }

                    Spacer(Modifier.height(10.dp))
                    DeepSeekModelAndThinkingSection(
                        deepSeekClient = app.deepSeekClient,
                        baseUrl = baseUrl,
                        apiKey = apiKey,
                        selectedModel = model,
                        onModelSelected = { model = it },
                        thinkingDepth = thinkingDepth,
                        onThinkingDepthSelected = { thinkingDepth = it }
                    )

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = systemPromptExtra,
                        onValueChange = { systemPromptExtra = it },
                        label = { Text("自定义人设 / 回复风格偏好（可选）") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                app.settingsRepository.updateAiConfig {
                                    it.copy(
                                        providerMode = AiProviderMode.CUSTOM_API,
                                        apiKey = apiKey.trim(),
                                        baseUrl = baseUrl.trim().ifBlank { "https://api.deepseek.com" },
                                        model = model.trim().ifBlank { "deepseek-chat" },
                                        thinkingDepth = thinkingDepth,
                                        systemPromptExtra = systemPromptExtra.trim()
                                    )
                                }
                                onShowToast("自定义 API 配置已保存（$model · ${thinkingDepth.displayName}）")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AuraBlue),
                            modifier = Modifier.weight(1f)
                        ) { Text("保存配置") }

                        OutlinedButton(
                            enabled = !testing,
                            onClick = {
                                val candidate = config.copy(
                                    providerMode = AiProviderMode.CUSTOM_API,
                                    apiKey = apiKey.trim(),
                                    baseUrl = baseUrl.trim().ifBlank { "https://api.deepseek.com" },
                                    model = model.trim().ifBlank { "deepseek-chat" },
                                    thinkingDepth = thinkingDepth
                                )
                                testing = true
                                testResult = null
                                scope.launch {
                                    val res = app.deepSeekClient.testConnection(candidate)
                                    testResult = res.fold(
                                        onSuccess = { "✅ $it" },
                                        onFailure = { "❌ ${it.message}" }
                                    )
                                    testing = false
                                }
                            }
                        ) {
                            if (testing) CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            else Text("测试连接", color = AuraCyan)
                        }
                    }

                    if (!testResult.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(testResult.orEmpty(), color = Color.White.copy(alpha = 0.9f), fontSize = 12.5.sp)
                    }
                }
            }
        }

        item {
            SettingsCard {
                Text("语音交互行为", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                SwitchRow("语音自动播报回答 (TTS)", "语音提问后自动朗读 AI 回答", config.enableTts) { v ->
                    app.settingsRepository.updateAiConfig { it.copy(enableTts = v) }
                }
                SwitchRow("连续语音对话模式", "AI 播报结束后自动重新打开麦克风", config.continuousConversation) { v ->
                    app.settingsRepository.updateAiConfig { it.copy(continuousConversation = v) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FramesWallpapersEffectsScreen(
    app: AuraApplication,
    onPickGalleryWallpaper: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val settings by app.settingsRepository.settings.collectAsState()
    val iconPacks by app.iconPackManager.availableIconPacks.collectAsState()
    val grid = settings.grid
    val scope = rememberCoroutineScope()
    var applyingSystemWallpaper by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. Flashy App Icon Frames Gallery (Live Animated Previews!)
        item {
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color(0xFFFF7EB6))
                    Spacer(Modifier.width(8.dp))
                    Text("炫酷 App 图标外框（10 款实时动态预览）", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))

                val frames = IconFrameStyle.entries
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    frames.chunked(2).forEach { rowFrames ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            rowFrames.forEach { frame ->
                                val selected = grid.iconFrame == frame
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(if (selected) Color(0xFF1A2D4F) else Color(0xFF0E1526))
                                        .border(
                                            width = if (selected) 1.5.dp else 0.8.dp,
                                            color = if (selected) AuraCyan else Color.White.copy(alpha = 0.1f),
                                            shape = RoundedCornerShape(18.dp)
                                        )
                                        .clickable {
                                            app.settingsRepository.updateSettings {
                                                it.copy(grid = it.grid.copy(iconFrame = frame))
                                            }
                                        }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FramedIconSurface(
                                        iconSize = 36.dp,
                                        iconShape = grid.iconShape,
                                        frameStyle = frame,
                                        animate = false
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Brush.linearGradient(listOf(AuraBlue, AuraViolet))),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Apps, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(frame.displayName, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                        Text(frame.tag, color = if (selected) AuraCyan else Color.White.copy(alpha = 0.55f), fontSize = 10.5.sp)
                                    }
                                }
                            }
                            if (rowFrames.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // 2. Desktop & Full-System Wallpaper Studio
        item {
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Wallpaper, contentDescription = null, tint = AuraCyan)
                    Spacer(Modifier.width(8.dp))
                    Text("手机桌面动态壁纸与系统壁纸工坊", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "选择内置动态流光壁纸或相册图片；也可以一键写入整个手机的系统主屏与锁屏壁纸！",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(12.dp))

                val presets = WallpaperPreset.entries.filter { it != WallpaperPreset.CUSTOM_IMAGE }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    presets.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            pair.forEach { preset ->
                                val selected = settings.wallpaperPreset == preset
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(86.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(Color(0xFF0E1526))
                                        .border(
                                            width = if (selected) 2.dp else 0.8.dp,
                                            color = if (selected) AuraCyan else Color.White.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(18.dp)
                                        )
                                        .clickable {
                                            app.settingsRepository.updateSettings { it.copy(wallpaperPreset = preset) }
                                        }
                                ) {
                                    if (preset != WallpaperPreset.SYSTEM_WALLPAPER) {
                                        DesktopLiveWallpaperLayer(
                                            preset = preset,
                                            customImagePath = null,
                                            animate = false,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xBB050914))))
                                            .padding(10.dp),
                                        contentAlignment = Alignment.BottomStart
                                    ) {
                                        Column {
                                            Text(preset.displayName, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                            Text(preset.subtitle, color = Color.White.copy(alpha = 0.72f), fontSize = 10.sp, maxLines = 1)
                                        }
                                    }
                                    if (selected) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = AuraCyan,
                                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp)
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onPickGalleryWallpaper,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, tint = AuraCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("相册选壁纸", color = AuraCyan, fontSize = 12.5.sp)
                    }

                    Button(
                        enabled = !applyingSystemWallpaper && settings.wallpaperPreset != WallpaperPreset.SYSTEM_WALLPAPER,
                        onClick = {
                            applyingSystemWallpaper = true
                            scope.launch {
                                val msg = withContext(Dispatchers.IO) {
                                    val bmp = if (settings.wallpaperPreset == WallpaperPreset.CUSTOM_IMAGE && !settings.customWallpaperPath.isNullOrBlank()) {
                                        BitmapFactory.decodeFile(File(settings.customWallpaperPath!!).absolutePath)
                                    } else {
                                        WallpaperBitmapRenderer.renderPresetToBitmap(settings.wallpaperPreset)
                                    }
                                    if (bmp != null) {
                                        val (_, res) = app.systemActions.applyBitmapToSystemWallpaper(bmp)
                                        bmp.recycle()
                                        res
                                    } else "无法生成壁纸图片"
                                }
                                applyingSystemWallpaper = false
                                onShowToast(msg)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AuraBlue),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (applyingSystemWallpaper) "应用中..." else "设为系统壁纸", fontSize = 12.5.sp)
                    }
                }
            }
        }

        // 3. Animations & Interactive Effects
        item {
            SettingsCard {
                Text("炫酷交互动效与翻页特效", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text("多页滑动翻页效果", color = Color.White.copy(alpha = 0.78f), fontSize = 12.5.sp)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PageTransitionStyle.entries.forEach { st ->
                        QuickChip(st.displayName, selected = settings.pageTransition == st) {
                            app.settingsRepository.updateSettings { it.copy(pageTransition = st) }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                SwitchRow("点击星光粒子与波纹扩散", "点击图标或桌面空白处绽放流光波纹粒子", settings.enableTouchParticles) { v ->
                    app.settingsRepository.updateSettings { it.copy(enableTouchParticles = v) }
                }
                SwitchRow("桌面悬浮氛围星尘", "柔光微粒在壁纸前景缓缓漂浮", settings.enableAmbientParticles) { v ->
                    app.settingsRepository.updateSettings { it.copy(enableAmbientParticles = v) }
                }
                SwitchRow("壁纸滑动视差联动", "切换桌面页时壁纸产生景深位移", settings.wallpaperParallax) { v ->
                    app.settingsRepository.updateSettings { it.copy(wallpaperParallax = v) }
                }
            }
        }

        // 4. Grid, Shape & Icon Packs
        item {
            SettingsCard {
                Text("网格密度、图标形状与第三方图标包", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))

                Text("网格：${grid.columns} 列 × ${grid.rows} 行  |  图标：${grid.iconSizeDp} dp", color = Color.White.copy(alpha = 0.85f), fontSize = 12.5.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                    listOf(4, 5, 6).forEach { col ->
                        QuickChip("${col}列", selected = grid.columns == col) {
                            app.settingsRepository.updateSettings { it.copy(grid = it.grid.copy(columns = col)) }
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    listOf(5, 6, 7).forEach { row ->
                        QuickChip("${row}行", selected = grid.rows == row) {
                            app.settingsRepository.updateSettings { it.copy(grid = it.grid.copy(rows = row)) }
                        }
                    }
                }

                Slider(
                    value = grid.iconSizeDp.toFloat(),
                    onValueChange = { v -> app.settingsRepository.updateSettings { it.copy(grid = it.grid.copy(iconSizeDp = v.toInt())) } },
                    valueRange = 44f..64f
                )

                Text("图标形状", color = Color.White.copy(alpha = 0.85f), fontSize = 12.5.sp)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconShape.entries.forEach { shape ->
                        QuickChip(shape.displayName, selected = grid.iconShape == shape) {
                            app.settingsRepository.updateSettings { it.copy(grid = it.grid.copy(iconShape = shape)) }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text("第三方图标包（已发现 ${iconPacks.size} 个）", color = Color.White.copy(alpha = 0.85f), fontSize = 12.5.sp)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    QuickChip("系统默认", selected = settings.iconPackPackage == null) {
                        app.settingsRepository.updateSettings { it.copy(iconPackPackage = null) }
                    }
                    iconPacks.forEach { pack ->
                        QuickChip(pack.label, selected = settings.iconPackPackage == pack.packageName) {
                            app.settingsRepository.updateSettings { it.copy(iconPackPackage = pack.packageName) }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                SwitchRow("显示图标名称", "关闭后呈现极简无字图标", grid.showLabels) { v ->
                    app.settingsRepository.updateSettings { it.copy(grid = it.grid.copy(showLabels = v)) }
                }
                SwitchRow("首页顶部时钟、闹钟与状态卡片", "永久固定在首屏上方，AI 整理绝不会清除或遮挡", settings.showClockHeader) { v ->
                    app.settingsRepository.updateSettings { it.copy(showClockHeader = v) }
                }
                SwitchRow("显示底部悬浮 AI 胶囊", "包含搜索、一键整理与语音球", settings.showAiCapsule) { v ->
                    app.settingsRepository.updateSettings { it.copy(showAiCapsule = v) }
                }
                SwitchRow("显示图标未读角标", "实时同步通知监听服务", settings.showNotificationBadges) { v ->
                    app.settingsRepository.updateSettings { it.copy(showNotificationBadges = v) }
                }

                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        val airy = app.desktopRepository.buildAiryDefaultLayout(app.appRepository.apps.value, grid)
                        app.desktopRepository.setLayout(airy, createSnapshotLabel = "重置清爽首屏前备份")
                        onShowToast("已重置为清爽旗舰首屏（仅放高频重要 App，旧布局已自动快照备份）")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("一键重置为“清爽不拥挤”推荐首屏", color = AuraCyan)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GesturesPrivacyUpdateScreen(
    app: AuraApplication,
    onCopyToClipboard: (String, String) -> Unit,
    onReadClipboard: () -> String,
    onShowToast: (String) -> Unit
) {
    val settings by app.settingsRepository.settings.collectAsState()
    val snapshots by app.desktopRepository.snapshots.collectAsState()
    val updateState by app.gitHubUpdater.state.collectAsState()
    val scope = rememberCoroutineScope()

    var pinDraft by remember { mutableStateOf("") }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. Hardcoded Automatic Update Status Card (no external config exposed!)
        item {
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, tint = AuraMint)
                    Spacer(Modifier.width(8.dp))
                    Text("软件版本与自动更新", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "当前版本：灵枢桌面 v${BuildConfig.VERSION_NAME}。已内置自动更新通道，后续有新版本发布时将在桌面自动弹出更新提醒，无需手动配置。",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 12.sp,
                    lineHeight = 17.5.sp
                )
                Spacer(Modifier.height(10.dp))

                Button(
                    enabled = updateState !is UpdateUiState.Checking && updateState !is UpdateUiState.Downloading,
                    onClick = {
                        scope.launch { app.gitHubUpdater.checkForUpdates(silent = false) }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AuraBlue),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("立即检查更新") }

                Spacer(Modifier.height(10.dp))
                when (val st = updateState) {
                    UpdateUiState.Idle -> Unit
                    UpdateUiState.Checking -> {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AuraCyan)
                            Text("正在检查最新版本...", color = Color.White.copy(alpha = 0.8f), fontSize = 12.5.sp)
                        }
                    }
                    is UpdateUiState.UpToDate -> {
                        Text("✅ 当前已是最新版本 (v${st.currentVersion})", color = AuraMint, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                    is UpdateUiState.Available -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF10243C))
                                .padding(12.dp)
                        ) {
                            Text("🎉 发现新版本：${st.release.tagName} (${st.release.title})", color = AuraCyan, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(4.dp))
                            Text(st.release.changelog.take(300), color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    scope.launch { app.gitHubUpdater.downloadAndInstall(st.release) }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AuraMint, contentColor = Color(0xFF061A18)),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("立即下载并安装", fontWeight = FontWeight.Bold) }
                        }
                    }
                    is UpdateUiState.Downloading -> {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text("正在下载 ${st.release.apkFileName} (${(st.progress * 100).toInt()}%)", color = AuraCyan, fontSize = 12.5.sp)
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { st.progress },
                                color = AuraCyan,
                                modifier = Modifier.fillMaxWidth().clip(CircleShape)
                            )
                        }
                    }
                    is UpdateUiState.ReadyToInstall -> {
                        Button(
                            onClick = { app.gitHubUpdater.launchApkInstaller(st.apkFile) },
                            colors = ButtonDefaults.buttonColors(containerColor = AuraMint, contentColor = Color(0xFF061A18)),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("下载完成 · 点击立即安装 ${st.release.tagName}", fontWeight = FontWeight.Bold) }
                    }
                    is UpdateUiState.Error -> {
                        Text("⚠️ ${st.message}", color = AuraCoral, fontSize = 12.5.sp)
                    }
                }
            }
        }

        // 2. Gestures & Native Swipe-Up Search
        item {
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = AuraCyan)
                    Spacer(Modifier.width(8.dp))
                    Text("桌面手势与上滑搜索", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(8.dp))
                SwitchRow("上滑抽屉时自动弹出搜索键盘", "模拟系统原生全局搜 App 手感，上滑立即打字搜索", settings.autoFocusDrawerSearch) { v ->
                    app.settingsRepository.updateSettings { it.copy(autoFocusDrawerSearch = v) }
                }
                Spacer(Modifier.height(8.dp))
                GesturePickerRow("桌面上滑手势", settings.swipeUpAction) { act ->
                    app.settingsRepository.updateSettings { it.copy(swipeUpAction = act) }
                }
                Spacer(Modifier.height(8.dp))
                GesturePickerRow("桌面下滑手势", settings.swipeDownAction) { act ->
                    app.settingsRepository.updateSettings { it.copy(swipeDownAction = act) }
                }
                Spacer(Modifier.height(8.dp))
                GesturePickerRow("双击桌面空白处", settings.doubleTapAction) { act ->
                    app.settingsRepository.updateSettings { it.copy(doubleTapAction = act) }
                }
            }
        }

        // 3. Privacy Space Lock
        item {
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Security, contentDescription = null, tint = AuraCyan)
                    Spacer(Modifier.width(8.dp))
                    Text("隐私空间保护", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(8.dp))
                SwitchRow("指纹 / 面容解锁隐私空间", "优先调用系统生物识别验证", settings.useBiometricForPrivacy) { v ->
                    app.settingsRepository.updateSettings { it.copy(useBiometricForPrivacy = v) }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pinDraft,
                        onValueChange = { pinDraft = it.take(12) },
                        label = { Text(if (settings.privacyPinHash == null) "设置备用隐私密码" else "更新备用密码（已设置）") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        if (pinDraft.length < 4) onShowToast("密码至少 4 位")
                        else {
                            app.settingsRepository.setPrivacyPin(pinDraft)
                            pinDraft = ""
                            onShowToast("隐私密码已保存")
                        }
                    }) { Text("保存") }
                }
            }
        }

        // 4. Layout Backup & Snapshots
        item {
            SettingsCard {
                Text("桌面布局备份与快照回滚", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { onCopyToClipboard("AuraLauncherLayout", app.desktopRepository.exportLayoutJson()) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("导出 JSON")
                    }
                    OutlinedButton(
                        onClick = {
                            val clip = onReadClipboard()
                            if (clip.isBlank()) onShowToast("剪贴板为空")
                            else ExternalAiBridge.buildPreview(
                                rawJson = clip,
                                sourceLabel = "剪贴板布局导入",
                                installedApps = app.appRepository.apps.value,
                                grid = settings.grid,
                                existingLayout = app.desktopRepository.layout.value,
                                showClockHeader = settings.showClockHeader,
                                organizer = app.desktopOrganizer
                            ).fold(
                                onSuccess = { preview ->
                                    app.desktopOrganizer.applyPreview(preview)
                                    onShowToast("导入布局成功！（${preview.totalPages} 页 · ${preview.folderCount} 个文件夹）")
                                },
                                onFailure = { onShowToast("导入失败：${it.message}") }
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = null, tint = AuraCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("剪贴板导入", color = AuraCyan)
                    }
                }
            }
        }

        if (snapshots.isNotEmpty()) {
            item {
                Text("历史快照列表 (${snapshots.size})", color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
            }
            items(snapshots, key = { it.id }) { snap ->
                val dateStr = remember(snap.timestamp) {
                    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(snap.timestamp))
                }
                SettingsCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(snap.label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("$dateStr · ${snap.layout.pages.size} 页", color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = {
                            if (app.desktopRepository.restoreSnapshot(snap.id)) {
                                onShowToast("已恢复：${snap.label}")
                            }
                        }) {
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

@Composable
private fun TakeoverStatusCard(
    title: String,
    desc: String,
    active: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    SettingsCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (active) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = if (active) AuraMint else AuraAmber,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(6.dp))
        Text(desc, color = Color.White.copy(alpha = 0.68f), fontSize = 12.5.sp, lineHeight = 18.sp)
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onAction,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (active) Color(0xFF1F3834) else AuraBlue,
                contentColor = if (active) AuraMint else Color.White
            )
        ) { Text(actionLabel, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(AuraCardBg)
            .border(0.8.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(22.dp))
            .padding(16.dp)
    ) { content() }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = Color.White, fontSize = 14.sp)
            Text(subtitle, color = Color.White.copy(alpha = 0.58f), fontSize = 11.5.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GesturePickerRow(
    title: String,
    current: SwipeAction,
    onSelect: (SwipeAction) -> Unit
) {
    Text(title, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
    Spacer(Modifier.height(6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SwipeAction.entries.forEach { act ->
            QuickChip(act.displayName, selected = current == act) { onSelect(act) }
        }
    }
}

@Composable
private fun QuickChip(
    label: String,
    selected: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) AuraCyan else Color(0xFF1F2A44))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected) Color(0xFF061626) else Color.White.copy(alpha = 0.88f),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}
