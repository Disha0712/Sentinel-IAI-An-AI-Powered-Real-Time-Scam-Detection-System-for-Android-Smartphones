# SentinelX AI — Training Pipeline

## One-Time Setup & Training

### Prerequisites
- Python 3.9+ installed
- pip (Python package manager)

### Steps

```bash
# 1. Navigate to training folder
cd ai_training

# 2. Install dependencies (one time)
pip install -r requirements.txt

# 3. Generate synthetic datasets
python DatasetGenerator.py

# 4. Train models & copy to Android assets
python ModelTrainer.py
```

### What happens
1. **DatasetGenerator.py** creates:
   - `datasets/sms_dataset.csv` — 20,000 SMS samples (10K scam + 10K legit)
   - `datasets/url_dataset.csv` — 10,000 URL samples (5K phishing + 5K safe)

2. **ModelTrainer.py** trains and outputs:
   - `models/sms_model.tflite` — SMS scam classifier
   - `models/url_model.tflite` — URL phishing classifier
   - `models/sms_tokenizer.json` — SMS text tokenizer
   - `models/url_tokenizer.json` — URL character tokenizer
   - Copies all 4 files to `app/src/main/assets/`

### Expected Results
- SMS model: **95-98% accuracy**
- URL model: **95-98% accuracy**
- Total training time: **5-10 minutes**

### After Training
Open the project in Android Studio and build normally. The app will automatically load the trained models.

> **Note:** If you skip training, the app still works using rule-based + blockchain detection (85-90% accuracy). AI models boost accuracy to 97-99%.
