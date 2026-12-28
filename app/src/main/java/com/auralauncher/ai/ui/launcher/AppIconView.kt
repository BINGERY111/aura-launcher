package com.auralauncher.ai.ui.launcher

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralauncher.ai.data.AppRepository
import com.auralauncher.ai.data.IconPackManager
import com.auralauncher.ai.model.AppInfo
import com.auralauncher.ai.model.AppShortcutItem
import com.auralauncher.ai.model.FolderGridItem
import com.auralauncher.ai.model.IconFrameStyle
import com.auralauncher.ai.model.IconShape
import com.auralauncher.ai.ui.theme.AuraAmber
import com.auralauncher.ai.ui.theme.AuraBlue
import com.auralauncher.ai.ui.theme.AuraCoral
import com.auralauncher.ai.ui.theme.AuraCyan
import com.auralauncher.ai.ui.theme.AuraMint
import com.auralauncher.ai.ui.theme.AuraViolet
import com.auralauncher.ai.ui.theme.LocalIconFrameSpinState
import kotlinx.coroutines.delay

fun iconShapeToCompose(shape: IconShape): Shape = when (shape) {
    IconShape.SQUIRCLE -> RoundedCornerShape(28)
    IconShape.ROUNDED -> RoundedCornerShape(18)
    IconShape.CIRCLE -> CircleShape
    IconShape.TEARDROP -> RoundedCornerShape(
        topStartPercent = 50,
        topEndPercent = 50,
        bottomEndPercent = 14,
        bottomStartPercent = 50
    )
}

private val GlassBorderBrush = Brush.linearGradient(listOf(Color(0xCCFFFFFF), Color(0x33FFFFFF), Color(0x8856CCF2)))
private val NeonSweepBrush = Brush.sweepGradient(listOf(AuraCyan, AuraBlue, Color(0xFFFF2E93), AuraViolet, AuraCyan))
private val AuroraSweepBrush = Brush.sweepGradient(listOf(AuraMint, AuraCyan, AuraViolet, AuraMint))
private val RainbowSweepBrush = Brush.sweepGradient(
    listOf(Color(0xFFFF5E7E), Color(0xFFFFB84D), Color(0xFF5EEAD4), Color(0xFF38BDF8), Color(0xFFA855F7), Color(0xFFFF5E7E))
)
private val GoldLinearBrush = Brush.linearGradient(
    listOf(Color(0xFFFFF1B8), Color(0xFFD4AF37), Color(0xFF8A6518), Color(0xFFFFE082))
)
private val SakuraFillBrush = Brush.linearGradient(listOf(Color(0x55FF85B3), Color(0x44C084FC)))
private val SakuraBorderBrush = Brush.linearGradient(listOf(Color(0xFFFFB7D5), Color(0xFFE879F9)))
private val StarlightSweepBrush = Brush.sweepGradient(listOf(Color.White, AuraCyan, Color.Transparent, AuraViolet, Color.White))

