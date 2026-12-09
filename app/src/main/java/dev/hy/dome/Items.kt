package dev.hy.dome

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import java.io.File
import kotlin.math.hypot

/** Состояние текущего перетаскивания. Координаты — в системе корня Compose. */
class DragState {
    var node by mutableStateOf<Node?>(null)
    var pos by mutableStateOf(Offset.Zero)
    var moved by mutableStateOf(false)
    var hover by mutableStateOf<Long?>(null)
    var zone by mutableStateOf(0) // 1 — «Вынести выше», 2 — «Удалить»
    val bounds = HashMap<Long, Rect>()
    var zoneUp: Rect = Rect.Zero
    var zoneDel: Rect = Rect.Zero
    var canUp = false
    private var start = Offset.Zero

    val active get() = node != null

    fun begin(n: Node, p: Offset) {
        node = n; pos = p; start = p; moved = false; hover = null; zone = 0
    }

    fun moveBy(d: Offset) {
        pos += d
        if (!moved && (pos - start).getDistance() > 28f) moved = true
        zone = when {
            zoneDel.contains(pos) -> 2
            canUp && zoneUp.contains(pos) -> 1
            else -> 0
        }
    }

    fun clear() { node = null; hover = null; zone = 0; moved = false }
}

/** Ставится на любой элемент: короткий тап, долгое нажатие с перетаскиванием. */
@Composable
fun Modifier.dragSource(node: Node, drag: DragState, onTap: () -> Unit, onEnd: (Boolean) -> Unit): Modifier {
    val haptic = LocalHapticFeedback.current
    val tap by rememberUpdatedState(onTap)
    val end by rememberUpdatedState(onEnd)
    return this
        .onGloballyPositioned { c ->
            val p = c.positionInRoot()
            drag.bounds[node.id] = Rect(p, androidx.compose.ui.geometry.Size(c.size.width.toFloat(), c.size.height.toFloat()))
        }
        .pointerInput(node.id) { detectTapGestures(onTap = { tap() }) }
        .pointerInput(node.id) {
            detectDragGesturesAfterLongPress(
                onDragStart = { off ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    val origin = drag.bounds[node.id]?.topLeft ?: Offset.Zero
                    drag.begin(node, origin + off)
                },
                onDrag = { change, amount -> change.consume(); drag.moveBy(amount) },
                onDragEnd = { val m = drag.moved; end(m); drag.clear() },
                onDragCancel = { drag.clear() },
            )
        }
}

/**
 * Контейнер для виджета: определяет долгое нажатие сам (иначе чужой виджет «съест» касания)
 * и передаёт перетаскивание наружу в экранных координатах.
 */
class WidgetFrame(ctx: Context) : FrameLayout(ctx) {
    var onLong: ((Float, Float) -> Unit)? = null
    var onMove: ((Float, Float) -> Unit)? = null
    var onUp: (() -> Unit)? = null
    private var downX = 0f
    private var downY = 0f
    private var longFired = false
    private val handler = Handler(Looper.getMainLooper())
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    private val trigger = Runnable {
        longFired = true
        parent?.requestDisallowInterceptTouchEvent(true)
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        onLong?.invoke(downX, downY)
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX; downY = e.rawY; longFired = false
                handler.postDelayed(trigger, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> {
                if (!longFired && hypot(e.rawX - downX, e.rawY - downY) > slop) handler.removeCallbacks(trigger)
                if (longFired) onMove?.invoke(e.rawX, e.rawY)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(trigger)
                if (longFired) {
                    onUp?.invoke()
                    longFired = false
                    return true
                }
            }
        }
        return longFired
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!longFired) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> onMove?.invoke(e.rawX, e.rawY)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                onUp?.invoke()
                longFired = false
            }
        }
        return true
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(trigger)
        super.onDetachedFromWindow()
    }
}

// ---------------------------------------------------------------- иконка контейнера

@Composable
fun ContainerIcon(
    node: Node,
    kids: List<Node>,
    unlocked: Boolean,
    size: Dp,
    accent: Color,
    decors: List<Decor>,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val shape = shapeOf(node.shape)
    val custom = Pics.exists(ctx, node.iconPath)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Box(Modifier.size(size).themeDecor(decors)) {
            Box(
                Modifier.size(size).clip(shape).background(Color(0x33FFFFFF)).border(1.dp, Color(0x33FFFFFF), shape),
                contentAlignment = Alignment.Center,
            ) {
                if (custom) {
                    AsyncImage(
                        model = File(ctx.filesDir, node.iconPath!!), contentDescription = null,
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                    )
                } else if (node.locked && !unlocked) {
                    Ico(if (node.kind == Kind.DESK) Ic.Desk else Ic.Folder, size = size * 0.5f, color = accent)
                } else {
                    MiniGrid(kids, size)
                }
            }
        }
        if (node.locked) {
            Box(
                Modifier.align(Alignment.BottomEnd).size(size * 0.38f).clip(CircleShape).background(Color(0xE60B1220)),
                contentAlignment = Alignment.Center,
            ) { Ico(if (unlocked) Ic.Unlock else Ic.Lock, size = size * 0.24f, color = accent) }
        }
    }
}

