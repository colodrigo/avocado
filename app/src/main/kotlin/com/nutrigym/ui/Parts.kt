package com.nutrigym.ui

import com.nutrigym.training.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

/** The colours the user can choose for buttons and marks. The first is the one of the app. */
enum class Tint(val id: String, val es: String, val en: String, val accent: Color, val on: Color, val soft: Color) {
    GREEN("green", "Verde", "Green", Color(0xFF9BD770), Color(0xFF0F2108), Color(0xFF1F3017)),
    ORANGE("orange", "Naranja", "Orange", Color(0xFFFF6A4D), Color(0xFF1C0702), Color(0xFF3A1B14)),
    YELLOW("yellow", "Amarillo", "Yellow", Color(0xFFF7CF4F), Color(0xFF221A02), Color(0xFF342A0D)),
    RED("red", "Rojo", "Red", Color(0xFFFF5468), Color(0xFF23050A), Color(0xFF3B1419)),
    BLUE("blue", "Azul claro", "Light blue", Color(0xFF72C7FF), Color(0xFF041A2B), Color(0xFF13283A));
    companion object { fun of(id: String) = entries.firstOrNull { it.id == id } ?: GREEN }
}

fun tint() = Tint.of(com.nutrigym.Store.settings.accent)
fun tintArgb() = tint().accent.toArgb()

/** Black that switches the pixels off, and one colour chosen by the user. */
object C {
    val bg = Color(0xFF000000)
    val card = Color(0xFF151517)
    val high = Color(0xFF232327)
    val line = Color(0xFF2E2E33)
    val text = Color(0xFFF4F4F6)
    val dim = Color(0xFFA0A0A8)
    val faint = Color(0xFF80808A)
    val accent get() = tint().accent
    val onAccent get() = tint().on
    val soft get() = tint().soft
    val done = Color(0xFF3CCB73)
    val doneRow = Color(0xFF0F2A1A)
    val warm = Color(0xFFF2B640)
    val drop = Color(0xFF6AA6FF)
    val fail = Color(0xFFFF5D6C)
}

@Composable
fun NightTheme(content: @Composable () -> Unit) = MaterialTheme(
    darkColorScheme(
        primary = C.accent, onPrimary = C.onAccent, background = C.bg, onBackground = C.text, surface = C.bg, onSurface = C.text, surfaceVariant = C.card, onSurfaceVariant = C.dim,
        surfaceContainer = C.card, surfaceContainerHigh = C.high, surfaceContainerLow = C.card, outline = C.line, secondary = C.accent, error = C.fail,
    ), content = content,
)

private val UNITS = Regex("([\\d½]) (kg|lb|cm|ml|g|m|kcal|min|h|s|%|reps|días?|veces|vez|series?|semanas?|años?|entrenos?|puntos|days?|times|sets?|weeks?|years?|workouts?|points)(?![\\p{L}])")
/** A number never leaves its unit on another line, and no line starts with a dot or a cross. */
internal fun glue(s: String) = if (s.length < 12) s else s.replace(UNITS, "$1\u00A0$2").replace(" · ", "\u00A0· ").replace(" × ", "\u00A0×\u00A0")

/** True inside a card or a sheet: what has no colour of its own needs another grey to be seen. */
val Inside = staticCompositionLocalOf { false }

@Composable
fun T(text: String, size: TextUnit = 15.sp, color: Color = C.text, bold: Boolean = false, modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE, align: TextAlign? = null, tab: Boolean = false) = Text(
    remember(text, Tr.on) { Tr.check(text); glue(Tr.t(text)) }, modifier, style = TextStyle(color = color, fontSize = size, lineBreak = if (lines == 1 || lines != Int.MAX_VALUE && text.length > 60) LineBreak.Simple else if (" · " in text) LineBreak.Simple else if (text.length <= 130) LineBreak.Heading else LineBreak.Paragraph, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, lineHeight = size * 1.3f, textAlign = align ?: TextAlign.Unspecified, fontFeatureSettings = if (tab) "tnum" else null),
    maxLines = lines, overflow = TextOverflow.Ellipsis,
)

/** The name of a part of a page. [first]: there is nothing above it. */
@Composable fun Title(text: String, modifier: Modifier = Modifier, first: Boolean = false) = T(text, 19.sp, bold = true, modifier = modifier.padding(top = if (first) 4.dp else 22.dp, bottom = 10.dp))
@Composable fun Dim(text: String, modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE, size: TextUnit = 14.sp) = T(text, size, C.dim, modifier = modifier, lines = lines)
@Composable fun Gap(h: Dp = 12.dp) = Spacer(Modifier.size(h))
@Composable fun RowScope.Push() = Spacer(Modifier.weight(1f))

