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
    var urls by remember { mutableStateOf<Pair<String?, String?>>(null to null) }
    LaunchedEffect(lights) {
        snapshotFlow { lights.nearest(.28f, .22f) to lights.nearest(.64f, .75f) }
            .collectLatest { pair ->
                delay(100)
                urls = pair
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
        return animateColorAsState(lerp(base, color, if (dark) .43f else .29f),
            tween(if (reduce) 0 else 320), label = "Home artwork wash").value
    }
    val top = tint(urls.first)
    val bottom = tint(urls.second)
    Box(modifier.onGloballyPositioned { lights.viewport = it.boundsInRoot() }.drawWithCache {
        val wash = Brush.verticalGradient(
            0f to top,
            .26f to lerp(base, top, .77f),
            .49f to lerp(base, lerp(top, bottom, .5f), .28f),
            .78f to lerp(base, bottom, .81f),
            1f to bottom,
        )
        onDrawBehind { drawRect(wash) }
    })
}
