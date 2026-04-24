"""
prepare_dataset.py
──────────────────
STEP 2 of SentinelX ML Pipeline.

Loads all 5 datasets, deduplicates, optionally applies SMOTE,
performs stratified 70/15/15 split, and saves:
  data/train.csv  data/val.csv  data/test.csv
  data/url_train.csv  data/url_test.csv

Run:
  python ai_training/prepare_dataset.py
"""

import os
import csv
import hashlib
import random
import sys
from collections import Counter

random.seed(42)
os.makedirs("data", exist_ok=True)

# ─── Helper ───────────────────────────────────────────────────────────────────

def load_csv(path, text_col, label_col, sep=",", skip_header=True):
    """Generic CSV loader. Returns list of (text, label) tuples."""
    rows = []
    try:
        with open(path, encoding="utf-8", errors="ignore") as f:
            reader = csv.reader(f, delimiter=sep)
            if skip_header:
                next(reader, None)
            for row in reader:
                try:
                    text  = row[text_col].strip()
                    label = int(row[label_col].strip())
                    if text:
                        rows.append((text, label))
                except (IndexError, ValueError):
                    pass
    except FileNotFoundError:
        pass
    return rows


def sha256(text):
    return hashlib.sha256(text.encode("utf-8")).hexdigest()


def stratified_split(data, train_frac=0.70, val_frac=0.15):
    """Returns (train, val, test) with stratified class distribution."""
    from collections import defaultdict
    by_class = defaultdict(list)
    for item in data:
        by_class[item[1]].append(item)
    train, val, test = [], [], []
    for cls, items in by_class.items():
        random.shuffle(items)
        n = len(items)
        t = int(n * train_frac)
        v = int(n * val_frac)
        train.extend(items[:t])
        val.extend(items[t:t+v])
        test.extend(items[t+v:])
    random.shuffle(train)
    random.shuffle(val)
    random.shuffle(test)
    return train, val, test


def print_distribution(name, data):
    counts = Counter(l for _, l in data)
    total  = len(data)
    print(f"  {name}: total={total} "
          f"scam={counts[1]} ({100*counts[1]/total:.1f}%) "
          f"ham={counts[0]} ({100*counts[0]/total:.1f}%)")


def write_csv(path, data):
    with open(path, "w", newline="", encoding="utf-8") as f:
        w = csv.writer(f)
        w.writerow(["text", "label"])
        for text, label in data:
            w.writerow([text, label])

# ─── DATASET 1: SMS Spam Collection ──────────────────────────────────────────

print("\n📥 Loading datasets...")
sms_data = []

# Try HuggingFace first (auto-download)
try:
    from datasets import load_dataset
    ds = load_dataset("ucirvine/sms_spam", split="train", trust_remote_code=True)
    for row in ds:
        label = 1 if row["label"] == 1 else 0
        sms_data.append((row["sms"].strip(), label))
    print(f"  ✅ SMS Spam (HuggingFace): {len(sms_data)} samples")
except Exception as e:
    print(f"  ⚠ HuggingFace SMS download failed: {e}")
    # Try local file fallback
    for path in ["data/sms_spam.csv", "datasets/SMSSpamCollection"]:
        sep = "\t" if "Collection" in path else ","
        rows = load_csv(path, 1, 0, sep=sep)
        if rows:
            sms_data = rows
            print(f"  ✅ SMS Spam (local {path}): {len(sms_data)} samples")
            break
    if not sms_data:
        print("  ❌ SMS Spam not available. Skipping.")
        print("     Manual: pip install datasets && python -c "
              "\"from datasets import load_dataset; "
              "load_dataset('ucirvine/sms_spam')['train'].to_csv('data/sms_spam.csv')\"")

# ─── DATASET 2: Enron Email ───────────────────────────────────────────────────

enron_data = []
try:
    from datasets import load_dataset
    ds = load_dataset("SetFit/enron_spam", split="train", trust_remote_code=True)
    for row in ds:
        label = 1 if row["label"] == 1 else 0
        text  = (row.get("subject", "") + " " + row.get("text", "")).strip()[:512]
        if text:
            enron_data.append((text, label))
    print(f"  ✅ Enron Spam (HuggingFace): {len(enron_data)} samples")
except Exception as e:
    for path in ["data/enron_spam.csv"]:
        rows = load_csv(path, 1, 0)
        if rows:
            enron_data = rows
            print(f"  ✅ Enron Spam (local): {len(enron_data)} samples")
            break
    if not enron_data:
        print(f"  ⚠ Enron Spam not available: {e}")

# ─── DATASET 3: Indian Synthetic ─────────────────────────────────────────────

indian_data = []
for path in ["data/indian_synthetic.csv", "ai_training/../data/indian_synthetic.csv"]:
    rows = load_csv(path, 0, 1)
    if rows:
        indian_data = rows
        print(f"  ✅ Indian Synthetic: {len(indian_data)} samples")
        break

