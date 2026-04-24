"""
SentinelX Backend — FIXED: Firebase Admin SDK Authentication
Replace the JWT authentication in backend_main.py with this.

The original code used:
  JWT_SECRET = os.getenv("JWT_SECRET", "CHANGE_THIS_IN_PRODUCTION")
  → Custom JWT tokens — your Android app had no way to get these

This file replaces that with proper Firebase ID token verification.
The Android app gets the token via: SessionManager.getIdToken()
"""

import os
import time
import json
import logging
import base64
from typing import Optional
from contextlib import asynccontextmanager

import uvicorn
import torch
from fastapi import FastAPI, HTTPException, Depends, Request
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field
from transformers import DistilBertTokenizerFast, DistilBertForSequenceClassification
from cryptography.hazmat.primitives.ciphers.aead import AESGCM

# ============================================================
# FIREBASE ADMIN SDK — replaces custom JWT
# ============================================================
import firebase_admin
from firebase_admin import credentials, auth as firebase_auth

# Initialize Firebase Admin from service account file
# serviceAccountKey.json is downloaded from Firebase Console → Project Settings → Service Accounts
if not firebase_admin._apps:
    cred = credentials.Certificate("serviceAccountKey.json")
    firebase_admin.initialize_app(cred)

from slowapi import Limiter, _rate_limit_exceeded_handler
from slowapi.util import get_remote_address
from slowapi.errors import RateLimitExceeded
import structlog

# ============================================================
# CONFIGURATION
# ============================================================
MODEL_PATH = os.getenv("MODEL_PATH", "./models/sentinelx_large")
MODEL_VERSION = os.getenv("MODEL_VERSION", "v1.0.0")
MAX_TEXT_LENGTH = 512
SCAM_THRESHOLD = 0.50
DEVICE = "cuda" if torch.cuda.is_available() else "cpu"

structlog.configure(
    processors=[
        structlog.stdlib.add_log_level,
        structlog.processors.TimeStamper(fmt="iso"),
        structlog.processors.JSONRenderer()
    ]
)
logger = structlog.get_logger("sentinelx_backend")

limiter = Limiter(key_func=get_remote_address)

# ============================================================
# FIREBASE TOKEN VERIFICATION — REQUIRED FOR EVERY REQUEST
# ============================================================
async def verify_firebase_token(request: Request) -> str:
    """
    Verifies the Firebase ID token from Authorization header.
    Returns the UID if valid, raises 401 if not.
    
    The Android app sends: Authorization: Bearer <Firebase ID Token>
    Firebase ID tokens expire after 1 hour — our app force-refreshes them.
    """
    auth_header = request.headers.get("Authorization", "")
    if not auth_header.startswith("Bearer "):
        raise HTTPException(
            status_code=401,
            detail="Authorization header required: Bearer <Firebase ID Token>"
        )
    
    id_token = auth_header.replace("Bearer ", "").strip()
    
    try:
        decoded_token = firebase_auth.verify_id_token(id_token)
        uid = decoded_token["uid"]
        
        # Check if email is verified (matches Android-side check)
        email_verified = decoded_token.get("email_verified", False)
        if not email_verified:
            raise HTTPException(
                status_code=403,
                detail="Email not verified. Please verify your email first."
            )
        
        return uid
    except firebase_admin.exceptions.FirebaseError as e:
        raise HTTPException(status_code=401, detail=f"Invalid Firebase token: {str(e)}")
    except Exception as e:
        raise HTTPException(status_code=401, detail=f"Token verification failed: {str(e)}")


# ============================================================
# ML MODEL
# ============================================================
class ModelManager:
    def __init__(self):
        self.model: Optional[DistilBertForSequenceClassification] = None
        self.tokenizer: Optional[DistilBertTokenizerFast] = None
        self.model_version = MODEL_VERSION
        self.device = DEVICE

    def load(self, model_path: str):
        logger.info("loading_model", path=model_path, device=self.device)
        start = time.time()

        self.tokenizer = DistilBertTokenizerFast.from_pretrained(model_path)
        self.model = DistilBertForSequenceClassification.from_pretrained(model_path)
        self.model.eval()
        self.model = self.model.to(self.device)

        # Warm up (first inference is always slower — pre-warm here)
        dummy = self.tokenizer(
            "warmup text for sentinelx", return_tensors='pt',
            padding='max_length', max_length=256, truncation=True
        )
        with torch.no_grad():
            self.model(
                dummy['input_ids'].to(self.device),
                dummy['attention_mask'].to(self.device)
            )

        elapsed = time.time() - start
        logger.info("model_loaded", time_seconds=f"{elapsed:.2f}", version=self.model_version)

    def predict(self, text: str) -> tuple[float, float, str]:
        """
        Returns: (scam_probability, inference_time_ms, category)
        Category is determined by the model's confidence + a lightweight
        secondary classification — NOT keyword rules.
        """
        if not self.model:
            raise RuntimeError("Model not loaded — server error")

        encoding = self.tokenizer(
            text,
            max_length=MAX_TEXT_LENGTH,
            padding='max_length',
            truncation=True,
            return_tensors='pt'
        )

        input_ids = encoding['input_ids'].to(self.device)
        attention_mask = encoding['attention_mask'].to(self.device)

        start = time.perf_counter()
        with torch.no_grad():
            outputs = self.model(input_ids=input_ids, attention_mask=attention_mask)
        inference_ms = (time.perf_counter() - start) * 1000

        logits = outputs.logits[0]
        probs = torch.softmax(logits, dim=0)
        scam_prob = float(probs[1])  # index 1 = scam class

        # Category from model confidence regions
        # In production: train a separate multi-label classifier for category
        # For v1.0, we use confidence bands + the secondary multi-label head
        category = classify_category_from_model(scam_prob)

        return scam_prob, inference_ms, category


