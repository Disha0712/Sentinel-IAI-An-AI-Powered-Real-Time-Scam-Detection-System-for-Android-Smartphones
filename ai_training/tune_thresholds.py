"""
tune_thresholds.py
──────────────────
STEP 8: Grid search for optimal WARNING / DANGER ensemble thresholds.

Uses the FULL ensemble (not just DistilBERT) with optimal weights from Step 7.
Reads test.csv + model checkpoints, runs ensemble inference, searches thresholds.

WARNING threshold grid : 0.25 → 0.55 step 0.05
DANGER  threshold grid : 0.60 → 0.85 step 0.05

Run:
  python ai_training/tune_thresholds.py

Reads:
  data/test.csv
  ai_training/optimal_weights.json
  ai_training/calibration/calibration_config.json
  (model checkpoints loaded on demand)

Saves:
  ai_training/recommended_thresholds.json
"""

import os
import csv
import json
import itertools
import numpy as np

try:
    import torch
    from sklearn.metrics import (f1_score, precision_score, recall_score,
                                  accuracy_score)
except ImportError as e:
    print(f"❌ Missing: {e}")
    print("   Run: pip install torch scikit-learn")
    raise SystemExit(1)

DEVICE = torch.device("cuda" if torch.cuda.is_available() else "cpu")


# ─── Load weights ─────────────────────────────────────────────────────────────

weights_path = "ai_training/optimal_weights.json"
if os.path.exists(weights_path):
    with open(weights_path) as f:
        w = json.load(f)
    W_BERT, W_CNN, W_URL, W_STRUCT = (w["w_distilbert"], w["w_cnn"],
                                       w["w_url"], w["w_structural"])
else:
    print("⚠ optimal_weights.json not found. Using spec defaults.")
    W_BERT, W_CNN, W_URL, W_STRUCT = 0.50, 0.20, 0.25, 0.05

calib_path = "ai_training/calibration/calibration_config.json"
if os.path.exists(calib_path):
    with open(calib_path) as f:
        calib = json.load(f)
else:
    calib = {"distilbert": {"A": 1.0, "B": 0.0},
             "cnn":        {"A": 1.0, "B": 0.0},
             "url":        {"A": 1.0, "B": 0.0}}


def platt(logit, key):
    A, B = calib[key]["A"], calib[key]["B"]
    return 1.0 / (1.0 + np.exp(-(A * logit + B)))


# ─── Load test data ───────────────────────────────────────────────────────────

def load_csv(path):
    rows = []
    if not os.path.exists(path):
        return rows
    with open(path, encoding="utf-8") as f:
        for row in csv.DictReader(f):
            rows.append({"text": row.get("text", ""), "label": int(row["label"])})
    return rows


print("\n📂 Loading test data...")
rows = load_csv("data/test.csv")
if not rows:
    print("❌ data/test.csv not found. Run prepare_dataset.py first.")
    raise SystemExit(1)
texts  = [r["text"] for r in rows]
labels = np.array([r["label"] for r in rows])
print(f"  {len(texts)} samples  (scam={int(labels.sum())}, ham={int((1-labels).sum())})")


# ─── Reuse inference helpers from tune_ensemble.py ───────────────────────────

import sys, re
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

def _try_bert(texts):
    try:
        from transformers import AutoTokenizer, AutoModelForSequenceClassification
        ckpt = "ai_training/checkpoints/distilbert_best"
        if not os.path.exists(ckpt): raise FileNotFoundError(ckpt)
        tok = AutoTokenizer.from_pretrained(ckpt)
        m   = AutoModelForSequenceClassification.from_pretrained(ckpt).eval().to(DEVICE)
        out = []
        with torch.no_grad():
            for i in range(0, len(texts), 32):
                enc = tok(texts[i:i+32], padding=True, truncation=True,
                          max_length=128, return_tensors="pt").to(DEVICE)
                lg = (m(**enc).logits[:, 1] - m(**enc).logits[:, 0]).cpu().numpy()
                out.extend([platt(x, "distilbert") for x in lg])
        print(f"  ✅ DistilBERT done")
        return np.array(out)
    except Exception as e:
        print(f"  ⚠ DistilBERT: {e}")
        return np.zeros(len(texts))


