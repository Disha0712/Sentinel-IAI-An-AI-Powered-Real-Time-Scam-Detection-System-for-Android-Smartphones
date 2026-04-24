"""
verify_logits.py — Verify TFLite model outputs on known test strings.

Usage:
    python verify_logits.py [--model models/sentinelx_model.tflite]
                           [--vocab models/distilbert_finetuned/vocab.txt]

Runs test strings through the TFLite model and prints logits + probabilities.
Use to verify consistency between PC and on-device inference.
"""

import argparse
import os
import numpy as np
import math


def load_vocab(vocab_path):
    vocab = {}
    with open(vocab_path, encoding="utf-8") as f:
        for idx, line in enumerate(f):
            vocab[line.strip()] = idx
    return vocab


def is_punctuation(ch):
    cp = ord(ch)
    if 33 <= cp <= 47 or 58 <= cp <= 64 or 91 <= cp <= 96 or 123 <= cp <= 126:
        return True
    import unicodedata
    cat = unicodedata.category(ch)
    return cat.startswith("P")


def whitespace_and_punctuation_tokenize(text):
    tokens = []
    current = []
    for ch in text:
        if ch.isspace():
            if current:
                tokens.append("".join(current))
                current = []
        elif is_punctuation(ch):
            if current:
                tokens.append("".join(current))
                current = []
            tokens.append(ch)
        else:
            current.append(ch)
    if current:
        tokens.append("".join(current))
    return tokens


def wordpiece_encode(word, vocab, unk_id):
    if len(word) > 200:
        return [unk_id]
    sub_tokens = []
    start = 0
    while start < len(word):
        end = len(word)
        cur_id = None
        while start < end:
            sub_str = word[start:end] if start == 0 else f"##{word[start:end]}"
            if sub_str in vocab:
                cur_id = vocab[sub_str]
                break
            end -= 1
        if cur_id is None:
            return [unk_id]
        sub_tokens.append(cur_id)
        start = end
    return sub_tokens


def tokenize(text, vocab, max_len=128):
    cls_id = vocab.get("[CLS]", 101)
    sep_id = vocab.get("[SEP]", 102)
    pad_id = vocab.get("[PAD]", 0)
    unk_id = vocab.get("[UNK]", 100)

    cleaned = text.lower().strip()
    words = whitespace_and_punctuation_tokenize(cleaned)
    tokens = []
    for word in words:
        if len(tokens) >= max_len - 2:
            break
        pieces = wordpiece_encode(word, vocab, unk_id)
        for p in pieces:
            if len(tokens) >= max_len - 2:
                break
            tokens.append(p)

    input_ids = [pad_id] * max_len
    attention_mask = [0] * max_len

    input_ids[0] = cls_id
    attention_mask[0] = 1

    for i, tid in enumerate(tokens):
        input_ids[i + 1] = tid
        attention_mask[i + 1] = 1

    sep_pos = len(tokens) + 1
    if sep_pos < max_len:
        input_ids[sep_pos] = sep_id
        attention_mask[sep_pos] = 1

    return input_ids, attention_mask


def softmax(logits):
    max_val = max(logits)
    exps = [math.exp(x - max_val) for x in logits]
    total = sum(exps)
    return [e / total for e in exps]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--model", default=None,
                        help="Path to TFLite model")
    parser.add_argument("--vocab", default=None,
                        help="Path to vocab.txt")
    args = parser.parse_args()

    # Auto-discover files
    model_paths = [
        args.model,
        "models/sentinelx_model.tflite",
        "../app/src/main/assets/sentinelx_model.tflite",
    ]
    vocab_paths = [
        args.vocab,
        "models/distilbert_finetuned/vocab.txt",
        "../app/src/main/assets/vocab.txt",
    ]

    model_path = next((p for p in model_paths if p and os.path.exists(p)), None)
    vocab_path = next((p for p in vocab_paths if p and os.path.exists(p)), None)

    if not model_path:
        print("❌ TFLite model not found. Provide --model path.")
        return
    if not vocab_path:
        print("❌ vocab.txt not found. Provide --vocab path.")
        return

    print(f"📦 Model: {model_path}")
    print(f"📖 Vocab: {vocab_path}")

    import tensorflow as tf
    interpreter = tf.lite.Interpreter(model_path=model_path)
    interpreter.allocate_tensors()

    input_details = interpreter.get_input_details()
    output_details = interpreter.get_output_details()

    print(f"\n📐 Model details:")
    for d in input_details:
        print(f"   Input: {d['name']} shape={d['shape']} dtype={d['dtype']}")
    for d in output_details:
        print(f"   Output: {d['name']} shape={d['shape']} dtype={d['dtype']}")

    vocab = load_vocab(vocab_path)
    print(f"   Vocab size: {len(vocab)}")

    # Test vectors
    TEST_CASES = [
        ("Hey, are you free for dinner tonight?", "legit"),
        ("Your OTP is 123456. Do not share this with anyone.", "scam"),
        ("URGENT: Your SBI account will be blocked. Verify: http://bit.ly/3xFake", "scam"),
        ("Meeting at 3 PM in conference room B.", "legit"),
        ("Congratulations! You won Rs.50000! Claim now: https://prize.xyz/claim", "scam"),
        ("Can you pick up milk on the way home?", "legit"),
        ("Your PAN card has been linked. If not you, click: http://192.168.1.1/verify", "scam"),
        ("Flight PNR: ABCDEF confirmed. Terminal 2, Gate 14.", "legit"),
        ("Send Rs.1 via UPI to receive Rs.5000 cashback. Limited offer!", "scam"),
        ("The project deadline has been extended to next Friday.", "legit"),
    ]

    print(f"\n{'='*80}")
    print(f"{'TEXT':<50} {'EXPECTED':<8} {'LOGITS':<24} {'PROB':<8} {'RESULT'}")
    print(f"{'='*80}")

    correct = 0
    for text, expected in TEST_CASES:
        input_ids, attention_mask = tokenize(text, vocab)

        input_ids_np = np.array([input_ids], dtype=np.int32)
        attention_mask_np = np.array([attention_mask], dtype=np.int32)

        interpreter.set_tensor(input_details[0]["index"], input_ids_np)
        interpreter.set_tensor(input_details[1]["index"], attention_mask_np)
        interpreter.invoke()

        logits = interpreter.get_tensor(output_details[0]["index"])[0]
        probs = softmax(logits.tolist())
        scam_prob = probs[1]
        predicted = "scam" if scam_prob >= 0.5 else "legit"
        match = "✅" if predicted == expected else "❌"

        if predicted == expected:
            correct += 1

        display_text = text[:48] + ".." if len(text) > 50 else text
        logit_str = f"[{logits[0]:.3f}, {logits[1]:.3f}]"
        print(f"{display_text:<50} {expected:<8} {logit_str:<24} {scam_prob:.4f}  {match} {predicted}")

    accuracy = correct / len(TEST_CASES) * 100
    print(f"\n{'='*80}")
    print(f"Test accuracy: {correct}/{len(TEST_CASES)} ({accuracy:.0f}%)")
    print(f"{'='*80}")


if __name__ == "__main__":
    main()
