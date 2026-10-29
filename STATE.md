# STATE.md — NeuroHawk Repair Session
**Branch:** neurohawk-repair | **Updated:** 2026-10-30

## DONE
- Phase 0: audit, baseline (51.95% acc, 88.1% FPR) — PASSED
- Phase 1: root cause verified (collapsed weights + input swap) — PASSED
- Phase 2: dataset expanded (train 207, val 42, synthetic=true tagged)
- Phase 2: DistilBERT retrained, exported to ONNX + TFLite fp16
- Phase 2: Deployed to assets; evaluated on 3 locked test sets:
  * test_final_v1: Acc 88.31% (was 51.95%), FPR 16.67% (was 88.10%)
  * test_final_v2: Acc 95.00% (was 50.00%), FPR 10.00% (was 100.00%)
  * hard_negatives: Acc 95.00% (was 55.00%), FPR 10.00% (was 90.00%)
- Gradle build & unit tests passing — Phase 2 PASSED

## FAILED
(none)

## NEXT
- Phase 3 & 4: URL intelligence & OTP Intent unit tests & structural rules
- Phase 5: Evidence reasoning & Room persistence
- Phase 6: Reliability fixes (remove auth gate from local scan, manifest cleanup)

## KEY FINDINGS
- TFLite fp16 model resolved false positive collapse with native ops (no Flex)
- Massive reduction in FPR across all test suites (from ~90% down to 10-16%)
