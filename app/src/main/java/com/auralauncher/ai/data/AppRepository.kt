package com.auralauncher.ai.data

import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.provider.Settings
import com.auralauncher.ai.model.AppCategory
import com.auralauncher.ai.model.AppInfo
import com.auralauncher.ai.model.AppShortcutItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AppRepository(
    private val context: Context,
    private val iconPackManager: IconPackManager,
    private val desktopRepository: DesktopRepository,
    private val settingsRepository: SettingsRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val pm = context.packageManager

    private val _apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val apps: StateFlow<List<AppInfo>> = _apps.asStateFlow()

    private val _appsByPackage = MutableStateFlow<Map<String, AppInfo>>(emptyMap())
    val appsByPackage: StateFlow<Map<String, AppInfo>> = _appsByPackage.asStateFlow()

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String?, user: UserHandle?) {
            refreshApps()
        }

        override fun onPackageAdded(packageName: String?, user: UserHandle?) {
            refreshApps()
        }

        override fun onPackageChanged(packageName: String?, user: UserHandle?) {
            refreshApps()
        }

        override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) {
            refreshApps()
        }

        override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) {
            refreshApps()
        }
    }

    init {
        runCatching { launcherApps.registerCallback(callback) }
        refreshApps()
    }

    fun refreshApps() {
        scope.launch {
            val usageMap = queryUsageMinutesLast7Days()
            val profiles = launcherApps.profiles.ifEmpty { listOf(Process.myUserHandle()) }
            val result = mutableListOf<AppInfo>()
            val seen = HashSet<String>()

            for (profile in profiles) {
                val activities = runCatching { launcherApps.getActivityList(null, profile) }.getOrDefault(emptyList())
                for (info in activities) {
                    val pkg = info.applicationInfo.packageName
                    if (pkg == context.packageName) continue
                    val act = info.componentName.className
                    val key = "$pkg/$act"
                    if (!seen.add(key)) continue

                    val label = info.label?.toString()?.trim().orEmpty().ifEmpty { pkg }
                    val tokens = PinyinMatcher.extract(label)
                    val isSys = (info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    val cat = classifyApp(pkg, label, info.applicationInfo)

                    result.add(
                        AppInfo(
                            packageName = pkg,
                            activityName = act,
                            label = label,
                            category = cat,
                            pinyinFull = tokens.full,
                            pinyinInitials = tokens.initials,
                            isSystemApp = isSys,
                            installTime = info.firstInstallTime,
                            usageMinutes7d = usageMap[pkg] ?: 0L
                        )
                    )
                }
            }

            val sorted = result.sortedWith(
                compareBy<AppInfo> { PinyinMatcher.sortBucketLetter(it.label, it.pinyinInitials) }
                    .thenBy { it.pinyinFull }
            )
            _apps.value = sorted
            _appsByPackage.value = sorted.associateBy { it.packageName }

            // Initialize default desktop layout on first run & prune uninstalled apps
            desktopRepository.populateDefaultLayoutIfEmpty(sorted, settingsRepository.settings.value.grid)
            desktopRepository.pruneUninstalledPackages(sorted.map { it.packageName }.toSet())

            // Pre-warm icon cache in background for 120Hz zero-jank rendering
            iconPackManager.preloadApps(sorted)
        }
    }

    fun searchApps(query: String, includeHidden: Boolean = false): List<AppInfo> {
        val hidden = if (includeHidden) emptySet() else desktopRepository.layout.value.hiddenPackages
        val visible = _apps.value.filterNot { it.packageName in hidden }
        if (query.isBlank()) return visible
        return visible.mapNotNull { app ->
            val s = PinyinMatcher.score(query, app.label, app.pinyinFull, app.pinyinInitials, app.packageName)
            if (s > 0) app to s else null
        }.sortedWith(
            compareByDescending<Pair<AppInfo, Int>> { it.second }
                .thenByDescending { it.first.usageMinutes7d }
        ).map { it.first }
    }

    fun findBestMatch(query: String): AppInfo? {
        // Check exact package match first
        _appsByPackage.value[query]?.let { return it }
        return searchApps(query, includeHidden = true).firstOrNull()
    }

    fun launchApp(
        packageName: String,
        activityName: String = "",
        hostActivity: Context? = null
    ): Boolean {
        val resolvedAct = activityName.ifBlank { _appsByPackage.value[packageName]?.activityName.orEmpty() }

        // Canonical AOSP Launcher3 launch from foreground Activity context WITHOUT overriding
        // system Quickstep exit transitions (custom fade_out can cause OEMs to flash stock home).
        if (resolvedAct.isNotBlank()) {
            val launchIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                component = ComponentName(packageName, resolvedAct)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            }
            val starter = hostActivity ?: context
            val ok = runCatching {
                starter.startActivity(launchIntent)
                true
            }.getOrDefault(false)
            if (ok) return true
        }

        // Secondary fallback: PackageManager launch intent
        val pmIntent = pm.getLaunchIntentForPackage(packageName)
        if (pmIntent != null) {
            pmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            val ok = runCatching {
                (hostActivity ?: context).startActivity(pmIntent)
                true
            }.getOrDefault(false)
            if (ok) return true
        }

        // Final fallback for work profile / multi-user apps via LauncherApps
        return runCatching {
            if (resolvedAct.isNotBlank()) {
                launcherApps.startMainActivity(ComponentName(packageName, resolvedAct), Process.myUserHandle(), null, null)
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    fun getAppShortcuts(packageName: String): List<AppShortcutItem> {
        if (!launcherApps.hasShortcutHostPermission()) return emptyList()
        return runCatching {
            val query = LauncherApps.ShortcutQuery().apply {
                setPackage(packageName)
                setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
                )
            }
            launcherApps.getShortcuts(query, Process.myUserHandle())
                .orEmpty()
                .take(5)
                .map {
                    AppShortcutItem(
                        id = it.id,
                        packageName = it.`package`,
                        shortLabel = it.shortLabel?.toString().orEmpty().ifBlank { it.longLabel?.toString().orEmpty() },
                        longLabel = it.longLabel?.toString().orEmpty()
                    )
                }
        }.getOrDefault(emptyList())
    }

    fun launchShortcut(packageName: String, shortcutId: String): Boolean {
        return runCatching {
            launcherApps.startShortcut(packageName, shortcutId, null, null, Process.myUserHandle())
            true
        }.getOrDefault(false)
    }

    fun openAppInfo(packageName: String, hostActivity: Context? = null) {
        val starter = hostActivity ?: context
        runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
                if (starter !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            starter.startActivity(intent)
        }
    }

    fun requestUninstall(packageName: String, hostActivity: Context? = null): Boolean {
        val starter = hostActivity ?: context
        val intents = listOf(
            Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")),
            @Suppress("DEPRECATION")
            Intent(Intent.ACTION_UNINSTALL_PACKAGE, Uri.parse("package:$packageName")).apply {
                putExtra(Intent.EXTRA_RETURN_RESULT, false)
            }
        )
        for (intent in intents) {
            val ok = runCatching {
                if (starter !is android.app.Activity) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                starter.startActivity(intent)
                true
            }.getOrDefault(false)
            if (ok) return true
        }
        // Fallback: open app details where user can uninstall directly
        openAppInfo(packageName, hostActivity)
        return false
    }

    private fun queryUsageMinutesLast7Days(): Map<String, Long> {
        return runCatching {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return emptyMap()
            val end = System.currentTimeMillis()
            val start = end - 7L * 24L * 3600L * 1000L
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)
            val totals = HashMap<String, Long>()
            for (u in stats.orEmpty()) {
                val mins = u.totalTimeInForeground / 60_000L
                if (mins > 0) {
                    totals[u.packageName] = (totals[u.packageName] ?: 0L) + mins
                }
            }
            totals
        }.getOrDefault(emptyMap())
    }

    private fun classifyApp(pkg: String, label: String, info: ApplicationInfo): AppCategory {
        return AppClassifier.classify(pkg, label, info.category)
    }
}
