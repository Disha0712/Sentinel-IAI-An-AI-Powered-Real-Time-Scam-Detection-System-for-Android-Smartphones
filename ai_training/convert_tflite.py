"""
convert_tflite.py — Convert ONNX model to TensorFlow Lite with INT8 quantization.

Usage:
    python convert_tflite.py [--onnx models/model.onnx] [--output models/sentinelx_model.tflite]

Pipeline: ONNX → TF SavedModel → TFLite (INT8 quantized)
Falls back to float16 if INT8 quantization fails.
"""

import argparse
import os
import sys
import numpy as np


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--onnx", default="models/model.onnx")
    parser.add_argument("--output", default="models/sentinelx_model.tflite")
    parser.add_argument("--saved_model_dir", default="models/tf_saved_model")
    parser.add_argument("--max_len", type=int, default=128)
    parser.add_argument("--copy_to_assets", action="store_true",
                        help="Copy output to app/src/main/assets/")
    args = parser.parse_args()

    # Step 1: ONNX → TF SavedModel
    print("🔄 Step 1: Converting ONNX → TF SavedModel...")
    try:
        import onnx
        from onnx_tf.backend import prepare

        onnx_model = onnx.load(args.onnx)
        onnx.checker.check_model(onnx_model)
        tf_rep = prepare(onnx_model)
        tf_rep.export_graph(args.saved_model_dir)
        print(f"   ✅ TF SavedModel saved to {args.saved_model_dir}")
    except ImportError:
        print("   ⚠ onnx-tf not available, trying direct TF conversion...")
        try:
            # Fallback: try using tf2onnx in reverse or direct conversion
            direct_convert(args)
            return
        except Exception as e:
            print(f"   ❌ Direct conversion also failed: {e}")
            sys.exit(1)

    # Step 2: TF SavedModel → TFLite
    print("🔄 Step 2: Converting TF SavedModel → TFLite...")
    import tensorflow as tf

    converter = tf.lite.TFLiteConverter.from_saved_model(args.saved_model_dir)

    # Try INT8 quantization first
    print("   Attempting INT8 quantization...")
    try:
        def representative_dataset():
            for _ in range(100):
                input_ids = np.random.randint(0, 30000, (1, args.max_len)).astype(np.int64)
                attention_mask = np.ones((1, args.max_len), dtype=np.int64)
                yield [input_ids, attention_mask]

        converter.optimizations = [tf.lite.Optimize.DEFAULT]
        converter.representative_dataset = representative_dataset
        converter.target_spec.supported_ops = [
            tf.lite.OpsSet.TFLITE_BUILTINS_INT8,
            tf.lite.OpsSet.TFLITE_BUILTINS,
        ]
        tflite_model = converter.convert()
        quant_type = "INT8"
    except Exception as e:
        print(f"   ⚠ INT8 quantization failed ({e}), falling back to float16...")
        converter = tf.lite.TFLiteConverter.from_saved_model(args.saved_model_dir)
        converter.optimizations = [tf.lite.Optimize.DEFAULT]
        converter.target_spec.supported_types = [tf.float16]
        tflite_model = converter.convert()
        quant_type = "float16"

    # Write output
    os.makedirs(os.path.dirname(args.output) or ".", exist_ok=True)
    with open(args.output, "wb") as f:
        f.write(tflite_model)

    size_mb = len(tflite_model) / (1024 * 1024)
    print(f"✅ TFLite model saved: {args.output} ({size_mb:.1f} MB, {quant_type})")

    # Optionally copy to Android assets
    if args.copy_to_assets:
        assets_dir = os.path.join("..", "app", "src", "main", "assets")
        if os.path.isdir(assets_dir):
            import shutil
            dest = os.path.join(assets_dir, "sentinelx_model.tflite")
            shutil.copy2(args.output, dest)
            print(f"   📱 Copied to {dest}")

            # Also copy vocab.txt if it exists
            vocab_src = os.path.join("models", "distilbert_finetuned", "vocab.txt")
            if os.path.exists(vocab_src):
                shutil.copy2(vocab_src, os.path.join(assets_dir, "vocab.txt"))
                print(f"   📱 Copied vocab.txt to assets")


def direct_convert(args):
    """Fallback: try converting PyTorch model directly to TFLite via torch→TF."""
    import torch
    import tensorflow as tf
    from transformers import DistilBertForSequenceClassification, TFDistilBertForSequenceClassification

    model_dir = os.path.dirname(args.onnx).replace("model.onnx", "distilbert_finetuned")
    if not os.path.isdir(model_dir):
        model_dir = "models/distilbert_finetuned"

    print(f"   Loading TF version of model from {model_dir}...")
    tf_model = TFDistilBertForSequenceClassification.from_pretrained(
        model_dir, from_pt=True
    )

    # Convert to concrete function
    @tf.function(input_signature=[
        tf.TensorSpec(shape=[1, args.max_len], dtype=tf.int32, name="input_ids"),
        tf.TensorSpec(shape=[1, args.max_len], dtype=tf.int32, name="attention_mask"),
    ])
    def serving_fn(input_ids, attention_mask):
        output = tf_model(input_ids=input_ids, attention_mask=attention_mask)
        return output.logits

    converter = tf.lite.TFLiteConverter.from_concrete_functions(
        [serving_fn.get_concrete_function()]
    )
    converter.optimizations = [tf.lite.Optimize.DEFAULT]
    tflite_model = converter.convert()

    with open(args.output, "wb") as f:
        f.write(tflite_model)

    size_mb = len(tflite_model) / (1024 * 1024)
    print(f"✅ TFLite model saved (direct): {args.output} ({size_mb:.1f} MB)")


if __name__ == "__main__":
    main()
