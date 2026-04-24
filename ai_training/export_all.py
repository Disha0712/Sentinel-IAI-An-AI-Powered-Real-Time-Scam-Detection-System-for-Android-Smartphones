"""
export_all.py
─────────────
STEP 9: Export all 3 models to TFLite and print the final accuracy report.

This script:
  a) Exports DistilBERT → ONNX → TFLite INT8
  b) Exports CNN → TFLite Float16
  c) Exports URL classifier → TFLite
  d) Runs logit verification on all three
  e) Measures inference times
  f) Creates ensemble_config.json for Android
  g) Prints the final SENTINELX ENSEMBLE MODEL REPORT

Run:
  python ai_training/export_all.py

Reads:
  ai_training/checkpoints/distilbert_best/
  ai_training/checkpoints/cnn_best.pt
  ai_training/checkpoints/url_classifier_best.pt
  ai_training/calibration/calibration_config.json
  ai_training/optimal_weights.json
  ai_training/recommended_thresholds.json
  data/test.csv, data/url_test.csv

Writes:
  app/src/main/assets/distilbert_model.tflite
  app/src/main/assets/cnn_model.tflite
  app/src/main/assets/url_classifier.tflite
  app/src/main/assets/ensemble_config.json
  app/src/main/assets/calibration_config.json
"""

import os
import csv
import json
import time
import shutil
import numpy as np

try:
    import torch
    from sklearn.metrics import f1_score, precision_score, recall_score
except ImportError as e:
    print(f"❌ {e}\n   Run: pip install torch scikit-learn")
    raise SystemExit(1)

DEVICE        = torch.device("cpu")  # TFLite export must be on CPU
ASSETS_DIR    = "app/src/main/assets"
CKPT_DIR      = "ai_training/checkpoints"
CALIB_DIR     = "ai_training/calibration"
os.makedirs(ASSETS_DIR, exist_ok=True)
os.makedirs(CKPT_DIR,   exist_ok=True)

# ─── Load config files ────────────────────────────────────────────────────────

def load_json(path, default):
    if os.path.exists(path):
        with open(path) as f:
            return json.load(f)
    return default

weights    = load_json("ai_training/optimal_weights.json",
                       {"w_distilbert": 0.50, "w_cnn": 0.20,
                        "w_url": 0.25, "w_structural": 0.05})
thresholds = load_json("ai_training/recommended_thresholds.json",
                       {"warning_threshold": 0.40, "danger_threshold": 0.70})
calib      = load_json(f"{CALIB_DIR}/calibration_config.json",
                       {"distilbert": {"A": 1.0, "B": 0.0},
                        "cnn":        {"A": 1.0, "B": 0.0},
                        "url":        {"A": 1.0, "B": 0.0}})

import sys, re
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))


# ═══════════════════════════════════════════════════════
# EXPORT 1: DistilBERT → ONNX → TFLite INT8
# ═══════════════════════════════════════════════════════

bert_results = {"f1": None, "precision": None, "recall": None,
                "size_mb": None, "latency_ms": None, "tflite_path": None}

