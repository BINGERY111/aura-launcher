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
        val settings = settingsRepository.settings.value
        val grid = settings.grid
        val config = settingsRepository.aiConfig.value
        val protectedTopRows = DesktopRepository.protectedPageZeroRows(grid, settings.showClockHeader)
        val page0MaxSlots = ((grid.rows - protectedTopRows).coerceAtLeast(1)) * grid.columns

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
                5. 【硬性保留区】第 1 页（pages[0]）上半屏永久固定有时钟、手电筒、设置入口、闹钟提醒与电量状态卡片，禁止遮挡或改动！因此第 1 页只放底部最多 ${page0MaxSlots.coerceAtMost(10)} 个最重要的独立图标或精选文件夹（推荐 5~8 个），其余所有应用和分类文件夹必须排到第 2 页及之后。
                6. 其余应用合理归类到有意义的中文文件夹（如 通讯社交、效率办公、影音娱乐、金融支付、购物生活、出行导航、实用工具、游戏），建议总页数 2~3 页。
            """.trimIndent()

            val compactApps = apps.take(160).joinToString("\n") { app ->
                "${app.packageName}|${app.label}|${app.category.displayName}|7天${app.usageMinutes7d}分钟"
            }
            val userPrompt = """
                用户整理需求：$instruction
                桌面网格：${grid.columns}列 x ${grid.rows}行（第 1 页顶部 $protectedTopRows 行为固定时钟/手电筒/设置/闹钟/电量保护区，底部可用 $page0MaxSlots 格），Dock 最多 ${grid.dockSize} 个。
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

        val layout = materializeLayout(
            plan = plan,
            installedApps = apps,
            grid = grid,
            existingLayout = desktopRepository.layout.value,
            protectPageZeroHeader = settings.showClockHeader
        )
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
        // Always ensure showClockHeader stays enabled if it was enabled — AI organize never removes Page 1 hub!
        desktopRepository.setLayout(preview.resultingLayout, createSnapshotLabel = label)
    }

    /**
     * Converts an AI JSON plan into exact non-overlapping grid coordinates while:
     * 1) NEVER touching or occupying Page 0's protected top Smart Hub rows (Clock, Flashlight, Settings, Alarm, Battery),
     * 2) Overflowing any extra Page 0 items cleanly onto Page 2+,
     * 3) Preserving existing user AppWidgets.
     */
    fun materializeLayout(
        plan: AiOrganizePlan,
        installedApps: List<AppInfo>,
        grid: GridConfig,
        existingLayout: DesktopLayout,
        protectPageZeroHeader: Boolean = true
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

        val protectedRowsPage0 = DesktopRepository.protectedPageZeroRows(grid, protectPageZeroHeader)
        val resultPages = mutableListOf<DesktopPage>()
        val sourcePages = plan.pages.ifEmpty { listOf(AiOrganizePage("主页")) }
        val overflowFromPage0 = mutableListOf<DesktopItem>()
        val folderAccents = listOf(0xFF56CCF2, 0xFF7CF2C6, 0xFFFFB86C, 0xFFC792EA, 0xFFFF7A90, 0xFF4F8CFF)

        fun buildItemPlaceholdersForPage(aiPage: AiOrganizePage): List<DesktopItem> {
            val out = mutableListOf<DesktopItem>()
            for (pkg in aiPage.pinnedApps) {
                val app = validByPkg[pkg] ?: continue
                if (pkg in hiddenSet || !used.add(pkg)) continue
                out.add(
                    AppGridItem(
                        id = "app_${UUID.randomUUID().toString().take(8)}",
                        packageName = app.packageName,
                        activityName = app.activityName,
                        col = 0,
                        row = 0
                    )
                )
            }
            aiPage.folders.forEachIndexed { fIdx, folder ->
                val validFolderPkgs = folder.apps.filter { pkg ->
                    pkg in validByPkg && pkg !in hiddenSet && used.add(pkg)
                }
                if (validFolderPkgs.size == 1) {
                    val onlyApp = validByPkg[validFolderPkgs.first()]!!
                    out.add(
                        AppGridItem(
                            id = "app_${UUID.randomUUID().toString().take(8)}",
                            packageName = onlyApp.packageName,
                            activityName = onlyApp.activityName,
                            col = 0,
                            row = 0
                        )
                    )
                } else if (validFolderPkgs.size >= 2) {
                    out.add(
                        FolderGridItem(
                            id = "folder_${UUID.randomUUID().toString().take(8)}",
                            name = folder.name.trim().ifBlank { "分类" }.take(8),
                            appPackages = validFolderPkgs,
                            accentHex = folderAccents[fIdx % folderAccents.size],
                            col = 0,
                            row = 0
                        )
                    )
                }
            }
            return out
        }

        fun placeInRows(
            items: MutableList<DesktopItem>,
            candidate: DesktopItem,
            minRow: Int
        ): Boolean {
            for (r in minRow until grid.rows) {
                for (c in 0 until grid.columns) {
                    if (!desktopRepository.isRegionOccupied(items, c, r, 1, 1, null)) {
                        val placed = when (candidate) {
                            is AppGridItem -> candidate.copy(col = c, row = r)
                            is FolderGridItem -> candidate.copy(col = c, row = r)
                            is WidgetGridItem -> candidate.copy(col = c, row = r)
                        }
                        items.add(placed)
                        return true
                    }
                }
            }
            return false
        }

        sourcePages.forEachIndexed { pageIdx, aiPage ->
            val items = mutableListOf<DesktopItem>()
            val minRow = if (pageIdx == 0) protectedRowsPage0 else 0

            // Re-insert existing widgets (keeping Page 0 top protected if header is enabled)
            existingWidgetsByPage[pageIdx].orEmpty().forEach { w ->
                val clampedSpanX = w.spanX.coerceIn(1, grid.columns)
                val availRows = (grid.rows - minRow).coerceAtLeast(1)
                val clampedSpanY = w.spanY.coerceIn(1, availRows)
                val clampedCol = w.col.coerceIn(0, grid.columns - clampedSpanX)
                val clampedRow = w.row.coerceIn(minRow, (grid.rows - clampedSpanY).coerceAtLeast(minRow))
                items.add(w.copy(col = clampedCol, row = clampedRow, spanX = clampedSpanX, spanY = clampedSpanY))
            }

            val candidates = buildList {
                if (pageIdx == 1 && overflowFromPage0.isNotEmpty()) {
                    addAll(overflowFromPage0)
                    overflowFromPage0.clear()
                }
                addAll(buildItemPlaceholdersForPage(aiPage))
            }

            val pageOverflow = mutableListOf<DesktopItem>()
            for (cand in candidates) {
                // Hard guarantee: NEVER fall back into rows 0 until protectedRowsPage0 on Page 0!
                val placed = placeInRows(items, cand, minRow)
                if (!placed) {
                    if (pageIdx == 0) overflowFromPage0.add(cand) else pageOverflow.add(cand)
                }
            }

            resultPages.add(
                DesktopPage(
                    id = "page_$pageIdx",
                    title = aiPage.title.ifBlank { if (pageIdx == 0) "主页" else "第 ${pageIdx + 1} 页" },
                    items = items
                )
            )

            if (pageOverflow.isNotEmpty()) {
                val extraItems = mutableListOf<DesktopItem>()
                for (extra in pageOverflow) {
                    placeInRows(extraItems, extra, 0)
                }
                if (extraItems.isNotEmpty()) {
                    resultPages.add(DesktopPage("page_${resultPages.size}", "更多分类", extraItems))
                }
            }
        }

        // If AI only generated 1 page and items overflowed Page 0's bottom rows, create Page 2 cleanly
        if (overflowFromPage0.isNotEmpty()) {
            val extraItems = mutableListOf<DesktopItem>()
            for (extra in overflowFromPage0) {
                placeInRows(extraItems, extra, 0)
            }
            if (extraItems.isNotEmpty()) {
                resultPages.add(DesktopPage("page_${resultPages.size}", "分类整理", extraItems))
            }
        }

        // Preserve any widgets that lived on extra pages beyond plan.pages
        existingWidgetsByPage.forEach { (idx, widgets) ->
            if (idx >= resultPages.size && widgets.isNotEmpty()) {
                resultPages.add(DesktopPage("page_${resultPages.size}", "小组件页", widgets))
            }
        }

        return DesktopLayout(
            version = 3,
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
            val core = rest.take(5).map { it.packageName }
            val tools = rest.drop(5).groupBy { it.category }.map { (cat, list) ->
                AiOrganizeFolder(cat.displayName, list.map { it.packageName })
            }
            return AiOrganizePlan(
                summary = "极简模式：首页保留时钟/闹钟/状态区 + 5 个高频应用，其余收纳至第二页文件夹",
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
            summary = "智能整理：完整保留首页时钟/闹钟/电量栏，下方排布 8 个高频应用，其余分类进第二页",
            dockPackages = dockApps,
            pages = listOf(
                AiOrganizePage("高频主页", pinnedApps = page0Pinned),
                AiOrganizePage("智能分类", folders = folders)
            ).filter { it.pinnedApps.isNotEmpty() || it.folders.isNotEmpty() },
            hiddenPackages = hidden
        )
    }
}
