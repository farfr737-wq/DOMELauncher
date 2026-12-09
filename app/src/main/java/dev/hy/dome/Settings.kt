package dev.hy.dome

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
private fun Section(title: String, accent: Color) {
    Txt(title.uppercase(), 12, accent, bold = true, modifier = Modifier.padding(top = 20.dp, bottom = 4.dp, start = 6.dp))
}

@Composable
private fun Chips(options: List<String>, selected: Int, accent: Color, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, label ->
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (i == selected) accent else Ui.panel2)
                    .clickable { onSelect(i) }.padding(horizontal = 14.dp, vertical = 8.dp),
            ) { Txt(label, 13, if (i == selected) Color(0xFF0B1220) else Ui.text, bold = i == selected) }
        }
    }
}

@Composable
private fun Counter(label: String, value: Int, min: Int, max: Int, accent: Color, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(label, 16, modifier = Modifier.weight(1f))
        IconBtn(Ic.Minus, accent) { if (value > min) onChange(value - 1) }
        Txt(value.toString(), 18, bold = true, modifier = Modifier.width(32.dp), center = true)
        IconBtn(Ic.Plus, accent) { if (value < max) onChange(value + 1) }
    }
}

@Composable
fun SettingsScreen(vm: LauncherVM, accent: Color, set: (Overlay) -> Unit, pick: PickImage) {
    val ctx = LocalContext.current
    val s = vm.st.s
    var q by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var logSheet by remember { mutableStateOf(false) }
    var bio by remember { mutableStateOf(PinStore.bioEnabled(ctx)) }
    val pinSet = vm.pinSetup == null && PinStore.isSet(ctx)

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> uri?.let { vm.exportTo(it) } }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.importFrom(it) } }

    fun show(vararg k: String) = q.isBlank() || k.any { it.contains(q.trim(), ignoreCase = true) }

    Panel("Настройки", accent, { set(Overlay.None) }) {
        Field(q, { q = it }, "Поиск по настройкам", accent)

        if (show("тема", "праздник", "снег", "новый год", "хэллоуин", "пасха", "оформление")) {
            Section("Оформление", accent)
            SettingRow("Темы и праздники", "Снег, сугробы, паутина, листья и другие. Можно включать сразу несколько", accent, { Ico(Ic.Chevron, size = 20.dp, color = Ui.sub) }) { set(Overlay.Themes) }
            SettingRow("Фон главного экрана", if (s.rootBg != null) "Своя картинка" else "Обои системы", accent, { Ico(Ic.Image, size = 22.dp, color = accent) }) { pick(0L, true) }
            if (s.rootBg != null) SettingRow("Вернуть обои системы", null, accent, { Ico(Ic.Undo, size = 22.dp, color = accent) }) { vm.resetBackground(0L) }
        }

        if (show("сетка", "столбцы", "строки", "размер", "страницы", "рабочий стол")) {
            Section("Рабочий стол", accent)
            Counter("Столбцов", s.cols, 3, 6, accent) { v -> vm.setSettings { it.copy(cols = v) } }
            Counter("Строк", s.rows, 4, 8, accent) { v -> vm.setSettings { it.copy(rows = v) } }
            Txt("Если сетка уменьшится, значки, которые не влезли, сами переедут на свободные места.", 12, Ui.sub, modifier = Modifier.padding(horizontal = 6.dp))
        }

        if (show("pin", "пин", "замок", "приватность", "отпечаток", "защита", "код", "блокировка")) {
            Section("Приватность", accent)
            SettingRow(
                if (pinSet) "Сменить PIN" else "Установить PIN",
                if (pinSet) "Нужен текущий PIN" else "Нужен, чтобы закрывать папки и приложения",
                accent, { Ico(Ic.Shield, size = 22.dp, color = accent) },
            ) { vm.changePin() }
            if (pinSet && vm.bioAvailable) {
                SettingRow("Открывать отпечатком", "PIN остаётся запасным вариантом", accent, {
                    Toggle(bio, accent) { bio = it; PinStore.setBio(ctx, it) }
                })
            }
            if (pinSet) {
                Txt("Автоблокировка папок", 14, Ui.text, modifier = Modifier.padding(start = 6.dp, top = 10.dp))
                Txt("Через сколько минут закрытая папка снова попросит PIN. Также она закрывается при выключении экрана и при выходе из лаунчера.", 12, Ui.sub, modifier = Modifier.padding(horizontal = 6.dp))
                val opts = listOf(0, 1, 5, 15)
                Chips(listOf("Только при выходе", "1 мин", "5 мин", "15 мин"), opts.indexOf(s.autoLockMin).coerceAtLeast(0), accent) { i ->
                    vm.setSettings { it.copy(autoLockMin = opts[i]) }
                }
                SettingRow("Неудачные попытки ввода", "${PinStore.failLog(ctx).size} записей: только время", accent, { Ico(Ic.Chevron, size = 20.dp, color = Ui.sub) }) { logSheet = true }
                SettingRow("Выключить защиту", "Снимет PIN и все замки", accent, { Ico(Ic.Unlock, size = 22.dp, color = Ui.danger) }) { confirm = "pin" }
            }
            Txt(
                "Важно: замок работает внутри Dome. Приложение, открытое из уведомления, из «Недавних» или из другого лаунчера, этот замок не остановит.",
                12, Ui.sub, modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            )
        }

        if (show("копия", "резерв", "экспорт", "импорт", "сброс", "раскладка")) {
            Section("Раскладка и копии", accent)
            SettingRow("Автокопии", "Вернуть одну из пяти последних раскладок", accent, { Ico(Ic.Save, size = 22.dp, color = accent) }) { set(Overlay.Backups) }
            SettingRow("Сохранить в файл", "Папки, значки и картинки. Закрытое PIN-кодом в файл не попадает", accent, { Ico(Ic.Save, size = 22.dp, color = accent) }) { export.launch("dome-layout.zip") }
            SettingRow("Загрузить из файла", "Виджеты придётся добавить заново, замки будут сброшены", accent, { Ico(Ic.Page, size = 22.dp, color = accent) }) { import.launch(arrayOf("*/*")) }
            SettingRow("Сбросить раскладку", "Папки и значки очистятся. Копию можно вернуть из автокопий", accent, { Ico(Ic.Trash, size = 22.dp, color = Ui.danger) }) { confirm = "reset" }
        }

        if (show("лаунчер", "по умолчанию", "о приложении", "справка", "первый запуск")) {
            Section("О Dome", accent)
            SettingRow("Сделать лаунчером по умолчанию", "Кнопка «Домой» будет открывать Dome", accent, { Ico(Ic.Check, size = 22.dp, color = accent) }) {
                (ctx as? MainActivity)?.askDefaultLauncher()
            }
            SettingRow("Показать подсказки заново", null, accent, { Ico(Ic.Info, size = 22.dp, color = accent) }) {
                vm.setSettings { it.copy(tipsSeen = it.tipsSeen - "tip_home") }
                set(Overlay.None)
            }
            SettingRow("Приватность по устройству", "У Dome нет доступа в интернет: в манифесте нет разрешения INTERNET, ничего никуда не отправляется.", accent)
            Txt("Dome 0.1 beta", 12, Ui.sub, modifier = Modifier.padding(6.dp))
        }
        Spacer(Modifier.height(30.dp))
    }

    if (confirm.isNotEmpty()) {
        Sheet({ confirm = "" }) {
            if (confirm == "pin") {
                Txt("Выключить защиту?", 19, bold = true)
                Txt("Все закрытые папки и приложения станут обычными. Сначала попросим PIN.", 13, Ui.sub)
            } else {
                Txt("Сбросить раскладку?", 19, bold = true)
                Txt("Все папки, рабочие столы и значки на экране пропадут. Перед этим Dome сохранит копию, её можно вернуть.", 13, Ui.sub)
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Pill("Не надо", accent, filled = false) { confirm = "" }
                Spacer(Modifier.width(8.dp))
                Pill(if (confirm == "pin") "Продолжить" else "Сбросить", accent) {
                    if (confirm == "pin") vm.disablePin() else vm.resetLayout()
                    confirm = ""
                }
            }
        }
    }
    if (logSheet) {
        Sheet({ logSheet = false }) {
            val log = PinStore.failLog(ctx)
            Txt("Неудачные попытки", 19, bold = true)
            Txt("Записывается только время неверного ввода PIN. Фото и другие данные не собираются.", 12, Ui.sub)
            Spacer(Modifier.height(10.dp))
            if (log.isEmpty()) Txt("Записей нет", 14, Ui.sub)
            val fmt = SimpleDateFormat("d MMM, HH:mm:ss", Locale("ru"))
            for (t in log.take(8)) Txt(fmt.format(Date(t)), 15, modifier = Modifier.padding(vertical = 3.dp))
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (log.isNotEmpty()) { Pill("Очистить", accent, filled = false) { PinStore.clearLog(ctx); logSheet = false }; Spacer(Modifier.width(8.dp)) }
                Pill("Закрыть", accent) { logSheet = false }
            }
        }
    }
}

