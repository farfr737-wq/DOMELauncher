package dev.hy.dome

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

fun accentOf(themes: List<Theme>): Color = Color(themes.firstOrNull()?.accent ?: DEFAULT_ACCENT)

// ---------------------------------------------------------------- частицы

private class P(
    val type: Particle,
    var x: Float,
    var y: Float,
    val size: Float,
    val speed: Float,
    val sway: Float,
    val phase: Float,
    val alpha: Float,
    var rot: Float,
    val vr: Float,
    val hue: Int,
)

private fun spawn(type: Particle, anywhere: Boolean): P {
    val r = Random
    val speed = when (type) {
        Particle.SNOW -> 0.04f + r.nextFloat() * 0.06f
        Particle.LEAF -> 0.05f + r.nextFloat() * 0.04f
        Particle.PETAL -> 0.04f + r.nextFloat() * 0.04f
        Particle.CONFETTI -> 0.08f + r.nextFloat() * 0.06f
        Particle.HEART -> -(0.04f + r.nextFloat() * 0.04f)
        Particle.BAT -> 0.05f + r.nextFloat() * 0.07f
    }
    val startY = when {
        type == Particle.BAT -> 0.05f + r.nextFloat() * 0.7f
        anywhere -> r.nextFloat()
        speed < 0f -> 1.05f
        else -> -0.05f
    }
    return P(
        type = type,
        x = if (type == Particle.BAT && !anywhere) 1.1f else r.nextFloat(),
        y = startY,
        size = 0.55f + r.nextFloat() * 0.8f,
        speed = speed,
        sway = 0.6f + r.nextFloat() * 1.4f,
        phase = r.nextFloat() * 6.28f,
        alpha = 0.35f + r.nextFloat() * 0.45f,
        rot = r.nextFloat() * 360f,
        vr = (r.nextFloat() - 0.5f) * 120f,
        hue = r.nextInt(4),
    )
}

private fun P.step(dt: Float, t: Float) {
    if (type == Particle.BAT) {
        x -= speed * dt
        y += sin(t * sway + phase) * 0.06f * dt
        if (x < -0.12f) {
            x = 1.12f
            y = 0.05f + Random.nextFloat() * 0.7f
        }
        return
    }
    y += speed * dt
    x += cos(t * sway + phase) * 0.025f * dt
    rot += vr * dt
    if (y > 1.06f || y < -0.06f) {
        y = if (speed < 0f) 1.05f else -0.05f
        x = Random.nextFloat()
    }
}

private val leafColors = listOf(Color(0xFFE67E22), Color(0xFFC0392B), Color(0xFFF1C40F), Color(0xFFD35400))
private val petalColors = listOf(Color(0xFFFFC1D9), Color.White, Color(0xFFFFE0EC), Color(0xFFFFD6A5))
private val confettiColors = listOf(Color(0xFFFF5D8F), Color(0xFFFFD166), Color(0xFF06D6A0), Color(0xFF4CC9F0))

private fun heartPath(cx: Float, cy: Float, r: Float) = Path().apply {
    moveTo(cx, cy + r * 0.9f)
    cubicTo(cx - r * 1.6f, cy - r * 0.2f, cx - r * 0.7f, cy - r * 1.3f, cx, cy - r * 0.4f)
    cubicTo(cx + r * 0.7f, cy - r * 1.3f, cx + r * 1.6f, cy - r * 0.2f, cx, cy + r * 0.9f)
    close()
}

