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
import androidx.compose.foundation.clickable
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

private var dark by mutableStateOf(false) // light by default: readable in sunlight
private val Bg: Color get() = if (dark) Color(0xFF111318) else Color(0xFFFFFFFF)
private val Fg: Color get() = if (dark) Color(0xFFF0F0F7) else Color(0xFF111318)
private val Dim: Color get() = if (dark) Color(0xFFC2C6D6) else Color(0xFF424754)
private val Surf1: Color get() = if (dark) Color(0xFF1A1B21) else Color(0xFFF1F1F8)
private val Surf2: Color get() = if (dark) Color(0xFF282A2F) else Color(0xFFE2E2EA)
private val BtnBg: Color get() = if (dark) Color(0xFFE2E2E9) else Color(0xFF111318)
private val WarnBg: Color get() = if (dark) Color(0xFF604100) else Color(0xFFFFDEAC)
private val WarnFg: Color get() = if (dark) Color(0xFFFFDEAC) else Color(0xFF432C00)
private val Green = Color(0xFF21E371); private val OnGreen = Color(0xFF003916)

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
            mode = it.optString("mode", "chapa"); payNumber = it.optString("payNumber", "")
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
            val tx = lic.pendingTx; val ph = lic.phone
            if (tx == null || ph == null || mode != "manual") continue
            lic.pendingTx = null
            val before = lic.expiresAt; payState = ""; screen = "checking"
            waitReady()
            var ok = false; var n = 0
            while (!ok && n++ < 24) {
                val code = withContext(Dispatchers.IO) { runCatching { Api.redeem(ph, tx) }.getOrNull() }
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
            Text("ገብቷል", color = OnGreen, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text("✓", color = OnGreen, fontSize = 96.sp, fontWeight = FontWeight.Bold)
            Text("${fmt(f.amount)} ብር", color = OnGreen, fontSize = 64.sp, fontWeight = FontWeight.ExtraBold)
            Text(f.name, color = OnGreen, fontSize = 30.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        return
    }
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
            { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Api.SUPPORT))) }) { p ->
            scope.launch {
                trialBusy = true; trialErr = ""
                waitReady() // the server may still be waking up; continue by itself when it answers
                var code: Int? = null
                var n = 0
                while (n++ < 3) { // try up to 3 times
                    code = withContext(Dispatchers.IO) { runCatching { Api.startTrial(p, lic.androidId) }.getOrNull() }
                    if (code != null && code < 500) break
                }
                if (code == 200) { lic.phone = p; refresh() }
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
        PlansScreen(plans, locked, mode, payNumber, idLabel, ready, { screen = "trip" }, { code ->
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
    if (view == "today") { TodayScreen(snap) { screen = "trip" }; return }
    Column(Modifier.fillMaxSize().background(Bg).padding(20.dp).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text("This trip", color = Fg, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { taps++; if (taps >= 7) { taps = 0; screen = "collector" } })
            Row {
            Button(onClick = { dark = !dark; lic.dark = dark }, modifier = Modifier.heightIn(min = 56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Surf2, contentColor = Fg)) { Text(if (dark) "☀" else "☾", fontSize = 20.sp) }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { screen = "today" }, modifier = Modifier.heightIn(min = 56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Surf2, contentColor = Fg)) {
                Text("ዛሬ", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            }
        }
        if (lic.expiresAt > 0 && !lic.expired()) {
            val d = lic.daysLeft()
            Spacer(Modifier.height(4.dp))
            Text((if (lic.trial) "Free trial" else "Plan") + " · $d " + (if (d == 1L) "day" else "days") + " left", color = Dim, fontSize = 14.sp)
        }
        if (lic.expiresAt > 0 && !lic.expired() && lic.hoursLeft() < 2) {
            Spacer(Modifier.height(12.dp))
            Button(onClick = { screen = "plans" }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = WarnBg, contentColor = WarnFg)) {
                Text("⏱ Ending soon · tap to extend", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(24.dp))
        Text("Paid", color = Dim, fontSize = 14.sp)
        Text("${trip.size}", color = Fg, fontSize = 72.sp, fontWeight = FontWeight.ExtraBold)
        Text("${fmt(trip.sumOf { it.amount })} ብር", color = Fg, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        if (trip.isEmpty()) Text("በመጠበቅ ላይ", color = Dim, fontSize = 18.sp)
        trip.takeLast(4).reversed().forEach {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(it.name, color = Fg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(it.time)), color = Dim, fontSize = 14.sp)
                }
                Text("${fmt(it.amount)} ብር", color = Fg, fontSize = 24.sp, fontWeight = FontWeight.Bold, softWrap = false)
            }
        }
        Spacer(Modifier.weight(1f))
        if (lic.trial && lic.expiresAt > 0 && !lic.expired()) {
            val wk = plans.firstOrNull { it.first == "week" } ?: plans.firstOrNull()
            if (wk != null) {
                Button(onClick = { screen = "plans" }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(bottom = 8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Surf2, contentColor = Fg)) {
                    Text("★ Recommended: ${wk.second} · ${wk.third} ብር — tap to pay", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Button(onClick = { if (lic.expired()) { lic.lockNow(); tick++ } else app.store.newTrip() },
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
            colors = ButtonDefaults.buttonColors(containerColor = BtnBg, contentColor = Bg)) {
            Text("አዲስ ጉዞ", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun TodayScreen(snap: Snapshot, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val day = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
    val today = day.format(Date())
    val todays = snap.payments.filter { day.format(Date(it.time)) == today }
    val trips = todays.groupBy { it.trip }.entries.sortedByDescending { it.key }
    Column(Modifier.fillMaxSize().background(Bg).padding(20.dp).statusBarsPadding().verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onBack, modifier = Modifier.heightIn(min = 56.dp).widthIn(min = 56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Surf2, contentColor = Fg)) {
                Text("←", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(16.dp))
            Text("Today", color = Fg, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(24.dp))
        Column(Modifier.fillMaxWidth().background(Surf1).padding(20.dp)) {
            Text("Total received today", color = Dim, fontSize = 14.sp)
            Text("${fmt(todays.sumOf { it.amount })} ብር", color = Fg, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Trips", color = Dim, fontSize = 16.sp)
                Text("${trips.size}", color = Fg, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(24.dp))
        Text("TRIPS", color = Dim, fontSize = 14.sp)
        if (trips.isEmpty()) Text("—", color = Dim, fontSize = 18.sp)
        trips.forEachIndexed { i, e ->
            val last = e.value.maxOf { it.time }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Trip ${trips.size - i}", color = Fg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text("${e.value.size} paid · " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(last)),
                        color = Dim, fontSize = 14.sp)
                }
                Text("${fmt(e.value.sumOf { it.amount })} ብር", color = Fg, fontSize = 24.sp,
                    fontWeight = FontWeight.Bold, softWrap = false)
            }
        }
    }
}

@Composable
fun PlansScreen(plans: List<Triple<String, String, Int>>, locked: Boolean, mode: String, payNumber: String, shortId: String, ready: Boolean,
                onBack: () -> Unit, onRedeem: (String) -> Unit, onPick: (String) -> Unit) {
    if (!locked) BackHandler(onBack = onBack)
    val clip = LocalClipboardManager.current
    var code by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(Bg).padding(20.dp).statusBarsPadding().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center) {
        Text(if (locked) "ጊዜዎ አልቋል" else "Extend", color = Fg, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(24.dp))
        if (plans.isEmpty()) Text("No internet. Connect and wait a moment…", color = Dim, fontSize = 18.sp)
        if (mode == "manual") {
            plans.forEach { (pid, label, price) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (pid == "week") "★ $label" else label, color = Fg, fontSize = 20.sp); Text("$price ብር", color = Fg, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("1. Pay to this number (telebirr)", color = Dim, fontSize = 14.sp)
            Text(payNumber, color = Fg, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
            Button(onClick = { clip.setText(AnnotatedString(payNumber)) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Surf2, contentColor = Fg)) { Text("ቁጥሩን ቅዳ", fontSize = 18.sp) }
            Spacer(Modifier.height(20.dp))
            Text("2. Type the transaction number", color = Dim, fontSize = 14.sp)
            OutlinedTextField(value = code, onValueChange = { code = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Fg, unfocusedTextColor = Fg))
            Spacer(Modifier.height(12.dp))
            Button(onClick = { if (code.isNotBlank()) onRedeem(code.trim()) }, modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BtnBg, contentColor = Bg)) { Text("Confirm", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        } else plans.forEach { (id, label, price) ->
            Button(onClick = { onPick(id) }, modifier = Modifier.fillMaxWidth().heightIn(min = 88.dp).padding(vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Surf2, contentColor = Fg)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (id == "week") "★ $label" else label, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("$price ብር", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
        Spacer(Modifier.height(16.dp)); Text((if (ready) "Ready ✓" else "Connecting… please wait") + "   ·   $shortId", color = Dim, fontSize = 12.sp)
        if (!locked) TextButton(onClick = onBack) { Text("←", color = Dim, fontSize = 22.sp) }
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
            "" -> { CircularProgressIndicator(color = Fg); Spacer(Modifier.height(24.dp))
                Text("Checking your payment", color = Fg, fontSize = 28.sp, fontWeight = FontWeight.Bold) }
            "ok" -> { Text("✓", color = OnGreen, fontSize = 96.sp, fontWeight = FontWeight.Bold)
                Text("Active", color = OnGreen, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(24.dp))
                Button(onClick = onDone, modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OnGreen, contentColor = Green)) { Text("Start", fontSize = 18.sp) } }
            else -> { Text("Payment not found yet", color = Fg, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(24.dp))
                Button(onClick = onRetry, modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)) { Text("Try again", fontSize = 18.sp) }
                TextButton(onClick = onCall) { Text("Call us", color = Dim, fontSize = 18.sp) } }
        }
    }
}

@Composable
fun BlockedScreen(message: String, updateUrl: String, shortId: String, onOpen: () -> Unit, onCall: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Bg).padding(24.dp).statusBarsPadding(),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Geba", color = Fg, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(16.dp))
        Text(message.ifBlank { "Service paused. Please call us." }, color = Fg, fontSize = 22.sp)
        Spacer(Modifier.height(24.dp))
        if (updateUrl.isNotBlank()) Button(onClick = onOpen, modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)) { Text("Update", fontSize = 18.sp) }
        TextButton(onClick = onCall) { Text("Call us", color = Dim, fontSize = 18.sp) }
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
fun WelcomeScreen(phoneInit: String, error: String, busy: Boolean, ready: Boolean, onCall: () -> Unit, onStart: (String) -> Unit) {
    var text by remember { mutableStateOf(phoneInit) }
    var confirming by remember { mutableStateOf(false) }
    val norm = Api.normPhone(text)
    Column(Modifier.fillMaxSize().background(Bg).padding(24.dp).statusBarsPadding().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Geba", color = Fg, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(12.dp))
        Text("If the phone says it, the money is in.", color = Dim, fontSize = 18.sp)
        Spacer(Modifier.height(32.dp))
        OutlinedTextField(value = text, onValueChange = { text = it.filter { c -> c.isDigit() || c == '+' }.take(14); confirming = false },
            singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth(),
            label = { Text("የቴሌብር ቁጥርዎ · Your telebirr number") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Fg, unfocusedTextColor = Fg))
        Spacer(Modifier.height(4.dp))
        Text(if (ready) "Ready ✓" else "Connecting…", color = Dim, fontSize = 13.sp)
        Spacer(Modifier.height(20.dp))
        if (confirming && norm != null && !busy) {
            Text("Is this number right?", color = Dim, fontSize = 14.sp)
            Text("0" + norm.drop(3), color = Fg, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(12.dp))
            Button(onClick = { onStart(norm) }, modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BtnBg, contentColor = Bg)) {
                Text("አዎ · Yes, start free trial", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = { confirming = false }) { Text("Change number", color = Dim, fontSize = 16.sp) }
        } else {
            Button(onClick = { confirming = true }, enabled = norm != null && !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BtnBg, contentColor = Bg)) {
                Text(if (busy) "…" else "የ7 ቀን ነፃ ሙከራ ጀምር", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(12.dp))
            Text(if (busy) "Connecting… this can take up to a minute." else "Start my 7-day free trial. No payment now.", color = Dim, fontSize = 14.sp)
        }
        if (error.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(when (error) {
                "used" -> "This phone already used its free trial with another number. Please call us."
                "blocked" -> "This number can't be used on this phone right now. Please call us."
                else -> "Could not reach ${Config.BASE}. Check the internet and try again."
            }, color = Fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (error != "net") TextButton(onClick = onCall) { Text("Call us", color = Dim, fontSize = 18.sp) }
        }
    }
}
