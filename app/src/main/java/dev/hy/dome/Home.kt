package dev.hy.dome

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.roundToInt

private fun LayoutCoordinates.toRect() =
    Rect(positionInRoot(), Size(size.width.toFloat(), size.height.toFloat()))

@Composable
fun DomeApp(vm: LauncherVM) {
    val ctx = LocalContext.current
    var overlay by remember { mutableStateOf<Overlay>(if (vm.st.s.onboarded) Overlay.None else Overlay.Onboarding) }
    val drag = remember { DragState() }
    val themes = activeThemes(vm.st.s)
    val accent = accentOf(themes)
    val decors = themes.mapNotNull { it.decor }.distinct()
    val particles = if (reduceMotion(ctx, vm.st.s)) emptyList() else themes.flatMap { it.particles }.distinct()
    val top = vm.stack.lastOrNull() ?: 0L
    drag.canUp = top != 0L

    BackHandler {
        when {
            overlay is Overlay.Onboarding -> {}
            vm.auth != null -> vm.auth = null
            vm.pinSetup != null -> vm.pinSetup = null
            overlay != Overlay.None -> overlay = Overlay.None
            else -> vm.back()
        }
    }
    LaunchedEffect(vm.homeTick) {
        if (vm.homeTick > 0 && overlay !is Overlay.Onboarding) {
            overlay = Overlay.None
            vm.goTo(0)
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(5000)
            vm.enforceAutoLock()
        }
    }

    Box(Modifier.fillMaxSize()) {
        BackgroundLayer(vm, top, themes)
        ParticleLayer(particles, vm.st.s.intensity)
        AnimatedContent(
            targetState = top,
            transitionSpec = {
                (fadeIn(tween(220)) + scaleIn(initialScale = 0.92f, animationSpec = tween(220))) togetherWith fadeOut(tween(140))
            },
            label = "screen",
        ) { id ->
            Screen(id, vm, drag, decors, accent) { overlay = it }
        }
        DragLayer(vm, drag, accent)
        OverlayHost(vm, overlay, { overlay = it }, accent)

        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 76.dp, start = 16.dp, end = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (overlay == Overlay.None && vm.st.s.onboarded && !vm.seen("tip_home") && !drag.active) {
                Row(
                    Modifier.clip(RoundedCornerShape(20.dp)).background(Ui.panel).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Txt(
                        "Долгое нажатие на пустом месте открывает меню. На иконке — действия, а если потянуть, её можно перенести. Брось иконку на папку, чтобы положить внутрь.",
                        13, modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Pill("Понятно", accent) { vm.markSeen("tip_home") }
                }
            }
            val u = vm.undo
            if (u != null) {
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(Ui.panel).padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Txt(u.label, 14, maxLines = 1)
                    Spacer(Modifier.width(12.dp))
                    Pill("Отменить", accent) { vm.undoNow() }
                }
            }
            val t = vm.toast
            if (t != null) {
                LaunchedEffect(t) { delay(2600); if (vm.toast == t) vm.toast = null }
                Box(Modifier.clip(RoundedCornerShape(50)).background(Ui.panel).padding(horizontal = 18.dp, vertical = 10.dp)) {
                    Txt(t, 14, center = true)
                }
            }
        }
    }
}

@Composable
private fun BackgroundLayer(vm: LauncherVM, top: Long, themes: List<Theme>) {
    val ctx = LocalContext.current
    val node = vm.st.byId(top)
    val rel = if (top == 0L) vm.st.s.rootBg else node?.bgPath
    if (top != 0L) Box(Modifier.fillMaxSize().background(Color(0xFF0B1220)))
    if (Pics.exists(ctx, rel)) {
        AsyncImage(
            model = File(ctx.filesDir, rel!!), contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
        )
    }
    if (top != 0L) Box(Modifier.fillMaxSize().background(Color(if (rel != null) 0x66000000 else 0x00000000)))
    themes.firstOrNull()?.let { Box(Modifier.fillMaxSize().background(Color(it.wash))) }
}

