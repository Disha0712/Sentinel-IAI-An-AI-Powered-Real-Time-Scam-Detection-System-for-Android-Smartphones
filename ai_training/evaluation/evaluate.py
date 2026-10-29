"""
evaluate.py
───────────
Phase 1 Evaluation Harness for Sentinel-IAI / NeuroHawk.

Evaluates the on-device TFLite model against the curated test set.
Also simulates the full UTE ensemble (structural rules + behavioral
signals + URL analysis) to provide end-to-end baseline metrics.

Usage:
  python ai_training/evaluation/evaluate.py                # dev eval (validation set)
  python ai_training/evaluation/evaluate.py --final-eval   # LOCKED final eval (test_final, append-only)

Results are written to ai_training/evaluation/results/ and tagged with
git commit, dataset version, model version, config version, and timestamp.

WARNING: test_final/ is READ-ONLY to all tuning scripts.
         Final evaluation only runs via --final-eval.
         Results are append-only — never overwrite.
"""

import argparse
import csv
import json
import math
import os
import re
import sys
import time
import hashlib
import subprocess
from collections import Counter
from datetime import datetime, timezone
from pathlib import Path

import numpy as np

# ── TFLite interpreter ───────────────────────────────────────────────────────
try:
    import tensorflow as tf
    TFLiteInterpreter = tf.lite.Interpreter
    print("Using tensorflow.lite.Interpreter")
except ImportError:
    try:
        import tflite_runtime.interpreter as tflite
        TFLiteInterpreter = tflite.Interpreter
        print("Using tflite_runtime.interpreter")
    except ImportError:
        print("ERROR: Neither tensorflow nor tflite_runtime found.")
        print("Install one: pip install tensorflow-cpu  OR  pip install tflite-runtime")
        sys.exit(1)

from sklearn.metrics import (
    accuracy_score, precision_score, recall_score, f1_score,
    roc_auc_score, average_precision_score, confusion_matrix,
    brier_score_loss, precision_recall_curve, roc_curve
)

# ── Paths ──────────────────────────────────────────────────────────────────────
PROJECT_ROOT = Path(__file__).resolve().parent.parent.parent
ASSETS_DIR = PROJECT_ROOT / "app" / "src" / "main" / "assets"
MODEL_PATH = ASSETS_DIR / "sentinelx_model.tflite"
VOCAB_PATH = ASSETS_DIR / "vocab.txt"
TEST_FINAL_DIR = Path(__file__).resolve().parent / "test_final"
RESULTS_DIR = Path(__file__).resolve().parent / "results"

RESULTS_DIR.mkdir(exist_ok=True)


# ═══════════════════════════════════════════════════════════════════════════════
# SECTION 1: WordPiece Tokenizer (mirrors Kotlin WordPieceTokenizer.kt)
# ═══════════════════════════════════════════════════════════════════════════════

class WordPieceTokenizer:
    """Python mirror of the Kotlin WordPieceTokenizer."""

    def __init__(self, vocab_path: str, max_len: int = 128):
        self.max_len = max_len
        self.vocab = {}
        with open(vocab_path, "r", encoding="utf-8") as f:
            for idx, line in enumerate(f):
                self.vocab[line.strip()] = idx
        self.cls_id = self.vocab.get("[CLS]", 101)
        self.sep_id = self.vocab.get("[SEP]", 102)
        self.pad_id = self.vocab.get("[PAD]", 0)
        self.unk_id = self.vocab.get("[UNK]", 100)

    def tokenize(self, text: str):
        cleaned = text.lower().strip()
        words = self._whitespace_and_punctuation_tokenize(cleaned)
        tokens = []
        for word in words:
            if len(tokens) >= self.max_len - 2:
                break
            pieces = self._wordpiece_encode(word)
            for piece in pieces:
                if len(tokens) >= self.max_len - 2:
                    break
                tokens.append(piece)

        input_ids = [self.pad_id] * self.max_len
        attention_mask = [0] * self.max_len

        input_ids[0] = self.cls_id
        attention_mask[0] = 1

        for i, tok_id in enumerate(tokens):
            input_ids[i + 1] = tok_id
            attention_mask[i + 1] = 1

        sep_pos = len(tokens) + 1
        if sep_pos < self.max_len:
            input_ids[sep_pos] = self.sep_id
            attention_mask[sep_pos] = 1

        return np.array(input_ids, dtype=np.int32), np.array(attention_mask, dtype=np.int32)

    def _whitespace_and_punctuation_tokenize(self, text: str):
        result = []
        sb = []
        for ch in text:
            if ch.isspace():
                if sb:
                    result.append("".join(sb))
                    sb.clear()
            elif self._is_punctuation(ch):
                if sb:
                    result.append("".join(sb))
                    sb.clear()
                result.append(ch)
            else:
                sb.append(ch)
        if sb:
            result.append("".join(sb))
        return result

    @staticmethod
    def _is_punctuation(ch: str) -> bool:
        cp = ord(ch)
        if cp in range(33, 48) or cp in range(58, 65) or cp in range(91, 97) or cp in range(123, 127):
            return True
        import unicodedata
        cat = unicodedata.category(ch)
        return cat.startswith("P")

    def _wordpiece_encode(self, word: str):
        if len(word) > 200:
            return [self.unk_id]
        sub_tokens = []
        start = 0
        is_bad = False

        while start < len(word):
            end = len(word)
            cur_id = -1
            while start < end:
                sub_str = word[start:end] if start == 0 else f"##{word[start:end]}"
                token_id = self.vocab.get(sub_str)
                if token_id is not None:
                    cur_id = token_id
                    break
                end -= 1
            if cur_id == -1:
                is_bad = True
                break
            sub_tokens.append(cur_id)
            start = end

        return [self.unk_id] if is_bad else sub_tokens