private fun DrawScope.drawParticle(p: P, w: Float, h: Float, d: Float, t: Float) {
    val c = Offset(p.x * w, p.y * h)
    val u = 3.5f * d * p.size
    when (p.type) {
        Particle.SNOW -> drawCircle(Color.White.copy(alpha = p.alpha), u * 0.5f, c)
        Particle.LEAF -> rotate(p.rot, c) {
            drawOval(leafColors[p.hue].copy(alpha = p.alpha + 0.1f), c - Offset(u * 1.6f, u * 0.8f), Size(u * 3.2f, u * 1.6f))
        }
        Particle.PETAL -> rotate(p.rot, c) {
            drawOval(petalColors[p.hue].copy(alpha = p.alpha + 0.1f), c - Offset(u, u * 0.5f), Size(u * 2f, u))
        }
        Particle.CONFETTI -> rotate(p.rot, c) {
            drawRect(confettiColors[p.hue].copy(alpha = p.alpha + 0.2f), c - Offset(u * 0.8f, u * 0.4f), Size(u * 1.6f, u * 0.8f))
        }
        Particle.HEART -> drawPath(heartPath(c.x, c.y, u * 1.1f), Color(0xFFFF4D6D).copy(alpha = p.alpha))
        Particle.BAT -> {
            val k = 1.9f * u
            val f = abs(sin(t * 9f + p.phase))
            val body = Color(0xFF2B1B3D).copy(alpha = 0.85f)
            val edge = Color(0xFFFF8A1F).copy(alpha = 0.35f)
            for (side in listOf(-1f, 1f)) {
                val wing = Path().apply {
                    moveTo(c.x, c.y)
                    quadraticBezierTo(c.x + side * k * 1.0f, c.y - k * (0.9f * f + 0.15f), c.x + side * k * 1.7f, c.y + k * 0.1f)
                    quadraticBezierTo(c.x + side * k * 1.15f, c.y + k * 0.15f, c.x + side * k * 0.85f, c.y + k * 0.5f)
                    quadraticBezierTo(c.x + side * k * 0.5f, c.y + k * 0.15f, c.x, c.y + k * 0.3f)
                    close()
                }
                drawPath(wing, body)
                drawPath(wing, edge, style = Stroke(0.8f * d))
            }
            drawOval(body, c - Offset(k * 0.18f, k * 0.25f), Size(k * 0.36f, k * 0.6f))
        }
    }
}

/** Падающие частицы. Не перехватывает касания. Ставится под или над содержимым. */
@Composable
fun ParticleLayer(types: List<Particle>, intensity: Float, modifier: Modifier = Modifier) {
    if (types.isEmpty()) return
    val density = LocalDensity.current.density
    val total = (12 + 70 * intensity).toInt()
    val per = (total / types.size).coerceAtLeast(6)
    val key = types.joinToString(",") { it.name } + "/" + per
    val list = remember(key) { types.flatMap { t -> List(per) { spawn(t, true) } } }
    var tick by remember { mutableLongStateOf(0L) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(key) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            while (true) {
                androidx.compose.runtime.withFrameNanos { now ->
                    val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f)
                    last = now
                    val t = now / 1e9f
                    for (p in list) p.step(dt, t)
                    tick = now
                }
            }
        }
    }
    Canvas(modifier.fillMaxSize()) {
        val t = tick / 1e9f
        for (p in list) drawParticle(p, size.width, size.height, density, t)
    }
}

// ---------------------------------------------------------------- украшения иконок и виджетов

fun Modifier.themeDecor(decors: List<Decor>): Modifier =
    if (decors.isEmpty()) this else drawWithContent {
        drawContent()
        for (dc in decors) drawDecor(dc, size, density)
    }

private val capWidths = floatArrayOf(0.22f, 0.18f, 0.26f, 0.16f, 0.18f)
private val capDrops = floatArrayOf(1.0f, 0.7f, 1.25f, 0.8f, 1.05f)

