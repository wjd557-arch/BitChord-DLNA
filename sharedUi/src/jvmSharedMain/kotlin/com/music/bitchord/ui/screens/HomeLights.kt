package com.music.bitchord.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.ui.player.PlayerPlatform
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.material3.MaterialTheme
import com.music.bitchord.ui.theme.rememberArtworkPalette
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.delay
import kotlin.math.abs

object HomeAmbientPreference {
    val enabled = kotlinx.coroutines.flow.MutableStateFlow(true)
}

internal class HomeLights {
    var viewport by mutableStateOf(Rect.Zero)
    val covers = mutableStateMapOf<Any, Pair<String, Rect>>()

    fun nearest(x: Float, y: Float): String? {
        val screen = viewport
        if (screen.isEmpty) return null
        val px = screen.left + screen.width * x
        val py = screen.top + screen.height * y
        var best = Float.MAX_VALUE
        var chosen: String? = null
        for ((url, bounds) in covers.values) {
            if (bounds.isEmpty || !bounds.overlaps(screen)) continue
            val cost = abs(bounds.center.y - py) + abs(bounds.center.x - px) * 0.65f
            if (cost < best) {
                chosen = url
                best = cost
            }
        }
        return chosen
    }
}

internal val LocalHomeLights = staticCompositionLocalOf<HomeLights?> { null }

@Composable
internal fun Modifier.homeCover(url: String?): Modifier {
    val lights = LocalHomeLights.current ?: return this
    if (url.isNullOrBlank()) return this
    val key = remember(url) { Any() }
    DisposableEffect(lights, key) {
        onDispose { lights.covers.remove(key) }
    }
    return onGloballyPositioned { pos ->
        lights.covers[key] = url to pos.boundsInRoot()
    }
}

@Composable
private fun HomeWash(lights: HomeLights, modifier: Modifier, fallback: String?) {
    var cover by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(lights) {
        snapshotFlow { lights.nearest(.34f, .14f) }
            .collectLatest { url ->
                delay(100)
                cover = url
            }
    }
    val base = MaterialTheme.colorScheme.background
    val dark = base.luminance() < .5f
    val reduce by PlayerPlatform.host.settings.reduceAnimation.collectAsStateWithLifecycle()
    @Composable
    fun tint(url: String?): Color {
        val palette = rememberArtworkPalette(url?.takeUnless { it.startsWith("ambient:") })
        val color = when (url) {
            null -> base
            "ambient:violet" -> Color(0xFF7653DB)
            "ambient:rose" -> Color(0xFFDE456A)
            else -> lerp(palette.wash, palette.accent, .72f)
        }
        return animateColorAsState(lerp(base, color, if (dark) .54f else .34f),
            tween(if (reduce) 0 else 320), label = "Home artwork wash").value
    }
    val top = tint(cover ?: fallback)
    Box(modifier.onGloballyPositioned { lights.viewport = it.boundsInRoot() }.headerTint(top, base))
}

private fun Modifier.headerTint(top: Color, base: Color) = drawWithCache {
    val depth = minOf(size.width * .58f, size.height * .34f).coerceAtLeast(1f)
    val edge = Brush.verticalGradient(
        0f to lerp(base, top, .68f), .54f to lerp(base, top, .26f), 1f to base,
        endY = depth * .87f,
    )
    val glow = Brush.radialGradient(
        0f to top, .4f to top.copy(alpha = .76f), .78f to top.copy(alpha = .19f),
        1f to top.copy(alpha = 0f),
        center = androidx.compose.ui.geometry.Offset(size.width * .5f, 0f),
        radius = depth,
    )
    val area = androidx.compose.ui.geometry.Size(size.width, depth)
    onDrawBehind {
        drawRect(edge, size = area)
        drawRect(glow, size = area)
    }
}

@Composable
fun AmbientPage(fallback: String?, content: @Composable () -> Unit) {
    val enabled by HomeAmbientPreference.enabled.collectAsStateWithLifecycle()
    val lights = remember(enabled) { if (enabled) HomeLights() else null }
    CompositionLocalProvider(LocalHomeLights provides lights) {
        Box(Modifier.fillMaxSize()) {
            if (lights != null) HomeWash(lights, Modifier.matchParentSize(), fallback)
            content()
        }
    }
}

@Composable
fun Modifier.detailHeaderTint(base: Color, accent: Color): Modifier {
    val enabled by HomeAmbientPreference.enabled.collectAsStateWithLifecycle()
    return if (enabled) headerTint(lerp(base, accent, .32f), base) else this
}
