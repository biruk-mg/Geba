package com.geba.app

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

private val DAY_AM = arrayOf("እሁድ", "ሰኞ", "ማክሰኞ", "ረቡዕ", "ሐሙስ", "ዓርብ", "ቅዳሜ")
private val DAY_EN = arrayOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
private val DAY_EN_FULL = arrayOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

/** dow = Calendar.SUNDAY (1) .. Calendar.SATURDAY (7) */
internal fun dayName(dow: Int, full: Boolean = false): String = if (Lang.am) DAY_AM[dow - 1] else (if (full) DAY_EN_FULL else DAY_EN)[dow - 1]
internal fun hhmm(time: Long): String = SimpleDateFormat("HH:mm", Locale.US).format(Date(time))
internal val ringColor: Color get() = if (dark) Green else Color(0xFF0A8F45)
internal fun planLabel(id: String, fallback: String): String = when (id) {
    "day" -> t("1 ቀን", "1 day"); "week" -> t("1 ሳምንት", "1 week"); "month" -> t("1 ወር", "1 month"); else -> fallback
}

@Composable
internal fun Tile(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.background(Surf1, RoundedCornerShape(20.dp)).padding(16.dp), content = content)
}

/** Green bento card: Amharic on top, English at the bottom. */
@Composable
internal fun PassengerTile(n: Int, p: Payment, modifier: Modifier) {
    Column(modifier.background(CardG, RoundedCornerShape(20.dp)).padding(14.dp)) {
        Text("ተሳፋሪ $n · ተከፍሏል ✓", color = CardGFg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Spacer(Modifier.height(6.dp))
        Text("${fmt(p.amount)} ብር", color = CardGFg, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, softWrap = false)
        Text(p.name, color = CardGFg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        Text("Passenger $n · Paid · ${hhmm(p.time)}", color = CardGFg.copy(alpha = 0.7f), fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
internal fun TripTile(n: Int, seats: Int, total: Double, last: Long, modifier: Modifier) {
    Column(modifier.background(CardG, RoundedCornerShape(20.dp)).padding(14.dp)) {
        Text("ጉዞ $n · $seats ከፍለዋል", color = CardGFg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Spacer(Modifier.height(6.dp))
        Text("${fmt(total)} ብር", color = CardGFg, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, softWrap = false)
        Spacer(Modifier.height(8.dp))
        Text("Trip $n · $seats paid · ${hhmm(last)}", color = CardGFg.copy(alpha = 0.7f), fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
internal fun GoalRing(progress: Float, ringSize: Dp, label: String, done: Boolean) {
    val p by animateFloatAsState(targetValue = progress, animationSpec = tween(900), label = "ring")
    val arc = ringColor
    val track = Surf2
    Box(Modifier.size(ringSize), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = ringSize.toPx() * 0.12f
            val box = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(color = track, startAngle = -90f, sweepAngle = 360f, useCenter = false, topLeft = Offset(stroke / 2, stroke / 2), size = box,
                style = Stroke(width = stroke, cap = StrokeCap.Round))
            if (p > 0f) drawArc(color = arc, startAngle = -90f, sweepAngle = 360f * p, useCenter = false, topLeft = Offset(stroke / 2, stroke / 2), size = box,
                style = Stroke(width = stroke, cap = StrokeCap.Round))
        }
        Text(if (done) "✓" else label, color = Fg, fontSize = (ringSize.value * 0.24f).sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
internal fun GoalTile(e: EqubState, period: String, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.background(Surf1, RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        GoalRing(e.progress, 104.dp, (e.progress * 100).toInt().toString() + "%", e.done)
        Spacer(Modifier.width(16.dp))
        Column {
            Text(t("ዕቁብ", "Equb") + " · " + Equb.periodName(period), color = Dim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text("${Stats.money(e.sum)} / ${Stats.money(e.target.toDouble())} ${cur()}", color = Fg, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            if (e.done) Text(t("ተሞልቷል! ✓", "Complete! ✓"), color = ringColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            else Text(t("ቀሪ ${Stats.money(e.left)} ብር", "${Stats.money(e.left)} birr to go"), color = Fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(t("${e.daysLeft} ቀን ቀርቷል", "${e.daysLeft} days left"), color = Dim, fontSize = 13.sp)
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
                    .background(if (i == highlight) ringColor else Surf2, RoundedCornerShape(4.dp)))
            }
        }
    }
    Spacer(Modifier.height(4.dp))
    Row(Modifier.fillMaxWidth()) {
        labels.forEach { Text(it, Modifier.weight(1f), color = Dim, fontSize = 10.sp, textAlign = TextAlign.Center, maxLines = 1) }
    }
}

@Composable
internal fun TopBar(title: String, onBack: () -> Unit, extra: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Button(onClick = onBack, modifier = Modifier.heightIn(min = 56.dp).widthIn(min = 56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Surf2, contentColor = Fg)) { Text("←", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.width(16.dp))
        Text(title, color = Fg, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        extra()
    }
}

@Composable
internal fun Chip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 6.dp),
        colors = ButtonDefaults.buttonColors(containerColor = if (selected) BtnBg else Surf2, contentColor = if (selected) Bg else Fg)) {
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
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
    val cur = Stats.sum(days, start, end)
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
    Column(Modifier.fillMaxSize().background(Bg).padding(20.dp).statusBarsPadding().verticalScroll(rememberScrollState())) {
        TopBar(t("ሪፖርት", "Report"), onBack) {
            Button(onClick = {
                app.speaker.speakLocalized(
                    "$title: ${AmharicNumber.words(cur.trips.toLong())} ጉዞ፣ ${AmharicNumber.words(cur.seats.toLong())} ተሳፋሪ፣ ${AmharicNumber.birr(cur.total)}",
                    "$title: ${cur.trips} trips, ${cur.seats} passengers, ${Stats.money(cur.total)} birr")
            }, modifier = Modifier.heightIn(min = 56.dp), colors = ButtonDefaults.buttonColors(containerColor = Surf2, contentColor = Fg)) { Text("🔊", fontSize = 20.sp) }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(t("ዛሬ", "Today"), tab == 0, Modifier.weight(1f)) { tab = 0 }
            Chip(t("ሳምንት", "Week"), tab == 1, Modifier.weight(1f)) { tab = 1 }
            Chip(t("ወር", "Month"), tab == 2, Modifier.weight(1f)) { tab = 2 }
        }
        Spacer(Modifier.height(16.dp))
        Tile(Modifier.fillMaxWidth()) {
            Text(title, color = Dim, fontSize = 14.sp)
            Text("${Stats.money(cur.total)} ${cur()}", color = Fg, fontSize = 38.sp, fontWeight = FontWeight.ExtraBold)
            if (prev.total > 0) {
                val pct = ((cur.total - prev.total) / prev.total * 100).toInt()
                Text((if (pct >= 0) "▲ " else "▼ ") + kotlin.math.abs(pct) + "% " + prevName, color = if (pct >= 0) ringColor else Dim, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(Modifier.weight(1f)) { Text(t("ጉዞዎች", "Trips"), color = Dim, fontSize = 13.sp); Text("${cur.trips}", color = Fg, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold) }
            Tile(Modifier.weight(1f)) { Text(t("ተሳፋሪዎች", "Passengers"), color = Dim, fontSize = 13.sp); Text("${cur.seats}", color = Fg, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold) }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(Modifier.weight(1f)) {
                Text(t("አማካይ በጉዞ", "Average per trip"), color = Dim, fontSize = 13.sp)
                Text(if (cur.trips > 0) Stats.money(Math.round(cur.total / cur.trips).toDouble()) else "—", color = Fg, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            }
            if (tab == 0) Tile(Modifier.weight(1f)) {
                Text(t("አማካይ በተሳፋሪ", "Average per passenger"), color = Dim, fontSize = 13.sp)
                Text(if (cur.seats > 0) Stats.money(Math.round(cur.total / cur.seats).toDouble()) else "—", color = Fg, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            } else Tile(Modifier.weight(1f)) {
                Text(t("ምርጥ ቀን", "Best day"), color = Dim, fontSize = 13.sp)
                Text(if (cur.bestDay > 0) Stats.money(cur.bestDay) else "—", color = Fg, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        if (tab != 0) {
            Spacer(Modifier.height(16.dp))
            Tile(Modifier.fillMaxWidth()) {
                Text(t("በየቀኑ", "Day by day"), color = Dim, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                BarChart(series, labels, todayIdx)
                if (cur.activeDays > 0) {
                    Spacer(Modifier.height(8.dp))
                    Text(t("አማካይ በቀን: ", "Average per working day: ") + Stats.money(Math.round(cur.total / cur.activeDays).toDouble()) + " " + cur(), color = Dim, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(app: GebaApp, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    val g = app.goal
    val canDraw = remember(resumes) { BubbleOverlay.canDraw(ctx) }
    var amount by remember { mutableStateOf(if (g.amount > 0) g.amount.toString() else "") }
    var period by remember { mutableStateOf(g.period) }
    var ws by remember { mutableStateOf(g.weekStart) }
    var bubble by remember { mutableStateOf(g.bubble) }
    var notify by remember { mutableStateOf(g.notify) }
    var saved by remember { mutableStateOf(false) }
    val order = listOf(Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY, Calendar.SUNDAY)
    Column(Modifier.fillMaxSize().background(Bg).padding(20.dp).statusBarsPadding().verticalScroll(rememberScrollState())) {
        TopBar(t("ቅንብር", "Settings"), onBack)
        Spacer(Modifier.height(16.dp))

        Tile(Modifier.fillMaxWidth()) {
            Text(t("ቋንቋ እና ድምፅ", "Language and voice"), color = Fg, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("አማርኛ", Lang.am, Modifier.weight(1f)) { Lang.set(true) }
                Chip("English", !Lang.am, Modifier.weight(1f)) { Lang.set(false) }
            }
            Spacer(Modifier.height(8.dp))
            if (app.speaker.amharic) Text(t("የአማርኛ ድምፅ ተጭኗል ✓", "Amharic voice is installed ✓"), color = ringColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            else {
                Text(t("በዚህ ስልክ የአማርኛ ድምፅ የለም፤ በእንግሊዝኛ ይናገራል።", "This phone has no Amharic voice, so Geba speaks English."), color = Dim, fontSize = 14.sp)
                TextButton(onClick = { runCatching { ctx.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) } }) {
                    Text(t("የአማርኛ ድምፅ ጫን", "Install Amharic voice"), color = Fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            TextButton(onClick = { app.speaker.payment("Test", 20.0) }) { Text(t("ድምፁን ሞክር 🔊", "Test the voice 🔊"), color = Fg, fontSize = 16.sp) }
        }

        Spacer(Modifier.height(12.dp))
        Tile(Modifier.fillMaxWidth()) {
            Text(t("ዕቁብ / ግብ", "Equb / goal"), color = Fg, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(t("ለምሳሌ በሳምንት 5000 ብር ዕቁብ። ክፍያ ሲገባ ክቡ ይሞላል።", "For example an equb of 5,000 birr a week. The ring fills as payments arrive."), color = Dim, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = amount, onValueChange = { amount = it.filter { c -> c.isDigit() }.take(9) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                label = { Text(t("መጠን (ብር)", "Amount (birr)")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Fg, unfocusedTextColor = Fg))
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(t("ዕለታዊ", "Daily"), period == "day", Modifier.weight(1f)) { period = "day" }
                Chip(t("ሳምንታዊ", "Weekly"), period == "week", Modifier.weight(1f)) { period = "week" }
                Chip(t("ወርሃዊ", "Monthly"), period == "month", Modifier.weight(1f)) { period = "month" }
            }
            if (period == "week") {
                Spacer(Modifier.height(8.dp))
                Button(onClick = { ws = order[(order.indexOf(ws) + 1) % 7] }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Surf2, contentColor = Fg)) {
                    Text(t("ሳምንቱ የሚጀምረው: ", "Week starts on: ") + dayName(ws, full = true) + "  ›", fontSize = 15.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = {
                g.amount = amount.toLongOrNull() ?: 0L; g.period = period; g.weekStart = ws; g.doneKey = null; saved = true
            }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), colors = ButtonDefaults.buttonColors(containerColor = BtnBg, contentColor = Bg)) {
                Text(if (saved) t("ተቀምጧል ✓", "Saved ✓") else t("አስቀምጥ", "Save"), fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            if (g.amount > 0) TextButton(onClick = { g.amount = 0; amount = ""; saved = false }) { Text(t("ዕቁቡን አጥፋ", "Remove the goal"), color = Dim, fontSize = 15.sp) }
        }

        Spacer(Modifier.height(12.dp))
        Tile(Modifier.fillMaxWidth()) {
            Text(t("ተንሳፋፊ ረዳት", "Floating helper"), color = Fg, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(t("በሌሎች መተግበሪያዎች (ለምሳሌ ቴሌብር) ላይ ትንሽ ክብ ይታያል። ሲነኩት የቀን፣ የሳምንት እና የወር ሪፖርት ይታያል።",
                "A small circle floats over other apps (like telebirr). Tap it to see today, this week, this month and your equb."), color = Dim, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            Button(onClick = {
                if (bubble) { bubble = false; g.bubble = false; BubbleOverlay.sync(ctx) }
                else if (!canDraw) runCatching { ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName))) }
                else { bubble = true; g.bubble = true; BubbleOverlay.sync(ctx) }
            }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), colors = ButtonDefaults.buttonColors(containerColor = if (bubble) BtnBg else Surf2, contentColor = if (bubble) Bg else Fg)) {
                Text(if (bubble) t("ረዳት: በርቷል", "Helper: ON") else if (!canDraw) t("ፈቃድ ስጥ (ከዚያ እንደገና ንካ)", "Allow permission (then tap again)") else t("ረዳት: ጠፍቷል", "Helper: OFF"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(12.dp))
        Tile(Modifier.fillMaxWidth()) {
            Text(t("ሪፖርት ማሳወቂያ", "Report notifications"), color = Fg, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(t("በሳምንቱ እና በወሩ የመጨረሻ ቀን ምሽት ላይ ሪፖርት ይላካል።", "A report arrives on the evening of the last day of the week and of the month."), color = Dim, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            Button(onClick = { notify = !notify; g.notify = notify }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = if (notify) BtnBg else Surf2, contentColor = if (notify) Bg else Fg)) {
                Text(if (notify) t("በርቷል", "ON") else t("ጠፍቷል", "OFF"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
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
    Column(Modifier.fillMaxSize().background(Bg).padding(20.dp).statusBarsPadding().verticalScroll(rememberScrollState())) {
        TopBar(t("ክፍያ ፈልግ", "Check a payment"), onBack)
        Spacer(Modifier.height(8.dp))
        Text(t("ተሳፋሪው ከፍያለሁ ካለ፣ መጠኑን ወይም ስሙን ይጻፉ።", "If a passenger says he paid, type the amount or the name."), color = Dim, fontSize = 15.sp)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(value = q, onValueChange = { q = it.take(30) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text(t("መጠን ወይም ስም", "Amount or name")) },
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Fg, unfocusedTextColor = Fg))
        Spacer(Modifier.height(16.dp))
        if (query.isNotEmpty() && found.isEmpty()) {
            Tile(Modifier.fillMaxWidth()) {
                Text(t("ምንም አልተገኘም", "Nothing found"), color = Fg, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                Text(t("ይህ ክፍያ ወደዚህ ስልክ አልደረሰም። ትንሽ ይጠብቁ፤ መልዕክቱ ሊዘገይ ይችላል።", "This payment has not reached this phone. Wait a moment: the message can arrive late."), color = Dim, fontSize = 14.sp)
            }
        }
        found.forEach {
            Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).background(CardG, RoundedCornerShape(20.dp)).padding(14.dp)) {
                Text("ተገኝቷል ✓ · ጉዞ ${it.trip}", color = CardGFg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("${fmt(it.amount)} ብር", color = CardGFg, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                Text(it.name, color = CardGFg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                Text("Found · Trip ${it.trip} · ${hhmm(it.time)}", color = CardGFg.copy(alpha = 0.7f), fontSize = 11.sp)
            }
        }
    }
}
