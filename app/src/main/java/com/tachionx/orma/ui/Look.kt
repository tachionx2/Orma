package com.tachionx.orma.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tachionx.orma.R
import com.tachionx.orma.data.Store
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

fun tr(it: String, en: String) = if (Store.s.lang == "it") it else en

object Fmt {
    val loc: Locale get() = if (Store.s.lang == "it") Locale.ITALY else Locale.UK
    fun n(x: Double, d: Int = 0): String { val q = Math.round(x * Math.pow(10.0, d.toDouble())) / Math.pow(10.0, d.toDouble()); return NumberFormat.getNumberInstance(loc).apply { minimumFractionDigits = d; maximumFractionDigits = d }.format(if (q == 0.0) 0.0 else q) }
    fun eur(c: Long) = (if (c < 0) "−" else "") + "€\u00A0" + n(abs(c) / 100.0, if (c % 100 == 0L) 0 else 2)
    fun eur0(c: Double) = eur(Math.round(c / 100) * 100)
    fun plain(x: Double) = (if (x == Math.floor(x)) x.toLong().toString() else String.format(Locale.US, "%.2f", x).trimEnd('0')).let { if (Store.s.lang == "it") it.replace('.', ',') else it }
    fun money(x: Double) = Math.round(x * 100).let { c -> (if (c < 0) "-" else "") + abs(c) / 100 + if (c % 100 == 0L) "" else (if (Store.s.lang == "it") "," else ".") + "%02d".format(abs(c) % 100) }
    fun dur(ms: Long): String { val m = (ms + 500) / 60000; return if (m < 60) "$m min" else "${m / 60}h" + if (m % 60 == 0L) "" else " ${"%02d".format(m % 60)}m" }
    fun watch(ms: Long): String { val s = maxOf(0L, ms) / 1000; return (if (s >= 3600) "${s / 3600}:%02d" else "%d").format(s / 60 % 60) + ":%02d".format(s % 60) }
    fun hour(t: Long): String = java.time.Instant.ofEpochMilli(t).atZone(Store.zone).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
    fun parse(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()
}

class Pal(val dark: Boolean, val bg: Color, val ink: Color, val dim: Color, val line: Color, val soft: Color, val money: Color, val food: Color, val move: Color, val time: Color,
    /** Where each section colour drifts to on its large fields and bars: a near hue, never another section. */
    val money2: Color, val food2: Color, val move2: Color, val time2: Color)
private val Light = Pal(false, Color.White, Color(0xFF141413), Color(0xFF62615D), Color(0xFFE6E5E1), Color(0xFFF4F3F0), Color(0xFF2463FF), Color(0xFFEE2A5B), Color(0xFF06876F), Color(0xFF8A3CF0),
    Color(0xFF6B4DFF), Color(0xFFF4632A), Color(0xFF10A3B8), Color(0xFFEC4690))
private val Dark = Pal(true, Color(0xFF111110), Color(0xFFF4F3F0), Color(0xFFA5A39C), Color(0xFF2C2B29), Color(0xFF1D1C1B), Color(0xFF1E52D6), Color(0xFFC82450), Color(0xFF05705C), Color(0xFF7231C9),
    Color(0xFF5A40D9), Color(0xFFCC5222), Color(0xFF0C8798), Color(0xFFC43A78))
val taskColors = listOf(Color(0xFFFF6A45), Color(0xFFF2B01E), Color(0xFF2FB784), Color(0xFF4C8DFF), Color(0xFFFF7FBF), Color(0xFFA98BFF), Color(0xFF25BFC4), Color(0xFFC99767))
fun taskColor(id: String) = taskColors[(Store.task(id)?.color ?: 0).mod(8)]
val LocalPal = staticCompositionLocalOf { Light }
private fun Pal.next(c: Color) = when (c) { money -> money2; food -> food2; move -> move2; time -> time2; else -> c }
/** A large coloured field: the section colour drifting to its near hue, with a soft light falling from the top right. */
@Composable fun Modifier.field(c: Color): Modifier { val p = pal; val to = p.next(c); val light = if (p.dark) .10f else .20f
    return drawBehind { drawRect(Brush.linearGradient(listOf(c, to), Offset.Zero, Offset(size.width, size.height)))
        drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = light), Color.Transparent), Offset(size.width * .92f, 0f), size.width * .85f)) } }
/** The same drift left to right, for thin bars. */
@Composable @ReadOnlyComposable fun streak(c: Color): Brush = pal.next(c).let { if (it == c) SolidColor(c) else Brush.horizontalGradient(listOf(c, it)) }
val pal: Pal @Composable @ReadOnlyComposable get() = LocalPal.current
val Grotesk = FontFamily(Font(R.font.grotesk_400, FontWeight.Normal), Font(R.font.grotesk_500, FontWeight.Medium), Font(R.font.grotesk_600, FontWeight.SemiBold), Font(R.font.grotesk_700, FontWeight.Bold))

