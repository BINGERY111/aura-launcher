package com.auralauncher.ai.ui.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import com.auralauncher.ai.model.IconFrameStyle
import com.auralauncher.ai.model.PageTransitionStyle
import com.auralauncher.ai.model.WallpaperPreset
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shared single animation clock for all animated icon frames on screen.
 * Passing State<Float> (read ONLY inside draw phases) avoids recomposing any icon!
 */
val LocalIconFrameSpinState = compositionLocalOf<State<Float>?> { null }

private val SharedSparkColors = listOf(AuraCyan, AuraBlue, AuraViolet, AuraMint, Color(0xFFFF85B3))

@Composable
fun ProvideSharedIconFrameAnimation(
    frameStyle: IconFrameStyle,
    pauseAnimation: Boolean = false,
    content: @Composable () -> Unit
) {
    val needsSpin = frameStyle == IconFrameStyle.NEON_CYBER ||
        frameStyle == IconFrameStyle.AURORA_GLOW ||
        frameStyle == IconFrameStyle.RAINBOW_PRISM ||
        frameStyle == IconFrameStyle.STARLIGHT_RING

    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)

    // Keep CompositionLocalProvider at the EXACT same composition position so pausing while scrolling
    // NEVER tears down or recomposes the desktop tree!
    val spinState: State<Float>? = if (needsSpin && isResumed && !pauseAnimation) {
        val infinite = rememberInfiniteTransition(label = "sharedFrameSpin")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(4800, easing = LinearEasing), RepeatMode.Restart),
            label = "sharedSpinAngle"
        )
    } else null
    CompositionLocalProvider(LocalIconFrameSpinState provides spinState, content = content)
}

/**
 * Zero-recomposition 3D pager transition: reads pageOffsetProvider ONLY inside graphicsLayer (draw phase).
 */
fun Modifier.pagerTransitionEffect(
    style: PageTransitionStyle,
    pageOffsetProvider: () -> Float
): Modifier = graphicsLayer {
    val pageOffset = pageOffsetProvider()
    val absOffset = abs(pageOffset).coerceIn(0f, 1.5f)
    when (style) {
        PageTransitionStyle.SMOOTH_SLIDE -> {
            alpha = 1f - absOffset * 0.12f
        }
        PageTransitionStyle.DEPTH_3D -> {
            val scale = (1f - absOffset * 0.11f).coerceAtLeast(0.86f)
            scaleX = scale
            scaleY = scale
            alpha = (1f - absOffset * 0.32f).coerceIn(0.3f, 1f)
            rotationY = pageOffset * -9f
            cameraDistance = 16f * density
        }
        PageTransitionStyle.CUBE_3D -> {
            cameraDistance = 14f * density
            rotationY = -pageOffset * 34f
            val scale = (1f - absOffset * 0.12f).coerceAtLeast(0.84f)
            scaleX = scale
            scaleY = scale
            alpha = (1f - absOffset * 0.36f).coerceIn(0.25f, 1f)
        }
        PageTransitionStyle.ZOOM_PARALLAX -> {
            val scale = (1f - absOffset * 0.16f).coerceAtLeast(0.8f)
            scaleX = scale
            scaleY = scale
            translationY = absOffset * 24f
            alpha = (1f - absOffset * 0.32f).coerceIn(0.3f, 1f)
        }
    }
}

/**
 * Zero-recomposition live wallpaper layer: reads animation state strictly inside Canvas draw phase.
 * Pass animate = false in Settings thumbnail pickers for instant 120Hz scrolling.
 */
