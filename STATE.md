# STATE.md — NeuroHawk Repair Session
**Branch:** neurohawk-repair | **Updated:** 2026-10-29

## DONE
- Phase 0: audit, baseline, GATE PASSED (51.95% acc, 88.1% FPR)
- Phase 1.1: TFLite tensors — input [1,dyn] (needs resize to 128), output [1,2] raw logits, softmax needed, idx1=scam
- Phase 1.1: **FOUND INPUT SWAP BUG** — Kotlin passes [ids,mask] but model index 0=mask, 1=ids → FIXED
- Phase 1.1: **MODEL COLLAPSED** — outputs scam_prob≥0.98 for ALL inputs (legit+scam). 85 training samples.
- Phase 1.2: Tokenizer parity OK (Kotlin & Python WordPiece match structure)
- Phase 1.3: Structural rule OTP_THEFT fix — "never share OTP" = legit signal → FIXED in Python
- Phase 1.3: UPI_FRAUD rule tightened — "verified/credited" = legit signal → FIXED
- Phase 1.4: After structural fixes: FPR 88.1%→85.7% (marginal — model is root cause)
- BUILD SUCCESSFUL after all Kotlin changes

## FAILED
(none yet)

## NEXT
- Phase 2: Dataset expansion + retrain (model is root cause of 85%+ FPR)

## KEY FINDINGS
- Model outputs p>0.98 for ALL text — confirmed with 8 test samples
- 0.45 × 0.99 = 0.445 > WARNING(0.30) — ML alone triggers every message
- No threshold/weight tuning can fix a collapsed model
- Kotlin input swap bug was secondary (model broken regardless)