/** A press without a wave, for things that already change by themselves. */
@Composable fun Modifier.tap(label: String? = null, role: Role? = Role.Button, onClick: () -> Unit) = clickable(remember { MutableInteractionSource() }, null, onClickLabel = label, role = role, onClick = onClick)

@Composable
fun Box2(modifier: Modifier = Modifier, color: Color = C.card, pad: Dp = 16.dp, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val m = modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(color)
    Column((if (onClick != null) m.clickable(onClick = onClick) else m).padding(pad)) { CompositionLocalProvider(Inside provides true) { content() } }
}

enum class Look { MAIN, SOFT, PLAIN, DANGER }

@Composable
fun Press(text: String, modifier: Modifier = Modifier, look: Look = Look.MAIN, icon: ImageVector? = null, enabled: Boolean = true, small: Boolean = false, onClick: () -> Unit) {
    val back = if (!enabled && look != Look.PLAIN) (if (Inside.current) C.high else C.card) else when (look) { Look.MAIN -> C.accent; Look.SOFT -> C.high; Look.PLAIN -> Color.Transparent; Look.DANGER -> Color(0xFF3A1418) }
    val ink = if (!enabled) C.faint else when (look) { Look.MAIN -> C.onAccent; Look.SOFT -> C.text; Look.PLAIN -> C.accent; Look.DANGER -> C.fail }
    Row(
        modifier.clip(RoundedCornerShape(if (small) 12.dp else 14.dp)).background(back).clickable(enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = if (small) 40.dp else 50.dp).padding(horizontal = if (small) 14.dp else 18.dp, vertical = 8.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(if (small) 18.dp else 20.dp), tint = ink); if (text.isNotEmpty()) Spacer(Modifier.width(8.dp)) }
        if (text.isNotEmpty()) T(text, if (small) 14.sp else 16.sp, ink, bold = true, lines = 2, align = TextAlign.Center)
    }
}

/** [label]: what a screen reader says. */
@Composable
fun Tool(icon: ImageVector, label: String, modifier: Modifier = Modifier, tint: Color = C.text, size: Dp = 24.dp, enabled: Boolean = true, onClick: () -> Unit) =
    Box(modifier.size(48.dp).clip(CircleShape).clickable(enabled, onClickLabel = label, role = Role.Button, onClick = onClick), Alignment.Center) { Icon(icon, label, Modifier.size(size), tint = if (enabled) tint else C.faint) }

@Composable
fun Chip(text: String, on: Boolean, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) = Row(
    modifier.clip(RoundedCornerShape(50)).background(if (on) C.accent else C.high).clickable(role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 38.dp).padding(horizontal = 14.dp, vertical = 7.dp),
    Arrangement.Center, Alignment.CenterVertically,
) {
    if (icon != null) { Icon(icon, null, Modifier.size(16.dp), tint = if (on) C.onAccent else C.dim); Spacer(Modifier.width(6.dp)) }
    T(text, 14.sp, if (on) C.onAccent else C.text, bold = on, lines = 1)
}

/** Tables and keys have no room for very big letters: up to a tenth more. */
@Composable
fun Firm(content: @Composable () -> Unit) {
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density, minOf(d.fontScale, 1.1f)), content = content)
}

/** Two or three options next to each other, one chosen. */
@Composable
fun <T> Pick(options: List<Pair<T, String>>, now: T, modifier: Modifier = Modifier, onPick: (T) -> Unit) = Firm { Row(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (Inside.current) C.bg else C.card).padding(3.dp)) {
    for ((v, name) in options) Box(
        Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (v == now) C.high else Color.Transparent).clickable(role = Role.Tab) { onPick(v) }.defaultMinSize(minHeight = 38.dp).padding(horizontal = 2.dp, vertical = 8.dp), Alignment.Center,
    ) { T(name, if (options.size > 3 || name.length > 11) 13.sp else 13.5.sp, if (v == now) C.text else C.dim, bold = v == now, lines = 1) }
} }

/** A page with a bar on top; [bottom] stays above the keyboard and the gesture bar. */
@Composable
fun Page(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}, bottom: (@Composable ColumnScope.() -> Unit)? = null, big: Boolean = onBack == null, content: @Composable BoxScope.() -> Unit) = Column(Modifier.fillMaxSize().background(C.bg).statusBarsPadding().imePadding()) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = if (onBack == null) 18.dp else 4.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) Tool(I.back, tr("Volver"), onClick = onBack)
        T(title, if (big) 28.sp else 18.sp, bold = true, lines = 1, modifier = Modifier.weight(1f).padding(start = if (onBack != null) 4.dp else 0.dp))
        actions()
    }
    Box(Modifier.weight(1f).fillMaxWidth(), content = content)
    if (bottom != null) Column(Modifier.fillMaxWidth().background(C.bg).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp), content = bottom)
}