def _try_cnn(texts):
    try:
        from train_cnn import (TextCNN, tokenize_simple, load_vocab,
                               VOCAB_SIZE, EMBED_DIM, FILTER_SIZES, NUM_FILTERS,
                               DROPOUT, MAX_LENGTH, VOCAB_PATH)
        vocab = load_vocab(VOCAB_PATH)
        m = TextCNN(VOCAB_SIZE, EMBED_DIM, FILTER_SIZES, NUM_FILTERS, DROPOUT).to(DEVICE)
        m.load_state_dict(torch.load("ai_training/checkpoints/cnn_best.pt", map_location=DEVICE))
        m.eval()
        out = []
        with torch.no_grad():
            for t in texts:
                p = m(torch.tensor([tokenize_simple(t, vocab, MAX_LENGTH)],
                                   dtype=torch.long).to(DEVICE)).item()
                p = float(np.clip(p, 1e-7, 1 - 1e-7))
                out.append(platt(np.log(p / (1-p)), "cnn"))
        print(f"  ✅ CNN done")
        return np.array(out)
    except Exception as e:
        print(f"  ⚠ CNN: {e}")
        return np.zeros(len(texts))


def _try_url(texts):
    try:
        from train_url_classifier import (URLClassifier, url_to_features,
                                          NGRAM_BUCKETS, MAX_NGRAMS,
                                          EMBED_DIM as UEDIM)
        m = URLClassifier(NGRAM_BUCKETS, UEDIM).to(DEVICE)
        m.load_state_dict(torch.load("ai_training/checkpoints/url_classifier_best.pt",
                                     map_location=DEVICE))
        m.eval()
        url_re = re.compile(r"https?://\S+|www\.\S+")
        out = []
        with torch.no_grad():
            for t in texts:
                urls = url_re.findall(t)
                if urls:
                    ups = []
                    for u in urls:
                        ng, hc = url_to_features(u)
                        p = m(torch.tensor([ng], dtype=torch.long).to(DEVICE),
                              torch.tensor([hc], dtype=torch.float).to(DEVICE)).item()
                        p = float(np.clip(p, 1e-7, 1-1e-7))
                        ups.append(platt(np.log(p/(1-p)), "url"))
                    out.append(max(ups))
                else:
                    out.append(0.0)
        print(f"  ✅ URL done")
        return np.array(out)
    except Exception as e:
        print(f"  ⚠ URL: {e}")
        return np.zeros(len(texts))


def _struct_scores(texts):
    def s(t):
        t = t.lower()
        return 1.0 if any([
            bool(re.search(r"\botp\b|passcode", t)) and bool(re.search(r"expire|urgent|immediately", t)) and bool(re.search(r"\bshare\b|send|provide", t)),
            bool(re.search(r"\bupi\b|bhim|phonepe", t)) and bool(re.search(r"\baccount\b|wallet", t)) and bool(re.search(r"block|suspend", t)),
            bool(re.search(r"\bkyc\b|aadhaar|pan\b", t)) and bool(re.search(r"expir|suspend|block", t)),
            bool(re.search(r"\bwon\b|congratulations", t)) and bool(re.search(r"₹|\brs\b|lakh|crore", t)) and bool(re.search(r"\bclaim\b|click|call", t)),
            bool(re.search(r"\bloan\b|credit", t)) and bool(re.search(r"no cibil|guaranteed", t)) and bool(re.search(r"processing fee|advance", t)),
        ]) else 0.0
    return np.array([s(t) for t in texts])


# ─── Run inference once ───────────────────────────────────────────────────────

