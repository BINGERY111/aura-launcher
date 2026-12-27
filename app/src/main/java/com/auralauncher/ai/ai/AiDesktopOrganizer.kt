package com.auralauncher.ai.ai

import com.auralauncher.ai.data.AppRepository
import com.auralauncher.ai.data.DesktopRepository
import com.auralauncher.ai.data.SettingsRepository
import com.auralauncher.ai.model.AiOrganizeFolder
import com.auralauncher.ai.model.AiOrganizePage
import com.auralauncher.ai.model.AiOrganizePlan
import com.auralauncher.ai.model.AppCategory
import com.auralauncher.ai.model.AppGridItem
import com.auralauncher.ai.model.AppInfo
import com.auralauncher.ai.model.DesktopItem
import com.auralauncher.ai.model.DesktopLayout
import com.auralauncher.ai.model.DesktopPage
import com.auralauncher.ai.model.DockItem
import com.auralauncher.ai.model.FolderGridItem
import com.auralauncher.ai.model.GridConfig
import com.auralauncher.ai.model.OrganizePreviewState
import com.auralauncher.ai.model.WidgetGridItem
import kotlinx.serialization.json.Json
import java.util.UUID

class AiDesktopOrganizer(
    private val deepSeekClient: DeepSeekClient,
    private val appRepository: AppRepository,
    private val desktopRepository: DesktopRepository,
    private val settingsRepository: SettingsRepository
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun generatePlan(instruction: String): Result<OrganizePreviewState> {
        val apps = appRepository.apps.value
        if (apps.isEmpty()) {
            return Result.failure(IllegalStateException("尚未加载到已安装应用列表"))
        }
        val grid = settingsRepository.settings.value.grid
        val config = settingsRepository.aiConfig.value

        // If DeepSeek API Key is configured, use DeepSeek LLM; otherwise offer a smart local heuristic organizer!
        val plan: AiOrganizePlan = if (config.isConfigured) {
            val sysPrompt = """
                你是“灵枢桌面”的高级桌面布局架构师。你需要根据用户指令、应用列表及最近7天使用时长，输出一个清晰、实用、克制且美观的手机桌面整理方案。
                严格要求：
                1. 只能输出合法 JSON 对象，不要包含任何额外解释。
                2. JSON 结构必须为：
                {
                  "summary": "简短说明本次整理思路（中文，50字内）",
                  "dockPackages": ["包名1", "包名2", ...],
                  "pages": [
                    {
                      "title": "主页",
                      "pinnedApps": ["包名..."],
                      "folders": [
                        {"name": "文件夹名（2-5字）", "apps": ["包名..."]}
                      ]
                    }
                  ],
                  "hiddenPackages": ["可选，仅当用户明确要求隐藏某类应用时填写"]
                }
                3. 所有包名必须严格来自我提供的应用列表，禁止编造包名；同一个包名最多出现一次（Dock 中出现过的不要重复放进 pages）。
                4. Dock 最多 ${grid.dockSize} 个最高频/核心应用。
                5. 第一页尽量保持清爽：放最常用的独立图标（建议 4~10 个）+ 精选核心文件夹，避免塞满。
                6. 其余应用合理归类到有意义的中文文件夹（如 通讯社交、效率办公、影音娱乐、金融支付、购物生活、出行导航、实用工具、游戏），建议总页数 1~3 页。
            """.trimIndent()

            val compactApps = apps.take(160).joinToString("\n") { app ->
                "${app.packageName}|${app.label}|${app.category.displayName}|7天${app.usageMinutes7d}分钟"
            }
            val userPrompt = """
                用户整理需求：$instruction
                桌面网格：${grid.columns}列 x ${grid.rows}行，Dock 最多 ${grid.dockSize} 个。
                当前已安装应用（格式：包名|名称|默认分类|近7天使用）：
                $compactApps
            """.trimIndent()

            val llmJsonResult = deepSeekClient.completeJsonObject(config, sysPrompt, userPrompt)
            val parsed = llmJsonResult.mapCatching { raw ->
                json.decodeFromString<AiOrganizePlan>(raw)
            }
            parsed.getOrElse { err ->
                return Result.failure(IllegalStateException("DeepSeek 生成整理方案失败：${err.message}"))
            }
        } else {
            buildLocalSmartPlan(instruction, apps, grid)
        }

        val layout = materializeLayout(plan, apps, grid, desktopRepository.layout.value)
        val folderCount = layout.pages.sumOf { p -> p.items.count { it is FolderGridItem } }
        val categorizedApps = layout.pages.sumOf { p ->
            p.items.sumOf { item ->
                when (item) {
                    is AppGridItem -> 1
                    is FolderGridItem -> item.appPackages.size
                    is WidgetGridItem -> 0
                }
            }
        } + layout.dock.size

        return Result.success(
            OrganizePreviewState(
                instruction = instruction,
                plan = plan,
                resultingLayout = layout,
                folderCount = folderCount,
                categorizedAppCount = categorizedApps,
                totalPages = layout.pages.size
            )
        )
    }

    fun applyPreview(preview: OrganizePreviewState) {
        val label = "AI整理前 (${preview.instruction.take(14)})"
        desktopRepository.setLayout(preview.resultingLayout, createSnapshotLabel = label)
    }

    /**
     * Converts an AI JSON plan into exact non-overlapping grid coordinates while preserving
     * existing user AppWidgets so AI never destroys widgets on the home screen.
     */
    fun materializeLayout(
        plan: AiOrganizePlan,
        installedApps: List<AppInfo>,
        grid: GridConfig,
        existingLayout: DesktopLayout
    ): DesktopLayout {
        val validByPkg = installedApps.associateBy { it.packageName }
        val hiddenSet = (existingLayout.hiddenPackages + plan.hiddenPackages.filter { it in validByPkg }).toMutableSet()
        val used = HashSet<String>()

        // 1. Build Dock
        val dockItems = mutableListOf<DockItem>()
        for (pkg in plan.dockPackages) {
            if (dockItems.size >= grid.dockSize) break
            val app = validByPkg[pkg] ?: continue
            if (pkg in hiddenSet || !used.add(pkg)) continue
            dockItems.add(
                DockItem(
                    id = "dock_${UUID.randomUUID().toString().take(8)}",
                    packageName = app.packageName,
                    activityName = app.activityName
                )
            )
        }
        if (dockItems.isEmpty()) {
            // Preserve existing valid dock if plan omitted dock
            existingLayout.dock.forEach { d ->
                if (dockItems.size < grid.dockSize && d.packageName in validByPkg && d.packageName !in hiddenSet && used.add(d.packageName)) {
                    dockItems.add(d)
                }
            }
        }

        // Preserve existing widgets indexed by their original page
        val existingWidgetsByPage: Map<Int, List<WidgetGridItem>> = existingLayout.pages
            .mapIndexed { idx, p -> idx to p.items.filterIsInstance<WidgetGridItem>() }
            .toMap()

        val resultPages = mutableListOf<DesktopPage>()
        val sourcePages = plan.pages.ifEmpty { listOf(AiOrganizePage("主页")) }

        sourcePages.forEachIndexed { pageIdx, aiPage ->
            val items = mutableListOf<DesktopItem>()
            // Re-insert existing widgets on this page first so icons flow cleanly around them
            existingWidgetsByPage[pageIdx].orEmpty().forEach { w ->
                val clampedSpanX = w.spanX.coerceIn(1, grid.columns)
                val clampedSpanY = w.spanY.coerceIn(1, grid.rows)
                val clampedCol = w.col.coerceIn(0, grid.columns - clampedSpanX)
                val clampedRow = w.row.coerceIn(0, grid.rows - clampedSpanY)
                items.add(w.copy(col = clampedCol, row = clampedRow, spanX = clampedSpanX, spanY = clampedSpanY))
            }

            // Leave top rows breathing room on page 0 when clock header is enabled and no widgets occupy top
            val startRow = if (pageIdx == 0 && grid.rows >= 5 && items.isEmpty()) 2 else 0

            fun placeItem(makeItem: (col: Int, row: Int) -> DesktopItem): Boolean {
                for (r in startRow until grid.rows) {
                    for (c in 0 until grid.columns) {
                        if (!desktopRepository.isRegionOccupied(items, c, r, 1, 1, null)) {
                            items.add(makeItem(c, r))
                            return true
                        }
                    }
                }
                // Fallback to rows 0..startRow-1 if lower rows filled
                for (r in 0 until startRow) {
                    for (c in 0 until grid.columns) {
                        if (!desktopRepository.isRegionOccupied(items, c, r, 1, 1, null)) {
                            items.add(makeItem(c, r))
                            return true
                        }
                    }
                }
                return false
            }

            // Place pinned apps
            for (pkg in aiPage.pinnedApps) {
                val app = validByPkg[pkg] ?: continue
                if (pkg in hiddenSet || !used.add(pkg)) continue
                placeItem { c, r ->
                    AppGridItem(
                        id = "app_${UUID.randomUUID().toString().take(8)}",
                        packageName = app.packageName,
                        activityName = app.activityName,
                        col = c,
                        row = r
                    )
                }
            }

            // Place folders
            val folderAccents = listOf(0xFF63B3FF, 0xFF7CF2C6, 0xFFFFB86C, 0xFFC792EA, 0xFFFF7A90, 0xFF82AAFF)
            aiPage.folders.forEachIndexed { fIdx, folder ->
                val validFolderPkgs = folder.apps.filter { pkg ->
                    pkg in validByPkg && pkg !in hiddenSet && used.add(pkg)
                }
                if (validFolderPkgs.size == 1) {
                    val onlyApp = validByPkg[validFolderPkgs.first()]!!
                    placeItem { c, r ->
                        AppGridItem(
                            id = "app_${UUID.randomUUID().toString().take(8)}",
                            packageName = onlyApp.packageName,
                            activityName = onlyApp.activityName,
                            col = c,
                            row = r
                        )
                    }
                } else if (validFolderPkgs.size >= 2) {
                    placeItem { c, r ->
                        FolderGridItem(
                            id = "folder_${UUID.randomUUID().toString().take(8)}",
                            name = folder.name.trim().ifBlank { "分类" }.take(8),
                            appPackages = validFolderPkgs,
                            accentHex = folderAccents[fIdx % folderAccents.size],
                            col = c,
                            row = r
                        )
                    }
                }
            }

            resultPages.add(
                DesktopPage(
                    id = "page_$pageIdx",
                    title = aiPage.title.ifBlank { if (pageIdx == 0) "主页" else "第 ${pageIdx + 1} 页" },
                    items = items
                )
            )
        }

        // Preserve any widgets that lived on extra pages beyond plan.pages
        existingWidgetsByPage.forEach { (idx, widgets) ->
            if (idx >= resultPages.size && widgets.isNotEmpty()) {
                resultPages.add(DesktopPage("page_$idx", "小组件页", widgets))
            }
        }

        return DesktopLayout(
            pages = resultPages.ifEmpty { listOf(DesktopPage("page_0", "主页")) },
            dock = dockItems,
            hiddenPackages = hiddenSet,
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun buildLocalSmartPlan(instruction: String, apps: List<AppInfo>, grid: GridConfig): AiOrganizePlan {
        val lower = instruction.lowercase()
        val isMinimal = lower.contains("极简") || lower.contains("专注") || lower.contains("minimal")
        val hideGames = lower.contains("隐藏游戏") || (lower.contains("游戏") && lower.contains("隐"))

        val hidden = if (hideGames) {
            apps.filter { it.category == AppCategory.GAMES }.map { it.packageName }
        } else emptyList()

        val activeApps = apps.filterNot { it.packageName in hidden }
            .sortedByDescending { it.usageMinutes7d }

        val dockApps = activeApps.take(grid.dockSize).map { it.packageName }
        val rest = activeApps.drop(grid.dockSize)

        if (isMinimal) {
            val core = rest.take(4).map { it.packageName }
            val tools = rest.drop(4).groupBy { it.category }.map { (cat, list) ->
                AiOrganizeFolder(cat.displayName, list.map { it.packageName })
            }
            return AiOrganizePlan(
                summary = "离线极简模式：首页仅保留 4 个高频核心应用，其余全部按分类收纳至第二页文件夹（配置 DeepSeek API 后可按任意自然语言深度定制）",
                dockPackages = dockApps,
                pages = listOf(
                    AiOrganizePage("专注主页", pinnedApps = core),
                    AiOrganizePage("全部收纳", folders = tools)
                ),
                hiddenPackages = hidden
            )
        }

        val page0Pinned = rest.take(8).map { it.packageName }
        val folders = rest.drop(8).groupBy { it.category }
            .entries.sortedByDescending { it.value.size }
            .map { (cat, list) -> AiOrganizeFolder(cat.displayName, list.map { it.packageName }) }

        return AiOrganizePlan(
            summary = "离线智能整理：首页突出高频应用，其余应用已按 10 大场景自动建文件夹（填写 DeepSeek API 后可解锁深度语义整理）",
            dockPackages = dockApps,
            pages = listOf(
                AiOrganizePage("高频主页", pinnedApps = page0Pinned, folders = folders.take(4)),
                AiOrganizePage("智能分类", folders = folders.drop(4))
            ).filter { it.pinnedApps.isNotEmpty() || it.folders.isNotEmpty() },
            hiddenPackages = hidden
        )
    }
}
