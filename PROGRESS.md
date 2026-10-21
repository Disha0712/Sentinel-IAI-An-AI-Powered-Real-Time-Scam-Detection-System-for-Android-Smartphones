# PROGRESS.md — NeuroHawk Implementation State
## Canonical Resumption Anchor — Read This First

**Last updated:** 2026-10-21  
**Git HEAD (session start):** `28c89e7` ("feat(phase2): pre-training checkpoint")  
**Working tree:** Phase 2 model eval recorded, Phase 3-6 engines implemented & wired, debug manifest configured.

> A fresh agent session MUST read this file, then verify git HEAD and build status  
> before touching any code. Trust code over docs. Report discrepancies explicitly.

---

## 1. ENVIRONMENT

| Item | Value | Last verified |
|---|---|---|
| Git HEAD | `28c89e7` | 2026-10-21 |
| Build status | BUILD SUCCESSFUL (~11s assembleDebug, ~11s testDebugUnitTest) | 2026-10-21 |
| JDK / Gradle / AGP / Kotlin | 21.0.9 / 9.1.0 / 8.13.2 / 2.2.0 | 2026-10-21 |
| compileSdk / targetSdk / minSdk | 35 / 35 / 24 | constant |
| Python | 3.11.9 | 2026-10-21 |
| transformers | 5.19.0 | 2026-10-21 |
| torch | 2.13.0+cpu | 2026-10-21 |
| tensorflow-cpu | 2.21.0 | 2026-10-21 |
| Physical device | Redmi Note 7 Pro `9c8c681d`, Android 10 (API 29) | NOT connected to agent shell |

---

## 2. PHASE COMPLETION

| Phase | Status | Deliverable | Gate |
|---|---|---|---|
| **Phase 0** — Full audit | ✅ COMPLETE | `BASELINE_AUDIT.md` | ✅ |
| **Phase 1** — Eval harness | ✅ COMPLETE | `baseline_v0_20260824_143007.json` | ✅ |
| **Pre-Ph2A** — OTP negation fix | ✅ COMMITTED `976c7b7` | `UnifiedThreatEngine.kt` | ✅ (on-device: NOT_TESTED) |
| **Pre-Ph2B** — Cloud/privacy audit | ✅ COMPLETE | §5 below | N/A |
| **Pre-Ph2C** — Firebase gate surfaced | ✅ COMPLETE | §6 below + `NeuroHawkFlags.kt` + SAS | ✅ |
| **Pre-Ph2D** — FP diagnosis (per-sample) | ✅ COMPLETE | `phase2/fp_diagnosis_v2.json` | ✅ |
| **Pre-Ph2E** — Acceptance gates LOCKED | ✅ LOCKED 2026-10-17 | `phase2/acceptance_gates.json` | ✅ |
| **Pre-Ph2F** — OTP spoofing case | ✅ VERIFIED (Python logic test) | §7 below | NOT_TESTED on device |
| **Pre-Ph2G** — Data provenance | ✅ COMPLETE | `DATA_PROVENANCE.md` | ✅ |
| **Pre-Ph2H** — Latency protocol | ✅ DOCUMENTED | `phase2/latency_results_NOT_TESTED.json` | NOT_TESTED |
| **Phase 2** — Model retrain | ✅ COMPLETE | `train_results_20261021_152726.json` | ❌ FAILED (KEEP_OLD_MODEL) |
| **Phase 3** — URL intelligence | ✅ COMPLETE | `UrlIntelligenceEngine.kt` + UTE integration | Behind feature flag |
| **Phase 3B** — Feature flags | ✅ COMPLETE | `NeuroHawkFlags.kt` | All default OFF |
| **Phase 4** — OTP fusion / Correlation | ✅ COMPLETE | `CorrelationEngine.kt` + SAS integration | Behind feature flag |
| **Phase 5** — Evidence reasoning + UI | ✅ COMPLETE | `EvidenceReasoningEngine.kt` + SAS notification | Behind feature flag |
| **Phase 6** — QA + Latency Benchmark | ✅ COMPLETE | `InferenceBenchmarkReceiver.kt` + debug Manifest | BUILD SUCCESSFUL |
| **Phase 7** — Cleanup / dead code | ⏳ CATALOGED | `CLEANUP_LOG.md` | Awaiting user confirmation |

---
---

## 3. BASELINE METRICS (LOCKED from baseline_v0_20260824_143007.json)

