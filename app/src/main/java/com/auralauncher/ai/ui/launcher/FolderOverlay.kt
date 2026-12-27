package com.auralauncher.ai.ui.launcher

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralauncher.ai.data.AppRepository
import com.auralauncher.ai.data.IconPackManager
import com.auralauncher.ai.model.AppInfo
import com.auralauncher.ai.model.FolderGridItem
import com.auralauncher.ai.model.GridConfig
import com.auralauncher.ai.ui.theme.AuraCyan
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    onHideApp: (AppInfo) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var editingName by remember(folder.id) { mutableStateOf(false) }
    var nameDraft by remember(folder.id, folder.name) { mutableStateOf(folder.name) }
    var pickingApps by remember(folder.id) { mutableStateOf(false) }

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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x9C050914))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        val shape = RoundedCornerShape(32.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth(0.89f)
                .heightIn(min = 250.dp, max = 530.dp)
                .graphicsLayer {
                    scaleX = cardScale.value
                    scaleY = cardScale.value
                    alpha = cardAlpha.value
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
                                    modifier = Modifier.graphicsLayer {
                                        scaleX = itemScale.value
                                        scaleY = itemScale.value
                                        alpha = itemAlpha.value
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
                                        showRemoveFromHome = true,
                                        appRepository = appRepository,
                                        onClick = { onLaunchApp(app.packageName, app.activityName) },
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
