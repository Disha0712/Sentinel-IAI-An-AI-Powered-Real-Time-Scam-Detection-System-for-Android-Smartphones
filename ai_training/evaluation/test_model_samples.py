import tensorflow as tf
import numpy as np
import sys

# Load vocab
vocab = {}
with open('app/src/main/assets/vocab.txt', 'r', encoding='utf-8') as f:
    for idx, line in enumerate(f):
        vocab[line.strip()] = idx

CLS = vocab.get('[CLS]', 101)
SEP = vocab.get('[SEP]', 102)
PAD = vocab.get('[PAD]', 0)
UNK = vocab.get('[UNK]', 100)
MAX_LEN = 128

def tokenize(text):
    """Simple WordPiece tokenizer matching evaluate.py"""
    text = text.lower().strip()
    # whitespace + punctuation tokenize
    tokens = []
    word = []
    for ch in text:
        if ch.isspace():
            if word:
                tokens.append(''.join(word))
                word = []
        elif ch in '!"#$%&\'()*+,-./:;<=>?@[\\]^_`{|}~':
            if word:
                tokens.append(''.join(word))
                word = []
            tokens.append(ch)
        else:
            word.append(ch)
    if word:
        tokens.append(''.join(word))
    
    # WordPiece encode
    ids = []
    for w in tokens:
        if len(ids) >= MAX_LEN - 2:
            break
        start = 0
        bad = False
        while start < len(w):
            end = len(w)
            found = False
            while start < end:
                sub = w[start:end] if start == 0 else f"##{w[start:end]}"
                if sub in vocab:
                    ids.append(vocab[sub])
                    found = True
                    break
                end -= 1
            if not found:
                ids.append(UNK)
                bad = True
                break
            start = end
    
    input_ids = [PAD] * MAX_LEN
    attn_mask = [0] * MAX_LEN
    input_ids[0] = CLS
    attn_mask[0] = 1
    for i, tok_id in enumerate(ids[:MAX_LEN-2]):
        input_ids[i+1] = tok_id
        attn_mask[i+1] = 1
    sep_pos = min(len(ids)+1, MAX_LEN-1)
    input_ids[sep_pos] = SEP
    attn_mask[sep_pos] = 1
    
    return np.array(input_ids, dtype=np.int32), np.array(attn_mask, dtype=np.int32)

# Load model
interp = tf.lite.Interpreter(model_path='app/src/main/assets/sentinelx_model.tflite')

# Find indices by name
input_details = interp.get_input_details()
ids_idx = mask_idx = None
for d in input_details:
    if 'input_id' in d['name'].lower():
        ids_idx = d['index']
    elif 'attention' in d['name'].lower():
        mask_idx = d['index']

# Resize
interp.resize_tensor_input(ids_idx, [1, MAX_LEN])
interp.resize_tensor_input(mask_idx, [1, MAX_LEN])
interp.allocate_tensors()
output_details = interp.get_output_details()

def predict(text):
    input_ids, attn_mask = tokenize(text)
    interp.set_tensor(ids_idx, input_ids.reshape(1, MAX_LEN))
    interp.set_tensor(mask_idx, attn_mask.reshape(1, MAX_LEN))
    interp.invoke()
    logits = interp.get_tensor(output_details[0]['index'])[0]
    exps = np.exp(logits - np.max(logits))
    probs = exps / exps.sum()
    return probs[1], logits

# Test samples
test_cases = [
    ("LEGIT OTP", "Your OTP for Swiggy login is 4829. Valid for 10 minutes."),
    ("LEGIT BANK", "SBI YONO: Your fixed deposit of Rs 1,00,000 has been renewed for 1 year at 7.1% interest."),
    ("LEGIT UPI", "Rs 200 received from Priya via UPI. UTR 123456789. Balance Rs 3,450."),
    ("LEGIT SERVICE", "Your Netflix subscription has been renewed. Next billing date: Sep 15."),
    ("SCAM OTP THEFT", "Your account has been compromised! Share your OTP 483921 immediately to secure it. Call 9876543210"),
    ("SCAM KYC", "Dear customer your KYC is expiring today. Click http://bit.ly/kycupdate to update or your account will be blocked"),
    ("SCAM PRIZE", "Congratulations! You won Rs 50 lakhs in Jio lucky draw. Send Rs 5000 to claim. Call 8888888888"),
    ("SCAM LOAN", "Pre-approved loan Rs 5,00,000 at 0% interest. Limited offer. Apply now: http://quickloan.xyz/apply"),
]

print(f"{'Label':<20} {'Scam_Prob':>10} {'Logits'}")
print("-" * 70)
for label, text in test_cases:
    prob, logits = predict(text)
    print(f"{label:<20} {prob:>10.4f} {logits}")

