# NeuroHawk UI/UX Audit — Phase 0
**Generated:** 2026-10-23  
**Repository HEAD:** 28c89e7  
**Auditor:** Antigravity Agent

---

## 1. Executive Summary

The existing codebase is a functional Android security application (package: com.example.minorproject) previously branded "ScamShield AI" / "SentinelX", now being rebranded to **NeuroHawk**. The backend intelligence engines (Phases 3-6) are substantially complete and behind feature flags. The **primary gap is the UI layer**: screens are disconnected from each other's data models, use different result presentation patterns, and do not surface the rich EvidenceReport, UrlIntelResult, or IncidentReport outputs that the domain engines produce.

---

## 2. File Inventory & Status

### 2.1 Active Screens

| Screen File | Size | Status | Issues |
|---|---|---|---|
| DashboardScreen.kt | 27 KB | ACTIVE | Hard-codes "ScamShield AI"; ShieldStatusCard says "Protection Active" unconditionally; no incident card; stats hard-codes response time |
| ChatScreen.kt | 10 KB | ACTIVE | Header shows "ScamShield AI"; result is flat text bubble with no structured evidence; no URL details expansion |
| LinkScannerScreen.kt | 13 KB | ACTIVE | ScanResultCard only shows risk score + indicators; no UrlIntelResult domain identity section; no brand-mismatch display |
| QrScannerScreen.kt | 16 KB | ACTIVE | Calls QrAnalyzer (not UrlIntelligenceEngine for URL QRs); result screen differs from LinkScanner — inconsistent UX |
| HistoryScreen.kt | 12 KB | ACTIVE | Filter is only by RiskLevel, not by category (OTP/URL/QR/Incident); no incident link |
| SettingsScreen.kt | 24 KB | ACTIVE | Has flag toggles; shows "ScamShield" branding in several places |
| AppMonitorScreen.kt | 12 KB | ACTIVE | Functional, branding issue only |
| AppScannerScreen.kt | 16 KB | ACTIVE | Functional, branding issue only |
| AuthScreens.kt | 14 KB | ACTIVE | Functional |
| OnboardingScreen.kt | 8 KB | ACTIVE | Shows old branding |
| OverlayPreviewScreen.kt | 21 KB | ACTIVE | Preview of overlay — functional |
| FraudReportScreen.kt | 12 KB | ACTIVE | Functional |
| TrustedContactsScreen.kt | 16 KB | ACTIVE | Functional |
| RiskTrendsScreen.kt | 12 KB | ACTIVE | Functional |

### 2.2 Active ViewModels

| ViewModel | Status | Notes |
|---|---|---|
| ChatViewModel.kt | ACTIVE | Correctly calls UnifiedThreatEngine.analyze() + EvidenceReasoningEngine.reason() when flag ON |
| LinkScannerViewModel.kt | ACTIVE | Calls UrlAnalyzer as base + UrlIntelligenceEngine when flag ON; merges results correctly |
| DashboardViewModel.kt | ACTIVE | Reads from ThreatManager (real data) |
| AppScannerViewModel.kt | ACTIVE | Functional |
| AuthViewModel.kt | ACTIVE | Functional |

### 2.3 Active Backend Engines

| Engine | Size | Status | Flag |
|---|---|---|---|
| UnifiedThreatEngine.kt | 44 KB | CANONICAL - DO NOT REPLACE | N/A (always runs) |
| UrlIntelligenceEngine.kt | 24 KB | Complete | URL_INTELLIGENCE_ENABLED (reads from prefs, defaults ON) |
| EvidenceReasoningEngine.kt | 17 KB | Complete | EVIDENCE_REASONING_ENABLED (reads from prefs, defaults ON) |
| CorrelationEngine.kt | 12 KB | Complete | CORRELATION_ENGINE_ENABLED (reads from prefs, defaults ON) |
| NeuroHawkFlags.kt | 4 KB | Complete | — |
| RealScanningEngine.kt | 15 KB | Active | — |

### 2.4 Dead / Duplicate Code (Do Not Touch Until Phase 7)

