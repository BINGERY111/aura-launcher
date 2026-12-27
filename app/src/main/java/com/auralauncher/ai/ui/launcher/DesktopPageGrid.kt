package com.auralauncher.ai.ui.launcher

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.auralauncher.ai.data.AppRepository
import com.auralauncher.ai.data.IconPackManager
import com.auralauncher.ai.model.AppGridItem
import com.auralauncher.ai.model.AppInfo
import com.auralauncher.ai.model.AppShortcutItem
import com.auralauncher.ai.model.DesktopItem
import com.auralauncher.ai.model.DesktopPage
import com.auralauncher.ai.model.FolderGridItem
import com.auralauncher.ai.model.GridConfig
import com.auralauncher.ai.model.WidgetGridItem
import com.auralauncher.ai.system.WidgetHostManager
import com.auralauncher.ai.ui.theme.AuraCoral
import com.auralauncher.ai.ui.theme.AuraCyan
import com.auralauncher.ai.ui.theme.AuraMint
import com.auralauncher.ai.ui.theme.AuraViolet
import kotlinx.coroutines.TimeoutCancellationException
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class TopDropAction {
    NONE, PREV_PAGE, REMOVE, NEXT_PAGE
}

@Composable
fun DesktopPageGrid(
    page: DesktopPage,
    pageIndex: Int,
    totalPages: Int,
    protectedTopRows: Int,
    grid: GridConfig,
    appsByPackage: Map<String, AppInfo>,
    badgeCounts: Map<String, Int>,
    showNotificationBadges: Boolean,
    iconPackManager: IconPackManager,
    iconVersion: Int,
    appRepository: AppRepository,
    widgetHostManager: WidgetHostManager,
    isEditMode: Boolean,
    onDraggingChanged: (Boolean) -> Unit,
    onLaunchApp: (String, String) -> Unit,
    onOpenFolder: (FolderGridItem) -> Unit,
    onMoveOrMergeItem: (itemId: String, targetCol: Int, targetRow: Int, suggestedFolderName: String) -> Unit,
    onMoveItemToAdjacentPage: (itemId: String, deltaPage: Int) -> Unit,
    onDissolveFolder: (folderId: String) -> Unit,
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
    var pressedItemId by remember(page.id) { mutableStateOf<String?>(null) }
    var dragDelta by remember(page.id) { mutableStateOf(Offset.Zero) }
    var hoveredCell by remember(page.id) { mutableStateOf<Pair<Int, Int>?>(null) }
    var topDropAction by remember(page.id) { mutableStateOf(TopDropAction.NONE) }

    var menuItemId by remember(page.id) { mutableStateOf<String?>(null) }
    var menuShortcuts by remember(page.id) { mutableStateOf<List<AppShortcutItem>>(emptyList()) }

    DisposableEffect(page.id) {
        onDispose { onDraggingChanged(false) }
    }

    val draggingItem = remember(page.items, draggingItemId) {
        page.items.firstOrNull { it.id == draggingItemId }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val totalWidthPx = with(density) { maxWidth.toPx() }
        val cellWidthDp = maxWidth / grid.columns
        val cellHeightDp = maxHeight / grid.rows
        val cellWidthPx = with(density) { cellWidthDp.toPx() }
        val cellHeightPx = with(density) { cellHeightDp.toPx() }
        val topDropZoneHeightPx = with(density) { 64.dp.toPx() }

        // Alignment grid dots + glowing folder-merge / drop target highlight while dragging or in Edit Mode
        if (isEditMode || draggingItemId != null) {
            val minRow = protectedTopRows.coerceIn(0, (grid.rows - 1).coerceAtLeast(0))
            for (r in minRow until grid.rows) {
                for (c in 0 until grid.columns) {
                    val isHovered = topDropAction == TopDropAction.NONE && hoveredCell == (c to r)
                    val targetOccupant = if (isHovered && draggingItem != null) {
                        page.items.firstOrNull {
                            it.id != draggingItem.id &&
                                c >= it.col && c < it.col + it.spanX &&
                                r >= it.row && r < it.row + it.spanY
                        }
                    } else null
                    val willMergeIntoFolder = draggingItem is AppGridItem &&
                        (targetOccupant is AppGridItem || targetOccupant is FolderGridItem)

                    Box(
                        modifier = Modifier
                            .offset(x = cellWidthDp * c, y = cellHeightDp * r)
                            .size(cellWidthDp, cellHeightDp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isHovered) {
                            Box(
                                modifier = Modifier
                                    .size(cellWidthDp - 6.dp, cellHeightDp - 6.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(
                                        if (willMergeIntoFolder) AuraMint.copy(alpha = 0.22f)
                                        else AuraCyan.copy(alpha = 0.16f)
                                    )
                                    .border(
                                        width = if (willMergeIntoFolder) 2.2.dp else 1.5.dp,
                                        brush = Brush.linearGradient(
                                            if (willMergeIntoFolder) listOf(AuraMint, AuraCyan, AuraViolet)
                                            else listOf(AuraCyan, AuraCyan.copy(alpha = 0.6f))
                                        ),
                                        shape = RoundedCornerShape(22.dp)
                                    ),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                if (willMergeIntoFolder) {
                                    Row(
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xDD0B1E2E))
                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Rounded.CreateNewFolder,
                                            contentDescription = null,
                                            tint = AuraMint,
                                            modifier = Modifier.size(10.dp)
                                        )
                                        Spacer(Modifier.width(2.dp))
                                        Text(
                                            if (targetOccupant is FolderGridItem) "归入" else "归纳",
                                            color = AuraMint,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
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

        // Top Floating Drop Bar while dragging any App or Folder (Move to Prev/Next Page or Remove)
        AnimatedVisibility(
            visible = draggingItem != null && draggingItem !is WidgetGridItem,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(30f)
                .padding(top = 4.dp, start = 6.dp, end = 6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xE00A1224))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (pageIndex > 0) {
                    TopDropZonePill(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        label = "移至上一页",
                        active = topDropAction == TopDropAction.PREV_PAGE,
                        activeColor = AuraCyan
                    )
                }
                TopDropZonePill(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "从桌面移除",
                    active = topDropAction == TopDropAction.REMOVE,
                    activeColor = AuraCoral
                )
                TopDropZonePill(
                    icon = Icons.AutoMirrored.Rounded.ArrowForward,
                    label = if (pageIndex + 1 < totalPages) "移至下一页" else "移至新页面",
                    active = topDropAction == TopDropAction.NEXT_PAGE,
                    activeColor = AuraMint
                )
            }
        }

        for (item: DesktopItem in page.items) {
            val isDragging = draggingItemId == item.id
            val isPressed = pressedItemId == item.id
            val baseOffsetX = cellWidthPx * item.col
            val baseOffsetY = cellHeightPx * item.row
            val itemWidthDp = cellWidthDp * item.spanX
            val itemHeightDp = cellHeightDp * item.spanY

            val liftScale by animateFloatAsState(
                targetValue = if (isDragging) 1.15f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 460f),
                label = "dragLiftScale"
            )

            // Unified stationary pointerInput for Apps & Folders:
            // - Short tap -> Launch App / Open Folder
            // - Immediate swipe -> Yields cleanly to HorizontalPager & swipe-up drawer
            // - Hold & lift without moving -> Opens Quick Context Menu (Shortcuts / Dissolve Folder / Dock / Hide)
            // - Hold & drag -> Lifts item, moves freely, auto-merges App onto App/Folder, moves Folder freely, or drops onto top action bar!
            val unifiedGestureMod = if (item !is WidgetGridItem || isEditMode) {
                Modifier.pointerInput(
                    item.id, item.col, item.row, pageIndex, totalPages, protectedTopRows,
                    cellWidthPx, cellHeightPx, isEditMode
                ) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startPos = down.position
                        val slop = viewConfiguration.touchSlop
                        val holdMs = if (isEditMode) 170L else 330L

                        pressedItemId = item.id
                        var triggeredLongPress = false
                        var movedBeforeLongPress = false
                        var liftedBeforeLongPress = false

                        // Phase 1: Distinguish Tap vs Swipe vs Long-Press
                        try {
                            withTimeout(holdMs) {
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.firstOrNull()
                                    if (ch == null || !ch.pressed) {
                                        liftedBeforeLongPress = true
                                        break
                                    }
                                    val dist = hypot(ch.position.x - startPos.x, ch.position.y - startPos.y)
                                    if (dist > slop) {
                                        movedBeforeLongPress = true
                                        break
                                    }
                                }
                            }
                        } catch (_: TimeoutCancellationException) {
                            triggeredLongPress = true
                        }

                        pressedItemId = null

                        if (liftedBeforeLongPress && !movedBeforeLongPress) {
                            // Clean quick tap!
                            if (!isEditMode) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                when (item) {
                                    is AppGridItem -> {
                                        appsByPackage[item.packageName]?.let { a ->
                                            onLaunchApp(a.packageName, a.activityName)
                                        }
                                    }
                                    is FolderGridItem -> onOpenFolder(item)
                                    is WidgetGridItem -> Unit
                                }
                            }
                            return@awaitEachGesture
                        }

                        if (!triggeredLongPress) {
                            // User started swiping horizontally/vertically — do NOT consume so pager/drawer handles it
                            return@awaitEachGesture
                        }

                        // Phase 2: Long-Press Drag Activated!
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        draggingItemId = item.id
                        dragDelta = Offset.Zero
                        hoveredCell = item.col to item.row
                        topDropAction = TopDropAction.NONE
                        onDraggingChanged(true)

                        var maxDragDist = 0f
                        val minRow = protectedTopRows.coerceIn(0, (grid.rows - item.spanY).coerceAtLeast(0))

                        try {
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.firstOrNull()
                                if (ch == null || !ch.pressed) break
                                ch.consume()

                                val delta = ch.position - startPos
                                dragDelta = delta
                                val d = hypot(delta.x, delta.y)
                                if (d > maxDragDist) maxDragDist = d

                                val centerX = baseOffsetX + cellWidthPx * item.spanX * 0.5f + delta.x
                                val centerY = baseOffsetY + cellHeightPx * item.spanY * 0.5f + delta.y

                                // Detect top action drop zone if user drags to top edge (when moved noticeably)
                                if (item !is WidgetGridItem && maxDragDist > slop * 2f && centerY < topDropZoneHeightPx) {
                                    topDropAction = when {
                                        pageIndex > 0 && centerX < totalWidthPx * 0.33f -> TopDropAction.PREV_PAGE
                                        centerX > totalWidthPx * 0.67f -> TopDropAction.NEXT_PAGE
                                        else -> TopDropAction.REMOVE
                                    }
                                    hoveredCell = null
                                } else {
                                    topDropAction = TopDropAction.NONE
                                    val newCol = ((baseOffsetX + delta.x) / cellWidthPx).roundToInt()
                                        .coerceIn(0, (grid.columns - item.spanX).coerceAtLeast(0))
                                    val maxR = (grid.rows - item.spanY).coerceAtLeast(minRow)
                                    val newRow = ((baseOffsetY + delta.y) / cellHeightPx).roundToInt()
                                        .coerceIn(minRow, maxR)
                                    hoveredCell = newCol to newRow
                                }
                            }
                        } finally {
                            val finalTopAction = topDropAction
                            val finalCell = hoveredCell
                            draggingItemId = null
                            dragDelta = Offset.Zero
                            hoveredCell = null
                            topDropAction = TopDropAction.NONE
                            onDraggingChanged(false)

                            if (maxDragDist < slop * 1.6f && !isEditMode) {
                                // Long-pressed cleanly without dragging -> open Quick Context Menu!
                                if (item is AppGridItem) {
                                    menuShortcuts = appRepository.getAppShortcuts(item.packageName)
                                }
                                menuItemId = item.id
                            } else {
                                when (finalTopAction) {
                                    TopDropAction.PREV_PAGE -> onMoveItemToAdjacentPage(item.id, -1)
                                    TopDropAction.NEXT_PAGE -> onMoveItemToAdjacentPage(item.id, +1)
                                    TopDropAction.REMOVE -> onRemoveItem(item.id)
                                    TopDropAction.NONE -> {
                                        if (finalCell != null && (finalCell.first != item.col || finalCell.second != item.row)) {
                                            // Compute smart default folder name if merging two apps
                                            val suggestedName = computeSmartMergeFolderName(
                                                moving = item,
                                                page = page,
                                                targetCol = finalCell.first,
                                                targetRow = finalCell.second,
                                                appsByPackage = appsByPackage
                                            )
                                            onMoveOrMergeItem(item.id, finalCell.first, finalCell.second, suggestedName)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else Modifier

            // Stationary hit-test container at (baseOffsetX, baseOffsetY) so pointer coordinates never jump!
            Box(
                modifier = Modifier
                    .zIndex(if (isDragging) 20f else 1f)
                    .offset { IntOffset(baseOffsetX.roundToInt(), baseOffsetY.roundToInt()) }
                    .size(itemWidthDp, itemHeightDp)
                    .then(unifiedGestureMod),
                contentAlignment = Alignment.Center
            ) {
                // Visual layer transforms purely on GPU (translation + lift scale)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (isDragging) {
                                translationX = dragDelta.x
                                translationY = dragDelta.y
                                alpha = 0.94f
                            }
                            scaleX = liftScale
                            scaleY = liftScale
                        },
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
                                    enableTouchHandling = false,
                                    externalPressed = isPressed
                                )

                                AppContextDropdownMenu(
                                    expanded = menuItemId == item.id,
                                    appInfo = appInfo,
                                    shortcuts = menuShortcuts,
                                    showRemoveFromHome = true,
                                    appRepository = appRepository,
                                    onDismiss = { menuItemId = null },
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
                                enableTouchHandling = false,
                                externalPressed = isPressed
                            )

                            DropdownMenu(
                                expanded = menuItemId == item.id,
                                onDismissRequest = { menuItemId = null }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("打开并编辑「${item.name}」") },
                                    leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                                    onClick = { menuItemId = null; onOpenFolder(item) }
                                )
                                DropdownMenuItem(
                                    text = { Text("解散文件夹") },
                                    leadingIcon = { Icon(Icons.Rounded.Unarchive, contentDescription = null) },
                                    onClick = { menuItemId = null; onDissolveFolder(item.id) }
                                )
                                if (pageIndex > 0) {
                                    DropdownMenuItem(
                                        text = { Text("移到上一页") },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null) },
                                        onClick = { menuItemId = null; onMoveItemToAdjacentPage(item.id, -1) }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(if (pageIndex + 1 < totalPages) "移到下一页" else "移到新页面") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null) },
                                    onClick = { menuItemId = null; onMoveItemToAdjacentPage(item.id, +1) }
                                )
                                DropdownMenuItem(
                                    text = { Text("从桌面移除", color = AuraCoral) },
                                    leadingIcon = { Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = null, tint = AuraCoral) },
                                    onClick = { menuItemId = null; onRemoveItem(item.id) }
                                )
                            }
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
}

@Composable
private fun TopDropZonePill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) activeColor.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.08f))
            .border(
                width = if (active) 1.4.dp else 0.6.dp,
                color = if (active) activeColor else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = if (active) activeColor else Color.White.copy(alpha = 0.85f), modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            color = if (active) activeColor else Color.White.copy(alpha = 0.9f),
            fontSize = 11.5.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
        )
    }
}

private fun computeSmartMergeFolderName(
    moving: DesktopItem,
    page: DesktopPage,
    targetCol: Int,
    targetRow: Int,
    appsByPackage: Map<String, AppInfo>
): String {
    if (moving !is AppGridItem) return "新分类"
    val occupant = page.items.firstOrNull {
        it.id != moving.id && it is AppGridItem && it.col == targetCol && it.row == targetRow
    } as? AppGridItem ?: return "新分类"
    val a = appsByPackage[moving.packageName]
    val b = appsByPackage[occupant.packageName]
    return when {
        a != null && b != null && a.category == b.category -> a.category.displayName
        b != null -> b.category.displayName
        a != null -> a.category.displayName
        else -> "新分类"
    }
}
