# SentinelX — Deployment & Testing Checklist

## Prerequisites
- Python 3.10+ installed (3.13 compatibility: use `torch>=2.0`)  
- Android Studio with device connected
- `vocab.txt` and `sentinelx_model.tflite` in `app/src/main/assets/`

---

## A. Training Pipeline (run from `ai_training/` folder)

```bash
# 1. Install dependencies
pip install -r requirements.txt

# 2. Prepare dataset (downloads SMS Spam Collection + synthetic augmentation)
#    Place SMSSpamCollection.tsv in datasets/ folder first (from Kaggle)
python prepare_dataset.py

# 3. Train DistilBERT (CPU, ~2-4 hours for 4 epochs)
python train.py --data data/train.csv --val data/val.csv --output models/distilbert_finetuned

# 4. Calibrate probabilities
python calibrate.py --model_dir models/distilbert_finetuned

# 5. Export to ONNX
python export_onnx.py --model models/distilbert_finetuned --out models/model.onnx

# 6. Convert to TFLite
python convert_tflite.py --onnx models/model.onnx --output models/sentinelx_model.tflite --copy_to_assets

# 7. Verify outputs
python verify_logits.py

# 8. Tune thresholds
python tune_thresholds.py
```

## B. QR Code Test Vectors

```bash
python generate_test_qrcodes.py
# Output: qrcases/*.png + qrcases/meta.json
```

## C. Build & Install Android App

```bash
cd ..  # back to project root
.\gradlew.bat installDebug
```

## D. On-Device Testing Checklist

| # | Test Case | Steps | Expected Result |
|---|-----------|-------|-----------------|
| 1 | Background toggle OFF | Settings → Scanning → Toggle OFF → Open WhatsApp with scam message | No overlay appears |
| 2 | Background toggle ON | Settings → Toggle ON → Open WhatsApp with scam message | Overlay appears with threat |
| 3 | Overlay alerts OFF | Settings → Scanning → Overlay alerts OFF → Trigger detection | No overlay, but threat logged in History |
| 4 | WARNING auto-dismiss | Trigger WARNING-level detection | Card collapses to bubble after 6s, bubble dismisses after 10s |
| 5 | DANGER persists | Trigger DANGER-level detection | Card stays until user explicitly dismisses |
| 6 | Debug Activity | Launch DebugInferenceActivity → Paste scam text → Run | Shows logits, probability, threat level matching overlay |
| 7 | Telemetry toggle | Settings → Privacy → Enable telemetry → Trigger detection | Check Firestore `detection_logs` — only hashes, no raw text |
| 8 | QR scan | Scan generated QR codes from gallery | Correct detection for malicious vs benign |
| 9 | Consistency | Compare Debug Activity output with overlay result for same text | Identical probabilities and threat levels |
| 10 | History consistency | Trigger detections → Check Dashboard and History screens | All threats appear with correct source app names |

## E. Verify No Raw Text Storage

1. In Debug Activity or Logcat: verify `messageHash` is SHA-256, not raw text
2. In Firestore `detection_logs`: verify only `messageHash`, `pkg`, `mlProbability`, `boostedProbability`, `logit0`, `logit1`, `threatLevel`, `inferenceTimeMs`, `timestamp`
3. In Room DB `scan_logs`: verify `textPreview` is truncated to 80 chars (acceptable for debugging)

## F. Kaggle Dataset Reference

- **SMS Spam Collection**: `uciml/sms-spam-collection-dataset`
  - URL: https://www.kaggle.com/datasets/uciml/sms-spam-collection-dataset
  - Download `SMSSpamCollection` file, place in `ai_training/datasets/`
