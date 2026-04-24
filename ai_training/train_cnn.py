"""
train_cnn.py
────────────
STEP 4: Train TextCNN fast classifier (secondary ensemble model).

WHY CNN: Catches local n-gram patterns that transformers sometimes miss.
Handles: "OTP share karo", "aaj hi claim karo"

Architecture:
  Embedding(30522, 128) → Conv1D[2,3,4,5] (128 filters each)
  → GlobalMaxPool → Concat(512) → Dense(256) → Dropout(0.3) → Sigmoid

Uses SAME vocabulary as DistilBERT (vocab.txt from distilbert checkpoint).
Target: test_f1 > 0.83, inference < 30ms

Run:
  python ai_training/train_cnn.py

Reads:  data/train.csv  data/val.csv  data/test.csv
        ai_training/checkpoints/distilbert_best/vocab.txt
Saves:  ai_training/checkpoints/cnn_best.pt
"""

import os
import csv
import json
import time
import numpy as np

try:
    import torch
    import torch.nn as nn
    from torch.utils.data import Dataset, DataLoader
    from sklearn.metrics import f1_score, precision_score, recall_score
except ImportError as e:
    print(f"❌ Missing dependency: {e}")
    print("   Run: pip install torch scikit-learn")
    raise SystemExit(1)

# ─── Config ───────────────────────────────────────────────────────────────────

VOCAB_SIZE    = 30522
EMBED_DIM     = 128
MAX_LENGTH    = 100
FILTER_SIZES  = [2, 3, 4, 5]
NUM_FILTERS   = 128
DROPOUT       = 0.3
BATCH_SIZE    = 64
LR            = 1e-3
EPOCHS        = 20
PATIENCE      = 3
SAVE_PATH     = "ai_training/checkpoints/cnn_best.pt"
VOCAB_PATH    = "ai_training/checkpoints/distilbert_best/vocab.txt"

os.makedirs("ai_training/checkpoints", exist_ok=True)
DEVICE = torch.device("cuda" if torch.cuda.is_available() else "cpu")
print(f"🖥  Device: {DEVICE}")

# ─── Vocabulary (shared with DistilBERT) ─────────────────────────────────────

def load_vocab(path):
    """Load DistilBERT's WordPiece vocabulary → token:id dict."""
    vocab = {}
    if os.path.exists(path):
        with open(path, encoding="utf-8") as f:
            for idx, line in enumerate(f):
                token = line.strip()
                if token:
                    vocab[token] = idx
        print(f"  ✅ Loaded vocab: {len(vocab)} tokens from {path}")
    else:
        print(f"  ⚠ vocab.txt not found at {path}.")
        print("    Run train_distilbert.py first, OR download:")
        print("    from transformers import AutoTokenizer")
        print("    AutoTokenizer.from_pretrained('distilbert-base-multilingual-cased')")
        print("    .save_pretrained('ai_training/checkpoints/distilbert_best/')")
        print("  Using character-level fallback vocabulary.")
    return vocab


def tokenize_simple(text, vocab, max_len):
    """Simple whitespace tokenizer using DistilBERT vocab. Pads/truncates to max_len."""
    tokens = text.lower().split()[:max_len]
    ids = [vocab.get(t, vocab.get("[UNK]", 1)) for t in tokens]
    # Pad
    ids += [0] * (max_len - len(ids))
    return ids[:max_len]


vocab = load_vocab(VOCAB_PATH)

# If vocab unavailable, try to download
if not vocab:
    try:
        from transformers import AutoTokenizer
        print("  Attempting to download tokenizer...")
        tok = AutoTokenizer.from_pretrained("distilbert-base-multilingual-cased")
        os.makedirs("ai_training/checkpoints/distilbert_best", exist_ok=True)
        tok.save_pretrained("ai_training/checkpoints/distilbert_best/")
        vocab = load_vocab(VOCAB_PATH)
    except Exception as e:
        print(f"  ⚠ Could not download tokenizer: {e}")
        # Use character-level fallback
        vocab = {chr(i): i for i in range(128)}
        vocab["[UNK]"] = 128

# ─── Data loading ─────────────────────────────────────────────────────────────

def load_split(path):
    texts, labels = [], []
    with open(path, encoding="utf-8") as f:
        for row in csv.DictReader(f):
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