@Composable fun Look(content: @Composable () -> Unit) {
    val dark = when (Store.s.theme) { "light" -> false; "dark" -> true; else -> isSystemInDarkTheme() }
    val p = if (dark) Dark else Light
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val cs = base.copy(primary = p.ink, onPrimary = p.bg, background = p.bg, onBackground = p.ink, surface = p.bg, onSurface = p.ink, onSurfaceVariant = p.dim, surfaceVariant = p.soft, surfaceContainerLow = p.bg, surfaceContainerHigh = p.bg, surfaceContainerHighest = p.soft, secondaryContainer = p.soft, onSecondaryContainer = p.ink, outline = p.dim, outlineVariant = p.line, primaryContainer = p.ink, onPrimaryContainer = p.bg)
    val t = Typography().run { fun TextStyle.g() = copy(fontFamily = Grotesk)
            copy(bodyLarge = bodyLarge.g(), bodyMedium = bodyMedium.g(), bodySmall = bodySmall.g(), labelLarge = labelLarge.g(), labelMedium = labelMedium.g(), labelSmall = labelSmall.g(), titleLarge = titleLarge.g(), titleMedium = titleMedium.g(), titleSmall = titleSmall.g(), headlineLarge = headlineLarge.g(), headlineMedium = headlineMedium.g(), headlineSmall = headlineSmall.g()) }
    CompositionLocalProvider(LocalPal provides p) { MaterialTheme(colorScheme = cs, typography = t) { CompositionLocalProvider(LocalContentColor provides p.ink, LocalTextStyle provides TextStyle(fontFamily = Grotesk, fontSize = 16.sp, lineHeight = 22.sp), content = content) } }
}

/** Pickers speak the language chosen in the app, whatever the phone's is. */
@Composable fun InLang(content: @Composable () -> Unit) {
    val c = androidx.compose.ui.platform.LocalContext.current; val k = androidx.compose.ui.platform.LocalConfiguration.current; val loc = Fmt.loc
    val cfg = remember(k, loc) { android.content.res.Configuration(k).apply { setLocale(loc) } }
    val ctx = remember(c, cfg) { android.view.ContextThemeWrapper(c, 0).apply { applyOverrideConfiguration(cfg) } }
    CompositionLocalProvider(androidx.compose.ui.platform.LocalContext provides ctx, androidx.compose.ui.platform.LocalConfiguration provides cfg, content = content)
}
@Composable fun T(s: String, m: Modifier = Modifier, size: Int = 16, w: FontWeight = FontWeight.Normal, c: Color = Color.Unspecified, lines: Int = Int.MAX_VALUE, align: TextAlign? = null) =
    Text(s, m, color = c, fontSize = size.sp, fontWeight = w, maxLines = lines, overflow = TextOverflow.Ellipsis, textAlign = align, lineHeight = (size * 1.35).sp)
/** Little room: a narrow phone or large text. */
/** A phone held sideways: wide and low. Tablets and upright phones keep the usual layout. */
val wide: Boolean @Composable @ReadOnlyComposable get() = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp && it.screenHeightDp < 520 }
val tight: Boolean @Composable @ReadOnlyComposable get() = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp / it.fontScale < 330 }
@Composable fun Dim(s: String, m: Modifier = Modifier) = T(s, m, 14, c = pal.dim)
@Composable fun Head(s: String, m: Modifier = Modifier, top: Int = 28) = T(s, m.padding(top = top.dp, bottom = 8.dp), 20, FontWeight.Bold)
@Composable fun Rule() = Box(Modifier.fillMaxWidth().height(1.dp).background(pal.line))

@Composable fun IconBtn(i: ImageVector, label: String, m: Modifier = Modifier, tint: Color = LocalContentColor.current, on: () -> Unit) =
    Box(m.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = on), Alignment.Center) { Icon(i, label, Modifier.size(24.dp), tint) }

@Composable fun Btn(s: String, m: Modifier = Modifier, soft: Boolean = false, bg: Color? = null, fg: Color? = null, on: () -> Unit) =
    Box(m.heightIn(min = 50.dp).clip(RoundedCornerShape(15.dp)).background(bg ?: if (soft) pal.soft else pal.ink).clickable(role = Role.Button, onClick = on).padding(horizontal = 18.dp, vertical = 8.dp), Alignment.Center) { T(s, size = 16, w = FontWeight.SemiBold, c = fg ?: if (soft) pal.ink else pal.bg, align = TextAlign.Center) }

@Composable fun Chip(s: String, on: Boolean = false, icon: ImageVector? = null, go: () -> Unit) =
    Row(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).background(if (on) pal.ink else pal.soft).clickable(role = Role.Button, onClick = go).padding(horizontal = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (icon != null) Icon(icon, null, Modifier.size(18.dp), if (on) pal.bg else pal.ink); T(s, size = 14, w = FontWeight.Medium, c = if (on) pal.bg else pal.ink, lines = 1)
    }

