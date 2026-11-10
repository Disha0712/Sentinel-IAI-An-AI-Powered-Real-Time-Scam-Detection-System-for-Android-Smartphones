import torch
import torch.nn as nn
from transformers import DistilBertForSequenceClassification

model_dir = "ai_training/models/phase2_retrain/best_model"
model = DistilBertForSequenceClassification.from_pretrained(model_dir)
model.eval()

for layer in model.distilbert.transformer.layer:
    layer.ffn.activation = nn.GELU(approximate='tanh')

# Try int32 inputs
dummy_input_ids = torch.ones(1, 128, dtype=torch.int32)
dummy_attention_mask = torch.ones(1, 128, dtype=torch.int32)

out_onnx = "ai_training/models/phase2_retrain/model_tanh_int32.onnx"
print("Exporting ONNX with int32 inputs...")
torch.onnx.export(
    model,
    (dummy_input_ids, dummy_attention_mask),
    out_onnx,
    opset_version=18,
    input_names=["input_ids", "attention_mask"],
    output_names=["logits"],
)
print("ONNX exported with int32 successfully!")