@Composable
fun DesktopLiveWallpaperLayer(
    preset: WallpaperPreset,
    customImagePath: String?,
    parallaxProvider: () -> Float = { 0.5f },
    animate: Boolean = true,
    modifier: Modifier = Modifier
) {
    if (preset == WallpaperPreset.SYSTEM_WALLPAPER) return

    if (preset == WallpaperPreset.CUSTOM_IMAGE && !customImagePath.isNullOrBlank()) {
        val bitmap: ImageBitmap? = remember(customImagePath) {
            runCatching {
                val f = File(customImagePath)
                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
            }.getOrNull()
        }
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.06f
                        scaleY = 1.06f
                        translationX = (0.5f - parallaxProvider()) * 28f
                    }
            )
            return
        }
    }

    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val phaseState: State<Float>? = if (animate && isResumed) {
        val infinite = rememberInfiniteTransition(label = "liveWallpaper")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(18000, easing = LinearEasing), RepeatMode.Restart),
            label = "wpPhase"
        )
    } else null

    // Pre-remember static vertical base brushes so zero objects allocate per frame
    val baseBrush = remember(preset) {
        when (preset) {
            WallpaperPreset.AURORA_BOREALIS, WallpaperPreset.CUSTOM_IMAGE ->
                Brush.verticalGradient(listOf(Color(0xFF060B1E), Color(0xFF0A1633), Color(0xFF070D1D)))
            WallpaperPreset.CYBER_NEON ->
                Brush.verticalGradient(listOf(Color(0xFF090418), Color(0xFF140A30), Color(0xFF070B1E)))
            WallpaperPreset.STARLIGHT_NEBULA ->
                Brush.verticalGradient(listOf(Color(0xFF03050F), Color(0xFF0D1029), Color(0xFF040610)))
            WallpaperPreset.SUNSET_GOLD ->
                Brush.verticalGradient(listOf(Color(0xFF1A102E), Color(0xFF511F47), Color(0xFFC94B4B), Color(0xFFFFA751)))
            WallpaperPreset.LIQUID_OCEAN ->
                Brush.verticalGradient(listOf(Color(0xFF041426), Color(0xFF082E4F), Color(0xFF05182E)))
            WallpaperPreset.SAKURA_DREAM ->
                Brush.verticalGradient(listOf(Color(0xFF1A102B), Color(0xFF391E46), Color(0xFF211635)))
            else ->
                Brush.verticalGradient(listOf(Color(0xFF0A0C12), Color(0xFF131722), Color(0xFF080A0F)))
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val phase = phaseState?.value ?: 0.6f
        val pxShift = (parallaxProvider() - 0.5f) * w * 0.12f

        drawRect(baseBrush)

        when (preset) {
            WallpaperPreset.AURORA_BOREALIS, WallpaperPreset.CUSTOM_IMAGE -> {
                drawCircle(
                    color = Color(0x362CEAA3),
                    radius = w * 0.62f,
                    center = Offset(w * (0.26f + 0.12f * sin(phase)) - pxShift, h * (0.22f + 0.04f * cos(phase)))
                )
                drawCircle(
                    color = Color(0x3A4F8CFF),
                    radius = w * 0.68f,
                    center = Offset(w * (0.76f + 0.12f * cos(phase)) - pxShift, h * (0.45f + 0.06f * sin(phase)))
                )
                drawCircle(
                    color = Color(0x369B5CFF),
                    radius = w * 0.72f,
                    center = Offset(w * (0.42f - 0.12f * sin(phase * 0.7f)) - pxShift, h * (0.76f + 0.04f * cos(phase)))
                )
            }

            WallpaperPreset.CYBER_NEON -> {
                drawCircle(
                    color = Color(0x3EFF2E93),
                    radius = w * 0.58f,
                    center = Offset(w * (0.8f - 0.1f * sin(phase)) - pxShift, h * 0.24f)
                )
                drawCircle(
                    color = Color(0x3A00F0FF),
                    radius = w * 0.62f,
                    center = Offset(w * (0.2f + 0.1f * cos(phase)) - pxShift, h * 0.65f)
                )
                val horizonY = h * 0.58f
                val gridColor = Color(0x3400F0FF)
                val slide = (phase / (2f * PI.toFloat())) % 1f
                for (i in 0..8) {
                    val t = ((i / 8f) + slide * 0.125f) % 1f
                    val y = horizonY + (h - horizonY) * (t * t)
                    drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.4f)
                }
                for (i in -4..4) {
                    val topX = w * 0.5f + i * w * 0.08f - pxShift * 0.35f
                    val botX = w * 0.5f + i * w * 0.28f - pxShift
                    drawLine(gridColor, Offset(topX, horizonY), Offset(botX, h), strokeWidth = 1.2f)
                }
            }

            WallpaperPreset.STARLIGHT_NEBULA -> {
                drawCircle(
                    color = Color(0x346E45E2),
                    radius = w * 0.66f,
                    center = Offset(w * 0.35f - pxShift, h * 0.32f)
                )
                drawCircle(
                    color = Color(0x2E38BDF8),
                    radius = w * 0.58f,
                    center = Offset(w * 0.72f - pxShift, h * 0.68f)
                )
                val starCount = if (animate) 38 else 18
                for (i in 0 until starCount) {
                    val sx = ((i * 7919) % 1000) / 1000f * w
                    val sy = ((i * 4273) % 1000) / 1000f * h
                    val twinkle = 0.35f + 0.65f * abs(sin(phase + i * 0.7f))
                    drawCircle(
                        color = Color.White.copy(alpha = twinkle),
                        radius = if (i % 7 == 0) 3.0f else 1.7f,
                        center = Offset((sx - pxShift * 0.3f + w) % w, sy)
                    )
                }
            }

            WallpaperPreset.SUNSET_GOLD -> {
                drawCircle(
                    color = Color(0x66FFE29F),
                    radius = w * 0.48f,
                    center = Offset(w * (0.5f + 0.06f * sin(phase)) - pxShift, h * 0.64f)
                )
            }

            WallpaperPreset.LIQUID_OCEAN -> {
                drawCircle(
                    color = Color(0x3600E5FF),
                    radius = w * 0.58f,
                    center = Offset(w * (0.24f + 0.09f * sin(phase)) - pxShift, h * 0.28f)
                )
                drawCircle(
                    color = Color(0x382979FF),
                    radius = w * 0.64f,
                    center = Offset(w * (0.74f + 0.08f * cos(phase)) - pxShift, h * 0.58f)
                )
                drawCircle(
                    color = Color(0x3000BFA5),
                    radius = w * 0.55f,
                    center = Offset(w * 0.45f - pxShift, h * 0.80f)
                )
            }

            WallpaperPreset.SAKURA_DREAM -> {
                drawCircle(
                    color = Color(0x3CFF85B3),
                    radius = w * 0.6f,
                    center = Offset(w * (0.3f + 0.08f * sin(phase)) - pxShift, h * 0.28f)
                )
                drawCircle(
                    color = Color(0x34C084FC),
                    radius = w * 0.6f,
                    center = Offset(w * 0.75f - pxShift, h * 0.72f)
                )
                val petals = if (animate) 20 else 10
                for (i in 0 until petals) {
                    val baseX = ((i * 5381) % 1000) / 1000f
                    val baseY = ((i * 2971) % 1000) / 1000f
                    val px = ((baseX + 0.05f * sin(phase + i)) * w + w) % w
                    val py = ((baseY + phase / (2f * PI.toFloat()) * 0.25f) % 1f) * h
                    drawCircle(
                        color = Color(0x99FFB7D5),
                        radius = 3.5f + (i % 3) * 1.8f,
                        center = Offset(px, py)
                    )
                }
            }

            WallpaperPreset.OBSIDIAN_MINIMAL -> {
                drawCircle(
                    color = Color(0x2294A3B8),
                    radius = w * 0.6f,
                    center = Offset(w * 0.5f - pxShift, h * 0.22f)
                )
            }

            WallpaperPreset.SYSTEM_WALLPAPER -> Unit
        }
    }
}

