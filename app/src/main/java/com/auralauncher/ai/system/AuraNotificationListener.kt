package com.auralauncher.ai.system

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.auralauncher.ai.model.ActiveNotificationSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

class AuraNotificationListener : NotificationListenerService() {

    companion object {
        private var ref: WeakReference<AuraNotificationListener>? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _notifications = MutableStateFlow<List<ActiveNotificationSummary>>(emptyList())
        val notifications: StateFlow<List<ActiveNotificationSummary>> = _notifications.asStateFlow()

        private val _badgeCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
        val badgeCounts: StateFlow<Map<String, Int>> = _badgeCounts.asStateFlow()

        fun dismiss(key: String): Boolean {
            val svc = ref?.get() ?: return false
            return runCatching {
                svc.cancelNotification(key)
                true
            }.getOrDefault(false)
        }

        fun clearAllDismissible(): Boolean {
            val svc = ref?.get() ?: return false
            return runCatching {
                svc.cancelAllNotifications()
                true
            }.getOrDefault(false)
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        ref = WeakReference(this)
        _isConnected.value = true
        refreshNotifications()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _isConnected.value = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshNotifications()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshNotifications()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (ref?.get() === this) ref = null
        _isConnected.value = false
    }

    private fun refreshNotifications() {
        runCatching {
            val pm = packageManager
            val raw = activeNotifications.orEmpty()
            val summaries = mutableListOf<ActiveNotificationSummary>()
            val counts = HashMap<String, Int>()

            for (sbn in raw) {
                val pkg = sbn.packageName ?: continue
                if (pkg == packageName) continue
                val n = sbn.notification ?: continue
                val isGroupSummary = (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0
                if (isGroupSummary) continue

                val extras = n.extras
                val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
                val text = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
                    ?: extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()

                val appLabel = runCatching {
                    val ai = pm.getApplicationInfo(pkg, 0)
                    pm.getApplicationLabel(ai).toString()
                }.getOrDefault(pkg)

                val summary = ActiveNotificationSummary(
                    key = sbn.key,
                    packageName = pkg,
                    appName = appLabel,
                    title = title,
                    text = text,
                    postTime = sbn.postTime,
                    isOngoing = sbn.isOngoing,
                    category = n.category
                )
                summaries.add(summary)

                if (!sbn.isOngoing && (title.isNotEmpty() || text.isNotEmpty())) {
                    counts[pkg] = (counts[pkg] ?: 0) + 1
                }
            }

            _notifications.value = summaries.sortedByDescending { it.postTime }
            _badgeCounts.value = counts
        }
    }
}