# ─── Dataset ──────────────────────────────────────────────────────────────────

class CNNDataset(Dataset):
    def __init__(self, texts, labels):
        self.ids    = [tokenize_simple(t, vocab, MAX_LENGTH) for t in texts]
        self.labels = labels

    def __len__(self):
        return len(self.labels)

    def __getitem__(self, idx):
        return (
            torch.tensor(self.ids[idx], dtype=torch.long),
            torch.tensor(self.labels[idx], dtype=torch.float)
        )


train_ds = CNNDataset(train_texts, train_labels)
val_ds   = CNNDataset(val_texts,   val_labels)
test_ds  = CNNDataset(test_texts,  test_labels)

train_loader = DataLoader(train_ds, batch_size=BATCH_SIZE, shuffle=True,  num_workers=0)
val_loader   = DataLoader(val_ds,   batch_size=BATCH_SIZE, shuffle=False, num_workers=0)
test_loader  = DataLoader(test_ds,  batch_size=BATCH_SIZE, shuffle=False, num_workers=0)

# ─── TextCNN Model ────────────────────────────────────────────────────────────

class TextCNN(nn.Module):
    """
    TextCNN with [2,3,4,5]-gram convolutions.
    Same architecture used in the Android TFLite export.
    """
    def __init__(self, vocab_size, embed_dim, filter_sizes, num_filters, dropout):
        super().__init__()
        self.embedding = nn.Embedding(vocab_size, embed_dim, padding_idx=0)
        self.convs = nn.ModuleList([
            nn.Conv1d(embed_dim, num_filters, kernel_size=fs)
            for fs in filter_sizes
        ])
        self.dropout = nn.Dropout(dropout)
        self.fc1 = nn.Linear(num_filters * len(filter_sizes), 256)
        self.fc2 = nn.Linear(256, 1)
        self.relu = nn.ReLU()

    def forward(self, x):
        # x: (batch, seq_len)
        emb = self.embedding(x)          # (batch, seq_len, embed_dim)
        emb = emb.permute(0, 2, 1)       # (batch, embed_dim, seq_len) for Conv1d
        pooled = []
        for conv in self.convs:
            c = self.relu(conv(emb))      # (batch, num_filters, seq_len - k + 1)
            p = c.max(dim=2).values       # (batch, num_filters) — global max pool
            pooled.append(p)
        x = torch.cat(pooled, dim=1)     # (batch, num_filters * 4)
        x = self.dropout(x)
        x = self.relu(self.fc1(x))
        x = self.dropout(x)
        x = torch.sigmoid(self.fc2(x)).squeeze(1)
        return x


model = TextCNN(VOCAB_SIZE, EMBED_DIM, FILTER_SIZES, NUM_FILTERS, DROPOUT).to(DEVICE)
param_count = sum(p.numel() for p in model.parameters())
print(f"\n🏗  TextCNN parameters: {param_count:,}")

# ─── Training setup ───────────────────────────────────────────────────────────

from collections import Counter
counts = Counter(train_labels)
pos_weight = torch.tensor([counts[0] / max(counts[1], 1)], dtype=torch.float).to(DEVICE)
loss_fn   = nn.BCEWithLogitsLoss(pos_weight=pos_weight)
optimizer = torch.optim.Adam(model.parameters(), lr=LR)

# ─── Evaluation ───────────────────────────────────────────────────────────────

def evaluate(loader):
    model.eval()
    all_preds, all_labels = [], []
    total_loss = 0.0
    with torch.no_grad():
        for ids, lbls in loader:
            ids  = ids.to(DEVICE)
            lbls = lbls.to(DEVICE)
            probs = model(ids)
            loss  = nn.functional.binary_cross_entropy(probs, lbls)
            total_loss += loss.item()
            preds = (probs >= 0.5).long().cpu().numpy()
            all_preds.extend(preds)
            all_labels.extend(lbls.long().cpu().numpy())
    f1  = f1_score(all_labels, all_preds, pos_label=1, zero_division=0)
    pre = precision_score(all_labels, all_preds, pos_label=1, zero_division=0)
    rec = recall_score(all_labels, all_preds, pos_label=1, zero_division=0)
    return total_loss / len(loader), f1, pre, rec

