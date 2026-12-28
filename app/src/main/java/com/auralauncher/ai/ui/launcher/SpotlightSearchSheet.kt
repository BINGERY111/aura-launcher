package com.auralauncher.ai.ui.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralauncher.ai.system.ContactMatch
import com.auralauncher.ai.ui.theme.AiGlowPillSurface
import com.auralauncher.ai.ui.theme.AuraCyan
import com.auralauncher.ai.ui.theme.GlassSurface

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpotlightSearchSheet(
    viewModel: LauncherViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val settings by viewModel.settings.collectAsState()
    val badgeCounts by viewModel.badgeCounts.collectAsState()
    val iconVersion by viewModel.iconVersion.collectAsState()

    var query by remember { mutableStateOf("") }
    var dismissing by remember { mutableStateOf(false) }
    var sawImeVisible by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val noIndicationSource = remember { MutableInteractionSource() }

    fun dismissNow() {
        if (dismissing) return
        dismissing = true
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        onDismiss()
    }

    LaunchedEffect(Unit) {
        runCatching {
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    // 1-Swipe Back Support: once the IME opens, if the user swipes back once to hide the keyboard,
    // immediately dismiss Spotlight too so it never takes 2 left-swipes!
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val imeVisible = imeBottomPx > 0
    LaunchedEffect(imeVisible) {
        if (imeVisible) {
            sawImeVisible = true
        } else if (sawImeVisible && !dismissing) {
            dismissNow()
        }
    }

    val matchedApps = remember(query) {
        viewModel.appRepository.searchApps(query, includeHidden = false).take(10)
    }

    val mathResult = remember(query) {
        if (query.any { it in "+-*/^×÷" } && query.any { it.isDigit() }) {
            viewModel.systemActions.evaluateMath(query).getOrNull()?.let { v ->
                if (v % 1.0 == 0.0) v.toLong().toString() else "%.6f".format(v).trimEnd('0').trimEnd('.')
            }
        } else null
    }

    val contactMatches: List<ContactMatch> = remember(query) {
        if (query.trim().length >= 2) {
            val (ok, list) = viewModel.systemActions.searchContacts(query, 4)
            if (ok) list else emptyList()
        } else emptyList()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE8070C18))
            .clickable(
                interactionSource = noIndicationSource,
                indication = null,
                onClick = { dismissNow() }
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            AiGlowPillSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(26.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = AuraCyan)
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = "搜索应用或问 AI...",
                                color = Color.White.copy(alpha = 0.5f),
                                fontSize = 14.5.sp,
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
                                    val first = matchedApps.firstOrNull()
                                    if (first != null) {
                                        dismissNow()
                                        viewModel.launchApp(first.packageName, first.activityName, context)
                                    } else if (query.isNotBlank()) {
                                        val prompt = query
                                        dismissNow()
                                        viewModel.openAiOverlay(autoListen = false)
                                        viewModel.aiOrchestrator.submitUserMessage(prompt)
                                    }
                                }
                            ),
                            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
                        )
                    }
                    IconButton(onClick = {
                        if (query.isNotEmpty()) query = "" else dismissNow()
                    }) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = Color.White)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { dismissNow() }
                    )
            ) {
                if (mathResult != null) {
                    item {
                        GlassSurface(shape = RoundedCornerShape(18.dp), tint = Color(0xAA132645)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Calculate, contentDescription = null, tint = AuraCyan)
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text("即时计算", color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
                                    Text("= $mathResult", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                if (matchedApps.isNotEmpty()) {
                    item {
                        Text(
                            if (query.isBlank()) "快捷应用" else "匹配应用 (${matchedApps.size})",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        GlassSurface(shape = RoundedCornerShape(22.dp), tint = Color(0x88111B32)) {
                            LazyRow(
                                contentPadding = PaddingValues(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(matchedApps, key = { it.componentKey }) { app ->
                                    val bmp = remember(app.packageName, iconVersion) {
                                        viewModel.iconPackManager.getOrLoadIconAsync(app.packageName, app.activityName)
                                    }
                                    AppIconTile(
                                        appInfo = app,
                                        iconBitmap = bmp,
                                        iconSize = 50.dp,
                                        iconShape = settings.grid.iconShape,
                                        frameStyle = settings.grid.iconFrame,
                                        showLabel = true,
                                        badgeCount = badgeCounts[app.packageName] ?: 0,
                                        animate = false,
                                        showTextShadow = false,
                                        showAddToHome = true,
                                        appRepository = viewModel.appRepository,
                                        onClick = {
                                            dismissNow()
                                            viewModel.launchApp(app.packageName, app.activityName, context)
                                        },
                                        onAddToHome = { viewModel.addAppToCurrentPage(app) },
                                        onPinToDock = { viewModel.pinToDock(app) },
                                        onHideApp = { viewModel.hideApp(app) }
                                    )
                                }
                            }
                        }
                    }
                }

                if (contactMatches.isNotEmpty()) {
                    item {
                        Text("联系人", color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp)
                    }
                    items(contactMatches) { c ->
                        GlassSurface(
                            shape = RoundedCornerShape(16.dp),
                            tint = Color(0x88111B32),
                            modifier = Modifier.fillMaxWidth().clickable {
                                viewModel.systemActions.dialOrCall(c.phone, directCall = false)
                                dismissNow()
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Call, contentDescription = null, tint = AuraCyan)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(c.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                    Text(c.phone, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                                }
                                Text("拨号", color = AuraCyan, fontSize = 12.sp)
                            }
                        }
                    }
                }

                if (query.isNotBlank()) {
                    item {
                        GlassSurface(
                            shape = RoundedCornerShape(18.dp),
                            tint = Color(0xAA17264A),
                            modifier = Modifier.fillMaxWidth().clickable {
                                val prompt = query
                                dismissNow()
                                viewModel.openAiOverlay(autoListen = false)
                                viewModel.aiOrchestrator.submitUserMessage(prompt)
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AuraCyan)
                                Spacer(Modifier.width(12.dp))
                                Text("交给灵枢 AI：“$query”", color = Color.White, fontSize = 14.5.sp)
                            }
                        }
                    }
                    item {
                        GlassSurface(
                            shape = RoundedCornerShape(18.dp),
                            tint = Color(0x77111B32),
                            modifier = Modifier.fillMaxWidth().clickable {
                                viewModel.systemActions.webSearch(query)
                                dismissNow()
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Language, contentDescription = null, tint = Color.White.copy(alpha = 0.8f))
                                Spacer(Modifier.width(12.dp))
                                Text("网页搜索：“$query”", color = Color.White, fontSize = 14.sp)
                            }
                        }
                    }
                }

                // Tappable empty space below search results (between quick apps & keyboard)
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { dismissNow() }
                            )
                    )
                }
            }
        }
    }
}
