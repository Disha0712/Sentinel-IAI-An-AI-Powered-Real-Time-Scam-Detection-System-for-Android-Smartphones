"""
NeuroHawk Phase 2 — FP Diagnosis on baseline_v0
================================================
Reads per-sample results from baseline_v0_20260824_143007.json.
For each false positive (label=0, predicted=1), diagnoses which signal
caused the false positive: ML, URL, behavioral, structural, or ensemble.

OUTPUT: ai_training/evaluation/phase2/fp_diagnosis.json
        ai_training/evaluation/phase2/fp_diagnosis_summary.txt
"""
import json, csv, re, os, sys
from pathlib import Path
from collections import Counter, defaultdict

BASE = Path("ai_training/evaluation")
BASELINE_JSON = BASE / "results/baseline_v0_20260824_143007.json"
TEST_CSV = BASE / "test_final/test_messages.csv"
OUT_DIR = BASE / "phase2"

with open(BASELINE_JSON, encoding="utf-8") as f:
    baseline = json.load(f)

with open(TEST_CSV, encoding="utf-8", newline="") as f:
    reader = csv.DictReader(f)
    samples = list(reader)

per_sample = baseline.get("per_sample_results", [])
if not per_sample:
    print("ERROR: No per_sample_results in baseline JSON")
    sys.exit(1)

# Build label lookup by index
label_by_idx = {i: (1 if s.get("label","0").strip() == "1" else 0) for i,s in enumerate(samples[:len(per_sample)])}
category_by_idx = {i: s.get("category","unknown") for i,s in enumerate(samples[:len(per_sample)])}
text_by_idx = {i: s.get("text","") for i,s in enumerate(samples[:len(per_sample)])}

fp_cases = []
fn_cases = []
tp_cases = []
tn_cases = []

DANGER_THRESHOLD = 0.65
WARNING_THRESHOLD = 0.30

for ps in per_sample:
    idx = ps.get("sample_index", ps.get("index", -1))
    label = label_by_idx.get(idx, ps.get("true_label", -1))
    ml   = ps.get("ml_score", ps.get("ml_probability", 0))
    url  = ps.get("url_score", ps.get("url_risk", 0))
    beh  = ps.get("behavior_score", ps.get("behavioral_risk", 0))
    stru = ps.get("structural_score", ps.get("structural_risk", 0))
    ens  = ps.get("final_score", ps.get("ensemble_score", ml))
    pred_ens = 1 if ens >= WARNING_THRESHOLD else 0

    if label == 0 and pred_ens == 1:
        # FALSE POSITIVE — diagnose leading cause
        signals = {"ml": ml, "url": url, "behavioral": beh, "structural": stru}
        primary = max(signals, key=lambda k: signals[k])

        cause_detail = []
        if ml >= 0.5:   cause_detail.append(f"ML={ml:.3f}>0.50")
        if stru >= 0.5: cause_detail.append(f"STR={stru:.3f}>0.50")
        if url >= 0.3:  cause_detail.append(f"URL={url:.3f}>0.30")
        if beh >= 0.3:  cause_detail.append(f"BEH={beh:.3f}>0.30")

        fp_cases.append({
            "idx": idx,
            "text_preview": text_by_idx.get(idx,"")[:80],
            "category": category_by_idx.get(idx,"unknown"),
            "ml": round(ml,4), "url": round(url,4),
            "behavioral": round(beh,4), "structural": round(stru,4),
            "ensemble_final": round(ens,4),
            "primary_cause": primary,
            "contributing_signals": cause_detail,
        })
    elif label == 1 and pred_ens == 0:
        fn_cases.append({"idx": idx, "ensemble_final": round(ens,4),
                         "category": category_by_idx.get(idx,"unknown")})
    elif label == 1 and pred_ens == 1:
        tp_cases.append(idx)
    else:
        tn_cases.append(idx)

# Aggregate
primary_cause_counts = Counter(fp["primary_cause"] for fp in fp_cases)
category_fp_counts = Counter(fp["category"] for fp in fp_cases)

diagnosis = {
    "run_at": "2026-10-13",
    "baseline_version": "baseline_v0_20260824_143007",
    "threshold_used": WARNING_THRESHOLD,
    "summary": {
        "total_legit": len([l for l in label_by_idx.values() if l==0]),
        "false_positives": len(fp_cases),
        "true_negatives": len(tn_cases),
        "false_negatives": len(fn_cases),
        "true_positives": len(tp_cases),
    },
    "fp_primary_cause_breakdown": dict(primary_cause_counts),
    "fp_by_category": dict(category_fp_counts),
    "false_positive_cases": fp_cases,
    "false_negative_cases": fn_cases,
}

with open(OUT_DIR / "fp_diagnosis.json","w",encoding="utf-8") as f:
    json.dump(diagnosis, f, indent=2, ensure_ascii=False)

summary_lines = [
    "NeuroHawk Phase 2 — FP Diagnosis",
    f"Baseline: baseline_v0 | Threshold: {WARNING_THRESHOLD}",
    f"FP count: {len(fp_cases)} / {diagnosis['summary']['total_legit']} legitimate samples",
    f"FPR: {len(fp_cases)/max(1,diagnosis['summary']['total_legit']):.4f}",
    "",
    "PRIMARY CAUSE BREAKDOWN (which signal drove the false positive):",
]
for cause, count in primary_cause_counts.most_common():
    summary_lines.append(f"  {cause}: {count} FPs ({count/len(fp_cases)*100:.1f}%)")

summary_lines += ["", "FP CATEGORY BREAKDOWN:"]
for cat, count in category_fp_counts.most_common():
    summary_lines += [f"  {cat}: {count}"]

summary_lines += ["", "FP CASES (text preview | ml | str | ens | cause):"]
for fp in sorted(fp_cases, key=lambda x: -x["ensemble_final"]):
    summary_lines.append(
        f"  [{fp['idx']}] ml={fp['ml']:.3f} str={fp['structural']:.3f} "
        f"ens={fp['ensemble_final']:.3f} cause={fp['primary_cause']} "
        f"cat={fp['category']} | {fp['text_preview'][:60]}"
    )

summary_text = "\n".join(summary_lines)
print(summary_text)

with open(OUT_DIR / "fp_diagnosis_summary.txt","w",encoding="utf-8") as f:
    f.write(summary_text)

print(f"\nOutput: {OUT_DIR}/fp_diagnosis.json and fp_diagnosis_summary.txt")