private fun DrawScope.drawDecor(kind: Decor, size: Size, d: Float) {
    val m = min(size.width, size.height)
    when (kind) {
        Decor.SNOWCAP -> {
            val h = (m * 0.16f).coerceIn(4f * d, 14f * d)
            val ext = h * 0.15f
            val total = size.width + ext * 2
            val path = Path().apply {
                moveTo(-ext, -h * 0.3f)
                lineTo(size.width + ext, -h * 0.3f)
                lineTo(size.width + ext, h * 0.55f)
                var cx = size.width + ext
                for (i in capWidths.indices.reversed()) {
                    val nx = cx - capWidths[i] * total
                    quadraticBezierTo((cx + nx) / 2f, h * capDrops[i] * 1.9f, nx, h * 0.55f)
                    cx = nx
                }
                close()
            }
            drawPath(path, Color.White.copy(alpha = 0.96f))
            drawPath(path, Color(0xFFBFD9F2).copy(alpha = 0.9f), style = Stroke(0.8f * d))
        }
        Decor.COBWEB -> {
            val r = m * 0.5f
            val col = Color.White.copy(alpha = 0.6f)
            val sw = 0.9f * d
            val angles = listOf(0.0, 30.0, 60.0, 90.0).map { it * PI / 180.0 }
            fun pt(rr: Float, a: Double) = Offset((cos(a) * rr).toFloat(), (sin(a) * rr).toFloat())
            for (a in angles) drawLine(col, Offset.Zero, pt(r, a), sw)
            for (k in 1..3) {
                val rr = r * k / 3.2f
                val path = Path().apply {
                    val s = pt(rr, angles[0])
                    moveTo(s.x, s.y)
                    for (i in 0 until angles.size - 1) {
                        val mid = (angles[i] + angles[i + 1]) / 2.0
                        val ctrl = pt(rr * 0.8f, mid)
                        val e = pt(rr, angles[i + 1])
                        quadraticBezierTo(ctrl.x, ctrl.y, e.x, e.y)
                    }
                }
                drawPath(path, col, style = Stroke(sw))
            }
        }
        Decor.EGG -> {
            val e = m * 0.30f
            val c = Offset(size.width - e * 0.55f, size.height - e * 0.7f)
            drawOval(Color(0xFFF8C8DC), c - Offset(e * 0.4f, e * 0.55f), Size(e * 0.8f, e * 1.1f))
            drawLine(Color(0xFF7CC4FF), Offset(c.x - e * 0.36f, c.y), Offset(c.x + e * 0.36f, c.y), 1.6f * d)
            drawOval(Color.White.copy(alpha = 0.8f), c - Offset(e * 0.4f, e * 0.55f), Size(e * 0.8f, e * 1.1f), style = Stroke(0.8f * d))
        }
        Decor.LEAF -> {
            val e = m * 0.28f
            val c = Offset(size.width - e * 0.6f, e * 0.6f)
            rotate(-35f, c) {
                drawOval(Color(0xFFE67E22), c - Offset(e * 0.5f, e * 0.28f), Size(e, e * 0.56f))
                drawLine(Color(0xFF8E3B0A), Offset(c.x - e * 0.5f, c.y), Offset(c.x + e * 0.5f, c.y), 1f * d)
            }
        }
        Decor.FLOWER -> {
            val e = m * 0.28f
            val c = Offset(size.width - e * 0.6f, e * 0.6f)
            for (i in 0 until 5) {
                val a = i * 72.0 * PI / 180.0
                drawCircle(Color(0xFFFF9EC4), e * 0.2f, c + Offset((cos(a) * e * 0.28f).toFloat(), (sin(a) * e * 0.28f).toFloat()))
            }
            drawCircle(Color(0xFFFFD166), e * 0.13f, c)
        }
        Decor.HAT -> {
            val e = m * 0.34f
            val cx = size.width * 0.7f
            val by = e * 0.25f
            val hw = e * 0.5f
            val path = Path().apply {
                moveTo(cx - hw, by)
                lineTo(cx + hw, by)
                lineTo(cx + hw * 0.2f, by - e)
                close()
            }
            rotate(12f, Offset(cx, by)) {
                drawPath(path, Color(0xFFFF5D8F))
                drawLine(Color.White.copy(alpha = 0.85f), Offset(cx - hw * 0.62f, by - e * 0.28f), Offset(cx + hw * 0.7f, by - e * 0.28f), 1.4f * d)
                drawLine(Color.White.copy(alpha = 0.85f), Offset(cx - hw * 0.3f, by - e * 0.62f), Offset(cx + hw * 0.45f, by - e * 0.62f), 1.4f * d)
                drawCircle(Color.White, e * 0.1f, Offset(cx + hw * 0.2f, by - e))
            }
        }
        Decor.HEART -> {
            val e = m * 0.28f
            val c = Offset(size.width - e * 0.6f, e * 0.6f)
            drawPath(heartPath(c.x, c.y, e * 0.3f), Color(0xFFFF4D6D))
        }
    }
}
