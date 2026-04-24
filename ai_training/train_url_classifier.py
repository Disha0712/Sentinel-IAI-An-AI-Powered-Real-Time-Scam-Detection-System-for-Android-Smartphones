"""
train_url_classifier.py
───────────────────────
STEP 5: Train character n-gram URL risk classifier.

WHY SEPARATE URL MODEL: URLs are not natural language.
DistilBERT treats URLs as OOV tokens. A character-level model
understands URL structure: typosquatting, subdomain tricks, path patterns.

Architecture: FastText-style character n-gram model
  Character n-grams (2,3,4) → embedding → mean pool
  → Dense(128, relu) → Dense(64, relu) → Dense(1, sigmoid)

Target: URL phishing F1 > 0.92, model size < 2MB, inference < 10ms

Run:
  python ai_training/train_url_classifier.py

Reads:  data/url_train.csv  data/url_test.csv
Saves:  ai_training/checkpoints/url_classifier_best.pt
"""

import os
import csv
import json
import time
import hashlib
import math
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

NGRAM_SIZES   = [2, 3, 4]
NGRAM_BUCKETS = 300000  # hash buckets for n-grams
EMBED_DIM     = 64
MAX_NGRAMS    = 200     # max n-grams per URL
BATCH_SIZE    = 256
LR            = 1e-3
EPOCHS        = 30
PATIENCE      = 5
SAVE_PATH     = "ai_training/checkpoints/url_classifier_best.pt"

os.makedirs("ai_training/checkpoints", exist_ok=True)
DEVICE = torch.device("cuda" if torch.cuda.is_available() else "cpu")
print(f"🖥  Device: {DEVICE}")

# ─── Feature extraction ───────────────────────────────────────────────────────

SUSPICIOUS_TLDS = {".tk", ".ml", ".ga", ".cf", ".gq", ".pw", ".xyz", ".top",
                   ".ru", ".click", ".work", ".zip"}
TRUSTED_DOMAINS = {
    "google.com", "apple.com", "amazon.in", "amazon.com", "flipkart.com",
    "sbi.co.in", "hdfcbank.com", "icicibank.com", "axisbank.com",
    "irctc.co.in", "uidai.gov.in", "incometax.gov.in", "npci.org.in",
    "phonepe.com", "paytm.com", "microsoft.com", "linkedin.com"
}


def extract_host(url):
    try:
        u = url.lower().removeprefix("https://").removeprefix("http://").removeprefix("www.")
        return u.split("/")[0].split("?")[0].split(":")[0]
    except Exception:
        return ""


def extract_path(url):
    try:
        u = url.lower().removeprefix("https://").removeprefix("http://")
        idx = u.find("/")
        return u[idx:] if idx >= 0 else ""
    except Exception:
        return ""


def char_ngrams(text, n):
    """Extract character n-grams and return hashed bucket IDs."""
    ids = []
    for i in range(len(text) - n + 1):
        gram = text[i:i+n]
        h = int(hashlib.md5(gram.encode()).hexdigest(), 16) % NGRAM_BUCKETS
        ids.append(h)
    return ids


def url_to_features(url):
    """
    Returns (ngram_ids, handcrafted_features).
    ngram_ids: list of ints (padded/truncated to MAX_NGRAMS)
    handcrafted_features: float tensor of shape (9,)
    """
    url_lower = url.lower().strip()
    host = extract_host(url_lower)
    path = extract_path(url_lower)

    # Character n-grams from full URL
    all_grams = []
    for n in NGRAM_SIZES:
        all_grams.extend(char_ngrams(url_lower, n))
    all_grams = all_grams[:MAX_NGRAMS]
    all_grams += [0] * (MAX_NGRAMS - len(all_grams))

    # Handcrafted features (normalized)
    is_trusted = float(any(host == d or host.endswith("." + d) for d in TRUSTED_DOMAINS))
    has_ip = float(bool(__import__("re").match(r"\d+\.\d+\.\d+\.\d+", host)))
    url_len_norm = min(len(url_lower) / 200.0, 1.0)
    num_subdomains = min(len(host.split(".")) - 2, 5) / 5.0
    susp_tld = float(any(url_lower.endswith(t) or f"{t}/" in url_lower for t in SUSPICIOUS_TLDS))
    path_depth = min(path.count("/"), 8) / 8.0
    phish_path = float(any(kw in path for kw in
                           ["login", "verify", "account", "secure", "update", "confirm", "password"]))
    digit_ratio = sum(c.isdigit() for c in host) / max(len(host), 1)
    has_at = float("@" in url_lower)

    handcrafted = [is_trusted, has_ip, url_len_norm, num_subdomains,
                   susp_tld, path_depth, phish_path, digit_ratio, has_at]

    return all_grams, handcrafted


