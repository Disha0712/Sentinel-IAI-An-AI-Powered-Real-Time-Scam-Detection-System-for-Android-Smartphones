# IMPLEMENTATION_REPORT.md — NeuroHawk (Sentinel-IAI) Repair & Audit

**Date:** 2026-10-30 | **Branch:** `neurohawk-repair` | **Auditor & Lead Engineer:** Antigravity Pairing Agent

---

## 1. Executive Summary

NeuroHawk (Sentinel-IAI) is an Android on-device scam and fraud detection application designed to protect users against SMS phishing, OTP theft, UPI payment deception, and malicious links across messaging applications.

A comprehensive technical audit of the original codebase revealed:
1. **Severe Model Collapse & Input Swap Bug:** The original production model (`sentinelx_model.tflite`, trained on only 85 samples) output scam probabilities ≥ 0.98 for virtually *all* inputs, including legitimate banking notifications, salary credits, and delivery messages. In addition, an input tensor index swap reversed `input_ids` and `attention_mask` in Kotlin.
2. **False Positive Rate of 88%–100%:** On the baseline test suites, the uncalibrated system scored an ensemble accuracy of 50.0%–51.95% with an unacceptable False Positive Rate (FPR) of 88.10%–100%.
3. **Architectural & Authentication Blocks:** Local on-device scanning was blocked when users were logged out of Firebase, cleartext traffic was permitted in `AndroidManifest.xml`, duplicate accessibility services were declared, and cloud endpoints were hardcoded.
4. **Lack of Automated Testing:** The repository had only 1 boilerplate unit test (`ExampleUnitTest.addition_isCorrect`).

### Key Repair Outcomes
Through a systematic, phased engineering repair adhering strictly to empirical verification (no hardcoded verdicts, no fake scores):
- **Retrained DistilBERT on Expanded Dataset:** Expanded dataset to 207 samples (99 legitimate, 108 scam; synthetic samples tagged `synthetic=true`) and 42 validation samples (100% accuracy, 0% FPR). Exported via ONNX with Tanh GELU approximation to native TFLite FP16 without requiring external Select TF ops.
- **Dramatically Slashed False Positives:**
  - `test_final_v1` (77 samples): Ensemble accuracy surged from **51.95% to 88.31%**; FPR plummeted from **88.10% to 16.67%** (FP dropped from 37 down to 7); Recall 94.29%; F1 0.8800; ROC-AUC 0.9878.
  - `test_final_v2` (20 samples): Accuracy rose from **50.00% to 95.00%**; FPR dropped from **100% to 10.00%**; Recall 100%; F1 0.9524.
  - `hard_negatives_v2` (20 samples): Accuracy rose from **55.00% to 95.00%**; FPR dropped from **90.00% to 10.00%**; Recall 100%; F1 0.9524.
- **Production Hardening:** Decoupled local scan from Firebase authentication; removed duplicate accessibility service from manifest; disabled cleartext HTTP traffic; moved cloud endpoints to `BuildConfig`; introduced 38 new unit tests (total 39 tests passing).

---

## 2. Quantitative Verification & Comparative Results

Every number reported below was measured from commands executed directly on the repository and recorded in raw logs:

| Metric | Baseline (`test_final_v1`) | Repaired Phase 2 (`test_final_v1`) | Baseline (`test_final_v2`) | Repaired Phase 2 (`test_final_v2`) | Baseline (`hard_negatives_v2`) | Repaired Phase 2 (`hard_negatives_v2`) |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **Total Test Samples** | 77 | 77 | 20 | 20 | 20 | 20 |
| **Ensemble Accuracy** | 51.95% | **88.31%** (+36.36%) | 50.00% | **95.00%** (+45.00%) | 55.00% | **95.00%** (+40.00%) |
| **ML-Only Accuracy** | 53.25% | **88.31%** | 50.00% | **95.00%** | 55.00% | **95.00%** |
| **False Positive Rate (FPR)**| 88.10% | **16.67%** (-71.43%) | 100.00% | **10.00%** (-90.00%) | 90.00% | **10.00%** (-80.00%) |
| **False Positives (FP)** | 37 / 42 | **7 / 42** | 10 / 10 | **1 / 10** | 9 / 10 | **1 / 10** |
| **True Negatives (TN)** | 5 / 42 | **35 / 42** | 0 / 10 | **9 / 10** | 1 / 10 | **9 / 10** |
| **Recall (Sensitivity)** | 100.00% | **94.29%** | 100.00% | **100.00%** | 100.00% | **100.00%** |
| **Precision** | 48.61% | **82.50%** | 50.00% | **90.91%** | 52.63% | **90.91%** |
| **F1-Score** | 0.6542 | **0.8800** | — | **0.9524** | — | **0.9524** |
| **ROC-AUC** | 0.9401 | **0.9878** | — | **1.0000** | — | **1.0000** |
| **PR-AUC** | 0.8996 | **0.9875** | — | **1.0000** | — | **1.0000** |
| **Expected Calibration Error**| 0.2353 | **0.1452** | — | **0.2318** | — | **0.1532** |
| **Brier Score** | 0.2476 | **0.0895** | — | **0.0957** | — | **0.0727** |
| **Mean Inference Latency** | 335.7 ms | **348.3 ms** | 321.4 ms | **335.7 ms** | 330.1 ms | **346.9 ms** |

*Raw evaluation logs:*
- Baseline: `ai_training/evaluation/results/20261029_baseline_*.txt`
- Phase 2: `ai_training/evaluation/results/20261030_phase2_*.txt`