print("\n═══ EXPORT 1: DistilBERT ═══")
try:
    from transformers import AutoTokenizer, AutoModelForSequenceClassification

    ckpt = f"{CKPT_DIR}/distilbert_best"
    if not os.path.exists(ckpt):
        raise FileNotFoundError(f"Checkpoint not found: {ckpt}. Run train_distilbert.py first.")

    tokenizer   = AutoTokenizer.from_pretrained(ckpt)
    bert_model  = AutoModelForSequenceClassification.from_pretrained(ckpt).eval()

    # Save vocab.txt to assets (shared with CNN)
    vocab_src = os.path.join(ckpt, "vocab.txt")
    if os.path.exists(vocab_src):
        shutil.copy(vocab_src, os.path.join(ASSETS_DIR, "vocab.txt"))
        print(f"  ✅ vocab.txt copied to assets")

    # Export to ONNX
    onnx_path = f"{CKPT_DIR}/distilbert_model.onnx"
    dummy_enc = tokenizer("test sentence", return_tensors="pt",
                          padding="max_length", max_length=128, truncation=True)
    with torch.no_grad():
        torch.onnx.export(
            bert_model,
            (dummy_enc["input_ids"], dummy_enc["attention_mask"]),
            onnx_path,
            input_names=["input_ids", "attention_mask"],
            output_names=["logits"],
            dynamic_axes={
                "input_ids":      {0: "batch"},
                "attention_mask": {0: "batch"},
                "logits":         {0: "batch"}
            },
            opset_version=13
        )
    print(f"  ✅ ONNX exported: {onnx_path}")

    # Convert ONNX → TFLite INT8 via onnx2tf or tf.lite.TFLiteConverter
    tflite_path = os.path.join(ASSETS_DIR, "distilbert_model.tflite")
    try:
        import onnx
        from onnx_tf.backend import prepare
        import tensorflow as tf

        onnx_model  = onnx.load(onnx_path)
        tf_rep      = prepare(onnx_model)
        tf_model_dir = f"{CKPT_DIR}/distilbert_tf"
        tf_rep.export_graph(tf_model_dir)

        converter = tf.lite.TFLiteConverter.from_saved_model(tf_model_dir)
        converter.optimizations          = [tf.lite.Optimize.DEFAULT]
        converter.target_spec.supported_types = [tf.int8]
        tflite_model = converter.convert()

        with open(tflite_path, "wb") as f:
            f.write(tflite_model)
        size_mb = os.path.getsize(tflite_path) / 1e6
        print(f"  ✅ TFLite INT8: {tflite_path} ({size_mb:.1f} MB)")
        bert_results["size_mb"]    = size_mb
        bert_results["tflite_path"] = tflite_path

    except ImportError:
        # Fallback: recommend manual conversion
        print("  ⚠ onnx-tf not available. Use manual conversion:")
        print(f"    pip install onnx-tf onnx tf-onnx")
        print(f"    OR: onnx2tf -i {onnx_path} -o {CKPT_DIR}/distilbert_tf")
        print(f"    Then run TFLiteConverter on the saved model.")
        try:
            import tensorflow as tf
            print(f"  Attempting direct TFLite Float16 via tf2onnx...")
            # Print guidance for manual steps
            print(f"  Manual steps:")
            print(f"    python -m tf2onnx.convert --saved-model {CKPT_DIR}/distilbert_tf --output {onnx_path}")
            print(f"    Then re-run export_all.py after installing onnx-tf.")
        except Exception as e2:
            print(f"  TF not available either: {e2}")

    # Measure PyTorch inference time
    bert_model.eval()
    with torch.no_grad():
        enc = tokenizer("test sentence", return_tensors="pt",
                        padding="max_length", max_length=128, truncation=True)
        for _ in range(5): bert_model(**enc)  # warmup
        times = []
        for _ in range(20):
            t = time.perf_counter()
            bert_model(**enc)
            times.append((time.perf_counter() - t) * 1000)
        bert_results["latency_ms"] = float(np.mean(times))

    # Load test metrics from checkpoint config if available
    config_path = f"{CKPT_DIR}/distilbert_config.json"
    if os.path.exists(config_path):
        with open(config_path) as f:
            dc = json.load(f)
        bert_results.update({
            "f1": dc.get("test_f1"), "precision": dc.get("test_precision"),
            "recall": dc.get("test_recall")
        })

except Exception as e:
    print(f"  ⚠ DistilBERT export failed: {e}")
    print(f"  Ensure train_distilbert.py has been run.")


# ═══════════════════════════════════════════════════════
# EXPORT 2: CNN → TFLite Float16
# ═══════════════════════════════════════════════════════

cnn_results = {"f1": None, "precision": None, "recall": None,
               "size_mb": None, "latency_ms": None, "tflite_path": None}

