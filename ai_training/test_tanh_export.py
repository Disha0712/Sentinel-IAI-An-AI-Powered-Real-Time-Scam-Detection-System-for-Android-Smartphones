import torch
import torch.nn as nn
import os
from transformers import DistilBertForSequenceClassification

model_dir = "ai_training/models/phase2_retrain/best_model"
model = DistilBertForSequenceClassification.from_pretrained(model_dir)
model.eval()

# Replace Erf-based GELU with Tanh-based GELU (pure native ops)
for layer in model.distilbert.transformer.layer:
    layer.ffn.activation = nn.GELU(approximate='tanh')

dummy_input_ids = torch.ones(1, 128, dtype=torch.long)
dummy_attention_mask = torch.ones(1, 128, dtype=torch.long)

out_onnx = "ai_training/models/phase2_retrain/model_tanh.onnx"
print("Exporting ONNX with approximate GELU (tanh)...")
torch.onnx.export(
    model,
    (dummy_input_ids, dummy_attention_mask),
    out_onnx,
    opset_version=18,
    input_names=["input_ids", "attention_mask"],
    output_names=["logits"],
)
print("ONNX exported successfully!")