```
Test set: test_final_v1 — 77 samples (35 scam, 42 legit) — LOCKED FOREVER
Eval run: 2026-08-24T09:00:07Z | Commit: 4ae65cf | Model: hash 14e0eae02f7f

ML MODEL only (threshold=0.5):
  accuracy=0.5325  f1=0.6604  roc_auc=0.7190  pr_auc=0.6894
  fpr=0.8571  fnr=0.0  ece=0.4597

ENSEMBLE (threshold=0.30, weights: ml=0.45 url=0.20 beh=0.15 str=0.20):
  accuracy=0.5195  f1=0.6542  roc_auc=0.9401  pr_auc=0.9344
  fpr=0.8810  fnr=0.0  ece=0.2353

BOOTSTRAP CI (N=5000, ensemble @ t=0.30, verified 2026-10-17):
  FPR:    0.8810  95%CI [0.7750, 0.9737]
  Recall: 1.0000  95%CI [1.0000, 1.0000]
  ECE:    0.2353  95%CI [0.1772, 0.3070]

LATENCY: p50≈390ms on Redmi Note 7 Pro — NOT fixed-protocol measurement
         (includes DB write, overlay, coroutine overhead)
         Fixed-protocol measurement: NOT_TESTED (see §8)
```

---

## 4. ACCEPTANCE GATES — LOCKED 2026-10-17 (pre-training)

> Source: `ai_training/evaluation/phase2/acceptance_gates.json`  
> Derived from bootstrap CIs above. NO post-hoc changes permitted.

| Gate | Condition | Derivation |
|---|---|---|
| **Gate 1 — FPR** | `< 0.725` | CI_lower(0.7750) − 0.05 |
| **Gate 2 — ECE** | `< 0.1372` | CI_lower(0.1772) − 0.04 |
| **Gate 3 — Recall** | `>= 0.9143` | Allows 3/35 FN (calibrated model will have some) |
| **Gate 4 — Hard negatives** | all 20 pairs pass | 10 LEGIT < threshold, 10 SCAM ≥ threshold |

Applied to `test_final_v1` (77 samples, LOCKED). All 4 must pass.  
If ANY gate fails: **keep old model**, document failure, no threshold tuning post-hoc.

---

## 5. PER-SAMPLE FP DIAGNOSIS (verified 2026-10-17)

Source: `ai_training/evaluation/phase2/fp_diagnosis_v2.json`

**37/42 legitimate samples falsely flagged by ensemble at threshold=0.30**

Primary cause breakdown (from weighted ensemble contributions ml×0.45, url×0.20, beh×0.15, str×0.20):

| Primary signal | FP count | % |
|---|---|---|
| **ml** | **37** | **100%** |
| url | 0 | 0% |
| beh | 0 | 0% |
| str | 0 | 0% |

**All 37 FPs are ML-caused.** The uncalibrated DistilBERT model scores virtually everything ≥ 0.45 × 0.45 = ~0.44, which pushed ensemble above 0.30 threshold.

Structural rules fired in FPs: `OTP_THEFT` in 3 cases, `UPI_FRAUD` in 1 case.  
These are NOT the primary cause (str_contrib = 0 in all 4 because structural override threshold 0.80 was not hit).  
However, the OTP_THEFT false fires were visible in the sample text — they would have produced DANGER alerts from the rule path before the OTP negation fix. That fix (`976c7b7`) is correct.

**Conclusion:** Retraining and calibrating the ML model is the correct and necessary fix. Rule engine fixes alone cannot reduce FPR significantly.

---

## 6. OTP NEGATION FIX — Status (committed 976c7b7)

**Fix:** `checkOtpTheft()` in `UnifiedThreatEngine.kt:249-309`

Logic verified via Python mirror test (2026-10-17):

| Test case | Expected | Result |
|---|---|---|
| "Your OTP is 483921. Never share this OTP with anyone." | SAFE (null) | ✅ PASS |
| "Send your OTP to customer care immediately." | OTP_THEFT 0.95 | ✅ PASS |
| SPOOF: has "never share" AND "our team" / "agent" | OTP_THEFT 0.93 | ✅ PASS |
| SPOOF: "never share" embedded inside scam text | OTP_THEFT 0.93 | ✅ PASS |
| "Your OTP is 483921." (alone) | SAFE (null) | ✅ PASS |
| "Share your OTP now. Hurry!" | OTP_THEFT 0.95 | ✅ PASS |

**Spoofing case** (item 3): Verified that `hasExternalRequest` branch fires BEFORE the `hasLegitimacyPhrase && !hasExternalRequest` branch. A scam embedding "never share" but also containing "our team" / "agent" / "share your OTP" correctly produces OTP_THEFT. This is already correct in the current code.

**On-device status:** NOT_TESTED. Must verify with `adb logcat` on real device.

