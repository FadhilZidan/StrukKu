package id.struku.app.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** true bila pengguna mematikan animasi di Opsi pengembang / Aksesibilitas ("Hapus animasi"). */
@Composable
fun reducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}

/** Mikrointeraksi: elemen sedikit mengecil saat ditekan, lalu memantul kembali. */
fun Modifier.pressScale(interaction: MutableInteractionSource, pressedScale: Float = .96f): Modifier = composed {
    val pressed by interaction.collectIsPressedAsState()
    val s by animateFloatAsState(
        if (pressed) pressedScale else 1f,
        spring(dampingRatio = .55f, stiffness = 600f),
        label = "press",
    )
    graphicsLayer { scaleX = s; scaleY = s }
}

/** Angka yang "menghitung naik" dari nilai sebelumnya ke [target]. */
@Composable
fun animatedLong(target: Long, durationMs: Int = 900): Long {
    val reduce = reducedMotion()
    val anim = remember { Animatable(0f) }
    LaunchedEffect(target) {
        if (reduce) anim.snapTo(target.toFloat())
        else anim.animateTo(target.toFloat(), tween(durationMs, easing = FastOutSlowInEasing))
    }
    return anim.value.toLong()
}

/** Progres 0..1 yang tumbuh saat pertama tampil (grafik, cincin, meter). */
@Composable
fun animatedProgress(target: Float, durationMs: Int = 800, delayMs: Int = 0): Float {
    val reduce = reducedMotion()
    val anim = remember { Animatable(if (reduce) target else 0f) }
    LaunchedEffect(target) {
        if (reduce) anim.snapTo(target)
        else anim.animateTo(target, tween(durationMs, delayMillis = delayMs, easing = FastOutSlowInEasing))
    }
    return anim.value
}

/** Nilai 0..1 yang berulang terus. Hanya untuk penanda proses (garis baca saat OCR, struk tercetak saat memuat). Diam di [still] bila animasi dimatikan. */
@Composable
fun loop(durationMs: Int, reverse: Boolean = false, still: Float = 0f, label: String = "loop"): State<Float> {
    val reduce = reducedMotion()
    val t = rememberInfiniteTransition(label = label)
    val v = t.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(durationMs, easing = if (reverse) FastOutSlowInEasing else LinearEasing), if (reverse) RepeatMode.Reverse else RepeatMode.Restart),
        label = label,
    )
    return if (reduce) remember { androidx.compose.runtime.mutableFloatStateOf(still) } else v
}

/**
 * Bentuk struk: sudut atas membulat, tepi bawah bergerigi seperti kertas yang disobek.
 * [teeth] jumlah gigi, [depth] kedalaman gigi.
 */
class TornReceiptShape(
    private val corner: Float = 26f,
    private val teeth: Int = 18,
    private val depthDp: Float = 7f,
    private val topTorn: Boolean = false,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val d = with(density) { depthDp.dp.toPx() }
        val r = with(density) { corner.dp.toPx() }.coerceAtMost(size.minDimension / 2)
        val step = size.width / teeth
        val p = Path()
        if (topTorn) {
            p.moveTo(0f, d)
            for (i in 0 until teeth) {
                p.lineTo(i * step + step / 2, 0f)
                p.lineTo((i + 1) * step, d)
            }
        } else {
            p.moveTo(0f, r)
            p.quadraticTo(0f, 0f, r, 0f)
            p.lineTo(size.width - r, 0f)
            p.quadraticTo(size.width, 0f, size.width, r)
        }
        p.lineTo(size.width, size.height - d)
        for (i in teeth downTo 1) {
            p.lineTo(i * step - step / 2, size.height)
            p.lineTo((i - 1) * step, size.height - d)
        }
        p.close()
        return Outline.Generic(p)
    }
}
