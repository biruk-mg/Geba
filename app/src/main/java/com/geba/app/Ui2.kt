package com.geba.app

import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ---------- design kit: cobalt accent, white cards, green for money received ----------
internal val Accent: Color get() = if (dark) Color(0xFF2563EB) else Color(0xFF1D4ED8)
internal val OnAccent = Color.White
internal val AccentSoft: Color get() = if (dark) Color(0xFF16233F) else Color(0xFFEFF6FF)
internal val AccentSoftFg: Color get() = if (dark) Color(0xFF93C5FD) else Color(0xFF1E40AF)
internal val CardBg: Color get() = if (dark) Color(0xFF111A2B) else Color(0xFFFFFFFF)
internal val Outline: Color get() = if (dark) Color(0xFF243044) else Color(0xFFE2E8F0)
internal val Subtle: Color get() = if (dark) Color(0xFF1B2538) else Color(0xFFF1F5F9)
internal val BarSoft: Color get() = if (dark) Color(0xFF334155) else Color(0xFFCBD5E1)
internal val PaidBg: Color get() = if (dark) Color(0xFF0F3B2A) else Color(0xFFDCFCE7)
internal val PaidFg: Color get() = if (dark) Color(0xFF86EFAC) else Color(0xFF065F46)
internal val PaidIcon: Color get() = if (dark) Color(0xFF34D399) else Color(0xFF059669)
internal val TrialBg: Color get() = if (dark) Color(0xFF4A3410) else Color(0xFFFEF3C7)
internal val TrialFg: Color get() = if (dark) Color(0xFFFDE68A) else Color(0xFF78350F)

private val DAY_AM = arrayOf("እሁድ", "ሰኞ", "ማክሰኞ", "ረቡዕ", "ሐሙስ", "ዓርብ", "ቅዳሜ")
private val DAY_EN = arrayOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
private val DAY_EN_FULL = arrayOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

/** dow = Calendar.SUNDAY (1) .. Calendar.SATURDAY (7) */
internal fun dayName(dow: Int, full: Boolean = false): String = if (Lang.am) DAY_AM[dow - 1] else (if (full) DAY_EN_FULL else DAY_EN)[dow - 1]
internal fun hhmm(time: Long): String = SimpleDateFormat("HH:mm", Locale.US).format(Date(time))
internal fun planLabel(id: String, fallback: String): String = when (id) {
    "day" -> t("1 ቀን", "1 day"); "week" -> t("1 ሳምንት", "1 week"); "month" -> t("1 ወር", "1 month"); else -> fallback
}

@Composable
internal fun Panel(modifier: Modifier = Modifier, pad: Dp = 16.dp, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    var m = modifier.clip(shape).background(CardBg).border(1.dp, Outline, shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(pad), content = content)
}

