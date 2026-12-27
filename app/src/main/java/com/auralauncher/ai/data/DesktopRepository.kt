package com.auralauncher.ai.data

import android.content.Context
import com.auralauncher.ai.model.AppGridItem
import com.auralauncher.ai.model.AppInfo
import com.auralauncher.ai.model.DesktopItem
import com.auralauncher.ai.model.DesktopLayout
import com.auralauncher.ai.model.DesktopPage
import com.auralauncher.ai.model.DockItem
import com.auralauncher.ai.model.FolderGridItem
import com.auralauncher.ai.model.GridConfig
import com.auralauncher.ai.model.LayoutSnapshot
import com.auralauncher.ai.model.WidgetGridItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class DesktopRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val fileMutex = Mutex()

    private val layoutFile: File get() = File(context.filesDir, "desktop_layout_v1.json")
    private val snapshotsFile: File get() = File(context.filesDir, "desktop_snapshots_v1.json")

    private val _layout = MutableStateFlow(DesktopLayout())
    val layout: StateFlow<DesktopLayout> = _layout.asStateFlow()

    private val _snapshots = MutableStateFlow<List<LayoutSnapshot>>(emptyList())
    val snapshots: StateFlow<List<LayoutSnapshot>> = _snapshots.asStateFlow()

    @Volatile
    var isInitializedFromDisk: Boolean = false
        private set

    init {
        loadFromDiskSync()
    }

    companion object {
        /**
         * Rows reserved at the top of Page 0 for the permanent Clock, Flashlight, Settings,
         * Alarm & Battery Smart Hub so AI organize & dragging never cover or hide it.
         */
        fun protectedPageZeroRows(grid: GridConfig, showClockHeader: Boolean): Int {
            if (!showClockHeader) return 0
            return when {
                grid.rows >= 6 -> 3
                grid.rows == 5 -> 2
                else -> 1
            }
        }
    }

    private fun loadFromDiskSync() {
        if (layoutFile.exists()) {
            runCatching {
                val decoded = json.decodeFromString<DesktopLayout>(layoutFile.readText())
                if (decoded.pages.isNotEmpty()) {
                    val migrated = migrateToAiryPageOneIfNeeded(decoded)
                    _layout.value = migrated
                    isInitializedFromDisk = true
                    if (migrated !== decoded) {
                        saveSnapshotInternal("修复首页保留区前备份", decoded)
                        persistLayoutAsync(migrated)
                    }
                }
            }
        }
        if (snapshotsFile.exists()) {
            runCatching {
                _snapshots.value = json.decodeFromString<List<LayoutSnapshot>>(snapshotsFile.readText())
            }
        }
    }

    /**
     * Ensures Page 0's top Smart Hub rows (0..2) are never occupied by icons from older versions
     * or earlier AI organize runs — rescues them cleanly to Page 0 bottom or Page 2!
     */
    private fun migrateToAiryPageOneIfNeeded(layout: DesktopLayout): DesktopLayout {
        val page0 = layout.pages.firstOrNull() ?: return layout.copy(version = 3)
        val hasTopOverlap = page0.items.any { it !is WidgetGridItem && it.row < 3 }
        if (layout.version >= 3 && !hasTopOverlap) return layout

        val widgetsOn0 = page0.items.filterIsInstance<WidgetGridItem>()
        val nonWidgets = page0.items.filterNot { it is WidgetGridItem }
        val inBottom = nonWidgets.filter { it.row >= 3 }.toMutableList()
        val displaced = nonWidgets.filter { it.row < 3 }

        val overflow = mutableListOf<DesktopItem>()
        for (item in displaced) {
            var placed = false
            for (r in 3 until 6) {
                for (c in 0 until 5) {
                    if (!isRegionOccupied(widgetsOn0 + inBottom, c, r, item.spanX, item.spanY, null)) {
                        inBottom.add(repositionItem(item, c, r))
                        placed = true
                        break
                    }
                }
                if (placed) break
            }
            if (!placed) overflow.add(item)
        }

        val nextPages = layout.pages.toMutableList()
        nextPages[0] = page0.copy(items = widgetsOn0 + inBottom)

        if (overflow.isNotEmpty()) {
            val page1Existing = if (nextPages.size > 1) nextPages[1].items.toMutableList() else mutableListOf()
            var col = 0
            var row = 0
            for (item in overflow) {
                while (isRegionOccupied(page1Existing, col, row, item.spanX, item.spanY, null) && row < 6) {
                    col++
                    if (col >= 5) { col = 0; row++ }
                }
                if (row < 6) {
                    page1Existing.add(repositionItem(item, col, row))
                    col++
                    if (col >= 5) { col = 0; row++ }
                }
            }
            if (nextPages.size > 1) {
                nextPages[1] = nextPages[1].copy(items = page1Existing)
            } else {
                nextPages.add(DesktopPage("page_1", "更多应用", page1Existing))
            }
        }
        return layout.copy(version = 3, pages = nextPages, updatedAt = System.currentTimeMillis())
    }

    fun populateDefaultLayoutIfEmpty(apps: List<AppInfo>, grid: GridConfig) {
        if (isInitializedFromDisk || apps.isEmpty()) return
        val current = _layout.value
        val hasItems = current.pages.any { it.items.isNotEmpty() } || current.dock.isNotEmpty()
        if (hasItems) {
            isInitializedFromDisk = true
            return
        }
        val airy = buildAiryDefaultLayout(apps, grid)
        isInitializedFromDisk = true
        setLayout(airy, createSnapshotLabel = "清爽默认首屏")
    }

    fun buildAiryDefaultLayout(apps: List<AppInfo>, grid: GridConfig): DesktopLayout {
        // Choose smart Dock apps: Phone, WeChat/SMS, Browser, Camera, Settings
        val dockKeywords = listOf(
            listOf("dialer", "phone", "contacts", "电话", "拨号"),
            listOf("tencent.mm", "mms", "messaging", "sms", "微信", "信息", "短信"),
            listOf("chrome", "browser", "firefox", "edge", "via", "quark", "浏览器"),
            listOf("camera", "相机"),
            listOf("settings", "设置")
        )
        val chosenDock = mutableListOf<AppInfo>()
        for (keywords in dockKeywords) {
            val match = apps.firstOrNull { app ->
                app !in chosenDock && keywords.any { kw ->
                    app.packageName.lowercase().contains(kw) || app.label.lowercase().contains(kw)
                }
            }
            if (match != null) chosenDock.add(match)
        }
        for (app in apps) {
            if (chosenDock.size >= grid.dockSize) break
            if (app !in chosenDock) chosenDock.add(app)
        }

        val dockPkgSet = chosenDock.map { it.packageName }.toSet()
        val remaining = apps.filterNot { it.packageName in dockPkgSet }

        // Prioritize flagship everyday important apps on Page 1 (NOT crowded: max 8 apps!)
        val vipKeywords = listOf(
            "alipay", "支付宝", "autonavi", "高德", "baidumap", "地图",
            "mobileqq", "qq", "bilibili", "抖音", "aweme", "taobao", "淘宝",
            "jingdong", "京东", "meituan", "美团", "cloudmusic", "音乐",
            "calendar", "日历", "clock", "时钟", "gallery", "相册", "notes", "备忘"
        )
        val prioritized = remaining.sortedWith(
            compareByDescending<AppInfo> { it.usageMinutes7d }
                .thenByDescending { app ->
                    if (vipKeywords.any { app.packageName.lowercase().contains(it) || app.label.lowercase().contains(it) }) 1 else 0
                }
        )

        // Page 0: ONLY top 8 important apps placed cleanly at the bottom 2 rows so top stays spacious for Smart Hub cards!
        val page0Max = (grid.columns * 2).coerceAtMost(8)
        val page0Apps = prioritized.take(page0Max)
        val startRowPage0 = (grid.rows - 2).coerceAtLeast(1)
        val page0Items = mutableListOf<DesktopItem>()
        var col = 0
        var row = startRowPage0
        for (app in page0Apps) {
            page0Items.add(
                AppGridItem(
                    id = "item_${UUID.randomUUID().toString().take(8)}",
                    packageName = app.packageName,
                    activityName = app.activityName,
                    col = col,
                    row = row
                )
            )
            col++
            if (col >= grid.columns) {
                col = 0
                row++
            }
        }

        // Page 1: remaining apps auto-grouped into tidy folders by category
        val restApps = prioritized.drop(page0Max)
        val page1Items = mutableListOf<DesktopItem>()
        val folderAccents = listOf(0xFF56CCF2, 0xFF7CF2C6, 0xFFFFB86C, 0xFFC792EA, 0xFFFF7A90, 0xFF4F8CFF)
        if (restApps.isNotEmpty()) {
            val grouped = restApps.groupBy { it.category }
            var c = 0
            var r = 0
            var fIdx = 0
            grouped.entries
                .sortedByDescending { it.value.size }
                .forEach { (category, catApps) ->
                    if (r < grid.rows) {
                        if (catApps.size == 1) {
                            val single = catApps.first()
                            page1Items.add(
                                AppGridItem(
                                    id = "item_${UUID.randomUUID().toString().take(8)}",
                                    packageName = single.packageName,
                                    activityName = single.activityName,
                                    col = c,
                                    row = r
                                )
                            )
                        } else {
                            page1Items.add(
                                FolderGridItem(
                                    id = "folder_${UUID.randomUUID().toString().take(8)}",
                                    name = category.displayName,
                                    appPackages = catApps.map { it.packageName },
                                    accentHex = folderAccents[fIdx % folderAccents.size],
                                    col = c,
                                    row = r
                                )
                            )
                            fIdx++
                        }
                        c++
                        if (c >= grid.columns) {
                            c = 0
                            r++
                        }
                    }
                }
        }

        val pages = buildList {
            add(DesktopPage("page_0", "主页", page0Items))
            if (page1Items.isNotEmpty()) {
                add(DesktopPage("page_1", "分类", page1Items))
            }
        }

        return DesktopLayout(
            version = 2,
            pages = pages,
            dock = chosenDock.map {
                DockItem(
                    id = "dock_${UUID.randomUUID().toString().take(8)}",
                    packageName = it.packageName,
                    activityName = it.activityName
                )
            },
            updatedAt = System.currentTimeMillis()
        )
    }

    fun setLayout(newLayout: DesktopLayout, createSnapshotLabel: String? = null) {
        val previous = _layout.value
        if (createSnapshotLabel != null && (previous.pages.any { it.items.isNotEmpty() } || previous.dock.isNotEmpty())) {
            saveSnapshotInternal(createSnapshotLabel, previous)
        }
        val stamped = newLayout.copy(
            pages = newLayout.pages.ifEmpty { listOf(DesktopPage("page_0", "主页")) },
            updatedAt = System.currentTimeMillis()
        )
        _layout.value = stamped
        persistLayoutAsync(stamped)
    }

    fun updateLayout(transform: (DesktopLayout) -> DesktopLayout) {
        val next = transform(_layout.value).copy(updatedAt = System.currentTimeMillis())
        _layout.value = next
        persistLayoutAsync(next)
    }

    fun createSnapshot(label: String) {
        saveSnapshotInternal(label, _layout.value)
    }

    fun restoreSnapshot(snapshotId: String): Boolean {
        val target = _snapshots.value.firstOrNull { it.id == snapshotId } ?: return false
        setLayout(target.layout, createSnapshotLabel = "回滚前备份")
        return true
    }

    fun deleteSnapshot(snapshotId: String) {
        val next = _snapshots.value.filterNot { it.id == snapshotId }
        _snapshots.value = next
        persistSnapshotsAsync(next)
    }

    fun exportLayoutJson(): String = json.encodeToString(_layout.value)

    fun importLayoutJson(rawJson: String): Result<DesktopLayout> = runCatching {
        val parsed = json.decodeFromString<DesktopLayout>(rawJson)
        require(parsed.pages.isNotEmpty()) { "布局必须至少包含一个页面" }
        setLayout(parsed, createSnapshotLabel = "导入前自动备份")
        parsed
    }

    fun findFirstFreeCell(
        pageIndex: Int,
        spanX: Int,
        spanY: Int,
        grid: GridConfig,
        minRow: Int = 0
    ): Pair<Int, Int>? {
        val page = _layout.value.pages.getOrNull(pageIndex) ?: return null
        val startR = minRow.coerceIn(0, (grid.rows - spanY).coerceAtLeast(0))
        for (r in startR..(grid.rows - spanY)) {
            for (c in 0..(grid.columns - spanX)) {
                if (!isRegionOccupied(page.items, c, r, spanX, spanY, excludeId = null)) {
                    return c to r
                }
            }
        }
        return null
    }

    fun isRegionOccupied(
        items: List<DesktopItem>,
        col: Int,
        row: Int,
        spanX: Int,
        spanY: Int,
        excludeId: String?
    ): Boolean {
        for (item in items) {
            if (item.id == excludeId) continue
            val overlapX = col < item.col + item.spanX && col + spanX > item.col
            val overlapY = row < item.row + item.spanY && row + spanY > item.row
            if (overlapX && overlapY) return true
        }
        return false
    }

    fun addAppToPage(
        app: AppInfo,
        pageIndex: Int,
        grid: GridConfig,
        showClockHeader: Boolean = true
    ): Boolean {
        val minRow = if (pageIndex == 0) protectedPageZeroRows(grid, showClockHeader) else 0
        val cell = findFirstFreeCell(pageIndex, 1, 1, grid, minRow)
        val targetPage = if (cell != null) pageIndex else _layout.value.pages.size
        updateLayout { layout ->
            val pages = layout.pages.toMutableList()
            while (pages.size <= targetPage) {
                pages.add(DesktopPage("page_${UUID.randomUUID().toString().take(6)}", "第 ${pages.size + 1} 页"))
            }
            val (c, r) = cell ?: (0 to 0)
            val newItem = AppGridItem(
                id = "app_${UUID.randomUUID().toString().take(8)}",
                packageName = app.packageName,
                activityName = app.activityName,
                col = c,
                row = r
            )
            val p = pages[targetPage]
            pages[targetPage] = p.copy(items = p.items + newItem)
            layout.copy(pages = pages)
        }
        return true
    }

    fun addWidgetToPage(
        appWidgetId: Int,
        providerComponent: String,
        label: String,
        spanX: Int,
        spanY: Int,
        pageIndex: Int,
        grid: GridConfig
    ) {
        val clampedSpanX = spanX.coerceIn(1, grid.columns)
        val clampedSpanY = spanY.coerceIn(1, grid.rows)
        val free = findFirstFreeCell(pageIndex, clampedSpanX, clampedSpanY, grid)
        val targetPage = if (free != null) pageIndex else _layout.value.pages.size
        val (c, r) = free ?: (0 to 0)

        updateLayout { layout ->
            val pages = layout.pages.toMutableList()
            while (pages.size <= targetPage) {
                pages.add(DesktopPage("page_${UUID.randomUUID().toString().take(6)}", "小组件页"))
            }
            val widgetItem = WidgetGridItem(
                id = "widget_$appWidgetId",
                appWidgetId = appWidgetId,
                providerComponent = providerComponent,
                label = label,
                col = c,
                row = r,
                spanX = clampedSpanX,
                spanY = clampedSpanY
            )
            val p = pages[targetPage]
            pages[targetPage] = p.copy(items = p.items + widgetItem)
            layout.copy(pages = pages)
        }
    }

    fun moveOrMergeItem(
        pageIndex: Int,
        itemId: String,
        targetCol: Int,
        targetRow: Int,
        grid: GridConfig,
        minRow: Int = 0,
        suggestedFolderName: String = "新分类"
    ): String? {
        var feedback: String? = null
        updateLayout { layout ->
            val pages = layout.pages.toMutableList()
            val page = pages.getOrNull(pageIndex) ?: return@updateLayout layout
            val moving = page.items.firstOrNull { it.id == itemId } ?: return@updateLayout layout

            val c = targetCol.coerceIn(0, (grid.columns - moving.spanX).coerceAtLeast(0))
            val maxRow = (grid.rows - moving.spanY).coerceAtLeast(minRow)
            val r = targetRow.coerceIn(minRow.coerceAtMost(maxRow), maxRow)

            // Check if dropping an App onto another App or Folder -> Auto-create or append to Folder!
            val occupant = page.items.firstOrNull {
                it.id != moving.id &&
                    c >= it.col && c < it.col + it.spanX &&
                    r >= it.row && r < it.row + it.spanY
            }

            if (moving is AppGridItem && occupant is AppGridItem) {
                val folderAccents = listOf(0xFF56CCF2, 0xFF7CF2C6, 0xFFFFB86C, 0xFFC792EA, 0xFFFF7A90, 0xFF4F8CFF)
                val accent = folderAccents[(occupant.col + occupant.row) % folderAccents.size]
                val mergedFolder = FolderGridItem(
                    id = "folder_${UUID.randomUUID().toString().take(8)}",
                    name = suggestedFolderName.ifBlank { "新分类" },
                    appPackages = listOf(occupant.packageName, moving.packageName).distinct(),
                    accentHex = accent,
                    col = occupant.col,
                    row = occupant.row
                )
                val updatedItems = page.items
                    .filterNot { it.id == moving.id || it.id == occupant.id } + mergedFolder
                pages[pageIndex] = page.copy(items = updatedItems)
                feedback = "已自动归纳为文件夹「${mergedFolder.name}」"
                return@updateLayout layout.copy(pages = pages)
            }

            if (moving is AppGridItem && occupant is FolderGridItem) {
                val updatedFolder = occupant.copy(
                    appPackages = (occupant.appPackages + moving.packageName).distinct()
                )
                val updatedItems = page.items
                    .filterNot { it.id == moving.id }
                    .map { if (it.id == occupant.id) updatedFolder else it }
                pages[pageIndex] = page.copy(items = updatedItems)
                feedback = "已归入「${occupant.name}」"
                return@updateLayout layout.copy(pages = pages)
            }

            // If target region is free, move there; if occupied by single same-size item (including Folder <-> App or Folder <-> Folder), swap cleanly!
            val occupied = isRegionOccupied(page.items, c, r, moving.spanX, moving.spanY, excludeId = moving.id)
            if (!occupied) {
                val updatedItems = page.items.map { item ->
                    if (item.id == moving.id) repositionItem(item, c, r) else item
                }
                pages[pageIndex] = page.copy(items = updatedItems)
            } else if (occupant != null && occupant.spanX == moving.spanX && occupant.spanY == moving.spanY) {
                val updatedItems = page.items.map { item ->
                    when (item.id) {
                        moving.id -> repositionItem(item, occupant.col, occupant.row)
                        occupant.id -> repositionItem(item, moving.col, moving.row)
                        else -> item
                    }
                }
                pages[pageIndex] = page.copy(items = updatedItems)
            }
            layout.copy(pages = pages)
        }
        return feedback
    }

    fun moveItemToAdjacentPage(
        fromPageIndex: Int,
        itemId: String,
        deltaPage: Int,
        grid: GridConfig,
        showClockHeader: Boolean = true
    ): Int? {
        val targetIndex = fromPageIndex + deltaPage
        if (targetIndex < 0) return null
        var movedTo: Int? = null
        updateLayout { layout ->
            val pages = layout.pages.toMutableList()
            val fromPage = pages.getOrNull(fromPageIndex) ?: return@updateLayout layout
            val moving = fromPage.items.firstOrNull { it.id == itemId } ?: return@updateLayout layout

            while (pages.size <= targetIndex) {
                pages.add(DesktopPage("page_${UUID.randomUUID().toString().take(6)}", "第 ${pages.size + 1} 页"))
            }
            val destPage = pages[targetIndex]
            val minRow = if (targetIndex == 0) protectedPageZeroRows(grid, showClockHeader) else 0
            var freeCell: Pair<Int, Int>? = null
            for (r in minRow..(grid.rows - moving.spanY).coerceAtLeast(minRow)) {
                for (c in 0..(grid.columns - moving.spanX).coerceAtLeast(0)) {
                    if (!isRegionOccupied(destPage.items, c, r, moving.spanX, moving.spanY, null)) {
                        freeCell = c to r
                        break
                    }
                }
                if (freeCell != null) break
            }
            val (c, r) = freeCell ?: return@updateLayout layout
            pages[fromPageIndex] = fromPage.copy(items = fromPage.items.filterNot { it.id == itemId })
            pages[targetIndex] = destPage.copy(items = destPage.items + repositionItem(moving, c, r))
            movedTo = targetIndex
            layout.copy(pages = pages)
        }
        return movedTo
    }

    fun dissolveFolder(
        pageIndex: Int,
        folderId: String,
        grid: GridConfig,
        showClockHeader: Boolean = true
    ) {
        updateLayout { layout ->
            val pages = layout.pages.toMutableList()
            val page = pages.getOrNull(pageIndex) ?: return@updateLayout layout
            val folder = page.items.firstOrNull { it is FolderGridItem && it.id == folderId } as? FolderGridItem
                ?: return@updateLayout layout

            val remainingItems = page.items.filterNot { it.id == folderId }.toMutableList()
            val minRow = if (pageIndex == 0) protectedPageZeroRows(grid, showClockHeader) else 0
            var firstPlaced = false
            for (pkg in folder.appPackages) {
                val candidate = if (!firstPlaced) {
                    firstPlaced = true
                    AppGridItem("app_${UUID.randomUUID().toString().take(8)}", pkg, "", null, folder.col, folder.row)
                } else {
                    var free: Pair<Int, Int>? = null
                    for (r in minRow until grid.rows) {
                        for (c in 0 until grid.columns) {
                            if (!isRegionOccupied(remainingItems, c, r, 1, 1, null)) {
                                free = c to r
                                break
                            }
                        }
                        if (free != null) break
                    }
                    free?.let { (c, r) ->
                        AppGridItem("app_${UUID.randomUUID().toString().take(8)}", pkg, "", null, c, r)
                    }
                }
                if (candidate != null) remainingItems.add(candidate)
            }
            pages[pageIndex] = page.copy(items = remainingItems)
            layout.copy(pages = pages)
        }
    }

    fun resizeWidget(pageIndex: Int, widgetItemId: String, newSpanX: Int, newSpanY: Int, grid: GridConfig) {
        updateLayout { layout ->
            val pages = layout.pages.toMutableList()
            val page = pages.getOrNull(pageIndex) ?: return@updateLayout layout
            val target = page.items.firstOrNull { it.id == widgetItemId } as? WidgetGridItem
                ?: return@updateLayout layout

            val sx = newSpanX.coerceIn(1, grid.columns)
            val sy = newSpanY.coerceIn(1, grid.rows)
            val col = target.col.coerceAtMost(grid.columns - sx)
            val row = target.row.coerceAtMost(grid.rows - sy)

            if (!isRegionOccupied(page.items, col, row, sx, sy, excludeId = target.id)) {
                val updated = target.copy(col = col, row = row, spanX = sx, spanY = sy)
                pages[pageIndex] = page.copy(items = page.items.map { if (it.id == target.id) updated else it })
            }
            layout.copy(pages = pages)
        }
    }

    /**
     * Cross-page drop: moves an item from [fromPageIndex] to an exact cell ([targetCol], [targetRow])
     * on [toPageIndex], supporting auto-merging into another app/folder, swapping, or nearest free cell.
     */
    fun moveItemToPageAndCell(
        fromPageIndex: Int,
        itemId: String,
        toPageIndex: Int,
        targetCol: Int,
        targetRow: Int,
        grid: GridConfig,
        minRow: Int = 0,
        suggestedFolderName: String = "新分类"
    ): String? {
        if (fromPageIndex == toPageIndex) {
            return moveOrMergeItem(fromPageIndex, itemId, targetCol, targetRow, grid, minRow, suggestedFolderName)
        }
        if (toPageIndex < 0) return null
        var feedback: String? = null
        updateLayout { layout ->
            val pages = layout.pages.toMutableList()
            val fromPage = pages.getOrNull(fromPageIndex) ?: return@updateLayout layout
            val moving = fromPage.items.firstOrNull { it.id == itemId } ?: return@updateLayout layout

            while (pages.size <= toPageIndex) {
                pages.add(DesktopPage("page_${UUID.randomUUID().toString().take(6)}", "第 ${pages.size + 1} 页"))
            }
            val destPage = pages[toPageIndex]
            val c = targetCol.coerceIn(0, (grid.columns - moving.spanX).coerceAtLeast(0))
            val maxRow = (grid.rows - moving.spanY).coerceAtLeast(minRow)
            val r = targetRow.coerceIn(minRow.coerceAtMost(maxRow), maxRow)

            val occupant = destPage.items.firstOrNull {
                c >= it.col && c < it.col + it.spanX &&
                    r >= it.row && r < it.row + it.spanY
            }

            // Remove from source page
            pages[fromPageIndex] = fromPage.copy(items = fromPage.items.filterNot { it.id == itemId })

            if (moving is AppGridItem && occupant is AppGridItem) {
                val folderAccents = listOf(0xFF56CCF2, 0xFF7CF2C6, 0xFFFFB86C, 0xFFC792EA, 0xFFFF7A90, 0xFF4F8CFF)
                val accent = folderAccents[(occupant.col + occupant.row) % folderAccents.size]
                val mergedFolder = FolderGridItem(
                    id = "folder_${UUID.randomUUID().toString().take(8)}",
                    name = suggestedFolderName.ifBlank { "新分类" },
                    appPackages = listOf(occupant.packageName, moving.packageName).distinct(),
                    accentHex = accent,
                    col = occupant.col,
                    row = occupant.row
                )
                pages[toPageIndex] = destPage.copy(items = destPage.items.filterNot { it.id == occupant.id } + mergedFolder)
                feedback = "已跨页归入新文件夹「${mergedFolder.name}」"
                return@updateLayout layout.copy(pages = pages)
            }

            if (moving is AppGridItem && occupant is FolderGridItem) {
                val updatedFolder = occupant.copy(
                    appPackages = (occupant.appPackages + moving.packageName).distinct()
                )
                pages[toPageIndex] = destPage.copy(items = destPage.items.map { if (it.id == occupant.id) updatedFolder else it })
                feedback = "已跨页归入「${occupant.name}」"
                return@updateLayout layout.copy(pages = pages)
            }

            val placed = if (!isRegionOccupied(destPage.items, c, r, moving.spanX, moving.spanY, null)) {
                repositionItem(moving, c, r)
            } else {
                var free: Pair<Int, Int>? = null
                for (rr in minRow.coerceAtMost(maxRow)..maxRow) {
                    for (cc in 0..(grid.columns - moving.spanX).coerceAtLeast(0)) {
                        if (!isRegionOccupied(destPage.items, cc, rr, moving.spanX, moving.spanY, null)) {
                            free = cc to rr
                            break
                        }
                    }
                    if (free != null) break
                }
                if (free != null) repositionItem(moving, free.first, free.second) else null
            }

            if (placed != null) {
                pages[toPageIndex] = destPage.copy(items = destPage.items + placed)
                feedback = "已移至第 ${toPageIndex + 1} 页"
                layout.copy(pages = pages)
            } else {
                feedback = "第 ${toPageIndex + 1} 页已满，无法移入"
                layout
            }
        }
        return feedback
    }

    /**
     * Extracts an app out of a folder and drops it directly onto [targetPageIndex] at ([targetCol], [targetRow]).
     * Automatically merges into another app/folder if dropped onto one, or falls back to the nearest free cell.
     */
    fun extractAppFromFolderToPage(
        folderPageIndex: Int,
        folderId: String,
        app: AppInfo,
        targetPageIndex: Int,
        targetCol: Int,
        targetRow: Int,
        grid: GridConfig,
        minRow: Int = 0,
        suggestedFolderName: String = "新分类"
    ): String? {
        if (targetPageIndex < 0) return null
        var feedback: String? = null
        updateLayout { layout ->
            val pages = layout.pages.toMutableList()
            val srcPage = pages.getOrNull(folderPageIndex) ?: return@updateLayout layout
            val srcFolder = srcPage.items.firstOrNull { it is FolderGridItem && it.id == folderId } as? FolderGridItem
                ?: return@updateLayout layout
            if (app.packageName !in srcFolder.appPackages) return@updateLayout layout

            val remainingPkgs = srcFolder.appPackages.filterNot { it == app.packageName }
            val updatedSrcItems = if (remainingPkgs.isEmpty()) {
                srcPage.items.filterNot { it.id == folderId }
            } else {
                srcPage.items.map {
                    if (it.id == folderId) srcFolder.copy(appPackages = remainingPkgs) else it
                }
            }
            pages[folderPageIndex] = srcPage.copy(items = updatedSrcItems)

            while (pages.size <= targetPageIndex) {
                pages.add(DesktopPage("page_${UUID.randomUUID().toString().take(6)}", "第 ${pages.size + 1} 页"))
            }
            val destPage = pages[targetPageIndex]
            val c = targetCol.coerceIn(0, (grid.columns - 1).coerceAtLeast(0))
            val maxRow = (grid.rows - 1).coerceAtLeast(minRow)
            val r = targetRow.coerceIn(minRow.coerceAtMost(maxRow), maxRow)

            val occupant = destPage.items.firstOrNull {
                c >= it.col && c < it.col + it.spanX &&
                    r >= it.row && r < it.row + it.spanY
            }

            if (occupant is AppGridItem) {
                val folderAccents = listOf(0xFF56CCF2, 0xFF7CF2C6, 0xFFFFB86C, 0xFFC792EA, 0xFFFF7A90, 0xFF4F8CFF)
                val accent = folderAccents[(occupant.col + occupant.row) % folderAccents.size]
                val mergedFolder = FolderGridItem(
                    id = "folder_${UUID.randomUUID().toString().take(8)}",
                    name = suggestedFolderName.ifBlank { "新分类" },
                    appPackages = listOf(occupant.packageName, app.packageName).distinct(),
                    accentHex = accent,
                    col = occupant.col,
                    row = occupant.row
                )
                pages[targetPageIndex] = destPage.copy(items = destPage.items.filterNot { it.id == occupant.id } + mergedFolder)
                feedback = "已移出并归纳至「${mergedFolder.name}」"
                return@updateLayout layout.copy(pages = pages)
            }

            if (occupant is FolderGridItem) {
                val updatedTarget = occupant.copy(
                    appPackages = (occupant.appPackages + app.packageName).distinct()
                )
                pages[targetPageIndex] = destPage.copy(items = destPage.items.map { if (it.id == occupant.id) updatedTarget else it })
                feedback = "已移入「${occupant.name}」"
                return@updateLayout layout.copy(pages = pages)
            }

            val placedCell = if (!isRegionOccupied(destPage.items, c, r, 1, 1, null)) {
                c to r
            } else {
                var free: Pair<Int, Int>? = null
                for (rr in minRow.coerceAtMost(maxRow)..maxRow) {
                    for (cc in 0 until grid.columns) {
                        if (!isRegionOccupied(destPage.items, cc, rr, 1, 1, null)) {
                            free = cc to rr
                            break
                        }
                    }
                    if (free != null) break
                }
                free
            }

            if (placedCell != null) {
                val extracted = AppGridItem(
                    id = "app_${UUID.randomUUID().toString().take(8)}",
                    packageName = app.packageName,
                    activityName = app.activityName,
                    col = placedCell.first,
                    row = placedCell.second
                )
                pages[targetPageIndex] = destPage.copy(items = destPage.items + extracted)
                feedback = "已将「${app.label}」移出到第 ${targetPageIndex + 1} 页"
                layout.copy(pages = pages)
            } else {
                feedback = "第 ${targetPageIndex + 1} 页已满，无法放置"
                layout
            }
        }
        return feedback
    }

    fun removeItemFromPage(pageIndex: Int, itemId: String) {
        updateLayout { layout ->
            val pages = layout.pages.toMutableList()
            val page = pages.getOrNull(pageIndex) ?: return@updateLayout layout
            pages[pageIndex] = page.copy(items = page.items.filterNot { it.id == itemId })
            layout.copy(pages = pages)
        }
    }

    fun renameFolder(pageIndex: Int, folderId: String, newName: String) {
        val clean = newName.trim().ifEmpty { "文件夹" }
        updateLayout { layout ->
            val pages = layout.pages.toMutableList()
            val page = pages.getOrNull(pageIndex) ?: return@updateLayout layout
            pages[pageIndex] = page.copy(
                items = page.items.map {
                    if (it is FolderGridItem && it.id == folderId) it.copy(name = clean) else it
                }
            )
            layout.copy(pages = pages)
        }
    }

    fun removeAppFromFolder(pageIndex: Int, folderId: String, packageName: String) {
        updateLayout { layout ->
            val pages = layout.pages.toMutableList()
            val page = pages.getOrNull(pageIndex) ?: return@updateLayout layout
            val updatedItems = page.items.mapNotNull { item ->
                if (item is FolderGridItem && item.id == folderId) {
                    val remaining = item.appPackages.filterNot { it == packageName }
                    when {
                        remaining.isEmpty() -> null
                        remaining.size == 1 -> AppGridItem(
                            id = "app_${UUID.randomUUID().toString().take(8)}",
                            packageName = remaining.first(),
                            col = item.col,
                            row = item.row
                        )
                        else -> item.copy(appPackages = remaining)
                    }
                } else {
                    item
                }
            }
            pages[pageIndex] = page.copy(items = updatedItems)
            layout.copy(pages = pages)
        }
    }

    fun addAppToFolder(pageIndex: Int, folderId: String, packageName: String) {
        updateLayout { layout ->
            val pages = layout.pages.toMutableList()
            val page = pages.getOrNull(pageIndex) ?: return@updateLayout layout
            pages[pageIndex] = page.copy(
                items = page.items.map { item ->
                    if (item is FolderGridItem && item.id == folderId) {
                        item.copy(appPackages = (item.appPackages + packageName).distinct())
                    } else item
                }
            )
            layout.copy(pages = pages)
        }
    }

    fun pinToDock(packageName: String, activityName: String = "", maxDockSize: Int = 5) {
        updateLayout { layout ->
            if (layout.dock.any { it.packageName == packageName }) return@updateLayout layout
            val nextDock = (layout.dock + DockItem(
                id = "dock_${UUID.randomUUID().toString().take(8)}",
                packageName = packageName,
                activityName = activityName
            )).takeLast(maxDockSize)
            layout.copy(dock = nextDock)
        }
    }

    fun removeFromDock(packageName: String) {
        updateLayout { layout ->
            layout.copy(dock = layout.dock.filterNot { it.packageName == packageName })
        }
    }

    fun setPackageHidden(packageName: String, hidden: Boolean) {
        updateLayout { layout ->
            val nextHidden = if (hidden) {
                layout.hiddenPackages + packageName
            } else {
                layout.hiddenPackages - packageName
            }
            if (!hidden) {
                layout.copy(hiddenPackages = nextHidden)
            } else {
                // Also remove from visible pages & dock when hiding
                val cleanedPages = layout.pages.map { page ->
                    page.copy(items = page.items.mapNotNull { item ->
                        when (item) {
                            is AppGridItem -> if (item.packageName == packageName) null else item
                            is FolderGridItem -> {
                                val rem = item.appPackages.filterNot { it == packageName }
                                if (rem.isEmpty()) null else item.copy(appPackages = rem)
                            }
                            is WidgetGridItem -> item
                        }
                    })
                }
                layout.copy(
                    pages = cleanedPages,
                    dock = layout.dock.filterNot { it.packageName == packageName },
                    hiddenPackages = nextHidden
                )
            }
        }
    }

    fun addEmptyPage(title: String = ""): Int {
        var newIdx = 0
        updateLayout { layout ->
            newIdx = layout.pages.size
            val nextPages = layout.pages + DesktopPage(
                id = "page_${UUID.randomUUID().toString().take(6)}",
                title = title.ifBlank { "第 ${newIdx + 1} 页" }
            )
            layout.copy(pages = nextPages)
        }
        return newIdx
    }

    fun removeEmptyTrailingPages() {
        updateLayout { layout ->
            val pages = layout.pages.toMutableList()
            while (pages.size > 1 && pages.last().items.isEmpty()) {
                pages.removeAt(pages.lastIndex)
            }
            layout.copy(pages = pages.ifEmpty { listOf(DesktopPage("page_0", "主页")) })
        }
    }

    fun pruneUninstalledPackages(installedPackages: Set<String>) {
        if (installedPackages.isEmpty()) return
        val current = _layout.value
        var changed = false
        val newPages = current.pages.map { page ->
            val filtered = page.items.mapNotNull { item ->
                when (item) {
                    is AppGridItem -> {
                        if (item.packageName in installedPackages) item else {
                            changed = true; null
                        }
                    }
                    is FolderGridItem -> {
                        val rem = item.appPackages.filter { it in installedPackages }
                        if (rem.size != item.appPackages.size) changed = true
                        if (rem.isEmpty()) null else item.copy(appPackages = rem)
                    }
                    is WidgetGridItem -> item
                }
            }
            page.copy(items = filtered)
        }
        val newDock = current.dock.filter { it.packageName in installedPackages }
        if (newDock.size != current.dock.size) changed = true
        val newHidden = current.hiddenPackages.filter { it in installedPackages }.toSet()
        if (newHidden.size != current.hiddenPackages.size) changed = true

        if (changed) {
            setLayout(current.copy(pages = newPages, dock = newDock, hiddenPackages = newHidden))
        }
    }

    private fun repositionItem(item: DesktopItem, col: Int, row: Int): DesktopItem = when (item) {
        is AppGridItem -> item.copy(col = col, row = row)
        is FolderGridItem -> item.copy(col = col, row = row)
        is WidgetGridItem -> item.copy(col = col, row = row)
    }

    private fun saveSnapshotInternal(label: String, layoutToSave: DesktopLayout) {
        val snap = LayoutSnapshot(
            id = UUID.randomUUID().toString().take(12),
            label = label,
            timestamp = System.currentTimeMillis(),
            layout = layoutToSave
        )
        val next = (listOf(snap) + _snapshots.value).take(15)
        _snapshots.value = next
        persistSnapshotsAsync(next)
    }

    private fun persistLayoutAsync(layout: DesktopLayout) {
        scope.launch {
            fileMutex.withLock {
                runCatching {
                    val tmp = File(context.filesDir, "desktop_layout_v1.json.tmp")
                    tmp.writeText(json.encodeToString(layout))
                    if (layoutFile.exists()) layoutFile.delete()
                    tmp.renameTo(layoutFile)
                }
            }
        }
    }

    private fun persistSnapshotsAsync(snaps: List<LayoutSnapshot>) {
        scope.launch {
            fileMutex.withLock {
                runCatching {
                    val tmp = File(context.filesDir, "desktop_snapshots_v1.json.tmp")
                    tmp.writeText(json.encodeToString(snaps))
                    if (snapshotsFile.exists()) snapshotsFile.delete()
                    tmp.renameTo(snapshotsFile)
                }
            }
        }
    }
}