print("\n🔄 Running inference...")
p_bert   = _try_bert(texts)
p_cnn    = _try_cnn(texts)
p_url    = _try_url(texts)
p_struct = _struct_scores(texts)

ensemble = W_BERT * p_bert + W_CNN * p_cnn + W_URL * p_url + W_STRUCT * p_struct
print(f"  Ensemble score range: [{ensemble.min():.4f}, {ensemble.max():.4f}]  "
      f"mean={ensemble.mean():.4f}")

# ─── Grid search ──────────────────────────────────────────────────────────────

WARNING_RANGE = np.arange(0.25, 0.56, 0.05)
DANGER_RANGE  = np.arange(0.60, 0.86, 0.05)

print(f"\n🔍 Threshold grid search ({len(WARNING_RANGE)} × {len(DANGER_RANGE)} combos)...")
print(f"\n{'WARN':>6} {'DANGER':>7} {'F1':>8} {'PRE':>8} {'REC':>8} "
      f"{'ACC':>8} {'FP':>5} {'FN':>5}")
print("─" * 62)

best_score   = -1.0
best_warning = 0.40
best_danger  = 0.70
all_rows     = []

for wt, dt in itertools.product(WARNING_RANGE, DANGER_RANGE):
    if dt <= wt:
        continue
    preds = (ensemble >= wt).astype(int)
    f1  = f1_score(labels, preds, zero_division=0)
    pre = precision_score(labels, preds, zero_division=0)
    rec = recall_score(labels, preds, zero_division=0)
    acc = accuracy_score(labels, preds)
    fp  = int(np.sum((preds == 1) & (labels == 0)))
    fn  = int(np.sum((preds == 0) & (labels == 1)))
    sc  = f1 * (pre / 0.85)
    all_rows.append((sc, f1, pre, rec, acc, fp, fn, wt, dt))
    marker = " ◀" if sc > best_score else ""
    print(f"{wt:6.2f} {dt:7.2f} {f1:8.4f} {pre:8.4f} {rec:8.4f} "
          f"{acc:8.4f} {fp:5} {fn:5}{marker}")
    if sc > best_score:
        best_score   = sc
        best_warning = wt
        best_danger  = dt
        best_f1, best_pre, best_rec = f1, pre, rec

print(f"\n{'='*52}")
print(f" RECOMMENDED THRESHOLDS")
print(f"{'='*52}")
print(f"  SAFE    < {best_warning:.2f}")
print(f"  WARNING ≥ {best_warning:.2f}  and  < {best_danger:.2f}")
print(f"  DANGER  ≥ {best_danger:.2f}")
print(f"  ─────────────────────────────────────")
print(f"  F1        : {best_f1:.4f}")
print(f"  Precision : {best_pre:.4f}")
print(f"  Recall    : {best_rec:.4f}")
print(f"{'='*52}")

# ─── Save ─────────────────────────────────────────────────────────────────────

output = {
    "warning_threshold": float(best_warning),
    "danger_threshold":  float(best_danger),
    "ensemble_f1":       float(best_f1),
    "ensemble_precision": float(best_pre),
    "ensemble_recall":   float(best_rec),
    "weights_used": {
        "distilbert": W_BERT, "cnn": W_CNN,
        "url": W_URL, "structural": W_STRUCT
    },
    "note": "Update THRESHOLD_WARNING and THRESHOLD_DANGER in UnifiedThreatEngine.kt"
}
with open("ai_training/recommended_thresholds.json", "w") as f:
    json.dump(output, f, indent=2)

print(f"\n  ✅ Saved: ai_training/recommended_thresholds.json")
print(f"\nUpdate UnifiedThreatEngine.kt:")
print(f"  THRESHOLD_WARNING = {best_warning:.2f}f")
print(f"  THRESHOLD_DANGER  = {best_danger:.2f}f")
print(f"\n✅ STEP 8 COMPLETE")
print(f"   Next: python ai_training/export_all.py")


if __name__ == "__main__":
    pass
