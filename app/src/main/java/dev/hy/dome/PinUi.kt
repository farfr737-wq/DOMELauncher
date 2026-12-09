package dev.hy.dome

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun Key(enabled: Boolean = true, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(68.dp).clip(CircleShape).background(Ui.panel2)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun Keypad(accent: Color, enabled: Boolean, onDigit: (Char) -> Unit, onBack: () -> Unit, extra: (@Composable () -> Unit)?) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        for (row in listOf("123", "456", "789")) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                for (c in row) Key(enabled, { onDigit(c) }) { Txt(c.toString(), 26, bold = true) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(68.dp), contentAlignment = Alignment.Center) { extra?.invoke() }
            Key(enabled, { onDigit('0') }) { Txt("0", 26, bold = true) }
            Key(enabled, onBack) { Ico(Ic.Backspace, size = 28.dp, color = accent) }
        }
    }
}

@Composable
private fun Dots(count: Int, accent: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 14.dp)) {
        for (i in 0 until maxOf(4, count)) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(if (i < count) accent else Ui.panel2))
        }
    }
}

@Composable
private fun PinCard(accent: Color, onClose: (() -> Unit)?, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0xF2070B14)).noRipple {}) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (onClose != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { IconBtn(Ic.Close, accent, onClick = onClose) }
            }
            Ico(Ic.Shield, size = 44.dp, color = accent)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
