package com.auralauncher.ai.model

import androidx.compose.runtime.Immutable

@Immutable
data class ActiveNotificationSummary(
    val key: String,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val postTime: Long,
    val isOngoing: Boolean,
    val category: String?
)
