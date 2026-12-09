package dev.hy.dome

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Ui {
    val panel = Color(0xF2161C28)
    val panel2 = Color(0xFF222B3B)
    val line = Color(0x22FFFFFF)
    val text = Color(0xFFF2F5FA)
    val sub = Color(0xFF9AA7BD)
    val danger = Color(0xFFFF6B6B)
    val scrim = Color(0x99000000)
}

fun shapeOf(i: Int): Shape = when (i) {
    SHAPE_CIRCLE -> CircleShape
    SHAPE_DROP -> RoundedCornerShape(topStartPercent = 50, topEndPercent = 50, bottomEndPercent = 8, bottomStartPercent = 50)
    else -> RoundedCornerShape(28)
}

val ShapeNames = listOf("Квадрат", "Круг", "Капля")

fun Modifier.noRipple(onClick: () -> Unit): Modifier = composedClick(onClick)

private fun Modifier.composedClick(onClick: () -> Unit): Modifier =
    this.clickable(interactionSource = NoInteraction, indication = null, onClick = onClick)

private val NoInteraction = MutableInteractionSource()

@Composable
fun Txt(
    text: String,
    size: Int = 15,
    color: Color = Ui.text,
    bold: Boolean = false,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    center: Boolean = false,
) {
    Text(
        text, modifier = modifier, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        style = TextStyle(
            color = color, fontSize = size.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = if (center) androidx.compose.ui.text.style.TextAlign.Center else androidx.compose.ui.text.style.TextAlign.Start,
        ),
    )
}

@Composable
fun Sheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    Box(Modifier.fillMaxSize().background(Ui.scrim).noRipple(onDismiss)) {
        AnimatedVisibility(
            visible = shown,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut(),
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                    .background(Ui.panel)
                    .noRipple {}
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 18.dp, vertical = 16.dp)
                    .heightIn(max = 640.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) { content() }
        }
    }
}

@Composable
fun MenuRow(icon: Ic, label: String, accent: Color, danger: Boolean = false, hint: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ico(icon, size = 24.dp, color = if (danger) Ui.danger else accent)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Txt(label, 16, if (danger) Ui.danger else Ui.text)
            if (hint != null) Txt(hint, 12, Ui.sub)
        }
    }
}

@Composable
fun Pill(label: String, accent: Color, filled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(50))
            .background(if (filled) accent else Ui.panel2)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(label, 15, if (filled) Color(0xFF0B1220) else Ui.text, bold = true) }
}

@Composable
fun IconBtn(icon: Ic, accent: Color = Ui.text, size: Int = 44, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(size.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Ico(icon, size = (size * 0.55f).dp, color = accent) }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, hint: String, accent: Color, modifier: Modifier = Modifier, onDone: (() -> Unit)? = null) {
    BasicTextField(
        value = value, onValueChange = onChange, singleLine = true,
        textStyle = TextStyle(color = Ui.text, fontSize = 17.sp),
        cursorBrush = SolidColor(accent),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone?.invoke() }),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(Modifier.clip(RoundedCornerShape(14.dp)).background(Ui.panel2).padding(horizontal = 16.dp, vertical = 14.dp)) {
                if (value.isEmpty()) Txt(hint, 17, Ui.sub)
                inner()
            }
        },
    )
}

@Composable
fun Toggle(on: Boolean, accent: Color, onChange: (Boolean) -> Unit) {
    Box(
        Modifier.width(50.dp).size(width = 50.dp, height = 30.dp).clip(RoundedCornerShape(50))
            .background(if (on) accent else Ui.panel2)
            .clickable { onChange(!on) }.padding(3.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) { Box(Modifier.size(24.dp).clip(CircleShape).background(if (on) Color(0xFF0B1220) else Ui.sub)) }
}

@Composable
fun SettingRow(title: String, sub: String?, accent: Color, trailing: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 6.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Txt(title, 16)
            if (sub != null) Txt(sub, 12, Ui.sub)
        }
        if (trailing != null) { Spacer(Modifier.width(12.dp)); trailing() }
    }
}

@Composable
fun Full(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) { content() }
}
