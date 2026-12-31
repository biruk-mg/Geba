package com.geba.app

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
fun CodeField(value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = { onChange(it.filter(Char::isDigit).take(5)) }, singleLine = true,
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
        label = { Text(t("የጋበዘዎት ሰው ኮድ (አማራጭ)", "Inviter's code (optional)")) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Fg, unfocusedTextColor = Fg, focusedBorderColor = Accent, unfocusedBorderColor = Outline))
}

@Composable
fun MyCodeScreen(lic: License, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val phone = lic.phone ?: return
    var info by remember { mutableStateOf<JSONObject?>(null) }
    var note by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var invite by remember { mutableStateOf("") }
    var reload by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val clip = LocalClipboardManager.current
    val ctx = LocalContext.current
    val offline = t("ከአገልጋዩ ጋር መገናኘት አልተቻለም።", "Could not reach the server.")
    LaunchedEffect(reload) {
        val r = withContext(Dispatchers.IO) { runCatching { Api.refInfo(phone, lic.androidId) }.getOrNull() }
        if (r == null) note = offline else info = r
    }
    fun send(call: () -> Int, failed: String) {
        busy = true; note = ""
        scope.launch {
            val code = withContext(Dispatchers.IO) { runCatching(call).getOrNull() }
            busy = false; confirm = false
            note = when (code) { 200 -> ""; null -> offline; else -> failed }
            reload++
        }
    }
    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton("←") { onBack() }
            Spacer(Modifier.width(12.dp))
            Text(t("የእኔ ኮድ", "My code"), color = Fg, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        if (note.isNotEmpty()) Text(note, color = Fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        val i = info
        if (i == null) {
            if (note.isEmpty()) Text(t("በመገናኘት ላይ…", "Connecting…"), color = Dim) else SoftButton(t("እንደገና ሞክር", "Try again"), Modifier.fillMaxWidth()) { note = ""; reload++ }
            return@Column
        }
        val code = i.getString("code")
        val balance = i.getDouble("balance")
        val list = i.getJSONArray("payouts")
        val waiting = (0 until list.length()).any { list.getJSONObject(it).getString("status") == "requested" }
        Column(Modifier.fillMaxWidth().background(Accent, RoundedCornerShape(24.dp)).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(t("የእርስዎ የመጋበዣ ኮድ", "Your invite code"), color = OnAccent, fontSize = 13.sp)
            Text(code, color = OnAccent, fontSize = 40.sp, letterSpacing = 6.sp, fontWeight = FontWeight.ExtraBold)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SoftButton(t("ቅዳ", "Copy"), Modifier.weight(1f)) { clip.setText(AnnotatedString(code)) }
            SoftButton(t("አጋራ", "Share"), Modifier.weight(1f)) {
                val msg = t("ገባን ይሞክሩ። የመጋበዣ ኮድ፦ $code", "Try Geba. My invite code: $code")
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, msg), null))
            }
        }
        Text(t("የራስዎ እቅድ ሲሰራ በሳምንታዊ ክፍያ 11 ብር፣ በወርሃዊ ክፍያ 35 ብር ያግኙ። የቀን እቅድ አይቆጠርም።", "While your own plan is active you earn 11 birr on weekly and 35 birr on monthly payments. Daily plans earn nothing."), color = Dim, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(t("የገቡ ቡድኖች", "Joined") to i.getInt("joined"), t("የከፈሉ ቡድኖች", "Paying") to i.getInt("paying")).forEach { (label, n) ->
                Panel(Modifier.weight(1f)) { Text(label, color = Dim, fontSize = 13.sp); Text("$n", color = Fg, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold) }
            }
        }
        Panel(Modifier.fillMaxWidth()) {
            Text(t("ቀሪ ሂሳብ", "Balance"), color = Dim, fontSize = 13.sp)
            Text(fmt(balance) + t(" ብር", " birr"), color = Fg, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(10.dp))
            if (confirm) {
                Text(t("ክፍያው ወደ 0${phone.drop(3)} ይላካል።", "It will be sent to 0${phone.drop(3)}."), color = Fg, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                PrimaryButton(if (busy) "…" else t("አረጋግጥ", "Confirm"), Modifier.fillMaxWidth(), enabled = !busy) { send({ Api.refPayout(phone, lic.androidId) }, t("ጥያቄው አልተሳካም።", "Request failed.")) }
                Spacer(Modifier.height(8.dp))
                SoftButton(t("ሰርዝ", "Cancel"), Modifier.fillMaxWidth()) { confirm = false }
            } else {
                PrimaryButton(t("ክፍያ ጠይቅ", "Request payout"), Modifier.fillMaxWidth(), enabled = balance >= i.getDouble("min") && !waiting) { confirm = true }
                if (balance < i.getDouble("min")) Text(t("ከ50 ብር በታች መጠየቅ አይቻልም።", "You can request from 50 birr."), color = Dim, fontSize = 13.sp)
            }
        }
        if (!i.getBoolean("invited")) {
            CodeField(invite) { invite = it }
            SoftButton(t("ኮዱን አስገባ", "Add inviter's code"), Modifier.fillMaxWidth()) {
                if (invite.length == 5 && !busy) send({ Api.refApply(phone, lic.androidId, invite) }, t("ኮዱ አልተቀበለም።", "That code wasn't accepted."))
            }
        }
        Text(t("የክፍያ ታሪክ", "Payout history"), color = Fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        if (list.length() == 0) Text(t("ምንም የክፍያ ታሪክ የለም።", "No payouts yet."), color = Dim)
        for (n in 0 until list.length()) {
            val p = list.getJSONObject(n)
            val paid = p.getString("status") == "paid"
            Panel(Modifier.fillMaxWidth()) {
                Text(fmt(p.getDouble("amount")) + t(" ብር · ", " birr · ") + if (paid) t("ተከፍሏል ✓", "Paid ✓") else if (p.getString("status") == "rejected") t("አልተቀበለም", "Rejected") else t("በመጠባበቅ ላይ", "Waiting"), color = Fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(SimpleDateFormat("dd MMM, HH:mm", Locale.US).format(Date(p.getLong("at"))), color = Dim, fontSize = 13.sp)
            }
        }
    }
}
