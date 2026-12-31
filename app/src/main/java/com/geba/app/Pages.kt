package com.geba.app

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private fun prefs(c: Context) = c.getSharedPreferences("pages", Context.MODE_PRIVATE)
fun guideSeen(c: Context) = prefs(c).getBoolean("guide", false)
private fun build(c: Context) = c.packageManager.getPackageInfo(c.packageName, 0)
private fun open(c: Context, i: Intent) { runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
private fun link(c: Context, url: String) = open(c, Intent(Intent.ACTION_VIEW, Uri.parse(url)))

@Composable
private fun Line(text: String, size: Int = 16, bold: Boolean = false, dim: Boolean = false) =
    Text(text, color = if (dim) Dim else Fg, fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)

@Composable
fun GuideScreen(done: () -> Unit) {
    val ctx = LocalContext.current
    var page by remember { mutableStateOf(0) }
    val pages = listOf(
        Triple("💬", t("መልዕክቶችን ይፍቀዱ", "Allow messages"), t("ገባ ከ127 የሚመጡ የክፍያ መልዕክቶችን ብቻ ያነባል።", "Geba reads only payment messages from 127.")),
        Triple("🚐", t("ጉዞ ይጀምሩ", "Start a trip"), t("ተሳፋሪዎች ሲከፍሉ ለመከታተል አዲስ ጉዞ ይንኩ።", "Tap New trip to follow payments.")),
        Triple("✅", t("አረንጓዴውን ምልክት ይመልከቱ", "Watch for the green flash"), t("ክፍያ ሲገባ ማያ ገጹ አረንጓዴ ሆኖ \"ገብቷል\" ይላል።", "The screen turns green when money arrives.")))
    fun finish() { prefs(ctx).edit().putBoolean("guide", true).apply(); done() }
    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        SoftButton(t("ዝለል", "Skip"), Modifier.align(Alignment.End)) { finish() }
        Spacer(Modifier.weight(1f))
        val (icon, title, text) = pages[page]
        Panel(Modifier.fillMaxWidth()) { Line(icon, 48); Line(title, 24, true); Spacer(Modifier.height(8.dp)); Line(text, dim = true) }
        Spacer(Modifier.height(16.dp))
        Line(pages.indices.joinToString(" ") { if (it == page) "●" else "○" }, dim = true)
        Spacer(Modifier.weight(1f))
        PrimaryButton(if (page < 2) t("ቀጣይ", "Next") else t("ጀምር", "Start"), Modifier.fillMaxWidth()) { if (page < 2) page++ else finish() }
    }
}

@Composable
fun InfoPages(page: String, lic: License, go: (String) -> Unit) {
    BackHandler { go("trip") }
    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding().padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton("←") { go("trip") }
            Spacer(Modifier.width(12.dp))
            Line(when (page) { "health" -> t("ገባ እየሰራ ነው?", "Is Geba working?"); "help" -> t("እገዛ", "Help"); "myplan" -> t("የእኔ እቅድ", "My plan"); else -> t("ስለ ገባ", "About") }, 22, true)
        }
        when (page) { "health" -> Health(); "help" -> Help(go); "myplan" -> MyPlan(lic, go); else -> About() }
    }
}

@Composable
private fun Health() {
    val ctx = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1500); tick++ } } // re-check after the user comes back from settings
    var ready by remember { mutableStateOf(false) }
    val tts = remember { TextToSpeech(ctx.applicationContext) { ready = it == TextToSpeech.SUCCESS } }
    DisposableEffect(Unit) { onDispose { tts.shutdown() } }
    val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    val app = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))
    tick.let {
        val checks = listOf<Triple<String, Boolean, () -> Unit>>(
            Triple(t("የSMS ፈቃድ", "SMS permission"), ctx.checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED) { open(ctx, app) },
            Triple(t("ማሳወቂያዎች", "Notifications"), (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).areNotificationsEnabled()) { open(ctx, app) },
            Triple(t("ባትሪ (ያልተገደበ)", "Battery unrestricted"), (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)) { open(ctx, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) },
            Triple(t("ኢንተርኔት", "Internet"), (ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).activeNetwork != null) { open(ctx, Intent(Settings.ACTION_WIRELESS_SETTINGS)) },
            Triple(t("ድምፅ", "Volume"), audio.getStreamVolume(AudioManager.STREAM_MUSIC) > max / 2) { audio.setStreamVolume(AudioManager.STREAM_MUSIC, max, AudioManager.FLAG_SHOW_UI) })
        val bad = checks.count { c -> !c.second }
        Panel(Modifier.fillMaxWidth()) { Line(if (bad == 0) t("✅ ሁሉም ጥሩ ነው", "✅ All good") else t("⚠️ $bad ችግሮች አሉ", "⚠️ $bad problems"), 24, true) }
        checks.forEach { (name, ok, fix) ->
            Panel(Modifier.fillMaxWidth()) {
                Line((if (ok) "✅ " else "❌ ") + name, bold = true)
                if (!ok) SoftButton(t("አስተካክል", "Fix"), Modifier.fillMaxWidth()) { fix() }
            }
        }
    }
    PrimaryButton(t("🔊 ድምፅ ሞክር", "🔊 Test sound"), Modifier.fillMaxWidth(), enabled = ready) { tts.speak("20 birr received", TextToSpeech.QUEUE_FLUSH, null, "test") }
}