# ═══════════════════════════════════════════════════════════════════════════════
# SECTION 2: TFLite Model Inference
# ═══════════════════════════════════════════════════════════════════════════════

class TFLiteModel:
    """Loads and runs the sentinelx TFLite model."""

    def __init__(self, model_path: str, seq_len: int = 128):
        self.seq_len = seq_len
        self.interpreter = TFLiteInterpreter(model_path=model_path)

        # Identify input indices by name — order in the model may differ
        self.input_details = self.interpreter.get_input_details()
        self.output_details = self.interpreter.get_output_details()

        self.input_ids_idx = None
        self.attention_mask_idx = None
        for detail in self.input_details:
            name_lower = detail['name'].lower()
            if 'input_id' in name_lower:
                self.input_ids_idx = detail['index']
            elif 'attention_mask' in name_lower or 'attn' in name_lower:
                self.attention_mask_idx = detail['index']

        # Fallback: if name matching failed, assume index 1=input_ids, 0=attention_mask
        # (matches the observed order in this model)
        if self.input_ids_idx is None:
            self.input_ids_idx = self.input_details[1]['index'] if len(self.input_details) > 1 else self.input_details[0]['index']
        if self.attention_mask_idx is None:
            self.attention_mask_idx = self.input_details[0]['index']

        # Resize dynamic input tensors from [1,1] to [1, seq_len]
        self.interpreter.resize_tensor_input(self.input_ids_idx, [1, seq_len])
        self.interpreter.resize_tensor_input(self.attention_mask_idx, [1, seq_len])
        self.interpreter.allocate_tensors()

        # Re-fetch details after resize
        self.input_details = self.interpreter.get_input_details()
        self.output_details = self.interpreter.get_output_details()

        print(f"  Model loaded: {model_path}")
        print(f"  Inputs (after resize): {[(d['name'], d['shape'].tolist(), d['dtype']) for d in self.input_details]}")
        print(f"  Outputs: {[(d['name'], d['shape'].tolist(), d['dtype']) for d in self.output_details]}")

    def predict(self, input_ids: np.ndarray, attention_mask: np.ndarray) -> float:
        """Returns scam probability (0.0–1.0)."""
        input_ids_tensor = input_ids.reshape(1, self.seq_len).astype(np.int32)
        attention_mask_tensor = attention_mask.reshape(1, self.seq_len).astype(np.int32)

        self.interpreter.set_tensor(self.input_ids_idx, input_ids_tensor)
        self.interpreter.set_tensor(self.attention_mask_idx, attention_mask_tensor)
        self.interpreter.invoke()

        logits = self.interpreter.get_tensor(self.output_details[0]['index'])[0]
        probs = self._softmax(logits)
        return float(probs[1])  # scam probability

    @staticmethod
    def _softmax(logits):
        max_val = np.max(logits)
        exps = np.exp(logits - max_val)
        return exps / np.sum(exps)


# ═══════════════════════════════════════════════════════════════════════════════
# SECTION 3: Python Simulation of UTE Heuristic Signals
# (mirrors StructuralRuleEngine, BehavioralSignalAnalyzer, UrlStructureAnalyzer)
# ═══════════════════════════════════════════════════════════════════════════════

# ── Structural Rules (mirrors Kotlin StructuralRuleEngine) ─────────────────

