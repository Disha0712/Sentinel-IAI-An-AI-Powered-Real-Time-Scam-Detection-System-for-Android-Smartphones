"""
train.py — Fine-tune DistilBERT for scam detection.

Usage:
    python train.py --data data/train.csv --val data/val.csv --output models/distilbert_finetuned

Requirements:
    torch, transformers, pandas, scikit-learn

Note: Runs on CPU (i5 + 16GB RAM). Training takes ~2-4 hours for 4 epochs.
      Use --epochs 2 for a quick test run (~1 hour).
"""

import argparse
import os
import json
import numpy as np
import pandas as pd
import torch
from torch.utils.data import Dataset, DataLoader
from transformers import (
    DistilBertTokenizerFast,
    DistilBertForSequenceClassification,
    get_linear_schedule_with_warmup,
)
from sklearn.metrics import (
    accuracy_score,
    precision_recall_fscore_support,
    confusion_matrix,
    classification_report,
)


class ScamDataset(Dataset):
    def __init__(self, texts, labels, tokenizer, max_len=128):
        self.encodings = tokenizer(
            texts, truncation=True, padding="max_length",
            max_length=max_len, return_tensors="pt"
        )
        self.labels = torch.tensor(labels, dtype=torch.long)

    def __getitem__(self, idx):
        item = {k: v[idx] for k, v in self.encodings.items()}
        item["labels"] = self.labels[idx]
        return item

    def __len__(self):
        return len(self.labels)


def evaluate(model, loader, device):
    model.eval()
    all_preds, all_labels, all_logits = [], [], []
    with torch.no_grad():
        for batch in loader:
            input_ids = batch["input_ids"].to(device)
            attention_mask = batch["attention_mask"].to(device)
            labels = batch["labels"].to(device)
            outputs = model(input_ids=input_ids, attention_mask=attention_mask)
            logits = outputs.logits
            preds = torch.argmax(logits, dim=-1)
            all_preds.extend(preds.cpu().numpy())
            all_labels.extend(labels.cpu().numpy())
            all_logits.extend(logits.cpu().numpy())
    return np.array(all_preds), np.array(all_labels), np.array(all_logits)


def main():
    parser = argparse.ArgumentParser(description="Train SentinelX scam detector")
    parser.add_argument("--data", default="data/train.csv", help="Training CSV")
    parser.add_argument("--val", default="data/val.csv", help="Validation CSV")
    parser.add_argument("--output", default="models/distilbert_finetuned", help="Output dir")
    parser.add_argument("--lr", type=float, default=2e-5, help="Learning rate")
    parser.add_argument("--epochs", type=int, default=4, help="Number of epochs")
    parser.add_argument("--batch", type=int, default=16, help="Batch size")
    parser.add_argument("--max_len", type=int, default=128, help="Max token length")
    args = parser.parse_args()

    device = torch.device("cpu")
    print(f"🔧 Device: {device}")
    print(f"🔧 Config: lr={args.lr}, epochs={args.epochs}, batch={args.batch}")

    # Load data
    train_df = pd.read_csv(args.data)
    val_df = pd.read_csv(args.val)
    print(f"📊 Train: {len(train_df)} samples, Val: {len(val_df)} samples")

    # Class weights for imbalanced data
    label_counts = train_df["label"].value_counts()
    total = len(train_df)
    class_weights = torch.tensor(
        [total / (2 * label_counts.get(i, 1)) for i in range(2)],
        dtype=torch.float,
    ).to(device)
    print(f"⚖ Class weights: {class_weights.tolist()}")

    # Tokenizer & model
    tokenizer = DistilBertTokenizerFast.from_pretrained("distilbert-base-uncased")
    model = DistilBertForSequenceClassification.from_pretrained(
        "distilbert-base-uncased", num_labels=2
    ).to(device)

    train_dataset = ScamDataset(
        train_df["text"].tolist(), train_df["label"].tolist(), tokenizer, args.max_len
    )
    val_dataset = ScamDataset(
        val_df["text"].tolist(), val_df["label"].tolist(), tokenizer, args.max_len
    )

    train_loader = DataLoader(train_dataset, batch_size=args.batch, shuffle=True)
    val_loader = DataLoader(val_dataset, batch_size=args.batch)

    # Optimizer & scheduler
    optimizer = torch.optim.AdamW(model.parameters(), lr=args.lr, weight_decay=0.01)
    total_steps = len(train_loader) * args.epochs
    scheduler = get_linear_schedule_with_warmup(
        optimizer, num_warmup_steps=int(0.1 * total_steps), num_training_steps=total_steps
    )

    loss_fn = torch.nn.CrossEntropyLoss(weight=class_weights)

    # Training loop with early stopping
    best_f1 = 0.0
    patience = 2
    patience_counter = 0
    os.makedirs(args.output, exist_ok=True)

    for epoch in range(args.epochs):
        model.train()
        total_loss = 0
        for step, batch in enumerate(train_loader):
            optimizer.zero_grad()
            input_ids = batch["input_ids"].to(device)
            attention_mask = batch["attention_mask"].to(device)
            labels = batch["labels"].to(device)

            outputs = model(input_ids=input_ids, attention_mask=attention_mask)
            loss = loss_fn(outputs.logits, labels)
            loss.backward()
            torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
            optimizer.step()
            scheduler.step()
            total_loss += loss.item()

            if step % 50 == 0:
                print(f"  Epoch {epoch+1} step {step}/{len(train_loader)}: loss={loss.item():.4f}")

        avg_loss = total_loss / len(train_loader)

        # Validation
        preds, labels_arr, logits = evaluate(model, val_loader, device)
        acc = accuracy_score(labels_arr, preds)
        prec, rec, f1, _ = precision_recall_fscore_support(labels_arr, preds, average="binary")
        cm = confusion_matrix(labels_arr, preds)

        print(f"\n📈 Epoch {epoch+1}/{args.epochs}: loss={avg_loss:.4f}")
        print(f"   Val Accuracy:  {acc:.4f}")
        print(f"   Val Precision: {prec:.4f}")
        print(f"   Val Recall:    {rec:.4f}")
        print(f"   Val F1:        {f1:.4f}")
        print(f"   Confusion Matrix:\n{cm}\n")

        if f1 > best_f1:
            best_f1 = f1
            patience_counter = 0
            model.save_pretrained(args.output)
            tokenizer.save_pretrained(args.output)
            print(f"   ✅ Best model saved (F1={f1:.4f})")

            # Save logits for calibration
            np.save(os.path.join(args.output, "val_logits.npy"), logits)
            np.save(os.path.join(args.output, "val_labels.npy"), labels_arr)
        else:
            patience_counter += 1
            if patience_counter >= patience:
                print(f"   ⏹ Early stopping (no improvement for {patience} epochs)")
                break

    # Final report
    print(f"\n═══════════════════════════════")
    print(f"Best Val F1: {best_f1:.4f}")
    print(f"Model saved to: {args.output}")

    # Save training config
    config = {
        "lr": args.lr, "epochs": args.epochs, "batch": args.batch,
        "max_len": args.max_len, "best_f1": best_f1,
        "train_samples": len(train_df), "val_samples": len(val_df),
    }
    with open(os.path.join(args.output, "training_config.json"), "w") as f:
        json.dump(config, f, indent=2)


if __name__ == "__main__":
    main()
