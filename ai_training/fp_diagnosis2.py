import json, csv
from pathlib import Path
from collections import Counter

BASE = Path("ai_training/evaluation")
BASELINE_JSON = BASE / "results/baseline_v0_20260824_143007.json"
TEST_CSV = BASE / "test_final/test_messages.csv"
OUT_DIR = BASE / "phase2"

with open(BASELINE_JSON, encoding="utf-8") as f:
    baseline = json.load(f)

per_sample = baseline["per_sample_results"]  # 77 entries

with open(TEST_CSV, encoding="utf-8", newline="") as f:
    samples = {i: row for i,row in enumerate(csv.DictReader(f))}

WARNING_THRESHOLD = 0.30
DANGER_THRESHOLD = 0.65

fp_cases = []
fn_cases = []
tp_cases = []
tn_cases = []

for ps in per_sample:
    idx = ps["idx"]
    label = int(ps["label"])
    ml   = ps.get("ml_prob", 0)
    url  = ps.get("url_score", 0)
    beh  = ps.get("behavioral_score", 0)
    stru = ps.get("structural_score", 0)
    ens  = ps.get("ensemble_score", ml)
    rules = ps.get("structural_rules", [])
    pred = 1 if ens >= WARNING_THRESHOLD else 0

    if label == 0 and pred == 1:
        signals = {"ml": ml, "url": url, "behavioral": beh, "structural": stru}
        primary = max(signals, key=lambda k: signals[k])
        fp_cases.append({
            "idx": idx, "text_preview": ps.get("text_preview","")[:80],
            "category": ps.get("category",""), "ml": round(ml,4),
            "url": round(url,4), "behavioral": round(beh,4),
            "structural": round(stru,4), "ensemble": round(ens,4),
            "structural_rules": rules, "primary_cause": primary,
        })
    elif label == 1 and pred == 0:
        fn_cases.append({"idx": idx, "ensemble": round(ens,4), "category": ps.get("category","")})
    elif label == 1:
        tp_cases.append(idx)
    else:
        tn_cases.append(idx)

primary_counts = Counter(fp["primary_cause"] for fp in fp_cases)
cat_counts = Counter(fp["category"] for fp in fp_cases)
rules_counts = Counter()
for fp in fp_cases:
    for r in fp.get("structural_rules", []):
        rules_counts[r] += 1

print(f"Total legit: {len([p for p in per_sample if p['label']==0])}")
print(f"FP: {len(fp_cases)} | TN: {len(tn_cases)}")
print(f"TP: {len(tp_cases)} | FN: {len(fn_cases)}")
print(f"FPR: {len(fp_cases)/(len(fp_cases)+len(tn_cases)):.4f}")
print()
print("PRIMARY CAUSE OF FPs:")
for c,n in primary_counts.most_common(): print(f"  {c}: {n} ({n/len(fp_cases)*100:.0f}%)")
print()
print("FP CATEGORIES:")
for c,n in cat_counts.most_common(): print(f"  {c}: {n}")
print()
print("STRUCTURAL RULES FIRED IN FPs:")
for r,n in rules_counts.most_common(): print(f"  {r}: {n}")
print()
print("TOP FPs by ensemble score:")
for fp in sorted(fp_cases, key=lambda x: -x["ensemble"])[:10]:
    print(f"  [{fp['idx']}] ml={fp['ml']:.3f} str={fp['structural']:.3f} ens={fp['ensemble']:.3f} cause={fp['primary_cause']} cat={fp['category']}")
    print(f"       rules={fp['structural_rules']}")
    print(f"       text: {fp['text_preview'][:70]}")

diag = {"run_at":"2026-10-13","threshold":WARNING_THRESHOLD,
        "fp_count":len(fp_cases),"tn_count":len(tn_cases),
        "tp_count":len(tp_cases),"fn_count":len(fn_cases),
        "fpr":round(len(fp_cases)/(len(fp_cases)+len(tn_cases)),4),
        "primary_cause_breakdown":dict(primary_counts),
        "category_breakdown":dict(cat_counts),
        "structural_rules_in_fps":dict(rules_counts),
        "fp_cases":fp_cases,"fn_cases":fn_cases}

import json
with open(OUT_DIR/"fp_diagnosis.json","w",encoding="utf-8") as f:
    json.dump(diag,f,indent=2,ensure_ascii=False)
print("\nWrote fp_diagnosis.json")