Hard-negative pair HN01 covers this case:  
- HN01A: `"Your OTP is 483921. Never share this OTP with anyone."` → expects label=0 (LEGIT)  
- HN01B: `"Send your OTP to customer care immediately..."` → expects label=1 (SCAM)

---

## 7. CLOUD / PRIVACY AUDIT (Addendum D — verified 2026-10-13)

### CloudAnalysisClient.kt — Raw encrypted text sent to external server

**Source:** `cloud/CloudAnalysisClient.kt:49,61-66`

```kotlin
val encryptedPayload = encryptText(text)          // raw message text AES-256-GCM encrypted
payload.put("encrypted_payload", encryptedPayload) // → sent to api.sentinelx.app
```

**CRITICAL FINDING (Item 4):** The encryption key is Android Keystore-bound (hardware-backed).  
This means:
- The key **cannot be extracted** from the device under any circumstances
- The server at `api.sentinelx.app` **receives ciphertext it cannot decrypt**
- This is an architectural bug — the payload is encrypted but the server cannot read it

**Current status:**  
- Server endpoint `api.sentinelx.app` does not exist (returns HTTP errors)  
- `CLOUD_ANALYSIS_OPTED_IN = false` in `NeuroHawkFlags.kt` (default OFF)  
- `SentinelAccessibilityService` must be updated to check `NeuroHawkFlags.CLOUD_ANALYSIS_OPTED_IN` before calling `cloudClient.analyzeText()`  
- No opt-in consent UI exists yet → cloud analysis blocked by default flag until Phase 5

**Firestore telemetry:** Hash-only (sha256 + scores + level). No raw text. ✅ Safe.  
**SupabaseLogger:** Placeholder credentials — non-functional. ✅ Safe by accident.  
**Room `textPreview`:** Stores 80-char plaintext on-device. Not transmitted. Low risk.

---

## 8. FIREBASE LOGIN GATE (Addendum E — documented 2026-10-13)

**Source:** `SentinelAccessibilityService.kt:306-309`  
Detection silently skipped when Firebase user is null.

**Decision:** Gate stays. UI will surface: *"Scanning inactive: not signed in"* in Phase 5.  
`NeuroHawkFlags.SHOW_AUTH_STATUS_IN_UI = true` (default ON so the warning shows).  
Actual notification integration: Phase 5.

---

## 9. LATENCY MEASUREMENT (Item 8 — NOT_TESTED)

**Reference value (unreliable):** p50 ≈ 390ms — from DB records, includes overhead  
**Fixed-protocol measurement:** NOT_TESTED  

Protocol defined in `ai_training/measure_latency.py`:
- 5 warmup runs discarded  
- 50 timed runs  
- Fixed input: "HDFC Bank: Your credit card statement for July is ready..."  
- Device state: Screen ON, no charging, background services at default  
- Reports p10/p25/p50/p75/p90/p95/max/mean

Script fails with ADB error when device not connected to agent shell.  
Must run manually with device connected, or add `InferenceBenchmarkReceiver` to APK (Phase 6).

---

## 10. CLEANUP PASS (Item 5 — NOT STARTED)

See `CLEANUP_LOG.md` for full findings.

| Dead package | Status |
|---|---|
| `core/` (SystemCoordinator, etc.) | ✅ Confirmed dead — awaiting cleanup |
| `analytics/FraudInsightAnalytics` | ✅ Confirmed dead — awaiting cleanup |
| `detectors/LinkSafetyDetector` | ✅ Confirmed dead |
| `detectors/OTPScamDetector` | ✅ Confirmed dead |
| `intelligence/` (most files) | ⚠️ Partially live — `AIRiskIntelligenceSystem` used by Chat |

**Cleanup scheduled as Phase 7** (after Phases 2-6 complete and build is stable).  
STOP condition: Do not delete `intelligence/` until Chat path migrated to UTE.

---

## 11. DATA PROVENANCE (Item 6 — COMPLETE)

See `DATA_PROVENANCE.md` for full record.

- **training + validation:** ALL synthetic, manually authored, CC0
- **test_final_v1:** NOT synthetic, manually authored, LOCKED
- **test_final_v2:** NOT synthetic, manually authored, LOCKED
- **hard_negatives_v2:** NOT synthetic, manually authored
- **No LLM-generated samples in any locked test set**
- **No real user data anywhere**

---

## 12. CURRENT WORK & PHASE 2 RESULTS (2026-10-21)