@Composable
fun Scroll(state: LazyListState = rememberLazyListState(), end: Dp = 110.dp, content: LazyListScope.() -> Unit) =
    LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = end + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()), content = content)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onClose: () -> Unit, title: String? = null, scroll: Boolean = true, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(
    onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.card, contentColor = C.text, scrimColor = Color(0xAA000000),
) {
    Column(Modifier.fillMaxWidth().let { if (scroll) it.verticalScroll(rememberScrollState()) else it }.padding(horizontal = 18.dp).padding(bottom = 18.dp)) {
        if (title != null) { T(title, 19.sp, bold = true); Gap(10.dp) }
        CompositionLocalProvider(Inside provides true) { content() }
    }
}

class Option(val text: String, val icon: ImageVector, val danger: Boolean = false, val detail: String? = null, val onClick: () -> Unit)

@Composable
fun Menu(title: String?, options: List<Option>, onClose: () -> Unit) = Sheet(onClose, title) {
    for (o in options) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { onClose(); o.onClick() }.defaultMinSize(minHeight = 52.dp).padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(o.icon, null, Modifier.size(22.dp), tint = if (o.danger) C.fail else C.dim)
        Spacer(Modifier.width(16.dp))
        // The detail under the name: a long one would leave no room for the name beside it.
        Column(Modifier.weight(1f)) { T(o.text, 16.sp, if (o.danger) C.fail else C.text); if (o.detail != null) Dim(o.detail, lines = 2) }
    }
}

class Question(val title: String, val text: String, val yes: String, val danger: Boolean = false, val onYes: () -> Unit)

@Composable
fun Ask(q: Question, onClose: () -> Unit) = Dialog(onClose) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(C.high).padding(22.dp)) {
        T(q.title, 19.sp, bold = true); Gap(8.dp); Dim(q.text, size = 15.sp); Gap(20.dp)
        Press(q.yes, Modifier.fillMaxWidth(), if (q.danger) Look.DANGER else Look.MAIN) { onClose(); q.onYes() }
        Gap(8.dp)
        Press(tr("Cancelar"), Modifier.fillMaxWidth(), Look.PLAIN, onClick = onClose)
    }
}

@Composable
fun Field(value: String, hint: String, modifier: Modifier = Modifier, size: TextUnit = 16.sp, bold: Boolean = false, lines: Int = 1, number: Boolean = false, icon: ImageVector? = null, color: Color = C.card, secret: Boolean = false, onChange: (String) -> Unit) = Row(
    modifier.clip(RoundedCornerShape(14.dp)).background(color).padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = if (lines == 1) Alignment.CenterVertically else Alignment.Top,
) {
    if (icon != null) { Icon(icon, null, Modifier.size(20.dp), tint = C.dim); Spacer(Modifier.width(10.dp)) }
    Box(Modifier.weight(1f)) {
        if (value.isEmpty()) T(hint, size, C.faint, bold, lines = lines)
        BasicTextField(
            value, onChange, Modifier.fillMaxWidth(), textStyle = TextStyle(color = C.text, fontSize = size, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, lineHeight = size * 1.3f),
            singleLine = lines == 1, minLines = if (lines > 4) 2 else 1, maxLines = lines, cursorBrush = SolidColor(C.accent),
            // A password: hidden, with no capital put in front and nothing learnt by the keyboard.
            keyboardOptions = if (secret) KeyboardOptions(KeyboardCapitalization.None, keyboardType = KeyboardType.Password) else KeyboardOptions(KeyboardCapitalization.Sentences, keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text),
            visualTransformation = if (secret) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        )
    }
    if (icon == I.search && value.isNotEmpty()) Icon(I.close, tr("Borrar"), Modifier.size(20.dp).tap { onChange("") }, tint = C.dim)
}

@Composable
fun Line(text: String, detail: String? = null, value: String? = null, icon: ImageVector? = null, onClick: (() -> Unit)? = null, end: (@Composable () -> Unit)? = null) = Row(
    Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }.defaultMinSize(minHeight = 54.dp).padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically,
) {
    if (icon != null) { Icon(icon, null, Modifier.size(22.dp), tint = C.dim); Spacer(Modifier.width(14.dp)) }
    Column(Modifier.weight(1f)) { T(text, 16.sp); if (detail != null) Dim(detail) }
    if (value != null) T(value, 15.sp, C.dim, modifier = Modifier.padding(start = 8.dp), lines = 1)
    if (end != null) { Spacer(Modifier.width(8.dp)); end() }
    if (onClick != null && end == null) Icon(I.next, null, Modifier.padding(start = 4.dp).size(20.dp), tint = C.faint)
}

