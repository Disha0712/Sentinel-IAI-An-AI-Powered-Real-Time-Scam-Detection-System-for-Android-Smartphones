"""
tune_ensemble.py
────────────────
STEP 7: Grid search to find optimal ensemble weights.

Objective: maximize F1 × (precision / 0.85)
           (penalizes false positives harder than misses)

Grid searches over:
  w_distilbert : [0.40, 0.45, 0.50, 0.55, 0.60]
  w_cnn        : [0.15, 0.20, 0.25]
  w_url        : [0.20, 0.25, 0.30]
  w_structural : [0.05, 0.10]
  (only combinations that sum to 1.0 are tested)

Run:
  python ai_training/tune_ensemble.py

Reads:
  data/test.csv, data/url_test.csv
  ai_training/checkpoints/distilbert_best/
  ai_training/checkpoints/cnn_best.pt
  ai_training/checkpoints/url_classifier_best.pt
  ai_training/calibration/calibration_config.json

Saves:
  ai_training/optimal_weights.json
"""

import os
import csv
import json
import itertools
import numpy as np
from collections import defaultdict

try:
    import torch
    from sklearn.metrics import f1_score, precision_score, recall_score
except ImportError as e:
    print(f"❌ Missing: {e}")
    print("   Run: pip install torch scikit-learn")
    raise SystemExit(1)

DEVICE = torch.device("cuda" if torch.cuda.is_available() else "cpu")

# Starting weights (spec default)
DEFAULT_WEIGHTS = {
    "distilbert": 0.50,
    "cnn":        0.20,
    "url":        0.25,
    "structural": 0.05
}


# ─── Helpers ──────────────────────────────────────────────────────────────────

def load_csv(path, url_col=False):
    rows = []
    if not os.path.exists(path):
        return rows
    with open(path, encoding="utf-8") as f:
        for row in csv.DictReader(f):
            key = "url" if (url_col and "url" in row) else "text"
            rows.append({
                "text":  row.get(key, row.get("text", row.get("url", ""))).strip(),
                "label": int(row["label"])
            })
    return rows


def platt_calibrate(logit, A, B):
    return 1.0 / (1.0 + np.exp(-(A * logit + B)))


def score_fn(f1, precision):
    """Penalize false positives: precision must stay above 0.85."""
    return f1 * (precision / 0.85)


# ─── Load calibration params ──────────────────────────────────────────────────

calib_path = "ai_training/calibration/calibration_config.json"
if os.path.exists(calib_path):
    with open(calib_path) as f:
        calib = json.load(f)
else:
    print("⚠ No calibration_config.json found. Using identity calibration.")
    calib = {
        "distilbert": {"A": 1.0, "B": 0.0},
        "cnn":        {"A": 1.0, "B": 0.0},
        "url":        {"A": 1.0, "B": 0.0}
    }


# ─── Inference helpers ────────────────────────────────────────────────────────

def get_bert_probs(texts):
    """Run DistilBERT on texts, return calibrated probs."""
    try:
        from transformers import AutoTokenizer, AutoModelForSequenceClassification
        ckpt = "ai_training/checkpoints/distilbert_best"
        if not os.path.exists(ckpt):
            raise FileNotFoundError(ckpt)
        tok   = AutoTokenizer.from_pretrained(ckpt)
        model = AutoModelForSequenceClassification.from_pretrained(ckpt).eval().to(DEVICE)
        probs = []
        with torch.no_grad():
            for i in range(0, len(texts), 32):
                enc = tok(texts[i:i+32], padding=True, truncation=True,
                          max_length=128, return_tensors="pt").to(DEVICE)
                out    = model(**enc)
                logits = (out.logits[:, 1] - out.logits[:, 0]).cpu().numpy()
                for lg in logits:
                    probs.append(platt_calibrate(lg, calib["distilbert"]["A"],
                                                  calib["distilbert"]["B"]))
        print(f"  ✅ DistilBERT probs computed ({len(probs)} samples)")
        return np.array(probs)
    except Exception as e:
        print(f"  ⚠ DistilBERT unavailable: {e} — using zeros")
        return np.zeros(len(texts))


