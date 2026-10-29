import argparse
import os
import torch
from transformers import DistilBertForSequenceClassification

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--model", default="ai_training/models/phase2_retrain/best_model")
    parser.add_argument("--out", default="ai_training/models/phase2_retrain/model_static.onnx")
    parser.add_argument("--max_len", type=int, default=128)
    args = parser.parse_args()

    print(f"Loading model from {args.model}")
    model = DistilBertForSequenceClassification.from_pretrained(args.model)
    model.eval()

    dummy_input_ids = torch.ones(1, args.max_len, dtype=torch.long)
    dummy_attention_mask = torch.ones(1, args.max_len, dtype=torch.long)

    print(f"Exporting static ONNX to {args.out}")
    torch.onnx.export(
        model,
        (dummy_input_ids, dummy_attention_mask),
        args.out,
        opset_version=18,
        input_names=["input_ids", "attention_mask"],
        output_names=["logits"],
    )

    size_mb = os.path.getsize(args.out) / (1024 * 1024)
    print(f"Static ONNX model exported: {args.out} ({size_mb:.1f} MB)")

if __name__ == "__main__":
    main()
