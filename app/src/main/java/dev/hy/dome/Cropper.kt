package dev.hy.dome

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min

/** Подрезка картинки для значка: двигай пальцем, масштабируй щипком. */
@Composable
fun CropScreen(vm: LauncherVM, o: Overlay.Crop, accent: Color, close: () -> Unit) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val node = vm.st.byId(o.id)
    val loaded by produceState<Result<Bitmap>?>(null, o.uri) {
        value = withContext(Dispatchers.IO) {
            val d = Pics.decode(ctx, o.uri, 2048)
            if (d != null) Result.success(d) else Result.failure(IllegalStateException("decode"))
        }
    }
    val bmp: Bitmap? = loaded?.getOrNull()
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val frameDp = 300.dp
    val frame = with(density) { frameDp.toPx() }

    fun clamp(off: Offset, s: Float, b: Bitmap): Offset {
        val k0 = frame / min(b.width, b.height)
        val ex = ((b.width * k0 * s) - frame).coerceAtLeast(0f) / 2f
        val ey = ((b.height * k0 * s) - frame).coerceAtLeast(0f) / 2f
        return Offset(off.x.coerceIn(-ex, ex), off.y.coerceIn(-ey, ey))
    }

    fun apply(b: Bitmap) {
        val k = frame / min(b.width, b.height) * scale
        val side = (frame / k).coerceAtMost(min(b.width, b.height).toFloat())
        val cx = b.width / 2f - offset.x / k
        val cy = b.height / 2f - offset.y / k
        val left = (cx - side / 2f).coerceIn(0f, (b.width - side).coerceAtLeast(0f))
        val top = (cy - side / 2f).coerceIn(0f, (b.height - side).coerceAtLeast(0f))
        val s = side.toInt().coerceAtLeast(1)
        val crop = Bitmap.createBitmap(b, left.toInt(), top.toInt(), min(s, b.width - left.toInt()), min(s, b.height - top.toInt()))
        val out = Bitmap.createScaledBitmap(crop, 512, 512, true)
        vm.setIcon(o.id, out)
    }

    Box(Modifier.fillMaxSize().background(Color(0xF4070B14)).noRipple {}) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(Ic.Close, accent, onClick = close)
                Txt("Подрезка значка", 20, bold = true, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(16.dp))
            val b = bmp
            if (b == null) {
                if (loaded == null) Txt("Открываю картинку…", 15, Ui.sub)
                else {
                    Txt("Не удалось открыть эту картинку. Попробуй другую.", 15, Ui.sub, center = true)
                    Spacer(Modifier.height(16.dp))
                    Pill("Закрыть", accent) { close() }
                }
            } else {
                Txt("Двигай картинку и приближай двумя пальцами. Видна будет та часть, что внутри рамки.", 13, Ui.sub, center = true)
                Spacer(Modifier.height(20.dp))
                Box(
                    Modifier.size(frameDp).clip(shapeOf(node?.shape ?: SHAPE_ROUND)).background(Color.Black)
                        .pointerInput(b) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val ns = (scale * zoom).coerceIn(1f, 6f)
                                scale = ns
                                offset = clamp(offset + pan, ns, b)
                            }
                        },
                ) {
                    Image(
                        bitmap = b.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            scaleX = scale; scaleY = scale
                            translationX = offset.x; translationY = offset.y
                        },
                    )
                }
                Spacer(Modifier.height(24.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill("Отмена", accent, filled = false) { close() }
                    Pill("Готово", accent) { apply(b); close() }
                }
            }
        }
    }
}
