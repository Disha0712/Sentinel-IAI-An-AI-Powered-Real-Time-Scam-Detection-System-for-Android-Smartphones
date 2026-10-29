package com.example.minorproject.ui.theme

import androidx.compose.ui.graphics.Color

// NeuroHawk Dark Theme Palette
val DarkBackground = Color(0xFF0A0E1A)
val DarkSurface = Color(0xFF111827)
val DarkCard = Color(0xFF1A2332)
val DarkCardBorder = Color(0xFF243044)
val SurfaceVariant = Color(0xFF1E293B)
val SurfaceElevated = Color(0xFF253248)

// Primary Accent — Teal/Shield Green
val ShieldGreen = Color(0xFF10B981)
val TealAccent = Color(0xFF14F5C5)
val TealGlow = Color(0x4014F5C5)
val ShieldGreenDark = Color(0xFF059669)

// Risk Colors
val DangerRed = Color(0xFFEF4444)
val DangerRedBg = Color(0x33EF4444)
val WarningOrange = Color(0xFFF59E0B)
val WarningOrangeBg = Color(0x33F59E0B)
val SafeGreen = Color(0xFF22C55E)
val SafeGreenBg = Color(0x3322C55E)
val InfoBlue = Color(0xFF3B82F6)

// Text Colors
val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFF9CA3AF)
val TextMuted = Color(0xFF6B7280)
val TextAccent = Color(0xFF14F5C5)

// Gradient Colors
val GradientStart = Color(0xFF10B981)
val GradientEnd = Color(0xFF14F5C5)

// Status Bar
val StatusBarColor = Color(0xFF070B14)

// NeuroHawk Extended Status Vocabulary
val VerifiedTeal = Color(0xFF0D9488)       // VERIFIED_OFFICIAL domain
val VerifiedTealBg = Color(0x220D9488)
val UnknownGray = Color(0xFF6B7280)        // UNKNOWN / unverified state
val UnknownGrayBg = Color(0x226B7280)
val LimitedBlue = Color(0xFF94A3B8)        // LIMITED_ANALYSIS / no network
val LimitedBlueBg = Color(0x2294A3B8)
val SuspiciousAmber = WarningOrange        // alias for SUSPICIOUS state
val SuspiciousAmberBg = WarningOrangeBg
val ImpersonationOrange = Color(0xFFEA580C) // POSSIBLE_BRAND_IMPERSONATION
val ImpersonationOrangeBg = Color(0x33EA580C)
val PhishingRed = DangerRed               // HIGH_RISK_PHISHING
val PhishingRedBg = DangerRedBg
val OtpTheftRed = Color(0xFFDC2626)        // OTP_THEFT specifically
val OtpTheftRedBg = Color(0x33DC2626)

// Surface elevation tokens for depth
val SurfaceDepth1 = Color(0xFF141D2E)
val SurfaceDepth2 = Color(0xFF1A2332)
val SurfaceDepth3 = Color(0xFF1E2A3D)