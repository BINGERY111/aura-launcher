package com.auralauncher.ai.ui.launcher

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.auralauncher.ai.data.DesktopRepository
import com.auralauncher.ai.model.AppGridItem
import com.auralauncher.ai.model.FolderGridItem
import com.auralauncher.ai.ui.theme.AuraAmber
import com.auralauncher.ai.ui.theme.AuraBlue
import com.auralauncher.ai.ui.theme.AuraCyan
import com.auralauncher.ai.ui.theme.AuraMint
import com.auralauncher.ai.ui.theme.AuraViolet
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private val CrossMarqueeNormalBrush = Brush.sweepGradient(
    listOf(AuraCyan, Color.White, AuraBlue, AuraViolet, Color.Transparent, AuraCyan)
)
private val CrossMarqueeMergeBrush = Brush.sweepGradient(
    listOf(AuraMint, Color.White, AuraAmber, AuraCyan, Color.Transparent, AuraMint)
)

/**
 * Computes target grid (col, row) and between-slot spin state from root window coordinates.
 */
fun mapRootPosToGridCell(
    fingerRootPos: Offset,
    gridBounds: androidx.compose.ui.geometry.Rect,
    columns: Int,
    rows: Int,
    minRow: Int
): Triple<Int, Int, Boolean> {
    if (gridBounds.width <= 1f || gridBounds.height <= 1f) {
        return Triple(0, minRow, false)
    }
    val cellW = gridBounds.width / columns
    val cellH = gridBounds.height / rows
    val relX = fingerRootPos.x - gridBounds.left
    val relY = fingerRootPos.y - gridBounds.top
    val rawColF = (relX / cellW) - 0.5f
    val rawRowF = (relY / cellH) - 0.5f
    val maxRow = (rows - 1).coerceAtLeast(minRow)
    val snapCol = rawColF.roundToInt().coerceIn(0, (columns - 1).coerceAtLeast(0))
    val snapRow = rawRowF.roundToInt().coerceIn(minRow.coerceAtMost(maxRow), maxRow)
    val dist = hypot(rawColF - snapCol, rawRowF - snapRow)
    return Triple(snapCol, snapRow, dist >= 0.28f)
}

/**
 * Root-level floating overlay rendered during ANY cross-page or folder-exit drag session.
 * Survives HorizontalPager flips AND FolderOverlay visual fade-out without losing touch tracking!
 */
