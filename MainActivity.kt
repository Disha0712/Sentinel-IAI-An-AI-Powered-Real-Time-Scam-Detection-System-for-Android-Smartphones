package com.example.minorproject

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.preference.PreferenceManager
import com.google.firebase.auth.FirebaseAuth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SentinelXTheme {
                SentinelXApp(
                    onRequestOverlayPermission = {
                        if (!Settings.canDrawOverlays(this))
                            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:$packageName")))
                    },
                    onRequestAccessibility = {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun SentinelXApp(onRequestOverlayPermission: () -> Unit, onRequestAccessibility: () -> Unit) {
    val context = LocalContext.current
    val auth = FirebaseAuth.getInstance()
    val prefs = PreferenceManager.getDefaultSharedPreferences(context)

    // Routing logic: onboarding only if never opened before.
    // Once logged in, never show onboarding or login again.
    var screen by remember {
        mutableStateOf(
            when {
                auth.currentUser != null && auth.currentUser!!.isEmailVerified -> "dashboard"
                !prefs.getBoolean("onboarding_done", false) -> "onboarding"
                else -> "login"
            }
        )
    }

    AnimatedContent(
        targetState = screen,
        transitionSpec = { fadeIn(animationSpec = tween(300)) togetherWith fadeOut(animationSpec = tween(200)) }
    ) { s ->
        when (s) {
            "onboarding" -> OnboardingScreen {
                prefs.edit().putBoolean("onboarding_done", true).apply()
                screen = "login"
            }
            "login"     -> LoginScreen(onLoggedIn = { screen = "dashboard" }, onRegister = { screen = "register" })
            "register"  -> RegisterScreen(onRegistered = { screen = "dashboard" }, onBack = { screen = "login" })
            "dashboard" -> DashboardScreen(
                onRequestOverlay = onRequestOverlayPermission,
                onRequestAccessibility = onRequestAccessibility,
                onLogout = { FirebaseAuth.getInstance().signOut(); screen = "login" }
            )
        }
    }
}

// ─── ONBOARDING — shown ONLY on first app launch, never again ────────────────

@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    val pages = listOf(
        Pair("SHLD", "SentinelX uses on-device AI to detect scams in real time. Your messages never leave your phone."),
        Pair("MSG",  "It monitors WhatsApp, Telegram, SMS, Instagram, Chrome and more automatically."),
        Pair("ALRT", "When a scam is detected, an instant overlay card appears over any app — no switching needed."),
        Pair("LOCK", "Grant Overlay and Accessibility permissions once to activate 24/7 protection.")
    )
    var page by remember { mutableStateOf(0) }
    val icons = listOf("SHIELD", "MESSAGE", "ALERT", "LOCK")

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF050B1A), Color(0xFF0A1628), Color(0xFF061022))))
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(24.dp))
            Box(
                Modifier.size(80.dp).clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF1565C0), Color(0xFF0288D1)))),
                contentAlignment = Alignment.Center
            ) {
                Text("SX", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
            Spacer(Modifier.height(12.dp))
            Text("SentinelX", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF4FC3F7))
            Text("Your AI Scam Shield", fontSize = 14.sp, color = Color(0xFF546E7A))
            Spacer(Modifier.height(56.dp))

            AnimatedContent(targetState = page, transitionSpec = {
                slideInHorizontally { it } togetherWith slideOutHorizontally { -it }
            }) { p ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.height(160.dp)) {
                    Box(
                        Modifier.size(64.dp).clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF0D47A1).copy(alpha = 0.6f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(icons[p].take(2), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF4FC3F7))
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(pages[p].second, fontSize = 16.sp, color = Color(0xFFB0BEC5),
                        textAlign = TextAlign.Center, lineHeight = 26.sp)
                }
            }

            Spacer(Modifier.height(48.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pages.indices.forEach { i ->
                    Box(
                        Modifier.size(if (i == page) 24.dp else 8.dp, 8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (i == page) Color(0xFF4FC3F7) else Color(0xFF1C2B3A))
                    )
                }
            }

            Spacer(Modifier.height(40.dp))
            Button(
                onClick = { if (page < pages.lastIndex) page++ else onFinish() },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1565C0)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(if (page < pages.lastIndex) "Continue" else "Create Account",
                    fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            if (page > 0) {
                TextButton(onClick = onFinish, modifier = Modifier.padding(top = 4.dp)) {
                    Text("Skip", color = Color(0xFF37474F), fontSize = 14.sp)
                }
            }
        }
    }
}

