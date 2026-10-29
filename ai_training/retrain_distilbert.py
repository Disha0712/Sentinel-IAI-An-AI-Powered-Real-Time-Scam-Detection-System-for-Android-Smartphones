"""
Phase 2 — Retrain DistilBERT for scam detection.

Uses train_v3.csv (207 samples), validates on val_v3.csv (42 samples).
Exports to TFLite for on-device inference.

Hard Rules:
- Tune thresholds ONLY on validation split
- Never train on locked test sets
- Tag synthetic data (already tagged in CSV)
- Report real results
"""

import os
import sys
import csv
import json
import hashlib
import shutil
from datetime import datetime

import numpy as np

# Check for required packages
try:
    import torch
    from transformers import (
        DistilBertTokenizerFast, DistilBertForSequenceClassification,
        TrainingArguments, Trainer, EarlyStoppingCallback
    )
    from sklearn.metrics import (
        accuracy_score, precision_recall_fscore_support,
        confusion_matrix, roc_auc_score
    )
except ImportError as e:
    print(f"Missing dependency: {e}")
    print("Install: pip install transformers torch scikit-learn")
    sys.exit(1)

# ── Config ─────────────────────────────────────────────────────────────────
MODEL_NAME = "distilbert-base-uncased"
MAX_LEN = 128
EPOCHS = 15
BATCH_SIZE = 16
LEARNING_RATE = 2e-5
WEIGHT_DECAY = 0.01
WARMUP_RATIO = 0.1
SEED = 42

TRAIN_CSV = "ai_training/evaluation/train/train_v3.csv"
VAL_CSV = "ai_training/evaluation/validation/val_v3.csv"
OUTPUT_DIR = "ai_training/models/phase2_retrain"
TFLITE_OUT = "ai_training/models/phase2_retrain/sentinelx_model_v2.tflite"

timestamp = datetime.now().strftime("%Y%m%d_%H%M%S")

def load_csv(path):
    texts, labels = [], []
    with open(path, 'r', encoding='utf-8') as f:
        for row in csv.DictReader(f):
            texts.append(row['text'])
            labels.append(int(row['label']))
    return texts, labels

class ScamDataset(torch.utils.data.Dataset):
    def __init__(self, encodings, labels):
        self.encodings = encodings
        self.labels = labels

    def __len__(self):
        return len(self.labels)

    def __getitem__(self, idx):
        item = {k: v[idx] for k, v in self.encodings.items()}
        item['labels'] = torch.tensor(self.labels[idx], dtype=torch.long)
        return item

def compute_metrics(eval_pred):
    logits, labels = eval_pred
    preds = np.argmax(logits, axis=-1)
    acc = accuracy_score(labels, preds)
    prec, rec, f1, _ = precision_recall_fscore_support(labels, preds, average='binary', pos_label=1)
    # Per-class
    tn, fp, fn, tp = confusion_matrix(labels, preds, labels=[0, 1]).ravel()
    fpr = fp / (fp + tn) if (fp + tn) > 0 else 0
    fnr = fn / (fn + tp) if (fn + tp) > 0 else 0
    try:
        probs = torch.softmax(torch.tensor(logits, dtype=torch.float32), dim=-1)[:, 1].numpy()
        auc = roc_auc_score(labels, probs)
    except Exception:
        auc = 0.0
    return {
        'accuracy': acc, 'precision': prec, 'recall': rec, 'f1': f1,
        'fpr': fpr, 'fnr': fnr, 'tp': int(tp), 'fp': int(fp),
        'tn': int(tn), 'fn': int(fn), 'roc_auc': auc
    }