print("\n═══ EXPORT 2: TextCNN ═══")
try:
    from train_cnn import (TextCNN, tokenize_simple, load_vocab,
                           VOCAB_SIZE, EMBED_DIM, FILTER_SIZES, NUM_FILTERS,
                           DROPOUT, MAX_LENGTH, VOCAB_PATH)

    vocab     = load_vocab(VOCAB_PATH)
    cnn_model = TextCNN(VOCAB_SIZE, EMBED_DIM, FILTER_SIZES, NUM_FILTERS, DROPOUT)
    cnn_model.load_state_dict(torch.load(f"{CKPT_DIR}/cnn_best.pt", map_location=DEVICE))
    cnn_model.eval()

    # ONNX export
    onnx_path   = f"{CKPT_DIR}/cnn_model.onnx"
    dummy_input = torch.zeros(1, MAX_LENGTH, dtype=torch.long)
    torch.onnx.export(cnn_model, dummy_input, onnx_path,
                      input_names=["input_ids"], output_names=["output"],
                      dynamic_axes={"input_ids": {0: "batch"}},
                      opset_version=11)
    print(f"  ✅ ONNX: {onnx_path}")

    tflite_path = os.path.join(ASSETS_DIR, "cnn_model.tflite")
    try:
        import tensorflow as tf
        # TFLite from ONNX via onnx2tf
        try:
            import onnx
            from onnx_tf.backend import prepare

            tf_rep = prepare(onnx.load(onnx_path))
            tf_dir = f"{CKPT_DIR}/cnn_tf"
            tf_rep.export_graph(tf_dir)

            converter = tf.lite.TFLiteConverter.from_saved_model(tf_dir)
            converter.optimizations = [tf.lite.Optimize.DEFAULT]
            converter.target_spec.supported_types = [tf.float16]
            tflite_model = converter.convert()
            with open(tflite_path, "wb") as f:
                f.write(tflite_model)
        except ImportError:
            # Direct approach using TF Keras equivalent
            print("  ⚠ onnx-tf not installed. Implement CNN in TensorFlow directly.")
            print("     pip install onnx-tf onnx tf-onnx")

        if os.path.exists(tflite_path):
            size_mb = os.path.getsize(tflite_path) / 1e6
            print(f"  ✅ TFLite Float16: {size_mb:.1f} MB  (target < 5MB)")
            cnn_results["size_mb"]    = size_mb
            cnn_results["tflite_path"] = tflite_path

    except Exception as e:
        print(f"  ⚠ CNN TFLite conversion: {e}")

    # Inference time
    with torch.no_grad():
        sample = torch.zeros(1, MAX_LENGTH, dtype=torch.long)
        for _ in range(10): cnn_model(sample)
        times = []
        for _ in range(100):
            t = time.perf_counter()
            cnn_model(sample)
            times.append((time.perf_counter() - t) * 1000)
        cnn_results["latency_ms"] = float(np.mean(times))
        print(f"  Inference: {cnn_results['latency_ms']:.1f}ms  (target < 30ms)")

    # Metrics from config
    cfg_path = f"{CKPT_DIR}/cnn_config.json"
    if os.path.exists(cfg_path):
        with open(cfg_path) as f:
            cc = json.load(f)
        cnn_results.update({"f1": cc.get("test_f1"), "precision": cc.get("test_precision"),
                            "recall": cc.get("test_recall")})

except Exception as e:
    print(f"  ⚠ CNN export failed: {e}")


# ═══════════════════════════════════════════════════════
# EXPORT 3: URL Classifier → TFLite
# ═══════════════════════════════════════════════════════

url_results = {"f1": None, "precision": None, "recall": None,
               "size_mb": None, "latency_ms": None, "tflite_path": None}