| File | Status |
|---|---|
| core/SystemCoordinator.kt etc. | DEAD — confirmed in CLEANUP_LOG |
| analytics/FraudInsightAnalyticsConsole.kt | DEAD |
| detectors/LinkSafetyDetector.kt | DEAD (replaced by UTE) |
| detectors/OTPScamDetector.kt | DEAD (replaced by UTE) |
| intelligence/AIRiskIntelligenceSystem.kt | Partially live — Chat used to call it; now ChatViewModel calls UTE |
| ai/UrlAnalyzer.kt | Still called by LinkScannerViewModel as base fallback |

---

## 3. Navigation & Bottom Bar

**Current bottom nav tabs:**
1. Shield (Dashboard)
2. Chat
3. Scanner (QR Scanner)
4. History
5. Settings

**Observations:**
- No dedicated "Incidents" tab — correlations exist in engine but have no UI home
- "Link Scanner" is not in bottom nav; only reachable from Dashboard quick action
- Incident detail screen does not exist
- URL Threat Details screen does not exist

**Proposed change:**
- Keep existing 5 bottom nav tabs unchanged
- Add "Incidents" as a sub-section accessible from History (filter tab)
- Add routes Screen.IncidentDetail and Screen.UrlThreatDetail as non-nav destinations
- Add Screen.LinkScanner accessible from Dashboard (already implemented) and from Chat result

---

## 4. Visual Theme Audit

### 4.1 Existing Color Palette
- DarkBackground = #0A0E1A (very dark navy)
- DarkSurface = #111827
- DarkCard = #1A2332
- DarkCardBorder = #243044
- ShieldGreen = #10B981 (primary accent)
- TealAccent = #14F5C5 (bright teal highlights)
- DangerRed = #EF4444
- WarningOrange = #F59E0B
- SafeGreen = #22C55E
- InfoBlue = #3B82F6

**Assessment:** Palette is solid and security-focused. PRESERVE with additions.

**New tokens to add:**
- UnknownGray = #6B7280 for UNKNOWN states
- LimitedBlue = #94A3B8 for LIMITED_ANALYSIS states
- VerifiedTeal = #0D9488 for VERIFIED_OFFICIAL

### 4.2 Typography
- Uses system default SansSerif — upgrade to Inter or Outfit (Google Fonts)
- Type scale is well-defined
- Missing: monospace token for domain/URL display

### 4.3 Branding Issues (ScamShield -> NeuroHawk)
- MainActivity.kt:184 — Splash screen title "ScamShield AI"
- ChatScreen.kt:72 — Header "ScamShield AI"
- ChatViewModel.kt:47 — Welcome message "ScamShield AI assistant"
- DashboardScreen.kt:128 — "SentinelX is actively monitoring"
- Multiple other string references

---

## 5. Functional Gap Analysis

### 5.1 Critical Gaps

| Gap | Impact | Proposed Fix |
|---|---|---|
| No unified result component | Chat/LinkScanner/QR show different result UIs | Create ThreatSummaryCard, EvidenceList, DomainIdentityCard |
| UrlIntelResult not displayed in LinkScanner | Domain identity/brand invisible | Extend ScanResultCard with domain section |
| EvidenceReport not displayed in Chat | Evidence/confidence invisible | Create EvidenceExpansionSection in ChatBubble |
| No OTP + URL fusion display | Combined assessment not shown | OtpUrlFusionCard composable |
| CorrelationEngine has no UI | IncidentReport never displayed | IncidentScreen, IncidentDetailScreen, IncidentTimeline |
| QR Scanner calls QrAnalyzer not UrlIntelligenceEngine | URL QRs not via canonical service | Wire QR URLs through LinkScannerViewModel.scanUrl() |
| No URL Threat Details screen | Domain identity details inaccessible | UrlThreatDetailScreen |
| ShieldStatusCard says "Protection Active" unconditionally | Misleading when service is OFF | Fix to read service state |
| History has no incident filter | Incidents not surfaced | Add "Incidents" filter tab |
| No assessment state vocabulary | Only SAFE/WARNING/DANGER | Add VERIFIED_OFFICIAL, SUSPICIOUS, HIGH_RISK_PHISHING, etc. |
| No loading/error/limited-analysis states | No "external checks unavailable" message | Add AnalysisState enum + state-specific UI |

### 5.2 Minor Gaps
- Response Time stat card hard-codes "<1s" — should use actual processingTimeMs
- History filter is risk level only — no category filter (OTP/URL/QR/Incident)
- Overlay text is generic — doesn't show EvidenceReport.headline

