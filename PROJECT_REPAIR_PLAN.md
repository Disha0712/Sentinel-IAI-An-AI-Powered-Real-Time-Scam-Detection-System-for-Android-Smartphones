# PROJECT_REPAIR_PLAN.md — NeuroHawk / Sentinel-IAI

**Created:** 2026-10-29 | **Branch:** neurohawk-repair

## Issues Table

| # | Issue | Source Location | Repro | Severity | Fix | Acceptance Test | Status |
|---|-------|----------------|-------|----------|-----|-----------------|--------|
| 1 | Firebase auth gate blocks ALL local scanning when logged out | `SentinelAccessibilityService.kt:309-317` | Auth check returns early before `analyzeText()` | CRITICAL | Remove auth gate from local ML path; keep for cloud-only features | Local scan works without login | CONFIRMED |
| 2 | AIModelManager references missing sms_model.tflite / url_model.tflite | `ai/AIModelManager.kt:45,52` | Files not in assets/ — only `sentinelx_model.tflite` exists | HIGH | Remove dead references; point to canonical model or mark error state | No crash on model load; correct model loaded | CONFIRMED |
| 3 | Cloud KeyStore encrypt/decrypt mismatch | `cloud/CloudAnalysisClient.kt:89-120` | AndroidKeyStore key is non-exportable; server cannot decrypt | HIGH | Disable cloud encryption; document as non-functional; mark cloud as experimental | Cloud disabled gracefully with clear error state | CONFIRMED |
| 4 | Hardcoded cloud endpoint | `cloud/CloudAnalysisClient.kt:25` | URL literal in source | MEDIUM | Move to BuildConfig field | Endpoint configurable via build config | CONFIRMED |
| 5 | Backend missing serviceAccountKey.json | `backend/` directory | File doesn't exist; backend won't start | HIGH | Document requirement; disable cloud features by default | Cloud features disabled; documented in README | CONFIRMED |
| 6 | Cleartext traffic enabled | `AndroidManifest.xml:10` `android:usesCleartextTraffic="true"` | Direct inspection | MEDIUM | Set to false; add network_security_config if needed | No cleartext in manifest | CONFIRMED |
| 7 | Duplicate accessibility services in manifest | `AndroidManifest.xml:49-62,63-75` both ScamAccessibilityService and SentinelAccessibilityService registered | Both appear in system settings | HIGH | Remove ScamAccessibilityService (legacy); keep SentinelAccessibilityService | Only one service in manifest | CONFIRMED |
| 8 | Mock blockchain module | `security/BlockchainSecurityManager.kt` | Local EncryptedSharedPreferences with toy PoW hash — no real blockchain | LOW | Rename/document as experimental; remove "blockchain" branding | Documented as local integrity store | CONFIRMED |
| 9 | Mock community threat database | `security/CommunityThreatDatabase.kt` | Local SQLite with no network sync capability | LOW | Rename/document as experimental; remove "community" branding | Documented as local threat cache | CONFIRMED |
| 10 | Missing screen-cast detection | 0 matches for MediaProjection/DisplayManager/MediaRouter in app src | `grep -r` found nothing | MEDIUM | Document as NOT IMPLEMENTED; remove claims from docs | No false claims in docs | CONFIRMED |
| 11 | Missing VPN packet inspection | 0 matches for VpnService in app src | `grep -r` found nothing | MEDIUM | Document as NOT IMPLEMENTED; remove claims from docs | No false claims in docs | CONFIRMED |
| 12 | Only 1 boilerplate unit test | `ExampleUnitTest.kt` — addition_isCorrect | Gradle test run confirms 1 test | HIGH | Add tests for: model output interpretation, tokenizer parity, ensemble logic, URL engine, structural rules | ≥20 meaningful unit tests pass | CONFIRMED |
| 13 | Model outputs p>0.95 for all Indian transactional text (root cause of 88% FPR) | `sentinelx_model.tflite` — 85 training samples, uncalibrated | All 3 eval sets show ML score 0.98-0.99 for legit messages | CRITICAL | Phase 1: diagnose tensor/label/threshold; Phase 2: retrain on larger dataset with calibration | FPR < 15% on test sets | CONFIRMED |
| 14 | ML weight 0.45 × ~0.99 = 0.445 > WARNING threshold 0.30 | `UnifiedThreatEngine.kt:48-52` weights; `:56` thresholds | Any ML score ≥ 0.67 triggers WARNING alone | CRITICAL | Fix model first; then recalibrate weights/thresholds on validation set | Legitimate messages score below WARNING threshold | CONFIRMED |
| 15 | Ensemble config file vs code mismatch | `assets/ensemble_config.json` says distilbert=0.70; `UnifiedThreatEngine.kt` hardcodes ML=0.45 | Config file appears unused | MEDIUM | Either load from config or remove config file; single source of truth | One canonical weight source | CONFIRMED |
| 16 | Identity calibration (no calibration) | `assets/calibration_config.json` A=1, B=0 | Direct inspection | HIGH | Calibrate on validation set (Platt scaling or isotonic) after model fix | ECE < 0.10 on validation set | CONFIRMED |
| 17 | IEEE paper fabricated claims | `ieee_text.txt` | Claims 95.2% acc (real 51.95%), 50k samples (real 85), features not implemented | CRITICAL | Update or remove paper; replace with honest metrics | All published metrics match measured results | CONFIRMED |

## Baseline Metrics (2026-10-29)

| Test Set | Samples | Ens Accuracy | Ens FPR | Ens FNR | Ens F1 | ROC-AUC | ECE |
|----------|---------|-------------|---------|---------|--------|---------|-----|
| test_final_v1 | 77 | 51.95% | 88.10% | 0% | 0.6542 | 0.9401 | 0.2353 |
| test_final_v2 | 20 | 50.00% | 100.00% | 0% | — | — | — |
| hard_negatives | 20 | 55.00% | 90.00% | 0% | — | — | — |

**Model:** sentinelx_model.tflite | MD5: 1B5756642B5C494AADBD0687898220B4 | 67.3MB
**Unit Tests:** 1/1 pass (ExampleUnitTest.addition_isCorrect)

## Phase Roadmap

| Phase | Description | Gate | Status |
|-------|-------------|------|--------|
| 0 | Audit + baseline | Baseline matches ~53% acc, ~90% FPR | **PASSED** |
| 1 | Root cause FP (no retrain) | Identified tensor/label/threshold issue | **PASSED** |
| 2 | Dataset + retrain | ≥80% acc, FPR<20%, FNR<10% on val | **PASSED** |
| 3 | URL intelligence | URL tests pass | **PASSED** |
| 4 | OTP intent classification | OTP tests pass | **PASSED** |
| 5 | Reasoning + incidents | Evidence + Room persistence | **PASSED** |
| 6 | Reliability fixes | Auth gate, manifest, cloud, model refs | **PASSED** |
| 7 | UI integration | Real values in all UI paths | **PASSED** |
| 8 | Final evaluation | Full report with measured metrics | **PASSED** |

