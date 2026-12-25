package com.tachionx.orma.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tachionx.orma.core.Bucket
import com.tachionx.orma.core.Range
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DayStyle
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

fun axis(r: Range, i: Int, b: Bucket): String = when (r) {
    Range.DAY -> if (b.hour % 6 == 0) b.hour.toString() else ""
    Range.WEEK -> b.a.dayOfWeek.getDisplayName(DayStyle.NARROW, Fmt.loc).uppercase()
    Range.MONTH -> if (i % 7 == 0) b.a.dayOfMonth.toString() else ""
    Range.QUARTER -> if (i % 3 == 0) "${b.a.dayOfMonth}/${b.a.monthValue}" else ""
    Range.YEAR -> b.a.month.getDisplayName(DayStyle.NARROW_STANDALONE, Fmt.loc).uppercase()
}
fun full(r: Range, b: Bucket): String = when (r) {
    Range.DAY -> "${b.hour}–${b.hour + 3}"
    Range.WEEK, Range.MONTH -> com.tachionx.orma.core.Txt.cap(b.a.format(DateTimeFormatter.ofPattern("EEE d MMM", Fmt.loc)))
    Range.QUARTER -> tr("sett. del ", "week of ") + b.a.format(DateTimeFormatter.ofPattern("d MMM", Fmt.loc))
    Range.YEAR -> com.tachionx.orma.core.Txt.cap(b.a.month.getDisplayName(DayStyle.FULL_STANDALONE, Fmt.loc))
}

/** White bars on the colour field; the dashed line is the target; tap a bar to read it. */
@Composable fun Bars(r: Range, b: List<Bucket>, v: List<Double>, goal: Double, sel: Int, more: Boolean, fmt: (Double) -> String, onSel: (Int) -> Unit) {
    val tm = rememberTextMeasurer(); val st = TextStyle(fontFamily = Grotesk, fontSize = 12.sp, color = Color.White)
    val say = b.indices.filter { v[it] != 0.0 }.joinToString(", ") { full(r, b[it]) + " " + fmt(v[it]) }
    // a little lower on shorter screens, so what sits under the chart shows without scrolling
    val tall = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.let { if (it >= 880) 164 else if (it >= 760) 148 else if (it >= 520) 132 else 108 }
    Canvas(Modifier.fillMaxWidth().height(tall.dp).semantics { contentDescription = say }.pointerInput(b.size, sel) { detectTapGestures { p -> val i = (p.x / size.width * b.size).toInt().coerceIn(0, b.size - 1); onSel(if (i == sel) -1 else i) } }) {
        val top = 24.dp.toPx(); val bot = 24.dp.toPx(); val w = size.width / b.size; val bw = min(28.dp.toPx(), w * .68f)
        val mx = max(max(goal, v.maxOrNull() ?: 0.0), 1.0); val mn = min(0.0, v.minOrNull() ?: 0.0)
        fun y(q: Double) = top + ((mx - q) / (mx - mn)).toFloat() * (size.height - top - bot)
        v.forEachIndexed { i, q ->
            val h = max(if (q != 0.0) 3.dp.toPx() else 1.5.dp.toPx(), abs(y(q) - y(0.0))); val a = if (sel >= 0) (if (sel == i) 1f else .35f) else if (goal > 0 && q > goal && more) 1f else .78f
            val y0 = if (q < 0) y(0.0) else y(0.0) - h
            drawRoundRect(Brush.verticalGradient(listOf(Color.White, Color.White.copy(alpha = .74f)), y0, y0 + max(h, 1f)), Offset(i * w + (w - bw) / 2, y0), Size(bw, h), CornerRadius(min(min(8.dp.toPx(), bw / 2), h / 2)), alpha = a)
            val s = axis(r, i, b[i]); if (s.isNotEmpty()) { val t = tm.measure(s, st); drawText(t, topLeft = Offset((i * w + w / 2 - t.size.width / 2).coerceIn(0f, size.width - t.size.width), size.height - t.size.height)) }
        }
        if (goal > 0 && mn == 0.0) {
            drawLine(Color.White, Offset(0f, y(goal)), Offset(size.width, y(goal)), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())))
            val t = tm.measure(fmt(goal), st.copy(fontWeight = FontWeight.SemiBold)); drawText(t, topLeft = Offset(size.width - t.size.width, y(goal) - t.size.height - 2.dp.toPx()))
        }
    }
}
