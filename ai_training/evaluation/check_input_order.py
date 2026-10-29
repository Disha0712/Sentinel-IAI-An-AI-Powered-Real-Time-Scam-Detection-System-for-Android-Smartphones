import tensorflow as tf
import numpy as np

interp = tf.lite.Interpreter(model_path='app/src/main/assets/sentinelx_model.tflite')
interp.allocate_tensors()

print("Input details (default order):")
for d in interp.get_input_details():
    print(f"  index={d['index']} name={d['name']} shape={d['shape']}")

# Test: what does the model do with a real scam-like input vs legit?
# Resize to 128
for d in interp.get_input_details():
    interp.resize_tensor_input(d['index'], [1, 128])
interp.allocate_tensors()

# Re-fetch after resize
input_details = interp.get_input_details()
output_details = interp.get_output_details()

print("\nAfter resize:")
for d in input_details:
    print(f"  index={d['index']} name={d['name']} shape={d['shape']}")

# Find indices
ids_idx = None
mask_idx = None
for d in input_details:
    if 'input_id' in d['name'].lower():
        ids_idx = d['index']
    elif 'attention' in d['name'].lower():
        mask_idx = d['index']
print(f"\ninput_ids index={ids_idx}, attention_mask index={mask_idx}")

# Simple test: CLS + PAD (all zeros attention) vs CLS + some tokens
# Just use [CLS]=101 + [PAD]*127
ids_legit = np.array([[101] + [0]*127], dtype=np.int32)
mask_legit = np.array([[1] + [0]*127], dtype=np.int32)

interp.set_tensor(ids_idx, ids_legit)
interp.set_tensor(mask_idx, mask_legit)
interp.invoke()
logits = interp.get_tensor(output_details[0]['index'])[0]
exps = np.exp(logits - np.max(logits))
probs = exps / exps.sum()
print(f"\nCLS-only: logits={logits}, probs={probs}, scam_prob(idx1)={probs[1]:.4f}")

# Now test SWAPPED inputs (what Kotlin might do)
interp.set_tensor(ids_idx, mask_legit)  # attention_mask as input_ids
interp.set_tensor(mask_idx, ids_legit)  # input_ids as attention_mask
interp.invoke()
logits2 = interp.get_tensor(output_details[0]['index'])[0]
exps2 = np.exp(logits2 - np.max(logits2))
probs2 = exps2 / exps2.sum()
print(f"SWAPPED:  logits={logits2}, probs={probs2}, scam_prob(idx1)={probs2[1]:.4f}")

# Test with runForMultipleInputsOutputs order: [input_ids, attention_mask]
# Kotlin line 61: arrayOf(inputIdsTensor, attentionMaskTensor)
# This goes to inputs[0]=input_ids, inputs[1]=attention_mask
# But model input index 0 = attention_mask (alphabetical), index 1 = input_ids
# So Kotlin is swapping them!
print(f"\n=== CRITICAL: Kotlin passes [input_ids, attn_mask] as array ===")
print(f"=== Model index 0 = {input_details[0]['name']}, index 1 = {input_details[1]['name']} ===")
print(f"=== If Kotlin uses positional array, input_ids goes to index 0 ({input_details[0]['name']}) ===")

