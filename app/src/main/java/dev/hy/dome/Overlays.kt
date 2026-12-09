package dev.hy.dome

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.File

sealed interface Overlay {
    object None : Overlay
    object Onboarding : Overlay
    data class NodeMenu(val id: Long) : Overlay
    data class AddMenu(val parent: Long) : Overlay
    object Search : Overlay
    /** [parent] == null — обычный список приложений; иначе режим «добавить в контейнер». */
    data class Drawer(val parent: Long?) : Overlay
    data class AppMenu(val pkg: String, val cls: String, val label: String) : Overlay
    object Settings : Overlay
    object Themes : Overlay
    object Backups : Overlay
    data class Widgets(val parent: Long) : Overlay
    data class Rename(val id: Long) : Overlay
    data class NewContainer(val kind: Kind, val parent: Long) : Overlay
    data class Resize(val id: Long) : Overlay
    data class ShapePick(val id: Long) : Overlay
    data class Crop(val id: Long, val uri: Uri) : Overlay
}

typealias PickImage = (id: Long, forBackground: Boolean) -> Unit

@Composable
fun OverlayHost(vm: LauncherVM, o: Overlay, set: (Overlay) -> Unit, accent: Color) {
    val close = { set(Overlay.None) }

    var pickFor by remember { mutableStateOf<Long?>(null) }
    var pickBg by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val id = pickFor
        if (uri != null && id != null) {
            if (pickBg) vm.setBackground(id, uri) else set(Overlay.Crop(id, uri))
        }
        pickFor = null
    }
    val pick: PickImage = { id, bg ->
        pickFor = id
        pickBg = bg
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    when (o) {
        Overlay.None -> {}
        Overlay.Onboarding -> OnboardingScreen(vm, accent, close)
        is Overlay.NodeMenu -> NodeMenu(vm, o.id, accent, set, pick)
        is Overlay.AddMenu -> AddMenu(vm, o.parent, accent, set, pick)
        Overlay.Search -> SearchScreen(vm, accent, close)
        is Overlay.Drawer -> DrawerScreen(vm, o.parent, accent, set)
        is Overlay.AppMenu -> AppMenu(vm, o, accent, close)
        Overlay.Settings -> SettingsScreen(vm, accent, set, pick)
        Overlay.Themes -> ThemesScreen(vm, accent) { set(Overlay.Settings) }
        Overlay.Backups -> BackupsScreen(vm, accent) { set(Overlay.Settings) }
        is Overlay.Widgets -> WidgetPicker(vm, o.parent, accent, close)
        is Overlay.Rename -> RenameSheet(vm, o.id, accent, close)
        is Overlay.NewContainer -> NewContainerSheet(vm, o, accent, close)
        is Overlay.Resize -> ResizeSheet(vm, o.id, accent, close)
        is Overlay.ShapePick -> ShapeSheet(vm, o.id, accent, close)
        is Overlay.Crop -> CropScreen(vm, o, accent, close)
    }
    vm.auth?.let { PinDialog(vm, it, accent) }
    vm.pinSetup?.let { PinSetupDialog(vm, it, accent) }
}

// ---------------------------------------------------------------- меню элемента

