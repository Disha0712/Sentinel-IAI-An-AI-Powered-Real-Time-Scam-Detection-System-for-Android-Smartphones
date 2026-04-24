# SentinelX — Full Code Audit + Missing Files
# Generated after reviewing all 9 files from your zip

---

## ✅ WHAT YOU ALREADY HAVE (GOOD CODE — KEEP IT)

| File | Status | Quality |
|------|--------|---------|
| SentinelXAccessibilityService.kt | ✅ Keep | Excellent — app-specific extraction, behavior scoring |
| SentinelXInferenceEngine.kt | ✅ Keep with 2 fixes | Real TFLite, real softmax, raw logit logging |
| RiskScoringEngine (inside RiskScoringOverlay.kt) | ✅ Keep | Clean weighted formula |
| OverlayService (Compose UI) | ✅ Keep | Real 3-state Compose overlay |
| AndroidManifest.xml (inside AndroidConfig.kt) | ✅ Keep | All permissions correct |
| build.gradle (inside AndroidConfig.kt) | ✅ Keep | All deps correct |
| DetectionDatabase.kt (inside AndroidConfig.kt) | ✅ Keep | Room schema correct |
| train_model.py | ✅ Keep | Real DistilBERT training |
| export_model.py | ✅ Keep | Real export pipeline |
| Dockerfile + docker-compose + nginx | ✅ Keep | Production-grade |

---

## ❌ CRITICAL PROBLEMS FOUND

### Problem 1 — NO FIREBASE AUTH (Highest Priority)
**Files affected:** Everything
There is ZERO Firebase authentication in the entire codebase.
The backend uses custom JWT (`JWT_SECRET`). The Android side uses `device_token` from plain SharedPreferences.
This means:
- Anyone can call your backend without logging in
- No email verification enforcement
- No Firestore user document
- No session management

**Fix needed:** Full Firebase Auth implementation (see new files below)

---

### Problem 2 — KEYWORD RULES IN classifyThreat() (VIOLATES YOUR OWN RULE)
**File:** SentinelXInferenceEngine.kt, lines 293–300
```kotlin
// THIS IS KEYWORD DETECTION — MUST BE REMOVED
lower.contains("otp") || lower.contains("one time") -> ThreatCategory.OTP_HARVEST
lower.contains("invest") || lower.contains("profit") -> ThreatCategory.INVESTMENT_FRAUD
```
This is fine for CATEGORY LABELING after detection, but you said "no keyword rules".
**Fix:** Move category classification to the cloud backend response. Backend should return the category from its transformer model, not keywords on-device.

---

### Problem 3 — BROKEN ENCRYPTION KEY
**File:** RiskScoringOverlay.kt (CloudAnalysisClient), lines 485–487
```kotlin
key?.encoded ?: ByteArray(32)  // ZERO BYTES = NO ENCRYPTION
ByteArray(32)                   // ZERO BYTES = NO ENCRYPTION
```
This fallback creates a 32-byte array of zeros. AES-256-GCM with an all-zero key is NOT encryption.
**Fix:** Proper Android Keystore key generation (see fixed CloudAnalysisClient below)

---

### Problem 4 — BACKEND DOESN'T VERIFY FIREBASE TOKENS
**File:** backend_main.py
Backend uses `JWT_SECRET` custom tokens. It never touches Firebase Admin SDK.
Your Android app has no way to get this custom JWT token anyway — there's no login flow.
**Fix:** Replace JWT with Firebase Admin SDK token verification (see new backend_firebase.py)

---

### Problem 5 — NO SUPABASE LOGGING
**Files affected:** Nothing logs to Supabase
Only Room (local SQLite) is used. Your dashboard has no way to pull real threat counts from a server.
**Fix:** SupabaseLogger.kt (new file below)

---

### Problem 6 — MISSING FILES (App will crash without these)
- `SentinelXApp.kt` — Application class (referenced in Manifest as `.SentinelXApp`)
- `MainActivity.kt` — Entry point with auth gate
- `BootReceiver.kt` — Referenced in Manifest
- `FeedbackService.kt` — Referenced in OverlayService.kt but not created

---

### Problem 7 — numThreads = 4 (Battery Drain)
**File:** SentinelXInferenceEngine.kt
```kotlin
val cpuOptions = Interpreter.Options().apply { numThreads = 4 }
```
4 threads for a background accessibility service = excessive battery drain.
**Fix:** Change to `numThreads = 2`

---

### Problem 8 — Certificate Pinning Placeholder
**File:** RiskScoringOverlay.kt (CloudAnalysisClient)
```kotlin
.add("api.sentinelx.app", "sha256/REPLACE_WITH_YOUR_CERT_HASH")
```
This will CRASH the app on first network request.
**Fix:** Either get real cert hash, or remove cert pinning until you have your domain.