// ─── DASHBOARD ───────────────────────────────────────────────────────────────

@Composable
fun DashboardScreen(
    onRequestOverlay: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onLogout: () -> Unit,
    vm: ScanViewModel = viewModel()
) {
    val stats by vm.stats.collectAsState()
    val scanState by vm.scanState.collectAsState()
    var inputText by remember { mutableStateOf("") }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF050B1A))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("SentinelX", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF4FC3F7))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(Color(0xFF66BB6A)))
                    Text("AI Guardian Active", fontSize = 12.sp, color = Color(0xFF66BB6A))
                }
            }
            TextButton(onClick = onLogout) { Text("Logout", color = Color(0xFF546E7A), fontSize = 13.sp) }
        }

        // Stats
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Scanned", stats.totalScanned.toString(), Color(0xFF1565C0), Modifier.weight(1f))
            StatCard("Danger", stats.totalDanger.toString(), Color(0xFFC62828), Modifier.weight(1f))
            StatCard("Warned", stats.totalWarning.toString(), Color(0xFFE65100), Modifier.weight(1f))
        }

        // Setup reminder if permissions missing
        SetupCard(onRequestOverlay, onRequestAccessibility)

        // Scan Card
        Card(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0A1628)),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color(0xFF1565C0).copy(alpha = 0.4f))
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Scan a Message", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 17.sp)
                Text("Same AI engine as the real-time overlay — identical results", fontSize = 12.sp, color = Color(0xFF37474F))
                OutlinedTextField(
                    value = inputText, onValueChange = { inputText = it },
                    modifier = Modifier.fillMaxWidth(), minLines = 3,
                    placeholder = { Text("Paste suspicious message here...", color = Color(0xFF37474F), fontSize = 14.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF1565C0), unfocusedBorderColor = Color(0xFF0D1B3E),
                        focusedTextColor = Color.White, unfocusedTextColor = Color(0xFFB0BEC5)
                    )
                )
                Button(
                    onClick = { vm.scanText(inputText) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    enabled = scanState !is ScanUiState.Scanning && inputText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1565C0)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (scanState is ScanUiState.Scanning) {
                        CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Analysing...", color = Color.White)
                    } else {
                        Text("Analyse with AI", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
                    }
                }
                when (val s = scanState) {
                    is ScanUiState.Result -> ScanResultCard(s.result) { vm.resetScan(); inputText = "" }
                    is ScanUiState.Error  -> Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF37474F)), shape = RoundedCornerShape(10.dp)) {
                        Text(s.message, color = Color(0xFFEF9A9A), modifier = Modifier.padding(12.dp), fontSize = 14.sp)
                    }
                    else -> {}
                }
            }
        }

        // Recent threats list
        if (stats.recentThreats.isNotEmpty()) {
            Text("Recent Threats", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)
            stats.recentThreats.take(5).forEach { log -> ThreatLogCard(log) }
        }

        Spacer(Modifier.height(32.dp))
    }
}

