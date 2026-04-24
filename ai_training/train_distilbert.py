"""
train_distilbert.py
───────────────────
STEP 3: Fine-tune distilbert-base-multilingual-cased for Indian scam detection.

WHY MULTILINGUAL: Indian scams use Hinglish, Hindi, Tamil, Kannada.
The English-only model misses these entirely.

Run:
  python ai_training/train_distilbert.py

Reads:  data/train.csv  data/val.csv  data/test.csv
Saves:  ai_training/checkpoints/distilbert_best/
Export: handled by export_all.py (ONNX → TFLite INT8)
"""

import os
import csv
import json
import time
import numpy as np

# ─── Early dependency check ───────────────────────────────────────────────────
try:
    import torch
    from torch.utils.data import Dataset, DataLoader
    from transformers import (
        AutoTokenizer, AutoModelForSequenceClassification,
        get_linear_schedule_with_warmup
    )
    from sklearn.metrics import f1_score, precision_score, recall_score, confusion_matrix
except ImportError as e:
    print(f"❌ Missing dependency: {e}")
    print("   Run: pip install torch transformers scikit-learn")
    raise SystemExit(1)

# ─── Config ───────────────────────────────────────────────────────────────────

MODEL_NAME   = "distilbert-base-multilingual-cased"
MAX_LENGTH   = 128
BATCH_SIZE   = 16  # increase to 32 if GPU available
LR           = 2e-5
EPOCHS       = 6
PATIENCE     = 2   # early stopping patience on val_f1
LABEL_SMOOTH = 0.1
SAVE_DIR     = "ai_training/checkpoints/distilbert_best"

os.makedirs(SAVE_DIR, exist_ok=True)
os.makedirs("data", exist_ok=True)

DEVICE = torch.device("cuda" if torch.cuda.is_available() else "cpu")
print(f"🖥  Device: {DEVICE}")
if DEVICE.type == "cuda":
    print(f"   GPU: {torch.cuda.get_device_name(0)}")
    BATCH_SIZE = 32  # bigger batch on GPU

# ─── Data loading ─────────────────────────────────────────────────────────────

def load_split(path):
    texts, labels = [], []
    with open(path, encoding="utf-8") as f:
        reader = csv.DictReader(f)
        for row in reader:
            texts.append(row["text"])
            labels.append(int(row["label"]))
    return texts, labels


print("\n📂 Loading data...")
try:
    train_texts, train_labels = load_split("data/train.csv")
    val_texts,   val_labels   = load_split("data/val.csv")
    test_texts,  test_labels  = load_split("data/test.csv")
except FileNotFoundError:
    print("❌ data/train.csv not found. Run prepare_dataset.py first.")
    raise SystemExit(1)

print(f"  Train: {len(train_texts)}  Val: {len(val_texts)}  Test: {len(test_texts)}")

# Compute class weights to handle imbalance
from collections import Counter
counts = Counter(train_labels)
total  = len(train_labels)
pos_w  = total / (2.0 * counts[1]) if counts[1] > 0 else 1.0
neg_w  = total / (2.0 * counts[0]) if counts[0] > 0 else 1.0
class_weights = torch.tensor([neg_w, pos_w], dtype=torch.float).to(DEVICE)
print(f"  Class weights: ham={neg_w:.2f}  scam={pos_w:.2f}")

# ─── Dataset class ────────────────────────────────────────────────────────────

class ScamDataset(Dataset):
    def __init__(self, texts, labels, tokenizer):
        self.encodings = tokenizer(
            texts, truncation=True, padding="max_length",
            max_length=MAX_LENGTH, return_tensors="pt"
        )
        self.labels = torch.tensor(labels, dtype=torch.long)

    def __len__(self):
        return len(self.labels)

    def __getitem__(self, idx):
        return {
            "input_ids":      self.encodings["input_ids"][idx],
            "attention_mask": self.encodings["attention_mask"][idx],
            "labels":         self.labels[idx]
        }

# ─── Load tokenizer & model ───────────────────────────────────────────────────

