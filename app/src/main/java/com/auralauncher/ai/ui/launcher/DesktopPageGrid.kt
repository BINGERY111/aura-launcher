package com.auralauncher.ai.ui.launcher

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
import com.auralauncher.ai.ui.theme.AuraAmber
import com.auralauncher.ai.ui.theme.AuraBlue
import com.auralauncher.ai.ui.theme.AuraCoral
import com.auralauncher.ai.ui.theme.AuraCyan
import com.auralauncher.ai.ui.theme.AuraMint
import com.auralauncher.ai.ui.theme.AuraViolet
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class TopDropAction {
    NONE, PREV_PAGE, REMOVE, NEXT_PAGE
}

private val SlotMarqueeNormalBrush = Brush.sweepGradient(
    listOf(AuraCyan, Color.White, AuraBlue, AuraViolet, Color.Transparent, AuraCyan)
)
private val SlotMarqueeMergeBrush = Brush.sweepGradient(
    listOf(AuraMint, Color.White, AuraAmber, AuraCyan, Color.Transparent, AuraMint)
)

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
    onItemPressChanged: (Boolean) -> Unit = {},
    onCrossPageDragStart: (DesktopItem, Offset) -> Unit = { _, _ -> },
    onCrossPageDragMove: (Offset) -> Unit = {},
    onCrossPageDragEnd: (DesktopItem, String, Offset) -> Unit = { _, _, _ -> },
    onCrossPageDragCancel: () -> Unit = {},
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
    var isBetweenSlots by remember(page.id) { mutableStateOf(false) }
    var magneticPullOffset by remember(page.id) { mutableStateOf(Offset.Zero) }
    var topDropAction by remember(page.id) { mutableStateOf(TopDropAction.NONE) }

    var menuItemId by remember(page.id) { mutableStateOf<String?>(null) }
    var menuShortcuts by remember(page.id) { mutableStateOf<List<AppShortcutItem>>(emptyList()) }

    // Keep latest mutable props via rememberUpdatedState so active drag coroutines NEVER restart mid-drag!
    val latestPage by rememberUpdatedState(page)
    val latestIsEditMode by rememberUpdatedState(isEditMode)
    val latestTotalPages by rememberUpdatedState(totalPages)
    val latestProtectedRows by rememberUpdatedState(protectedTopRows)
    val latestAppsByPkg by rememberUpdatedState(appsByPackage)
    val latestOnCrossStart by rememberUpdatedState(onCrossPageDragStart)
    val latestOnCrossMove by rememberUpdatedState(onCrossPageDragMove)
    val latestOnCrossEnd by rememberUpdatedState(onCrossPageDragEnd)
    val latestOnCrossCancel by rememberUpdatedState(onCrossPageDragCancel)

    DisposableEffect(page.id) {
        onDispose {
            onItemPressChanged(false)
            onDraggingChanged(false)
        }
    }

    val draggingItem = remember(page.items, draggingItemId) {
        page.items.firstOrNull { it.id == draggingItemId }
    }

    // Active ONLY while dragging: 1 shared clock drives BOTH the neon running LED ring AND between-slots spin!
    val dragAnimAngleState: State<Float>? = if (draggingItemId != null) {
        val inf = rememberInfiniteTransition(label = "dragEffects")
        inf.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing), RepeatMode.Restart),
            label = "marqueeSpin"
        )
    } else null

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val totalWidthPx = with(density) { maxWidth.toPx() }
        val cellWidthDp = maxWidth / grid.columns
        val cellHeightDp = maxHeight / grid.rows
        val cellWidthPx = with(density) { cellWidthDp.toPx() }
        val cellHeightPx = with(density) { cellHeightDp.toPx() }
        val topDropZoneHeightPx = with(density) { 64.dp.toPx() }

        // Alignment grid dots + Glowing Running-Lights Marquee Ring when snapped onto a valid drop slot!
        if (isEditMode || draggingItemId != null) {
            val minRow = protectedTopRows.coerceIn(0, (grid.rows - 1).coerceAtLeast(0))
            for (r in minRow until grid.rows) {
                for (c in 0 until grid.columns) {
                    val isHoveredSlot = topDropAction == TopDropAction.NONE && hoveredCell == (c to r)
                    val isSnappedGlow = isHoveredSlot && !isBetweenSlots
                    val targetOccupant = if (isHoveredSlot && draggingItem != null) {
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
                        if (isSnappedGlow) {
                            // Surrounding flashing neon running-lights ring ("四周一圈灯绕着闪")
                            Box(
                                modifier = Modifier.size(cellWidthDp - 4.dp, cellHeightDp - 4.dp),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val angle = dragAnimAngleState?.value ?: 0f
                                    val rad = 22.dp.toPx()
                                    val w = size.width
                                    val h = size.height

                                    // Soft glowing fill
                                    drawRoundRect(
                                        color = (if (willMergeIntoFolder) AuraMint else AuraCyan).copy(alpha = 0.18f),
                                        cornerRadius = CornerRadius(rad, rad)
                                    )
                                    // Rotating neon chase light border
                                    rotate(angle) {
                                        drawRoundRect(
                                            brush = if (willMergeIntoFolder) SlotMarqueeMergeBrush else SlotMarqueeNormalBrush,
                                            cornerRadius = CornerRadius(rad, rad),
                                            style = Stroke(width = 3.2.dp.toPx())
                                        )
                                    }
                                    // 4 flashing chase LED beads orbiting along the perimeter!
                                    val ledColors = if (willMergeIntoFolder) {
                                        listOf(AuraMint, Color.White, AuraAmber, AuraCyan)
                                    } else {
                                        listOf(AuraCyan, Color.White, AuraViolet, AuraBlue)
                                    }
                                    for (b in 0 until 4) {
                                        val theta = ((angle + b * 90f) * PI / 180.0)
                                        val cx = w * 0.5f + cos(theta).toFloat() * (w * 0.46f)
                                        val cy = h * 0.5f + sin(theta).toFloat() * (h * 0.46f)
                                        val pulse = 0.65f + 0.35f * kotlin.math.abs(sin(theta * 2.0)).toFloat()
                                        drawCircle(
                                            color = ledColors[b].copy(alpha = pulse),
                                            radius = 4.2.dp.toPx(),
                                            center = Offset(cx.coerceIn(4f, w - 4f), cy.coerceIn(4f, h - 4f))
                                        )
                                    }
                                }

                                if (willMergeIntoFolder) {
                                    Row(
                                        modifier = Modifier
                                            .padding(top = 3.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xE6091C2B))
                                            .padding(horizontal = 6.dp, vertical = 1.dp),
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
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        } else if (isHoveredSlot) {
                            // Subtle guide preview while floating/spinning between two slots
                            Box(
                                modifier = Modifier
                                    .size(cellWidthDp - 12.dp, cellHeightDp - 12.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .border(1.dp, Color.White.copy(alpha = 0.32f), RoundedCornerShape(20.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .background(Color.White.copy(alpha = 0.24f), CircleShape)
                            )
                        }
                    }
                }
            }
        }

        // Top Floating Drop Bar while dragging any App or Folder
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
                    .background(Color(0xE60A1224))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(22.dp))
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
                targetValue = when {
                    isDragging && !isBetweenSlots -> 1.16f // slightly larger magnetic snap pop
                    isDragging -> 1.12f
                    else -> 1f
                },
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 460f),
                label = "dragLiftScale"
            )

            // Smooth elastic magnetic pull toward nearest slot center ("粘黏感")
            val pullX by animateFloatAsState(
                targetValue = if (isDragging) magneticPullOffset.x else 0f,
                animationSpec = spring(dampingRatio = 0.65f, stiffness = 380f),
                label = "stickyPullX"
            )
            val pullY by animateFloatAsState(
                targetValue = if (isDragging) magneticPullOffset.y else 0f,
                animationSpec = spring(dampingRatio = 0.65f, stiffness = 380f),
                label = "stickyPullY"
            )

            // Capture root position ONCE before any pager flip so dragging stays glued 1:1 to finger!
            var itemRootOrigin by remember(item.id, page.id) { mutableStateOf(Offset.Zero) }
            val useCrossPageGhost = item !is WidgetGridItem

            // CRITICAL v1.5.0/v1.7.0 FIX:
            // Uses `withTimeoutOrNull(holdMs)` to cleanly trigger long-press (since Compose's withTimeout
            // throws PointerEventTimeoutCancellationException). Also reports root finger coords to
            // CrossPageDragOverlay so dragging survives HorizontalPager flips & new-page creation!
            val unifiedGestureMod = if (item !is WidgetGridItem || isEditMode) {
                Modifier.pointerInput(item.id, item.col, item.row, pageIndex, cellWidthPx, cellHeightPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startPos = down.position
                        val slop = viewConfiguration.touchSlop
                        val holdMs = if (latestIsEditMode) 140L else 260L

                        pressedItemId = item.id
                        onItemPressChanged(true)
                        var movedBeforeLongPress = false
                        var liftedBeforeLongPress = false

                        val finishedBeforeTimeout = withTimeoutOrNull(holdMs) {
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
                            true
                        }
                        val triggeredLongPress = finishedBeforeTimeout == null

                        pressedItemId = null

                        if (liftedBeforeLongPress && !movedBeforeLongPress && !triggeredLongPress) {
                            onItemPressChanged(false)
                            if (!latestIsEditMode) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                when (item) {
                                    is AppGridItem -> {
                                        latestAppsByPkg[item.packageName]?.let { a ->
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
                            onItemPressChanged(false)
                            return@awaitEachGesture
                        }

                        // === Long-Press Drag Activated ===
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        val dragStartOrigin = itemRootOrigin
                        var lastRootFingerPos = dragStartOrigin + startPos
                        draggingItemId = item.id
                        dragDelta = Offset.Zero
                        magneticPullOffset = Offset.Zero
                        isBetweenSlots = false
                        hoveredCell = item.col to item.row
                        topDropAction = TopDropAction.NONE
                        onDraggingChanged(true)
                        if (useCrossPageGhost) {
                            latestOnCrossStart(item, lastRootFingerPos)
                        }

                        var maxDragDist = 0f
                        var lastSnappedCell: Pair<Int, Int>? = item.col to item.row
                        val minRow = latestProtectedRows.coerceIn(0, (grid.rows - item.spanY).coerceAtLeast(0))
                        val maxRow = (grid.rows - item.spanY).coerceAtLeast(minRow)
                        val maxCol = (grid.columns - item.spanX).coerceAtLeast(0)

                        try {
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.firstOrNull()
                                if (ch == null || !ch.pressed) break
                                ch.consume()

                                val delta = ch.position - startPos
                                dragDelta = delta
                                lastRootFingerPos = dragStartOrigin + ch.position
                                if (useCrossPageGhost) {
                                    latestOnCrossMove(lastRootFingerPos)
                                }
                                val d = hypot(delta.x, delta.y)
                                if (d > maxDragDist) maxDragDist = d

                                val centerX = baseOffsetX + cellWidthPx * item.spanX * 0.5f + delta.x
                                val centerY = baseOffsetY + cellHeightPx * item.spanY * 0.5f + delta.y

                                // Top drop action zone check
                                if (item !is WidgetGridItem && maxDragDist > slop * 2.2f && centerY < topDropZoneHeightPx) {
                                    topDropAction = when {
                                        pageIndex > 0 && centerX < totalWidthPx * 0.33f -> TopDropAction.PREV_PAGE
                                        centerX > totalWidthPx * 0.67f -> TopDropAction.NEXT_PAGE
                                        else -> TopDropAction.REMOVE
                                    }
                                    hoveredCell = null
                                    isBetweenSlots = false
                                    magneticPullOffset = Offset.Zero
                                } else {
                                    topDropAction = TopDropAction.NONE
                                    val rawColF = (baseOffsetX + delta.x) / cellWidthPx
                                    val rawRowF = (baseOffsetY + delta.y) / cellHeightPx
                                    val snapCol = rawColF.roundToInt().coerceIn(0, maxCol)
                                    val snapRow = rawRowF.roundToInt().coerceIn(minRow, maxRow)

                                    val errCol = rawColF - snapCol
                                    val errRow = rawRowF - snapRow
                                    val distFromCenter = hypot(errCol, errRow)

                                    val between = distFromCenter >= 0.27f && maxDragDist > slop * 1.5f
                                    isBetweenSlots = between
                                    hoveredCell = snapCol to snapRow

                                    if (!between) {
                                        // Magnetic sticky pull toward valid slot center!
                                        magneticPullOffset = Offset(
                                            x = -errCol * cellWidthPx * 0.32f,
                                            y = -errRow * cellHeightPx * 0.32f
                                        )
                                        if (lastSnappedCell != (snapCol to snapRow)) {
                                            lastSnappedCell = snapCol to snapRow
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    } else {
                                        // Floating between slots -> slight elastic stretch back
                                        magneticPullOffset = Offset.Zero
                                    }
                                }
                            }
                        } finally {
                            val finalTopAction = topDropAction
                            val finalCell = hoveredCell
                            draggingItemId = null
                            dragDelta = Offset.Zero
                            magneticPullOffset = Offset.Zero
                            isBetweenSlots = false
                            hoveredCell = null
                            topDropAction = TopDropAction.NONE
                            onItemPressChanged(false)
                            onDraggingChanged(false)

                            if (maxDragDist < slop * 1.6f && !latestIsEditMode) {
                                // Long-press without dragging -> open Quick Context Menu!
                                if (useCrossPageGhost) {
                                    latestOnCrossCancel()
                                }
                                if (item is AppGridItem) {
                                    menuShortcuts = appRepository.getAppShortcuts(item.packageName)
                                }
                                menuItemId = item.id
                            } else if (useCrossPageGhost) {
                                latestOnCrossEnd(item, finalTopAction.name, lastRootFingerPos)
                            } else {
                                when (finalTopAction) {
                                    TopDropAction.PREV_PAGE -> onMoveItemToAdjacentPage(item.id, -1)
                                    TopDropAction.NEXT_PAGE -> onMoveItemToAdjacentPage(item.id, +1)
                                    TopDropAction.REMOVE -> onRemoveItem(item.id)
                                    TopDropAction.NONE -> {
                                        if (finalCell != null && (finalCell.first != item.col || finalCell.second != item.row)) {
                                            val suggestedName = computeSmartMergeFolderName(
                                                moving = item,
                                                page = latestPage,
                                                targetCol = finalCell.first,
                                                targetRow = finalCell.second,
                                                appsByPackage = latestAppsByPkg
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

            // Stationary hit-test box so local drag coordinates stay rock-solid!
            Box(
                modifier = Modifier
                    .zIndex(if (isDragging) 25f else 1f)
                    .offset { IntOffset(baseOffsetX.roundToInt(), baseOffsetY.roundToInt()) }
                    .size(itemWidthDp, itemHeightDp)
                    .onGloballyPositioned { coords ->
                        itemRootOrigin = coords.positionInRoot()
                    }
                    .then(unifiedGestureMod),
                contentAlignment = Alignment.Center
            ) {
                // Visual GPU transform layer: ghost is drawn in CrossPageDragOverlay for apps/folders,
                // leaving a subtle dimmed placeholder at the source cell until dropped!
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (isDragging && useCrossPageGhost) {
                                alpha = 0.2f
                            } else if (isDragging) {
                                translationX = dragDelta.x + pullX
                                translationY = dragDelta.y + pullY
                                alpha = 0.95f
                                rotationZ = if (isBetweenSlots) {
                                    dragAnimAngleState?.value ?: 0f
                                } else 0f
                            }
                            scaleX = if (isDragging && !useCrossPageGhost) liftScale else 1f
                            scaleY = if (isDragging && !useCrossPageGhost) liftScale else 1f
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