@Composable
private fun MiniGrid(kids: List<Node>, size: Dp) {
    val shown = kids.filter { it.kind != Kind.WIDGET }.sortedWith(compareBy({ it.order }, { it.page }, { it.y }, { it.x })).take(4)
    if (shown.isEmpty()) {
        Ico(Ic.Plus, size = size * 0.3f, color = Color(0x55FFFFFF))
        return
    }
    val cellSize = size * 0.34f
    Column(verticalArrangement = Arrangement.spacedBy(size * 0.05f), horizontalAlignment = Alignment.CenterHorizontally) {
        for (row in shown.chunked(2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(size * 0.05f)) {
                for (k in row) {
                    Box(Modifier.size(cellSize), contentAlignment = Alignment.Center) {
                        if (k.kind == Kind.APP) AppIcon(k.pkg, k.cls, cellSize)
                        else Ico(if (k.kind == Kind.DESK) Ic.Desk else Ic.Folder, size = cellSize * 0.8f, color = Color(0xCCFFFFFF))
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- ячейка на экране

@Composable
fun NodeCell(
    node: Node,
    vm: LauncherVM,
    drag: DragState,
    decors: List<Decor>,
    accent: Color,
    iconSize: Dp,
    onTap: () -> Unit,
    onEnd: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
) {
    val ghost = drag.node?.id == node.id
    val hovered = drag.hover == node.id
    val kids = if (node.isContainer) vm.st.children(node.id) else emptyList()
    val open = node.isContainer && LockSession.isOpen(node.id, vm.st.s.autoLockMin)
    Column(
        modifier
            .alpha(if (ghost) 0.25f else 1f)
            .clip(RoundedCornerShape(16.dp))
            .background(if (hovered) Color(0x33FFFFFF) else Color.Transparent)
            .dragSource(node, drag, onTap, onEnd)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (node.kind == Kind.APP) {
            Box(Modifier.size(iconSize)) {
                Box(Modifier.size(iconSize).themeDecor(decors)) { AppIcon(node.pkg, node.cls, iconSize) }
                if (node.pkg in vm.st.s.lockedPkgs) {
                    Box(
                        Modifier.align(Alignment.BottomEnd).size(iconSize * 0.36f).clip(CircleShape).background(Color(0xE60B1220)),
                        contentAlignment = Alignment.Center,
                    ) { Ico(Ic.Lock, size = iconSize * 0.22f, color = accent) }
                }
            }
        } else {
            ContainerIcon(node, kids, open, iconSize, accent, decors)
        }
        if (showLabel) {
            Box(Modifier.padding(top = 4.dp)) {
                Txt(node.name, 11, Color.White, maxLines = 1, center = true)
            }
        }
    }
}

// ---------------------------------------------------------------- виджет

@Composable
fun WidgetCell(
    node: Node,
    vm: LauncherVM,
    drag: DragState,
    decors: List<Decor>,
    cellDp: Pair<Float, Float>,
    onEnd: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val rootView = LocalView.current
    val info = remember(node.widgetId) { vm.awm.getAppWidgetInfo(node.widgetId) }
    val hostView = remember(node.widgetId) { info?.let { vm.host.createView(ctx, node.widgetId, it) } }
    val ghost = drag.node?.id == node.id
    val endCb by rememberUpdatedState(onEnd)
    Box(
        modifier.alpha(if (ghost) 0.25f else 1f)
            .onGloballyPositioned { c ->
                val p = c.positionInRoot()
                drag.bounds[node.id] = Rect(p, androidx.compose.ui.geometry.Size(c.size.width.toFloat(), c.size.height.toFloat()))
            }
            .padding(3.dp).themeDecor(decors),
    ) {
        if (hostView == null) {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(Color(0x33FFFFFF)), contentAlignment = Alignment.Center) {
                Txt("Виджет недоступен", 12, Ui.sub)
            }
        } else {
            val wDp = (cellDp.first * node.w).toInt()
            val hDp = (cellDp.second * node.h).toInt()
            AndroidView(
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)),
                factory = { c ->
                    WidgetFrame(c).apply {
                        (hostView.parent as? android.view.ViewGroup)?.removeView(hostView)
                        addView(hostView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                    }
                },
                update = { frame ->
                    val loc = IntArray(2)
                    frame.onLong = { x, y ->
                        rootView.getLocationOnScreen(loc)
                        drag.begin(node, Offset(x - loc[0], y - loc[1]))
                    }
                    frame.onMove = { x, y ->
                        rootView.getLocationOnScreen(loc)
                        val np = Offset(x - loc[0], y - loc[1])
                        drag.moveBy(np - drag.pos)
                    }
                    frame.onUp = { val m = drag.moved; endCb(m); drag.clear() }
                    hostView.updateAppWidgetSize(null, wDp, hDp, wDp, hDp)
                },
            )
        }
    }
}