@Composable
private fun NodeMenu(vm: LauncherVM, id: Long, accent: Color, set: (Overlay) -> Unit, pick: PickImage) {
    val ctx = LocalContext.current
    val n = vm.st.byId(id)
    val close = { set(Overlay.None) }
    if (n == null) { close(); return }
    Sheet(close) {
        Txt(n.name.ifEmpty { "Элемент" }, 19, bold = true, maxLines = 1)
        Txt(
            when (n.kind) { Kind.APP -> "Приложение"; Kind.WIDGET -> "Виджет"; Kind.FOLDER -> "Папка"; Kind.DESK -> "Рабочий стол" },
            12, Ui.sub,
        )
        Spacer(Modifier.height(8.dp))
        val scroll = rememberScrollState()
        Column(Modifier.verticalScroll(scroll)) {
            when (n.kind) {
                Kind.APP -> {
                    val locked = n.pkg in vm.st.s.lockedPkgs
                    MenuRow(Ic.Info, "О приложении", accent) { Apps.appSettings(ctx, n.pkg); close() }
                    MenuRow(
                        if (locked) Ic.Unlock else Ic.Lock, if (locked) "Снять PIN с приложения" else "Закрыть приложение PIN-кодом", accent,
                        hint = "Открыть его можно будет только по PIN, из любого места лаунчера",
                    ) { vm.toggleAppLock(n.pkg); close() }
                    val hidden = n.pkg in vm.st.s.hiddenPkgs
                    MenuRow(
                        Ic.EyeOff, if (hidden) "Показывать в поиске" else "Скрыть из поиска", accent,
                        hint = "Приложение пропадёт из поиска и общего списка",
                    ) { vm.toggleHidden(n.pkg); close() }
                    MenuRow(Ic.Trash, "Убрать с экрана", accent, danger = true) { vm.removeWithUndo(n.id); close() }
                    MenuRow(Ic.Trash, "Удалить приложение с телефона", accent, danger = true) { Apps.uninstall(ctx, n.pkg); close() }
                }
                Kind.WIDGET -> {
                    MenuRow(Ic.Resize, "Изменить размер", accent) { set(Overlay.Resize(n.id)) }
                    MenuRow(Ic.Trash, "Убрать виджет", accent, danger = true) { vm.removeWithUndo(n.id); close() }
                }
                else -> {
                    MenuRow(Ic.Edit, "Переименовать", accent) { set(Overlay.Rename(n.id)) }
                    MenuRow(Ic.Image, "Своя картинка вместо значка", accent, hint = "Выбери из галереи и подрежь") { pick(n.id, false) }
                    if (n.iconPath != null) MenuRow(Ic.Undo, "Вернуть обычный значок", accent) { vm.resetIcon(n.id); close() }
                    MenuRow(Ic.Shape, "Форма значка", accent) { set(Overlay.ShapePick(n.id)) }
                    if (n.kind == Kind.DESK) {
                        MenuRow(Ic.Image, "Фон этого рабочего стола", accent) { pick(n.id, true) }
                        if (n.bgPath != null) MenuRow(Ic.Undo, "Убрать фон", accent) { vm.resetBackground(n.id); close() }
                        MenuRow(Ic.Page, "Добавить страницу", accent) { vm.addPage(n.id); close() }
                        MenuRow(Ic.Minus, "Убрать пустую страницу", accent) { vm.removeEmptyPage(n.id); close() }
                    }
                    MenuRow(
                        if (n.locked) Ic.Unlock else Ic.Lock, if (n.locked) "Снять PIN" else "Закрыть PIN-кодом", accent,
                        hint = if (n.locked) null else "Содержимое скрыто, а приложения внутри не находятся поиском",
                    ) { vm.setContainerLock(n.id, !n.locked); close() }
                    MenuRow(Ic.Trash, "Удалить", accent, danger = true, hint = "Вместе со всем содержимым. Можно отменить") {
                        vm.removeWithUndo(n.id); close()
                    }
                }
            }
        }
    }
}

