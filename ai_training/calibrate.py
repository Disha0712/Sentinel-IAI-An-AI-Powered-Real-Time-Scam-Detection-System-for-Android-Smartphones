"""
calibrate.py
────────────
STEP 6: Platt scaling calibration for all 3 models.

Ensures that when DistilBERT says 0.70, it truly means
70% confidence — not an uncalibrated logit value.

Method: Fit LogisticRegression (Platt scaling) on validation set logits.

Run:
  python ai_training/calibrate.py

Reads:
  data/val.csv, data/url_test.csv
  ai_training/checkpoints/distilbert_best/
  ai_training/checkpoints/cnn_best.pt
  ai_training/checkpoints/url_classifier_best.pt

Saves:
  ai_training/calibration/distilbert_calib.json
  ai_training/calibration/cnn_calib.json
  ai_training/calibration/url_calib.json
  ai_training/calibration/calibration_config.json  ← copy to app/src/main/assets/
"""

import os
import csv
import json
import numpy as np

os.makedirs("ai_training/calibration", exist_ok=True)

try:
    import torch
    from sklearn.linear_model import LogisticRegression
    from sklearn.metrics import brier_score_loss
except ImportError as e:
    print(f"❌ Missing: {e}")
    print("   Run: pip install torch scikit-learn")
    raise SystemExit(1)

DEVICE = torch.device("cuda" if torch.cuda.is_available() else "cpu")


# ─── Helpers ──────────────────────────────────────────────────────────────────

def load_csv(path, url_col=False):
    texts, labels = [], []
    if not os.path.exists(path):
        return texts, labels
    with open(path, encoding="utf-8") as f:
        for row in csv.DictReader(f):
            key = "url" if url_col and "url" in row else "text"
            texts.append(row.get(key, row.get("text", row.get("url", ""))).strip())
            labels.append(int(row["label"]))
    return texts, labels


def platt_fit(logits, labels):
    logits = np.array(logits).reshape(-1, 1)
    clf = LogisticRegression(C=1e10, solver="lbfgs", max_iter=1000)
    clf.fit(logits, np.array(labels))
    return {"A": float(clf.coef_[0][0]), "B": float(clf.intercept_[0])}


def platt_apply(logits, A, B):
    return 1.0 / (1.0 + np.exp(-(A * np.array(logits) + B)))


def report_improvement(labels, before, after, name):
    b1 = brier_score_loss(labels, before)
    b2 = brier_score_loss(labels, after)
    pct = (b1 - b2) / b1 * 100 if b1 > 0 else 0
    print(f"  {name:12s}: Brier {b1:.4f} → {b2:.4f}  ({pct:+.1f}%)")


def save_fallback(model_key, path, reason):
    print(f"  ⚠ Skipping {model_key}: {reason}")
    with open(path, "w") as f:
        json.dump({"A": 1.0, "B": 0.0, "model": model_key, "skipped": reason}, f, indent=2)


# ═══════════════════════════════════════════════════════
# MODEL 1: DistilBERT
# ═══════════════════════════════════════════════════════

print("\n═══ CALIBRATING DISTILBERT ═══")
OUT_BERT = "ai_training/calibration/distilbert_calib.json"
try:
    from transformers import AutoTokenizer, AutoModelForSequenceClassification

    texts, labels = load_csv("data/val.csv")
    if not texts:
        raise FileNotFoundError("data/val.csv not found or empty")

    ckpt = "ai_training/checkpoints/distilbert_best"
    if not os.path.exists(ckpt):
        raise FileNotFoundError(f"Checkpoint not found: {ckpt}")

    tokenizer  = AutoTokenizer.from_pretrained(ckpt)
    bert_model = AutoModelForSequenceClassification.from_pretrained(ckpt).eval().to(DEVICE)

    logits_list = []
    BATCH = 32
    with torch.no_grad():
        for i in range(0, len(texts), BATCH):
            enc = tokenizer(texts[i:i+BATCH], padding=True, truncation=True,
                            max_length=128, return_tensors="pt").to(DEVICE)
            out = bert_model(**enc)
            logits_list.extend((out.logits[:, 1] - out.logits[:, 0]).cpu().numpy().tolist())
    probs_before = torch.sigmoid(torch.tensor(logits_list)).numpy()
    params = platt_fit(logits_list, labels)
    probs_after  = platt_apply(logits_list, params["A"], params["B"])
    report_improvement(labels, probs_before, probs_after, "DistilBERT")
    params["model"] = "distilbert"
    with open(OUT_BERT, "w") as f: json.dump(params, f, indent=2)
    print(f"  ✅ A={params['A']:.4f}  B={params['B']:.4f}")
except Exception as e:
    save_fallback("distilbert", OUT_BERT, str(e))


# ═══════════════════════════════════════════════════════
# MODEL 2: CNN
# ═══════════════════════════════════════════════════════