def evaluate_structural_rules(text: str) -> tuple:
    """Returns (score, matched_rules) mirroring StructuralRuleEngine.evaluate()."""
    lower = text.lower()
    rules = []
    max_score = 0.0

    # Rule 1: OTP_THEFT — mirrors Kotlin StructuralRuleEngine.checkOtpTheft()
    otp_words = any(w in lower for w in ["otp", "one time password", "passcode", "mpin", "pin code", "verification code"])
    if otp_words:
        # Legitimacy phrases — genuine OTP delivery messages
        legitimacy = any(w in lower for w in [
            "never share", "do not share", "don't share", "do not disclose",
            "don't disclose", "bank never asks", "never ask for otp",
            "not share", "valid for", "generated for", "one-time",
            "this otp is", "your otp is", "otp is valid"])
        # External request — someone asking YOU to give them the OTP
        external_request = any(w in lower for w in [
            "share your otp", "share the otp", "send your otp", "send the otp",
            "provide your otp", "provide the otp", "give your otp", "give the otp",
            "tell your otp", "tell the otp", "forward your otp", "enter your otp on",
            "enter otp on", "submit your otp", "submit otp", "customer care",
            "agent", "executive", "our team", "helpline", "support team"])
        urgency = any(w in lower for w in ["urgent", "immediately", "turant", "abhi", "jaldi", "now", "expire", "quickly", "hurry"])
        ambiguous_action = any(w in lower for w in ["enter", "submit", "confirm", "verify", "type", "input"])

        if external_request and urgency:
            rules.append(("OTP_THEFT", 0.95))
            max_score = max(max_score, 0.95)
        elif external_request:
            rules.append(("OTP_THEFT", 0.93))
            max_score = max(max_score, 0.93)
        elif legitimacy and not external_request:
            pass  # Legitimate OTP delivery — NOT a theft attempt
        elif urgency and not legitimacy:
            rules.append(("OTP_THEFT", 0.72))
            max_score = max(max_score, 0.72)
        elif ambiguous_action and not legitimacy:
            rules.append(("OTP_THEFT", 0.55))
            max_score = max(max_score, 0.55)
        # else: OTP alone with no threat context — not flagged

    # Rule 2: UPI_FRAUD — mirrors Kotlin checkUpiFraud()
    upi_apps = any(w in lower for w in ["phonepe", "google pay", "gpay", "paytm", "bhim", "upi"])
    if upi_apps:
        has_problem = any(w in lower for w in ["blocked", "suspended", "failed", "hold", "freeze",
                                                "deactivated", "issue", "pending", "reversed",
                                                "declined", "unauthorized", "limit exceeded"])
        has_resolve = any(w in lower for w in ["verify", "update", "click", "link", "tap", "resolve",
                                                "reactivate", "confirm", "call", "contact", "customer care"])
        has_collect = any(w in lower for w in ["collect request", "request money", "pay now", "accept"])
        has_account = any(w in lower for w in ["account", "wallet", "transaction", "transfer", "balance",
                                                "payment", "money", "amount", "refund", "cashback"])
        # Legitimacy signals: completed transactions, confirmations
        is_legit_notification = any(w in lower for w in [
            "credited", "debited", "received", "sent to", "sent from",
            "recharge", "recharged", "renewed", "done", "successful",
            "completed", "paid", "plan activated", "kyc is verified"])
        if is_legit_notification and not has_problem:
            pass  # Legitimate UPI notification
        elif has_problem and has_resolve and has_account:
            rules.append(("UPI_FRAUD", 0.92))
            max_score = max(max_score, 0.92)
        elif has_problem or has_resolve:
            rules.append(("UPI_FRAUD", 0.90))
            max_score = max(max_score, 0.90)
        elif has_collect:
            rules.append(("UPI_FRAUD", 0.88))
            max_score = max(max_score, 0.88)

    # Rule 3: KYC_SCAM — mirrors Kotlin checkKycScam()
    kyc_words = any(w in lower for w in ["kyc", "aadhaar", "aadhar", "pan card", "pan link", "ekyc"])
    deadline = any(w in lower for w in ["expire", "expir", "suspend", "block", "deactivate",
                                         "close", "terminate", "deadline", "last date",
                                         "24 hour", "48 hour", "today", "freeze"])
    # Legitimacy: completed KYC
    kyc_legit = any(w in lower for w in ["kyc is verified", "kyc verified", "kyc complete",
                                          "kyc updated", "kyc successful", "verified until"])
    if kyc_words and deadline and not kyc_legit:
        score = 0.88
        rules.append(("KYC_SCAM", score))
        max_score = max(max_score, score)

    # Rule 4: PRIZE_FRAUD
    prize_words = any(w in lower for w in ["won", "winner", "congratulations", "selected", "lucky draw", "prize", "lottery"])
    amount_present = bool(re.search(r'₹[\s]?[\d,]+|rs\.?\s?[\d,]+|\d+\s*lakh|\d+\s*crore', lower))
    claim_action = any(w in lower for w in ["claim", "collect", "register", "fee", "activate"])
    if prize_words and (amount_present or claim_action):
        score = 0.88 if amount_present else 0.82
        rules.append(("PRIZE_FRAUD", score))
        max_score = max(max_score, score)

    # Rule 5: FAKE_JOB
    job_words = any(w in lower for w in ["work from home", "typing job", "data entry job", "earn daily", "earn monthly", "earn ₹", "earn rs"])
    easy_money = any(w in lower for w in ["no experience", "simple work", "easy money", "guaranteed income", "daily earning", "₹50,000", "₹25,000"])
    if job_words or (easy_money and any(w in lower for w in ["whatsapp", "telegram", "t.me", "wa.me"])):
        score = 0.80
        rules.append(("FAKE_JOB", score))
        max_score = max(max_score, score)

    # Rule 6: PHISHING_LINK
    urls = re.findall(r'https?://[^\s]+', text, re.IGNORECASE)
    trusted = ["google.com", "sbi.co.in", "onlinesbi.sbi", "onlinesbi.com", "hdfcbank.com",
               "icicibank.com", "axisbank.com", "paytm.com", "phonepe.com", "pay.google.com",
               "amazon.in", "amazon.com", "flipkart.com", "gov.in", "rbi.org.in",
               "netflix.com", "airtel.in", "cibil.com", "amfiindia.com", "zomato.com",
               "swiggy.com", "infosys.com", "coinbase.com", "hdfc.com", "kotak.com",
               "whatsapp.com", "v.whatsapp.com", "pmkisan.gov.in", "irctc.co.in", "sbi.bank.in"]
    suspicious_tlds = [".xyz", ".top", ".tk", ".ml", ".ga", ".cf", ".gq", ".buzz", ".click", ".work"]
    for url in urls:
        try:
            from urllib.parse import urlparse
            parsed = urlparse(url)
            host = parsed.hostname or ""
            is_trusted = any(host.endswith(t) for t in trusted)
            has_suspicious_tld = any(host.endswith(t) for t in suspicious_tlds)
            is_ip = bool(re.match(r'^\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3}$', host))
            phishing_context = any(w in lower for w in ["login", "verify", "confirm", "update", "secure", "account"])
            if not is_trusted and (has_suspicious_tld or is_ip) and phishing_context:
                score = 0.75
                rules.append(("PHISHING_LINK", score))
                max_score = max(max_score, score)
        except Exception:
            pass

    # Rule 7: LOAN_SCAM
    loan_words = any(w in lower for w in ["loan", "credit", "pre-approved", "pre approved"])
    no_docs = any(w in lower for w in ["no document", "no paperwork", "guaranteed", "instant approval"])
    fee = any(w in lower for w in ["processing fee", "registration fee", "₹999", "₹499", "₹500"])
    if loan_words and (no_docs or fee):
        score = 0.82
        rules.append(("LOAN_SCAM", score))
        max_score = max(max_score, score)

    # Rule 8: QR_SCAM
    qr_mention = any(w in lower for w in ["qr code", "qr", "scan"])
    receive_deception = any(w in lower for w in ["receive money", "receive ₹", "receive rs", "get ₹", "get rs", "cashback"])
    if qr_mention and receive_deception:
        score = 0.90
        rules.append(("QR_SCAM", score))
        max_score = max(max_score, score)

    return max_score, rules


