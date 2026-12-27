package com.auralauncher.ai.system

import com.auralauncher.ai.ai.AiDesktopOrganizer
import com.auralauncher.ai.data.DesktopRepository
import com.auralauncher.ai.model.AiOrganizePlan
import com.auralauncher.ai.model.AppGridItem
import com.auralauncher.ai.model.AppInfo
import com.auralauncher.ai.model.DesktopItem
import com.auralauncher.ai.model.DesktopLayout
import com.auralauncher.ai.model.FolderGridItem
import com.auralauncher.ai.model.GridConfig
import com.auralauncher.ai.model.OrganizePreviewState
import com.auralauncher.ai.model.WidgetGridItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.util.Base64

sealed interface ParsedExternalLayout {
    data class OrganizePlan(val plan: AiOrganizePlan) : ParsedExternalLayout
    data class FullLayout(val layout: DesktopLayout) : ParsedExternalLayout
}

/**
 * Safe, zero-accessibility external integration bridge so third-party AI assistants
 * (Muse, Gemini, Qwen 千问, Tasker, Shortcuts, etc.) can inspect apps, push desktop layouts,
 * and trigger safe launcher actions via:
 * 1) JSON file / clipboard import (accepts both AiOrganizePlan & full DesktopLayout, even inside ```json fences)
 * 2) Deep link scheme: lingshu://layout?json=... | lingshu://layout?b64=... | lingshu://organize?prompt=... | lingshu://action?cmd=... | lingshu://apps | lingshu://schema
 * 3) Android Direct Actions (API 29+): apply_layout, organize_desktop, get_installed_apps, get_current_layout, undo_layout, set_flashlight
 */
object ExternalAiBridge {