print(f"\n📥 Loading {MODEL_NAME}...")
tokenizer = AutoTokenizer.from_pretrained(MODEL_NAME)
model     = AutoModelForSequenceClassification.from_pretrained(MODEL_NAME, num_labels=2)
model.to(DEVICE)

train_ds = ScamDataset(train_texts, train_labels, tokenizer)
val_ds   = ScamDataset(val_texts,   val_labels,   tokenizer)
test_ds  = ScamDataset(test_texts,  test_labels,  tokenizer)

train_loader = DataLoader(train_ds, batch_size=BATCH_SIZE, shuffle=True,  num_workers=0)
val_loader   = DataLoader(val_ds,   batch_size=BATCH_SIZE, shuffle=False, num_workers=0)
test_loader  = DataLoader(test_ds,  batch_size=BATCH_SIZE, shuffle=False, num_workers=0)

# ─── Optimizer & scheduler ────────────────────────────────────────────────────

optimizer = torch.optim.AdamW(model.parameters(), lr=LR, weight_decay=0.01)
total_steps   = len(train_loader) * EPOCHS
warmup_steps  = int(0.10 * total_steps)
scheduler     = get_linear_schedule_with_warmup(optimizer, warmup_steps, total_steps)

# Label smoothing loss
import torch.nn as nn

class LabelSmoothingCrossEntropy(nn.Module):
    def __init__(self, smoothing=0.1, weight=None):
        super().__init__()
        self.smoothing = smoothing
        self.weight    = weight

    def forward(self, logits, targets):
        n_classes = logits.size(-1)
        log_probs = nn.functional.log_softmax(logits, dim=-1)
        with torch.no_grad():
            smooth_targets = torch.full_like(log_probs, self.smoothing / (n_classes - 1))
            smooth_targets.scatter_(1, targets.unsqueeze(1), 1.0 - self.smoothing)
        loss = (-smooth_targets * log_probs).sum(dim=-1)
        if self.weight is not None:
            w = self.weight[targets]
            loss = loss * w
        return loss.mean()

loss_fn = LabelSmoothingCrossEntropy(smoothing=LABEL_SMOOTH, weight=class_weights)

# ─── Evaluation helper ────────────────────────────────────────────────────────

def evaluate(loader):
    model.eval()
    all_preds, all_labels = [], []
    total_loss = 0.0
    with torch.no_grad():
        for batch in loader:
            ids  = batch["input_ids"].to(DEVICE)
            mask = batch["attention_mask"].to(DEVICE)
            lbls = batch["labels"].to(DEVICE)
            out  = model(input_ids=ids, attention_mask=mask)
            loss = loss_fn(out.logits, lbls)
            total_loss += loss.item()
            preds = out.logits.argmax(dim=-1).cpu().numpy()
            all_preds.extend(preds)
            all_labels.extend(lbls.cpu().numpy())
    f1  = f1_score(all_labels, all_preds, pos_label=1, zero_division=0)
    pre = precision_score(all_labels, all_preds, pos_label=1, zero_division=0)
    rec = recall_score(all_labels, all_preds, pos_label=1, zero_division=0)
    avg_loss = total_loss / len(loader)
    return avg_loss, f1, pre, rec, all_preds, all_labels

# ─── Training loop ────────────────────────────────────────────────────────────

print(f"\n🚀 Training for up to {EPOCHS} epochs (early stopping patience={PATIENCE})")
print(f"   Batch size: {BATCH_SIZE}  LR: {LR}  Label smoothing: {LABEL_SMOOTH}")
print(f"   Warmup steps: {warmup_steps} / {total_steps} total")
print()

best_val_f1  = 0.0
patience_ctr = 0
history      = []