def compute_behavioral_score(text: str) -> float:
    """Mirrors BehavioralSignalAnalyzer.compute()."""
    score = 0.0
    lower = text.lower()

    # ALL CAPS
    caps_words = len(re.findall(r'\b[A-Z]{5,}\b', text))
    if caps_words >= 3:
        score += 0.30

    # Exclamation marks
    if text.count('!') > 5:
        score += 0.25

    # Urgency phrases
    urgency = ["urgent", "immediately", "right now", "hurry", "quick", "asap",
               "right away", "don't delay", "last chance", "time running out",
               "expire", "deadline", "within 24 hours", "act now", "limited time",
               "today only", "turant", "abhi", "jaldi", "fauran", "tatkal",
               "last warning", "final notice", "immediate action", "without delay"]
    urgency_count = sum(1 for u in urgency if u in lower)
    score += min(urgency_count * 0.10, 0.40)

    # Impersonation
    impersonation = ["dear customer", "dear user", "dear account holder",
                     "reserve bank", "customer care", "helpline",
                     "from trai", "from rbi", "government of india"]
    imp_count = sum(1 for i in impersonation if i in lower)
    score += min(imp_count * 0.10, 0.30)

    # Fear/threat
    fear = ["legal action", "arrest", "police", "fir", "court", "jail",
            "disconnected", "blocked permanently", "account freeze"]
    fear_count = sum(1 for f in fear if f in lower)
    if fear_count > 0:
        score += 0.25

    return min(score, 1.0)


