@echo off
setlocal enabledelayedexpansion

python -m py_compile "ai_training\generate_indian_synthetic.py" && echo PASS: generate_indian_synthetic.py || echo FAIL: generate_indian_synthetic.py
python -m py_compile "ai_training\prepare_dataset.py" && echo PASS: prepare_dataset.py || echo FAIL: prepare_dataset.py
python -m py_compile "ai_training\train_distilbert.py" && echo PASS: train_distilbert.py || echo FAIL: train_distilbert.py
python -m py_compile "ai_training\train_cnn.py" && echo PASS: train_cnn.py || echo FAIL: train_cnn.py
python -m py_compile "ai_training\train_url_classifier.py" && echo PASS: train_url_classifier.py || echo FAIL: train_url_classifier.py
python -m py_compile "ai_training\calibrate.py" && echo PASS: calibrate.py || echo FAIL: calibrate.py
python -m py_compile "ai_training\tune_ensemble.py" && echo PASS: tune_ensemble.py || echo FAIL: tune_ensemble.py
python -m py_compile "ai_training\tune_thresholds.py" && echo PASS: tune_thresholds.py || echo FAIL: tune_thresholds.py
python -m py_compile "ai_training\export_all.py" && echo PASS: export_all.py || echo FAIL: export_all.py
