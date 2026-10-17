"""
NeuroHawk — FP Diagnosis + Acceptance Gate Computation
========================================================
Reads per_sample_results from baseline_v0_20260824_143007.json.
Attributes each FP to its primary driving signal using weighted
ensemble contributions (ML*0.45, URL*0.20, BEH*0.15, STR*0.20).

Also computes bootstrap 95% CIs and proposes acceptance gates.

Output: ai_training/evaluation/phase2/fp_diagnosis_v2.json
        ai_training/evaluation/phase2/acceptance_gates.json
"""
import json
import numpy as np
from pathlib import Path
from collections import Counter

BASE = Path("ai_training/evaluation")
OUT_DIR = BASE / "phase2"
OUT_DIR.mkdir(parents=True, exist_ok=True)

bj = json.load(open(BASE / "results/baseline_v0_20260824_143007.json", encoding="utf-8"))
per = bj["per_sample_results"]

WARN   = 0.30
DANGER = 0.65

# Reconstruct per-sample from what's in the JSON
results = []
for ps in per:
    label = int(ps["label"])
    ml    = float(ps.get("ml_prob", 0))
    url   = float(ps.get("url_score", 0))
    beh   = float(ps.get("behavioral_score", 0))
    stru  = float(ps.get("structural_score", 0))
    ens   = float(ps["ensemble_score"])
    pred  = 1 if ens >= WARN else 0

    ml_c  = ml   * 0.45
    url_c = url  * 0.20
    beh_c = beh  * 0.15
    str_c = stru * 0.20

    results.append({
        "idx": ps["idx"],
        "label": label,
        "pred": pred,
        "ml": round(ml, 4),
        "url": round(url, 4),
        "beh": round(beh, 4),
        "stru": round(stru, 4),
        "ens": round(ens, 4),
        "ml_contrib": round(ml_c, 4),
        "url_contrib": round(url_c, 4),
        "beh_contrib": round(beh_c, 4),
        "str_contrib": round(str_c, 4),
        "rules": ps.get("structural_rules", []),
        "category": ps.get("category", ""),
        "text_preview": ps.get("text_preview", "")[:80],
    })

legit = [r for r in results if r["label"] == 0]
fp    = [r for r in legit   if r["pred"]  == 1]
tn    = [r for r in legit   if r["pred"]  == 0]
scam  = [r for r in results if r["label"] == 1]
tp    = [r for r in scam    if r["pred"]  == 1]
fn    = [r for r in scam    if r["pred"]  == 0]

print(f"Total: {len(results)} | Legit: {len(legit)} | Scam: {len(scam)}")
print(f"FP: {len(fp)} | TN: {len(tn)} | TP: {len(tp)} | FN: {len(fn)}")
print(f"FPR (ensemble @ t=0.30): {len(fp)/len(legit):.4f}")
print(f"Recall (ensemble @ t=0.30): {len(tp)/len(scam):.4f}")

# ── Signal attribution ──────────────────────────────────────────────────────
print("\n=== FP SIGNAL ATTRIBUTION (per sample) ===")
fp_detail = []
cause_counter = Counter()

for r in sorted(fp, key=lambda x: -x["ens"]):
    contribs = {
        "ml": r["ml_contrib"],
        "url": r["url_contrib"],
        "beh": r["beh_contrib"],
        "str": r["str_contrib"],
    }
    primary = max(contribs, key=lambda k: contribs[k])
    secondary = [k for k, v in contribs.items() if v >= 0.05 and k != primary]
    cause_counter[primary] += 1

    rule_note = f" rules={r['rules']}" if r["rules"] else ""
    print(
        f"  [{r['idx']:2d}] ens={r['ens']:.3f} | "
        f"ml_c={r['ml_contrib']:.3f} url_c={r['url_contrib']:.3f} "
        f"beh_c={r['beh_contrib']:.3f} str_c={r['str_contrib']:.3f} | "
        f"PRIMARY={primary}{rule_note}"
    )
    print(f"       cat={r['category']} | {r['text_preview']}")
    fp_detail.append({
        **r,
        "primary_signal": primary,
        "secondary_signals": secondary,
    })

print("\nCAUSE SUMMARY:")
for c, n in cause_counter.most_common():
    print(f"  {c}: {n} FPs ({n/len(fp)*100:.1f}%)")