def compute_url_score(text: str) -> float:
    """Mirrors UrlStructureAnalyzer.compute()."""
    urls = re.findall(r'https?://[^\s]+', text, re.IGNORECASE)
    if not urls:
        return 0.0

    trusted = ["google.com", "sbi.co.in", "onlinesbi.sbi", "onlinesbi.com", "hdfcbank.com",
               "icicibank.com", "axisbank.com", "paytm.com", "phonepe.com", "pay.google.com",
               "amazon.in", "amazon.com", "flipkart.com", "gov.in", "rbi.org.in",
               "netflix.com", "airtel.in", "cibil.com", "amfiindia.com", "zomato.com",
               "swiggy.com", "infosys.com", "coinbase.com", "hdfc.com", "kotak.com",
               "whatsapp.com", "v.whatsapp.com", "pmkisan.gov.in", "irctc.co.in", "sbi.bank.in"]
    shorteners = ["bit.ly", "tinyurl.com", "goo.gl", "t.co", "ow.ly", "is.gd", "buff.ly",
                  "short.link", "shorturl.at", "rb.gy"]
    suspicious_tlds = [".xyz", ".top", ".tk", ".ml", ".ga", ".cf", ".gq", ".buzz", ".click",
                       ".work", ".date", ".racing", ".review", ".stream", ".zip"]

    max_url_score = 0.0
    for url in urls:
        try:
            from urllib.parse import urlparse
            parsed = urlparse(url)
            host = parsed.hostname or ""
            path = parsed.path or ""

            if any(host.endswith(t) for t in trusted):
                max_url_score = max(max_url_score, 0.02)
                continue

            url_score = 0.0
            if re.match(r'^\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3}$', host):
                url_score += 0.50
            if any(host.endswith(s) or host == s for s in shorteners):
                url_score += 0.40
            if any(host.endswith(t) for t in suspicious_tlds):
                url_score += 0.30
            if sum(1 for c in host if c.isdigit()) > 4:
                url_score += 0.20
            path_keywords = ["login", "verify", "account", "secure", "update", "confirm", "bank", "signin"]
            if any(kw in path.lower() for kw in path_keywords):
                url_score += 0.20
            if len(path) > 30:
                url_score += 0.10

            max_url_score = max(max_url_score, min(url_score, 1.0))
        except Exception:
            max_url_score = max(max_url_score, 0.3)

    return max_url_score


def compute_ensemble(ml_score: float, text: str) -> dict:
    """Simulates UnifiedThreatEngine ensemble fusion."""
    # Weights (from UTE code)
    W_ML = 0.45
    W_URL = 0.20
    W_BEH = 0.15
    W_STR = 0.20

    THRESHOLD_DANGER = 0.65
    THRESHOLD_WARNING = 0.30
    STRUCTURAL_OVERRIDE_THRESHOLD = 0.80
    STRUCTURAL_OVERRIDE_FLOOR = 0.55

    url_score = compute_url_score(text)
    beh_score = compute_behavioral_score(text)
    str_score, str_rules = evaluate_structural_rules(text)

    raw = (W_ML * ml_score + W_URL * url_score + W_BEH * beh_score + W_STR * str_score)
    raw = max(0.0, min(1.0, raw))

    # Structural override
    if str_score >= STRUCTURAL_OVERRIDE_THRESHOLD and raw < STRUCTURAL_OVERRIDE_FLOOR:
        raw = max(raw, STRUCTURAL_OVERRIDE_FLOOR + (str_score - STRUCTURAL_OVERRIDE_THRESHOLD) * 0.3)
        raw = min(raw, 1.0)

    # Convergence bonus
    active = sum([
        ml_score >= 0.3,
        url_score >= 0.3,
        beh_score >= 0.3,
        str_score >= 0.5,
    ])
    if active >= 3:
        raw = min(raw + 0.10, 1.0)
    elif active >= 2 and raw >= 0.25:
        raw = min(raw + 0.05, 1.0)

    if raw >= THRESHOLD_DANGER:
        level = "DANGER"
    elif raw >= THRESHOLD_WARNING:
        level = "WARNING"
    else:
        level = "SAFE"

    return {
        "final_score": round(raw, 4),
        "ml_score": round(ml_score, 4),
        "url_score": round(url_score, 4),
        "behavior_score": round(beh_score, 4),
        "structural_score": round(str_score, 4),
        "structural_rules": [r[0] for r in str_rules],
        "level": level,
    }


# ═══════════════════════════════════════════════════════════════════════════════
# SECTION 4: Metrics Computation
# ═══════════════════════════════════════════════════════════════════════════════

def expected_calibration_error(y_true, y_prob, n_bins=10):
    """Compute Expected Calibration Error (ECE)."""
    bin_boundaries = np.linspace(0, 1, n_bins + 1)
    ece = 0.0
    for i in range(n_bins):
        mask = (y_prob >= bin_boundaries[i]) & (y_prob < bin_boundaries[i + 1])
        if mask.sum() == 0:
            continue
        bin_acc = y_true[mask].mean()
        bin_conf = y_prob[mask].mean()
        ece += mask.sum() * abs(bin_acc - bin_conf)
    return ece / len(y_true)


