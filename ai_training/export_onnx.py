"""
export_onnx.py — Export fine-tuned DistilBERT to ONNX format.

Usage:
    python export_onnx.py --model models/distilbert_finetuned --out models/model.onnx
"""

import argparse
import torch
from transformers import DistilBertForSequenceClassification, DistilBertTokenizerFast


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--model", default="models/distilbert_finetuned")
    parser.add_argument("--out", default="models/model.onnx")
    parser.add_argument("--max_len", type=int, default=128)
    args = parser.parse_args()

    print(f"📦 Loading model from {args.model}")
    model = DistilBertForSequenceClassification.from_pretrained(args.model)
    model.eval()

    # Dummy inputs
    dummy_input_ids = torch.ones(1, args.max_len, dtype=torch.long)
    dummy_attention_mask = torch.ones(1, args.max_len, dtype=torch.long)

    print(f"🔄 Exporting to ONNX: {args.out}")
    torch.onnx.export(
        model,
        (dummy_input_ids, dummy_attention_mask),
        args.out,
        opset_version=18,
        input_names=["input_ids", "attention_mask"],
        output_names=["logits"],
        dynamic_axes={
            "input_ids": {0: "batch_size"},
            "attention_mask": {0: "batch_size"},
            "logits": {0: "batch_size"},
        },
    )

    import os
    size_mb = os.path.getsize(args.out) / (1024 * 1024)
    print(f"✅ ONNX model exported: {args.out} ({size_mb:.1f} MB)")


if __name__ == "__main__":
    main()
