package com.auralauncher.ai.ui.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.auralauncher.ai.data.AppRepository
import com.auralauncher.ai.data.IconPackManager
import com.auralauncher.ai.model.AppGridItem
import com.auralauncher.ai.model.AppInfo
import com.auralauncher.ai.model.DesktopItem
import com.auralauncher.ai.model.DesktopPage
import com.auralauncher.ai.model.FolderGridItem
import com.auralauncher.ai.model.GridConfig
import com.auralauncher.ai.model.WidgetGridItem
import com.auralauncher.ai.system.WidgetHostManager
import com.auralauncher.ai.ui.theme.AuraCyan
import kotlin.math.roundToInt

@Composable
fun DesktopPageGrid(
    page: DesktopPage,
    pageIndex: Int,
    grid: GridConfig,
    appsByPackage: Map<String, AppInfo>,
    badgeCounts: Map<String, Int>,
    showNotificationBadges: Boolean,
    iconPackManager: IconPackManager,
    iconVersion: Int,
    appRepository: AppRepository,
    widgetHostManager: WidgetHostManager,
    isEditMode: Boolean,
    onLaunchApp: (String, String) -> Unit,
    onOpenFolder: (FolderGridItem) -> Unit,
    onMoveOrMergeItem: (itemId: String, targetCol: Int, targetRow: Int) -> Unit,
    onRemoveItem: (itemId: String) -> Unit,
    onRemoveWidget: (itemId: String, appWidgetId: Int) -> Unit,
    onResizeWidget: (itemId: String, spanX: Int, spanY: Int) -> Unit,
    onPinToDock: (AppInfo) -> Unit,
    onHideApp: (AppInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current

    var draggingItemId by remember(page.id) { mutableStateOf<String?>(null) }
    var dragDelta by remember(page.id) { mutableStateOf(Offset.Zero) }
    var hoveredCell by remember(page.id) { mutableStateOf<Pair<Int, Int>?>(null) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val cellWidthDp = maxWidth / grid.columns
        val cellHeightDp = maxHeight / grid.rows
        val cellWidthPx = with(density) { cellWidthDp.toPx() }
        val cellHeightPx = with(density) { cellHeightDp.toPx() }

        // Subtle alignment grid dots in Edit Mode
        if (isEditMode || draggingItemId != null) {
            for (r in 0 until grid.rows) {
                for (c in 0 until grid.columns) {
                    val isHovered = hoveredCell == (c to r)
                    Box(
                        modifier = Modifier
                            .offset(x = cellWidthDp * c, y = cellHeightDp * r)
                            .size(cellWidthDp, cellHeightDp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isHovered) {
                            Box(
                                modifier = Modifier
                                    .size(cellWidthDp - 8.dp, cellHeightDp - 8.dp)
                                    .border(1.5.dp, AuraCyan, RoundedCornerShape(18.dp))
                                    .background(AuraCyan.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .background(Color.White.copy(alpha = 0.25f), CircleShape)
                            )
                        }
                    }
                }
            }
        }

        for (item: DesktopItem in page.items) {
            val isDragging = draggingItemId == item.id
            val baseOffsetX = cellWidthPx * item.col
            val baseOffsetY = cellHeightPx * item.row
            val itemWidthDp = cellWidthDp * item.spanX
            val itemHeightDp = cellHeightDp * item.spanY

            val dragMod = if (isEditMode) {
                Modifier.pointerInput(item.id, item.col, item.row, cellWidthPx, cellHeightPx) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            draggingItemId = item.id
                            dragDelta = Offset.Zero
                            hoveredCell = item.col to item.row
                        },
                        onDragEnd = {
                            val target = hoveredCell
                            if (target != null && (target.first != item.col || target.second != item.row)) {
                                onMoveOrMergeItem(item.id, target.first, target.second)
                            }
                            draggingItemId = null
                            dragDelta = Offset.Zero
                            hoveredCell = null
                        },
                        onDragCancel = {
                            draggingItemId = null
                            dragDelta = Offset.Zero
                            hoveredCell = null
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            dragDelta += amount
                            val newCol = ((baseOffsetX + dragDelta.x) / cellWidthPx).roundToInt()
                                .coerceIn(0, (grid.columns - item.spanX).coerceAtLeast(0))
                            val newRow = ((baseOffsetY + dragDelta.y) / cellHeightPx).roundToInt()
                                .coerceIn(0, (grid.rows - item.spanY).coerceAtLeast(0))
                            hoveredCell = newCol to newRow
                        }
                    )
                }
            } else Modifier

            Box(
                modifier = Modifier
                    .zIndex(if (isDragging) 10f else 1f)
                    .offset {
                        val dx = if (isDragging) dragDelta.x else 0f
                        val dy = if (isDragging) dragDelta.y else 0f
                        IntOffset((baseOffsetX + dx).roundToInt(), (baseOffsetY + dy).roundToInt())
                    }
                    .size(itemWidthDp, itemHeightDp)
                    .then(dragMod),
                contentAlignment = Alignment.Center
            ) {
                when (item) {
                    is AppGridItem -> {
                        val appInfo = appsByPackage[item.packageName]
                        if (appInfo != null) {
                            val bmp = remember(appInfo.packageName, iconVersion) {
                                iconPackManager.getOrLoadIconAsync(appInfo.packageName, appInfo.activityName)
                            }
                            val badge = if (showNotificationBadges) (badgeCounts[appInfo.packageName] ?: 0) else 0
                            AppIconTile(
                                appInfo = appInfo,
                                iconBitmap = bmp,
                                iconSize = grid.iconSizeDp.dp,
                                iconShape = grid.iconShape,
                                frameStyle = grid.iconFrame,
                                showLabel = grid.showLabels,
                                badgeCount = badge,
                                customLabel = item.customLabel,
                                isEditMode = isEditMode,
                                showRemoveFromHome = true,
                                appRepository = appRepository,
                                onClick = {
                                    if (!isEditMode) onLaunchApp(appInfo.packageName, appInfo.activityName)
                                },
                                onRemoveFromHome = { onRemoveItem(item.id) },
                                onPinToDock = { onPinToDock(appInfo) },
                                onHideApp = { onHideApp(appInfo) }
                            )
                        }
                    }

                    is FolderGridItem -> {
                        FolderIconTile(
                            folder = item,
                            appsByPackage = appsByPackage,
                            iconPackManager = iconPackManager,
                            iconVersion = iconVersion,
                            iconSize = grid.iconSizeDp.dp,
                            iconShape = grid.iconShape,
                            frameStyle = grid.iconFrame,
                            showLabel = grid.showLabels,
                            badgeCounts = if (showNotificationBadges) badgeCounts else emptyMap(),
                            onClick = { onOpenFolder(item) }
                        )
                    }

                    is WidgetGridItem -> {
                        WidgetContainerView(
                            item = item,
                            widthDp = itemWidthDp,
                            heightDp = itemHeightDp,
                            isEditMode = isEditMode,
                            widgetHostManager = widgetHostManager,
                            onResize = { sx, sy -> onResizeWidget(item.id, sx, sy) },
                            onRemove = { onRemoveWidget(item.id, item.appWidgetId) }
                        )
                    }
                }
            }
        }
    }
}