def compute_all_metrics(y_true, y_prob, latencies_ms, prefix=""):
    """Compute all Phase 1 metrics."""
    y_pred = (y_prob >= 0.5).astype(int)

    metrics = {
        f"{prefix}accuracy": round(accuracy_score(y_true, y_pred), 4),
        f"{prefix}precision": round(precision_score(y_true, y_pred, zero_division=0), 4),
        f"{prefix}recall": round(recall_score(y_true, y_pred, zero_division=0), 4),
        f"{prefix}f1": round(f1_score(y_true, y_pred, zero_division=0), 4),
    }

    # AUC metrics (need both classes present)
    if len(set(y_true)) == 2:
        metrics[f"{prefix}roc_auc"] = round(roc_auc_score(y_true, y_prob), 4)
        metrics[f"{prefix}pr_auc"] = round(average_precision_score(y_true, y_prob), 4)
    else:
        metrics[f"{prefix}roc_auc"] = None
        metrics[f"{prefix}pr_auc"] = None

    # Error rates
    cm = confusion_matrix(y_true, y_pred, labels=[0, 1])
    tn, fp, fn, tp = cm.ravel()
    metrics[f"{prefix}fpr"] = round(fp / (fp + tn) if (fp + tn) > 0 else 0, 4)
    metrics[f"{prefix}fnr"] = round(fn / (fn + tp) if (fn + tp) > 0 else 0, 4)
    metrics[f"{prefix}tp"] = int(tp)
    metrics[f"{prefix}fp"] = int(fp)
    metrics[f"{prefix}tn"] = int(tn)
    metrics[f"{prefix}fn"] = int(fn)

    # Calibration
    metrics[f"{prefix}ece"] = round(expected_calibration_error(y_true, y_prob), 4)
    metrics[f"{prefix}brier_score"] = round(brier_score_loss(y_true, y_prob), 4)

    # Latency
    if latencies_ms:
        arr = np.array(latencies_ms)
        metrics[f"{prefix}latency_p50_ms"] = round(float(np.percentile(arr, 50)), 2)
        metrics[f"{prefix}latency_p95_ms"] = round(float(np.percentile(arr, 95)), 2)
        metrics[f"{prefix}latency_max_ms"] = round(float(np.max(arr)), 2)
        metrics[f"{prefix}latency_mean_ms"] = round(float(np.mean(arr)), 2)

    return metrics


# ═══════════════════════════════════════════════════════════════════════════════
# SECTION 5: Main Evaluation Loop
# ═══════════════════════════════════════════════════════════════════════════════

def load_test_data(csv_path: str):
    """Load test CSV: text, label, category, notes."""
    rows = []
    with open(csv_path, "r", encoding="utf-8") as f:
        reader = csv.DictReader(f)
        for row in reader:
            rows.append({
                "text": row["text"],
                "label": int(row["label"]),
                "category": row.get("category", ""),
                "notes": row.get("notes", ""),
            })
    return rows


def get_git_commit():
    """Get current git commit hash, or 'unknown'."""
    try:
        result = subprocess.run(
            ["git", "rev-parse", "--short", "HEAD"],
            capture_output=True, text=True, cwd=str(PROJECT_ROOT)
        )
        return result.stdout.strip() if result.returncode == 0 else "unknown"
    except Exception:
        return "unknown"


def get_model_hash(model_path: str) -> str:
    """SHA-256 of the first 1MB of the model file (for versioning)."""
    h = hashlib.sha256()
    with open(model_path, "rb") as f:
        h.update(f.read(1024 * 1024))  # first 1MB
    return h.hexdigest()[:12]


