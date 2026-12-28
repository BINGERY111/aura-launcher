package com.auralauncher.ai.model

import androidx.compose.runtime.Immutable

enum class AppCategory(val displayName: String) {
    AI("AI 智能"),
    COMMUNICATION("通讯社交"),
    PRODUCTIVITY("效率办公"),
    EDUCATION("学习阅读"),
    MEDIA("影音娱乐"),
    TOOLS("实用工具"),
    FINANCE("金融支付"),
    SHOPPING("购物生活"),
    TRAVEL("出行导航"),
    GAMES("游戏"),
    SYSTEM("系统设置"),
    OTHER("其他")
}

@Immutable
data class AppInfo(
    val packageName: String,
    val activityName: String,
    val label: String,
    val category: AppCategory,
    val pinyinFull: String,
    val pinyinInitials: String,
    val isSystemApp: Boolean,
    val installTime: Long = 0L,
    val usageMinutes7d: Long = 0L
) {
    val componentKey: String get() = "$packageName/$activityName"
}

@Immutable
data class AppShortcutItem(
    val id: String,
    val packageName: String,
    val shortLabel: String,
    val longLabel: String
)

@Immutable
data class IconPackInfo(
    val packageName: String,
    val label: String
)

@Immutable
@kotlinx.serialization.Serializable
data class MemoItem(
    val id: String,
    val title: String,
    val content: String,
    val createdAt: Long
)
