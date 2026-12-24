package com.music.bitchord.ui.screens

import androidx.compose.foundation.layout.Box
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
internal fun HomeWash(lights: HomeLights, modifier: Modifier) {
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
    val top = tint(cover)
    Box(modifier.onGloballyPositioned { lights.viewport = it.boundsInRoot() }.drawWithCache {
        val radius = minOf(size.width * .64f, size.height * .37f).coerceAtLeast(1f)
        val wash = Brush.radialGradient(
            0f to top,
            .42f to lerp(base, top, .85f),
            .74f to lerp(base, top, .35f),
            1f to base,
            center = androidx.compose.ui.geometry.Offset(size.width / 2f, 0f),
            radius = radius,
        )
        onDrawBehind { drawRect(wash, size = androidx.compose.ui.geometry.Size(size.width, radius)) }
    })
}
