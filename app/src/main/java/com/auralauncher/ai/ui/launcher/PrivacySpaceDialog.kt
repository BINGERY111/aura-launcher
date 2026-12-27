package com.auralauncher.ai.ui.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralauncher.ai.ui.theme.AuraCyan
import com.auralauncher.ai.ui.theme.GlassSurface

@Composable
fun PrivacySpaceOverlay(
    viewModel: LauncherViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val allApps by viewModel.apps.collectAsState()
    val layout by viewModel.layout.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val iconVersion by viewModel.iconVersion.collectAsState()

    var addingMode by remember { mutableStateOf(false) }

    val hiddenApps = remember(allApps, layout.hiddenPackages) {
        allApps.filter { it.packageName in layout.hiddenPackages }
    }
    val visibleApps = remember(allApps, layout.hiddenPackages) {
        allApps.filterNot { it.packageName in layout.hiddenPackages }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD8050914))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        GlassSurface(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .heightIn(min = 280.dp, max = 560.dp)
                .clickable(onClick = {}),
            shape = RoundedCornerShape(28.dp),
            tint = Color(0xEE0D1528)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.LockOpen, contentDescription = null, tint = AuraCyan)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "隐私空间 (${hiddenApps.size})",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { addingMode = !addingMode }) {
                        Text(if (addingMode) "完成" else "+ 隐藏应用", color = AuraCyan)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = Color.White)
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (addingMode) {
                    Text("选择要隐藏到隐私空间的应用（将从桌面和抽屉隐藏）：", color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                        items(visibleApps, key = { it.componentKey }) { app ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.hideApp(app) }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(app.label, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = AuraCyan, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                } else if (hiddenApps.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "暂无隐藏应用\n点击右上角“+ 隐藏应用”或长按任意应用图标即可隐藏",
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = 13.sp
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.heightIn(max = 400.dp)
                    ) {
                        items(hiddenApps, key = { it.componentKey }) { app ->
                            val bmp = remember(app.packageName, iconVersion) {
                                viewModel.iconPackManager.getOrLoadIconAsync(app.packageName, app.activityName)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                AppIconTile(
                                    appInfo = app,
                                    iconBitmap = bmp,
                                    iconSize = 50.dp,
                                    iconShape = settings.grid.iconShape,
                                    frameStyle = settings.grid.iconFrame,
                                    showLabel = true,
                                    badgeCount = 0,
                                    onClick = { viewModel.launchApp(app.packageName, app.activityName, context) }
                                )
                                Row(
                                    modifier = Modifier
                                        .clickable { viewModel.unhideApp(app.packageName) }
                                        .padding(top = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Visibility, contentDescription = null, tint = AuraCyan, modifier = Modifier.size(12.dp))
                                    Spacer(Modifier.width(2.dp))
                                    Text("恢复", color = AuraCyan, fontSize = 10.5.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PrivacyPinPromptDialog(
    onVerify: (String) -> Boolean,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("解锁隐私空间") },
        text = {
            Column {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it; error = false },
                    label = { Text("输入隐私密码") },
                    visualTransformation = PasswordVisualTransformation(),
                    isError = error,
                    singleLine = true
                )
                if (error) {
                    Spacer(Modifier.height(6.dp))
                    Text("密码不正确，请重试", color = Color(0xFFFF6B81), fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (onVerify(pin)) onSuccess() else error = true
            }) {
                Text("解锁")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
