import tensorflow as tf
import numpy as np
from transformers import DistilBertTokenizerFast

model_path = 'ai_training/models/phase2_retrain/tflite_int32_out/model_tanh_int32_float32.tflite'
interp = tf.lite.Interpreter(model_path=model_path)
interp.allocate_tensors()

input_details = interp.get_input_details()
output_details = interp.get_output_details()

ids_idx = next(d['index'] for d in input_details if 'input_id' in d['name'].lower())
mask_idx = next(d['index'] for d in input_details if 'attention' in d['name'].lower())

tokenizer = DistilBertTokenizerFast.from_pretrained('ai_training/models/phase2_retrain/best_model')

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
    enc = tokenizer(text, max_length=128, padding='max_length', truncation=True, return_tensors='np')
    input_ids = enc['input_ids'].astype(np.int32)
    attention_mask = enc['attention_mask'].astype(np.int32)

    interp.set_tensor(ids_idx, input_ids)
    interp.set_tensor(mask_idx, attention_mask)
    interp.invoke()

    logits = interp.get_tensor(output_details[0]['index'])[0]
    exps = np.exp(logits - np.max(logits))
    probs = exps / np.sum(exps)
    print(f"{label:<20} {probs[1]:>10.4f} {logits}")

