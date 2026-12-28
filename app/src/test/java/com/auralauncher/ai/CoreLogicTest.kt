package com.auralauncher.ai

import com.auralauncher.ai.ai.AiToolRegistry
import com.auralauncher.ai.ai.DeepSeekClient
import com.auralauncher.ai.data.AppClassifier
import com.auralauncher.ai.data.DesktopRepository
import com.auralauncher.ai.data.PinyinMatcher
import com.auralauncher.ai.model.AiConfig
import com.auralauncher.ai.model.AiOrganizePlan
import com.auralauncher.ai.model.AiProviderMode
import com.auralauncher.ai.model.AppCategory
import com.auralauncher.ai.model.AppGridItem
import com.auralauncher.ai.model.AssistantMode
import com.auralauncher.ai.model.DesktopLayout
import com.auralauncher.ai.model.DesktopPage
import com.auralauncher.ai.model.DockItem
import com.auralauncher.ai.model.FolderGridItem
import com.auralauncher.ai.model.GridConfig
import com.auralauncher.ai.model.IconFrameStyle
import com.auralauncher.ai.model.LauncherSettings
import com.auralauncher.ai.model.ThinkingDepth
import com.auralauncher.ai.model.WallpaperPreset
import com.auralauncher.ai.model.WidgetGridItem
import com.auralauncher.ai.system.ExternalAiBridge
import com.auralauncher.ai.system.GitHubUpdater
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.auralauncher.ai.system.ParsedExternalLayout
import com.auralauncher.ai.ui.launcher.mapRootPosToGridCell
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreLogicTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun pinyinMatchesChineseAppsByInitialsAndFullPinyin() {
        val wx = PinyinMatcher.extract("微信")
        assertEquals("weixin", wx.full)
        assertEquals("wx", wx.initials)
        assertTrue(PinyinMatcher.score("wx", "微信", wx.full, wx.initials) >= 800)

        val zfb = PinyinMatcher.extract("支付宝")
        assertEquals("zhifubao", zfb.full)
        assertEquals("zfb", zfb.initials)
        assertTrue(PinyinMatcher.score("zfb", "支付宝", zfb.full, zfb.initials) >= 800)
        assertTrue(PinyinMatcher.score("zhifu", "支付宝", zfb.full, zfb.initials) >= 700)
    }

    @Test
    fun toolRegistryContainsExpectedSafeToolsWithoutAccessibility() {
        val tools = AiToolRegistry.toolsSchema
        assertTrue("Expected at least 24 tools, got ${tools.size}", tools.size >= 24)
        val raw = tools.toString()
        assertTrue("Accessibility ui_automate tool must be removed", !raw.contains("ui_automate"))
        assertTrue("Accessibility system_action tool must be removed", !raw.contains("system_action"))
    }

    @Test
    fun desktopLayoutPolymorphicSerializationRoundTrip() {
        val layout = DesktopLayout(
            version = 2,
            pages = listOf(
                DesktopPage(
                    id = "page_0",
                    title = "主页",
                    items = listOf(
                        AppGridItem("a1", "com.tencent.mm", "", null, 0, 4),
                        FolderGridItem("f1", "效率办公", listOf("com.a", "com.b"), 0xFF63B3FF, 1, 4),
                        WidgetGridItem("w1", 42, "com.clock/.ClockWidget", "时钟", 0, 0, 4, 2)
                    )
                )
            ),
            dock = listOf(DockItem("d1", "com.tencent.mm")),
            hiddenPackages = setOf("com.game.secret")
        )
        val encoded = json.encodeToString(layout)
        val decoded = json.decodeFromString<DesktopLayout>(encoded)
        assertEquals(layout, decoded)
    }

    @Test
    fun settingsWithFramesAndWallpapersSerializeCleanly() {
        val settings = LauncherSettings(
            grid = GridConfig(iconFrame = IconFrameStyle.RAINBOW_PRISM),
            wallpaperPreset = WallpaperPreset.CYBER_NEON
        )
        val encoded = json.encodeToString(settings)
        val decoded = json.decodeFromString<LauncherSettings>(encoded)
        assertEquals(IconFrameStyle.RAINBOW_PRISM, decoded.grid.iconFrame)
        assertEquals(WallpaperPreset.CYBER_NEON, decoded.wallpaperPreset)
    }

    @Test
    fun githubSemVerComparisonWorksAccurately() {
        assertTrue(GitHubUpdater.compareSemVer("v1.2.0", "1.1.0") > 0)
        assertTrue(GitHubUpdater.compareSemVer("v2.0.0", "1.9.9") > 0)
        assertEquals(0, GitHubUpdater.compareSemVer("v1.1.0", "1.1.0"))
        assertTrue(GitHubUpdater.compareSemVer("v1.0.5", "1.1.0") < 0)
    }

    @Test
    fun deepSeekConfigWithThinkingDepthSerializesCleanly() {
        val cfg = AiConfig(
            assistantMode = AssistantMode.SYSTEM_ASSISTANT,
            externalAssistantPackage = "com.google.android.apps.bard",
            externalAssistantLabel = "Gemini",
            baseUrl = "https://api.deepseek.com",
            model = "deepseek-v4-pro",
            thinkingDepth = ThinkingDepth.HIGH
        )
        val encoded = json.encodeToString(cfg)
        val decoded = json.decodeFromString<AiConfig>(encoded)
        assertEquals(AssistantMode.SYSTEM_ASSISTANT, decoded.assistantMode)
        assertEquals("Gemini", decoded.externalAssistantLabel)
        assertEquals(ThinkingDepth.HIGH, decoded.thinkingDepth)
        assertEquals("deepseek-v4-pro", decoded.model)
    }

    @Test
    fun pageZeroProtectedRowsAlwaysPreserveSmartHub() {
        assertEquals(3, DesktopRepository.protectedPageZeroRows(GridConfig(columns = 5, rows = 6), showClockHeader = true))
        assertEquals(2, DesktopRepository.protectedPageZeroRows(GridConfig(columns = 5, rows = 5), showClockHeader = true))
        assertEquals(0, DesktopRepository.protectedPageZeroRows(GridConfig(columns = 5, rows = 6), showClockHeader = false))
    }

    @Test
    fun defaultAiConfigUsesBuiltinFreePoolWithMaxThinking() {
        val cfg = AiConfig()
        assertEquals(AiProviderMode.BUILTIN_FREE, cfg.providerMode)
        assertEquals(ThinkingDepth.MAX, cfg.thinkingDepth)
        assertEquals(AiConfig.DEFAULT_FREE_MODEL, cfg.effectiveModel)
        assertEquals(AiConfig.FREE_KILO_BASE_URL, cfg.effectiveBaseUrl)
        assertTrue(cfg.isConfigured)
        assertTrue(cfg.isUsingFreePool)
        assertTrue(DeepSeekClient.defaultFreeModels().any { it.id == "kilo-auto/free" })
    }

    @Test
    fun externalAiBridgeParsesFencedPlanFullLayoutAndBase64() {
        val fencedPlan = """
            好的，这是给你的极简方案：
            ```json
            {
              "summary": "极简两页",
              "dockPackages": ["com.tencent.mm"],
              "pages": [
                { "title": "主页", "pinnedApps": ["com.autonavi.minimap"], "folders": [] }
              ]
            }
            ```
        """.trimIndent()
        val parsed = ExternalAiBridge.parseLayoutJson(fencedPlan).getOrThrow()
        assertTrue(parsed is ParsedExternalLayout.OrganizePlan)
        assertEquals("极简两页", (parsed as ParsedExternalLayout.OrganizePlan).plan.summary)

        val fullJson = """{"version":3,"pages":[{"id":"p0","title":"主页","items":[]}],"dock":[]}"""
        val parsedFull = ExternalAiBridge.parseLayoutJson(fullJson).getOrThrow()
        assertTrue(parsedFull is ParsedExternalLayout.FullLayout)

        val encoded = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString(fullJson.toByteArray(Charsets.UTF_8))
        val decoded = ExternalAiBridge.decodeBase64Url(encoded).getOrThrow()
        assertEquals(fullJson, decoded)
    }

    @Test
    fun mapRootPosToGridCellRespectsProtectedRowsAndCenterSnap() {
        val bounds = Rect(left = 0f, top = 0f, right = 500f, bottom = 600f)
        // Inside protected row 0 -> clamped to minRow = 3
        val (c1, r1, _) = mapRootPosToGridCell(Offset(50f, 50f), bounds, columns = 5, rows = 6, minRow = 3)
        assertEquals(0, c1)
        assertEquals(3, r1)
        // Center of col 2, row 4 -> exact snap, not between slots
        val (c2, r2, between2) = mapRootPosToGridCell(Offset(250f, 450f), bounds, columns = 5, rows = 6, minRow = 0)
        assertEquals(2, c2)
        assertEquals(4, r2)
        assertTrue(!between2)
    }

    @Test
    fun appClassifierAccuratelyCategorizesChineseAndGlobalApps() {
        assertEquals(AppCategory.AI, AppClassifier.classify("com.deepseek.chat", "DeepSeek"))
        assertEquals(AppCategory.AI, AppClassifier.classify("com.aliyun.tongyi", "通义千问"))
        assertEquals(AppCategory.AI, AppClassifier.classify("com.larus.nova", "豆包"))
        assertEquals(AppCategory.AI, AppClassifier.classify("com.google.android.apps.bard", "Gemini"))
        assertEquals(AppCategory.COMMUNICATION, AppClassifier.classify("com.tencent.mm", "微信"))
        assertEquals(AppCategory.COMMUNICATION, AppClassifier.classify("com.coolapk.market", "酷安"))
        assertEquals(AppCategory.FINANCE, AppClassifier.classify("com.eg.android.AlipayGphone", "支付宝"))
        assertEquals(AppCategory.FINANCE, AppClassifier.classify("com.hexin.plat.android", "同花顺"))
        assertEquals(AppCategory.SHOPPING, AppClassifier.classify("com.xunmeng.pinduoduo", "拼多多"))
        assertEquals(AppCategory.SHOPPING, AppClassifier.classify("com.hpbr.bosszhipin", "BOSS直聘"))
        assertEquals(AppCategory.SHOPPING, AppClassifier.classify("com.tmri.app.main", "交管12123"))
        assertEquals(AppCategory.TRAVEL, AppClassifier.classify("com.autonavi.minimap", "高德地图"))
        assertEquals(AppCategory.TRAVEL, AppClassifier.classify("com.MobileTicket", "铁路12306"))
        assertEquals(AppCategory.MEDIA, AppClassifier.classify("tv.danmaku.bili", "哔哩哔哩"))
        assertEquals(AppCategory.MEDIA, AppClassifier.classify("com.lemon.lv", "剪映"))
        assertEquals(AppCategory.EDUCATION, AppClassifier.classify("com.tencent.weread", "微信读书"))
        assertEquals(AppCategory.EDUCATION, AppClassifier.classify("com.fenbi.android.servant", "粉笔"))
        assertEquals(AppCategory.PRODUCTIVITY, AppClassifier.classify("com.baidu.netdisk", "百度网盘"))
        assertEquals(AppCategory.PRODUCTIVITY, AppClassifier.classify("cn.wps.moffice_eng", "WPS Office"))
        assertEquals(AppCategory.GAMES, AppClassifier.classify("com.miHoYo.Yuanshen", "原神"))
        assertEquals(AppCategory.TOOLS, AppClassifier.classify("com.follow.clash", "FlClash"))
        assertEquals(AppCategory.TOOLS, AppClassifier.classify("bin.mt.plus", "MT管理器"))
        assertEquals(AppCategory.SYSTEM, AppClassifier.classify("com.miui.securitycenter", "安全中心"))
    }

    @Test
    fun organizePlanJsonDecodingWorks() {
        val sample = """
            {
              "summary": "简洁高频整理方案",
              "dockPackages": ["com.tencent.mm", "com.eg.android.AlipayGphone"],
              "pages": [
                {
                  "title": "主页",
                  "pinnedApps": ["com.autonavi.minimap"],
                  "folders": [
                    {"name": "社交", "apps": ["com.sina.weibo", "com.xingin.xhs"]}
                  ]
                }
              ],
              "hiddenPackages": []
            }
        """.trimIndent()
        val plan = json.decodeFromString<AiOrganizePlan>(sample)
        assertEquals("简洁高频整理方案", plan.summary)
        assertEquals(2, plan.dockPackages.size)
        assertEquals(1, plan.pages.size)
        assertEquals("社交", plan.pages.first().folders.first().name)
    }
}