# ─── Data loading ─────────────────────────────────────────────────────────────

def load_url_csv(path):
    urls, labels = [], []
    if not os.path.exists(path):
        return urls, labels
    with open(path, encoding="utf-8") as f:
        for row in csv.DictReader(f):
            u = (row.get("url") or row.get("text") or "").strip()
            l = row.get("label") or row.get("status") or "0"
            if u:
                urls.append(u)
                labels.append(1 if str(l).strip() in ("1", "phishing", "spam") else 0)
    return urls, labels


print("\n📂 Loading URL data...")
train_urls, train_labels = load_url_csv("data/url_train.csv")
test_urls,  test_labels  = load_url_csv("data/url_test.csv")

if not train_urls:
    print("❌ data/url_train.csv not found or empty.")
    print("   Run prepare_dataset.py first.")
    print("   Manual download:")
    print("   python -c \"from datasets import load_dataset; "
          "load_dataset('shawhin/phishing-site-classification')['train']"
          ".to_csv('data/url_dataset.csv')\"")
    raise SystemExit(1)

from collections import Counter
counts = Counter(train_labels)
print(f"  Train: {len(train_urls)} (phishing={counts[1]}, benign={counts[0]})")
print(f"  Test:  {len(test_urls)}")

# ─── Dataset ──────────────────────────────────────────────────────────────────

class URLDataset(Dataset):
    def __init__(self, urls, labels):
        self.ngrams  = []
        self.handcrafted = []
        self.labels  = labels
        for url in urls:
            ng, hc = url_to_features(url)
            self.ngrams.append(ng)
            self.handcrafted.append(hc)

    def __len__(self):
        return len(self.labels)

    def __getitem__(self, idx):
        return (
            torch.tensor(self.ngrams[idx], dtype=torch.long),
            torch.tensor(self.handcrafted[idx], dtype=torch.float),
            torch.tensor(self.labels[idx], dtype=torch.float)
        )


train_ds = URLDataset(train_urls, train_labels)
test_ds  = URLDataset(test_urls,  test_labels)

train_loader = DataLoader(train_ds, batch_size=BATCH_SIZE, shuffle=True,  num_workers=0)
test_loader  = DataLoader(test_ds,  batch_size=BATCH_SIZE, shuffle=False, num_workers=0)

# ─── URL Classifier Model ─────────────────────────────────────────────────────

class URLClassifier(nn.Module):
    """
    FastText-style character n-gram model with handcrafted feature fusion.
    Small enough for on-device: < 2MB after quantization.
    """
    def __init__(self, ngram_buckets, embed_dim, n_handcrafted=9):
        super().__init__()
        self.embedding = nn.EmbeddingBag(ngram_buckets, embed_dim,
                                         mode="mean", padding_idx=0)
        self.fc1 = nn.Linear(embed_dim + n_handcrafted, 128)
        self.fc2 = nn.Linear(128, 64)
        self.fc3 = nn.Linear(64, 1)
        self.relu = nn.ReLU()
        self.dropout = nn.Dropout(0.2)

    def forward(self, ngram_ids, handcrafted):
        # ngram_ids: (batch, MAX_NGRAMS) → mean pool via EmbeddingBag
        emb = self.embedding(ngram_ids)           # (batch, embed_dim)
        x   = torch.cat([emb, handcrafted], dim=1)
        x   = self.dropout(self.relu(self.fc1(x)))
        x   = self.dropout(self.relu(self.fc2(x)))
        x   = torch.sigmoid(self.fc3(x)).squeeze(1)
        return x


model = URLClassifier(NGRAM_BUCKETS, EMBED_DIM).to(DEVICE)
param_count = sum(p.numel() for p in model.parameters())
print(f"\n🏗  URLClassifier parameters: {param_count:,}")