@Composable
private fun AddMenu(vm: LauncherVM, parent: Long, accent: Color, set: (Overlay) -> Unit, pick: PickImage) {
    val close = { set(Overlay.None) }
    val isDesk = vm.st.kindOf(parent) == Kind.DESK
    Sheet(close) {
        Txt(if (parent == 0L) "Главный экран" else vm.st.byId(parent)?.name ?: "", 19, bold = true, maxLines = 1)
        Spacer(Modifier.height(8.dp))
        Column(Modifier.verticalScroll(rememberScrollState())) {
            MenuRow(Ic.Grid, "Добавить приложения", accent) { set(Overlay.Drawer(parent)) }
            if (isDesk) MenuRow(Ic.Widgets, "Виджеты", accent, hint = "Любые виджеты установленных приложений") { set(Overlay.Widgets(parent)) }
            MenuRow(Ic.Folder, "Новая папка", accent, hint = "Сетка значков, внутри можно делать ещё папки") { set(Overlay.NewContainer(Kind.FOLDER, parent)) }
            MenuRow(Ic.Desk, "Новый рабочий стол", accent, hint = "Свой экран со страницами, виджетами и фоном") { set(Overlay.NewContainer(Kind.DESK, parent)) }
            if (isDesk) {
                MenuRow(Ic.Page, "Добавить страницу", accent) { vm.addPage(parent); close() }
                MenuRow(Ic.Minus, "Убрать пустую страницу", accent) { vm.removeEmptyPage(parent); close() }
            }
            if (parent == 0L) {
                MenuRow(Ic.Image, "Фон главного экрана", accent) { pick(0L, true) }
                if (vm.st.s.rootBg != null) MenuRow(Ic.Undo, "Вернуть обои системы", accent) { vm.resetBackground(0L); close() }
            }
            MenuRow(Ic.Sparkle, "Темы и праздники", accent) { set(Overlay.Themes) }
            MenuRow(Ic.Settings, "Настройки", accent) { set(Overlay.Settings) }
        }
    }
}

@Composable
private fun AppMenu(vm: LauncherVM, o: Overlay.AppMenu, accent: Color, close: () -> Unit) {
    val ctx = LocalContext.current
    val locked = o.pkg in vm.st.s.lockedPkgs
    val hidden = o.pkg in vm.st.s.hiddenPkgs
    Sheet(close) {
        Txt(o.label, 19, bold = true, maxLines = 1)
        Spacer(Modifier.height(8.dp))
        MenuRow(Ic.Plus, "Поставить на экран", accent) {
            vm.addApp(AppInfo(o.pkg, o.cls, o.label), vm.stack.lastOrNull() ?: 0L)
            vm.toast = "Добавлено на экран"
            close()
        }
        MenuRow(Ic.Info, "О приложении", accent) { Apps.appSettings(ctx, o.pkg); close() }
        MenuRow(if (locked) Ic.Unlock else Ic.Lock, if (locked) "Снять PIN" else "Закрыть PIN-кодом", accent) { vm.toggleAppLock(o.pkg); close() }
        MenuRow(Ic.EyeOff, if (hidden) "Показывать в поиске" else "Скрыть из поиска", accent) { vm.toggleHidden(o.pkg); close() }
        MenuRow(Ic.Trash, "Удалить с телефона", accent, danger = true) { Apps.uninstall(ctx, o.pkg); close() }
    }
}

// ---------------------------------------------------------------- маленькие окна

@Composable
private fun RenameSheet(vm: LauncherVM, id: Long, accent: Color, close: () -> Unit) {
    var name by remember { mutableStateOf(vm.st.byId(id)?.name ?: "") }
    val done = { vm.rename(id, name); close() }
    Sheet(close) {
        Txt("Название", 19, bold = true)
        Spacer(Modifier.height(10.dp))
        Field(name, { name = it.take(40) }, "Название", accent, onDone = done)
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { Pill("Готово", accent) { done() } }
    }
}

@Composable
private fun NewContainerSheet(vm: LauncherVM, o: Overlay.NewContainer, accent: Color, close: () -> Unit) {
    var name by remember { mutableStateOf("") }
    val folder = o.kind == Kind.FOLDER
    val done = { vm.createContainer(o.kind, name, o.parent); close() }
    Sheet(close) {
        Txt(if (folder) "Новая папка" else "Новый рабочий стол", 19, bold = true)
        Txt(
            if (folder) "Значки раскладываются сами. Внутри можно делать вложенные папки."
            else "Свободный экран: виджеты, значки, страницы и свой фон.",
            12, Ui.sub,
        )
        Spacer(Modifier.height(10.dp))
        Field(name, { name = it.take(40) }, if (folder) "Например, Игры" else "Например, Виджеты", accent, onDone = done)
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { Pill("Создать", accent) { done() } }
    }
}

