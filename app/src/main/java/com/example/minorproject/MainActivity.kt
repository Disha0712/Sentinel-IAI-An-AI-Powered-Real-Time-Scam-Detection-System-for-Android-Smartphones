package com.example.minorproject

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.minorproject.data.ThreatManager
import com.example.minorproject.navigation.Screen
import com.example.minorproject.navigation.bottomNavItems
import com.example.minorproject.ui.screens.*
import com.example.minorproject.analytics.FraudInsightAnalyticsConsole
import com.example.minorproject.ui.theme.*
import com.example.minorproject.viewmodel.AuthViewModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize ThreatManager with real data persistence
        ThreatManager.initialize(applicationContext)

        // Auto-request overlay permission if not granted
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }

        // Request battery optimization exemption — keeps service alive in background
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = getSystemService(android.os.PowerManager::class.java)
            if (pm != null && !pm.isIgnoringBatteryOptimizations(packageName)) {
                try {
                    @Suppress("BatteryLife")
                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                    intent.data = Uri.parse("package:$packageName")
                    startActivity(intent)
                } catch (_: Exception) { }
            }
        }

        // Global crash handler — logs instead of silent crash
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            android.util.Log.e("NeuroHawk", "Uncaught exception on ${thread.name}", throwable)
            defaultHandler?.uncaughtException(thread, throwable)
        }

        try {
            enableEdgeToEdge()
        } catch (_: Exception) {
            // Some devices don't support edge-to-edge
        }

        setContent {
            ScamShieldTheme {
                ScamShieldApp()
            }
        }
    }
}

@Composable
fun ScamShieldApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("sentinelx_prefs", android.content.Context.MODE_PRIVATE)
    }

    var showSplash by remember { mutableStateOf(true) }
    var showOnboarding by remember { mutableStateOf(false) }
    val hasSeenOnboarding = remember { prefs.getBoolean("has_seen_onboarding", false) }

    if (showSplash) {
        SplashScreen(onFinished = {
            showSplash = false
            if (!hasSeenOnboarding) {
                showOnboarding = true
            }
        })
        return
    }

    if (showOnboarding) {
        OnboardingScreen(onFinish = {
            showOnboarding = false
            prefs.edit().putBoolean("has_seen_onboarding", true).apply()
        })
        return
    }

    MainApp()
}

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val scale = remember { Animatable(0f) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        scale.animateTo(1f, animationSpec = tween(800, easing = FastOutSlowInEasing))
        alpha.animateTo(1f, animationSpec = tween(600))
        delay(1200)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(DarkBackground, DarkSurface, DarkBackground)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.scale(scale.value)
        ) {
            // Animated shield
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                ShieldGreen.copy(alpha = 0.3f),
                                Color.Transparent
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .background(ShieldGreen.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Security,
                        contentDescription = null,
                        tint = ShieldGreen,
                        modifier = Modifier.size(48.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                "NeuroHawk",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary.copy(alpha = alpha.value)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "Real-Time Digital Threat Protection",
                fontSize = 14.sp,
                color = TextSecondary.copy(alpha = alpha.value)
            )
        }
    }
}

@Composable
fun MainApp() {
    val navController = rememberNavController()
    val authViewModel: AuthViewModel = viewModel()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val showBottomBar = currentRoute in listOf(
        Screen.Dashboard.route,
        Screen.Chat.route,
        Screen.QrScanner.route,
        Screen.History.route,
        Screen.Settings.route
    )

    // Auth gate
    if (!authViewModel.isLoggedIn.value) {
        var showLogin by remember { mutableStateOf(true) }
        if (showLogin) {
            LoginScreen(
                authViewModel = authViewModel,
                onNavigateToSignup = { showLogin = false }
            )
        } else {
            SignupScreen(
                authViewModel = authViewModel,
                onNavigateToLogin = { showLogin = true }
            )
        }
        return
    }

    Scaffold(
        containerColor = DarkBackground,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = DarkSurface,
                    contentColor = TextPrimary,
                    tonalElevation = 0.dp,
                    modifier = Modifier.background(DarkSurface)
                ) {
                    bottomNavItems.forEach { item ->
                        val isSelected = currentRoute == item.route
                        NavigationBarItem(
                            icon = {
                                Icon(
                                    imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label,
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            label = {
                                Text(
                                    item.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            selected = isSelected,
                            onClick = {
                                navController.navigate(item.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ShieldGreen,
                                selectedTextColor = ShieldGreen,
                                unselectedIconColor = TextMuted,
                                unselectedTextColor = TextMuted,
                                indicatorColor = ShieldGreen.copy(alpha = 0.12f)
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Dashboard.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Screen.Dashboard.route) {
                DashboardScreen(
                    onNavigateToChat = {
                        navController.navigate(Screen.Chat.route) { launchSingleTop = true }
                    },
                    onNavigateToScanner = {
                        navController.navigate(Screen.LinkScanner.route) { launchSingleTop = true }
                    },
                    onNavigateToOverlayPreview = {
                        navController.navigate(Screen.OverlayPreview.route) { launchSingleTop = true }
                    },
                    onNavigateToAppScanner = {
                        navController.navigate(Screen.AppScanner.route) { launchSingleTop = true }
                    }
                )
            }
            composable(Screen.Chat.route) {
                ChatScreen()
            }
            composable(Screen.LinkScanner.route) {
                LinkScannerScreen()
            }
            composable(Screen.QrScanner.route) {
                QrScannerScreen(
                    onNavigateToLinkScanner = {
                        navController.navigate(Screen.LinkScanner.route) { launchSingleTop = true }
                    }
                )
            }
            composable(Screen.History.route) {
                HistoryScreen()
            }
            composable(Screen.Settings.route) {
                SettingsScreen(
                    authViewModel = authViewModel,
                    onNavigateToAppMonitor = {
                        navController.navigate(Screen.AppMonitor.route) { launchSingleTop = true }
                    },
                    onNavigateToTrustedContacts = {
                        navController.navigate(Screen.TrustedContacts.route) { launchSingleTop = true }
                    },
                    onNavigateToFraudReport = {
                        navController.navigate(Screen.FraudReport.route) { launchSingleTop = true }
                    }
                )
            }
            composable(Screen.AppMonitor.route) {
                AppMonitorScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.TrustedContacts.route) {
                TrustedContactsScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.FraudReport.route) {
                FraudReportScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.OverlayPreview.route) {
                OverlayPreviewScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.AppScanner.route) {
                AppScannerScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.RiskTrends.route) {
                RiskTrendsScreen(
                    analyticsConsole = FraudInsightAnalyticsConsole(),
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}