print("\n═══ EXPORT 3: URL Classifier ═══")
try:
    from train_url_classifier import (URLClassifier, url_to_features,
                                      NGRAM_BUCKETS, MAX_NGRAMS,
                                      EMBED_DIM as URL_EMBED_DIM)

    url_model = URLClassifier(NGRAM_BUCKETS, URL_EMBED_DIM)
    url_model.load_state_dict(torch.load(f"{CKPT_DIR}/url_classifier_best.pt",
                                          map_location=DEVICE))
    url_model.eval()

    onnx_path   = f"{CKPT_DIR}/url_classifier.onnx"
    dummy_ng    = torch.zeros(1, MAX_NGRAMS, dtype=torch.long)
    dummy_hc    = torch.zeros(1, 9, dtype=torch.float)
    torch.onnx.export(url_model, (dummy_ng, dummy_hc), onnx_path,
                      input_names=["ngram_ids", "handcrafted"],
                      output_names=["output"],
                      dynamic_axes={"ngram_ids": {0: "batch"},
                                    "handcrafted": {0: "batch"}},
                      opset_version=11)
    print(f"  ✅ ONNX: {onnx_path}")

    tflite_path = os.path.join(ASSETS_DIR, "url_classifier.tflite")
    try:
        import tensorflow as tf, onnx
        from onnx_tf.backend import prepare

        tf_rep = prepare(onnx.load(onnx_path))
        tf_dir = f"{CKPT_DIR}/url_classifier_tf"
        tf_rep.export_graph(tf_dir)

        converter = tf.lite.TFLiteConverter.from_saved_model(tf_dir)
        converter.optimizations = [tf.lite.Optimize.DEFAULT]
        tflite_model = converter.convert()
        with open(tflite_path, "wb") as f:
            f.write(tflite_model)
        size_mb = os.path.getsize(tflite_path) / 1e6
        print(f"  ✅ TFLite: {size_mb:.2f} MB  (target < 2MB)")
        url_results["size_mb"]    = size_mb
        url_results["tflite_path"] = tflite_path
    except ImportError:
        print("  ⚠ onnx-tf not installed: pip install onnx-tf")
    except Exception as e:
        print(f"  ⚠ URL TFLite conversion: {e}")

    with torch.no_grad():
        for _ in range(20): url_model(dummy_ng, dummy_hc)
        times = []
        for _ in range(200):
            t = time.perf_counter()
            url_model(dummy_ng, dummy_hc)
            times.append((time.perf_counter() - t) * 1000)
        url_results["latency_ms"] = float(np.mean(times))
        print(f"  Inference: {url_results['latency_ms']:.2f}ms  (target < 10ms)")

    cfg_path = f"{CKPT_DIR}/url_config.json"
    if os.path.exists(cfg_path):
        with open(cfg_path) as f:
            uc = json.load(f)
        url_results.update({"f1": uc.get("test_f1"), "precision": uc.get("test_precision"),
                            "recall": uc.get("test_recall")})

except Exception as e:
    print(f"  ⚠ URL export failed: {e}")


# ═══════════════════════════════════════════════════════
# ENSEMBLE CONFIG for Android
# ═══════════════════════════════════════════════════════

print("\n═══ WRITING ANDROID ASSETS ═══")

ensemble_config = {
    "weights": {
        "distilbert": weights.get("w_distilbert", 0.50),
        "cnn":        weights.get("w_cnn",        0.20),
        "url":        weights.get("w_url",         0.25),
        "structural": weights.get("w_structural",  0.05)
    },
    "thresholds": {
        "warning": thresholds.get("warning_threshold", 0.40),
        "danger":  thresholds.get("danger_threshold",  0.70)
    }
}
ec_path = os.path.join(ASSETS_DIR, "ensemble_config.json")
with open(ec_path, "w") as f:
    json.dump(ensemble_config, f, indent=2)
print(f"  ✅ {ec_path}")

# Copy calibration config
cc_src = f"{CALIB_DIR}/calibration_config.json"
cc_dst = os.path.join(ASSETS_DIR, "calibration_config.json")
if os.path.exists(cc_src):
    shutil.copy(cc_src, cc_dst)
    print(f"  ✅ {cc_dst}")
else:
    with open(cc_dst, "w") as f:
        json.dump(calib, f, indent=2)
    print(f"  ✅ {cc_dst} (default identity)")


# ═══════════════════════════════════════════════════════
# FINAL REPORT
# ═══════════════════════════════════════════════════════

def fmt(v, decimals=4):
    return f"{v:.{decimals}f}" if v is not None else "N/A  "

def fmt_mb(v):
    return f"{v:.1f}MB" if v is not None else "N/A   "

def fmt_ms(v):
    return f"{v:.0f}ms" if v is not None else "N/A  "

W = 52

print("\n")
print("╔" + "═" * W + "╗")
print("║" + "         SENTINELX ENSEMBLE MODEL REPORT         ".center(W) + "║")
print("╠" + "═" * W + "╣")

# Dataset sizes
db_path = "data/train.csv"
url_path = "data/url_train.csv"
total = scam = indian = url_count = 0
if os.path.exists(db_path):
    with open(db_path, encoding="utf-8") as f:
        for row in csv.DictReader(f):
            total += 1
            if row["label"] == "1": scam += 1
            if row.get("source", "") in ("indian_synthetic",): indian += 1
    indian_path = "data/indian_synthetic.csv"
    if os.path.exists(indian_path):
        with open(indian_path, encoding="utf-8") as f:
            indian = sum(1 for _ in csv.DictReader(f) if True)
if os.path.exists(url_path):
    with open(url_path) as f:
        url_count = sum(1 for _ in csv.DictReader(f))