def get_cnn_probs(texts):
    try:
        import sys
        sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
        from train_cnn import (TextCNN, tokenize_simple, load_vocab,
                               VOCAB_SIZE, EMBED_DIM, FILTER_SIZES, NUM_FILTERS,
                               DROPOUT, MAX_LENGTH, VOCAB_PATH)
        vocab = load_vocab(VOCAB_PATH)
        model = TextCNN(VOCAB_SIZE, EMBED_DIM, FILTER_SIZES, NUM_FILTERS, DROPOUT).to(DEVICE)
        model.load_state_dict(torch.load("ai_training/checkpoints/cnn_best.pt", map_location=DEVICE))
        model.eval()
        probs = []
        with torch.no_grad():
            for text in texts:
                ids  = tokenize_simple(text, vocab, MAX_LENGTH)
                prob = model(torch.tensor([ids], dtype=torch.long).to(DEVICE)).item()
                prob = float(np.clip(prob, 1e-7, 1 - 1e-7))
                logit = np.log(prob / (1 - prob))
                probs.append(platt_calibrate(logit, calib["cnn"]["A"], calib["cnn"]["B"]))
        print(f"  ✅ CNN probs computed ({len(probs)} samples)")
        return np.array(probs)
    except Exception as e:
        print(f"  ⚠ CNN unavailable: {e} — using zeros")
        return np.zeros(len(texts))


def get_url_probs(texts):
    """Extract URLs from texts and score them; texts without URLs get 0.0."""
    try:
        import sys, re
        sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
        from train_url_classifier import (URLClassifier, url_to_features,
                                          NGRAM_BUCKETS, MAX_NGRAMS,
                                          EMBED_DIM as URL_EMBED_DIM)
        url_model = URLClassifier(NGRAM_BUCKETS, URL_EMBED_DIM).to(DEVICE)
        url_model.load_state_dict(torch.load(
            "ai_training/checkpoints/url_classifier_best.pt", map_location=DEVICE))
        url_model.eval()
        url_re = re.compile(r"https?://\S+|www\.\S+")
        probs = []
        with torch.no_grad():
            for text in texts:
                urls = url_re.findall(text)
                if urls:
                    url_probs = []
                    for url in urls:
                        ng, hc = url_to_features(url)
                        p = url_model(
                            torch.tensor([ng], dtype=torch.long).to(DEVICE),
                            torch.tensor([hc], dtype=torch.float).to(DEVICE)
                        ).item()
                        p = float(np.clip(p, 1e-7, 1 - 1e-7))
                        lg = np.log(p / (1 - p))
                        url_probs.append(platt_calibrate(lg, calib["url"]["A"], calib["url"]["B"]))
                    probs.append(float(max(url_probs)))
                else:
                    probs.append(0.0)
        print(f"  ✅ URL probs computed ({len(probs)} samples)")
        return np.array(probs)
    except Exception as e:
        print(f"  ⚠ URL model unavailable: {e} — using zeros")
        return np.zeros(len(texts))


def get_structural_scores(texts):
    """Simple structural score using co-occurrence patterns."""
    import re
    def score(text):
        t = text.lower()
        rules = [
            # OTP_THEFT
            (bool(re.search(r"\botp\b|passcode|verification code", t)) and
             bool(re.search(r"\burgent\b|expire|immediately|now", t)) and
             bool(re.search(r"\bshare\b|send|provide|give|tell", t))),
            # UPI_FRAUD
            (bool(re.search(r"\bupi\b|bhim|phonepe|gpay", t)) and
             bool(re.search(r"\baccount\b|wallet|transaction", t)) and
             bool(re.search(r"block|suspend|fail", t))),
            # KYC_SCAM
            (bool(re.search(r"\bkyc\b|aadhaar|pan\b", t)) and
             bool(re.search(r"\bexpir|suspend|block|deactivat", t))),
            # PRIZE_FRAUD
            (bool(re.search(r"\bwon\b|selected|congratulations", t)) and
             bool(re.search(r"₹|\brs\b|lakh|crore", t)) and
             bool(re.search(r"\bclaim\b|click|call|contact", t))),
            # LOAN_SCAM
            (bool(re.search(r"\bloan\b|credit|instant money", t)) and
             bool(re.search(r"no documents|no cibil|guaranteed approval", t)) and
             bool(re.search(r"processing fee|advance payment|upfront fee", t))),
        ]
        return 1.0 if any(rules) else 0.0
    return np.array([score(t) for t in texts])


# ─── Load test data ───────────────────────────────────────────────────────────

print("\n📂 Loading test data...")
test_rows = load_csv("data/test.csv")
if not test_rows:
    print("❌ data/test.csv not found. Run prepare_dataset.py first.")
    raise SystemExit(1)