@Composable
fun AmbientStarlightLayer(
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (!enabled) return
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    if (!lifecycleState.isAtLeast(Lifecycle.State.RESUMED)) return
    val infinite = rememberInfiniteTransition(label = "ambientDust")
    val tState = infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(20000, easing = LinearEasing), RepeatMode.Restart),
        label = "dustPhase"
    )
    Canvas(modifier = modifier.fillMaxSize()) {
        val t = tState.value
        val w = size.width
        val h = size.height
        for (i in 0 until 12) {
            val xNorm = (((i * 3571) % 1000) / 1000f + 0.03f * sin((t * 2f * PI + i).toFloat()))
            val yNorm = (((i * 6131) % 1000) / 1000f - t * (0.22f + (i % 3) * 0.08f) + 2f) % 1f
            val alpha = (0.16f + 0.30f * abs(sin((t * 4f * PI + i).toFloat()))).coerceIn(0f, 0.55f)
            val col = when (i % 3) {
                0 -> AuraCyan
                1 -> Color.White
                else -> AuraViolet
            }
            drawCircle(
                color = col.copy(alpha = alpha),
                radius = 2f + (i % 3) * 1.1f,
                center = Offset(((xNorm + 1f) % 1f) * w, yNorm * h)
            )
        }
    }
}

