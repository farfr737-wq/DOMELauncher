package dev.hy.dome

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Собственные иконки интерфейса: рисуются линиями, без системных эмодзи и шрифтов. */
enum class Ic {
    Search, Settings, Widgets, Sparkle, Lock, Unlock, Trash, Folder, Desk, Edit, Image, Up, Back,
    Close, Plus, Minus, Check, Move, Info, Grid, Save, EyeOff, Undo, Chevron, Shield, Resize,
    Backspace, Finger, Page, Shape
}

@Composable
fun Ico(kind: Ic, modifier: Modifier = Modifier, size: Dp = 24.dp, color: Color = Color.White) {
    Canvas(modifier.size(size)) { drawIcon(kind, this.size.minDimension, color) }
}

private fun DrawScope.drawIcon(kind: Ic, s: Float, c: Color) {
    val sw = s * 0.085f
    val st = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun o(x: Float, y: Float) = Offset(x * s, y * s)
    fun line(a: Float, b: Float, x: Float, y: Float) = drawLine(c, o(a, b), o(x, y), sw, StrokeCap.Round)
    fun dot(x: Float, y: Float, r: Float) = drawCircle(c, r * s, o(x, y), style = Fill)
    fun ring(x: Float, y: Float, r: Float) = drawCircle(c, r * s, o(x, y), style = st)
    fun rr(x: Float, y: Float, w: Float, h: Float, r: Float) =
        drawRoundRect(c, o(x, y), Size(w * s, h * s), CornerRadius(r * s), style = st)
    fun poly(vararg p: Float, close: Boolean = false) {
        val path = Path()
        path.moveTo(p[0] * s, p[1] * s)
        var i = 2
        while (i < p.size) {
            path.lineTo(p[i] * s, p[i + 1] * s)
            i += 2
        }
        if (close) path.close()
        drawPath(path, c, style = st)
    }
    fun Path.m(x: Float, y: Float) = moveTo(x * s, y * s)
    fun Path.l(x: Float, y: Float) = lineTo(x * s, y * s)
    fun Path.q(cx: Float, cy: Float, x: Float, y: Float) = quadraticBezierTo(cx * s, cy * s, x * s, y * s)
    fun Path.b(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float) =
        cubicTo(x1 * s, y1 * s, x2 * s, y2 * s, x * s, y * s)
    fun draw(build: Path.() -> Unit) {
        val p = Path()
        p.build()
        drawPath(p, c, style = st)
    }

    when (kind) {
        Ic.Search -> { ring(0.44f, 0.44f, 0.26f); line(0.64f, 0.64f, 0.85f, 0.85f) }
        Ic.Settings -> {
            ring(0.5f, 0.5f, 0.2f)
            for (i in 0 until 8) {
                val a = i * PI / 4
                val ca = cos(a).toFloat()
                val sa = sin(a).toFloat()
                line(0.5f + ca * 0.3f, 0.5f + sa * 0.3f, 0.5f + ca * 0.4f, 0.5f + sa * 0.4f)
            }
        }
        Ic.Widgets -> {
            rr(0.16f, 0.16f, 0.28f, 0.28f, 0.06f)
            rr(0.56f, 0.16f, 0.28f, 0.28f, 0.06f)
            rr(0.16f, 0.56f, 0.28f, 0.28f, 0.06f)
            line(0.7f, 0.58f, 0.7f, 0.82f); line(0.58f, 0.7f, 0.82f, 0.7f)
        }
        Ic.Sparkle -> {
            draw {
                m(0.5f, 0.12f); q(0.5f, 0.5f, 0.88f, 0.5f); q(0.5f, 0.5f, 0.5f, 0.88f)
                q(0.5f, 0.5f, 0.12f, 0.5f); q(0.5f, 0.5f, 0.5f, 0.12f); close()
            }
            dot(0.8f, 0.2f, 0.05f)
        }
        Ic.Lock -> {
            rr(0.24f, 0.46f, 0.52f, 0.38f, 0.08f)
            draw { m(0.34f, 0.46f); l(0.34f, 0.36f); b(0.34f, 0.14f, 0.66f, 0.14f, 0.66f, 0.36f); l(0.66f, 0.46f) }
            dot(0.5f, 0.65f, 0.045f)
        }
        Ic.Unlock -> {
            rr(0.24f, 0.46f, 0.52f, 0.38f, 0.08f)
            draw { m(0.34f, 0.46f); l(0.34f, 0.36f); b(0.34f, 0.14f, 0.66f, 0.14f, 0.66f, 0.28f) }
            dot(0.5f, 0.65f, 0.045f)
        }
        Ic.Trash -> {
            line(0.2f, 0.28f, 0.8f, 0.28f)
            poly(0.4f, 0.28f, 0.4f, 0.18f, 0.6f, 0.18f, 0.6f, 0.28f)
            poly(0.27f, 0.28f, 0.32f, 0.84f, 0.68f, 0.84f, 0.73f, 0.28f)
            line(0.45f, 0.42f, 0.45f, 0.7f); line(0.55f, 0.42f, 0.55f, 0.7f)
        }
        Ic.Folder -> poly(0.14f, 0.3f, 0.38f, 0.3f, 0.46f, 0.4f, 0.86f, 0.4f, 0.86f, 0.78f, 0.14f, 0.78f, close = true)
        Ic.Desk -> {
            rr(0.14f, 0.2f, 0.72f, 0.5f, 0.06f)
            line(0.5f, 0.7f, 0.5f, 0.82f); line(0.34f, 0.82f, 0.66f, 0.82f)
            rr(0.24f, 0.3f, 0.2f, 0.14f, 0.03f)
        }
        Ic.Edit -> {
            poly(0.22f, 0.78f, 0.28f, 0.56f, 0.62f, 0.22f, 0.78f, 0.38f, 0.44f, 0.72f, close = true)
            line(0.54f, 0.3f, 0.7f, 0.46f)
        }
        Ic.Image -> {
            rr(0.16f, 0.2f, 0.68f, 0.6f, 0.06f)
            ring(0.36f, 0.4f, 0.07f)
            poly(0.16f, 0.72f, 0.42f, 0.5f, 0.58f, 0.64f, 0.68f, 0.56f, 0.84f, 0.7f)
        }
        Ic.Up -> { line(0.5f, 0.8f, 0.5f, 0.22f); poly(0.28f, 0.42f, 0.5f, 0.2f, 0.72f, 0.42f) }
        Ic.Back -> { line(0.82f, 0.5f, 0.2f, 0.5f); poly(0.42f, 0.28f, 0.2f, 0.5f, 0.42f, 0.72f) }
        Ic.Close -> { line(0.22f, 0.22f, 0.78f, 0.78f); line(0.78f, 0.22f, 0.22f, 0.78f) }
        Ic.Plus -> { line(0.5f, 0.2f, 0.5f, 0.8f); line(0.2f, 0.5f, 0.8f, 0.5f) }
        Ic.Minus -> line(0.2f, 0.5f, 0.8f, 0.5f)
        Ic.Check -> poly(0.2f, 0.54f, 0.42f, 0.74f, 0.8f, 0.28f)
        Ic.Move -> {
            line(0.5f, 0.15f, 0.5f, 0.85f); line(0.15f, 0.5f, 0.85f, 0.5f)
            poly(0.4f, 0.25f, 0.5f, 0.15f, 0.6f, 0.25f); poly(0.4f, 0.75f, 0.5f, 0.85f, 0.6f, 0.75f)
            poly(0.25f, 0.4f, 0.15f, 0.5f, 0.25f, 0.6f); poly(0.75f, 0.4f, 0.85f, 0.5f, 0.75f, 0.6f)
        }
        Ic.Info -> { ring(0.5f, 0.5f, 0.34f); line(0.5f, 0.46f, 0.5f, 0.68f); dot(0.5f, 0.32f, 0.045f) }
        Ic.Grid -> for (i in 0..2) for (j in 0..2) dot(0.25f + i * 0.25f, 0.25f + j * 0.25f, 0.065f)
        Ic.Save -> {
            line(0.5f, 0.18f, 0.5f, 0.62f); poly(0.32f, 0.46f, 0.5f, 0.64f, 0.68f, 0.46f)
            poly(0.2f, 0.62f, 0.2f, 0.82f, 0.8f, 0.82f, 0.8f, 0.62f)
        }
        Ic.EyeOff -> {
            draw { m(0.12f, 0.5f); q(0.5f, 0.15f, 0.88f, 0.5f); q(0.5f, 0.85f, 0.12f, 0.5f) }
            ring(0.5f, 0.5f, 0.1f); line(0.2f, 0.8f, 0.8f, 0.2f)
        }
        Ic.Undo -> {
            poly(0.2f, 0.22f, 0.2f, 0.42f, 0.4f, 0.42f)
            draw { m(0.22f, 0.42f); b(0.4f, 0.2f, 0.8f, 0.25f, 0.8f, 0.58f); b(0.8f, 0.75f, 0.65f, 0.82f, 0.5f, 0.82f) }
        }
        Ic.Chevron -> poly(0.38f, 0.22f, 0.64f, 0.5f, 0.38f, 0.78f)
        Ic.Shield -> draw {
            m(0.5f, 0.14f); l(0.8f, 0.26f); l(0.8f, 0.5f); b(0.8f, 0.7f, 0.64f, 0.82f, 0.5f, 0.88f)
            b(0.36f, 0.82f, 0.2f, 0.7f, 0.2f, 0.5f); l(0.2f, 0.26f); close()
        }
        Ic.Resize -> {
            line(0.22f, 0.78f, 0.78f, 0.22f)
            poly(0.22f, 0.55f, 0.22f, 0.78f, 0.45f, 0.78f); poly(0.55f, 0.22f, 0.78f, 0.22f, 0.78f, 0.45f)
        }
        Ic.Backspace -> {
            poly(0.14f, 0.5f, 0.32f, 0.26f, 0.86f, 0.26f, 0.86f, 0.74f, 0.32f, 0.74f, close = true)
            line(0.5f, 0.4f, 0.72f, 0.6f); line(0.72f, 0.4f, 0.5f, 0.6f)
        }
        Ic.Finger -> {
            for (r in listOf(0.14f, 0.25f, 0.36f)) {
                drawArc(c, 200f, 140f, false, o(0.5f - r, 0.58f - r), Size(2 * r * s, 2 * r * s), style = st)
            }
            line(0.5f, 0.5f, 0.5f, 0.84f)
        }
        Ic.Page -> { rr(0.28f, 0.14f, 0.52f, 0.62f, 0.06f); poly(0.2f, 0.3f, 0.2f, 0.86f, 0.66f, 0.86f) }
        Ic.Shape -> { rr(0.14f, 0.3f, 0.4f, 0.4f, 0.08f); ring(0.64f, 0.5f, 0.2f) }
    }
}