@Composable
private fun Screen(id: Long, vm: LauncherVM, drag: DragState, decors: List<Decor>, accent: Color, setOverlay: (Overlay) -> Unit) {
    val node = vm.st.byId(id)
    if (id != 0L && node == null) return
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        if (node != null) Header(vm, node, accent, setOverlay)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (id == 0L || node?.kind == Kind.DESK) DeskGrid(id, vm, drag, decors, accent, setOverlay)
            else FolderGrid(id, vm, drag, decors, accent, setOverlay)
        }
        if (id == 0L) BottomBar(accent, setOverlay)
    }
}

@Composable
private fun Header(vm: LauncherVM, node: Node, accent: Color, setOverlay: (Overlay) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(Ic.Back, accent) { vm.back() }
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            Txt("Главный", 14, Ui.sub, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { vm.goTo(0) }.padding(6.dp))
            val last = vm.stack.lastIndex
            vm.stack.forEachIndexed { i, cid ->
                Ico(Ic.Chevron, size = 14.dp, color = Ui.sub)
                Txt(
                    vm.st.byId(cid)?.name ?: "", 14, if (i == last) Ui.text else Ui.sub, bold = i == last,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { vm.goTo(i + 1) }.padding(6.dp),
                    maxLines = 1,
                )
            }
        }
        IconBtn(Ic.Plus, accent) { setOverlay(Overlay.AddMenu(node.id)) }
    }
}

@Composable
private fun RoundBtn(icon: Ic, accent: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(Color(0x99111827)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Ico(icon, size = 24.dp, color = accent) }
}

@Composable
private fun BottomBar(accent: Color, setOverlay: (Overlay) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(50)).background(Color(0x99111827))
                .clickable { setOverlay(Overlay.Search) }.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Ico(Ic.Search, size = 20.dp, color = Ui.sub)
            Spacer(Modifier.width(10.dp))
            Txt("Поиск приложений и папок", 14, Ui.sub, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        RoundBtn(Ic.Grid, accent) { setOverlay(Overlay.Drawer(null)) }
        Spacer(Modifier.width(8.dp))
        RoundBtn(Ic.Settings, accent) { setOverlay(Overlay.Settings) }
    }
}

private fun tapNode(vm: LauncherVM, n: Node) {
    if (n.kind == Kind.APP) vm.launch(n.pkg, n.cls) else if (n.isContainer) vm.open(n.id)
}

// ---------------------------------------------------------------- рабочий стол (страницы, свободные ячейки)