@Composable
private fun ResizeSheet(vm: LauncherVM, id: Long, accent: Color, close: () -> Unit) {
    val n = vm.st.byId(id)
    if (n == null) { close(); return }
    Sheet(close) {
        Txt("Размер виджета", 19, bold = true)
        Txt("Измеряется в клетках сетки. Если рядом занято, увеличить не получится.", 12, Ui.sub)
        Spacer(Modifier.height(12.dp))
        Stepper("Ширина", n.w, accent, { vm.resizeWidget(id, -1, 0) }, { vm.resizeWidget(id, 1, 0) })
        Stepper("Высота", n.h, accent, { vm.resizeWidget(id, 0, -1) }, { vm.resizeWidget(id, 0, 1) })
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { Pill("Готово", accent) { close() } }
    }
}

@Composable
private fun Stepper(label: String, value: Int, accent: Color, minus: () -> Unit, plus: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(label, 16, modifier = Modifier.weight(1f))
        IconBtn(Ic.Minus, accent, onClick = minus)
        Txt(value.toString(), 18, bold = true, modifier = Modifier.width(36.dp), center = true)
        IconBtn(Ic.Plus, accent, onClick = plus)
    }
}

@Composable
private fun ShapeSheet(vm: LauncherVM, id: Long, accent: Color, close: () -> Unit) {
    val n = vm.st.byId(id)
    if (n == null) { close(); return }
    Sheet(close) {
        Txt("Форма значка", 19, bold = true)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            for (i in 0..2) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { vm.setShape(id, i) }.padding(8.dp)) {
                    Box(
                        Modifier.size(64.dp).clip(shapeOf(i)).background(Color(0x33FFFFFF))
                            .border(if (n.shape == i) 2.dp else 1.dp, if (n.shape == i) accent else Ui.line, shapeOf(i)),
                    )
                    Spacer(Modifier.height(6.dp))
                    Txt(ShapeNames[i], 12, if (n.shape == i) accent else Ui.sub)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { Pill("Готово", accent) { close() } }
    }
}

// ---------------------------------------------------------------- копии

@Composable
fun BackupsScreen(vm: LauncherVM, accent: Color, back: () -> Unit) {
    val ctx = LocalContext.current
    var confirm by remember { mutableStateOf<File?>(null) }
    var tick by remember { mutableStateOf(0) }
    val files = remember(tick) { Backups.list(ctx) }
    Panel("Копии раскладки", accent, back) {
        Txt("Лаунчер сам сохраняет копии при изменениях (не чаще раза в 10 минут) и хранит пять последних.", 13, Ui.sub)
        Spacer(Modifier.height(12.dp))
        Pill("Сохранить копию сейчас", accent) { vm.backupNow(); tick++ }
        Spacer(Modifier.height(16.dp))
        if (files.isEmpty()) Txt("Копий пока нет", 14, Ui.sub)
        for (f in files) {
            SettingRow(Backups.label(f), "Нажми, чтобы вернуть эту раскладку", accent, onClick = { confirm = f })
        }
    }
    confirm?.let { f ->
        Sheet({ confirm = null }) {
            Txt("Вернуть раскладку от ${Backups.label(f)}?", 18, bold = true)
            Txt("Текущая раскладка тоже сохранится в копиях, так что это можно отменить.", 13, Ui.sub)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Pill("Не надо", accent, filled = false) { confirm = null }
                Spacer(Modifier.width(8.dp))
                Pill("Вернуть", accent) { vm.restore(f); confirm = null; back() }
            }
        }
    }
}