private data class TouchBurst(
    val origin: Offset,
    var startFrameNanos: Long,
    val seed: Int
)

/**
 * Parent-attached touch burst modifier!
 * Because it attaches to the PARENT Box (NOT a full-screen sibling!), PointerEventPass.Initial
 * observes touch coordinates cleanly WITHOUT blocking or swallowing ANY child clicks or swipes,
 * and drawWithContent renders the glowing neon ring + starlight sparks cleanly on top!
 */
fun Modifier.touchSparkEffect(enabled: Boolean): Modifier = composed {
    if (!enabled) return@composed Modifier

    val bursts = remember { mutableStateListOf<TouchBurst>() }
    val frameNanosState = remember { mutableLongStateOf(0L) }
    val durationNanos = 520_000_000L

    LaunchedEffect(bursts.isNotEmpty()) {
        while (bursts.isNotEmpty()) {
            withFrameNanos { now ->
                frameNanosState.longValue = now
                for (i in bursts.indices) {
                    if (bursts[i].startFrameNanos == 0L) {
                        bursts[i].startFrameNanos = now
                    }
                }
                bursts.removeAll { it.startFrameNanos != 0L && (now - it.startFrameNanos) > durationNanos }
            }
        }
    }

    Modifier
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val down = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                    if (down != null) {
                        if (bursts.size >= 5) bursts.removeAt(0)
                        bursts.add(TouchBurst(down.position, 0L, (down.position.x.toInt() xor down.position.y.toInt()) and 0x3FF))
                    }
                }
            }
        }
        .drawWithContent {
            drawContent()
            if (bursts.isEmpty()) return@drawWithContent
            val now = frameNanosState.longValue
            if (now == 0L) return@drawWithContent

            for (i in bursts.indices) {
                val burst = bursts[i]
                val start = burst.startFrameNanos
                if (start == 0L) continue
                val rawProgress = ((now - start).toFloat() / durationNanos.toFloat()).coerceIn(0f, 1f)
                val eased = 1f - (1f - rawProgress) * (1f - rawProgress)
                val alpha = (1f - rawProgress).coerceIn(0f, 1f)

                drawCircle(
                    color = AuraCyan.copy(alpha = alpha * 0.55f),
                    radius = 12f + eased * 70f,
                    center = burst.origin,
                    style = Stroke(width = (3.4f * alpha).coerceAtLeast(0.8f))
                )
                drawCircle(
                    color = AuraViolet.copy(alpha = alpha * 0.25f),
                    radius = 6f + eased * 40f,
                    center = burst.origin
                )
                val count = 8
                for (k in 0 until count) {
                    val angle = (2.0 * PI * k / count) + (burst.seed % 10) * 0.14
                    val dist = 10f + eased * (50f + (k % 3) * 18f)
                    val sx = burst.origin.x + cos(angle).toFloat() * dist
                    val sy = burst.origin.y + sin(angle).toFloat() * dist
                    val col = SharedSparkColors[(k + burst.seed) % SharedSparkColors.size]
                    drawCircle(
                        color = col.copy(alpha = alpha * 0.88f),
                        radius = (3.8f * alpha).coerceAtLeast(1f),
                        center = Offset(sx, sy)
                    )
                }
            }
        }
}