// ---------------------------------------------------------------- темы

@Composable
fun ThemesScreen(vm: LauncherVM, accent: Color, back: () -> Unit) {
    val s = vm.st.s
    Box(Modifier.fillMaxSize().background(Color(0xF20B1220)).noRipple {}) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(Ic.Back, accent, onClick = back)
                Txt("Темы и праздники", 20, bold = true, modifier = Modifier.weight(1f))
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Column {
                        Txt("Можно включить несколько тем сразу: слои складываются (снег и сугробы, листья и паутина).", 13, Ui.sub)
                        Spacer(Modifier.height(10.dp))
                        Txt("Заметность эффектов", 15, bold = true)
                        Slider(
                            value = s.intensity, onValueChange = { v -> vm.setSettings { it.copy(intensity = v) } },
                            valueRange = 0f..1f,
                            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = Ui.panel2),
                        )
                        Row { Txt("Еле видно", 12, Ui.sub, modifier = Modifier.weight(1f)); Txt("Метель", 12, Ui.sub) }
                        SettingRow("Включать по дате", "Тема сама включается и выключается в свой сезон", accent, { Toggle(s.autoByDate, accent) { v -> vm.setSettings { it.copy(autoByDate = v) } } })
                        SettingRow("Отключать при экономии заряда", "Анимации также выключаются, если в системе убраны анимации", accent, { Toggle(s.offOnSaver, accent) { v -> vm.setSettings { it.copy(offOnSaver = v) } } })
                    }
                }
                items(ALL_THEMES, key = { it.id }) { t -> ThemeCard(vm, t) }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun ThemeCard(vm: LauncherVM, t: Theme) {
    val s = vm.st.s
    val on = t.id in s.themes
    val tAccent = Color(t.accent)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Ui.panel2)) {
        Box(Modifier.fillMaxWidth().height(110.dp).background(Color(0xFF0E1626))) {
            Box(Modifier.fillMaxSize().background(Color(t.wash)))
            ParticleLayer(t.particles, 0.35f)
            Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                for (i in 0 until 3) {
                    Box(
                        Modifier.size(54.dp).themeDecor(listOfNotNull(t.decor)),
                    ) {
                        Box(Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF2D3A55)), contentAlignment = Alignment.Center) {
                            Ico(if (i == 0) Ic.Folder else if (i == 1) Ic.Grid else Ic.Widgets, size = 26.dp, color = tAccent)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt(t.name, 17, bold = true)
                Txt(t.blurb, 12, Ui.sub)
                Txt("Сезон: ${t.windowText}", 12, Ui.sub)
            }
            Spacer(Modifier.width(10.dp))
            Toggle(on, tAccent) { v -> vm.setSettings { it.copy(themes = if (v) it.themes + t.id else it.themes - t.id) } }
        }
    }
}
