package com.auralauncher.ai.system

import android.Manifest
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.WallpaperManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.auralauncher.ai.data.AppRepository
import com.auralauncher.ai.data.DesktopRepository
import com.auralauncher.ai.data.SettingsRepository
import com.auralauncher.ai.model.ExternalAssistantApp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.pow

data class ContactMatch(
    val name: String,
    val phone: String
)

data class SystemStatusSnapshot(
    val isDefaultLauncher: Boolean,
    val isDefaultAssistant: Boolean,
    val isBatteryUnrestricted: Boolean,
    val isNotificationAccessEnabled: Boolean,
    val hasUsageStatsAccess: Boolean,
    val hasWriteSettings: Boolean,
    val hasRecordAudio: Boolean,
    val hasReadContacts: Boolean
)

data class HomeQuickMetrics(
    val batteryPercent: Int,
    val isCharging: Boolean,
    val networkLabel: String,
    val nextAlarmLabel: String,
    val hasAlarm: Boolean
)

class SystemActionExecutor(
    private val context: Context,
    private val appRepository: AppRepository,
    private val desktopRepository: DesktopRepository,
    private val settingsRepository: SettingsRepository
) {
    private val _isFlashlightOn = MutableStateFlow(false)
    val isFlashlightOn: StateFlow<Boolean> = _isFlashlightOn.asStateFlow()

    @Volatile
    private var flashlightOn = false

    @Volatile
    private var backFlashCameraId: String? = null

    @Volatile
    var latestAssistStructureText: String = ""

    init {
        runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val camId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            backFlashCameraId = camId
            cm.registerTorchCallback(
                object : CameraManager.TorchCallback() {
                    override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                        if (backFlashCameraId == null || cameraId == backFlashCameraId) {
                            flashlightOn = enabled
                            _isFlashlightOn.value = enabled
                        }
                    }

                    override fun onTorchModeUnavailable(cameraId: String) {
                        if (cameraId == backFlashCameraId) {
                            flashlightOn = false
                            _isFlashlightOn.value = false
                        }
                    }
                },
                Handler(Looper.getMainLooper())
            )
        }
    }

    fun isDefaultLauncherFast(): Boolean {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val defaultHomePkg = runCatching {
            context.packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        }.getOrNull()
        return defaultHomePkg == context.packageName
    }

    fun isIgnoringBatteryOptimizations(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun openBatteryOptimizationSettings() {
        launchSystemSettings(
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        )
    }

    /**
     * Scans installed digital assistants & popular AI assistant apps (Gemini, Qwen 千问, Muse,
     * Doubao 豆包, Kimi, Yuanbao, XiaoAi, Xiaoyi, Breeno, ChatGPT, Claude, DeepSeek, etc.).
     */
    fun getInstalledExternalAssistants(): List<ExternalAssistantApp> {
        val pm = context.packageManager
        val found = LinkedHashMap<String, ExternalAssistantApp>()

        // 1. Discover official Android VoiceInteractionServices & ACTION_ASSIST handlers
        val voiceIntents = listOf(
            Intent("android.service.voice.VoiceInteractionService"),
            Intent(Intent.ACTION_ASSIST),
            Intent(Intent.ACTION_VOICE_COMMAND)
        )
        for ((idx, intent) in voiceIntents.withIndex()) {
            if (idx == 0) {
                val svcs = runCatching { pm.queryIntentServices(intent, PackageManager.GET_META_DATA) }.getOrDefault(emptyList())
                for (ri in svcs) {
                    val pkg = ri.serviceInfo?.packageName ?: continue
                    if (pkg == context.packageName || pkg in found) continue
                    val label = runCatching {
                        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                    }.getOrDefault(pkg)
                    found[pkg] = ExternalAssistantApp(pkg, label, isVoiceService = true)
                }
            } else {
                val acts = runCatching { pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY) }.getOrDefault(emptyList())
                for (ri in acts) {
                    val pkg = ri.activityInfo?.packageName ?: continue
                    if (pkg == context.packageName || pkg in found) continue
                    val label = runCatching {
                        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                    }.getOrDefault(pkg)
                    found[pkg] = ExternalAssistantApp(pkg, label, isVoiceService = true)
                }
            }
        }

        // 2. Also match popular installed AI assistant apps (Gemini, Qwen, Muse, Doubao, Kimi, etc.)
        val aiKeywords = listOf(
            "gemini", "googlequicksearchbox", "bard", "muse", "qwen", "tongyi", "qianwen",
            "doubao", "moonshot", "kimi", "deepseek", "openai", "chatgpt", "claude",
            "yuanbao", "hunyuan", "yiyan", "ernie", "voiceassistant", "xiaoai", "vassistant",
            "breeno", "jovi", "bixby", "perplexity", "copilot",
            "千问", "通义", "豆包", "元宝", "小爱", "小艺", "小布", "蓝心", "文心", "智谱", "清言", "助手"
        )
        for (app in appRepository.apps.value) {
            if (app.packageName in found || app.packageName == context.packageName) continue
            val p = app.packageName.lowercase()
            val l = app.label.lowercase()
            if (aiKeywords.any { p.contains(it) || l.contains(it) }) {
                found[app.packageName] = ExternalAssistantApp(app.packageName, app.label, isVoiceService = false)
            }
        }

        return found.values.sortedWith(
            compareByDescending<ExternalAssistantApp> { it.isVoiceService }
                .thenBy { it.label.lowercase() }
        )
    }

    fun getCurrentSystemAssistantLabel(): String {
        val raw = runCatching {
            Settings.Secure.getString(context.contentResolver, "voice_interaction_service").orEmpty()
        }.getOrDefault("")
        if (raw.isBlank()) return "未设置"
        val pkg = raw.substringBefore("/")
        if (pkg == context.packageName) return "灵枢 AI 语音助手"
        return runCatching {
            val ai = context.packageManager.getApplicationInfo(pkg, 0)
            context.packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(pkg)
    }

    /**
     * Launches the phone's current system digital assistant (Gemini / Qwen / Muse / OEM voice)
     * cleanly via standard Android Assist / Voice Command intents without bouncing back into Aura!
     */
    fun launchSystemDefaultAssistant(hostActivity: Context? = null): Pair<Boolean, String> {
        val starter = hostActivity ?: context
        val sysServiceRaw = runCatching {
            Settings.Secure.getString(context.contentResolver, "voice_interaction_service").orEmpty()
        }.getOrDefault("")
        val sysPkg = sysServiceRaw.substringBefore("/").takeIf { it.isNotBlank() && it != context.packageName }

        // 1. If a non-Aura system digital assistant is configured, target its ACTION_ASSIST / VOICE_COMMAND directly
        if (sysPkg != null) {
            val targetedIntents = listOf(
                Intent(Intent.ACTION_VOICE_COMMAND).setPackage(sysPkg),
                Intent(Intent.ACTION_ASSIST).setPackage(sysPkg),
                context.packageManager.getLaunchIntentForPackage(sysPkg)
            ).filterNotNull()
            for (intent in targetedIntents) {
                val ok = runCatching {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    starter.startActivity(intent)
                    true
                }.getOrDefault(false)
                if (ok) return true to "已唤起系统默认助理"
            }
        }

        // 2. Fallback: find any non-Aura ACTION_VOICE_COMMAND or ACTION_ASSIST handler
        val pm = context.packageManager
        for (action in listOf(Intent.ACTION_VOICE_COMMAND, Intent.ACTION_ASSIST)) {
            val resolved = runCatching {
                pm.queryIntentActivities(Intent(action), PackageManager.MATCH_DEFAULT_ONLY)
            }.getOrDefault(emptyList())
                .firstOrNull { it.activityInfo?.packageName != context.packageName }
            if (resolved != null) {
                val ok = runCatching {
                    val intent = Intent(action).apply {
                        setClassName(resolved.activityInfo.packageName, resolved.activityInfo.name)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    starter.startActivity(intent)
                    true
                }.getOrDefault(false)
                if (ok) return true to "已唤起系统语音助手"
            }
        }

        return false to "当前系统默认数字助理仍是灵枢或未设置第三方助理，请先在「系统设置 → 默认数字助理」中选择 Gemini / 千问 / Muse"
    }

    fun launchExternalAssistantApp(packageName: String, hostActivity: Context? = null): Pair<Boolean, String> {
        if (packageName.isBlank()) return launchSystemDefaultAssistant(hostActivity)
        val starter = hostActivity ?: context
        // Prefer ACTION_VOICE_COMMAND / ACTION_ASSIST inside that package (opens voice overlay directly for Gemini/Google/etc.)
        val directIntents = listOf(
            Intent(Intent.ACTION_VOICE_COMMAND).setPackage(packageName),
            Intent(Intent.ACTION_ASSIST).setPackage(packageName)
        )
        for (intent in directIntents) {
            val resolved = runCatching {
                context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            }.getOrNull()
            if (resolved != null) {
                val ok = runCatching {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    starter.startActivity(intent)
                    true
                }.getOrDefault(false)
                if (ok) return true to "已唤起外部 AI 助手"
            }
        }
        val launched = appRepository.launchApp(packageName, "", starter)
        return launched to if (launched) "已打开外部 AI 助手" else "未能启动所选 AI 助手，请检查是否已安装"
    }

    fun getPermissionStatus(): SystemStatusSnapshot {
        val isHome = isDefaultLauncherFast()

        val assistantSetting = runCatching {
            Settings.Secure.getString(context.contentResolver, "voice_interaction_service").orEmpty()
        }.getOrDefault("")
        val isAssistant = assistantSetting.contains(context.packageName)

        val enabledNotifListeners = runCatching {
            Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
        }.getOrDefault("")
        val isNotifEnabled = AuraNotificationListener.isConnected.value ||
            enabledNotifListeners.contains(context.packageName)

        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val usageMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }

        return SystemStatusSnapshot(
            isDefaultLauncher = isHome,
            isDefaultAssistant = isAssistant,
            isBatteryUnrestricted = isIgnoringBatteryOptimizations(),
            isNotificationAccessEnabled = isNotifEnabled,
            hasUsageStatsAccess = usageMode == AppOpsManager.MODE_ALLOWED,
            hasWriteSettings = Settings.System.canWrite(context),
            hasRecordAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
            hasReadContacts = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        )
    }

    fun getHomeQuickMetrics(): HomeQuickMetrics {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val netLabel = when {
            caps == null -> "离线"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "移动网络"
            else -> "已联网"
        }

        val (hasAlarm, alarmText) = readNextAlarmInfo()
        return HomeQuickMetrics(
            batteryPercent = pct,
            isCharging = charging,
            networkLabel = netLabel,
            nextAlarmLabel = alarmText,
            hasAlarm = hasAlarm
        )
    }

    private fun readNextAlarmInfo(): Pair<Boolean, String> {
        return runCatching {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val next = am.nextAlarmClock ?: return false to "未设闹钟 · 点此添加"
            val trigger = next.triggerTime
            val nowCal = Calendar.getInstance()
            val alarmCal = Calendar.getInstance().apply { timeInMillis = trigger }
            val dayPrefix = when {
                nowCal.get(Calendar.DAY_OF_YEAR) == alarmCal.get(Calendar.DAY_OF_YEAR) &&
                    nowCal.get(Calendar.YEAR) == alarmCal.get(Calendar.YEAR) -> "今天 "
                nowCal.get(Calendar.DAY_OF_YEAR) + 1 == alarmCal.get(Calendar.DAY_OF_YEAR) &&
                    nowCal.get(Calendar.YEAR) == alarmCal.get(Calendar.YEAR) -> "明天 "
                else -> SimpleDateFormat("E ", Locale.CHINA).format(Date(trigger))
            }
            val hm = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(trigger))
            true to "$dayPrefix$hm"
        }.getOrDefault(false to "未设闹钟")
    }

    fun applyBitmapToSystemWallpaper(bitmap: Bitmap): Pair<Boolean, String> {
        return runCatching {
            val wm = WallpaperManager.getInstance(context)
            wm.setBitmap(bitmap, null, true, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
            true to "已成功设为手机系统壁纸（主屏 + 锁屏）"
        }.getOrElse {
            false to "设置系统壁纸失败：${it.message}"
        }
    }

    fun createDefaultHomeIntent(): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                return rm.createRequestRoleIntent(RoleManager.ROLE_HOME)
            }
        }
        return Intent(Settings.ACTION_HOME_SETTINGS)
    }

    fun openDefaultAssistantSettings() {
        launchSystemSettings(
            Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
        )
    }

    fun openNotificationListenerSettings() {
        launchSystemSettings(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    fun openUsageAccessSettings() {
        launchSystemSettings(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    }

    fun openWriteSettingsPermission() {
        launchSystemSettings(
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))
        )
    }

    fun openSelfAppDetails() {
        launchSystemSettings(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        )
    }

    private fun launchSystemSettings(vararg intents: Intent): Boolean {
        for (intent in intents) {
            val ok = runCatching {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    fun toggleFlashlight(enabled: Boolean? = null): Pair<Boolean, String> {
        return runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return false to "当前设备未检测到闪光灯"

            val target = enabled ?: !flashlightOn
            cm.setTorchMode(cameraId, target)
            backFlashCameraId = cameraId
            flashlightOn = target
            _isFlashlightOn.value = target
            true to if (target) "已打开手电筒" else "已关闭手电筒"
        }.getOrElse {
            false to "手电筒操作失败: ${it.message}"
        }
    }

    fun setVolume(streamName: String, levelPercent: Int): Pair<Boolean, String> {
        return runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val stream = when (streamName.lowercase()) {
                "ring", "ringer", "铃声" -> AudioManager.STREAM_RING
                "alarm", "闹钟" -> AudioManager.STREAM_ALARM
                "notification", "通知" -> AudioManager.STREAM_NOTIFICATION
                "call", "通话" -> AudioManager.STREAM_VOICE_CALL
                else -> AudioManager.STREAM_MUSIC
            }
            val max = am.getStreamMaxVolume(stream)
            val clamped = levelPercent.coerceIn(0, 100)
            val target = (max * clamped / 100f).toInt().coerceIn(0, max)
            am.setStreamVolume(stream, target, AudioManager.FLAG_SHOW_UI)
            true to "已将${streamDisplayName(stream)}音量调整为 $clamped%"
        }.getOrElse {
            false to "调整音量失败: ${it.message}"
        }
    }

    fun setRingerMode(mode: String): Pair<Boolean, String> {
        return runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val target = when (mode.lowercase()) {
                "silent", "mute", "静音" -> AudioManager.RINGER_MODE_SILENT
                "vibrate", "震动", "振动" -> AudioManager.RINGER_MODE_VIBRATE
                else -> AudioManager.RINGER_MODE_NORMAL
            }
            if (target == AudioManager.RINGER_MODE_SILENT && !nm.isNotificationPolicyAccessGranted) {
                launchSystemSettings(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                return false to "需要“勿扰权限”才能切换静音，已为你打开授权页"
            }
            am.ringerMode = target
            val label = when (target) {
                AudioManager.RINGER_MODE_SILENT -> "静音模式"
                AudioManager.RINGER_MODE_VIBRATE -> "振动模式"
                else -> "响铃模式"
            }
            true to "已切换为$label"
        }.getOrElse {
            false to "切换响铃模式失败: ${it.message}"
        }
    }

    fun setBrightness(levelPercent: Int): Pair<Boolean, String> {
        if (!Settings.System.canWrite(context)) {
            openWriteSettingsPermission()
            return false to "需要“修改系统设置”权限才能调节亮度，已为你打开授权页面"
        }
        return runCatching {
            val clamped = levelPercent.coerceIn(5, 100)
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            val value = (clamped * 255 / 100f).toInt().coerceIn(10, 255)
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
            true to "已将屏幕亮度调整为 $clamped%"
        }.getOrElse {
            false to "调整亮度失败: ${it.message}"
        }
    }

    fun openSystemPanel(panel: String): Pair<Boolean, String> {
        val intent = when (panel.lowercase()) {
            "wifi", "wlan" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Intent(Settings.Panel.ACTION_WIFI)
            } else Intent(Settings.ACTION_WIFI_SETTINGS)
            "internet", "network", "mobile_data", "网络", "流量" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
            } else Intent(Settings.ACTION_WIRELESS_SETTINGS)
            "bluetooth", "蓝牙" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            "volume", "音量" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Intent(Settings.Panel.ACTION_VOLUME)
            } else Intent(Settings.ACTION_SOUND_SETTINGS)
            "nfc" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Intent(Settings.Panel.ACTION_NFC)
            } else Intent(Settings.ACTION_NFC_SETTINGS)
            "display", "亮度", "显示" -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
            "battery", "电池" -> Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
            "location", "定位" -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            "apps", "应用" -> Intent(Settings.ACTION_APPLICATION_SETTINGS)
            "default_apps", "默认应用" -> Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
            "notifications", "通知" -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            else -> Intent(Settings.ACTION_SETTINGS)
        }
        val ok = launchSystemSettings(intent, Intent(Settings.ACTION_SETTINGS))
        return ok to if (ok) "已打开系统面板($panel)" else "无法打开设置面板($panel)"
    }

    fun searchContacts(query: String, limit: Int = 8): Pair<Boolean, List<ContactMatch>> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return false to emptyList()
        }
        val matches = mutableListOf<ContactMatch>()
        runCatching {
            val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ? OR ${ContactsContract.CommonDataKinds.Phone.NUMBER} LIKE ?"
            val arg = "%${query.trim()}%"
            context.contentResolver.query(uri, projection, selection, arrayOf(arg, arg), null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val seen = HashSet<String>()
                while (cursor.moveToNext() && matches.size < limit) {
                    val name = cursor.getString(nameIdx).orEmpty()
                    val num = cursor.getString(numIdx).orEmpty()
                    if (num.isNotBlank() && seen.add("$name|$num")) {
                        matches.add(ContactMatch(name, num))
                    }
                }
            }
        }
        return true to matches
    }

    fun dialOrCall(target: String, directCall: Boolean = false): Pair<Boolean, String> {
        var number = target.trim()
        var displayName = number
        if (!number.all { it.isDigit() || it in "+- ()*" }) {
            val (hasPerm, contacts) = searchContacts(number, 1)
            if (!hasPerm) {
                return false to "未授予通讯录权限，请直接提供电话号码或先在设置中授予通讯录权限"
            }
            val hit = contacts.firstOrNull()
                ?: return false to "在通讯录中未找到联系人“$target”"
            number = hit.phone
            displayName = "${hit.name} ($number)"
        }
        val useDirect = directCall && ContextCompat.checkSelfPermission(
            context, Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val action = if (useDirect) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val ok = runCatching {
            val intent = Intent(action, Uri.parse("tel:${Uri.encode(number)}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)

        return ok to if (ok) {
            if (useDirect) "正在呼叫 $displayName" else "已打开拨号盘准备呼叫 $displayName"
        } else {
            "无法拉起拨号应用"
        }
    }

    fun composeSms(recipient: String, message: String): Pair<Boolean, String> {
        var number = recipient.trim()
        if (!number.all { it.isDigit() || it in "+- ()" }) {
            val (hasPerm, contacts) = searchContacts(number, 1)
            if (hasPerm && contacts.isNotEmpty()) {
                number = contacts.first().phone
            }
        }
        val ok = runCatching {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(number)}")).apply {
                putExtra("sms_body", message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        return ok to if (ok) "已打开短信草稿给 $recipient" else "无法打开短信应用"
    }

    fun setAlarm(hour: Int, minute: Int, message: String = "灵枢闹钟"): Pair<Boolean, String> {
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        val ok = runCatching {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, h)
                putExtra(AlarmClock.EXTRA_MINUTES, m)
                putExtra(AlarmClock.EXTRA_MESSAGE, message)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        val formatted = "%02d:%02d".format(h, m)
        return ok to if (ok) "已创建 $formatted 的闹钟：$message" else "未找到系统闹钟应用"
    }

    fun setTimer(seconds: Int, message: String = "灵枢倒计时"): Pair<Boolean, String> {
        val sec = seconds.coerceIn(1, 86400)
        val ok = runCatching {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, sec)
                putExtra(AlarmClock.EXTRA_MESSAGE, message)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        return ok to if (ok) "已设置 ${sec} 秒倒计时：$message" else "未找到系统计时器应用"
    }

    fun createCalendarEvent(
        title: String,
        startMillis: Long?,
        durationMinutes: Int = 60,
        description: String = ""
    ): Pair<Boolean, String> {
        val start = startMillis ?: (System.currentTimeMillis() + 3600_000L)
        val end = start + durationMinutes.coerceIn(10, 1440) * 60_000L
        val ok = runCatching {
            val intent = Intent(Intent.ACTION_INSERT).apply {
                data = CalendarContract.Events.CONTENT_URI
                putExtra(CalendarContract.Events.TITLE, title)
                putExtra(CalendarContract.Events.DESCRIPTION, description)
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
                putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        return ok to if (ok) "已打开日历创建日程：$title" else "未找到系统日历应用"
    }

    fun mediaControl(action: String): Pair<Boolean, String> {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val keyCode = when (action.lowercase()) {
            "play", "播放" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "pause", "暂停" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "toggle", "play_pause", "播放暂停" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            "next", "下一首" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous", "prev", "上一首" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        return runCatching {
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            true to "已发送媒体控制指令: $action"
        }.getOrElse {
            false to "媒体控制失败: ${it.message}"
        }
    }

    fun openNavigation(destination: String): Pair<Boolean, String> {
        val ok = runCatching {
            val uri = Uri.parse("geo:0,0?q=${Uri.encode(destination)}")
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        return ok to if (ok) "已为你唤起地图导航前往：$destination" else "未找到可用的地图导航应用"
    }

    fun webSearch(query: String): Pair<Boolean, String> {
        val url = "https://www.bing.com/search?q=${Uri.encode(query)}"
        return openUrl(url)
    }

    fun openUrl(url: String): Pair<Boolean, String> {
        val normalized = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        val ok = runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        return ok to if (ok) "已打开网页: $normalized" else "无法打开链接: $normalized"
    }

    fun readCurrentScreenContext(): Pair<Boolean, String> {
        if (latestAssistStructureText.isNotBlank()) {
            return true to latestAssistStructureText
        }
        return false to "请在将灵枢设为“系统默认数字助理”后，在目标页面长按电源键或底角上滑唤起灵枢，系统会安全传入当前页面文本（本应用不使用无障碍权限）。"
    }

    fun getDeviceStatusSummary(): String {
        val q = getHomeQuickMetrics()
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val mediaVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val mediaMax = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val mediaPct = mediaVol * 100 / mediaMax

        val now = SimpleDateFormat("yyyy-MM-dd HH:mm EEEE", Locale.CHINA).format(Date())
        val unreadTotal = AuraNotificationListener.badgeCounts.value.values.sum()
        val appCount = appRepository.apps.value.size
        val pageCount = desktopRepository.layout.value.pages.size

        return buildString {
            appendLine("当前时间: $now")
            appendLine("下一个闹钟: ${q.nextAlarmLabel}")
            appendLine("电量: ${q.batteryPercent}% (${if (q.isCharging) "充电中" else "未充电"})")
            appendLine("网络: ${q.networkLabel}")
            appendLine("媒体音量: $mediaPct%")
            appendLine("手电筒: ${if (flashlightOn) "开" else "关"}")
            appendLine("桌面状态: 共 $appCount 个应用，$pageCount 个桌面页面，$unreadTotal 条未读角标通知")
        }
    }

    fun evaluateMath(expression: String): Result<Double> = runCatching {
        val cleaned = expression
            .replace("×", "*")
            .replace("÷", "/")
            .replace(" ", "")
            .replace(",", "")
        require(cleaned.isNotEmpty() && cleaned.length <= 120) { "无效算式" }
        MathParser(cleaned).parse()
    }

    private fun streamDisplayName(stream: Int): String = when (stream) {
        AudioManager.STREAM_RING -> "铃声"
        AudioManager.STREAM_ALARM -> "闹钟"
        AudioManager.STREAM_NOTIFICATION -> "通知"
        AudioManager.STREAM_VOICE_CALL -> "通话"
        else -> "媒体"
    }

    private class MathParser(private val s: String) {
        private var pos = -1
        private var ch = 0

        private fun nextChar() {
            ch = if (++pos < s.length) s[pos].code else -1
        }

        private fun eat(charToEat: Int): Boolean {
            while (ch == ' '.code) nextChar()
            if (ch == charToEat) {
                nextChar()
                return true
            }
            return false
        }

        fun parse(): Double {
            nextChar()
            val x = parseExpression()
            if (pos < s.length) throw IllegalArgumentException("无法解析字符: ${ch.toChar()}")
            return x
        }

        private fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                x = when {
                    eat('+'.code) -> x + parseTerm()
                    eat('-'.code) -> x - parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (true) {
                x = when {
                    eat('*'.code) -> x * parseFactor()
                    eat('/'.code) -> {
                        val d = parseFactor()
                        require(d != 0.0) { "除数不能为 0" }
                        x / d
                    }
                    eat('%'.code) -> x % parseFactor()
                    else -> return x
                }
            }
        }

        private fun parseFactor(): Double {
            if (eat('+'.code)) return parseFactor()
            if (eat('-'.code)) return -parseFactor()
            var x: Double
            val startPos = pos
            if (eat('('.code)) {
                x = parseExpression()
                require(eat(')'.code)) { "缺少右括号" }
            } else if ((ch in '0'.code..'9'.code) || ch == '.'.code) {
                while ((ch in '0'.code..'9'.code) || ch == '.'.code) nextChar()
                x = s.substring(startPos, pos).toDouble()
            } else {
                throw IllegalArgumentException("非法表达式")
            }
            if (eat('^'.code)) x = x.pow(parseFactor())
            return x
        }
    }
}
