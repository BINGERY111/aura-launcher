package com.auralauncher.ai.ui.launcher

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralauncher.ai.data.AppRepository
import com.auralauncher.ai.data.IconPackManager
import com.auralauncher.ai.model.AppInfo
import com.auralauncher.ai.model.AppShortcutItem
import com.auralauncher.ai.model.FolderGridItem
import com.auralauncher.ai.model.GridConfig
import com.auralauncher.ai.ui.theme.AuraCyan
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot

@Composable
fun FolderOverlay(
    folder: FolderGridItem,
    allApps: List<AppInfo>,
    appsByPackage: Map<String, AppInfo>,
    badgeCounts: Map<String, Int>,
    grid: GridConfig,
    iconPackManager: IconPackManager,
    iconVersion: Int,
    appRepository: AppRepository,
    onDismiss: () -> Unit,
    onLaunchApp: (String, String) -> Unit,
    onRename: (String) -> Unit,
    onRemoveApp: (String) -> Unit,
    onAddApp: (String) -> Unit,
    onPinToDock: (AppInfo) -> Unit,
    onHideApp: (AppInfo) -> Unit,
    onDragOutStart: (AppInfo, Offset) -> Unit = { _, _ -> },
    onDragOutExitedBounds: () -> Unit = {},
    onDragOutMove: (Offset) -> Unit = {},
    onDragOutEnd: (Offset) -> Unit = {},
    onDragOutCancel: () -> Unit = {}
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val edgeInsetPx = with(density) { 14.dp.toPx() }
    var editingName by remember(folder.id) { mutableStateOf(false) }
    var nameDraft by remember(folder.id, folder.name) { mutableStateOf(folder.name) }
    var pickingApps by remember(folder.id) { mutableStateOf(false) }

    // Folder drag-out tracking: unclipped ghost starts IMMEDIATELY on long-press so grid never clips it!
    var cardBoundsInRoot by remember(folder.id) { mutableStateOf(Rect.Zero) }
    var exitedFolder by remember(folder.id) { mutableStateOf(false) }
    var draggingPkg by remember(folder.id) { mutableStateOf<String?>(null) }
    var menuAppPkg by remember(folder.id) { mutableStateOf<String?>(null) }
    var menuShortcuts by remember(folder.id) { mutableStateOf<List<AppShortcutItem>>(emptyList()) }

    val latestOnDragOutStart by rememberUpdatedState(onDragOutStart)
    val latestOnDragOutExited by rememberUpdatedState(onDragOutExitedBounds)
    val latestOnDragOutMove by rememberUpdatedState(onDragOutMove)
    val latestOnDragOutEnd by rememberUpdatedState(onDragOutEnd)
    val latestOnDragOutCancel by rememberUpdatedState(onDragOutCancel)
    val latestOnLaunchApp by rememberUpdatedState(onLaunchApp)

    // Smooth spring morph animation when folder card pops open
    val cardScale = remember(folder.id) { Animatable(0.74f) }
    val cardAlpha = remember(folder.id) { Animatable(0f) }
    val cardOffsetY = remember(folder.id) { Animatable(48f) }

    LaunchedEffect(folder.id) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        launch {
            cardScale.animateTo(
                1f,
                spring(dampingRatio = 0.72f, stiffness = 420f)
            )
        }
        launch {
            cardAlpha.animateTo(1f, tween(180))
        }
        launch {
            cardOffsetY.animateTo(
                0f,
                spring(dampingRatio = 0.78f, stiffness = 420f)
            )
        }
    }

    val folderApps = remember(folder.appPackages, appsByPackage) {
        folder.appPackages.mapNotNull { appsByPackage[it] }
    }
    val accentColor = remember(folder.accentHex) { Color(folder.accentHex) }
    val borderBrush = remember(accentColor) {
        Brush.linearGradient(
            listOf(
                accentColor.copy(alpha = 0.75f),
                Color.White.copy(alpha = 0.22f),
                AuraCyan.copy(alpha = 0.65f)
            )
        )
    }

    val exitFade by animateFloatAsState(
        targetValue = if (exitedFolder) 0f else 1f,
        animationSpec = tween(150),
        label = "folderExitFade"
    )
    val exitScale by animateFloatAsState(
        targetValue = if (exitedFolder) 0.88f else 1f,
        animationSpec = tween(150),
        label = "folderExitScale"
    )
    val scrimColor by animateColorAsState(
        targetValue = if (exitedFolder) Color.Transparent else Color(0x9C050914),
        animationSpec = tween(150),
        label = "folderScrim"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(scrimColor)
            .then(
                if (exitedFolder) Modifier else Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        val shape = RoundedCornerShape(32.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth(0.89f)
                .heightIn(min = 160.dp, max = 500.dp)
                .onGloballyPositioned { coords ->
                    if (!exitedFolder) {
                        cardBoundsInRoot = coords.boundsInRoot()
                    }
                }
                .graphicsLayer {
                    scaleX = cardScale.value * exitScale
                    scaleY = cardScale.value * exitScale
                    alpha = cardAlpha.value * exitFade
                    translationY = cardOffsetY.value
                }
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xEB131D36), Color(0xEB0B1224))
                    )
                )
                .border(1.2.dp, borderBrush, shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (editingName) {
                        BasicTextField(
                            value = nameDraft,
                            onValueChange = { nameDraft = it.take(12) },
                            singleLine = true,
                            cursorBrush = SolidColor(AuraCyan),
                            textStyle = TextStyle(
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            onRename(nameDraft)
                            editingName = false
                        }) {
                            Icon(Icons.Rounded.Check, contentDescription = "保存名称", tint = AuraCyan)
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { editingName = true }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(accentColor)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = folder.name,
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        IconButton(onClick = { editingName = true }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "重命名", tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                        }
                    }

                    IconButton(onClick = { pickingApps = !pickingApps }) {
                        Icon(
                            if (pickingApps) Icons.Rounded.Check else Icons.Rounded.Add,
                            contentDescription = "添加应用",
                            tint = AuraCyan
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = Color.White.copy(alpha = 0.75f))
                    }
                }

                Spacer(Modifier.height(12.dp))

                AnimatedContent(
                    targetState = pickingApps,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "folderContentSwitch"
                ) { isPicking ->
                    if (isPicking) {
                        val candidates = remember(allApps, folder.appPackages) {
                            allApps.filterNot { it.packageName in folder.appPackages }
                        }
                        Column {
                            Text("点击应用添加到此文件夹", color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp)
                            Spacer(Modifier.height(8.dp))
                            LazyColumn(
                                modifier = Modifier.heightIn(max = 360.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(candidates, key = { it.componentKey }) { app ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { onAddApp(app.packageName) }
                                            .padding(vertical = 8.dp, horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(app.label, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                        Text(app.category.displayName, color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
                                        Spacer(Modifier.width(8.dp))
                                        Icon(Icons.Rounded.Add, contentDescription = null, tint = AuraCyan, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.heightIn(max = 380.dp)
                        ) {
                            itemsIndexed(folderApps, key = { _, a -> a.componentKey }) { idx, app ->
                                val bmp = remember(app.packageName, iconVersion) {
                                    iconPackManager.getOrLoadIconAsync(app.packageName, app.activityName)
                                }
                                // Staggered spring cascade pop-in for each app icon inside the folder
                                val itemScale = remember(folder.id, app.packageName) { Animatable(0.72f) }
                                val itemAlpha = remember(folder.id, app.packageName) { Animatable(0f) }
                                var tileRootOrigin by remember(folder.id, app.packageName) { mutableStateOf(Offset.Zero) }
                                val isDraggingThis = draggingPkg == app.packageName
                                LaunchedEffect(folder.id, app.packageName) {
                                    delay((idx.coerceAtMost(11)) * 18L)
                                    launch {
                                        itemScale.animateTo(
                                            1f,
                                            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 460f)
                                        )
                                    }
                                    launch { itemAlpha.animateTo(1f, tween(150)) }
                                }

                                Box(
                                    modifier = Modifier
                                        .onGloballyPositioned { coords ->
                                            tileRootOrigin = coords.positionInRoot()
                                        }
                                        .graphicsLayer {
                                            scaleX = itemScale.value
                                            scaleY = itemScale.value
                                            alpha = if (isDraggingThis) 0.22f else itemAlpha.value
                                        }
                                        .pointerInput(folder.id, app.packageName) {
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                val startPos = down.position
                                                val slop = viewConfiguration.touchSlop
                                                var movedBeforeHold = false
                                                var liftedBeforeHold = false

                                                val finishedBefore = withTimeoutOrNull(220L) {
                                                    while (true) {
                                                        val ev = awaitPointerEvent()
                                                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.firstOrNull()
                                                        if (ch == null || !ch.pressed) {
                                                            liftedBeforeHold = true
                                                            break
                                                        }
                                                        if (hypot(ch.position.x - startPos.x, ch.position.y - startPos.y) > slop) {
                                                            movedBeforeHold = true
                                                            break
                                                        }
                                                    }
                                                    true
                                                }
                                                val triggeredHold = finishedBefore == null

                                                if (liftedBeforeHold && !movedBeforeHold && !triggeredHold) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    latestOnLaunchApp(app.packageName, app.activityName)
                                                    return@awaitEachGesture
                                                }
                                                if (!triggeredHold) return@awaitEachGesture

                                                // Immediately launch UNCLIPPED floating ghost in CrossPageDragOverlay!
                                                // Never clipped by LazyVerticalGrid or dark folder card borders!
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                val dragStartOrigin = tileRootOrigin
                                                var lastRootPos = dragStartOrigin + startPos
                                                draggingPkg = app.packageName
                                                latestOnDragOutStart(app, lastRootPos)

                                                var maxDist = 0f
                                                var leftFolderBounds = false

                                                try {
                                                    while (true) {
                                                        val ev = awaitPointerEvent()
                                                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.firstOrNull()
                                                        if (ch == null || !ch.pressed) break
                                                        ch.consume()

                                                        val delta = ch.position - startPos
                                                        val d = hypot(delta.x, delta.y)
                                                        if (d > maxDist) maxDist = d

                                                        val rootPos = dragStartOrigin + ch.position
                                                        lastRootPos = rootPos
                                                        latestOnDragOutMove(rootPos)

                                                        if (!leftFolderBounds) {
                                                            val b = cardBoundsInRoot
                                                            // Trigger exit cleanly the instant the icon edge touches the folder border!
                                                            val touchingOrOutsideEdge = b.width > 1f && (
                                                                rootPos.x < b.left + edgeInsetPx ||
                                                                    rootPos.x > b.right - edgeInsetPx ||
                                                                    rootPos.y < b.top + edgeInsetPx ||
                                                                    rootPos.y > b.bottom - edgeInsetPx
                                                                )
                                                            if (touchingOrOutsideEdge) {
                                                                leftFolderBounds = true
                                                                exitedFolder = true
                                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                latestOnDragOutExited()
                                                            }
                                                        }
                                                    }
                                                } finally {
                                                    draggingPkg = null
                                                    if (leftFolderBounds) {
                                                        // Keep exitedFolder = true so FolderOverlay stays invisible during AnimatedVisibility teardown!
                                                        latestOnDragOutEnd(lastRootPos)
                                                    } else if (maxDist < slop * 1.6f) {
                                                        latestOnDragOutCancel()
                                                        menuShortcuts = appRepository.getAppShortcuts(app.packageName)
                                                        menuAppPkg = app.packageName
                                                    } else {
                                                        latestOnDragOutCancel()
                                                    }
                                                }
                                            }
                                        }
                                ) {
                                    AppIconTile(
                                        appInfo = app,
                                        iconBitmap = bmp,
                                        iconSize = 50.dp,
                                        iconShape = grid.iconShape,
                                        frameStyle = grid.iconFrame,
                                        showLabel = true,
                                        badgeCount = badgeCounts[app.packageName] ?: 0,
                                        enableTouchHandling = false
                                    )
                                    AppContextDropdownMenu(
                                        expanded = menuAppPkg == app.packageName,
                                        appInfo = app,
                                        shortcuts = menuShortcuts,
                                        showRemoveFromHome = true,
                                        appRepository = appRepository,
                                        onDismiss = { menuAppPkg = null },
                                        onRemoveFromHome = { onRemoveApp(app.packageName) },
                                        onPinToDock = { onPinToDock(app) },
                                        onHideApp = { onHideApp(app) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
