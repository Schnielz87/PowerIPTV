package com.poweriptv.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Start-Animation "Lichtsprung" (gemeinsam fuer Android und Windows):
 * Lichtstreifen rasen heran (0-1,35 s), Blitz, das Logo erscheint mit dem Schriftzug,
 * ab 2,85 s fliegt das Logo auf den Zuschauer zu und die Streifen rasen nach aussen weg,
 * zum Schluss blendet das Bild aus und gibt die Startseite frei (gut 3,7 s).
 * Der passende Ton (Kinosaal Streicher) wird von der jeweiligen App dazu abgespielt.
 */
object WarpTimeline {
    const val FLASH = 1.35f
    const val LEAVE = 2.85f
    const val STREAKS_OUT_END = 3.6f
    const val FADE_START = 3.35f
    const val END = 3.75f
}

private class Star(val angle: Float, val dist: Float, val color: Color)

private val StarBlue = Color(0xFF2A7BFF)
private val StarCyan = Color(0xFF7AE0FF)
private val StarWarm = Color(0xFFFFD9A0)

private fun clamp01(v: Float) = min(1f, max(0f, v))
private fun easeOut(v: Float) = 1f - (1f - clamp01(v)).pow(3)
private fun easeIn(v: Float) = clamp01(v).pow(2.2f)
/** Fortschritt 0..1 zwischen zwei Zeitpunkten. */
private fun seg(t: Float, from: Float, to: Float) = clamp01((t - from) / (to - from))

@Composable
fun WarpIntro(
    onFinished: () -> Unit,
    background: Color,
    logo: @Composable (Modifier) -> Unit,
    wordmark: @Composable () -> Unit,
    footer: (@Composable () -> Unit)? = null,
) {
    var t by remember { mutableFloatStateOf(0f) }
    val stars = remember {
        val rnd = kotlin.random.Random(7)
        List(420) {
            val c = rnd.nextFloat()
            Star(rnd.nextFloat() * 6.283f, 0.15f + rnd.nextFloat() * 1.2f, if (c < .2f) StarWarm else if (c < .6f) StarCyan else StarBlue)
        }
    }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            t = (now - start) / 1_000_000_000f
            if (t >= WarpTimeline.END) break
        }
        onFinished()
    }
    val density = LocalDensity.current
    // Zum Schluss blendet alles aus, dahinter liegt schon die Startseite
    val fadeAll = 1f - seg(t, WarpTimeline.FADE_START, WarpTimeline.END)
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = fadeAll }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(background)
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f
            val reach = max(w, h)
            val px = density.density
            fun streaks(sp: Float, outward: Boolean, alpha: Float) {
                for (s in stars) {
                    val d = if (outward) (s.dist * .6f + sp * 1.6f) % 1.6f else (((s.dist - sp * 1.4f) % 1.4f) + 1.4f) % 1.4f
                    val r1 = d * reach
                    val r2 = r1 + (20f + sp * 260f) * px
                    val a = clamp01(alpha * min(1f, d * 2f))
                    if (a <= 0.01f) continue
                    val ca = cos(s.angle)
                    val sa = sin(s.angle)
                    drawLine(
                        s.color.copy(alpha = a),
                        Offset(cx + ca * r1, cy + sa * r1),
                        Offset(cx + ca * r2, cy + sa * r2),
                        strokeWidth = (1f + sp * 2f) * px,
                        cap = StrokeCap.Round,
                    )
                }
            }
            when {
                t < WarpTimeline.FLASH -> streaks((t / WarpTimeline.FLASH).pow(2.4f), false, 1f)
                t < WarpTimeline.LEAVE -> {
                    drawRect(Brush.radialGradient(listOf(StarCyan.copy(alpha = .28f), Color.Transparent), Offset(cx, cy), w * .45f))
                    val flash = 1f - seg(t, WarpTimeline.FLASH, WarpTimeline.FLASH + .5f)
                    if (flash > 0f) drawRect(Color.White.copy(alpha = flash))
                }
                t < WarpTimeline.STREAKS_OUT_END -> {
                    val p = seg(t, WarpTimeline.LEAVE, WarpTimeline.STREAKS_OUT_END)
                    streaks(p.pow(.7f), true, 1f - p)
                }
            }
        }
        // Logo: erscheint nach dem Blitz, federt leicht, fliegt dann auf den Zuschauer zu
        val logoIn = easeOut(seg(t, 1.38f, 2.28f))
        val settle = easeOut(seg(t, 2.15f, 2.85f))
        val leave = easeIn(seg(t, WarpTimeline.LEAVE, 3.5f))
        val logoScale = (0.6f + 0.46f * logoIn) - 0.06f * settle + 6f * leave
        val logoAlpha = logoIn * (1f - leave)
        // Schrift: kommt nach dem Logo, sinkt vor dem Abgang weg
        val wordIn = easeOut(seg(t, 1.75f, 2.35f))
        val wordOut = seg(t, 2.7f, 2.96f)
        val footIn = easeOut(seg(t, 2.05f, 2.65f))
        val footOut = seg(t, 2.7f, 2.92f)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            logo(Modifier.graphicsLayer { scaleX = logoScale; scaleY = logoScale; alpha = logoAlpha })
            Spacer(Modifier.height(20.dp))
            Box(Modifier.graphicsLayer { alpha = wordIn * (1f - wordOut); translationY = 18.dp.toPx() * wordOut }) { wordmark() }
            if (footer != null) {
                Spacer(Modifier.height(8.dp))
                Box(Modifier.graphicsLayer { alpha = footIn * (1f - footOut); translationY = 18.dp.toPx() * footOut }) { footer() }
            }
        }
    }
}