@Composable
internal fun Pill(text: String, bg: Color, fg: Color, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    var m = modifier.clip(CircleShape).background(bg)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Box(m.padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text(text, color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** White pill with a thin border, for the small buttons in the header. */
@Composable
internal fun OutlinePill(text: String, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 44.dp).clip(CircleShape).background(CardBg).border(1.dp, Outline, CircleShape).clickable(onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center) { Text(text, color = Fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
}

@Composable
internal fun RoundIconButton(text: String, bg: Color = CardBg, fg: Color = Fg, bordered: Boolean = true, onClick: () -> Unit) {
    var m = Modifier.size(44.dp).clip(CircleShape).background(bg)
    if (bordered) m = m.border(1.dp, Outline, CircleShape)
    Box(m.clickable(onClick = onClick), contentAlignment = Alignment.Center) { Text(text, color = fg, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
}

@Composable
internal fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(modifier.heightIn(min = 60.dp).clip(RoundedCornerShape(16.dp)).background(if (enabled) Accent else Accent.copy(alpha = 0.4f))
        .clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, color = OnAccent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun SoftButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(Subtle).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, color = Fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
internal fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Subtle).padding(4.dp)) {
        options.forEachIndexed { i, o ->
            val sel = i == selected
            Box(Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(11.dp)).background(if (sel) Accent else Color.Transparent).clickable { onSelect(i) },
                contentAlignment = Alignment.Center) {
                Text(o, color = if (sel) OnAccent else Dim, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun TopBar(title: String, onBack: () -> Unit, extra: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RoundIconButton("←", onClick = onBack)
        Spacer(Modifier.width(14.dp))
        Text(title, color = Fg, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
        extra()
    }
}

/** One payment: green check, name, "Passenger 3 · 09:09", amount and a "paid" pill. */
@Composable
internal fun PaidRow(title: String, sub: String, amount: String, pill: String, modifier: Modifier = Modifier, mark: String = "✓") {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardBg).border(1.dp, Outline, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(PaidBg), contentAlignment = Alignment.Center) {
                Text(mark, color = PaidIcon, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = Fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sub, color = Dim, fontSize = 14.sp, maxLines = 1)
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(amount, color = PaidFg, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, softWrap = false)
            Spacer(Modifier.height(2.dp))
            Box(Modifier.clip(CircleShape).background(PaidBg).padding(horizontal = 10.dp, vertical = 2.dp)) { Text(pill, color = PaidFg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
internal fun MiniRing(progress: Float, ringSize: Dp, label: String, track: Color, arc: Color, textColor: Color) {
    val p by animateFloatAsState(targetValue = progress, animationSpec = tween(900), label = "ring")
    Box(Modifier.size(ringSize), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = ringSize.toPx() * 0.13f
            val box = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(color = track, startAngle = -90f, sweepAngle = 360f, useCenter = false, topLeft = Offset(stroke / 2, stroke / 2), size = box, style = Stroke(width = stroke, cap = StrokeCap.Round))
            if (p > 0f) drawArc(color = arc, startAngle = -90f, sweepAngle = 360f * p, useCenter = false, topLeft = Offset(stroke / 2, stroke / 2), size = box, style = Stroke(width = stroke, cap = StrokeCap.Round))
        }
        Text(label, color = textColor, fontSize = (ringSize.value * 0.26f).sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
internal fun EqubCard(e: EqubState, period: String, onClick: () -> Unit) {
    Panel(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MiniRing(e.progress, 96.dp, if (e.done) "✓" else (e.progress * 100).toInt().toString() + "%", Subtle, Accent, Fg)
            Spacer(Modifier.width(16.dp))
            Column {
                Text(t("ዕቁብ", "Equb") + " · " + Equb.periodName(period), color = Dim, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("${Stats.money(e.sum)} / ${Stats.money(e.target.toDouble())} ${cur()}", color = Fg, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                if (e.done) Text(t("ተሞልቷል! ✓", "Complete! ✓"), color = PaidFg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                else Text(t("ቀሪ ${Stats.money(e.left)} ብር", "${Stats.money(e.left)} birr to go"), color = Fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(t("${e.daysLeft} ቀን ቀርቷል", "${e.daysLeft} days left"), color = Dim, fontSize = 14.sp)
            }
        }
    }
}

@Composable
internal fun BarChart(values: List<Double>, labels: List<String>, highlight: Int) {
    val max = (values.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
    Row(Modifier.fillMaxWidth().height(120.dp), verticalAlignment = Alignment.Bottom) {
        values.forEachIndexed { i, v ->
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
                Box(Modifier.padding(horizontal = 1.5.dp).fillMaxWidth().fillMaxHeight((v / max).toFloat().coerceIn(0.03f, 1f))
                    .background(if (i == highlight) Accent else BarSoft, RoundedCornerShape(4.dp)))
            }
        }
    }
    Spacer(Modifier.height(4.dp))
    Row(Modifier.fillMaxWidth()) {
        labels.forEach { Text(it, Modifier.weight(1f), color = Dim, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1) }
    }
}

@Composable
internal fun StatCard(label: String, value: String, modifier: Modifier) {
    Panel(modifier) { Text(label, color = Dim, fontSize = 14.sp, fontWeight = FontWeight.SemiBold); Spacer(Modifier.height(2.dp)); Text(value, color = Fg, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, softWrap = false) }
}

@Composable
fun ReportScreen(app: GebaApp, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var tab by remember { mutableStateOf(1) } // 0 today, 1 week, 2 month
    val now = System.currentTimeMillis()
    val ws = app.goal.weekStart
    val period = when (tab) { 0 -> "day"; 1 -> "week"; else -> "month" }
    val start = Stats.periodStart(period, ws, now)
    val end = Stats.periodEnd(period, start)
    val days = app.store.days()
    val sum = Stats.sum(days, start, end)
    val pStart = Stats.periodStart(period, ws, start - 1)
    val prev = Stats.sum(days, pStart, Stats.periodEnd(period, pStart))
    val series = Stats.series(days, start, end)
    val labels = ArrayList<String>()
    run {
        val c = Calendar.getInstance(); c.timeInMillis = start
        for (i in series.indices) {
            labels.add(if (tab == 1) dayName(c.get(Calendar.DAY_OF_WEEK)) else if (i == 0 || (i + 1) % 5 == 0) (i + 1).toString() else "")
            c.add(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val todayIdx = Stats.daysIn(start, Stats.startOfDay(now))
    val title = when (tab) { 0 -> t("ዛሬ", "Today"); 1 -> t("በዚህ ሳምንት", "This week"); else -> t("በዚህ ወር", "This month") }
    val prevName = when (tab) { 0 -> t("ከትናንት", "vs yesterday"); 1 -> t("ከባለፈው ሳምንት", "vs last week"); else -> t("ከባለፈው ወር", "vs last month") }
    val eq = Equb.state(app.store, app.goal)
    Column(Modifier.fillMaxSize().background(Bg).padding(horizontal = 20.dp, vertical = 16.dp).statusBarsPadding().verticalScroll(rememberScrollState())) {
        TopBar(t("ሪፖርት", "Report"), onBack)
        Spacer(Modifier.height(16.dp))
        Segmented(listOf(t("ዛሬ", "Today"), t("ሳምንት", "Week"), t("ወር", "Month")), tab) { tab = it }
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Accent).padding(20.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column {
                    Text(title, color = OnAccent.copy(alpha = 0.9f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("${Stats.money(sum.total)} ${cur()}", color = OnAccent, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, softWrap = false)
                }
                RoundIconButton("🔊", bg = OnAccent.copy(alpha = 0.15f), fg = OnAccent, bordered = false) {
                    app.speaker.speakLocalized(
                        "$title: ${AmharicNumber.words(sum.trips.toLong())} ጉዞ፣ ${AmharicNumber.words(sum.seats.toLong())} ተሳፋሪ፣ ${AmharicNumber.birr(sum.total)}",
                        "$title: ${sum.trips} trips, ${sum.seats} passengers, ${Stats.money(sum.total)} birr")
                }
            }
            if (prev.total > 0) {
                val pct = ((sum.total - prev.total) / prev.total * 100).toInt()
                Spacer(Modifier.height(12.dp))
                Pill((if (pct >= 0) "▲ " else "▼ ") + kotlin.math.abs(pct) + "% " + prevName, OnAccent.copy(alpha = 0.15f), OnAccent)
            }
        }
        if (eq != null) { Spacer(Modifier.height(12.dp)); EqubCard(eq, app.goal.period) {} }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(t("ጉዞዎች", "Trips"), "${sum.trips}", Modifier.weight(1f))
            StatCard(t("ተሳፋሪዎች", "Passengers"), "${sum.seats}", Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(t("አማካይ በጉዞ", "Avg per trip"), if (sum.trips > 0) Stats.money(Math.round(sum.total / sum.trips).toDouble()) else "—", Modifier.weight(1f))
            if (tab == 0) StatCard(t("አማካይ በተሳፋሪ", "Avg per passenger"), if (sum.seats > 0) Stats.money(Math.round(sum.total / sum.seats).toDouble()) else "—", Modifier.weight(1f))
            else StatCard(t("ምርጥ ቀን", "Best day"), if (sum.bestDay > 0) Stats.money(sum.bestDay) else "—", Modifier.weight(1f))
        }
        if (tab != 0) {
            Spacer(Modifier.height(12.dp))
            Panel(Modifier.fillMaxWidth()) {
                Text(t("በየቀኑ", "Day by day"), color = Dim, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                BarChart(series, labels, todayIdx)
                if (sum.activeDays > 0) {
                    Spacer(Modifier.height(10.dp))
                    Text(t("አማካይ በስራ ቀን: ", "Average per working day: ") + Stats.money(Math.round(sum.total / sum.activeDays).toDouble()) + " " + cur(), color = Dim, fontSize = 14.sp)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SettingsSection(title: String, hint: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Panel(Modifier.fillMaxWidth()) {
        Text(title, color = Fg, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        if (hint != null) { Spacer(Modifier.height(2.dp)); Text(hint, color = Dim, fontSize = 14.sp) }
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
fun SettingsScreen(app: GebaApp, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    val g = app.goal
    var amount by remember { mutableStateOf(if (g.amount > 0) g.amount.toString() else "") }
    var period by remember { mutableStateOf(g.period) }
    var ws by remember { mutableStateOf(g.weekStart) }
    var notify by remember { mutableStateOf(g.notify) }
    var saved by remember { mutableStateOf(false) }
    val order = listOf(Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY, Calendar.SUNDAY)
    Column(Modifier.fillMaxSize().background(Bg).padding(horizontal = 20.dp, vertical = 16.dp).statusBarsPadding().verticalScroll(rememberScrollState())) {
        TopBar(t("ቅንብር", "Settings"), onBack)
        Spacer(Modifier.height(16.dp))

        SettingsSection(t("ቋንቋ እና ድምፅ", "Language and voice")) {
            Segmented(listOf("አማርኛ", "English"), if (Lang.am) 0 else 1) { Lang.set(it == 0) }
            Spacer(Modifier.height(12.dp))
            if (app.speaker.amharic) Text(t("የአማርኛ ድምፅ ተጭኗል ✓", "Amharic voice is installed ✓"), color = PaidFg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            else {
                Text(t("በዚህ ስልክ የአማርኛ ድምፅ የለም፤ በእንግሊዝኛ ይናገራል።", "This phone has no Amharic voice, so Geba speaks English."), color = Dim, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                SoftButton(t("የአማርኛ ድምፅ ጫን", "Install Amharic voice"), Modifier.fillMaxWidth()) { runCatching { ctx.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) } }
            }
            Spacer(Modifier.height(8.dp))
            SoftButton(t("ድምፁን ሞክር 🔊", "Test the voice 🔊"), Modifier.fillMaxWidth()) { app.speaker.payment("Test", 20.0) }
        }

        Spacer(Modifier.height(12.dp))
        SettingsSection(t("ዕቁብ / ግብ", "Equb / goal"), t("ለምሳሌ በሳምንት 5000 ብር ዕቁብ። ክፍያ ሲገባ ክቡ ይሞላል።", "For example an equb of 5,000 birr a week. The ring fills as payments arrive.")) {
            OutlinedTextField(value = amount, onValueChange = { amount = it.filter { c -> c.isDigit() }.take(9); saved = false }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp), label = { Text(t("መጠን (ብር)", "Amount (birr)")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Fg, unfocusedTextColor = Fg, focusedBorderColor = Accent, unfocusedBorderColor = Outline))
            Spacer(Modifier.height(12.dp))
            Segmented(listOf(t("ዕለታዊ", "Daily"), t("ሳምንታዊ", "Weekly"), t("ወርሃዊ", "Monthly")), when (period) { "day" -> 0; "week" -> 1; else -> 2 }) {
                period = when (it) { 0 -> "day"; 1 -> "week"; else -> "month" }; saved = false
            }
            if (period == "week") {
                Spacer(Modifier.height(8.dp))
                SoftButton(t("ሳምንቱ የሚጀምረው: ", "Week starts on: ") + dayName(ws, full = true) + "  ›", Modifier.fillMaxWidth()) { ws = order[(order.indexOf(ws) + 1) % 7]; saved = false }
            }
            Spacer(Modifier.height(12.dp))
            PrimaryButton(if (saved) t("ተቀምጧል ✓", "Saved ✓") else t("አስቀምጥ", "Save"), Modifier.fillMaxWidth()) {
                g.amount = amount.toLongOrNull() ?: 0L; g.period = period; g.weekStart = ws; g.doneKey = null; saved = true
            }
            if (g.amount > 0) { Spacer(Modifier.height(8.dp)); SoftButton(t("ዕቁቡን አጥፋ", "Remove the goal"), Modifier.fillMaxWidth()) { g.amount = 0; amount = ""; saved = false } }
        }

        Spacer(Modifier.height(12.dp))
        SettingsSection(t("ሪፖርት ማሳወቂያ", "Report notifications"), t("በሳምንቱ እና በወሩ የመጨረሻ ቀን ምሽት ላይ ሪፖርት ይላካል።", "A report arrives on the evening of the last day of the week and of the month.")) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (notify) t("በርቷል", "On") else t("ጠፍቷል", "Off"), color = Fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Switch(checked = notify, onCheckedChange = { notify = it; g.notify = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = Accent, checkedThumbColor = Color.White))
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun CheckScreen(snap: Snapshot, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var q by remember { mutableStateOf("") }
    val since = System.currentTimeMillis() - 36L * 3600_000
    val recent = snap.payments.filter { it.time >= since }.asReversed()
    val query = q.trim()
    val found = if (query.isEmpty()) recent.take(15) else recent.filter {
        if (query.all { c -> c.isDigit() || c == '.' }) fmt(it.amount).startsWith(query) else it.name.contains(query, ignoreCase = true)
    }
    Column(Modifier.fillMaxSize().background(Bg).padding(horizontal = 20.dp, vertical = 16.dp).statusBarsPadding().verticalScroll(rememberScrollState())) {
        TopBar(t("ክፍያ ፈልግ", "Check a payment"), onBack)
        Spacer(Modifier.height(12.dp))
        Text(t("ተሳፋሪው ከፍያለሁ ካለ፣ መጠኑን ወይም ስሙን ይጻፉ።", "If a passenger says he paid, type the amount or the name."), color = Dim, fontSize = 15.sp)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(value = q, onValueChange = { q = it.take(30) }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
            label = { Text(t("መጠን ወይም ስም", "Amount or name")) },
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Fg, unfocusedTextColor = Fg, focusedBorderColor = Accent, unfocusedBorderColor = Outline))
        Spacer(Modifier.height(16.dp))
        if (query.isNotEmpty() && found.isEmpty()) {
            Panel(Modifier.fillMaxWidth()) {
                Text(t("ምንም አልተገኘም", "Nothing found"), color = Fg, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(4.dp))
                Text(t("ይህ ክፍያ ወደዚህ ስልክ አልደረሰም። ትንሽ ይጠብቁ፤ መልዕክቱ ሊዘገይ ይችላል።", "This payment has not reached this phone. Wait a moment: the message can arrive late."), color = Dim, fontSize = 15.sp)
            }
        }
        found.forEach {
            PaidRow(it.name, t("ጉዞ ${it.trip} · ${hhmm(it.time)}", "Trip ${it.trip} · ${hhmm(it.time)}"), "${fmt(it.amount)} ${cur()}", t("ተገኝቷል", "Found"), Modifier.padding(bottom = 10.dp))
        }
    }
}