# ── Bootstrap 95% CI ────────────────────────────────────────────────────────
print("\n=== BOOTSTRAP 95% CI (N=5000 resamples, ensemble @ t=0.30) ===")

labels_arr = np.array([r["label"] for r in results])
ens_arr    = np.array([r["ens"]   for r in results])

def fpr_at(labels, ens, t=WARN):
    p  = (ens >= t).astype(int)
    fp_ = ((p == 1) & (labels == 0)).sum()
    tn_ = ((p == 0) & (labels == 0)).sum()
    return float(fp_ / (fp_ + tn_)) if (fp_ + tn_) > 0 else 1.0

def recall_at(labels, ens, t=WARN):
    p  = (ens >= t).astype(int)
    tp_ = ((p == 1) & (labels == 1)).sum()
    fn_ = ((p == 0) & (labels == 1)).sum()
    return float(tp_ / (tp_ + fn_)) if (tp_ + fn_) > 0 else 0.0

def ece_fn(labels, probs, n_bins=10):
    bins = np.linspace(0, 1, n_bins + 1)
    ece = 0.0
    n = len(probs)
    for lo, hi in zip(bins[:-1], bins[1:]):
        m = (probs >= lo) & (probs < hi)
        if m.sum() == 0:
            continue
        ece += abs(probs[m].mean() - labels[m].mean()) * m.sum() / n
    return float(ece)

rng = np.random.default_rng(42)
N   = 5000
boot_fpr, boot_rec, boot_ece = [], [], []
for _ in range(N):
    idx = rng.choice(len(labels_arr), len(labels_arr), replace=True)
    l_, e_ = labels_arr[idx], ens_arr[idx]
    boot_fpr.append(fpr_at(l_, e_))
    boot_rec.append(recall_at(l_, e_))
    boot_ece.append(ece_fn(l_, e_))

fpr_actual = fpr_at(labels_arr, ens_arr)
rec_actual = recall_at(labels_arr, ens_arr)
ece_actual = ece_fn(labels_arr, ens_arr)

fpr_ci_lo  = float(np.percentile(boot_fpr, 2.5))
fpr_ci_hi  = float(np.percentile(boot_fpr, 97.5))
rec_ci_lo  = float(np.percentile(boot_rec, 2.5))
rec_ci_hi  = float(np.percentile(boot_rec, 97.5))
ece_ci_lo  = float(np.percentile(boot_ece, 2.5))
ece_ci_hi  = float(np.percentile(boot_ece, 97.5))

print(f"FPR:    {fpr_actual:.4f}  95%CI [{fpr_ci_lo:.4f}, {fpr_ci_hi:.4f}]")
print(f"Recall: {rec_actual:.4f}  95%CI [{rec_ci_lo:.4f}, {rec_ci_hi:.4f}]")
print(f"ECE:    {ece_actual:.4f}  95%CI [{ece_ci_lo:.4f}, {ece_ci_hi:.4f}]")

# ── Acceptance gates (ABSOLUTE, defined now, LOCKED) ────────────────────────
# Gate rationale:
#   FPR: must be CLEARLY better than baseline — beat the lower CI bound by 5pp
#   ECE: must be clearly better — beat the lower CI bound by 0.04
#   Recall: allow 3 missed scams (3/35 = 0.0857 FNR) vs 0 baseline
#     Justification: 0 FNR is a consequence of uncalibrated model scoring everything high.
#     A calibrated model will have some FNs. 3/35 FN (8.6%) is a reasonable trade.
#     If FNR worsens beyond this, user must decide.
#   HN: must pass all 20 hard-negative pairs (10 LEGIT + 10 SCAM)
#
# All gates applied to test_final_v1 (77 samples, LOCKED). NOT to val set.

GATE_FPR_MAX    = round(fpr_ci_lo - 0.05, 4)   # 0.8095 - 0.05 = 0.7595
GATE_ECE_MAX    = round(ece_ci_lo - 0.04, 4)    # baseline ECE lower CI - 0.04
GATE_RECALL_MIN = 0.9143                         # 32/35 scam caught minimum
GATE_HN_TOTAL   = 20