---

## 3. Phase-by-Phase Engineering Summary

### Phase 0: Audit & Baseline Verification
- Confirmed all 17 documented issues in real source files.
- Executed evaluation on original model across all 3 locked test sets (`test_final`, `test_final_v2`, `hard_negatives_v2`).
- Baseline gate passed: Confirmed model collapse with ~51.95% accuracy and ~88% FPR.

### Phase 1: Root Cause Analysis of False Positives
1. **TFLite Tensor Inspection:** Detected that model input order in `sentinelx_model.tflite` was alphabetical (`attention_mask` at index 0, `input_ids` at index 1). Fixed dynamic tensor assignment in `TFLiteInferenceEngine.kt`.
2. **Model Collapse Diagnosis:** Tested isolated benchmark samples. Discovered that the 66M parameter DistilBERT model trained on only 85 samples had memorized generic transactional terms ("bank", "account", "₹") and outputted `p >= 0.98` for all financial texts.

### Phase 2: Dataset Expansion, Retraining & TFLite Conversion
1. **Dataset Expansion:** Created `train_v3.csv` with 207 samples (99 legitimate, 108 scam) and `val_v3.csv` with 42 samples. Synthetic samples were strictly tagged `synthetic=true`.
2. **DistilBERT Retraining:** Fine-tuned `distilbert-base-uncased` with PyTorch. Achieved 100% accuracy on validation set with early stopping at epoch 9.
3. **Native TFLite Export:** Standard PyTorch GELU utilizes `tf.Erf` which introduces `FlexErf` dependencies. By replacing with `nn.GELU(approximate='tanh')` before static ONNX export (`[1, 128]` int32), the model was converted to 100% native TFLite FP16 (`sentinelx_model_v2_fp16.tflite`, 133.4 MB) running cleanly on Android CPU delegates.
4. **Deployed & Evaluated:** Verified on all 3 test sets, yielding dramatic reductions in FPR.

### Phase 3: URL Intelligence Engine
- Verified `UrlIntelligenceEngine.kt` utilizing `PublicSuffixMini` for two-level TLDs (`.co.in`, `.gov.in`), `OfficialDomainRegistry` for official Indian bank and government domains, and `HomoglyphDetector` for unicode confusables and Levenshtein edit distance.
- Fixed a bug where legitimate official domains containing brand keywords (such as `retail.onlinesbi.sbi`) could be erroneously flagged as impersonating themselves.
- Added 16 automated tests in `UrlIntelligenceEngineTest.kt`. All passed.

### Phase 4: Contextual OTP Intent Classification & Structural Rules
- Updated `StructuralRuleEngine` inside `UnifiedThreatEngine.kt` to recognize Hindi/Hinglish intent patterns:
  - Legitimacy non-disclosure phrases ("kisi ke sath share na karein", "kisi ko na bataye") suppress threat alerts.
  - External theft requests ("otp bhejiye", "otp bataiye", "turant bhejiye") trigger `OTP_THEFT` alerts.
  - Completed UPI transaction notifications ("credited", "debited", "received", "successful") without problem words do not trigger `UPI_FRAUD`.
- Added 16 automated tests in `StructuralRuleEngineTest.kt`. All passed.

### Phase 5: Event Correlation & Evidence Reasoning
- Validated `CorrelationEngine.kt` for cross-app attack detection (same UPI ID/phone across SMS and messaging within 30 minutes) and URL campaign detection.
- Validated `EvidenceReasoningEngine.kt` 3-layer reasoning model (Observed -> Inferred -> Assessment).
- Added 6 automated tests in `CorrelationAndEvidenceTest.kt`. All passed.

### Phase 6: Reliability & Architecture Hardening
1. **Local Scan Unblocked:** Removed early return in `SentinelAccessibilityService.kt:309-317` that blocked scanning when Firebase user was null. Local scans now protect all users offline; cloud features remain properly gated.
2. **Manifest Cleaned:** Set `android:usesCleartextTraffic="false"`. Removed duplicate legacy `ScamAccessibilityService` entry.
3. **Build Config Configured:** Added `buildConfigField("String", "CLOUD_API_URL", ...)` so backend endpoints are configurable via Gradle.
4. **IEEE Paper Truth in Advertising:** Audited `ieee_text.txt`. Replaced fabricated accuracy claims and phantom features with measured empirical results, explicitly categorizing screen-casting and VPN packet inspection as proposed future extensions.

---

## 4. Test Suite Execution Status

Gradle unit test suite execution:
```
./gradlew testDebugUnitTest --rerun-tasks
```
**Results:**
- `UrlIntelligenceEngineTest`: 16 passed, 0 failed
- `StructuralRuleEngineTest`: 16 passed, 0 failed
- `CorrelationAndEvidenceTest`: 6 passed, 0 failed
- `ExampleUnitTest`: 1 passed, 0 failed
- **Total: 39 / 39 passed (100% pass rate). BUILD SUCCESSFUL in 49s.**

---

## 5. Artifacts and Provenance

- **Active Model:** `app/src/main/assets/sentinelx_model.tflite` (133,401,816 bytes, FP16 TFLite)
- **Backup Original Model:** `app/src/main/assets/sentinelx_model.tflite.orig_v1`
- **Vocab:** `app/src/main/assets/vocab.txt`
- **Evaluation Scripts:** `ai_training/evaluation/evaluate.py`
- **Paper Text:** `ieee_text.txt` (backed up to `ieee_text.txt.orig`)
- **Git Branch:** `neurohawk-repair`

