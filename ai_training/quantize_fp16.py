import tensorflow as tf
import os

saved_model_dir = 'ai_training/models/phase2_retrain/tflite_int32_out'
converter = tf.lite.TFLiteConverter.from_saved_model(saved_model_dir)
converter.optimizations = [tf.lite.Optimize.DEFAULT]
converter.target_spec.supported_types = [tf.float16]
tflite_fp16 = converter.convert()

out_path = 'ai_training/models/phase2_retrain/sentinelx_model_v2_fp16.tflite'
with open(out_path, 'wb') as f:
    f.write(tflite_fp16)

size_mb = os.path.getsize(out_path) / (1024 * 1024)
print(f"FP16 TFLite model saved: {out_path} ({size_mb:.1f} MB)")