@Composable
fun Toggle(text: String, on: Boolean, detail: String? = null, onChange: (Boolean) -> Unit) = Line(text, detail, onClick = { onChange(!on) }) {
    Switch(on, onChange, colors = SwitchDefaults.colors(checkedThumbColor = C.onAccent, checkedTrackColor = C.accent, uncheckedThumbColor = C.dim, uncheckedTrackColor = C.high, uncheckedBorderColor = C.line))
}

/** "− 3 +" */
@Composable
fun Stepper(value: String, onLess: () -> Unit, onMore: () -> Unit, modifier: Modifier = Modifier) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    Round(I.minus, tr("Menos"), onLess)
    T(value, 17.sp, bold = true, modifier = Modifier.defaultMinSize(minWidth = 64.dp), align = TextAlign.Center, tab = true)
    Round(I.add, tr("Más"), onMore)
}
@Composable fun Round(icon: ImageVector, label: String, onClick: () -> Unit) = Box(Modifier.size(44.dp).clip(CircleShape).background(C.high).clickable(onClickLabel = label, role = Role.Button, onClick = onClick), Alignment.Center) { Icon(icon, label, Modifier.size(20.dp), tint = C.text) }

/** A number with its name below. */
@Composable
fun Fact(value: String, name: String, modifier: Modifier = Modifier, color: Color = C.text) = Column(modifier.padding(end = 6.dp)) { T(value, 18.sp, color, bold = true, lines = 1, tab = true); Dim(name, lines = if (' ' in name) 2 else 1, size = (13f * minOf(1f, 1.12f / LocalDensity.current.fontScale)).sp) }

@Composable
fun Nothing(icon: ImageVector, title: String, text: String, button: String? = null, onClick: () -> Unit = {}) = Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.size(72.dp).clip(CircleShape).background(C.soft), Alignment.Center) { Icon(icon, null, Modifier.size(32.dp), tint = C.accent) }
    Gap(16.dp); T(title, 18.sp, bold = true, align = TextAlign.Center); Gap(6.dp)
    T(text, 14.sp, C.dim, align = TextAlign.Center)
    if (button != null) { Gap(18.dp); Press(button, onClick = onClick) }
}

@Composable fun Badge(text: String, color: Color = C.accent, modifier: Modifier = Modifier) = Box(modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, color.copy(alpha = .5f), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp)) { T(text, 12.sp, color, bold = true, lines = 1) }

/** Something to touch inside a text: it starts where the text starts. */
@Composable
fun Link(text: String, icon: ImageVector? = null, onClick: () -> Unit) = Row(Modifier.tap(onClick = onClick).defaultMinSize(minHeight = 44.dp), verticalAlignment = Alignment.CenterVertically) {
    if (icon != null) { Icon(icon, null, Modifier.size(18.dp), tint = C.accent); Spacer(Modifier.width(8.dp)) }
    T(text, 14.sp, C.accent, bold = true)
}

/** What to do, in order. */
@Composable
fun Steps(l: List<String>) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { l.forEachIndexed { n, s -> Row { Bullet(n + 1); T(s, 16.sp, modifier = Modifier.padding(start = 12.dp, top = 2.dp)) } } }

/** A sheet to write a text. */
@Composable
fun WriteSheet(title: String, first: String, hint: String, lines: Int = 1, button: String = tr("Guardar"), secret: Boolean = false, onClose: () -> Unit, onSave: (String) -> Unit) = Sheet(onClose, title) {
    var text by remember { mutableStateOf(first) }
    Field(text, hint, Modifier.fillMaxWidth().imePadding(), lines = lines, color = C.high, secret = secret) { text = it }
    Gap(14.dp)
    Press(button, Modifier.fillMaxWidth()) { onClose(); onSave(text.trim()) }
}

/** One message at the bottom, with a way to undo. */
object Snack {
    class Message(val text: String, val action: String?, val good: Boolean, val onAction: () -> Unit)
    var now by mutableStateOf<Message?>(null)
    fun show(text: String, action: String? = null, good: Boolean = false, onAction: () -> Unit = {}) { now = Message(text, action, good, onAction) }
}

/** The five colours the app can wear, as circles: the chosen one carries a tick. */
@Composable
fun TintPick(modifier: Modifier = Modifier) {
    val now = tint()
    Row(modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        for (t in Tint.entries) Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { com.nutrigym.Store.change { it.copy(accent = t.id) } }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(t.accent).then(if (t == now) Modifier.border(3.dp, C.text, CircleShape) else Modifier), Alignment.Center) {
                if (t == now) Icon(I.check, null, Modifier.size(22.dp), tint = t.on)
            }
            Gap(6.dp); T(t.es, 13.sp, if (t == now) C.text else C.dim, lines = 1)
        }
    }
}