@Composable
fun CrossPageDragOverlay(
    viewModel: LauncherViewModel,
    modifier: Modifier = Modifier
) {
    val dragSession by viewModel.activeDrag.collectAsState()
    val session = dragSession ?: return

    val layout by viewModel.layout.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val appsByPackage by viewModel.appsByPackage.collectAsState()
    val badgeCounts by viewModel.badgeCounts.collectAsState()
    val iconVersion by viewModel.iconVersion.collectAsState()
    val currentPage by viewModel.currentPage.collectAsState()

    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val grid = settings.grid
    val pageCount = layout.pages.size.coerceAtLeast(1)

    val inf = rememberInfiniteTransition(label = "crossDragAnim")
    val spinAngle by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing), RepeatMode.Restart),
        label = "crossMarqueeSpin"
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize().zIndex(60f)) {
        val screenW = with(density) { maxWidth.toPx() }
        val edgeThresholdPx = with(density) { 44.dp.toPx() }

        val finger = session.fingerRootPos
        val edgeDir = when {
            finger.x < edgeThresholdPx && currentPage > 0 -> EdgeFlipDirection.LEFT
            finger.x > screenW - edgeThresholdPx -> EdgeFlipDirection.RIGHT
            else -> EdgeFlipDirection.NONE
        }

        val canFlipRight = currentPage + 1 < pageCount || !session.createdTrailingPage
        val effectiveEdge = if (edgeDir == EdgeFlipDirection.RIGHT && !canFlipRight) {
            EdgeFlipDirection.NONE
        } else edgeDir

        // Smooth dwell debounce (~480ms) before flipping to previous/next page or creating 1 new trailing page!
        LaunchedEffect(effectiveEdge, currentPage, session.createdTrailingPage) {
            if (effectiveEdge == EdgeFlipDirection.NONE) return@LaunchedEffect
            delay(480L)
            val flippedTo = viewModel.triggerEdgeFlip(effectiveEdge)
            if (flippedTo != null) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }

        // Visual glowing edge auto-flip indicators!
        if (edgeDir == EdgeFlipDirection.LEFT) {
            EdgeFlipGlowBar(
                isLeft = true,
                label = "← 第 ${currentPage} 页",
                accent = AuraCyan,
                modifier = Modifier.align(Alignment.CenterStart)
            )
        } else if (edgeDir == EdgeFlipDirection.RIGHT) {
            val isNewPage = currentPage + 1 >= pageCount
            EdgeFlipGlowBar(
                isLeft = false,
                label = when {
                    !isNewPage -> "第 ${currentPage + 2} 页 →"
                    !session.createdTrailingPage -> "新建一页 →"
                    else -> "最多+1页"
                },
                accent = if (isNewPage && session.createdTrailingPage) AuraAmber else AuraMint,
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }

        // Render live slot alignment dots + flashing marquee ring on the CURRENT visible page!
        val gridBounds = viewModel.gridBoundsInRoot
        val minRow = if (currentPage == 0) {
            DesktopRepository.protectedPageZeroRows(grid, settings.showClockHeader)
        } else 0
        val (snapCol, snapRow, isBetweenSlots) = if (gridBounds.width > 1f && gridBounds.height > 1f) {
            mapRootPosToGridCell(finger, gridBounds, grid.columns, grid.rows, minRow)
        } else Triple(0, minRow, false)

        if (gridBounds.width > 1f && gridBounds.height > 1f && edgeDir == EdgeFlipDirection.NONE) {
            val cellW = gridBounds.width / grid.columns
            val cellH = gridBounds.height / grid.rows
            val currentPageObj = layout.pages.getOrNull(currentPage)
            val movingId = (session.origin as? CrossPageDragOrigin.DesktopItemOrigin)?.item?.id
            val occupant = currentPageObj?.items?.firstOrNull {
                it.id != movingId &&
                    snapCol >= it.col && snapCol < it.col + it.spanX &&
                    snapRow >= it.row && snapRow < it.row + it.spanY
            }
            val isAppMoving = session.origin is CrossPageDragOrigin.FolderAppOrigin ||
                (session.origin as? CrossPageDragOrigin.DesktopItemOrigin)?.item is AppGridItem
            val willMerge = isAppMoving && (occupant is AppGridItem || occupant is FolderGridItem)

            // Alignment grid dots + active neon chase light ring
            val cellWDp = with(density) { cellW.toDp() }
            val cellHDp = with(density) { cellH.toDp() }
            val targetX = gridBounds.left + snapCol * cellW
            val targetY = gridBounds.top + snapRow * cellH

            Box(
                modifier = Modifier
                    .offset { IntOffset(targetX.roundToInt(), targetY.roundToInt()) }
                    .size(cellWDp, cellHDp),
                contentAlignment = Alignment.TopCenter
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(2.dp)) {
                    val rad = 22.dp.toPx()
                    val w = size.width
                    val h = size.height
                    drawRoundRect(
                        color = (if (willMerge) AuraMint else AuraCyan).copy(alpha = if (isBetweenSlots) 0.08f else 0.22f),
                        cornerRadius = CornerRadius(rad, rad)
                    )
                    rotate(spinAngle) {
                        drawRoundRect(
                            brush = if (willMerge) CrossMarqueeMergeBrush else CrossMarqueeNormalBrush,
                            cornerRadius = CornerRadius(rad, rad),
                            style = Stroke(width = if (isBetweenSlots) 1.8.dp.toPx() else 3.2.dp.toPx())
                        )
                    }
                    if (!isBetweenSlots) {
                        val cols = if (willMerge) listOf(AuraMint, Color.White, AuraAmber, AuraCyan)
                        else listOf(AuraCyan, Color.White, AuraViolet, AuraBlue)
                        for (b in 0 until 4) {
                            val theta = ((spinAngle + b * 90f) * PI / 180.0)
                            val cx = w * 0.5f + cos(theta).toFloat() * (w * 0.46f)
                            val cy = h * 0.5f + sin(theta).toFloat() * (h * 0.46f)
                            val pulse = 0.65f + 0.35f * abs(sin(theta * 2.0)).toFloat()
                            drawCircle(
                                color = cols[b].copy(alpha = pulse),
                                radius = 4.2.dp.toPx(),
                                center = Offset(cx.coerceIn(4f, w - 4f), cy.coerceIn(4f, h - 4f))
                            )
                        }
                    }
                }
                if (willMerge && !isBetweenSlots) {
                    Row(
                        modifier = Modifier
                            .padding(top = 3.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xE6091C2B))
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, tint = AuraMint, modifier = Modifier.size(10.dp))
                        Spacer(Modifier.width(2.dp))
                        Text(
                            if (occupant is FolderGridItem) "归入" else "归纳",
                            color = AuraMint,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Draw the lifted, finger-following floating icon ghost!
        val ghostHalfPx = with(density) { 42.dp.toPx() }
        val pullX = if (gridBounds.width > 1f && !isBetweenSlots && edgeDir == EdgeFlipDirection.NONE) {
            val cellW = gridBounds.width / grid.columns
            val slotCenterX = gridBounds.left + (snapCol + 0.5f) * cellW
            (slotCenterX - finger.x) * 0.24f
        } else 0f
        val pullY = if (gridBounds.height > 1f && !isBetweenSlots && edgeDir == EdgeFlipDirection.NONE) {
            val cellH = gridBounds.height / grid.rows
            val slotCenterY = gridBounds.top + (snapRow + 0.5f) * cellH
            (slotCenterY - finger.y) * 0.24f
        } else 0f

        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (finger.x + pullX - ghostHalfPx).roundToInt(),
                        (finger.y + pullY - ghostHalfPx).roundToInt()
                    )
                }
                .size(84.dp)
                .graphicsLayer {
                    scaleX = if (isBetweenSlots) 1.12f else 1.18f
                    scaleY = if (isBetweenSlots) 1.12f else 1.18f
                    rotationZ = if (isBetweenSlots) spinAngle else 0f
                    alpha = 0.96f
                },
            contentAlignment = Alignment.Center
        ) {
            when (val origin = session.origin) {
                is CrossPageDragOrigin.FolderAppOrigin -> {
                    val bmp = remember(origin.appInfo.packageName, iconVersion) {
                        viewModel.iconPackManager.getOrLoadIconAsync(origin.appInfo.packageName, origin.appInfo.activityName)
                    }
                    AppIconTile(
                        appInfo = origin.appInfo,
                        iconBitmap = bmp,
                        iconSize = grid.iconSizeDp.dp,
                        iconShape = grid.iconShape,
                        frameStyle = grid.iconFrame,
                        showLabel = grid.showLabels,
                        badgeCount = badgeCounts[origin.appInfo.packageName] ?: 0,
                        enableTouchHandling = false
                    )
                }
                is CrossPageDragOrigin.DesktopItemOrigin -> {
                    when (val item = origin.item) {
                        is AppGridItem -> {
                            val appInfo = appsByPackage[item.packageName]
                            if (appInfo != null) {
                                val bmp = remember(appInfo.packageName, iconVersion) {
                                    viewModel.iconPackManager.getOrLoadIconAsync(appInfo.packageName, appInfo.activityName)
                                }
                                AppIconTile(
                                    appInfo = appInfo,
                                    iconBitmap = bmp,
                                    iconSize = grid.iconSizeDp.dp,
                                    iconShape = grid.iconShape,
                                    frameStyle = grid.iconFrame,
                                    showLabel = grid.showLabels,
                                    badgeCount = badgeCounts[appInfo.packageName] ?: 0,
                                    customLabel = item.customLabel,
                                    enableTouchHandling = false
                                )
                            }
                        }
                        is FolderGridItem -> {
                            FolderIconTile(
                                folder = item,
                                appsByPackage = appsByPackage,
                                iconPackManager = viewModel.iconPackManager,
                                iconVersion = iconVersion,
                                iconSize = grid.iconSizeDp.dp,
                                iconShape = grid.iconShape,
                                frameStyle = grid.iconFrame,
                                showLabel = grid.showLabels,
                                badgeCounts = badgeCounts,
                                enableTouchHandling = false
                            )
                        }
                        else -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun EdgeFlipGlowBar(
    isLeft: Boolean,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val brush = if (isLeft) {
        Brush.horizontalGradient(listOf(accent.copy(alpha = 0.55f), Color.Transparent))
    } else {
        Brush.horizontalGradient(listOf(Color.Transparent, accent.copy(alpha = 0.55f)))
    }
    Box(
        modifier = modifier
            .width(56.dp)
            .fillMaxHeight(0.75f)
            .clip(RoundedCornerShape(if (isLeft) 0.dp else 20.dp, if (isLeft) 20.dp else 0.dp, if (isLeft) 20.dp else 0.dp, if (isLeft) 0.dp else 20.dp))
            .background(brush)
            .border(
                width = 1.dp,
                color = accent.copy(alpha = 0.7f),
                shape = RoundedCornerShape(if (isLeft) 0.dp else 20.dp, if (isLeft) 20.dp else 0.dp, if (isLeft) 20.dp else 0.dp, if (isLeft) 0.dp else 20.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = when {
                    label.startsWith("新建") -> Icons.Rounded.Add
                    isLeft -> Icons.AutoMirrored.Rounded.ArrowBack
                    else -> Icons.AutoMirrored.Rounded.ArrowForward
                },
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}