    const val SCHEME = "lingshu"
    const val MAX_JSON_BYTES = 512 * 1024

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    /**
     * Strips optional Markdown ```json ... ``` code fences and extracts the outer JSON object.
     */
    fun extractJsonObject(raw: String): String {
        val trimmed = raw.trim()
        val fenced = Regex("```(?:json)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
            .find(trimmed)?.groupValues?.get(1)?.trim()
        if (!fenced.isNullOrBlank() && fenced.startsWith("{")) return fenced
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        return if (start >= 0 && end > start) trimmed.substring(start, end + 1) else trimmed
    }

    fun decodeBase64Url(b64: String): Result<String> = runCatching {
        val clean = b64.trim().replace(' ', '+')
        val decoded = try {
            Base64.getUrlDecoder().decode(clean)
        } catch (_: IllegalArgumentException) {
            Base64.getDecoder().decode(clean)
        }
        require(decoded.size <= MAX_JSON_BYTES) { "布局数据过大（超过 512KB）" }
        String(decoded, Charsets.UTF_8)
    }

    fun parseLayoutJson(raw: String): Result<ParsedExternalLayout> = runCatching {
        require(raw.toByteArray(Charsets.UTF_8).size <= MAX_JSON_BYTES) { "JSON 数据超过 512KB 安全上限" }
        val clean = extractJsonObject(raw)
        require(clean.startsWith("{")) { "未识别到合法 JSON 对象" }

        val root = json.parseToJsonElement(clean).jsonObject
        val looksLikeFullLayout = root.containsKey("dock") ||
            (root["pages"]?.toString()?.contains("\"items\"") == true)

        if (looksLikeFullLayout) {
            val layout = json.decodeFromString<DesktopLayout>(clean)
            require(layout.pages.isNotEmpty()) { "布局至少需要包含 1 个页面" }
            ParsedExternalLayout.FullLayout(layout)
        } else {
            val plan = json.decodeFromString<AiOrganizePlan>(clean)
            require(plan.pages.isNotEmpty() || plan.dockPackages.isNotEmpty()) {
                "整理方案 JSON 缺少 pages 或 dockPackages"
            }
            ParsedExternalLayout.OrganizePlan(plan)
        }
    }

    fun buildPreview(
        rawJson: String,
        sourceLabel: String,
        installedApps: List<AppInfo>,
        grid: GridConfig,
        existingLayout: DesktopLayout,
        showClockHeader: Boolean,
        organizer: AiDesktopOrganizer
    ): Result<OrganizePreviewState> = parseLayoutJson(rawJson).mapCatching { parsed ->
        val (summary, layout) = when (parsed) {
            is ParsedExternalLayout.OrganizePlan -> {
                val materialized = organizer.materializeLayout(
                    plan = parsed.plan,
                    installedApps = installedApps,
                    grid = grid,
                    existingLayout = existingLayout,
                    protectPageZeroHeader = showClockHeader
                )
                parsed.plan.summary.ifBlank { "外部 AI 整理方案" } to materialized
            }
            is ParsedExternalLayout.FullLayout -> {
                val validPkgs = installedApps.map { it.packageName }.toSet()
                val protectedRows = DesktopRepository.protectedPageZeroRows(grid, showClockHeader)
                // Always safeguard Page 0 header rows and preserve existing widgets if missing
                val sanitized = sanitizeFullLayout(parsed.layout, validPkgs, grid, protectedRows, existingLayout)
                "导入完整桌面布局（已保护首页组件）" to sanitized
            }
        }
        val folderCount = layout.pages.sumOf { p -> p.items.count { it is FolderGridItem } }
        val appCount = layout.pages.sumOf { p ->
            p.items.sumOf { item ->
                when (item) {
                    is AppGridItem -> 1
                    is FolderGridItem -> item.appPackages.size
                    is WidgetGridItem -> 0
                }
            }
        } + layout.dock.size

        OrganizePreviewState(
            instruction = sourceLabel,
            plan = AiOrganizePlan(summary = summary),
            resultingLayout = layout,
            folderCount = folderCount,
            categorizedAppCount = appCount,
            totalPages = layout.pages.size
        )
    }

    private fun sanitizeFullLayout(
        incoming: DesktopLayout,
        validPackages: Set<String>,
        grid: GridConfig,
        protectedPage0Rows: Int,
        existingLayout: DesktopLayout
    ): DesktopLayout {
        val nextPages = incoming.pages.mapIndexed { idx, page ->
            val filtered = page.items.mapNotNull { item ->
                when (item) {
                    is AppGridItem -> if (validPackages.isEmpty() || item.packageName in validPackages) item else null
                    is FolderGridItem -> {
                        val validInFolder = if (validPackages.isEmpty()) item.appPackages else item.appPackages.filter { it in validPackages }
                        if (validInFolder.isEmpty()) null else item.copy(appPackages = validInFolder)
                    }
                    is WidgetGridItem -> item
                }
            }.map { item ->
                // Never allow imported external icons/folders to cover Page 0 protected Smart Hub
                if (idx == 0 && item !is WidgetGridItem && item.row < protectedPage0Rows) {
                    val safeRow = protectedPage0Rows.coerceAtMost((grid.rows - 1).coerceAtLeast(0))
                    when (item) {
                        is AppGridItem -> item.copy(row = safeRow)
                        is FolderGridItem -> item.copy(row = safeRow)
                        is WidgetGridItem -> item
                    }
                } else item
            }
            page.copy(items = filtered)
        }
        val cleanDock = incoming.dock
            .filter { validPackages.isEmpty() || it.packageName in validPackages }
            .take(grid.dockSize)

        return incoming.copy(
            pages = nextPages.ifEmpty { existingLayout.pages },
            dock = cleanDock,
            hiddenPackages = incoming.hiddenPackages.filter { validPackages.isEmpty() || it in validPackages }.toSet(),
            updatedAt = System.currentTimeMillis()
        )
    }

    fun exportInstalledAppsCompact(apps: List<AppInfo>): String {
        return apps.joinToString("\n") { app ->
            "${app.packageName}|${app.label}|${app.category.displayName}|7天${app.usageMinutes7d}m"
        }
    }

    fun buildMuseIntegrationPrompt(apps: List<AppInfo>, grid: GridConfig, includeAppList: Boolean): String {
        val header = """
            灵枢桌面已开启外部 AI 接管接口（零无障碍权限，安全可控）！
            你可以通过以下任意一种方式直接帮我整理和操控灵枢桌面：

            方式 1（深链直传，推荐）：
            - 应用整理方案：lingshu://layout?json=<URL编码JSON>（中文多时推荐用 base64url：lingshu://layout?b64=<Base64URL编码JSON>）
            - 触发内置整理：lingshu://organize?prompt=极简专注风
            - 常用动作：lingshu://action?cmd=flashlight_toggle | flashlight_on | flashlight_off | undo | home | search | drawer | settings
            - 查看协议/应用列表：lingshu://schema 或 lingshu://apps

            方式 2（JSON 文件/剪贴板导入）：
            生成下面格式的 JSON 发给我，我在「灵枢设置 → AI 助手中心 → 外部导入」一键导入应用（首页顶部时钟/手电筒/设置/闹钟/电量会自动保留，且自动备份回滚快照）：

            ```json
            {
              "summary": "极简高效方案",
              "dockPackages": ["包名1", "包名2"],
              "pages": [
                {
                  "title": "主页",
                  "pinnedApps": ["首页底部核心应用包名"],
                  "folders": [
                    { "name": "社交", "apps": ["包名A", "包名B"] }
                  ]
                }
              ],
              "hiddenPackages": []
            }
            ```
            约束：网格 ${grid.columns}×${grid.rows}，Dock 最多 ${grid.dockSize} 个，包名必须来自下方真实列表，不要编造。

            方式 3（Android 标准 Direct Actions，API 29+）：
            支持的 actionId：apply_layout(json)、organize_desktop(prompt)、get_installed_apps、get_current_layout、undo_layout、set_flashlight(enabled)。
        """.trimIndent()

        if (!includeAppList) return header
        val appLines = exportInstalledAppsCompact(apps.take(180))
        return "$header\n\n我当前手机已安装应用（格式：包名|名称|分类|近7天使用）：\n$appLines"
    }
}