@Composable
fun ScanResultCard(result: com.example.minorproject.threat.ThreatResult, onDismiss: () -> Unit) {
    val (bg, accent) = when (result.threatLevel) {
        com.example.minorproject.ml.ThreatLevel.DANGER  -> Color(0xFF7F0000) to Color(0xFFFF5252)
        com.example.minorproject.ml.ThreatLevel.WARNING -> Color(0xFF4E1800) to Color(0xFFFF6D00)
        com.example.minorproject.ml.ThreatLevel.SAFE    -> Color(0xFF002200) to Color(0xFF69F0AE)
    }
    Card(colors = CardDefaults.cardColors(containerColor = bg), shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.6f))) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(result.threatLevel.name, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = accent)
                    Text("Fusion score", fontSize = 11.sp, color = Color.White.copy(alpha = 0.5f))
                }
                Text("${result.finalScorePct}%", fontWeight = FontWeight.ExtraBold, fontSize = 36.sp, color = accent)
            }
            Divider(color = Color.White.copy(alpha = 0.15f))
            result.breakdown.forEach { (label, value) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(label, color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                    LinearProgressIndicator(
                        progress = value, modifier = Modifier.width(80.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = accent, trackColor = Color.White.copy(alpha = 0.1f)
                    )
                    Text("${(value * 100).toInt()}%", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }
            }
            if (result.reasons.isNotEmpty()) {
                Divider(color = Color.White.copy(alpha = 0.15f))
                Text("Why:", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                result.reasons.forEach { reason ->
                    Text("• $reason", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, lineHeight = 20.sp)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${result.inferenceTimeMs}ms on-device", color = Color.White.copy(alpha = 0.35f), fontSize = 11.sp)
                TextButton(onClick = onDismiss) { Text("Clear", color = accent.copy(alpha = 0.8f), fontSize = 13.sp) }
            }
        }
    }
}

@Composable
fun StatCard(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.12f)),
        shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, color.copy(alpha = 0.25f))) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = color)
            Text(label, fontSize = 11.sp, color = Color(0xFF546E7A))
        }
    }
}

@Composable
fun ThreatLogCard(log: com.example.minorproject.data.ScanLogEntity) {
    val color = when (log.threatLevel) {
        "DANGER" -> Color(0xFFFF5252); "WARNING" -> Color(0xFFFF6D00); else -> Color(0xFF69F0AE)
    }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF0A1628)),
        border = BorderStroke(1.dp, color.copy(alpha = 0.3f)), shape = RoundedCornerShape(10.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(color))
            Column(Modifier.weight(1f)) {
                Text(log.textPreview.take(55) + if (log.textPreview.length > 55) "..." else "",
                    color = Color(0xFFB0BEC5), fontSize = 13.sp, maxLines = 2)
                Text("${(log.scamProbability * 100).toInt()}% via ${log.sourceApp.split(".").lastOrNull() ?: log.sourceApp}",
                    color = Color(0xFF37474F), fontSize = 11.sp)
            }
            Text(log.threatLevel, color = color, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }
    }
}

@Composable
fun SetupCard(onRequestOverlay: () -> Unit, onRequestAccessibility: () -> Unit) {
    val context = LocalContext.current
    val hasOverlay = Settings.canDrawOverlays(context)
    if (hasOverlay) return
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF0D1F35)),
        border = BorderStroke(1.dp, Color(0xFF1565C0).copy(alpha = 0.5f)), shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Permissions Required", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 15.sp)
            Text("Grant these once to enable real-time overlay protection", color = Color(0xFF546E7A), fontSize = 13.sp)
            Button(onClick = onRequestOverlay, Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1565C0)), shape = RoundedCornerShape(10.dp)) {
                Text("Grant Overlay Permission")
            }
            OutlinedButton(onClick = onRequestAccessibility, Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, Color(0xFF1565C0)), shape = RoundedCornerShape(10.dp)) {
                Text("Enable Accessibility Service", color = Color(0xFF90CAF9))
            }
        }
    }
}

@Composable
fun SentinelXTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF4FC3F7), background = Color(0xFF050B1A), surface = Color(0xFF0A1628)
        ), content = content
    )
}

// Connect your existing login/register composables here
@Composable fun LoginScreen(onLoggedIn: () -> Unit, onRegister: () -> Unit) { /* your existing LoginScreen */ }
@Composable fun RegisterScreen(onRegistered: () -> Unit, onBack: () -> Unit) { /* your existing RegisterScreen */ }
