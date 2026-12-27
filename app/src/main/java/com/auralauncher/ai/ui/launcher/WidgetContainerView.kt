package com.auralauncher.ai.ui.launcher

import android.appwidget.AppWidgetHostView
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.auralauncher.ai.model.WidgetGridItem
import com.auralauncher.ai.system.WidgetHostManager
import com.auralauncher.ai.ui.theme.AuraCyan

@Composable
fun WidgetContainerView(
    item: WidgetGridItem,
    widthDp: Dp,
    heightDp: Dp,
    isEditMode: Boolean,
    widgetHostManager: WidgetHostManager,
    onResize: (newSpanX: Int, newSpanY: Int) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .padding(4.dp)
            .clip(shape)
            .then(
                if (isEditMode) {
                    Modifier.border(1.5.dp, AuraCyan, shape)
                } else Modifier
            )
    ) {
        key(item.appWidgetId) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val container = FrameLayout(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                    val hostView: AppWidgetHostView? = widgetHostManager.createHostView(ctx, item.appWidgetId)
                    if (hostView != null) {
                        (hostView.parent as? ViewGroup)?.removeView(hostView)
                        container.addView(
                            hostView,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                    container
                },
                update = { container ->
                    val hostView = container.getChildAt(0) as? AppWidgetHostView ?: return@AndroidView
                    val w = widthDp.value.toInt().coerceAtLeast(60)
                    val h = heightDp.value.toInt().coerceAtLeast(60)
                    runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            hostView.updateAppWidgetSize(Bundle(), listOf(SizeF(w.toFloat(), h.toFloat())))
                        } else {
                            @Suppress("DEPRECATION")
                            hostView.updateAppWidgetSize(null, w, h, w, h)
                        }
                    }
                }
            )
        }

        // Fallback label if widget couldn't load (e.g. provider uninstalled)
        if (widgetHostManager.getProviderInfo(item.appWidgetId) == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x8810182B)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = item.label.ifBlank { "小组件不可用" },
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 12.sp
                )
            }
        }

        if (isEditMode) {
            // Overlay edit controls for quick width/height resizing & removal
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x44091020))
            ) {
                // Delete button top-right
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(0xDDFF5263))
                        .clickable(onClick = onRemove),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "移除小组件", tint = Color.White, modifier = Modifier.size(16.dp))
                }

                // Resize toolbar bottom-center
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 6.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xCC0D162B))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SmallCircleIconBtn(Icons.Rounded.Remove, "变窄") { onResize(item.spanX - 1, item.spanY) }
                    Text("${item.spanX}×${item.spanY}", color = Color.White, fontSize = 11.sp)
                    SmallCircleIconBtn(Icons.Rounded.Add, "变宽") { onResize(item.spanX + 1, item.spanY) }
                    SmallCircleIconBtn(Icons.Rounded.UnfoldLess, "变矮") { onResize(item.spanX, item.spanY - 1) }
                    SmallCircleIconBtn(Icons.Rounded.UnfoldMore, "变高") { onResize(item.spanX, item.spanY + 1) }
                }
            }
        }
    }
}

@Composable
private fun SmallCircleIconBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.18f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = desc, tint = Color.White, modifier = Modifier.size(14.dp))
    }
}
