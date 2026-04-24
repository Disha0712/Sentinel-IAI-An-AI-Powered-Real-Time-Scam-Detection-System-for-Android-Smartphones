package com.example.minorproject.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(val route: String) {
    object Dashboard : Screen("dashboard")
    object Chat : Screen("chat")
    object LinkScanner : Screen("link_scanner")
    object QrScanner : Screen("qr_scanner")
    object History : Screen("history")
    object Settings : Screen("settings")
    object Login : Screen("login")
    object Signup : Screen("signup")
    object AppMonitor : Screen("app_monitor")
    object TrustedContacts : Screen("trusted_contacts")
    object FraudReport : Screen("fraud_report")
    object Onboarding : Screen("onboarding")
    object OverlayPreview : Screen("overlay_preview")
    object RiskTrends : Screen("risk_trends")
    object CategoryMap : Screen("category_map")
    object AppScanner : Screen("app_scanner")
}

data class BottomNavItem(
    val label: String,
    val route: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

val bottomNavItems = listOf(
    BottomNavItem("Shield", Screen.Dashboard.route, Icons.Filled.Security, Icons.Outlined.Security),
    BottomNavItem("Chat", Screen.Chat.route, Icons.Filled.Chat, Icons.Outlined.Chat),
    BottomNavItem("Scanner", Screen.QrScanner.route, Icons.Filled.QrCodeScanner, Icons.Outlined.QrCodeScanner),
    BottomNavItem("History", Screen.History.route, Icons.Filled.History, Icons.Outlined.History),
    BottomNavItem("Settings", Screen.Settings.route, Icons.Filled.Settings, Icons.Outlined.Settings)
)
