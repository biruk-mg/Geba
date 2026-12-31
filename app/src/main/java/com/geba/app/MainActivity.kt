package com.geba.app

import android.Manifest
import android.content.pm.PackageManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

internal var dark by mutableStateOf(false) // light by default: readable in sunlight
internal var resumes by mutableStateOf(0) // goes up every time the app comes back to the screen
internal val Bg: Color get() = if (dark) Color(0xFF0B1220) else Color(0xFFF8FAFC)
internal val Fg: Color get() = if (dark) Color(0xFFF1F5F9) else Color(0xFF0F172A)
internal val Dim: Color get() = if (dark) Color(0xFF94A3B8) else Color(0xFF475569)
internal val Surf1: Color get() = if (dark) Color(0xFF111A2B) else Color(0xFFFFFFFF)
internal val Surf2: Color get() = if (dark) Color(0xFF1B2538) else Color(0xFFF1F5F9)
internal val BtnBg: Color get() = Accent
internal val WarnBg: Color get() = TrialBg
internal val WarnFg: Color get() = TrialFg
internal val CardG: Color get() = PaidBg
internal val CardGFg: Color get() = PaidFg
internal val Green = Color(0xFF21E371); internal val OnGreen = Color(0xFF003916) // full-screen "money received" flash

fun fmt(d: Double) = if (d % 1.0 == 0.0) d.toLong().toString() else "%.2f".format(d)

class MainActivity : ComponentActivity() {
    private val askPerms = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val need = mutableListOf<String>()
        if (checkSelfPermission(Manifest.permission.RECEIVE_SMS) != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.RECEIVE_SMS)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.POST_NOTIFICATIONS)
        if (need.isNotEmpty()) askPerms.launch(need.toTypedArray())
        val app = application as GebaApp
        KeepAliveService.start(this) // "Geba is listening" notification keeps the app alive in the background
        if (app.license.phone != null) { // once, after the trial has started: ask Android to not stop Geba to save battery
            val prefs = getSharedPreferences("boot", MODE_PRIVATE)
            val pm = getSystemService(PowerManager::class.java)
            if (!prefs.getBoolean("askedBatt", false) && !pm.isIgnoringBatteryOptimizations(packageName)) {
                prefs.edit().putBoolean("askedBatt", true).apply()
                runCatching { startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))) }
            }
        }
        dark = app.license.dark
        setContent { GebaScreen(app) }
    }

    override fun onResume() { super.onResume(); resumes++ }
}

