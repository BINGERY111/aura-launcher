package com.auralauncher.ai.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class IconShape(val displayName: String) {
    SQUIRCLE("超椭圆"),
    ROUNDED("圆角矩形"),
    CIRCLE("正圆形"),
    TEARDROP("水滴形")
}

@Serializable
enum class IconFrameStyle(val displayName: String, val tag: String) {
    NONE("简约无框", "原生"),
    GLASS_FROST("冰晶玻璃", "质感"),
    NEON_CYBER("赛博流光", "动态"),
    AURORA_GLOW("极光幻彩", "动态"),
    RAINBOW_PRISM("棱镜彩虹", "动态"),
    GOLD_LUXURY("黑金奢华", "金属"),
    SAKURA_DREAM("樱花粉梦", "梦幻"),
    MECHA_TECH("机甲准星", "科幻"),
    PIXEL_ARCADE("像素电玩", "复古"),
    STARLIGHT_RING("星耀光环", "星尘")
}

@Serializable
enum class PageTransitionStyle(val displayName: String) {
    DEPTH_3D("3D 景深悬浮"),
    CUBE_3D("炫酷魔方旋转"),
    ZOOM_PARALLAX("缩放视差"),
    SMOOTH_SLIDE("经典丝滑")
}

@Serializable
enum class WallpaperPreset(val displayName: String, val subtitle: String) {
    SYSTEM_WALLPAPER("跟随系统壁纸", "透传手机原生壁纸"),
    AURORA_BOREALIS("深空极光", "动态流体极光特效"),
    CYBER_NEON("赛博霓虹", "动态光网与脉冲光柱"),
    STARLIGHT_NEBULA("星海星云", "动态漫游星尘宇宙"),
    SUNSET_GOLD("熔金晚霞", "暖色日落氛围渐变"),
    LIQUID_OCEAN("液态海蓝", "深海琉璃波纹光影"),
    SAKURA_DREAM("樱落粉雾", "浪漫漂浮樱花光斑"),
    OBSIDIAN_MINIMAL("曜石暗夜", "高级极简碳纤维暗调"),
    CUSTOM_IMAGE("相册自选壁纸", "使用本地自定义图片")
}

@Serializable
enum class SwipeAction(val displayName: String) {
    NONE("无操作"),
    APP_DRAWER("搜索与应用抽屉"),
    SEARCH("快速搜索"),
    AI_VOICE("唤起灵枢 AI"),
    FLASHLIGHT("开关手电筒"),
    SETTINGS("桌面设置")
}

@Immutable
@Serializable
data class GridConfig(
    val columns: Int = 5,
    val rows: Int = 6,
    val dockSize: Int = 5,
    val iconSizeDp: Int = 54,
    val showLabels: Boolean = true,
    val iconShape: IconShape = IconShape.SQUIRCLE,
    val iconFrame: IconFrameStyle = IconFrameStyle.NEON_CYBER
)

@Immutable
@Serializable
sealed interface DesktopItem {
    val id: String
    val col: Int
    val row: Int
    val spanX: Int
    val spanY: Int
}

@Immutable
@Serializable
@SerialName("app")
data class AppGridItem(
    override val id: String,
    val packageName: String,
    val activityName: String = "",
    val customLabel: String? = null,
    override val col: Int,
    override val row: Int,
    override val spanX: Int = 1,
    override val spanY: Int = 1
) : DesktopItem

@Immutable
@Serializable
@SerialName("folder")
data class FolderGridItem(
    override val id: String,
    val name: String,
    val appPackages: List<String>,
    val accentHex: Long = 0xFF63B3FF,
    override val col: Int,
    override val row: Int,
    override val spanX: Int = 1,
    override val spanY: Int = 1
) : DesktopItem

@Immutable
@Serializable
@SerialName("widget")
data class WidgetGridItem(
    override val id: String,
    val appWidgetId: Int,
    val providerComponent: String,
    val label: String = "",
    override val col: Int,
    override val row: Int,
    override val spanX: Int = 4,
    override val spanY: Int = 2
) : DesktopItem

@Immutable
@Serializable
data class DesktopPage(
    val id: String,
    val title: String = "",
    val items: List<DesktopItem> = emptyList()
)

@Immutable
@Serializable
data class DockItem(
    val id: String,
    val packageName: String,
    val activityName: String = ""
)

@Immutable
@Serializable
data class DesktopLayout(
    val version: Int = 2,
    val pages: List<DesktopPage> = listOf(DesktopPage("page_0", "主页")),
    val dock: List<DockItem> = emptyList(),
    val hiddenPackages: Set<String> = emptySet(),
    val updatedAt: Long = 0L
)

@Immutable
@Serializable
data class LayoutSnapshot(
    val id: String,
    val label: String,
    val timestamp: Long,
    val layout: DesktopLayout
)

@Immutable
@Serializable
data class GitHubUpdateConfig(
    val repo: String = "BINGERY111/aura-launcher",
    val mirrorPrefix: String = "https://ghfast.top/",
    val useMirrorForDownload: Boolean = true,
    val autoCheckOnStart: Boolean = true
)

@Immutable
@Serializable
data class LauncherSettings(
    val grid: GridConfig = GridConfig(),
    val iconPackPackage: String? = null,
    val wallpaperPreset: WallpaperPreset = WallpaperPreset.AURORA_BOREALIS,
    val customWallpaperPath: String? = null,
    val pageTransition: PageTransitionStyle = PageTransitionStyle.DEPTH_3D,
    val enableTouchParticles: Boolean = true,
    val enableAmbientParticles: Boolean = true,
    val showAiCapsule: Boolean = true,
    val showClockHeader: Boolean = true,
    val showNotificationBadges: Boolean = true,
    val autoFocusDrawerSearch: Boolean = false,
    val doubleTapAction: SwipeAction = SwipeAction.AI_VOICE,
    val swipeDownAction: SwipeAction = SwipeAction.SEARCH,
    val swipeUpAction: SwipeAction = SwipeAction.APP_DRAWER,
    val wallpaperParallax: Boolean = true,
    val privacyPinHash: String? = null,
    val useBiometricForPrivacy: Boolean = true,
    val confirmSensitiveAiActions: Boolean = true,
    val autoApplyExternalLayout: Boolean = false,
    val updateConfig: GitHubUpdateConfig = GitHubUpdateConfig()
)