@Composable
fun FramedIconSurface(
    iconSize: Dp,
    iconShape: IconShape,
    frameStyle: IconFrameStyle,
    animate: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val shape = iconShapeToCompose(iconShape)
    // Uses ONE shared CompositionLocal animation clock, read strictly inside Canvas draw lambda (0 recompositions!)
    val sharedSpinState = if (animate) LocalIconFrameSpinState.current else null
    val outerSize = if (frameStyle == IconFrameStyle.NONE) iconSize else iconSize + 7.dp

    Box(
        modifier = modifier.size(outerSize),
        contentAlignment = Alignment.Center
    ) {
        if (frameStyle != IconFrameStyle.NONE) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val angle = sharedSpinState?.value ?: 35f
                val corner = when (iconShape) {
                    IconShape.CIRCLE -> w / 2f
                    IconShape.SQUIRCLE -> w * 0.30f
                    IconShape.ROUNDED -> w * 0.20f
                    IconShape.TEARDROP -> w * 0.34f
                }

                when (frameStyle) {
                    IconFrameStyle.GLASS_FROST -> {
                        drawRoundRect(color = Color(0x40FFFFFF), cornerRadius = CornerRadius(corner, corner))
                        drawRoundRect(brush = GlassBorderBrush, cornerRadius = CornerRadius(corner, corner), style = Stroke(width = 3.2f))
                    }

                    IconFrameStyle.NEON_CYBER -> {
                        rotate(angle) {
                            drawRoundRect(brush = NeonSweepBrush, cornerRadius = CornerRadius(corner, corner), style = Stroke(width = 4.6f))
                        }
                        drawRoundRect(color = AuraCyan.copy(alpha = 0.14f), cornerRadius = CornerRadius(corner, corner))
                    }

                    IconFrameStyle.AURORA_GLOW -> {
                        rotate(angle * 0.7f) {
                            drawRoundRect(brush = AuroraSweepBrush, cornerRadius = CornerRadius(corner, corner), style = Stroke(width = 5.0f))
                        }
                        drawRoundRect(color = AuraMint.copy(alpha = 0.12f), cornerRadius = CornerRadius(corner, corner))
                    }

                    IconFrameStyle.RAINBOW_PRISM -> {
                        rotate(angle) {
                            drawRoundRect(brush = RainbowSweepBrush, cornerRadius = CornerRadius(corner, corner), style = Stroke(width = 4.8f))
                        }
                    }

                    IconFrameStyle.GOLD_LUXURY -> {
                        drawRoundRect(color = Color(0x9914110A), cornerRadius = CornerRadius(corner, corner))
                        drawRoundRect(brush = GoldLinearBrush, cornerRadius = CornerRadius(corner, corner), style = Stroke(width = 4.6f))
                    }

                    IconFrameStyle.SAKURA_DREAM -> {
                        drawRoundRect(brush = SakuraFillBrush, cornerRadius = CornerRadius(corner, corner))
                        drawRoundRect(brush = SakuraBorderBrush, cornerRadius = CornerRadius(corner, corner), style = Stroke(width = 4.0f))
                        drawCircle(Color(0xEEFFE4F0), radius = 4.2f, center = Offset(w * 0.16f, h * 0.14f))
                        drawCircle(Color(0xCCFFD1E8), radius = 2.8f, center = Offset(w * 0.86f, h * 0.84f))
                    }

                    IconFrameStyle.MECHA_TECH -> {
                        drawRoundRect(color = Color(0x77091528), cornerRadius = CornerRadius(12f, 12f))
                        val len = w * 0.24f
                        val st = 4.6f
                        val c = AuraCyan
                        drawLine(c, Offset(2f, len), Offset(2f, 2f), st)
                        drawLine(c, Offset(2f, 2f), Offset(len, 2f), st)
                        drawLine(c, Offset(w - len, 2f), Offset(w - 2f, 2f), st)
                        drawLine(c, Offset(w - 2f, 2f), Offset(w - 2f, len), st)
                        drawLine(c, Offset(2f, h - len), Offset(2f, h - 2f), st)
                        drawLine(c, Offset(2f, h - 2f), Offset(len, h - 2f), st)
                        drawLine(c, Offset(w - len, h - 2f), Offset(w - 2f, h - 2f), st)
                        drawLine(c, Offset(w - 2f, h - len), Offset(w - 2f, h - 2f), st)
                        drawCircle(AuraCoral, radius = 3.2f, center = Offset(w * 0.5f, 3f))
                    }

                    IconFrameStyle.PIXEL_ARCADE -> {
                        drawRect(Color(0x99120A24), topLeft = Offset(1f, 1f), size = Size(w - 2f, h - 2f))
                        drawRect(AuraAmber, topLeft = Offset(2f, 2f), size = Size(w - 4f, h - 4f), style = Stroke(3.6f))
                        drawRect(AuraCyan, topLeft = Offset(6f, 6f), size = Size(w - 12f, h - 12f), style = Stroke(2.2f))
                    }

                    IconFrameStyle.STARLIGHT_RING -> {
                        drawRoundRect(color = Color(0x660B1126), cornerRadius = CornerRadius(corner, corner))
                        rotate(angle) {
                            drawRoundRect(brush = StarlightSweepBrush, cornerRadius = CornerRadius(corner, corner), style = Stroke(width = 3.8f))
                        }
                        drawCircle(Color.White, radius = 3.8f, center = Offset(w * 0.85f, h * 0.14f))
                        drawCircle(AuraCyan, radius = 2.6f, center = Offset(w * 0.14f, h * 0.82f))
                    }

                    IconFrameStyle.NONE -> Unit
                }
            }
        }

        Box(
            modifier = Modifier
                .size(iconSize)
                .clip(shape)
                .background(Color(0x2AFFFFFF)),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppIconTile(
    appInfo: AppInfo,
    iconBitmap: ImageBitmap?,
    iconSize: Dp,
    iconShape: IconShape,
    frameStyle: IconFrameStyle = IconFrameStyle.NEON_CYBER,
    showLabel: Boolean,
    badgeCount: Int,
    modifier: Modifier = Modifier,
    customLabel: String? = null,
    isEditMode: Boolean = false,
    enableTouchHandling: Boolean = true,
    animate: Boolean = true,
    showTextShadow: Boolean = true,
    externalPressed: Boolean = false,
    showRemoveFromHome: Boolean = false,
    showAddToHome: Boolean = false,
    showRemoveFromDock: Boolean = false,
    appRepository: AppRepository? = null,
    onClick: () -> Unit = {},
    onRemoveFromHome: (() -> Unit)? = null,
    onAddToHome: (() -> Unit)? = null,
    onPinToDock: (() -> Unit)? = null,
    onRemoveFromDock: (() -> Unit)? = null,
    onHideApp: (() -> Unit)? = null
) {
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val internalPressed by interactionSource.collectIsPressedAsState()
    val pressed = internalPressed || externalPressed
    var tapPulseTick by remember { mutableIntStateOf(0) }
    var pulsing by remember { mutableStateOf(false) }

    LaunchedEffect(tapPulseTick) {
        if (tapPulseTick > 0) {
            pulsing = true
            delay(180)
            pulsing = false
        }
    }

    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.86f
            pulsing -> 1.09f
            else -> 1f
        },
        animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "iconBounceScale"
    )

    val wiggleAngle = if (isEditMode) {
        val inf = rememberInfiniteTransition(label = "editWiggle")
        val phaseShift = (appInfo.packageName.hashCode() % 3) * 40
        val rot by inf.animateFloat(
            initialValue = -2.1f,
            targetValue = 2.1f,
            animationSpec = infiniteRepeatable(tween(240 + phaseShift, easing = LinearEasing), RepeatMode.Reverse),
            label = "wiggleRot"
        )
        rot
    } else 0f

    var showMenu by remember { mutableStateOf(false) }
    var shortcuts by remember { mutableStateOf<List<AppShortcutItem>>(emptyList()) }

    val clickMod = if (enableTouchHandling) {
        Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                tapPulseTick++
                onClick()
            },
            onLongClick = {
                if (!isEditMode) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    shortcuts = appRepository?.getAppShortcuts(appInfo.packageName).orEmpty()
                    showMenu = true
                }
            }
        )
    } else Modifier

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationZ = wiggleAngle
            }
            .then(clickMod),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                FramedIconSurface(
                    iconSize = iconSize,
                    iconShape = iconShape,
                    frameStyle = frameStyle,
                    animate = animate
                ) {
                    if (iconBitmap != null) {
                        Image(
                            bitmap = iconBitmap,
                            contentDescription = customLabel ?: appInfo.label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Apps,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(iconSize * 0.5f)
                        )
                    }
                }

                if (badgeCount > 0) {
                    BadgePill(count = badgeCount, modifier = Modifier.offset(x = 3.dp, y = (-3).dp))
                }
            }

            if (showLabel) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = customLabel ?: appInfo.label,
                    color = Color.White,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    style = if (showTextShadow) {
                        TextStyle(
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.78f),
                                offset = Offset(0f, 1.5f),
                                blurRadius = 4f
                            )
                        )
                    } else {
                        TextStyle.Default
                    },
                    modifier = Modifier.widthIn(max = 72.dp)
                )
            }
        }

        if (enableTouchHandling) {
            AppContextDropdownMenu(
                expanded = showMenu,
                appInfo = appInfo,
                shortcuts = shortcuts,
                showAddToHome = showAddToHome,
                showRemoveFromHome = showRemoveFromHome,
                showRemoveFromDock = showRemoveFromDock,
                appRepository = appRepository,
                onDismiss = { showMenu = false },
                onAddToHome = onAddToHome,
                onRemoveFromHome = onRemoveFromHome,
                onPinToDock = onPinToDock,
                onRemoveFromDock = onRemoveFromDock,
                onHideApp = onHideApp
            )
        }
    }
}