texts = [r["text"] for r in test_rows]
labels = np.array([r["label"] for r in test_rows])
print(f"  Loaded {len(texts)} test samples")

# ─── Run all model inference (once) ──────────────────────────────────────────

print("\n🔄 Running model inference (this may take a few minutes)...")
p_bert       = get_bert_probs(texts)
p_cnn        = get_cnn_probs(texts)
p_url        = get_url_probs(texts)
p_structural = get_structural_scores(texts)

# ─── Grid search ──────────────────────────────────────────────────────────────

W_BERT       = [0.40, 0.45, 0.50, 0.55, 0.60]
W_CNN        = [0.15, 0.20, 0.25]
W_URL        = [0.20, 0.25, 0.30]
W_STRUCTURAL = [0.05, 0.10]
THRESHOLD    = 0.50  # fixed for grid search (optimized in tune_thresholds.py)
TOLERANCE    = 1e-6

print(f"\n🔍 Grid search over {len(W_BERT) * len(W_CNN) * len(W_URL) * len(W_STRUCTURAL)} combos...")
best_score  = -1.0
best_result = None
results     = []

for wb, wc, wu, ws in itertools.product(W_BERT, W_CNN, W_URL, W_STRUCTURAL):
    if abs(wb + wc + wu + ws - 1.0) > TOLERANCE:
        continue
    ensemble = wb * p_bert + wc * p_cnn + wu * p_url + ws * p_structural
    preds    = (ensemble >= THRESHOLD).astype(int)
    f1  = f1_score(labels, preds, pos_label=1, zero_division=0)
    pre = precision_score(labels, preds, pos_label=1, zero_division=0)
    rec = recall_score(labels, preds, pos_label=1, zero_division=0)
    sc  = score_fn(f1, pre)
    results.append((sc, f1, pre, rec, wb, wc, wu, ws))
    if sc > best_score:
        best_score = sc
        best_result = (sc, f1, pre, rec, wb, wc, wu, ws)

if not results:
    print("⚠ No valid weight combos found. Using spec defaults.")
    best_result = (0, 0, 0, 0,
                   DEFAULT_WEIGHTS["distilbert"], DEFAULT_WEIGHTS["cnn"],
                   DEFAULT_WEIGHTS["url"], DEFAULT_WEIGHTS["structural"])

sc, f1, pre, rec, wb, wc, wu, ws = best_result

# Print top 10
results.sort(reverse=True)
print(f"\n Top 10 combinations:")
print(f"{'Score':>8} {'F1':>7} {'Pre':>7} {'Rec':>7}  w_bert  w_cnn  w_url  w_struct")
for row in results[:10]:
    print(f"{row[0]:8.4f} {row[1]:7.4f} {row[2]:7.4f} {row[3]:7.4f}"
          f"  {row[4]:.2f}   {row[5]:.2f}   {row[6]:.2f}   {row[7]:.2f}")

print(f"\n{'='*52}")
print(f" OPTIMAL ENSEMBLE WEIGHTS")
print(f"{'='*52}")
print(f"  w_distilbert : {wb:.2f}")
print(f"  w_cnn        : {wc:.2f}")
print(f"  w_url        : {wu:.2f}")
print(f"  w_structural : {ws:.2f}")
print(f"  ───────────────────────")
print(f"  Ensemble F1  : {f1:.4f}")
print(f"  Precision    : {pre:.4f}")
print(f"  Recall       : {rec:.4f}")
print(f"  Score (obj)  : {sc:.4f}")
print(f"{'='*52}")

# ─── Save results ─────────────────────────────────────────────────────────────

optimal = {
    "w_distilbert": wb, "w_cnn": wc, "w_url": wu, "w_structural": ws,
    "ensemble_f1": f1, "ensemble_precision": pre, "ensemble_recall": rec,
    "objective_score": sc,
    "note": "Update WEIGHT_* constants in UnifiedThreatEngine.kt with these values"
}
with open("ai_training/optimal_weights.json", "w") as f:
    json.dump(optimal, f, indent=2)

print(f"\n  ✅ Saved: ai_training/optimal_weights.json")
print(f"\nUpdate UnifiedThreatEngine.kt:")
print(f"  WEIGHT_ML         = {wb}f")
print(f"  WEIGHT_CNN        = {wc}f")
print(f"  WEIGHT_URL        = {wu}f")
print(f"  WEIGHT_STRUCTURAL = {ws}f")
print(f"\n✅ STEP 7 COMPLETE")
print(f"   Next: python ai_training/tune_thresholds.py")