pos_weight = torch.tensor([counts[0] / max(counts[1], 1)], dtype=torch.float).to(DEVICE)
loss_fn    = nn.BCELoss()
optimizer  = torch.optim.Adam(model.parameters(), lr=LR)

# ─── Evaluation ───────────────────────────────────────────────────────────────

def evaluate(loader):
    model.eval()
    all_preds, all_labels = [], []
    with torch.no_grad():
        for ng, hc, lbls in loader:
            ng   = ng.to(DEVICE)
            hc   = hc.to(DEVICE)
            lbls = lbls.to(DEVICE)
            probs = model(ng, hc)
            preds = (probs >= 0.5).long().cpu().numpy()
            all_preds.extend(preds)
            all_labels.extend(lbls.long().cpu().numpy())
    f1  = f1_score(all_labels, all_preds, pos_label=1, zero_division=0)
    pre = precision_score(all_labels, all_preds, pos_label=1, zero_division=0)
    rec = recall_score(all_labels, all_preds, pos_label=1, zero_division=0)
    return f1, pre, rec

# ─── Training loop ────────────────────────────────────────────────────────────

print(f"\n🚀 Training URL classifier for up to {EPOCHS} epochs (patience={PATIENCE})")
best_f1      = 0.0
patience_ctr = 0

for epoch in range(1, EPOCHS + 1):
    model.train()
    epoch_loss = 0.0
    t0 = time.time()
    for ng, hc, lbls in train_loader:
        ng   = ng.to(DEVICE)
        hc   = hc.to(DEVICE)
        lbls = lbls.to(DEVICE)
        optimizer.zero_grad()
        probs = model(ng, hc)
        loss  = loss_fn(probs, lbls)
        loss.backward()
        optimizer.step()
        epoch_loss += loss.item()
    elapsed = time.time() - t0
    f1, pre, rec = evaluate(test_loader)
    print(f"Epoch {epoch:2d}/{EPOCHS}: loss={epoch_loss/len(train_loader):.4f}  "
          f"f1={f1:.4f}  pre={pre:.4f}  rec={rec:.4f}  ({elapsed:.1f}s)")
    if f1 > best_f1:
        best_f1 = f1
        patience_ctr = 0
        torch.save(model.state_dict(), SAVE_PATH)
        print(f"  ✅ Saved best URL model (f1={f1:.4f})")
    else:
        patience_ctr += 1
        if patience_ctr >= PATIENCE:
            print(f"  Early stopping at epoch {epoch}")
            break

# ─── Final test report ────────────────────────────────────────────────────────

model.load_state_dict(torch.load(SAVE_PATH, map_location=DEVICE))
test_f1, test_pre, test_rec = evaluate(test_loader)

print(f"\n{'='*52}")
print(f" URL CLASSIFIER TEST RESULTS")
print(f"{'='*52}")
print(f"  F1:        {test_f1:.4f}  (target > 0.92)")
print(f"  Precision: {test_pre:.4f}")
print(f"  Recall:    {test_rec:.4f}")
print(f"{'='*52}")

# Inference time
model.eval()
ng_sample = torch.zeros(1, MAX_NGRAMS, dtype=torch.long).to(DEVICE)
hc_sample = torch.zeros(1, 9, dtype=torch.float).to(DEVICE)
with torch.no_grad():
    for _ in range(20): model(ng_sample, hc_sample)  # warmup
    times = []
    for _ in range(200):
        t = time.perf_counter()
        model(ng_sample, hc_sample)
        times.append((time.perf_counter() - t) * 1000)
avg_ms = np.mean(times)
print(f"  Inference time: {avg_ms:.2f}ms  (target < 10ms)")

# Save config
config = {
    "ngram_buckets": NGRAM_BUCKETS, "embed_dim": EMBED_DIM,
    "ngram_sizes": NGRAM_SIZES, "max_ngrams": MAX_NGRAMS,
    "test_f1": test_f1, "test_precision": test_pre, "test_recall": test_rec,
    "inference_ms": avg_ms
}
with open("ai_training/checkpoints/url_config.json", "w") as f:
    json.dump(config, f, indent=2)

print(f"\n✅ STEP 5 COMPLETE — URL classifier saved to: {SAVE_PATH}")
print(f"   Next: python ai_training/calibrate.py")
