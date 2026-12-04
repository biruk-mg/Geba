package com.geba.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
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
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

private val Bg = Color(0xFF111318); private val Fg = Color(0xFFF0F0F7)
private val Dim = Color(0xFFC2C6D6); private val Green = Color(0xFF21E371); private val OnGreen = Color(0xFF003916)

fun fmt(d: Double) = if (d % 1.0 == 0.0) d.toLong().toString() else "%.2f".format(d)

class MainActivity : ComponentActivity() {
    private val askSms = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (checkSelfPermission(Manifest.permission.RECEIVE_SMS) != PackageManager.PERMISSION_GRANTED)
            askSms.launch(Manifest.permission.RECEIVE_SMS)
        val app = application as GebaApp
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
    if (screen == "today") { TodayScreen(snap) { screen = "trip" }; return }
    Column(Modifier.fillMaxSize().background(Bg).padding(20.dp).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text("This trip", color = Fg, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Button(onClick = { screen = "today" }, modifier = Modifier.heightIn(min = 56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF282A2F), contentColor = Fg)) {
                Text("ዛሬ", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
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
        TextButton(onClick = { // TEST ONLY: remove before giving to crews
            val p = Parsed("Test Person", 20.0, "T" + System.nanoTime())
            if (app.store.add(p)) app.speaker.payment(p.name, p.amount)
        }) { Text("test", color = Dim) }
        Button(onClick = { app.store.newTrip() },
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE2E2E9), contentColor = Bg)) {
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
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF282A2F), contentColor = Fg)) {
                Text("←", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(16.dp))
            Text("Today", color = Fg, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(24.dp))
        Column(Modifier.fillMaxWidth().background(Color(0xFF1A1B21)).padding(20.dp)) {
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