# Re-compute with actual CI values for display
print(f"\n=== ACCEPTANCE GATES (set {__import__('datetime').date.today()}, LOCKED, no post-hoc changes) ===")
print(f"Gate 1 — FPR on test_final_v1:    < {GATE_FPR_MAX}")
print(f"  [Baseline FPR={fpr_actual:.4f}, 95%CI=[{fpr_ci_lo:.4f},{fpr_ci_hi:.4f}]]")
print(f"  Set at: CI_lower - 0.05 = {fpr_ci_lo:.4f} - 0.05")
print(f"Gate 2 — ECE on test_final_v1:    < {GATE_ECE_MAX}")
print(f"  [Baseline ECE={ece_actual:.4f}, 95%CI=[{ece_ci_lo:.4f},{ece_ci_hi:.4f}]]")
print(f"  Set at: CI_lower - 0.04 = {ece_ci_lo:.4f} - 0.04")
print(f"Gate 3 — Recall on test_final_v1: >= {GATE_RECALL_MIN}")
print(f"  [Allows 3/35 FN — 8.6% FNR vs 0% baseline. Justified: calibrated model.]")
print(f"Gate 4 — Hard negatives:          all {GATE_HN_TOTAL} pairs must pass")
print(f"\nIf ANY gate fails: keep old model, document failure, no threshold tuning post-hoc.")

# ── Save outputs ─────────────────────────────────────────────────────────────
diag_out = {
    "computed_at": __import__("datetime").datetime.utcnow().isoformat() + "Z",
    "baseline_version": "baseline_v0_20260824_143007",
    "threshold": WARN,
    "summary": {
        "total": len(results),
        "legit": len(legit),
        "scam": len(scam),
        "fp": len(fp),
        "tn": len(tn),
        "tp": len(tp),
        "fn": len(fn),
        "fpr": round(fpr_actual, 4),
        "recall": round(rec_actual, 4),
    },
    "fp_primary_cause_breakdown": dict(cause_counter),
    "fp_detail": fp_detail,
    "fn_detail": fn,
    "bootstrap_ci_n": N,
    "bootstrap_fpr_ci95": [round(fpr_ci_lo, 4), round(fpr_ci_hi, 4)],
    "bootstrap_recall_ci95": [round(rec_ci_lo, 4), round(rec_ci_hi, 4)],
    "bootstrap_ece_ci95": [round(ece_ci_lo, 4), round(ece_ci_hi, 4)],
}

gates_out = {
    "locked_date": str(__import__("datetime").date.today()),
    "applied_to": "test_final_v1 (77 samples, LOCKED)",
    "baseline": {
        "fpr": round(fpr_actual, 4),
        "fpr_ci95": [round(fpr_ci_lo, 4), round(fpr_ci_hi, 4)],
        "ece": round(ece_actual, 4),
        "ece_ci95": [round(ece_ci_lo, 4), round(ece_ci_hi, 4)],
        "recall": round(rec_actual, 4),
        "recall_ci95": [round(rec_ci_lo, 4), round(rec_ci_hi, 4)],
    },
    "gates": {
        "gate_1_fpr_max":    GATE_FPR_MAX,
        "gate_2_ece_max":    GATE_ECE_MAX,
        "gate_3_recall_min": GATE_RECALL_MIN,
        "gate_4_hn_all":     GATE_HN_TOTAL,
    },
    "rationale": {
        "gate_1": f"FPR < CI_lower-0.05 = {fpr_ci_lo:.4f}-0.05 = {GATE_FPR_MAX}. Must beat baseline lower CI by 5pp.",
        "gate_2": f"ECE < CI_lower-0.04 = {ece_ci_lo:.4f}-0.04 = {GATE_ECE_MAX}. Must beat baseline lower CI by 0.04.",
        "gate_3": "Recall >= 0.9143 (32/35 scam caught). Allows 3 FN — calibrated model will have some FNs.",
        "gate_4": "All 20 hard-negative pairs pass (10 LEGIT must score below threshold, 10 SCAM above).",
    },
    "no_post_hoc_changes": True,
    "decision_rule": "ALL 4 gates must PASS for new model to ship. If ANY fail: keep old model.",
}

with open(OUT_DIR / "fp_diagnosis_v2.json", "w", encoding="utf-8") as f:
    json.dump(diag_out, f, indent=2, ensure_ascii=False)
with open(OUT_DIR / "acceptance_gates.json", "w", encoding="utf-8") as f:
    json.dump(gates_out, f, indent=2, ensure_ascii=False)

print(f"\nWrote: {OUT_DIR}/fp_diagnosis_v2.json")
print(f"Wrote: {OUT_DIR}/acceptance_gates.json")
