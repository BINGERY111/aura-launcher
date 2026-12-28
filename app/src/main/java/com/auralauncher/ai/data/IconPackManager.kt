package com.auralauncher.ai.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.auralauncher.ai.model.AppInfo
import com.auralauncher.ai.model.IconPackInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

class IconPackManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pm = context.packageManager

    // High-performance in-memory icon bitmap cache (sized for zero-jank 120Hz scrolling)
    private val bitmapCache = object : LruCache<String, ImageBitmap>(400) {}
    private val loadingKeys = ConcurrentHashMap.newKeySet<String>()
    private val flushScheduled = AtomicBoolean(false)
    private val targetIconPx = (context.resources.displayMetrics.density * 56f).roundToInt().coerceIn(96, 168)

    private val componentToDrawableName = ConcurrentHashMap<String, String>()
    @Volatile
    private var activePackPackage: String? = null
    @Volatile
    private var activePackResources: Resources? = null

    private val _iconVersion = MutableStateFlow(0)
    val iconVersion: StateFlow<Int> = _iconVersion.asStateFlow()

    private val _availableIconPacks = MutableStateFlow<List<IconPackInfo>>(emptyList())
    val availableIconPacks: StateFlow<List<IconPackInfo>> = _availableIconPacks.asStateFlow()

    init {
        refreshInstalledIconPacks()
    }

    fun refreshInstalledIconPacks() {
        scope.launch {
            val actions = listOf(
                "org.adw.launcher.THEMES",
                "com.novalauncher.THEME",
                "com.gau.go.launcherex.theme",
                "com.anddoes.launcher.THEME"
            )
            val found = LinkedHashMap<String, IconPackInfo>()
            for (action in actions) {
                val list = runCatching {
                    pm.queryIntentActivities(Intent(action), PackageManager.GET_META_DATA)
                }.getOrDefault(emptyList())
                for (ri in list) {
                    val pkg = ri.activityInfo.packageName
                    if (pkg !in found) {
                        val label = ri.loadLabel(pm)?.toString().orEmpty().ifBlank { pkg }
                        found[pkg] = IconPackInfo(pkg, label)
                    }
                }
            }
            _availableIconPacks.value = found.values.sortedBy { it.label }
        }
    }

    fun applyIconPack(packageName: String?) {
        scope.launch {
            activePackPackage = packageName
            componentToDrawableName.clear()
            activePackResources = null
            bitmapCache.evictAll()

            if (!packageName.isNullOrBlank()) {
                loadAppFilter(packageName)
            }
            _iconVersion.value += 1
        }
    }

    private fun scheduleIconVersionFlush() {
        if (flushScheduled.compareAndSet(false, true)) {
            scope.launch {
                // Batch all icon updates over 90ms into ONE recomposition instead of 150+ storms!
                delay(90L)
                flushScheduled.set(false)
                _iconVersion.value += 1
            }
        }
    }

    fun preloadApps(apps: List<AppInfo>) {
        scope.launch {
            var loadedAny = false
            var batchCount = 0
            for (app in apps) {
                val key = cacheKey(app.packageName, app.activityName)
                if (bitmapCache.get(key) == null && loadingKeys.add(key)) {
                    try {
                        if (loadIconSync(app.packageName, app.activityName) != null) {
                            loadedAny = true
                            batchCount++
                            // Flush smoothly in chunks so visible icons appear fast with minimal recompositions
                            if (batchCount >= 24) {
                                batchCount = 0
                                _iconVersion.value += 1
                            }
                        }
                    } finally {
                        loadingKeys.remove(key)
                    }
                }
            }
            if (loadedAny) {
                _iconVersion.value += 1
            }
        }
    }

    fun getCachedIcon(packageName: String, activityName: String = ""): ImageBitmap? {
        return bitmapCache.get(cacheKey(packageName, activityName))
            ?: bitmapCache.get(cacheKey(packageName, ""))
    }

    fun getOrLoadIconAsync(packageName: String, activityName: String = ""): ImageBitmap? {
        val cached = getCachedIcon(packageName, activityName)
        if (cached != null) return cached
        val key = cacheKey(packageName, activityName)
        if (!loadingKeys.add(key)) return null
        scope.launch {
            try {
                if (loadIconSync(packageName, activityName) != null) {
                    scheduleIconVersionFlush()
                }
            } finally {
                loadingKeys.remove(key)
            }
        }
        return null
    }

    private fun loadIconSync(packageName: String, activityName: String): ImageBitmap? {
        val drawable = loadFromActiveIconPack(packageName, activityName)
            ?: loadSystemAppIcon(packageName, activityName)
            ?: return null

        val imageBitmap = drawableToImageBitmap(drawable, sizePx = targetIconPx)
        bitmapCache.put(cacheKey(packageName, activityName), imageBitmap)
        if (activityName.isNotEmpty()) {
            bitmapCache.put(cacheKey(packageName, ""), imageBitmap)
        }
        return imageBitmap
    }

    private fun loadFromActiveIconPack(packageName: String, activityName: String): Drawable? {
        val packPkg = activePackPackage ?: return null
        val res = activePackResources ?: return null

        val keyExact = "ComponentInfo{$packageName/$activityName}"
        val drawableName = componentToDrawableName[keyExact]
            ?: componentToDrawableName.entries.firstOrNull { it.key.startsWith("ComponentInfo{$packageName/") }?.value
            ?: return null

        val resId = res.getIdentifier(drawableName, "drawable", packPkg)
        if (resId == 0) return null
        return runCatching { res.getDrawable(resId, null) }.getOrNull()
    }

    private fun loadSystemAppIcon(packageName: String, activityName: String): Drawable? {
        return runCatching {
            if (activityName.isNotBlank()) {
                pm.getActivityIcon(ComponentName(packageName, activityName))
            } else {
                pm.getApplicationIcon(packageName)
            }
        }.getOrElse {
            runCatching { pm.getApplicationIcon(packageName) }.getOrNull()
        }
    }

    private fun loadAppFilter(packPackage: String) {
        runCatching {
            val res = pm.getResourcesForApplication(packPackage)
            activePackResources = res
            val xmlId = res.getIdentifier("appfilter", "xml", packPackage)
            val parser: XmlPullParser? = if (xmlId != 0) {
                res.getXml(xmlId)
            } else {
                runCatching {
                    val stream = res.assets.open("appfilter.xml")
                    XmlPullParserFactory.newInstance().newPullParser().apply {
                        setInput(stream, "UTF-8")
                    }
                }.getOrNull()
            }
            if (parser != null) {
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG && parser.name == "item") {
                        val component = parser.getAttributeValue(null, "component")
                        val drawable = parser.getAttributeValue(null, "drawable")
                        if (!component.isNullOrBlank() && !drawable.isNullOrBlank()) {
                            componentToDrawableName[component] = drawable
                        }
                    }
                    event = parser.next()
                }
            }
        }
    }

    private fun drawableToImageBitmap(drawable: Drawable, sizePx: Int): ImageBitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        // Pre-upload texture to GPU off the critical frame path for zero first-draw stutter
        bitmap.prepareToDraw()
        return bitmap.asImageBitmap()
    }

    private fun cacheKey(pkg: String, act: String): String = "$pkg|$act"
}