@Composable
fun AppContextDropdownMenu(
    expanded: Boolean,
    appInfo: AppInfo,
    shortcuts: List<AppShortcutItem>,
    showAddToHome: Boolean = false,
    showRemoveFromHome: Boolean = false,
    showRemoveFromDock: Boolean = false,
    appRepository: AppRepository? = null,
    onDismiss: () -> Unit,
    onAddToHome: (() -> Unit)? = null,
    onRemoveFromHome: (() -> Unit)? = null,
    onPinToDock: (() -> Unit)? = null,
    onRemoveFromDock: (() -> Unit)? = null,
    onHideApp: (() -> Unit)? = null
) {
    val hostContext = LocalContext.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss
    ) {
        if (shortcuts.isNotEmpty() && appRepository != null) {
            shortcuts.forEach { sc ->
                DropdownMenuItem(
                    text = { Text(sc.shortLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    onClick = {
                        onDismiss()
                        appRepository.launchShortcut(sc.packageName, sc.id)
                    }
                )
            }
            HorizontalDivider()
        }

        if (showAddToHome && onAddToHome != null) {
            DropdownMenuItem(
                text = { Text("添加到桌面") },
                leadingIcon = { Icon(Icons.Rounded.Apps, contentDescription = null) },
                onClick = { onDismiss(); onAddToHome() }
            )
        }
        if (showRemoveFromHome && onRemoveFromHome != null) {
            DropdownMenuItem(
                text = { Text("从桌面移除") },
                leadingIcon = { Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = null) },
                onClick = { onDismiss(); onRemoveFromHome() }
            )
        }
        if (showRemoveFromDock && onRemoveFromDock != null) {
            DropdownMenuItem(
                text = { Text("移出 Dock 栏") },
                leadingIcon = { Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = null) },
                onClick = { onDismiss(); onRemoveFromDock() }
            )
        } else if (onPinToDock != null) {
            DropdownMenuItem(
                text = { Text("固定到 Dock 栏") },
                leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                onClick = { onDismiss(); onPinToDock() }
            )
        }
        if (onHideApp != null) {
            DropdownMenuItem(
                text = { Text("隐藏到隐私空间") },
                leadingIcon = { Icon(Icons.Rounded.VisibilityOff, contentDescription = null) },
                onClick = { onDismiss(); onHideApp() }
            )
        }
        if (appRepository != null) {
            DropdownMenuItem(
                text = { Text("应用信息") },
                leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                onClick = {
                    onDismiss()
                    appRepository.openAppInfo(appInfo.packageName, hostContext)
                }
            )
            if (!appInfo.isSystemApp) {
                DropdownMenuItem(
                    text = { Text("卸载应用", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    onClick = {
                        onDismiss()
                        appRepository.requestUninstall(appInfo.packageName, hostContext)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderIconTile(
    folder: FolderGridItem,
    appsByPackage: Map<String, AppInfo>,
    iconPackManager: IconPackManager,
    iconVersion: Int,
    iconSize: Dp,
    iconShape: IconShape,
    frameStyle: IconFrameStyle = IconFrameStyle.GLASS_FROST,
    showLabel: Boolean,
    badgeCounts: Map<String, Int>,
    modifier: Modifier = Modifier,
    enableTouchHandling: Boolean = true,
    externalPressed: Boolean = false,
    onClick: () -> Unit = {},
    onLongClick: () -> Unit = {}
) {
    val interactionSource = remember { MutableInteractionSource() }
    val internalPressed by interactionSource.collectIsPressedAsState()
    val pressed = internalPressed || externalPressed
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "folderScale"
    )
    val totalBadges = remember(folder.appPackages, badgeCounts) {
        folder.appPackages.sumOf { badgeCounts[it] ?: 0 }
    }
    val previewApps = remember(folder.appPackages, appsByPackage) {
        folder.appPackages.mapNotNull { appsByPackage[it] }.take(4)
    }

    val clickMod = if (enableTouchHandling) {
        Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
            onLongClick = onLongClick
        )
    } else Modifier

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .scale(scale)
            .then(clickMod)
            .padding(2.dp)
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            FramedIconSurface(
                iconSize = iconSize,
                iconShape = iconShape,
                frameStyle = if (frameStyle == IconFrameStyle.NONE) IconFrameStyle.GLASS_FROST else frameStyle
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x70101A33))
                        .padding(5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        for (row in 0 until 2) {
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                for (col in 0 until 2) {
                                    val idx = row * 2 + col
                                    val subApp = previewApps.getOrNull(idx)
                                    val bmp = remember(subApp?.packageName, iconVersion) {
                                        subApp?.let { iconPackManager.getOrLoadIconAsync(it.packageName, it.activityName) }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size((iconSize - 16.dp) / 2)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(if (subApp != null) Color(0x33FFFFFF) else Color.Transparent)
                                    ) {
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp,
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (totalBadges > 0) {
                BadgePill(count = totalBadges, modifier = Modifier.offset(x = 3.dp, y = (-3).dp))
            }
        }

        if (showLabel) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = folder.name,
                color = Color.White,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.78f),
                        offset = Offset(0f, 1.5f),
                        blurRadius = 4f
                    )
                ),
                modifier = Modifier.widthIn(max = 72.dp)
            )
        }
    }
}

@Composable
fun BadgePill(count: Int, modifier: Modifier = Modifier) {
    val label = if (count > 99) "99+" else count.toString()
    Box(
        modifier = modifier
            .background(AuraCoral, CircleShape)
            .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape)
            .padding(horizontal = if (count > 9) 5.dp else 4.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