object WallpaperBitmapRenderer {
    fun renderPresetToBitmap(preset: WallpaperPreset, width: Int = 1080, height: Int = 2400): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        val bgColors = when (preset) {
            WallpaperPreset.AURORA_BOREALIS -> intArrayOf(0xFF060B1E.toInt(), 0xFF0C1E42.toInt(), 0xFF070D1D.toInt())
            WallpaperPreset.CYBER_NEON -> intArrayOf(0xFF090418.toInt(), 0xFF1D0D42.toInt(), 0xFF070B1E.toInt())
            WallpaperPreset.STARLIGHT_NEBULA -> intArrayOf(0xFF03050F.toInt(), 0xFF11153A.toInt(), 0xFF040610.toInt())
            WallpaperPreset.SUNSET_GOLD -> intArrayOf(0xFF1A102E.toInt(), 0xFF6B224C.toInt(), 0xFFFF9A4B.toInt())
            WallpaperPreset.LIQUID_OCEAN -> intArrayOf(0xFF041426.toInt(), 0xFF0A3A63.toInt(), 0xFF05182E.toInt())
            WallpaperPreset.SAKURA_DREAM -> intArrayOf(0xFF1B102E.toInt(), 0xFF472057.toInt(), 0xFF211635.toInt())
            else -> intArrayOf(0xFF0A0C12.toInt(), 0xFF171C2A.toInt(), 0xFF080A0F.toInt())
        }
        p.shader = LinearGradient(0f, 0f, 0f, height.toFloat(), bgColors, null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)

        val orbs = when (preset) {
            WallpaperPreset.AURORA_BOREALIS -> listOf(
                Triple(0.25f, 0.22f, 0xAA2CEAA3.toInt()),
                Triple(0.80f, 0.48f, 0xAA4F8CFF.toInt()),
                Triple(0.40f, 0.78f, 0x999B5CFF.toInt())
            )
            WallpaperPreset.CYBER_NEON -> listOf(
                Triple(0.78f, 0.26f, 0xBBFF2E93.toInt()),
                Triple(0.22f, 0.65f, 0xBB00F0FF.toInt())
            )
            WallpaperPreset.SUNSET_GOLD -> listOf(
                Triple(0.50f, 0.64f, 0xCCFFE29F.toInt())
            )
            WallpaperPreset.LIQUID_OCEAN -> listOf(
                Triple(0.25f, 0.30f, 0xAA00E5FF.toInt()),
                Triple(0.75f, 0.62f, 0xAA2979FF.toInt())
            )
            WallpaperPreset.SAKURA_DREAM -> listOf(
                Triple(0.32f, 0.28f, 0xAAFF85B3.toInt()),
                Triple(0.72f, 0.72f, 0x99C084FC.toInt())
            )
            else -> listOf(
                Triple(0.38f, 0.32f, 0x776E45E2.toInt()),
                Triple(0.70f, 0.68f, 0x6638BDF8.toInt())
            )
        }
        for ((fx, fy, color) in orbs) {
            val cx = width * fx
            val cy = height * fy
            val rad = width * 0.85f
            p.shader = RadialGradient(cx, cy, rad, intArrayOf(color, 0x00000000), null, Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, rad, p)
        }

        p.shader = null
        for (i in 0 until 60) {
            val sx = ((i * 7919) % 1000) / 1000f * width
            val sy = ((i * 4273) % 1000) / 1000f * height
            p.color = 0xAAFFFFFF.toInt()
            c.drawCircle(sx, sy, if (i % 6 == 0) 4.5f else 2.2f, p)
        }
        return bmp
    }
}
