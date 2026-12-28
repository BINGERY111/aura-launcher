package com.auralauncher.ai.ui.launcher

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralauncher.ai.data.PinyinMatcher
import com.auralauncher.ai.model.AppCategory
import com.auralauncher.ai.model.AppInfo
import com.auralauncher.ai.ui.theme.AuraBlue
import com.auralauncher.ai.ui.theme.AuraCyan
import com.auralauncher.ai.ui.theme.AuraViolet
import kotlinx.coroutines.launch

private sealed interface DrawerGridEntry {
    val key: String

    data class LetterDivider(val letter: Char, val count: Int) : DrawerGridEntry {
        override val key: String = "header_$letter"
    }

    data class AppEntry(val app: AppInfo) : DrawerGridEntry {
        override val key: String = app.componentKey
    }
}

/**
 * Clean native-style swipe-up App Search & Drawer with:
 * - Alphabetical A / B / C ... section headers with sleek horizontal dashed dividers
 * - Complete A-Z + # right-edge index rail (guaranteed 100% visible on every font/screen size!)
 * - Both single tap and smooth continuous vertical slide on the A-Z rail
 */
@Composable
fun AppDrawerSheet(
    viewModel: LauncherViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val allApps by viewModel.apps.collectAsState()
    val layout by viewModel.layout.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val badgeCounts by viewModel.badgeCounts.collectAsState()
    val iconVersion by viewModel.iconVersion.collectAsState()

    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<AppCategory?>(null) }
    var activeDragLetter by remember { mutableStateOf<Char?>(null) }
    var railHeightPx by remember { mutableFloatStateOf(1f) }

    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(settings.autoFocusDrawerSearch) {
        if (settings.autoFocusDrawerSearch) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    val visibleApps = remember(allApps, layout.hiddenPackages) {
        allApps.filterNot { it.packageName in layout.hiddenPackages }
    }

    val filteredApps = remember(visibleApps, query, selectedCategory) {
        val base = if (query.isBlank()) {
            visibleApps
        } else {
            viewModel.appRepository.searchApps(query, includeHidden = false)
        }
        if (selectedCategory == null) base else base.filter { it.category == selectedCategory }
    }

    // Build sectioned entries (A ───, apps..., B ───, apps...) when browsing; flat ranked list when searching
    val (gridEntries, letterHeaderIndexMap) = remember(filteredApps, query) {
        if (query.isNotBlank()) {
            filteredApps.map { DrawerGridEntry.AppEntry(it) } to emptyMap<Char, Int>()
        } else {
            val grouped = linkedMapOf<Char, MutableList<AppInfo>>()
            for (app in filteredApps) {
                val bucket = PinyinMatcher.sortBucketLetter(app.label, app.pinyinInitials)
                grouped.getOrPut(bucket) { mutableListOf() }.add(app)
            }
            val sortedKeys = grouped.keys.sortedWith(compareBy<Char> { if (it == '#') 1 else 0 }.thenBy { it })
            val entries = mutableListOf<DrawerGridEntry>()
            val headerIdxMap = LinkedHashMap<Char, Int>()
            for (letter in sortedKeys) {
                val appsInBucket = grouped[letter].orEmpty()
                if (appsInBucket.isEmpty()) continue
                headerIdxMap[letter] = entries.size
                entries.add(DrawerGridEntry.LetterDivider(letter, appsInBucket.size))
                appsInBucket.forEach { entries.add(DrawerGridEntry.AppEntry(it)) }
            }
            entries to headerIdxMap
        }
    }

    val allAlphabet = remember { ('A'..'Z').toList() + '#' }

    fun jumpToLetterByY(yPx: Float) {
        val total = allAlphabet.size
        if (railHeightPx <= 1f || total == 0) return
        val fraction = (yPx / railHeightPx).coerceIn(0f, 0.9999f)
        val letter = allAlphabet[(fraction * total).toInt().coerceIn(0, total - 1)]
        if (activeDragLetter != letter) {
            activeDragLetter = letter
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            val targetIdx = letterHeaderIndexMap[letter]
                ?: letterHeaderIndexMap.entries.firstOrNull { it.key >= letter && it.key != '#' }?.value
                ?: letterHeaderIndexMap['#']
                ?: letterHeaderIndexMap.entries.lastOrNull()?.value
            if (targetIdx != null) {
                scope.launch { gridState.scrollToItem(targetIdx) }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF510141E))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Pull handle bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onDismiss)
                    .padding(top = 8.dp, bottom = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.28f))
                )
            }

            // Native Clean Top Search Bar + Privacy Vault + Settings
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "返回桌面", tint = Color.White)
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFF1C2333))
                        .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                "搜索应用 / 拼音",
                                color = Color.White.copy(alpha = 0.48f),
                                fontSize = 14.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            cursorBrush = SolidColor(AuraCyan),
                            textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    filteredApps.firstOrNull()?.let { first ->
                                        viewModel.launchApp(first.packageName, first.activityName, context)
                                    }
                                }
                            ),
                            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
                        )
                    }
                    if (query.isNotEmpty()) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "清空",
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(18.dp).clickable { query = "" }
                        )
                    }
                }

                IconButton(
                    onClick = { viewModel.requestOpenPrivacySpace() },
                    modifier = Modifier.size(38.dp).clip(CircleShape).background(Color(0xFF1C2333))
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = "隐私空间", tint = AuraCyan, modifier = Modifier.size(18.dp))
                }

                IconButton(
                    onClick = { viewModel.openSettings() },
                    modifier = Modifier.size(38.dp).clip(CircleShape).background(Color(0xFF1C2333))
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "设置", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }

            // Clean Category Filter Pills
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                item {
                    DrawerChip("全部 ${visibleApps.size}", selected = selectedCategory == null) {
                        selectedCategory = null
                    }
                }
                items(AppCategory.entries) { cat ->
                    val cnt = remember(visibleApps, cat) { visibleApps.count { it.category == cat } }
                    if (cnt > 0) {
                        DrawerChip("${cat.displayName} $cnt", selected = selectedCategory == cat) {
                            selectedCategory = if (selectedCategory == cat) null else cat
                        }
                    }
                }
            }

            // Sectioned App Grid + Full-Fit A-Z + # Draggable Alphabet Rail
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(settings.grid.columns.coerceIn(4, 5)),
                    contentPadding = PaddingValues(start = 12.dp, end = 34.dp, top = 4.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(
                        items = gridEntries,
                        key = { it.key },
                        contentType = { entry ->
                            when (entry) {
                                is DrawerGridEntry.LetterDivider -> "header"
                                is DrawerGridEntry.AppEntry -> "app"
                            }
                        },
                        span = { entry ->
                            when (entry) {
                                is DrawerGridEntry.LetterDivider -> GridItemSpan(maxLineSpan)
                                is DrawerGridEntry.AppEntry -> GridItemSpan(1)
                            }
                        }
                    ) { entry ->
                        when (entry) {
                            is DrawerGridEntry.LetterDivider -> {
                                AlphabetSectionDivider(
                                    letter = entry.letter,
                                    count = entry.count,
                                    highlighted = activeDragLetter == entry.letter
                                )
                            }
                            is DrawerGridEntry.AppEntry -> {
                                val app = entry.app
                                val bmp = remember(app.packageName, iconVersion) {
                                    viewModel.iconPackManager.getOrLoadIconAsync(app.packageName, app.activityName)
                                }
                                AppIconTile(
                                    appInfo = app,
                                    iconBitmap = bmp,
                                    iconSize = settings.grid.iconSizeDp.dp,
                                    iconShape = settings.grid.iconShape,
                                    frameStyle = settings.grid.iconFrame,
                                    showLabel = true,
                                    badgeCount = if (settings.showNotificationBadges) (badgeCounts[app.packageName] ?: 0) else 0,
                                    animate = false,
                                    showTextShadow = false,
                                    showAddToHome = true,
                                    appRepository = viewModel.appRepository,
                                    onClick = { viewModel.launchApp(app.packageName, app.activityName, context) },
                                    onAddToHome = { viewModel.addAppToCurrentPage(app) },
                                    onPinToDock = { viewModel.pinToDock(app) },
                                    onHideApp = { viewModel.hideApp(app) }
                                )
                            }
                        }
                    }
                }

                // Complete A-Z + # Slideable & Tappable Rail — every letter weighted equally so Z & # NEVER clip on ANY font!
                if (query.isBlank() && filteredApps.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight(0.95f)
                            .width(28.dp)
                            .padding(end = 4.dp, top = 4.dp, bottom = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (activeDragLetter != null) Color(0x551C2B4B) else Color(0x22000000))
                            .onSizeChanged { railHeightPx = it.height.toFloat().coerceAtLeast(1f) }
                            .pointerInput(letterHeaderIndexMap) {
                                detectTapGestures(
                                    onPress = { offset ->
                                        jumpToLetterByY(offset.y)
                                        tryAwaitRelease()
                                        activeDragLetter = null
                                    }
                                )
                            }
                            .pointerInput(letterHeaderIndexMap) {
                                detectVerticalDragGestures(
                                    onDragStart = { offset -> jumpToLetterByY(offset.y) },
                                    onVerticalDrag = { change, _ ->
                                        change.consume()
                                        jumpToLetterByY(change.position.y)
                                    },
                                    onDragEnd = { activeDragLetter = null },
                                    onDragCancel = { activeDragLetter = null }
                                )
                            },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        allAlphabet.forEach { letter ->
                            val isActive = activeDragLetter == letter
                            val hasApps = letter in letterHeaderIndexMap
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = letter.toString(),
                                    color = when {
                                        isActive -> AuraCyan
                                        hasApps -> Color.White.copy(alpha = 0.88f)
                                        else -> Color.White.copy(alpha = 0.28f)
                                    },
                                    fontSize = if (isActive) 12.sp else 9.sp,
                                    lineHeight = 10.sp,
                                    softWrap = false,
                                    maxLines = 1,
                                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    style = TextStyle(
                                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                                    )
                                )
                            }
                        }
                    }
                }

                // Floating Glowing Letter Preview Bubble while sliding on A-Z Rail
                androidx.compose.animation.AnimatedVisibility(
                    visible = activeDragLetter != null,
                    enter = fadeIn() + scaleIn(initialScale = 0.7f),
                    exit = fadeOut() + scaleOut(targetScale = 0.7f),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 56.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(AuraCyan, AuraBlue, AuraViolet)))
                            .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = activeDragLetter?.toString().orEmpty(),
                            color = Color.White,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlphabetSectionDivider(
    letter: Char,
    count: Int,
    highlighted: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (highlighted) AuraCyan else Color(0xFF1C2740))
                .padding(horizontal = 9.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = letter.toString(),
                color = if (highlighted) Color(0xFF061626) else AuraCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            if (highlighted) AuraCyan.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.22f),
                            Color.Transparent
                        )
                    )
                )
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "$count",
            color = Color.White.copy(alpha = 0.4f),
            fontSize = 10.5.sp,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
        )
    }
}

@Composable
private fun DrawerChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) AuraCyan else Color(0xFF1D2434),
        label = "chipBg"
    )
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.06f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 500f),
        label = "chipScale"
    )
    Box(
        modifier = Modifier
            .scale(scale)
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .border(
                width = if (selected) 1.2.dp else 0.6.dp,
                color = if (selected) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.12f),
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected) Color(0xFF061626) else Color.White.copy(alpha = 0.88f),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
        )
    }
}