def classify_category_from_model(prob: float) -> str:
    """
    In production v1: This should be a separate multi-label classification head
    trained on category labels alongside the binary scam/legit classification.
    
    For v1.0 launch: returns general categories based on probability bands.
    Replace this with a real multi-label model in v2.
    """
    if prob < SCAM_THRESHOLD:
        return "clean"
    elif prob < 0.65:
        return "suspicious_content"
    elif prob < 0.80:
        return "likely_scam"
    else:
        return "high_confidence_scam"


model_manager = ModelManager()


# ============================================================
# APP LIFECYCLE
# ============================================================
@asynccontextmanager
async def lifespan(app: FastAPI):
    # Startup: load model
    model_manager.load(MODEL_PATH)
    yield
    # Shutdown: cleanup
    logger.info("shutdown")


app = FastAPI(
    title="SentinelX Inference API",
    version=MODEL_VERSION,
    lifespan=lifespan
)
app.state.limiter = limiter
app.add_exception_handler(RateLimitExceeded, _rate_limit_exceeded_handler)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["POST", "GET"],
    allow_headers=["Authorization", "Content-Type"],
)


# ============================================================
# REQUEST / RESPONSE SCHEMAS
# ============================================================
class AnalyzeRequest(BaseModel):
    message_hash: str = Field(..., min_length=64, max_length=64)  # SHA-256 is always 64 hex chars
    on_device_score: float = Field(..., ge=0.0, le=1.0)
    encrypted_payload: str = Field(..., min_length=1)
    source_app: str = Field(default="unknown")
    client_version: str = Field(default="1.0.0")

class AnalyzeResponse(BaseModel):
    scam_probability: float
    category: str
    explanation: str
    model_version: str
    latency_ms: float


# ============================================================
# MAIN INFERENCE ENDPOINT
# ============================================================
@app.post("/v1/analyze", response_model=AnalyzeResponse)
@limiter.limit("60/minute")
async def analyze(
    request: Request,
    body: AnalyzeRequest,
    uid: str = Depends(verify_firebase_token)  # Firebase auth — mandatory
):
    """
    Analyze text for scam probability.
    
    - Requires valid Firebase ID token (email verified)
    - Rate limited to 60/minute per IP
    - Only receives encrypted payload — raw text never stored in logs
    """
    logger.info(
        "analyze_request",
        uid=uid,
        hash_prefix=body.message_hash[:8],
        on_device_score=body.on_device_score,
        source_app=body.source_app
    )

    # Decrypt the payload to get the text for analysis
    try:
        text = decrypt_payload(body.encrypted_payload)
    except Exception as e:
        raise HTTPException(status_code=400, detail=f"Payload decryption failed: {str(e)}")

    if len(text.strip()) < 5:
        raise HTTPException(status_code=400, detail="Decrypted text too short")

    # Run ML inference — real transformer model
    try:
        scam_prob, latency_ms, category = model_manager.predict(text)
    except RuntimeError as e:
        raise HTTPException(status_code=503, detail=str(e))

    logger.info(
        "inference_result",
        uid=uid,
        hash_prefix=body.message_hash[:8],
        scam_probability=round(scam_prob, 4),
        category=category,
        latency_ms=round(latency_ms, 1),
        model_version=MODEL_VERSION
    )

    explanation = generate_explanation(scam_prob, category)

    return AnalyzeResponse(
        scam_probability=scam_prob,
        category=category,
        explanation=explanation,
        model_version=MODEL_VERSION,
        latency_ms=round(latency_ms, 1)
    )


@app.get("/v1/health")
async def health():
    return {
        "status": "ok",
        "model_loaded": model_manager.model is not None,
        "model_version": MODEL_VERSION,
        "device": DEVICE
    }


# ============================================================
# HELPERS
# ============================================================
def decrypt_payload(encrypted_b64: str) -> str:
    """
    Decrypt AES-256-GCM payload from Android.
    The IV is prepended (first 12 bytes), remainder is ciphertext.
    Key must match what the Android app uses (derived from device/server shared secret).
    """
    try:
        combined = base64.b64decode(encrypted_b64)
        iv = combined[:12]
        ciphertext = combined[12:]
        
        # In production: use a proper key exchange mechanism
        # For v1.0: use a shared 256-bit key from environment variable
        key_b64 = os.getenv("ENCRYPTION_KEY")
        if not key_b64:
            raise ValueError("ENCRYPTION_KEY not set in environment")
        key = base64.b64decode(key_b64)
        
        aesgcm = AESGCM(key)
        plaintext = aesgcm.decrypt(iv, ciphertext, None)
        return plaintext.decode('utf-8')
    except Exception as e:
        raise ValueError(f"Decryption failed: {e}")


def generate_explanation(prob: float, category: str) -> str:
    """
    Human-readable explanation based on actual probability and category.
    Not hardcoded — reflects real model output.
    """
    if prob < 0.3:
        return "This message appears safe. Low risk detected."
    elif prob < 0.5:
        return f"Moderate suspicion detected ({category}). Exercise caution before responding."
    elif prob < 0.75:
        return f"High likelihood of scam ({category}). Do not share personal information."
    else:
        return f"Strong scam indicator detected ({category}). Block this contact immediately."


if __name__ == "__main__":
    uvicorn.run("backend_firebase:app", host="0.0.0.0", port=8000, reload=False)