@Composable
private fun Help(go: (String) -> Unit) {
    val ctx = LocalContext.current
    PrimaryButton(t("📞 ይደውሉልን", "📞 Call us"), Modifier.fillMaxWidth()) { open(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Api.SUPPORT))) }
    var shown by remember { mutableStateOf(-1) }
    listOf(
        t("ከፍያለሁ ግን አልከፈተም", "I paid but it didn't open") to t("1 ደቂቃ ይጠብቁ፤ ካልከፈተ የግብይት ቁጥሩን በክፍያ ገጹ ያስገቡ ወይም ይደውሉ።", "Wait a minute, then enter the transaction number on the payment screen, or call."),
        t("ድምፅ አልሰጠም", "It didn't speak") to t("ድምፁ መከፈቱን እና ባትሪው \"ያልተገደበ\" መሆኑን ያረጋግጡ።", "Check the volume and set battery to Unrestricted."),
        t("የተሳፋሪ ክፍያ ጠፍቷል", "A payment is missing") to t("ከ127 SMS መድረሱን ያረጋግጡ፤ መልዕክት ሊዘገይ ይችላል።", "Check that the SMS from 127 arrived. It can be late."),
        t("ስልኬን ቀይሬያለሁ", "I changed my phone") to t("በአዲሱ ስልክ በተመሳሳይ የቴሌብር ቁጥር ይግቡ፤ እቅድዎ ይቀጥላል።", "Use the same telebirr number; your plan continues.")
    ).forEachIndexed { n, (q, a) ->
        SoftButton(q, Modifier.fillMaxWidth()) { shown = if (shown == n) -1 else n }
        if (shown == n) Panel(Modifier.fillMaxWidth()) { Line(a, dim = true) }
    }
    SoftButton(t("✅ ገባ እየሰራ ነው?", "✅ Is Geba working?"), Modifier.fillMaxWidth()) { go("health") }
}

@Composable
private fun MyPlan(lic: License, go: (String) -> Unit) {
    var list by remember { mutableStateOf<List<Triple<String, Double, Long>>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val phone = lic.phone ?: return@LaunchedEffect
        val rows = withContext(Dispatchers.IO) { runCatching {
            val a = Api.myPayments(phone, lic.androidId)!!.getJSONArray("payments")
            (0 until a.length()).map { val p = a.getJSONObject(it); Triple(p.optString("plan"), p.getDouble("amount"), p.getLong("at")) }
        }.getOrNull() }
        if (rows == null) failed = true else list = rows
    }
    val days = lic.daysLeft().coerceAtLeast(0)
    fun date(at: Long) = SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(at))
    Panel(Modifier.fillMaxWidth()) {
        Line(if (lic.trial) t("ነፃ ሙከራ", "Free trial") else t("የተከፈለ እቅድ", "Paid plan"), bold = true)
        Line(t("$days ቀን ቀርቷል", "$days days left"), 26, true)
        Line(t("የሚያልቅበት ቀን፦ ", "Ends: ") + date(lic.expiresAt), dim = true)
    }
    PrimaryButton(t("አድስ", "Renew"), Modifier.fillMaxWidth()) { go("plans") }
    Line(t("ቀን 20 ብር · ሳምንት 110 ብር · ወር 350 ብር", "Day 20 · Week 110 · Month 350 birr"), dim = true)
    Line(t("የክፍያ ታሪክ", "Payment history"), bold = true)
    val rows = list
    if (rows == null) Line(if (failed) t("ከአገልጋዩ ጋር መገናኘት አልተቻለም።", "Could not reach the server.") else "…", dim = true)
    else if (rows.isEmpty()) Line(t("እስካሁን ክፍያ የለም።", "No payments yet."), dim = true)
    else rows.forEach { (plan, amount, at) ->
        val name = when (plan) { "day" -> t("የቀን", "Day"); "week" -> t("ሳምንታዊ", "Week"); "month" -> t("ወርሃዊ", "Month"); else -> plan }
        Panel(Modifier.fillMaxWidth()) { Line("✅ $name · " + fmt(amount) + t(" ብር", " birr"), bold = true); Line(date(at), 13, dim = true) }
    }
}

@Composable
private fun About() {
    val ctx = LocalContext.current
    Panel(Modifier.fillMaxWidth()) { Line("🚐 " + t("ገባ", "Geba"), 28, true); Line(t("ስሪት ", "Version ") + build(ctx).versionName, dim = true) }
    SoftButton(t("🛡 የግላዊነት ፖሊሲ", "🛡 Privacy policy"), Modifier.fillMaxWidth()) { link(ctx, Config.BASE + "/legal#privacy") }
    SoftButton(t("📄 የአገልግሎት ደንብ", "📄 Terms"), Modifier.fillMaxWidth()) { link(ctx, Config.BASE + "/legal#terms") }
    Line(t("ገባ ራሱን የቻለ መተግበሪያ ነው፤ በኢትዮ ቴሌኮም ወይም በቴሌብር የተሰራ አይደለም።", "Geba is an independent app, not made by Ethio telecom or telebirr."), 14, dim = true)
}

/** Non-blocking "new version" banner; shows only when the server's LATEST_BUILD is higher than this build. */
@Composable
fun UpdateBanner() {
    val ctx = LocalContext.current
    var url by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { runCatching {
            val r = Api.latest()!!
            @Suppress("DEPRECATION") val mine = build(ctx).versionCode
            if (r.getInt("build") > mine) url = r.getString("url")
        } }
    }
    if (url.isNotEmpty()) Panel(Modifier.fillMaxWidth()) {
        Line(t("አዲስ ስሪት ዝግጁ ነው", "A new version is ready"), bold = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(t("አዘምን", "Update"), Modifier.weight(1f)) { link(ctx, url) }
            SoftButton("✕", Modifier.weight(1f)) { url = "" }
        }
    }
}