/** Segmented choice. On a colour field it is white on a veil. */
@Composable fun Seg(o: List<String>, i: Int, m: Modifier = Modifier, field: Boolean = true, on: (Int) -> Unit) =
    Row(m.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(if (field) Color.White.copy(.15f) else pal.soft).padding(3.dp)) {
        o.forEachIndexed { k, s -> Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(10.dp)).background(if (k == i) (if (field) Color.White else pal.ink) else Color.Transparent).clickable(role = Role.Tab) { on(k) }, Alignment.Center) { T(s, size = 14, w = FontWeight.Medium, c = if (k == i) (if (field) Color(0xFF141413) else pal.bg) else if (field) Color.White else pal.ink, lines = 1) } }
    }

@Composable fun Num(key: Any, v: Double, suffix: String, label: String, width: Dp = 96.dp, blankZero: Boolean = false, money: Boolean = false, on: (Double) -> Unit) {
    var s by remember(key) { mutableStateOf(if (blankZero && v == 0.0) "" else if (money) Fmt.money(v) else Fmt.plain(v)) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        BasicTextField(s, { x -> if (x.length < 14) { s = x; if (x.isBlank() && blankZero) on(0.0) else Fmt.parse(x)?.let(on) } }, Modifier.width(width).semantics { contentDescription = label }, singleLine = true, textStyle = LocalTextStyle.current.copy(color = pal.ink, textAlign = TextAlign.End), cursorBrush = SolidColor(pal.ink),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), decorationBox = { f -> Box(Modifier.height(46.dp).clip(RoundedCornerShape(11.dp)).background(pal.soft).padding(horizontal = 12.dp), Alignment.CenterEnd) { f() } })
        if (suffix.isNotEmpty()) T(suffix)
    }
}
@Composable fun Input(v: String, hint: String, m: Modifier = Modifier, on: (String) -> Unit) =
    BasicTextField(v, on, m.semantics { contentDescription = hint }, singleLine = true, textStyle = LocalTextStyle.current.copy(color = pal.ink), cursorBrush = SolidColor(pal.ink), decorationBox = { f -> Box(Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(13.dp)).background(pal.soft).padding(horizontal = 14.dp), Alignment.CenterStart) { if (v.isEmpty()) T(hint, c = pal.dim, lines = 1); f() } })

@Composable fun Field(l: String, hint: String = "", c: @Composable () -> Unit) { Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(l); if (hint.isNotEmpty()) Dim(hint) }; c() }; Rule() }
@Composable fun Toggle(l: String, v: Boolean, hint: String = "", on: (Boolean) -> Unit) = Field(l, hint) { Switch(v, on, colors = SwitchDefaults.colors(checkedTrackColor = pal.move, checkedThumbColor = Color.White, uncheckedTrackColor = pal.soft)) }

/** Name, value and a bar; [zone] marks the advised range. */
@Composable fun Meter(n: String, v: String, part: Double, c: Color, zone: ClosedFloatingPointRange<Float>? = null) = Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { T(n, Modifier.weight(1f)); Dim(v) }
    Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(pal.soft)) {
        if (zone != null) Row(Modifier.fillMaxSize()) { if (zone.start > 0f) Spacer(Modifier.weight(zone.start)); Box(Modifier.weight(zone.endInclusive - zone.start).fillMaxHeight().background(pal.dim.copy(.35f))); if (zone.endInclusive < 1f) Spacer(Modifier.weight(1f - zone.endInclusive)) }
        Box(Modifier.fillMaxWidth(part.coerceIn(0.0, 1.0).toFloat()).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(streak(c)))
    }
}

val catIcons: Map<String, ImageVector> = linkedMapOf("cart" to Icons.Filled.ShoppingCart, "restaurant" to Icons.Filled.Restaurant, "fuel" to Icons.Filled.LocalGasStation, "bus" to Icons.Filled.DirectionsBus, "car" to Icons.Filled.DirectionsCar, "pharmacy" to Icons.Filled.LocalPharmacy, "tools" to Icons.Filled.Build, "clothes" to Icons.Filled.Checkroom, "child" to Icons.Filled.ChildCare, "pets" to Icons.Filled.Pets, "gift" to Icons.Filled.CardGiftcard, "person" to Icons.Filled.Person, "home" to Icons.Filled.Home, "bulb" to Icons.Filled.Lightbulb, "subscriptions" to Icons.Filled.Subscriptions, "shield" to Icons.Filled.Shield, "more" to Icons.Filled.MoreHoriz,
    "plane" to Icons.Filled.Flight, "music" to Icons.Filled.MusicNote, "book" to Icons.Filled.MenuBook, "sport" to Icons.Filled.FitnessCenter, "phone" to Icons.Filled.Smartphone, "work" to Icons.Filled.Work, "heart" to Icons.Filled.Favorite, "savings" to Icons.Filled.Savings, "garden" to Icons.Filled.Yard)
fun catIcon(id: String) = if (id == "entrata") Icons.Filled.Savings else catIcons[Store.cats.firstOrNull { it.id == id }?.icon] ?: Icons.Filled.MoreHoriz