def main():
    print(f"=== Phase 2 Retrain — {timestamp} ===")

    # Load data
    train_texts, train_labels = load_csv(TRAIN_CSV)
    val_texts, val_labels = load_csv(VAL_CSV)
    print(f"Train: {len(train_texts)} (scam={sum(train_labels)}, legit={len(train_labels)-sum(train_labels)})")
    print(f"Val:   {len(val_texts)} (scam={sum(val_labels)}, legit={len(val_labels)-sum(val_labels)})")

    # Compute class weights for imbalance handling
    n_scam = sum(train_labels)
    n_legit = len(train_labels) - n_scam
    weight_legit = len(train_labels) / (2 * n_legit)
    weight_scam = len(train_labels) / (2 * n_scam)
    class_weights = torch.tensor([weight_legit, weight_scam], dtype=torch.float32)
    print(f"Class weights: legit={weight_legit:.3f}, scam={weight_scam:.3f}")

    # Tokenize
    tokenizer = DistilBertTokenizerFast.from_pretrained(MODEL_NAME)
    train_enc = tokenizer(train_texts, truncation=True, padding='max_length', max_length=MAX_LEN, return_tensors='pt')
    val_enc = tokenizer(val_texts, truncation=True, padding='max_length', max_length=MAX_LEN, return_tensors='pt')

    train_ds = ScamDataset(train_enc, train_labels)
    val_ds = ScamDataset(val_enc, val_labels)

    # Model
    model = DistilBertForSequenceClassification.from_pretrained(MODEL_NAME, num_labels=2)

    # Custom trainer with class weights
    class WeightedTrainer(Trainer):
        def compute_loss(self, model, inputs, return_outputs=False, **kwargs):
            labels = inputs.pop("labels")
            outputs = model(**inputs)
            logits = outputs.logits
            loss_fn = torch.nn.CrossEntropyLoss(weight=class_weights.to(logits.device))
            loss = loss_fn(logits, labels)
            return (loss, outputs) if return_outputs else loss

    os.makedirs(OUTPUT_DIR, exist_ok=True)

    training_args = TrainingArguments(
        output_dir=OUTPUT_DIR,
        num_train_epochs=EPOCHS,
        per_device_train_batch_size=BATCH_SIZE,
        per_device_eval_batch_size=BATCH_SIZE,
        learning_rate=LEARNING_RATE,
        weight_decay=WEIGHT_DECAY,
        warmup_steps=max(1, int(WARMUP_RATIO * EPOCHS * (len(train_texts) // BATCH_SIZE + 1))),
        eval_strategy="epoch",
        save_strategy="epoch",
        load_best_model_at_end=True,
        metric_for_best_model="f1",
        greater_is_better=True,
        logging_steps=10,
        seed=SEED,
        save_total_limit=3,
        report_to="none",
        fp16=torch.cuda.is_available(),
    )

    trainer = WeightedTrainer(
        model=model,
        args=training_args,
        train_dataset=train_ds,
        eval_dataset=val_ds,
        compute_metrics=compute_metrics,
        callbacks=[EarlyStoppingCallback(early_stopping_patience=3)],
    )

    print("\n--- Training ---")
    train_result = trainer.train()
    print(f"Training loss: {train_result.training_loss:.4f}")

    # Evaluate
    print("\n--- Validation Evaluation ---")
    eval_result = trainer.evaluate()
    for k, v in sorted(eval_result.items()):
        if isinstance(v, float):
            print(f"  {k}: {v:.4f}")
        else:
            print(f"  {k}: {v}")

    # Save PyTorch model
    best_dir = os.path.join(OUTPUT_DIR, "best_model")
    trainer.save_model(best_dir)
    tokenizer.save_pretrained(best_dir)

    # Export to TFLite via ONNX → TF → TFLite
    print("\n--- Exporting to TFLite ---")
    export_to_tflite(best_dir, TFLITE_OUT, MAX_LEN)

    # Save training report
    report = {
        "timestamp": timestamp,
        "train_csv": TRAIN_CSV,
        "val_csv": VAL_CSV,
        "train_samples": len(train_texts),
        "val_samples": len(val_texts),
        "model": MODEL_NAME,
        "max_len": MAX_LEN,
        "epochs_trained": train_result.global_step // (len(train_texts) // BATCH_SIZE + 1),
        "training_loss": float(train_result.training_loss),
        "eval_metrics": {k: float(v) if isinstance(v, (float, np.floating)) else v
                         for k, v in eval_result.items()},
        "class_weights": [float(weight_legit), float(weight_scam)],
        "tflite_output": TFLITE_OUT,
    }

    report_path = os.path.join(OUTPUT_DIR, f"train_report_{timestamp}.json")
    with open(report_path, 'w') as f:
        json.dump(report, f, indent=2)
    print(f"\nReport saved: {report_path}")

    # Compute TFLite hash
    if os.path.exists(TFLITE_OUT):
        with open(TFLITE_OUT, 'rb') as f:
            md5 = hashlib.md5(f.read()).hexdigest()
        print(f"TFLite model: {TFLITE_OUT} (MD5: {md5})")
        print(f"Size: {os.path.getsize(TFLITE_OUT) / (1024*1024):.1f} MB")

    return eval_result

def export_to_tflite(model_dir, tflite_path, max_len):
    """Export HuggingFace model to TFLite."""
    try:
        import tensorflow as tf
        from transformers import TFDistilBertForSequenceClassification

        # Load as TF model
        print("  Loading TF model from PyTorch weights...")
        tf_model = TFDistilBertForSequenceClassification.from_pretrained(model_dir, from_pt=True)

        # Create concrete function
        @tf.function(input_signature=[
            tf.TensorSpec(shape=[1, max_len], dtype=tf.int32, name='input_ids'),
            tf.TensorSpec(shape=[1, max_len], dtype=tf.int32, name='attention_mask'),
        ])
        def serving_fn(input_ids, attention_mask):
            outputs = tf_model(input_ids=input_ids, attention_mask=attention_mask)
            return outputs.logits

        # Convert to TFLite
        print("  Converting to TFLite...")
        converter = tf.lite.TFLiteConverter.from_concrete_functions(
            [serving_fn.get_concrete_function()]
        )
        converter.target_spec.supported_ops = [
            tf.lite.OpsSet.TFLITE_BUILTINS,
            tf.lite.OpsSet.SELECT_TF_OPS,
        ]
        converter._experimental_lower_tensor_list_ops = False

        tflite_model = converter.convert()

        os.makedirs(os.path.dirname(tflite_path), exist_ok=True)
        with open(tflite_path, 'wb') as f:
            f.write(tflite_model)
        print(f"  TFLite model saved: {tflite_path}")

    except Exception as e:
        print(f"  TFLite export failed: {e}")
        print("  Saving PyTorch model only. Manual export needed.")
        raise

if __name__ == "__main__":
    result = main()
    # Gate check
    acc = result.get('eval_accuracy', 0)
    fpr = result.get('eval_fpr', 1)
    fnr = result.get('eval_fnr', 1)
    f1 = result.get('eval_f1', 0)

    print(f"\n=== PHASE 2 GATE CHECK ===")
    print(f"  Accuracy: {acc:.4f} (need ≥0.80)")
    print(f"  FPR:      {fpr:.4f} (need ≤0.20)")
    print(f"  FNR:      {fnr:.4f} (need ≤0.10)")
    print(f"  F1:       {f1:.4f} (need ≥0.80)")

    passed = acc >= 0.80 and fpr <= 0.20 and fnr <= 0.10 and f1 >= 0.80
    print(f"  GATE: {'PASSED ✅' if passed else 'FAILED ❌'}")
    if not passed:
        print("  Model does NOT meet release gates. Further tuning needed.")
    sys.exit(0 if passed else 1)