---

## 6. Duplicate Detection Paths

| Entry Point | Current Path | Target Path |
|---|---|---|
| Background monitoring | SentinelAccessibilityService -> UnifiedThreatEngine | CORRECT |
| Chat analysis | ChatViewModel -> UnifiedThreatEngine + EvidenceReasoningEngine | CORRECT |
| Link Scanner | LinkScannerViewModel -> UrlAnalyzer + UrlIntelligenceEngine | CORRECT |
| QR Scanner (URL payload) | QrAnalyzer.analyzeQr() -> own URL analysis | NEEDS FIX: use UrlIntelligenceEngine |
| QR Scanner (manual URL input) | No shared analysis | NEEDS FIX: use same service as LinkScanner |

---

## 7. Proposed Changes by Phase

### Phase 1 — Design System
1. Update Color.kt with new semantic tokens (UnknownGray, LimitedBlue, VerifiedTeal)
2. Update Type.kt to reference Inter font family via downloadable fonts
3. Update MainActivity.kt SplashScreen to show "NeuroHawk"
4. Update branding strings across ChatScreen, ChatViewModel, DashboardScreen, OnboardingScreen
5. Add AnalysisState sealed class for UI state handling

### Phase 2 — Reusable Components
New file: ui/components/ThreatComponents.kt containing:
- ThreatSummaryCard — overall assessment header with vocabulary
- EvidenceList — expandable evidence section
- DomainIdentityCard — org/domain/verification display
- OtpContextCard — OTP intent state display
- ConfidenceIndicator — confidence badge (HIGH/MODERATE/LOW/UNCERTAIN)
- IncidentTimeline — chronological event list
- RecommendedActionCard — action guidance
- AnalysisStateCard — loading/error/limited/unknown states
- RiskLevelChip — extended vocabulary chip

### Phase 3 — Shared Analysis Flow
1. QrScannerScreen: URL QR payloads routed through LinkScannerViewModel.scanUrl()
2. QR result display uses same UrlAnalysisResultCard as LinkScanner
3. ChatScreen result uses ThreatSummaryCard for structured display

### Phase 4 — OTP + URL Combined Assessment
1. Extend ChatViewModel to produce fused result when OTP + URL both detected
2. Implement OtpUrlFusionCard composable
3. Map UTE OTP rules to OtpIntentState display enum

### Phase 5 — Incident UI
1. IncidentDetailScreen.kt — full incident view
2. Add "Incidents" filter to HistoryScreen
3. Wire CorrelationEngine results through ThreatManager for UI consumption
4. IncidentTimeline composable
5. Add Screen.IncidentDetail navigation route

### Phase 6 — Evidence Reasoning Display
1. ChatBubble extended to show EvidenceReport layers
2. LinkScannerScreen ScanResultCard shows UrlIntelResult details
3. UrlThreatDetailScreen.kt — full domain intelligence view

### Phase 7 — QA (Build + Test)
Run assembleDebug, verify each acceptance test manually

---

## 8. Acceptance Test Readiness

| Test | Current State |
|---|---|
| A: Verified official URL | Engine returns OFFICIAL_VERIFIED; UI does not display it |
| B: Brand impersonation | Engine detects it; UI shows generic indicator only |
| C: Legitimate OTP | OTP negation fix (976c7b7) in UTE; tested in Python |
| D: OTP + suspicious URL | Engine handles separately; no fused UI display yet |
| E: Unknown domain | Engine returns UNKNOWN; UI shows generic risk score only |
| F: Shared URL across Chat/Link/QR | Chat and LinkScanner correct; QR still uses own analyzer |
| G: Cross-app sequence | CorrelationEngine produces incidents; no UI exists |
| H: Legitimate multi-app sequence | Engine handles; no UI exists to verify |
| I: Feature flags disabled | Existing path preserved; UTE works independently |

---

## 9. Stop Conditions

- NEVER modify UnifiedThreatEngine.kt scoring logic during Phases 1-6
- NEVER delete dead packages without user confirmation
- NEVER push to remote without user permission
- NEVER claim a feature works end-to-end unless actually tested on device

---

*End of UI_UX_AUDIT.md — Phase 0 complete.*