@Composable
private fun DeskGrid(id: Long, vm: LauncherVM, drag: DragState, decors: List<Decor>, accent: Color, setOverlay: (Overlay) -> Unit) {
    val s = vm.st.s
    val pages = vm.st.pagesOf(id)
    val pager = rememberPagerState(pageCount = { pages })
    val density = LocalDensity.current
    var grid by remember { mutableStateOf(Rect.Zero) }
    val dragging = drag.active

    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { grid = it.toRect() }) {
        val dotsH = 20.dp
        val gridH = maxHeight - dotsH
        val cw = maxWidth / s.cols
        val ch = gridH / s.rows
        LaunchedEffect(cw, ch) {
            vm.cell = IntSize(with(density) { cw.roundToPx() }, with(density) { ch.roundToPx() })
        }
        LaunchedEffect(id) {
            snapshotFlow { drag.pos to drag.node }.collect { (p, dn) ->
                drag.hover = if (dn == null || drag.zone != 0) null else
                    vm.st.children(id).firstOrNull {
                        it.id != dn.id && it.page == pager.currentPage && it.kind != Kind.WIDGET && drag.bounds[it.id]?.contains(p) == true
                    }?.id
            }
        }
        LaunchedEffect(dragging) {
            if (!dragging) return@LaunchedEffect
            var left = 0
            var right = 0
            val edge = with(density) { 44.dp.toPx() }
            while (true) {
                delay(60)
                val x = drag.pos.x
                if (x < grid.left + edge) { left++; right = 0 }
                else if (x > grid.right - edge) { right++; left = 0 }
                else { left = 0; right = 0 }
                if (left >= 8 && pager.currentPage > 0) {
                    pager.animateScrollToPage(pager.currentPage - 1); left = 0
                }
                if (right >= 8 && pager.currentPage < vm.st.pagesOf(id) - 1) {
                    pager.animateScrollToPage(pager.currentPage + 1); right = 0
                }
                if (right >= 16 && pager.currentPage == vm.st.pagesOf(id) - 1) {
                    vm.addPage(id); right = 0
                }
            }
        }

        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxWidth().height(gridH),
            userScrollEnabled = !dragging,
        ) { page ->
            Box(
                Modifier.fillMaxSize().pointerInput(id) {
                    detectTapGestures(onLongPress = { setOverlay(Overlay.AddMenu(id)) })
                }
            ) {
                for (n in vm.st.children(id)) if (n.page == page) key(n.id) {
                    val onEnd: (Boolean) -> Unit = { moved ->
                        if (!moved) setOverlay(Overlay.NodeMenu(n.id))
                        else dropOnDesk(id, n, vm, drag, grid, with(density) { cw.toPx() }, with(density) { ch.toPx() }, pager.currentPage)
                    }
                    Box(Modifier.offset(cw * n.x, ch * n.y).size(cw * n.w, ch * n.h)) {
                        if (n.kind == Kind.WIDGET) {
                            WidgetCell(n, vm, drag, decors, cw.value to ch.value, onEnd, Modifier.fillMaxSize())
                        } else {
                            NodeCell(
                                n, vm, drag, decors, accent, minOf(cw * 0.66f, 58.dp),
                                onTap = { tapNode(vm, n) }, onEnd = onEnd, modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
        if (pages > 1) {
            Row(
                Modifier.align(Alignment.BottomCenter).height(dotsH).padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                for (i in 0 until pages) {
                    Box(
                        Modifier.size(if (i == pager.currentPage) 8.dp else 6.dp).clip(CircleShape)
                            .background(if (i == pager.currentPage) accent else Color(0x66FFFFFF)),
                    )
                }
            }
        }
    }
}

private fun dropOnDesk(
    id: Long, n: Node, vm: LauncherVM, drag: DragState, grid: Rect, cwPx: Float, chPx: Float, page: Int,
) {
    if (drag.zone == 2) { vm.removeWithUndo(n.id); return }
    if (drag.zone == 1) { vm.dropUp(n.id); return }
    val p = drag.pos
    val target = vm.st.children(id).firstOrNull {
        it.id != n.id && it.page == page && drag.bounds[it.id]?.contains(p) == true
    }
    if (target != null) {
        when {
            target.isContainer -> vm.dropInto(n.id, target.id)
            target.kind == Kind.APP && n.kind == Kind.APP -> vm.dropMakeFolder(n.id, target.id)
            else -> vm.toast = "Здесь занято"
        }
        return
    }
    if (!grid.contains(p)) return
    val cols = vm.st.s.cols
    val rows = vm.st.s.rows
    val x = (((p.x - grid.left) / cwPx) - n.w / 2f).roundToInt().coerceIn(0, (cols - n.w).coerceAtLeast(0))
    val y = (((p.y - grid.top) / chPx) - n.h / 2f).roundToInt().coerceIn(0, (rows - n.h).coerceAtLeast(0))
    vm.dropToCell(n.id, page, x, y)
}

// ---------------------------------------------------------------- папка (автораскладка)

@Composable
private fun FolderGrid(id: Long, vm: LauncherVM, drag: DragState, decors: List<Decor>, accent: Color, setOverlay: (Overlay) -> Unit) {
    val kids = vm.st.children(id).filter { it.kind != Kind.WIDGET }.sortedBy { it.order }
    var area by remember { mutableStateOf(Rect.Zero) }

    LaunchedEffect(id) {
        snapshotFlow { drag.pos to drag.node }.collect { (p, dn) ->
            drag.hover = if (dn == null || drag.zone != 0) null else
                vm.st.children(id).firstOrNull { it.id != dn.id && drag.bounds[it.id]?.contains(p) == true }?.id
        }
    }

    Box(
        Modifier.fillMaxSize().onGloballyPositioned { area = it.toRect() }
            .pointerInput(id) { detectTapGestures(onLongPress = { setOverlay(Overlay.AddMenu(id)) }) },
    ) {
        if (kids.isEmpty()) {
            Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Ico(Ic.Folder, size = 56.dp, color = Ui.sub)
                Spacer(Modifier.height(12.dp))
                Txt("Здесь пока пусто", 17, bold = true)
                Spacer(Modifier.height(4.dp))
                Txt("Нажми «плюс» сверху, чтобы добавить приложения или папку, либо перенеси иконку сюда.", 13, Ui.sub, center = true)
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(vm.st.s.cols),
            contentPadding = PaddingValues(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(kids, key = { it.id }) { n ->
                NodeCell(
                    n, vm, drag, decors, accent, 56.dp,
                    onTap = { tapNode(vm, n) },
                    onEnd = { moved ->
                        if (!moved) setOverlay(Overlay.NodeMenu(n.id))
                        else dropInFolder(id, n, kids, vm, drag, area)
                    },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                )
            }
        }
    }
}

private fun dropInFolder(id: Long, n: Node, kids: List<Node>, vm: LauncherVM, drag: DragState, area: Rect) {
    if (drag.zone == 2) { vm.removeWithUndo(n.id); return }
    if (drag.zone == 1) { vm.dropUp(n.id); return }
    val p = drag.pos
    val target = kids.firstOrNull { it.id != n.id && drag.bounds[it.id]?.contains(p) == true }
    when {
        target != null && target.isContainer -> vm.dropInto(n.id, target.id)
        target != null -> vm.dropReorder(n.id, target.id)
        area.contains(p) -> vm.dropReorder(n.id, null)
    }
}

// ---------------------------------------------------------------- слой перетаскивания

@Composable
private fun DragLayer(vm: LauncherVM, drag: DragState, accent: Color) {
    val n = drag.node ?: return
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (drag.canUp) {
            Zone(
                Modifier.weight(1f).onGloballyPositioned { drag.zoneUp = it.toRect() },
                Ic.Up, "Вынести выше", drag.zone == 1, accent,
            )
        } else drag.zoneUp = Rect.Zero
        Zone(
            Modifier.weight(1f).onGloballyPositioned { drag.zoneDel = it.toRect() },
            Ic.Trash, "Удалить", drag.zone == 2, Ui.danger,
        )
    }
    Box(
        Modifier
            .offset {
                IntOffset((drag.pos.x - 34.dp.toPx()).roundToInt(), (drag.pos.y - 34.dp.toPx() - 28.dp.toPx()).roundToInt())
            }
            .size(68.dp)
            .graphicsLayer { scaleX = 1.12f; scaleY = 1.12f; alpha = 0.95f },
        contentAlignment = Alignment.Center,
    ) {
        when {
            n.kind == Kind.APP -> AppIcon(n.pkg, n.cls, 58.dp)
            n.kind == Kind.WIDGET -> Box(
                Modifier.size(58.dp).clip(RoundedCornerShape(16.dp)).background(Ui.panel2),
                contentAlignment = Alignment.Center,
            ) { Ico(Ic.Widgets, size = 30.dp, color = accent) }
            else -> ContainerIcon(n, vm.st.children(n.id), false, 58.dp, accent, emptyList())
        }
    }
}

@Composable
private fun Zone(modifier: Modifier, icon: Ic, label: String, active: Boolean, color: Color) {
    Row(
        modifier.height(64.dp).clip(RoundedCornerShape(20.dp))
            .background(if (active) color.copy(alpha = 0.35f) else Color(0xCC111827)),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Ico(icon, size = 24.dp, color = color)
        Spacer(Modifier.width(8.dp))
        Txt(label, 14, color, bold = true)
    }
}