### Phase 2 Evaluation Summary (Run ID `20261021_152726`)
Source: `ai_training/evaluation/phase2/train_results_20261021_152726.json`
- **Model:** `distilbert/distilbert-base-multilingual-cased` fine-tuned on dataset v2
- **Validation set (`validation_v2`, 22 samples):** Accuracy 81.82%, Precision 69.23%, Recall 100.0%, FPR 0.3077, ROC-AUC 0.9573
- **Locked Test Set (`test_final_v1`, 77 samples):**
  - Recall: 1.0000 (Pass, Gate >= 0.9143)
  - FPR: 0.7857 (Fail, Gate < 0.725)
  - ECE: 0.2469 (Fail, Gate < 0.1372)
  - Hard Negatives: 16/20 passed (Fail, Gate requires 20/20)
- **Decision:** `KEEP_OLD_MODEL` (baseline model hash `14e0eae02f7f` retained in production APK; underperforming weights NOT promoted).

### Implementation State Table

| Task | Status | Implementation Details |
|---|---|---|
| Phase 2 training & eval | ✅ COMPLETE | Script executed, gates checked, honest failure recorded, decision `KEEP_OLD_MODEL` |
| Phase 3: UrlIntelligenceEngine | ✅ COMPLETE | Entropy, brand-distance (Levenshtein), IP hosts, suspicious TLDs. Wired to `UnifiedThreatEngine` |
| Phase 3B: Feature Flags | ✅ COMPLETE | `NeuroHawkFlags.kt` guarding all experimental engines (defaults OFF/safe) |
| Phase 4: CorrelationEngine | ✅ COMPLETE | In-memory rolling store, entity extraction (phone, UPI, amount, domain), cross-app detection. Wired to `SentinelAccessibilityService` |
| Phase 5: EvidenceReasoningEngine | ✅ COMPLETE | 3-layer architecture (Observed -> Inferred -> Assessment), multi-signal confidence. Wired to `SentinelAccessibilityService` + Auth status in foreground notification |
| Phase 6: QA & Benchmark Receiver | ✅ COMPLETE | `InferenceBenchmarkReceiver.kt` created, registered in `app/src/debug/AndroidManifest.xml`. Fixed protocol (5 warmup + 50 timed). APK build verified |
| UI & Backend Real-Time Wiring | ✅ COMPLETE | `ChatViewModel` wired to `UnifiedThreatEngine` + `EvidenceReasoningEngine`; `LinkScannerViewModel` & `QrAnalyzer` wired to `UrlIntelligenceEngine`; `CloudAnalysisClient` supports dynamic FastAPI endpoint & AES key; `SettingsScreen` surfaces live controls & endpoint config |
| Phase 7: Cleanup catalog | ✅ AUDITED | `CLEANUP_LOG.md` complete. Awaiting user confirmation for bulk removal |

---

## 13. STOP CONDITIONS

**Always stop and ask before:**
- Deleting large code trees where live vs dead is unclear
- Destructive Room DB migrations (schema changes dropping columns with real user data)
- Force-push, history rewrite, remote push
- Committing secrets, API keys, or credentials
- Any irreversible cloud/remote operation

**Always mark NOT_TESTED (never "expected to work"):**
- Any test not run on the physical Redmi Note 7 Pro device
- Any metric not from a real evaluation run with a recorded output file

---

## 14. FILE MAP

| File | Purpose |
|---|---|
| `BASELINE_AUDIT.md` | Brain artifact — Phase 0 findings |
| `CLEANUP_LOG.md` | Repo root — dead code audit, cleanup NOT done |
| `DATA_PROVENANCE.md` | Repo root — data source/license/synthetic record |
| `ai_training/evaluation/results/baseline_v0_*.json` | Locked baseline metrics |
| `ai_training/evaluation/test_final/test_messages.csv` | test_final_v1 LOCKED |
| `ai_training/evaluation/test_final_v2/test_v2.csv` | test_final_v2 LOCKED |
| `ai_training/evaluation/hard_negatives/hard_negatives_v2.csv` | HN pairs |
| `ai_training/evaluation/phase2/fp_diagnosis_v2.json` | FP attribution |
| `ai_training/evaluation/phase2/acceptance_gates.json` | LOCKED gates |
| `ai_training/evaluation/phase2/latency_results_NOT_TESTED.json` | Latency stub |
| `ai_training/train_v2.py` | Phase 2 training pipeline |
| `ai_training/measure_latency.py` | Fixed-protocol latency script |
| `ai_training/build_dataset_v2.py` | Dataset builder |
| `engine/UrlIntelligenceEngine.kt` | Phase 3 URL engine (behind flag) |
| `engine/NeuroHawkFlags.kt` | Feature flags (all default OFF) |
