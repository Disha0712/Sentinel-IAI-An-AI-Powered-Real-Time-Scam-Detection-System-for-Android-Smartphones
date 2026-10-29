import tensorflow as tf
import numpy as np

interp = tf.lite.Interpreter(model_path='app/src/main/assets/sentinelx_model.tflite')
interp.allocate_tensors()

print('=== INPUT TENSORS ===')
for t in interp.get_input_details():
    print(f"  name={t['name']} shape={t['shape']} dtype={t['dtype']}")

print('=== OUTPUT TENSORS ===')
for t in interp.get_output_details():
    print(f"  name={t['name']} shape={t['shape']} dtype={t['dtype']}")
    if 'quantization_parameters' in t:
        qp = t['quantization_parameters']
        print(f"  quant_scales={qp['scales']} quant_zp={qp['zero_points']}")

# Test with dummy input to see output range
input_details = interp.get_input_details()
for inp in input_details:
    dummy = np.zeros(inp['shape'], dtype=inp['dtype'])
    interp.set_tensor(inp['index'], dummy)

interp.invoke()

for out in interp.get_output_details():
    result = interp.get_tensor(out['index'])
    print(f"\n=== OUTPUT for zeros input ===")
    print(f"  shape={result.shape} values={result}")
    print(f"  min={result.min()} max={result.max()} sum={result.sum()}")

# Test with ones
for inp in input_details:
    ones = np.ones(inp['shape'], dtype=inp['dtype'])
    interp.set_tensor(inp['index'], ones)

interp.invoke()

for out in interp.get_output_details():
    result = interp.get_tensor(out['index'])
    print(f"\n=== OUTPUT for ones input ===")
    print(f"  shape={result.shape} values={result}")
    print(f"  min={result.min()} max={result.max()} sum={result.sum()}")
    # Check if softmax (sum~1) or logits
    if abs(result.sum() - 1.0) < 0.01:
        print("  -> Likely SOFTMAX (probabilities, sum ~1)")
    else:
        print("  -> Likely RAW LOGITS (needs softmax)")