print("\n═══ CALIBRATING CNN ═══")
OUT_CNN = "ai_training/calibration/cnn_calib.json"
try:
    import sys
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    from train_cnn import (TextCNN, tokenize_simple, load_vocab,
                           VOCAB_SIZE, EMBED_DIM, FILTER_SIZES, NUM_FILTERS,
                           DROPOUT, MAX_LENGTH, VOCAB_PATH)

    texts, labels = load_csv("data/val.csv")
    if not texts:
        raise FileNotFoundError("data/val.csv not found or empty")

    vocab     = load_vocab(VOCAB_PATH)
    cnn_model = TextCNN(VOCAB_SIZE, EMBED_DIM, FILTER_SIZES, NUM_FILTERS, DROPOUT).to(DEVICE)
    cnn_model.load_state_dict(torch.load("ai_training/checkpoints/cnn_best.pt", map_location=DEVICE))
    cnn_model.eval()

    logits_cnn = []
    with torch.no_grad():
        for text in texts:
            ids  = tokenize_simple(text, vocab, MAX_LENGTH)
            prob = cnn_model(torch.tensor([ids], dtype=torch.long).to(DEVICE)).item()
            prob = float(np.clip(prob, 1e-7, 1 - 1e-7))
            logits_cnn.append(np.log(prob / (1 - prob)))

    probs_before = torch.sigmoid(torch.tensor(logits_cnn)).numpy()
    params = platt_fit(logits_cnn, labels)
    probs_after  = platt_apply(logits_cnn, params["A"], params["B"])
    report_improvement(labels, probs_before, probs_after, "CNN")
    params["model"] = "cnn"
    with open(OUT_CNN, "w") as f: json.dump(params, f, indent=2)
    print(f"  ✅ A={params['A']:.4f}  B={params['B']:.4f}")
except Exception as e:
    save_fallback("cnn", OUT_CNN, str(e))


# ═══════════════════════════════════════════════════════
# MODEL 3: URL Classifier
# ═══════════════════════════════════════════════════════

print("\n═══ CALIBRATING URL CLASSIFIER ═══")
OUT_URL = "ai_training/calibration/url_calib.json"
try:
    from train_url_classifier import (URLClassifier, url_to_features,
                                      NGRAM_BUCKETS, MAX_NGRAMS,
                                      EMBED_DIM as URL_EMBED_DIM)

    url_texts, url_labels = load_csv("data/url_test.csv", url_col=True)
    if not url_texts:
        raise FileNotFoundError("data/url_test.csv not found or empty")

    url_model = URLClassifier(NGRAM_BUCKETS, URL_EMBED_DIM).to(DEVICE)
    url_model.load_state_dict(torch.load("ai_training/checkpoints/url_classifier_best.pt",
                                          map_location=DEVICE))
    url_model.eval()

    logits_url = []
    with torch.no_grad():
        for url in url_texts:
            ng, hc = url_to_features(url)
            prob = url_model(
                torch.tensor([ng], dtype=torch.long).to(DEVICE),
                torch.tensor([hc], dtype=torch.float).to(DEVICE)
            ).item()
            prob = float(np.clip(prob, 1e-7, 1 - 1e-7))
            logits_url.append(np.log(prob / (1 - prob)))

    probs_before = torch.sigmoid(torch.tensor(logits_url)).numpy()
    params = platt_fit(logits_url, url_labels)
    probs_after  = platt_apply(logits_url, params["A"], params["B"])
    report_improvement(url_labels, probs_before, probs_after, "URL")
    params["model"] = "url"
    with open(OUT_URL, "w") as f: json.dump(params, f, indent=2)
    print(f"  ✅ A={params['A']:.4f}  B={params['B']:.4f}")
except Exception as e:
    save_fallback("url", OUT_URL, str(e))


# ─── Bundle for Android ───────────────────────────────────────────────────────

combined = {}
for key, path in [("distilbert", OUT_BERT), ("cnn", OUT_CNN), ("url", OUT_URL)]:
    with open(path) as f:
        d = json.load(f)
    combined[key] = {"A": d["A"], "B": d["B"]}

bundle_path = "ai_training/calibration/calibration_config.json"
with open(bundle_path, "w") as f:
    json.dump(combined, f, indent=2)

print("\n═══ SUMMARY ═══")
for key in ("distilbert", "cnn", "url"):
    c = combined[key]
    print(f"  {key:12s}: A={c['A']:.4f}  B={c['B']:.4f}")

print(f"\n  ✅ {bundle_path}")
print(f"     Copy to: app/src/main/assets/calibration_config.json")
print(f"\n✅ STEP 6 COMPLETE")
print(f"   Next: python ai_training/tune_ensemble.py")


if __name__ == "__main__":
    pass  # all code runs at module level — just run the script directly