for epoch in range(1, EPOCHS + 1):
    model.train()
    epoch_loss = 0.0
    t0 = time.time()

    for step, batch in enumerate(train_loader):
        ids  = batch["input_ids"].to(DEVICE)
        mask = batch["attention_mask"].to(DEVICE)
        lbls = batch["labels"].to(DEVICE)

        optimizer.zero_grad()
        out  = model(input_ids=ids, attention_mask=mask)
        loss = loss_fn(out.logits, lbls)
        loss.backward()
        nn.utils.clip_grad_norm_(model.parameters(), 1.0)
        optimizer.step()
        scheduler.step()
        epoch_loss += loss.item()

        if (step + 1) % 50 == 0:
            print(f"  Epoch {epoch} step {step+1}/{len(train_loader)} "
                  f"loss={epoch_loss/(step+1):.4f}", end="\r")

    train_loss = epoch_loss / len(train_loader)
    val_loss, val_f1, val_pre, val_rec, _, _ = evaluate(val_loader)
    elapsed = time.time() - t0

    print(f"Epoch {epoch}/{EPOCHS}: "
          f"train_loss={train_loss:.4f}  val_loss={val_loss:.4f}  "
          f"val_f1={val_f1:.4f}  val_pre={val_pre:.4f}  val_rec={val_rec:.4f}  "
          f"({elapsed:.0f}s)")

    history.append({"epoch": epoch, "train_loss": train_loss, "val_loss": val_loss,
                    "val_f1": val_f1, "val_pre": val_pre, "val_rec": val_rec})

    if val_f1 > best_val_f1:
        best_val_f1 = val_f1
        patience_ctr = 0
        model.save_pretrained(SAVE_DIR)
        tokenizer.save_pretrained(SAVE_DIR)
        print(f"  ✅ Saved best checkpoint (val_f1={val_f1:.4f})")
    else:
        patience_ctr += 1
        print(f"  ⚠ No improvement ({patience_ctr}/{PATIENCE})")
        if patience_ctr >= PATIENCE:
            print(f"  Early stopping at epoch {epoch}")
            break

# ─── Final evaluation on TEST set ────────────────────────────────────────────

print("\n📊 Loading best checkpoint for final test evaluation...")
model = AutoModelForSequenceClassification.from_pretrained(SAVE_DIR)
model.to(DEVICE)

test_loss, test_f1, test_pre, test_rec, test_preds, test_true = evaluate(test_loader)

cm = confusion_matrix(test_true, test_preds)
print(f"\n{'='*52}")
print(f" TEST SET RESULTS (never seen during training)")
print(f"{'='*52}")
print(f"  F1:        {test_f1:.4f}  (target > 0.88)")
print(f"  Precision: {test_pre:.4f}  (target > 0.85)")
print(f"  Recall:    {test_rec:.4f}")
print(f"  Confusion Matrix:")
print(f"    TN={cm[0][0]}  FP={cm[0][1]}")
print(f"    FN={cm[1][0]}  TP={cm[1][1]}")
print(f"{'='*52}")

if test_f1 < 0.84:
    print("\n⚠ F1 below 0.84. Try these fixes:")
    print("  Fix 1: learning_rate = 3e-5  (change LR above and re-run)")
    print("  Fix 2: Add augmentation (random word deletion 10% of tokens)")
    print("  Fix 3: Verify indian_synthetic.csv was included in train.csv")
    print("  Fix 4: Check class distribution — if >5:1, increase SMOTE threshold")
else:
    print("✅ F1 target met!")

# Save training results
results = {
    "model": MODEL_NAME, "best_val_f1": best_val_f1,
    "test_f1": test_f1, "test_precision": test_pre, "test_recall": test_rec,
    "history": history
}
with open("ai_training/checkpoints/distilbert_results.json", "w") as f:
    json.dump(results, f, indent=2)

# Also save distilbert_config.json (read by export_all.py)
config = {
    "model": MODEL_NAME, "max_length": MAX_LENGTH,
    "test_f1": test_f1, "test_precision": test_pre, "test_recall": test_rec
}
with open("ai_training/checkpoints/distilbert_config.json", "w") as f:
    json.dump(config, f, indent=2)

print(f"\n✅ STEP 3 COMPLETE — Best model saved to: {SAVE_DIR}")
print(f"   Next: python ai_training/train_cnn.py")
