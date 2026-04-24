#!/usr/bin/env python3
"""
SentinelX AI — Model Trainer
Trains TensorFlow models on synthetic datasets and converts to TFLite.

Run once after DatasetGenerator.py:
  python ModelTrainer.py

Output:
  models/sms_model.tflite
  models/url_model.tflite
  models/sms_tokenizer.json
  models/url_tokenizer.json
  (also copies to ../app/src/main/assets/)
"""

import json
import os
import shutil

import numpy as np
import pandas as pd
import tensorflow as tf
from tensorflow.keras import layers, models, callbacks

DATASET_DIR = "datasets"
MODEL_DIR = "models"
ASSETS_DIR = os.path.join("..", "app", "src", "main", "assets")

MAX_SMS_WORDS = 5000
MAX_URL_CHARS = 200
MAX_SMS_LEN = 100
MAX_URL_LEN = 200
EMBEDDING_DIM = 64
EPOCHS = 15
BATCH_SIZE = 64


# ── Tokenizer helpers ─────────────────────────────────────────────────────────

class SimpleTokenizer:
    """Lightweight word/char tokenizer that serializes to JSON for Android."""

    def __init__(self, num_words=None, char_level=False):
        self.num_words = num_words
        self.char_level = char_level
        self.word_index: dict[str, int] = {}

    def fit_on_texts(self, texts):
        freq: dict[str, int] = {}
        for text in texts:
            tokens = list(text.lower()) if self.char_level else text.lower().split()
            for token in tokens:
                freq[token] = freq.get(token, 0) + 1

        sorted_tokens = sorted(freq.items(), key=lambda x: -x[1])
        limit = self.num_words - 1 if self.num_words else len(sorted_tokens)
        self.word_index = {token: i + 1 for i, (token, _) in enumerate(sorted_tokens[:limit])}

    def texts_to_sequences(self, texts):
        result = []
        for text in texts:
            tokens = list(text.lower()) if self.char_level else text.lower().split()
            seq = [self.word_index.get(t, 0) for t in tokens]
            result.append(seq)
        return result

    def save(self, path):
        data = {
            "num_words": self.num_words,
            "char_level": self.char_level,
            "word_index": self.word_index,
        }
        with open(path, "w", encoding="utf-8") as f:
            json.dump(data, f)
        print(f"  💾 Tokenizer saved → {path} ({len(self.word_index)} tokens)")


def pad_sequences(sequences, maxlen, padding="post", truncating="post"):
    """Pad/truncate sequences to fixed length."""
    result = np.zeros((len(sequences), maxlen), dtype=np.int32)
    for i, seq in enumerate(sequences):
        if truncating == "post":
            seq = seq[:maxlen]
        else:
            seq = seq[-maxlen:]
        if padding == "post":
            result[i, : len(seq)] = seq
        else:
            result[i, maxlen - len(seq) :] = seq
    return result


# ── Model builders ─────────────────────────────────────────────────────────────

def build_sms_model(vocab_size, max_len):
    """1D-CNN text classifier for SMS scam detection."""
    model = models.Sequential([
        layers.Embedding(vocab_size, EMBEDDING_DIM, input_length=max_len),
        layers.Conv1D(128, 5, activation="relu"),
        layers.GlobalMaxPooling1D(),
        layers.Dense(64, activation="relu"),
        layers.Dropout(0.5),
        layers.Dense(1, activation="sigmoid"),
    ])
    model.compile(optimizer="adam", loss="binary_crossentropy", metrics=["accuracy"])
    return model


def build_url_model(vocab_size, max_len):
    """Char-level 1D-CNN for URL phishing detection."""
    model = models.Sequential([
        layers.Embedding(vocab_size, 32, input_length=max_len),
        layers.Conv1D(64, 3, activation="relu"),
        layers.Conv1D(64, 3, activation="relu"),
        layers.GlobalMaxPooling1D(),
        layers.Dense(64, activation="relu"),
        layers.Dropout(0.5),
        layers.Dense(1, activation="sigmoid"),
    ])
    model.compile(optimizer="adam", loss="binary_crossentropy", metrics=["accuracy"])
    return model


def convert_to_tflite(model, output_path):
    """Convert Keras model to TFLite with quantization."""
    converter = tf.lite.TFLiteConverter.from_keras_model(model)
    converter.optimizations = [tf.lite.Optimize.DEFAULT]
    tflite_model = converter.convert()
    with open(output_path, "wb") as f:
        f.write(tflite_model)
    size_kb = len(tflite_model) / 1024
    print(f"  💾 TFLite model → {output_path} ({size_kb:.1f} KB)")


# ── Training routines ─────────────────────────────────────────────────────────

