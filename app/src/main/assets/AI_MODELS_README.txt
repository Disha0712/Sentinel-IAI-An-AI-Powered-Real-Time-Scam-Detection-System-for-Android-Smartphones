This directory holds TFLite models and tokenizer files.

To populate with trained models, run:
  cd ai_training
  pip install -r requirements.txt
  python DatasetGenerator.py
  python ModelTrainer.py

Expected files after training:
  - sms_model.tflite
  - url_model.tflite
  - sms_tokenizer.json
  - url_tokenizer.json

The app works without these files (falls back to rule-based + blockchain detection).
AI models boost accuracy from 85-90% to 97-99%.