# ─── Training loop ────────────────────────────────────────────────────────────

print(f"\n🚀 Training TextCNN for up to {EPOCHS} epochs (patience={PATIENCE})")
best_val_f1  = 0.0
patience_ctr = 0

for epoch in range(1, EPOCHS + 1):
    model.train()
    epoch_loss = 0.0
    t0 = time.time()
    for ids, lbls in train_loader:
        ids  = ids.to(DEVICE)
        lbls = lbls.to(DEVICE)
        optimizer.zero_grad()
        probs = model(ids)
        loss  = loss_fn(probs, lbls)
        loss.backward()
        optimizer.step()
        epoch_loss += loss.item()

    train_loss = epoch_loss / len(train_loader)
    val_loss, val_f1, val_pre, val_rec = evaluate(val_loader)
    elapsed = time.time() - t0
    print(f"Epoch {epoch:2d}/{EPOCHS}: "
          f"train_loss={train_loss:.4f}  val_loss={val_loss:.4f}  "
          f"val_f1={val_f1:.4f}  val_pre={val_pre:.4f}  val_rec={val_rec:.4f}  "
          f"({elapsed:.1f}s)")

    if val_f1 > best_val_f1:
        best_val_f1 = val_f1
        patience_ctr = 0
        torch.save(model.state_dict(), SAVE_PATH)
        print(f"  ✅ Saved best CNN checkpoint (val_f1={val_f1:.4f})")
    else:
        patience_ctr += 1
        if patience_ctr >= PATIENCE:
            print(f"  Early stopping at epoch {epoch}")
            break

# ─── Final test evaluation ────────────────────────────────────────────────────

print("\n📊 Loading best checkpoint for final test evaluation...")
model.load_state_dict(torch.load(SAVE_PATH, map_location=DEVICE))

_, test_f1, test_pre, test_rec = evaluate(test_loader)
print(f"\n{'='*52}")
print(f" CNN TEST RESULTS")
print(f"{'='*52}")
print(f"  F1:        {test_f1:.4f}  (target > 0.83)")
print(f"  Precision: {test_pre:.4f}")
print(f"  Recall:    {test_rec:.4f}")
print(f"{'='*52}")

# ─── Export to TFLite Float16 ─────────────────────────────────────────────────

print("\n📦 Exporting CNN to TFLite Float16...")
try:
    import tensorflow as tf

    # Export via ONNX → TFLite
    dummy_input = torch.zeros(1, MAX_LENGTH, dtype=torch.long)
    model.eval()

    # First export to ONNX
    onnx_path = "ai_training/checkpoints/cnn_model.onnx"
    torch.onnx.export(
        model, dummy_input, onnx_path,
        input_names=["input_ids"], output_names=["output"],
        dynamic_axes={"input_ids": {0: "batch_size"}},
        opset_version=11
    )
    print(f"  ✅ ONNX exported: {onnx_path}")
    print("  Next step: convert ONNX → TFLite Float16 using export_all.py")
except Exception as e:
    print(f"  ⚠ TFLite export skipped (will be done in export_all.py): {e}")

# Save model config for export_all.py
config = {
    "vocab_size": VOCAB_SIZE, "embed_dim": EMBED_DIM,
    "filter_sizes": FILTER_SIZES, "num_filters": NUM_FILTERS,
    "dropout": DROPOUT, "max_length": MAX_LENGTH,
    "test_f1": test_f1, "test_precision": test_pre, "test_recall": test_rec
}
with open("ai_training/checkpoints/cnn_config.json", "w") as f:
    json.dump(config, f, indent=2)

# Measure inference time
model.eval()
with torch.no_grad():
    sample = torch.zeros(1, MAX_LENGTH, dtype=torch.long).to(DEVICE)
    # Warmup
    for _ in range(10):
        model(sample)
    # Measure
    times = []
    for _ in range(100):
        t = time.perf_counter()
        model(sample)
        times.append((time.perf_counter() - t) * 1000)
    avg_ms = np.mean(times)
    print(f"  Inference time (CPU, single sample): {avg_ms:.1f}ms  (target < 30ms)")

print(f"\n✅ STEP 4 COMPLETE — CNN model saved to: {SAVE_PATH}")
print(f"   Next: python ai_training/train_url_classifier.py")
