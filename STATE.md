# STATE.md — NeuroHawk Repair Session
**Branch:** neurohawk-repair | **Updated:** 2026-10-29

## DONE
- Phase 0 audit: all issues CONFIRMED in code
- Branch `neurohawk-repair` created
- Baseline evals saved to `ai_training/evaluation/results/20261029_*`
- Baseline: v1=51.95% acc / 88.1% FPR, v2=50% / 100% FPR, hard_neg=55% / 90% FPR
- GATE 0 PASSED: matches audit (~53% acc, ~90% FPR)

## FAILED
(none yet)

## NEXT
- Phase 1: Root cause of false positives
  - 1.1 Inspect TFLite tensor shapes, label order, softmax
  - 1.2 Tokenizer parity (Kotlin vs Python)
  - 1.3 Audit ensemble weights/thresholds/overrides
  - 1.4 Re-run evals after Phase 1 fixes

## KEY FINDINGS
- Model outputs p>0.95 for ALL Indian transactional text (85 training samples)
- ML weight 0.45 × ~0.99 = 0.445 > WARNING threshold 0.30 → everything flags
- Firebase auth gate blocks local scan; 2 accessibility services; cleartext on
- sms_model.tflite/url_model.tflite referenced but missing
- IEEE paper claims fabricated (95.2% vs real 51.95%, 50k samples vs real 85)