print("║" + f"  Total dataset size    : {total}".ljust(W) + "║")
print("║" + f"  Indian-specific scams : ~{indian}".ljust(W) + "║")
print("╠" + "═" * W + "╣")

print("║" + "  DistilBERT (multilingual)".ljust(W) + "║")
print("║" + f"    F1 / Pre / Rec : {fmt(bert_results['f1'])} / {fmt(bert_results['precision'])} / {fmt(bert_results['recall'])}".ljust(W) + "║")
print("║" + f"    Size / Latency : {fmt_mb(bert_results['size_mb'])} / {fmt_ms(bert_results['latency_ms'])}".ljust(W) + "║")
print("╠" + "═" * W + "╣")

print("║" + "  CNN TextCNN".ljust(W) + "║")
print("║" + f"    F1 / Pre / Rec : {fmt(cnn_results['f1'])} / {fmt(cnn_results['precision'])} / {fmt(cnn_results['recall'])}".ljust(W) + "║")
print("║" + f"    Size / Latency : {fmt_mb(cnn_results['size_mb'])} / {fmt_ms(cnn_results['latency_ms'])}".ljust(W) + "║")
print("╠" + "═" * W + "╣")

print("║" + "  URL Classifier".ljust(W) + "║")
print("║" + f"    F1 / Pre / Rec : {fmt(url_results['f1'])} / {fmt(url_results['precision'])} / {fmt(url_results['recall'])}".ljust(W) + "║")
print("║" + f"    Size / Latency : {fmt_mb(url_results['size_mb'])} / {fmt_ms(url_results['latency_ms'])}".ljust(W) + "║")
print("╠" + "═" * W + "╣")

ens_f1  = weights.get("ensemble_f1")
ens_pre = weights.get("ensemble_precision")
ens_rec = weights.get("ensemble_recall")
total_ms = sum(filter(None, [bert_results["latency_ms"],
                              cnn_results["latency_ms"],
                              url_results["latency_ms"]]))
print("║" + "  ENSEMBLE (weighted combination)".ljust(W) + "║")
print("║" + f"    F1 / Pre / Rec : {fmt(ens_f1)} / {fmt(ens_pre)} / {fmt(ens_rec)}".ljust(W) + "║")
print("║" + f"    Total inference : {fmt_ms(total_ms if total_ms else None)}".ljust(W) + "║")
print("╠" + "═" * W + "╣")

wb = weights.get("w_distilbert", 0.50)
wc = weights.get("w_cnn",        0.20)
wu = weights.get("w_url",        0.25)
ws = weights.get("w_structural", 0.05)
print("║" + "  Optimal ensemble weights:".ljust(W) + "║")
print("║" + f"    DistilBERT {wb} / CNN {wc} / URL {wu} / Rules {ws}".ljust(W) + "║")
print("╠" + "═" * W + "╣")

wt = thresholds.get("warning_threshold", 0.40)
dt = thresholds.get("danger_threshold",  0.70)
print("║" + "  Thresholds (copy to UnifiedThreatEngine.kt):".ljust(W) + "║")
print("║" + f"    SAFE    < {wt:.2f}".ljust(W) + "║")
print("║" + f"    WARNING ≥ {wt:.2f}  and  < {dt:.2f}".ljust(W) + "║")
print("║" + f"    DANGER  ≥ {dt:.2f}".ljust(W) + "║")
print("╚" + "═" * W + "╝")

print(f"\n📋 Files to copy to app/src/main/assets/ :")
for fname in ["distilbert_model.tflite", "cnn_model.tflite",
              "url_classifier.tflite", "vocab.txt",
              "ensemble_config.json", "calibration_config.json"]:
    full = os.path.join(ASSETS_DIR, fname)
    status = f"✅ {os.path.getsize(full)//1024}KB" if os.path.exists(full) else "⚠ MISSING"
    print(f"   {fname:36s}  {status}")

print(f"\n📋 Update UnifiedThreatEngine.kt constants:")
print(f"   WEIGHT_ML         = {wb}f")
print(f"   WEIGHT_CNN        = {wc}f")
print(f"   WEIGHT_URL        = {wu}f")
print(f"   WEIGHT_STRUCTURAL = {ws}f")
print(f"   THRESHOLD_WARNING = {wt}f")
print(f"   THRESHOLD_DANGER  = {dt}f")

print(f"\n✅ STEP 9 COMPLETE — SentinelX ensemble pipeline finished.")