if not indian_data:
    print("  ⚠ indian_synthetic.csv not found. Generating now...")
    try:
        import subprocess
        subprocess.run([sys.executable, "ai_training/generate_indian_synthetic.py"], check=True)
        indian_data = load_csv("data/indian_synthetic.csv", 0, 1)
        print(f"  ✅ Indian Synthetic (generated): {len(indian_data)} samples")
    except Exception as e:
        print(f"  ❌ Could not generate Indian synthetic data: {e}")

# ─── DATASET 4: URL Dataset (for URL classifier) ─────────────────────────────

url_data = []
try:
    from datasets import load_dataset
    ds = load_dataset("shawhin/phishing-site-classification", split="train", trust_remote_code=True)
    for row in ds:
        url  = row.get("url", "").strip()
        label = int(row.get("label", 0))
        if url:
            url_data.append((url, label))
    print(f"  ✅ URL Dataset (HuggingFace): {len(url_data)} samples")
except Exception as e:
    for path in ["data/url_dataset.csv", "data/phishing_urls.csv"]:
        rows = load_csv(path, 0, 1)
        if rows:
            url_data = rows
            print(f"  ✅ URL Dataset (local): {len(url_data)} samples")
            break
    if not url_data:
        print(f"  ⚠ URL dataset not available: {e}")
        print("     Manual: python -c \"from datasets import load_dataset; "
              "load_dataset('shawhin/phishing-site-classification')['train']"
              ".to_csv('data/url_dataset.csv')\"")

# ─── Combine text datasets ────────────────────────────────────────────────────

all_data = []
all_data.extend(sms_data)
all_data.extend(enron_data)
all_data.extend(indian_data)

print(f"\n📊 Raw combined: {len(all_data)} samples")

# ─── Deduplicate ──────────────────────────────────────────────────────────────

seen_hashes = set()
unique_data = []
for text, label in all_data:
    h = sha256(text)
    if h not in seen_hashes:
        seen_hashes.add(h)
        unique_data.append((text, label))

print(f"  After dedup: {len(unique_data)} samples")

# ─── Class balance check (SMOTE if imbalance > 3:1) ──────────────────────────

counts = Counter(l for _, l in unique_data)
ratio  = max(counts[0], counts[1]) / max(min(counts[0], counts[1]), 1)
print(f"  Class ratio (ham:scam): {counts[0]}:{counts[1]} = {ratio:.1f}:1")

if ratio > 3.0:
    print("  ⚠ Imbalance > 3:1. Applying SMOTE oversampling on minority class...")
    try:
        import numpy as np
        from imblearn.over_sampling import RandomOverSampler
        texts  = [t for t, _ in unique_data]
        labels = [l for _, l in unique_data]
        # Use text length as synthetic feature for oversampling (text itself can't be fed to SMOTE)
        X = np.array([[len(t)] for t in texts])
        ros = RandomOverSampler(random_state=42)
        X_res, y_res = ros.fit_resample(X, labels)
        # Map resampled indices back to texts
        resampled = [(texts[i], labels[i]) for i in ros.sample_indices_]
        # Add only the new samples (duplicates of minority class)
        new_samples = []
        for i, (x, y) in enumerate(zip(X_res, y_res)):
            new_samples.append((texts[ros.sample_indices_[i]], y))
        unique_data = new_samples
        counts = Counter(l for _, l in unique_data)
        print(f"  After SMOTE: {len(unique_data)} samples — {counts}")
    except ImportError:
        print("  ⚠ imbalanced-learn not installed. Skipping SMOTE.")
        print("     pip install imbalanced-learn")
else:
    print("  ✅ Class balance acceptable — no SMOTE needed")

# ─── Stratified 70/15/15 split ───────────────────────────────────────────────

train, val, test = stratified_split(unique_data, train_frac=0.70, val_frac=0.15)

print(f"\n📊 Final split:")
print_distribution("Train", train)
print_distribution("Val  ", val)
print_distribution("Test ", test)

write_csv("data/train.csv", train)
write_csv("data/val.csv",   val)
write_csv("data/test.csv",  test)
print("\n✅ Saved: data/train.csv  data/val.csv  data/test.csv")

# ─── URL classifier split ─────────────────────────────────────────────────────

if url_data:
    seen_url = set()
    url_unique = []
    for u, l in url_data:
        h = sha256(u)
        if h not in seen_url:
            seen_url.add(h)
            url_unique.append((u, l))
    url_train, url_val, url_test = stratified_split(url_unique)
    write_csv("data/url_train.csv", url_train + url_val)  # merge train+val for URL model
    write_csv("data/url_test.csv",  url_test)
    print(f"✅ URL classifier data: {len(url_train)+len(url_val)} train, {len(url_test)} test")
    print("   Saved: data/url_train.csv  data/url_test.csv")
else:
    print("⚠ URL dataset empty — url_train.csv / url_test.csv not created")

print("\n🎉 STEP 2 COMPLETE — Dataset ready for training")
print(f"   Total text samples for ensemble: {len(train)+len(val)+len(test)}")