@Composable
fun GebaScreen(app: GebaApp) {
    val snap by app.store.state.collectAsState()
    val trip = snap.payments.filter { it.trip == snap.trip }
    val latest = snap.payments.lastOrNull()
    var flash by remember { mutableStateOf<Payment?>(null) }
    var screen by remember { mutableStateOf("trip") }
    val ctx = LocalContext.current
    val lic = app.license
    val crashPrefs = remember { ctx.getSharedPreferences("crash", 0) }
    var crash by remember { mutableStateOf(crashPrefs.getString("trace", null)) }
    val vc = remember { ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode.toInt() }
    val scope = rememberCoroutineScope()
    var plans by remember { mutableStateOf(listOf<Triple<String, String, Int>>()) }
    var payState by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("chapa") }
    var payNumber by remember { mutableStateOf("") }
    var taps by remember { mutableStateOf(0) }
    var trialBusy by remember { mutableStateOf(false) }
    var trialErr by remember { mutableStateOf("") }
    var ready by remember { mutableStateOf(false) } // server awake?
    var tick by remember { mutableStateOf(0) }
    suspend fun refresh() {
        val ph = lic.phone ?: return
        withContext(Dispatchers.IO) { runCatching { Api.status(ph, lic.androidId, vc) } }.onSuccess { runCatching {
            lic.sync(it.getLong("now"), it.getLong("expiresAt"))
            lic.setControl(it.optBoolean("blocked"), it.optString("message"), it.optString("updateUrl"))
            lic.trial = it.optBoolean("trial")
            mode = it.optString("mode", "chapa"); payNumber = it.optString("payNumber", ""); lic.payLast4 = payNumber.filter { c -> c.isDigit() }.takeLast(4).ifEmpty { null }
            val a = it.getJSONArray("plans")
            plans = (0 until a.length()).map { i -> a.getJSONObject(i).let { p -> Triple(p.getString("id"), p.getString("label"), p.getInt("price")) } }
        } }
    }
    LaunchedEffect(Unit) { while (true) { refresh(); tick++; delay(60_000) } }
    LaunchedEffect(Unit) { while (true) { delay(30_000); tick++ } }
    val locked = tick >= 0 && lic.locked()
    // Wake the free server early (while the crew types the number or finds the transaction code)
    val wantWake = lic.phone == null || lic.expiresAt == 0L || screen == "plans" || locked
    LaunchedEffect(wantWake) {
        if (wantWake) {
            ready = false
            while (!ready) {
                ready = withContext(Dispatchers.IO) { runCatching { Api.ping() }.getOrDefault(false) }
                if (!ready) delay(3000)
            }
        }
    }
    suspend fun waitReady() { var w = 0; while (!ready && w++ < 180) delay(500) } // up to 90 s
    val idLabel = lic.phone?.let { "…" + it.takeLast(4) } ?: ""
    // The reader found a code: send it to the server, and keep trying for up to 2 minutes while your collector phone forwards the payment
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            val tx = lic.pendingTx; val ph = lic.phone; val link = lic.pendingLink
            if (tx == null || ph == null || mode != "manual") continue
            lic.pendingTx = null; lic.pendingLink = null
            val before = lic.expiresAt; payState = ""; screen = "checking"
            waitReady()
            var ok = false; var n = 0
            while (!ok && n++ < 24) {
                val code = withContext(Dispatchers.IO) { runCatching { Api.redeem(ph, tx, link) }.getOrNull() }
                refresh()
                ok = code == 200 || lic.expiresAt > before
                if (!ok && code != null && code != 404) break // too small / blocked / too many tries: retrying won't help
                if (!ok) delay(5000)
            }
            payState = if (ok) "ok" else "fail"
        }
    }
    LaunchedEffect(latest?.id) {
        if (latest != null && System.currentTimeMillis() - latest.time < 5000) {
            flash = latest; delay(3000); flash = null
        }
    }
    val f = flash
    if (f != null) {
        Column(Modifier.fillMaxSize().background(Green).padding(24.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(t("ገብቷል", "Received"), color = OnGreen, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text("✓", color = OnGreen, fontSize = 96.sp, fontWeight = FontWeight.Bold)
            Text("${fmt(f.amount)} ${cur()}", color = OnGreen, fontSize = 64.sp, fontWeight = FontWeight.ExtraBold)
            Text(f.name, color = OnGreen, fontSize = 30.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        return
    }
    val appCtx = androidx.compose.ui.platform.LocalContext.current
    var guided by remember { mutableStateOf(guideSeen(appCtx)) }
    if (!guided) { GuideScreen { guided = true }; return }
    if (!lic.blocked && screen in listOf("health", "help", "myplan", "about")) { InfoPages(screen, lic) { screen = it }; return }
    val view = if (lic.blocked && screen != "collector") "blocked" else if (screen == "checking") "checking" else if (screen == "collector") "collector" else if (lic.phone == null || lic.expiresAt == 0L) "welcome" else if (locked) "plans" else screen
    // Arm the reader of the crew's own payment message only while the payment screen is open (manual mode)
    LaunchedEffect(view) {
        if (view == "plans" && mode == "manual") lic.armPay() else if (view != "checking") lic.disarmPay()
    }
    val trace = crash
    if (trace != null) { CrashScreen(trace) { crashPrefs.edit().remove("trace").apply(); crash = null }; return }
    if (view == "blocked") {
        BlockedScreen(lic.blockMsg, lic.blockUrl, idLabel,
            { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(lic.blockUrl))) },
            { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Api.SUPPORT))) })
        return
    }
    if (view == "welcome") {
        WelcomeScreen(lic.phone?.let { "0" + it.drop(3) } ?: "", trialErr, trialBusy, ready,
            { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Api.SUPPORT))) }) { p, invite ->
            scope.launch {
                trialBusy = true; trialErr = ""
                waitReady() // the server may still be waking up; continue by itself when it answers
                var code: Int? = null
                var n = 0
                while (n++ < 3) { // try up to 3 times
                    code = withContext(Dispatchers.IO) { runCatching { Api.startTrial(p, lic.androidId) }.getOrNull() }
                    if (code != null && code < 500) break
                }
                if (code == 200) {
                    lic.phone = p
                    // a wrong code never blocks the trial; it can be added again under "My code" before the first payment
                    if (invite.length == 5) withContext(Dispatchers.IO) { runCatching { Api.refApply(p, lic.androidId, invite) } }
                    refresh()
                }
                trialErr = when {
                    code == 200 && lic.expiresAt > 0L -> ""
                    code == 409 -> "used"
                    code == 403 -> "blocked"
                    else -> "net"
                }
                trialBusy = false
            }
        }
        return
    }
    if (view == "checking") {
        CheckingScreen(payState, { screen = "plans"; payState = "" }, { screen = "trip" },
            { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Api.SUPPORT))) })
        return
    }
    if (view == "plans") {
        PlansScreen(plans, locked, mode, payNumber, idLabel, ready, { screen = "help" }, { screen = "trip" }, { code ->
            scope.launch {
                val ph = lic.phone ?: return@launch
                val before = lic.expiresAt; payState = ""; screen = "checking"
                waitReady()
                withContext(Dispatchers.IO) { runCatching { Api.redeem(ph, code) } }
                refresh(); payState = if (lic.expiresAt > before) "ok" else "fail"
            }
        }) { id ->
            scope.launch {
                val ph = lic.phone ?: return@launch
                val before = lic.expiresAt
                waitReady()
                val url = withContext(Dispatchers.IO) { runCatching { Api.pay(ph, id) } }.getOrNull()
                payState = ""; screen = "checking"
                if (url == null) { payState = "fail" } else {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    var n = 0
                    while (payState == "" && n++ < 60) { delay(3000); refresh(); if (lic.expiresAt > before) payState = "ok" }
                    if (payState == "") payState = "fail"
                }
            }
        }
        return
    }
    if (view == "collector") { CollectorScreen(lic, { app.speaker.payment("Test", 20.0) }) { screen = "trip" }; return }
    if (view == "today") { TodayScreen(snap, app) { screen = "trip" }; return }
    if (view == "report") { ReportScreen(app) { screen = "trip" }; return }
    if (view == "settings") { SettingsScreen(app) { screen = "trip" }; return }
    if (view == "mycode") { MyCodeScreen(lic) { screen = "trip" }; return }
    if (view == "check") { CheckScreen(snap) { screen = "trip" }; return }

    val total = trip.sumOf { it.amount }
    val eq = Equb.state(app.store, app.goal)
    var menu by remember { mutableStateOf(false) }
    val days = if (lic.expiresAt > 0 && !lic.expired()) lic.daysLeft() else 0L
    val ending = lic.expiresAt > 0 && !lic.expired() && lic.hoursLeft() < 2
    Column(Modifier.fillMaxSize().background(Bg).padding(horizontal = 20.dp, vertical = 16.dp).statusBarsPadding()) {
        // header: title, Today, and a "more" menu
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(t("ይህ ጉዞ", "This trip"), color = Fg, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.clickable { taps++; if (taps >= 7) { taps = 0; screen = "collector" } })
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinePill(t("▤  ዛሬ", "▤  Today")) { screen = "today" }
                RoundIconButton("⋯") { menu = !menu }
            }
        }
        UpdateBanner()
        if (menu) {
            listOf("health" to t("✅ ገባ እየሰራ ነው?", "✅ Is Geba working?"), "help" to t("❓ እገዛ", "❓ Help"), "myplan" to t("⭐ የእኔ እቅድ", "⭐ My plan"), "about" to t("ℹ️ ስለ ገባ", "ℹ️ About")).forEach { (id, label) ->
                SoftButton(label, Modifier.fillMaxWidth()) { menu = false; screen = id }
            }
            SoftButton(t("🎁 የእኔ ኮድ", "🎁 My code"), Modifier.fillMaxWidth()) { menu = false; screen = "mycode" }
            Spacer(Modifier.height(10.dp))
            Panel(Modifier.fillMaxWidth(), pad = 8.dp) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SoftButton(t("📊 ሪፖርት", "📊 Report"), Modifier.weight(1f)) { menu = false; screen = "report" }
                    SoftButton(if (Lang.am) "🌐 English" else "🌐 አማርኛ", Modifier.weight(1f)) { Lang.set(!Lang.am); menu = false }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SoftButton(if (dark) t("☀ ብርሃን", "☀ Light") else t("☾ ጨለማ", "☾ Dark"), Modifier.weight(1f)) { dark = !dark; lic.dark = dark; menu = false }
                    SoftButton(t("⚙ ቅንብር", "⚙ Settings"), Modifier.weight(1f)) { menu = false; screen = "settings" }
                }
            }
        }
        // plan pill + check a payment
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            if (days > 0 || ending) {
                val label = if (ending) t("⏱ ሊያልቅ ነው · ይንኩ", "⏱ Ending soon · tap")
                    else (if (lic.trial) t("ነፃ ሙከራ", "Free trial") else t("ጥቅል", "Plan")) + " · $days " + t("ቀን ቀርቷል", if (days == 1L) "day left" else "days left")
                val warm = ending || lic.trial
                Pill(label, if (warm) TrialBg else PaidBg, if (warm) TrialFg else PaidFg, onClick = { screen = "plans" })
            } else Spacer(Modifier.width(1.dp))
            OutlinePill(t("🔍 ፈልግ", "🔍 Check")) { screen = "check" }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(16.dp))
            // hero: total, paid count and the equb ring
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Accent).padding(20.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    Column {
                        Text(t("ጠቅላላ", "Total"), color = OnAccent.copy(alpha = 0.9f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("${fmt(total)} ${cur()}", color = OnAccent, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, softWrap = false)
                    }
                    RoundIconButton("🔊", bg = OnAccent.copy(alpha = 0.15f), fg = OnAccent, bordered = false) {
                        app.speaker.speakLocalized("${AmharicNumber.words(trip.size.toLong())} ተሳፋሪ፣ ${AmharicNumber.birr(total)}", "${trip.size} passengers, ${Stats.money(total)} birr")
                    }
                }
                Spacer(Modifier.height(16.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(OnAccent.copy(alpha = 0.2f)))
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t("የከፈሉ", "Paid"), color = OnAccent.copy(alpha = 0.9f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(8.dp))
                        Text("${trip.size}", color = OnAccent, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    if (eq == null) Pill(t("+ ግብ አዘጋጅ", "+ Set a goal"), OnAccent.copy(alpha = 0.15f), OnAccent, onClick = { screen = "settings" })
                    else Row(Modifier.clip(RoundedCornerShape(14.dp)).clickable { screen = "report" }, verticalAlignment = Alignment.CenterVertically) {
                        MiniRing(eq.progress, 46.dp, if (eq.done) "✓" else (eq.progress * 100).toInt().toString(), OnAccent.copy(alpha = 0.25f), OnAccent, OnAccent)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(t("ዕቁብ", "Equb"), color = OnAccent.copy(alpha = 0.9f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("${Stats.money(eq.sum)} / ${Stats.money(eq.target.toDouble())}", color = OnAccent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            // pay recommendation during the free trial
            if (lic.trial && days > 0 && !ending) {
                val wk = plans.firstOrNull { it.first == "month" } ?: plans.firstOrNull() // the month is the plan we recommend
                if (wk != null) {
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AccentSoft).clickable { screen = "plans" }.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(t("★ ይመከራል: ${planLabel(wk.first, wk.second)} · ${wk.third} ብር", "★ Recommended: ${planLabel(wk.first, wk.second)} · ${wk.third} birr"), color = AccentSoftFg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("›", color = AccentSoftFg, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            // passengers
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(t("ተሳፋሪዎች", "Passengers"), color = Fg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                if (trip.isNotEmpty()) Text(t("${trip.size} ገብቷል", "${trip.size} paid"), color = Dim, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(12.dp))
            if (trip.isEmpty()) Panel(Modifier.fillMaxWidth()) {
                Text(t("በመጠበቅ ላይ…", "Waiting for payments…"), color = Fg, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                Text(t("ክፍያ ሲገባ ስልኩ ይናገራል።", "The phone will speak when money arrives."), color = Dim, fontSize = 14.sp)
            }
            trip.mapIndexed { i, p -> (i + 1) to p }.reversed().forEach { (n, p) ->
                PaidRow(p.name, t("ተሳፋሪ $n · ${hhmm(p.time)}", "Passenger $n · ${hhmm(p.time)}"), "${fmt(p.amount)} ${cur()}", t("ተከፍሏል", "Paid"), Modifier.padding(bottom = 12.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        PrimaryButton(t("+  አዲስ ጉዞ", "+  New trip"), Modifier.fillMaxWidth()) { if (lic.expired()) { lic.lockNow(); tick++ } else app.store.newTrip() }
    }
}


@Composable
fun TodayScreen(snap: Snapshot, app: GebaApp, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val day = SimpleDateFormat("yyyyMMdd", Locale.US)
    val today = day.format(Date())
    val todays = snap.payments.filter { day.format(Date(it.time)) == today }
    val trips = todays.groupBy { it.trip }.entries.sortedByDescending { it.key }
    val total = todays.sumOf { it.amount }
    Column(Modifier.fillMaxSize().background(Bg).padding(horizontal = 20.dp, vertical = 16.dp).statusBarsPadding().verticalScroll(rememberScrollState())) {
        TopBar(t("ዛሬ", "Today"), onBack)
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Accent).padding(20.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column {
                    Text(t("ዛሬ የተቀበሉት ጠቅላላ", "Total received today"), color = OnAccent.copy(alpha = 0.9f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("${fmt(total)} ${cur()}", color = OnAccent, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, softWrap = false)
                }
                RoundIconButton("🔊", bg = OnAccent.copy(alpha = 0.15f), fg = OnAccent, bordered = false) {
                    app.speaker.speakLocalized("ዛሬ ${AmharicNumber.words(trips.size.toLong())} ጉዞ፣ ${AmharicNumber.birr(total)}", "Today ${trips.size} trips, ${Stats.money(total)} birr")
                }
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(OnAccent.copy(alpha = 0.2f)))
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("ጉዞዎች", "Trips"), color = OnAccent.copy(alpha = 0.9f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
                Text("${trips.size}", color = OnAccent, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(t("ጉዞዎች", "Trips"), color = Fg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        if (trips.isEmpty()) Text("—", color = Dim, fontSize = 18.sp)
        trips.forEachIndexed { i, e ->
            PaidRow(t("ጉዞ ${trips.size - i}", "Trip ${trips.size - i}"), t("${e.value.size} ከፍለዋል · ${hhmm(e.value.maxOf { it.time })}", "${e.value.size} paid · ${hhmm(e.value.maxOf { it.time })}"),
                "${fmt(e.value.sumOf { it.amount })} ${cur()}", t("ተከፍሏል", "Paid"), Modifier.padding(bottom = 12.dp), mark = "${trips.size - i}")
        }
    }
}

@Composable
fun PlansScreen(plans: List<Triple<String, String, Int>>, locked: Boolean, mode: String, payNumber: String, shortId: String, ready: Boolean, onHelp: () -> Unit,
                onBack: () -> Unit, onRedeem: (String) -> Unit, onPick: (String) -> Unit) {
    if (!locked) BackHandler(onBack = onBack)
    val clip = LocalClipboardManager.current
    var code by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(Bg).padding(horizontal = 20.dp, vertical = 16.dp).statusBarsPadding().verticalScroll(rememberScrollState())) {
        if (!locked) TopBar(t("ያራዝሙ", "Extend"), onBack)
        else Text(t("ጊዜዎ አልቋል", "Your time is up"), color = Fg, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(16.dp))
        SoftButton(t("❓ እገዛ · ከፍያለሁ ግን አልከፈተም", "❓ Help · I paid but it didn't open"), Modifier.fillMaxWidth()) { onHelp() }
        if (plans.isEmpty()) Text(t("ኢንተርኔት የለም። ያገናኙና ጥቂት ይጠብቁ…", "No internet. Connect and wait a moment…"), color = Dim, fontSize = 18.sp)
        val dayPrice = plans.firstOrNull { it.first == "day" }?.third ?: 20
        plans.sortedBy { when (it.first) { "month" -> 0; "week" -> 1; "day" -> 2; else -> 3 } }.forEach { (pid, label, price) ->
            val rec = pid == "month"
            val planDays = when (pid) { "day" -> 1; "week" -> 7; "month" -> 30; else -> 0 }
            val perDay = if (planDays > 0) price.toDouble() / planDays else 0.0
            val save = if (planDays > 1 && dayPrice > 0) Math.round((1 - perDay / dayPrice) * 100).toInt() else 0
            val m = Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(16.dp)).background(CardBg)
                .border(if (rec) 2.dp else 1.dp, if (rec) Accent else Outline, RoundedCornerShape(16.dp))
            Row((if (mode == "manual") m else m.clickable { onPick(pid) }).padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (rec) Text(t("★ ምርጥ ዋጋ", "★ Best value"), color = AccentSoftFg, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(planLabel(pid, label), color = Fg, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    if (planDays > 1) {
                        val pd = "%.1f".format(Locale.US, perDay).removeSuffix(".0")
                        Text(t("በቀን $pd ብር", "$pd birr a day") + (if (save > 0) " · " + t("$save% ይቆጥባሉ", "save $save%") else ""), color = if (save > 0) PaidFg else Dim, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Text("$price ${cur()}", color = Fg, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        if (mode == "manual") {
            Spacer(Modifier.height(8.dp))
            Panel(Modifier.fillMaxWidth()) {
                Text(t("1. በቴሌብር ወደዚህ ቁጥር ይክፈሉ", "1. Pay to this number (telebirr)"), color = Dim, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(payNumber, color = Fg, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                SoftButton(t("ቁጥሩን ቅዳ", "Copy the number"), Modifier.fillMaxWidth()) { clip.setText(AnnotatedString(payNumber)) }
            }
            Spacer(Modifier.height(12.dp))
            Panel(Modifier.fillMaxWidth()) {
                Text(t("2. የግብይት ቁጥሩን ይጻፉ", "2. Type the transaction number"), color = Dim, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(t("ከከፈሉ በኋላ ወደዚህ ሲመለሱ ቁጥሩ በራሱ ይላካል።", "After you pay, come back here: the number is sent by itself."), color = Dim, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = code, onValueChange = { code = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Fg, unfocusedTextColor = Fg, focusedBorderColor = Accent, unfocusedBorderColor = Outline))
                Spacer(Modifier.height(12.dp))
                PrimaryButton(t("አረጋግጥ", "Confirm"), Modifier.fillMaxWidth()) { if (code.isNotBlank()) onRedeem(code.trim()) }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text((if (ready) t("ዝግጁ ✓", "Ready ✓") else t("በመገናኘት ላይ… እባክዎ ይጠብቁ", "Connecting… please wait")) + "   ·   $shortId", color = Dim, fontSize = 12.sp)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun CollectorScreen(lic: License, onTest: () -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var key by remember { mutableStateOf(lic.collectorKey ?: "") }
    var on by remember { mutableStateOf(lic.collectorKey != null) }
    Column(Modifier.fillMaxSize().background(Bg).padding(20.dp).statusBarsPadding(), verticalArrangement = Arrangement.Center) {
        Text("Collector phone", color = Fg, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("Use ONLY on your own phone that receives subscription payments. It sends telebirr receipts to the server and stays silent.", color = Dim, fontSize = 14.sp)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(value = key, onValueChange = { key = it }, singleLine = true, label = { Text("Collector key") },
            modifier = Modifier.fillMaxWidth(), colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Fg, unfocusedTextColor = Fg))
        Spacer(Modifier.height(12.dp))
        Button(onClick = { lic.collectorKey = key.trim().ifEmpty { null }; on = lic.collectorKey != null },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(if (on) "Saved: ON" else "Turn ON", fontSize = 18.sp) }
        TextButton(onClick = { lic.collectorKey = null; key = ""; on = false }) { Text("Turn OFF", color = Dim) }
        Spacer(Modifier.height(16.dp))
        Button(onClick = onTest, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Surf2, contentColor = Fg)) { Text("Test voice (no payment saved)", fontSize = 16.sp) }
        TextButton(onClick = onBack) { Text("←", color = Dim, fontSize = 22.sp) }
    }
}

@Composable
fun CheckingScreen(state: String, onRetry: () -> Unit, onDone: () -> Unit, onCall: () -> Unit) {
    val ok = state == "ok"
    Column(Modifier.fillMaxSize().background(if (ok) Green else Bg).padding(24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        when (state) {
            "" -> { CircularProgressIndicator(color = Accent); Spacer(Modifier.height(24.dp))
                Text(t("ክፍያዎን በማረጋገጥ ላይ…", "Checking your payment"), color = Fg, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold) }
            "ok" -> { Text("✓", color = OnGreen, fontSize = 96.sp, fontWeight = FontWeight.Bold)
                Text(t("ተከፍቷል", "Active"), color = OnGreen, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(24.dp))
                Box(Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(16.dp)).background(OnGreen).clickable(onClick = onDone), contentAlignment = Alignment.Center) {
                    Text(t("ጀምር", "Start"), color = Green, fontSize = 18.sp, fontWeight = FontWeight.Bold) } }
            else -> { Text(t("ክፍያው ገና አልተገኘም", "Payment not found yet"), color = Fg, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(24.dp))
                PrimaryButton(t("እንደገና ሞክር", "Try again"), Modifier.fillMaxWidth(), onClick = onRetry)
                Spacer(Modifier.height(8.dp))
                SoftButton(t("ይደውሉልን", "Call us"), Modifier.fillMaxWidth(), onClick = onCall) }
        }
    }
}

@Composable
fun BlockedScreen(message: String, updateUrl: String, shortId: String, onOpen: () -> Unit, onCall: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Bg).padding(24.dp).statusBarsPadding(),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Geba", color = Accent, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(16.dp))
        Text(message.ifBlank { t("አገልግሎቱ ለጊዜው ቆሟል። እባክዎ ይደውሉልን።", "Service paused. Please call us.") }, color = Fg, fontSize = 22.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        if (updateUrl.isNotBlank()) { PrimaryButton(t("አዘምን", "Update"), Modifier.fillMaxWidth(), onClick = onOpen); Spacer(Modifier.height(8.dp)) }
        SoftButton(t("ይደውሉልን", "Call us"), Modifier.fillMaxWidth(), onClick = onCall)
        Spacer(Modifier.height(12.dp))
        Text("ID: $shortId", color = Dim, fontSize = 14.sp)
    }
}

@Composable
fun CrashScreen(trace: String, onDone: () -> Unit) {
    val clip = LocalClipboardManager.current
    Column(Modifier.fillMaxSize().background(Bg).padding(16.dp).statusBarsPadding()) {
        Text("Geba had a problem", color = Fg, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Tap Copy and send the text to the developer.", color = Dim, fontSize = 14.sp)
        Spacer(Modifier.height(8.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(trace, color = Fg, fontSize = 11.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = { clip.setText(AnnotatedString(trace)) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Copy", fontSize = 18.sp) }
        TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Continue", color = Dim, fontSize = 16.sp) }
    }
}

@Composable
fun WelcomeScreen(phoneInit: String, error: String, busy: Boolean, ready: Boolean, onCall: () -> Unit, onStart: (String, String) -> Unit) {
    var agreed by remember { mutableStateOf(false) }
    var invite by remember { mutableStateOf("") }
    var text by remember { mutableStateOf(phoneInit) }
    var confirming by remember { mutableStateOf(false) }
    val norm = Api.normPhone(text)
    Column(Modifier.fillMaxSize().background(Bg).padding(24.dp).statusBarsPadding().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            OutlinePill(if (Lang.am) "🌐 English" else "🌐 አማርኛ") { Lang.set(!Lang.am) }
        }
        Spacer(Modifier.height(48.dp))
        Text("Geba", color = Accent, fontSize = 48.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(8.dp))
        Text(t("ስልኩ «ገብቷል» ካለ፣ ገንዘቡ ገብቷል።", "If the phone says it, the money is in."), color = Dim, fontSize = 18.sp)
        Spacer(Modifier.height(40.dp))
        OutlinedTextField(value = text, onValueChange = { text = it.filter { c -> c.isDigit() || c == '+' }.take(14); confirming = false },
            singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
            label = { Text(t("የቴሌብር ቁጥርዎ", "Your telebirr number")) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Fg, unfocusedTextColor = Fg, focusedBorderColor = Accent, unfocusedBorderColor = Outline))
        Spacer(Modifier.height(6.dp))
        Text(if (ready) t("ዝግጁ ✓", "Ready ✓") else t("በመገናኘት ላይ…", "Connecting…"), color = Dim, fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        CodeField(invite) { invite = it }
        val ctx = LocalContext.current
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Checkbox(checked = agreed, onCheckedChange = { agreed = it })
            Text(t("በግላዊነት ፖሊሲውና በውሉ እስማማለሁ", "I agree to the privacy policy and terms"), color = Fg, fontSize = 14.sp, modifier = Modifier.weight(1f))
        }
        SoftButton(t("አንብብ", "Read them"), Modifier.fillMaxWidth()) { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Config.BASE + "/legal"))) }
        Spacer(Modifier.height(20.dp))
        if (confirming && norm != null && !busy) {
            Panel(Modifier.fillMaxWidth()) {
                Text(t("ቁጥሩ ትክክል ነው?", "Is this number right?"), color = Dim, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("0" + norm.drop(3), color = Fg, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
            }
            Spacer(Modifier.height(12.dp))
            PrimaryButton(t("አዎ፣ ነፃ ሙከራውን ጀምር", "Yes, start free trial"), Modifier.fillMaxWidth(), enabled = agreed) { onStart(norm, invite) }
            Spacer(Modifier.height(8.dp))
            SoftButton(t("ቁጥር ቀይር", "Change number"), Modifier.fillMaxWidth()) { confirming = false }
        } else {
            PrimaryButton(if (busy) "…" else t("የ7 ቀን ነፃ ሙከራ ጀምር", "Start 7-day free trial"), Modifier.fillMaxWidth(), enabled = norm != null && !busy) { confirming = true }
            Spacer(Modifier.height(12.dp))
            Text(if (busy) t("በመገናኘት ላይ… እስከ አንድ ደቂቃ ሊወስድ ይችላል።", "Connecting… this can take up to a minute.") else t("ለ7 ቀን በነፃ ይሞክሩ። አሁን ምንም ክፍያ የለም።", "Start my 7-day free trial. No payment now."), color = Dim, fontSize = 14.sp)
        }
        if (error.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Panel(Modifier.fillMaxWidth()) {
                Text(when (error) {
                    "used" -> t("ይህ ስልክ በሌላ ቁጥር ነፃ ሙከራውን ተጠቅሟል። እባክዎ ይደውሉልን።", "This phone already used its free trial with another number. Please call us.")
                    "blocked" -> t("ይህ ቁጥር አሁን በዚህ ስልክ መጠቀም አይቻልም። እባክዎ ይደውሉልን።", "This number can't be used on this phone right now. Please call us.")
                    else -> t("ከአገልጋዩ ጋር መገናኘት አልተቻለም። ኢንተርኔትዎን ይፈትሹና እንደገና ይሞክሩ።", "Could not reach ${Config.BASE}. Check the internet and try again.")
                }, color = Fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                if (error != "net") { Spacer(Modifier.height(8.dp)); SoftButton(t("ይደውሉልን", "Call us"), Modifier.fillMaxWidth(), onClick = onCall) }
            }
        }
    }
}