fun PinDialog(vm: LauncherVM, auth: Auth, accent: Color) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    var waitLeft by remember { mutableIntStateOf(0) }
    var recovery by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val bioOn = vm.bioAvailable && PinStore.bioEnabled(ctx)

    LaunchedEffect(waitLeft) {
        if (waitLeft > 0) {
            delay(1000)
            waitLeft -= 1
            if (waitLeft == 0) msg = null
        }
    }
    LaunchedEffect(Unit) { if (bioOn) vm.bio?.invoke { vm.authSuccess() } }

    fun submit() {
        if (pin.length < 4 || busy || waitLeft > 0) return
        val entered = pin
        busy = true
        scope.launch {
            val r = withContext(Dispatchers.Default) { PinStore.verify(ctx, entered) }
            busy = false
            when (r) {
                PinResult.Ok -> vm.authSuccess()
                is PinResult.Wrong -> {
                    pin = ""
                    if (r.waitSec > 0) { waitLeft = r.waitSec; msg = "Неверный PIN. Подожди" } else msg = "Неверный PIN"
                }
                is PinResult.Wait -> { pin = ""; waitLeft = r.sec; msg = "Слишком много попыток. Подожди" }
            }
        }
    }

    PinCard(accent, onClose = { vm.auth = null }) {
        if (!recovery) {
            Txt(auth.title, 19, bold = true, center = true)
            Dots(pin.length, accent)
            val m = msg
            Txt(
                if (m == null) " " else if (waitLeft > 0) "$m: $waitLeft с" else m,
                13, Ui.danger, center = true, modifier = Modifier.height(20.dp),
            )
            Spacer(Modifier.height(8.dp))
            Keypad(
                accent, enabled = waitLeft == 0 && !busy,
                onDigit = { c -> if (pin.length < 8) { pin += c; msg = null; if (pin.length == 8) submit() } },
                onBack = { pin = pin.dropLast(1) },
                extra = if (bioOn) ({ IconBtnNoBg(Ic.Finger, accent) { vm.bio?.invoke { vm.authSuccess() } } }) else null,
            )
            Spacer(Modifier.height(16.dp))
            Pill("Подтвердить", accent) { submit() }
            Spacer(Modifier.height(8.dp))
            Txt(
                "Забыли PIN?", 14, Ui.sub,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { recovery = true; msg = null }.padding(10.dp),
            )
        } else {
            Txt("Код восстановления", 19, bold = true, center = true)
            Spacer(Modifier.height(6.dp))
            Txt("Введи 12-значный код, который показывался при создании PIN.", 13, Ui.sub, center = true)
            Spacer(Modifier.height(12.dp))
            Field(code, { code = it.uppercase().take(14) }, "XXXX-XXXX-XXXX", accent)
            val m = msg
            if (m != null) Txt(m, 13, Ui.danger, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(14.dp))
            Pill("Проверить код", accent) {
                if (!busy) {
                    busy = true
                    val entered = code
                    scope.launch {
                        val ok = withContext(Dispatchers.Default) { PinStore.verifyRecovery(ctx, entered) }
                        busy = false
                        if (ok) vm.authRecovered() else msg = "Код не подходит"
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Txt(
                "Назад к PIN", 14, Ui.sub,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { recovery = false; msg = null }.padding(10.dp),
            )
        }
    }
}

@Composable
private fun IconBtnNoBg(icon: Ic, accent: Color, onClick: () -> Unit) {
    Box(Modifier.size(68.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Ico(icon, size = 32.dp, color = accent)
    }
}

@Composable
fun PinSetupDialog(vm: LauncherVM, setup: PinSetup, accent: Color) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableIntStateOf(0) }
    var first by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    var code by remember { mutableStateOf("") }
    var bio by remember { mutableStateOf(PinStore.bioEnabled(ctx)) }
    var busy by remember { mutableStateOf(false) }
    BackHandler(enabled = step == 2) {}

    PinCard(accent, onClose = if (step < 2) ({ vm.pinSetup = null }) else null) {
        when (step) {
            0, 1 -> {
                Txt(if (step == 0) "Придумай PIN" else "Повтори PIN", 19, bold = true, center = true)
                Txt("От 4 до 8 цифр", 13, Ui.sub, center = true)
                Dots(pin.length, accent)
                val m = msg
                Txt(m ?: " ", 13, Ui.danger, center = true, modifier = Modifier.height(20.dp))
                Spacer(Modifier.height(8.dp))
                Keypad(
                    accent, enabled = !busy,
                    onDigit = { c -> if (pin.length < 8) { pin += c; msg = null } },
                    onBack = { pin = pin.dropLast(1) },
                    extra = null,
                )
                Spacer(Modifier.height(16.dp))
                Pill(if (step == 0) "Дальше" else "Готово", accent) {
                    if (pin.length < 4) msg = "Минимум 4 цифры"
                    else if (step == 0) { first = pin; pin = ""; step = 1 }
                    else if (pin != first) { msg = "PIN не совпал, попробуй ещё раз"; pin = ""; step = 0; first = "" }
                    else if (!busy) {
                        busy = true
                        val chosen = pin
                        scope.launch {
                            code = withContext(Dispatchers.Default) { PinStore.set(ctx, chosen) }
                            busy = false
                            step = 2
                        }
                    }
                }
            }
            else -> {
                Txt("Сохрани код восстановления", 19, bold = true, center = true)
                Spacer(Modifier.height(8.dp))
                Txt(
                    "Если забудешь PIN, только этот код вернёт доступ к закрытым папкам. Запиши его в надёжное место. Больше он показан не будет.",
                    13, Ui.sub, center = true,
                )
                Spacer(Modifier.height(16.dp))
                Box(Modifier.clip(RoundedCornerShape(16.dp)).background(Ui.panel2).padding(horizontal = 20.dp, vertical = 16.dp)) {
                    Txt(code, 24, accent, bold = true)
                }
                Spacer(Modifier.height(10.dp))
                Pill("Скопировать код", accent, filled = false) {
                    runCatching {
                        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                            .setPrimaryClip(ClipData.newPlainText("Dome", code))
                    }
                    vm.toast = "Код скопирован"
                }
                if (vm.bioAvailable) {
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Txt("Открывать отпечатком пальца", 15, modifier = Modifier.weight(1f, fill = false))
                        Spacer(Modifier.size(12.dp))
                        Toggle(bio, accent) { bio = it; PinStore.setBio(ctx, it) }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Pill("Я сохранил код", accent) {
                    vm.pinSetup = null
                    setup.onDone()
                }
            }
        }
    }
}
