package dev.hy.dome

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
private fun Point(icon: Ic, title: String, text: String, accent: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Ui.panel2), contentAlignment = Alignment.Center) {
            Ico(icon, size = 24.dp, color = accent)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Txt(title, 16, bold = true)
            Txt(text, 13, Ui.sub)
        }
    }
}

/** Первый запуск: четыре коротких шага, каждый можно пропустить. */
@Composable
fun OnboardingScreen(vm: LauncherVM, accent: Color, close: () -> Unit) {
    val ctx = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    val last = 3
    val finish = {
        vm.setSettings { it.copy(onboarded = true) }
        close()
    }

    Box(Modifier.fillMaxSize().background(Color(0xFA0B1220)).noRipple {}) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 22.dp, vertical = 16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (i in 0..last) {
                        Box(Modifier.size(width = if (i == step) 22.dp else 8.dp, height = 8.dp).clip(CircleShape).background(if (i == step) accent else Ui.panel2))
                    }
                }
                Txt("Пропустить", 14, Ui.sub, modifier = Modifier.clip(RoundedCornerShape(10.dp)).noRipple { finish() }.padding(8.dp))
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 24.dp)) {
                when (step) {
                    0 -> {
                        Txt("Привет! Это Dome", 28, bold = true)
                        Spacer(Modifier.height(6.dp))
                        Txt("Твой главный экран: папки внутри папок, свои рабочие столы, PIN-коды и праздничные темы.", 15, Ui.sub)
                        Spacer(Modifier.height(18.dp))
                        Point(Ic.Folder, "Папки внутри папок", "Глубина любая. Сверху всегда видно, где ты, и можно вернуться на любой уровень.", accent)
                        Point(Ic.Desk, "Рабочие столы-папки", "Открываешь иконку, а там отдельный экран: только виджеты, или только приложения, со своим фоном.", accent)
                        Point(Ic.Lock, "Приватность", "PIN на папку или на отдельное приложение. Защищённое не находится поиском.", accent)
                        Point(Ic.Sparkle, "Темы", "Снежинки и сугробы на Новый год, паутина на Хэллоуин, цветы на Пасху.", accent)
                    }
                    1 -> {
                        Txt("Сделай Dome главным", 28, bold = true)
                        Spacer(Modifier.height(6.dp))
                        Txt("Тогда кнопка «Домой» будет открывать Dome. Прежний лаунчер никуда не денется: его можно вернуть в настройках телефона в любой момент.", 15, Ui.sub)
                        Spacer(Modifier.height(24.dp))
                        Pill("Сделать лаунчером", accent) { (ctx as? MainActivity)?.askDefaultLauncher() }
                        Spacer(Modifier.height(10.dp))
                        Txt("Можно сделать это позже: Настройки → О Dome.", 12, Ui.sub)
                    }
                    2 -> {
                        Txt("Выбери темы", 28, bold = true)
                        Spacer(Modifier.height(6.dp))
                        Txt("Можно включить несколько сразу или не включать ничего. Всё меняется потом в «Темы и праздники».", 15, Ui.sub)
                        Spacer(Modifier.height(14.dp))
                        for (t in ALL_THEMES) {
                            val on = t.id in vm.st.s.themes
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(Ui.panel2).padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Txt(t.name, 16, bold = true)
                                    Txt(t.blurb, 12, Ui.sub)
                                }
                                Toggle(on, Color(t.accent)) { v -> vm.setSettings { it.copy(themes = if (v) it.themes + t.id else it.themes - t.id) } }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Txt("Включать по дате автоматически", 14, modifier = Modifier.weight(1f))
                            Toggle(vm.st.s.autoByDate, accent) { v -> vm.setSettings { it.copy(autoByDate = v) } }
                        }
                    }
                    else -> {
                        Txt("PIN-код", 28, bold = true)
                        Spacer(Modifier.height(6.dp))
                        Txt("Нужен, чтобы закрывать папки и приложения. Если не нужен, пропусти: включить можно потом в настройках или в меню папки.", 15, Ui.sub)
                        Spacer(Modifier.height(10.dp))
                        Txt("Замок работает внутри Dome. Из уведомлений, «Недавних» и других лаунчеров приложение откроется как обычно.", 13, Ui.sub)
                        Spacer(Modifier.height(24.dp))
                        Pill(if (PinStore.isSet(ctx)) "PIN уже установлен" else "Установить PIN", accent, filled = !PinStore.isSet(ctx)) {
                            if (!PinStore.isSet(ctx)) vm.requestPinSetup()
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) Pill("Назад", accent, filled = false) { step -= 1 } else Spacer(Modifier.width(1.dp))
                Pill(if (step == last) "Начать" else "Дальше", accent) { if (step == last) finish() else step += 1 }
            }
        }
    }
}