def main():
    parser = argparse.ArgumentParser(description="Sentinel-IAI / NeuroHawk Evaluation Harness")
    parser.add_argument("--final-eval", action="store_true",
                        help="Run locked final evaluation on test_final/ (append-only results)")
    parser.add_argument("--test-csv", type=str, default=None,
                        help="Custom test CSV path (overrides default)")
    parser.add_argument("--verbose", action="store_true",
                        help="Print per-sample results")
    args = parser.parse_args()

    # ── Determine test set ─────────────────────────────────────────────────
    if args.test_csv:
        test_csv = Path(args.test_csv)
    elif args.final_eval:
        test_csv = TEST_FINAL_DIR / "test_messages.csv"
    else:
        test_csv = TEST_FINAL_DIR / "test_messages.csv"  # dev mode uses same for now

    if not test_csv.exists():
        print(f"ERROR: Test CSV not found: {test_csv}")
        sys.exit(1)

    print(f"\n{'='*70}")
    print(f"  Sentinel-IAI / NeuroHawk Evaluation Harness")
    print(f"  Mode: {'FINAL EVAL (locked)' if args.final_eval else 'Development'}")
    print(f"  Test set: {test_csv}")
    print(f"{'='*70}\n")

    # ── Load model + tokenizer ─────────────────────────────────────────────
    if not MODEL_PATH.exists():
        print(f"ERROR: Model not found: {MODEL_PATH}")
        sys.exit(1)
    if not VOCAB_PATH.exists():
        print(f"ERROR: Vocab not found: {VOCAB_PATH}")
        sys.exit(1)

    print("Loading model and tokenizer...")
    tokenizer = WordPieceTokenizer(str(VOCAB_PATH))
    model = TFLiteModel(str(MODEL_PATH))
    model_hash = get_model_hash(str(MODEL_PATH))
    print(f"  Vocab size: {len(tokenizer.vocab)}")
    print(f"  Model hash: {model_hash}")

    # ── Load test data ─────────────────────────────────────────────────────
    test_data = load_test_data(str(test_csv))
    print(f"\n  Test samples: {len(test_data)}")
    label_dist = Counter(r["label"] for r in test_data)
    print(f"  Label distribution: scam={label_dist.get(1, 0)}, legitimate={label_dist.get(0, 0)}")

    # ── Run inference ──────────────────────────────────────────────────────
    print(f"\nRunning inference on {len(test_data)} samples...\n")

    y_true = []
    ml_probs = []
    ensemble_probs = []
    ml_latencies = []
    ensemble_latencies = []
    per_sample = []

    for i, sample in enumerate(test_data):
        text = sample["text"]
        label = sample["label"]

        # ML model inference
        t0 = time.perf_counter()
        input_ids, attention_mask = tokenizer.tokenize(text)
        ml_prob = model.predict(input_ids, attention_mask)
        ml_time = (time.perf_counter() - t0) * 1000

        # Full ensemble simulation
        t1 = time.perf_counter()
        ensemble_result = compute_ensemble(ml_prob, text)
        ensemble_time = ml_time + (time.perf_counter() - t1) * 1000

        y_true.append(label)
        ml_probs.append(ml_prob)
        ensemble_probs.append(ensemble_result["final_score"])
        ml_latencies.append(ml_time)
        ensemble_latencies.append(ensemble_time)

        # Per-sample record
        record = {
            "idx": i,
            "text_preview": text[:80],
            "label": label,
            "ml_prob": round(ml_prob, 4),
            "ensemble_score": ensemble_result["final_score"],
            "level": ensemble_result["level"],
            "structural_rules": ensemble_result["structural_rules"],
            "category": sample["category"],
        }
        per_sample.append(record)

        # Determine correctness
        ml_pred = 1 if ml_prob >= 0.5 else 0
        ens_pred = 1 if ensemble_result["final_score"] >= 0.30 else 0  # WARNING+ = flagged
        correct_ml = "[OK]" if ml_pred == label else "[ERR]"
        correct_ens = "[OK]" if ens_pred == label else "[ERR]"

        if args.verbose or ml_pred != label or ens_pred != label:
            status = "OK" if (ml_pred == label and ens_pred == label) else "MISMATCH"
            print(f"  [{i:3d}] {status:8s}  ML={ml_prob:.3f}{correct_ml}  ENS={ensemble_result['final_score']:.3f}{correct_ens}  "
                  f"label={label}  {ensemble_result['level']:7s}  {sample['category']:20s}  "
                  f"{text[:60].encode('ascii', 'replace').decode()}...")

    # ── Compute metrics ────────────────────────────────────────────────────
    y_true_np = np.array(y_true)
    ml_probs_np = np.array(ml_probs)
    ensemble_probs_np = np.array(ensemble_probs)

    print(f"\n{'='*70}")
    print(f"  RESULTS")
    print(f"{'='*70}\n")

    # ML-only metrics (threshold 0.5)
    ml_metrics = compute_all_metrics(y_true_np, ml_probs_np, ml_latencies, prefix="ml_")
    print("── ML Model Only (threshold=0.5) ──")
    for k, v in ml_metrics.items():
        print(f"  {k:30s}: {v}")

    # Ensemble metrics (threshold 0.30 for WARNING+ = flagged)
    # For ensemble, we use 0.30 as the "positive" threshold (WARNING or DANGER)
    ensemble_binary = (ensemble_probs_np >= 0.30).astype(int)
    ens_metrics = {
        "ens_accuracy": round(accuracy_score(y_true_np, ensemble_binary), 4),
        "ens_precision": round(precision_score(y_true_np, ensemble_binary, zero_division=0), 4),
        "ens_recall": round(recall_score(y_true_np, ensemble_binary, zero_division=0), 4),
        "ens_f1": round(f1_score(y_true_np, ensemble_binary, zero_division=0), 4),
    }
    if len(set(y_true_np)) == 2:
        ens_metrics["ens_roc_auc"] = round(roc_auc_score(y_true_np, ensemble_probs_np), 4)
        ens_metrics["ens_pr_auc"] = round(average_precision_score(y_true_np, ensemble_probs_np), 4)

    cm = confusion_matrix(y_true_np, ensemble_binary, labels=[0, 1])
    tn, fp, fn, tp = cm.ravel()
    ens_metrics["ens_fpr"] = round(fp / (fp + tn) if (fp + tn) > 0 else 0, 4)
    ens_metrics["ens_fnr"] = round(fn / (fn + tp) if (fn + tp) > 0 else 0, 4)
    ens_metrics["ens_tp"] = int(tp)
    ens_metrics["ens_fp"] = int(fp)
    ens_metrics["ens_tn"] = int(tn)
    ens_metrics["ens_fn"] = int(fn)
    ens_metrics["ens_ece"] = round(expected_calibration_error(y_true_np, ensemble_probs_np), 4)
    ens_metrics["ens_brier_score"] = round(brier_score_loss(y_true_np, ensemble_probs_np), 4)

    latency_arr = np.array(ensemble_latencies)
    ens_metrics["ens_latency_p50_ms"] = round(float(np.percentile(latency_arr, 50)), 2)
    ens_metrics["ens_latency_p95_ms"] = round(float(np.percentile(latency_arr, 95)), 2)
    ens_metrics["ens_latency_max_ms"] = round(float(np.max(latency_arr)), 2)

    print("\n── Full Ensemble (threshold=0.30 = WARNING+) ──")
    for k, v in ens_metrics.items():
        print(f"  {k:30s}: {v}")

    # ── Category breakdown ─────────────────────────────────────────────────
    print("\n── Per-Category Breakdown ──")
    categories = set(s["category"] for s in per_sample)
    for cat in sorted(categories):
        cat_samples = [s for s in per_sample if s["category"] == cat]
        cat_labels = [s["label"] for s in cat_samples]
        cat_ens = [s["ensemble_score"] for s in cat_samples]
        cat_pred = [1 if e >= 0.30 else 0 for e in cat_ens]
        correct = sum(1 for l, p in zip(cat_labels, cat_pred) if l == p)
        print(f"  {cat:25s}: {correct}/{len(cat_samples)} correct "
              f"(avg_score={np.mean(cat_ens):.3f}, labels={Counter(cat_labels)})")

    # ── Error analysis ─────────────────────────────────────────────────────
    print("\n── Errors (False Positives & False Negatives) ──")
    for s in per_sample:
        ens_pred = 1 if s["ensemble_score"] >= 0.30 else 0
        if ens_pred != s["label"]:
            error_type = "FP" if ens_pred == 1 else "FN"
            print(f"  {error_type}: ml={s['ml_prob']:.3f} ens={s['ensemble_score']:.3f} "
                  f"cat={s['category']:20s} {s['text_preview'][:70]}")

    # ── Build result record ────────────────────────────────────────────────
    result = {
        "version": "baseline_v0",
        "timestamp": datetime.now(timezone.utc).isoformat(),
        "git_commit": get_git_commit(),
        "model_version": f"sentinelx_model_hash_{model_hash}",
        "model_file": "sentinelx_model.tflite",
        "model_size_bytes": os.path.getsize(str(MODEL_PATH)),
        "vocab_size": len(tokenizer.vocab),
        "dataset_version": "test_final_v1",
        "dataset_samples": len(test_data),
        "dataset_scam": label_dist.get(1, 0),
        "dataset_legitimate": label_dist.get(0, 0),
        "config_version": "hardcoded_weights_v1",
        "ensemble_weights": {
            "ml": 0.45, "url": 0.20, "behavior": 0.15, "structural": 0.20
        },
        "thresholds": {
            "danger": 0.65, "warning": 0.30,
            "structural_override": 0.80, "structural_floor": 0.55
        },
        "is_final_eval": args.final_eval,
        "ml_metrics": ml_metrics,
        "ensemble_metrics": ens_metrics,
        "per_sample_results": per_sample,
    }

    # ── Save results ───────────────────────────────────────────────────────
    if args.final_eval:
        # Append-only: filename includes timestamp
        ts = datetime.now().strftime("%Y%m%d_%H%M%S")
        result_file = RESULTS_DIR / f"baseline_v0_{ts}.json"
    else:
        result_file = RESULTS_DIR / "baseline_v0.json"

    with open(result_file, "w", encoding="utf-8") as f:
        json.dump(result, f, indent=2, ensure_ascii=False)

    print(f"\n{'='*70}")
    print(f"  Results saved to: {result_file}")
    print(f"{'='*70}\n")


if __name__ == "__main__":
    main()
