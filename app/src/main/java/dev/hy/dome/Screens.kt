package dev.hy.dome

import android.appwidget.AppWidgetProviderInfo
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Полноэкранная панель с заголовком и кнопкой «назад». */
@Composable
fun Panel(title: String, accent: Color, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0xF20B1220)).noRipple {}) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(Ic.Back, accent, onClick = onBack)
                Txt(title, 20, bold = true, modifier = Modifier.weight(1f), maxLines = 1)
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) { content() }
        }
    }
}

// ---------------------------------------------------------------- поиск

@Composable
fun SearchScreen(vm: LauncherVM, accent: Color, close: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val fr = remember { FocusRequester() }
    val hits = vm.search(q)
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    Box(Modifier.fillMaxSize().background(Color(0xF20B1220)).noRipple {}) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(Ic.Back, accent, onClick = close)
                Field(q, { q = it }, "Название приложения или папки", accent, Modifier.weight(1f).focusRequester(fr))
            }
            if (q.isBlank()) {
                Column(Modifier.padding(24.dp)) {
                    Txt("Начни вводить название", 16, bold = true)
                    Spacer(Modifier.height(6.dp))
                    Txt(
                        "Закрытые PIN-кодом папки и защищённые приложения здесь не ищутся и не показываются. Это сделано специально.",
                        13, Ui.sub,
                    )
                }
            } else if (hits.isEmpty()) {
                Txt("Ничего не найдено", 15, Ui.sub, modifier = Modifier.padding(24.dp))
            } else {
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                    items(hits) { h ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                                close()
                                if (h.pkg != null && h.cls != null) vm.launch(h.pkg, h.cls)
                                else if (h.container != null) vm.open(h.container)
                            }.padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                                if (h.pkg != null && h.cls != null) AppIcon(h.pkg, h.cls, 44.dp)
                                else Ico(if (vm.st.byId(h.container ?: -1L)?.kind == Kind.DESK) Ic.Desk else Ic.Folder, size = 30.dp, color = accent)
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Txt(h.label, 16, maxLines = 1)
                                Txt(h.path, 12, Ui.sub, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- все приложения / выбор приложений

@Composable
fun DrawerScreen(vm: LauncherVM, parent: Long?, accent: Color, set: (Overlay) -> Unit) {
    val list = vm.visibleApps()
    val title = if (parent == null) "Все приложения" else "Добавить в «${if (parent == 0L) "Главный экран" else vm.st.byId(parent)?.name ?: ""}»"
    Box(Modifier.fillMaxSize().background(Color(0xF20B1220)).noRipple {}) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(Ic.Back, accent) { set(Overlay.None) }
                Txt(title, 20, bold = true, modifier = Modifier.weight(1f), maxLines = 1)
                if (parent != null) Pill("Готово", accent) { set(Overlay.None) }
            }
            if (parent != null) Txt("Нажимай на приложения, чтобы добавлять их. Окно останется открытым.", 12, Ui.sub, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                contentPadding = PaddingValues(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(list, key = { it.pkg + "/" + it.cls }) { a ->
                    val placed = parent != null && vm.st.children(parent).any { it.kind == Kind.APP && it.pkg == a.pkg }
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(14.dp))
                            .pointerInput(a.pkg, parent) {
                                detectTapGestures(
                                    onTap = {
                                        if (parent == null) { set(Overlay.None); vm.launch(a.pkg, a.cls) }
                                        else if (placed) vm.toast = "«${a.label}» уже здесь"
                                        else { vm.addApp(a, parent); vm.toast = "Добавлено: ${a.label}" }
                                    },
                                    onLongPress = { if (parent == null) set(Overlay.AppMenu(a.pkg, a.cls, a.label)) },
                                )
                            }.padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.size(56.dp)) {
                            AppIcon(a.pkg, a.cls, 56.dp)
                            if (placed) {
                                Box(
                                    Modifier.align(Alignment.BottomEnd).size(22.dp).clip(RoundedCornerShape(50)).background(accent),
                                    contentAlignment = Alignment.Center,
                                ) { Ico(Ic.Check, size = 14.dp, color = Color(0xFF0B1220)) }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Txt(a.label, 11, Color.White, maxLines = 1, center = true)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- виджеты

@Composable
fun WidgetPicker(vm: LauncherVM, parent: Long, accent: Color, close: () -> Unit) {
    val ctx = LocalContext.current
    val pm = ctx.packageManager
    val hidden = vm.st.protectedPkgs()
    val groups = remember(hidden) {
        vm.awm.installedProviders
            .filter { it.provider.packageName !in hidden && it.provider.packageName != ctx.packageName }
            .groupBy { it.provider.packageName }
            .map { (pkg, list) ->
                val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
                Triple(pkg, label, list)
            }
            .sortedBy { it.second.lowercase() }
    }
    Panel("Виджеты", accent, close) {
        Txt(
            "Показаны виджеты всех установленных приложений. Нажми на нужный — он встанет на свободное место. Потом его можно перетащить и изменить размер.",
            13, Ui.sub,
        )
        Spacer(Modifier.height(10.dp))
        if (groups.isEmpty()) Txt("Подходящих виджетов не нашлось", 15, Ui.sub)
        for ((pkg, label, list) in groups) {
            Row(Modifier.padding(top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                val a = vm.apps.firstOrNull { it.pkg == pkg }
                if (a != null) { AppIcon(a.pkg, a.cls, 28.dp); Spacer(Modifier.width(10.dp)) }
                Txt(label, 16, bold = true)
            }
            for (info in list) WidgetRow(vm, info, accent) {
                close()
                (ctx as? MainActivity)?.addWidget(info, parent)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun WidgetRow(vm: LauncherVM, info: AppWidgetProviderInfo, accent: Color, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val pm = ctx.packageManager
    val preview by produceState<ImageBitmap?>(null, info) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                val d = info.loadPreviewImage(ctx, 0) ?: info.loadIcon(ctx, 0)
                d?.toBitmap(360, 240)?.asImageBitmap()
            }.getOrNull()
        }
    }
    val (w, h) = vm.spanFor(info)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(Ui.panel2)
            .clickable(onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(width = 120.dp, height = 80.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x22FFFFFF)),
            contentAlignment = Alignment.Center,
        ) {
            val b = preview
            if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            else Ico(Ic.Widgets, size = 28.dp, color = Ui.sub)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Txt(runCatching { info.loadLabel(pm) }.getOrDefault("Виджет"), 15, maxLines = 2)
            Txt("$w × $h клетки", 12, Ui.sub)
        }
        Ico(Ic.Plus, size = 22.dp, color = accent)
    }
}