def train_sms_model():
    print("\n" + "=" * 60)
    print("  Training SMS Scam Detection Model")
    print("=" * 60)

    df = pd.read_csv(os.path.join(DATASET_DIR, "sms_dataset.csv"))
    df = df.sample(frac=1, random_state=42).reset_index(drop=True)
    print(f"  📊 Loaded {len(df)} samples ({df['label'].sum()} scam, {(1-df['label']).sum():.0f} legit)")

    tokenizer = SimpleTokenizer(num_words=MAX_SMS_WORDS)
    tokenizer.fit_on_texts(df["text"].values)
    sequences = tokenizer.texts_to_sequences(df["text"].values)
    X = pad_sequences(sequences, MAX_SMS_LEN)
    y = df["label"].values.astype(np.float32)

    split = int(len(X) * 0.8)
    X_train, X_val = X[:split], X[split:]
    y_train, y_val = y[:split], y[split:]

    model = build_sms_model(MAX_SMS_WORDS, MAX_SMS_LEN)
    model.summary()

    history = model.fit(
        X_train, y_train,
        validation_data=(X_val, y_val),
        epochs=EPOCHS,
        batch_size=BATCH_SIZE,
        callbacks=[
            callbacks.EarlyStopping(patience=3, restore_best_weights=True),
            callbacks.ReduceLROnPlateau(factor=0.5, patience=2),
        ],
        verbose=1,
    )

    val_loss, val_acc = model.evaluate(X_val, y_val, verbose=0)
    print(f"\n  ✅ SMS Model — Val Accuracy: {val_acc*100:.2f}%")

    os.makedirs(MODEL_DIR, exist_ok=True)
    convert_to_tflite(model, os.path.join(MODEL_DIR, "sms_model.tflite"))
    tokenizer.save(os.path.join(MODEL_DIR, "sms_tokenizer.json"))

    return val_acc


def train_url_model():
    print("\n" + "=" * 60)
    print("  Training URL Phishing Detection Model")
    print("=" * 60)

    df = pd.read_csv(os.path.join(DATASET_DIR, "url_dataset.csv"))
    df = df.sample(frac=1, random_state=42).reset_index(drop=True)
    print(f"  📊 Loaded {len(df)} samples ({df['label'].sum()} phishing, {(1-df['label']).sum():.0f} safe)")

    tokenizer = SimpleTokenizer(num_words=MAX_URL_CHARS, char_level=True)
    tokenizer.fit_on_texts(df["url"].values)
    sequences = tokenizer.texts_to_sequences(df["url"].values)
    X = pad_sequences(sequences, MAX_URL_LEN)
    y = df["label"].values.astype(np.float32)

    split = int(len(X) * 0.8)
    X_train, X_val = X[:split], X[split:]
    y_train, y_val = y[:split], y[split:]

    model = build_url_model(MAX_URL_CHARS, MAX_URL_LEN)
    model.summary()

    history = model.fit(
        X_train, y_train,
        validation_data=(X_val, y_val),
        epochs=EPOCHS,
        batch_size=BATCH_SIZE,
        callbacks=[
            callbacks.EarlyStopping(patience=3, restore_best_weights=True),
            callbacks.ReduceLROnPlateau(factor=0.5, patience=2),
        ],
        verbose=1,
    )

    val_loss, val_acc = model.evaluate(X_val, y_val, verbose=0)
    print(f"\n  ✅ URL Model — Val Accuracy: {val_acc*100:.2f}%")

    os.makedirs(MODEL_DIR, exist_ok=True)
    convert_to_tflite(model, os.path.join(MODEL_DIR, "url_model.tflite"))
    tokenizer.save(os.path.join(MODEL_DIR, "url_tokenizer.json"))

    return val_acc


def copy_to_assets():
    """Copy trained models and tokenizers to Android assets."""
    os.makedirs(ASSETS_DIR, exist_ok=True)
    files = ["sms_model.tflite", "url_model.tflite", "sms_tokenizer.json", "url_tokenizer.json"]
    for fname in files:
        src = os.path.join(MODEL_DIR, fname)
        dst = os.path.join(ASSETS_DIR, fname)
        if os.path.exists(src):
            shutil.copy2(src, dst)
            print(f"  📁 Copied {fname} → assets/")
        else:
            print(f"  ⚠️  {fname} not found, skipping")


if __name__ == "__main__":
    print("=" * 60)
    print("  SentinelX AI — Model Trainer")
    print("=" * 60)

    sms_acc = train_sms_model()
    url_acc = train_url_model()

    print("\n" + "=" * 60)
    print("  Copying models to Android assets...")
    print("=" * 60)
    copy_to_assets()

    print("\n" + "=" * 60)
    print("  🎉 TRAINING COMPLETE!")
    print(f"  SMS Accuracy: {sms_acc*100:.2f}%")
    print(f"  URL Accuracy: {url_acc*100:.2f}%")
    print("=" * 60)
    print("\n  Next: Build and run the Android app in Android Studio!")
