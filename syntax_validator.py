#!/usr/bin/env python3
"""
Direct syntax validation using AST parser
"""
import ast
import os
import sys

os.chdir(r'c:\Users\prajw\AndroidStudioProjects\Minorproject')

files = [
    r'ai_training\generate_indian_synthetic.py',
    r'ai_training\prepare_dataset.py',
    r'ai_training\train_distilbert.py',
    r'ai_training\train_cnn.py',
    r'ai_training\train_url_classifier.py',
    r'ai_training\calibrate.py',
    r'ai_training\tune_ensemble.py',
    r'ai_training\tune_thresholds.py',
    r'ai_training\export_all.py'
]

print("Python Syntax Check Results")
print("=" * 80)

passed = 0
failed = 0
errors = []

for file in files:
    try:
        with open(file, 'r', encoding='utf-8') as f:
            source = f.read()
        ast.parse(source)
        print(f"✓ {file}: PASS")
        passed += 1
    except SyntaxError as e:
        print(f"✗ {file}: FAIL")
        print(f"  SyntaxError at line {e.lineno}: {e.msg}")
        print(f"  {e.text}")
        errors.append((file, f"SyntaxError at line {e.lineno}: {e.msg}"))
        failed += 1
    except Exception as e:
        print(f"✗ {file}: FAIL")
        print(f"  {type(e).__name__}: {e}")
        errors.append((file, f"{type(e).__name__}: {e}"))
        failed += 1

print("=" * 80)
print(f"Summary: {passed} PASSED, {failed} FAILED out of {len(files)} files")
print("=" * 80)

if errors:
    print("\n📋 ERROR DETAILS:")
    for file, error in errors:
        print(f"\n{file}:")
        print(f"  {error}")

sys.exit(0 if failed == 0 else 1)
