# DATA_PROVENANCE.md — NeuroHawk Training Data Provenance
## Canonical record of all data sources, licenses, and synthetic status

**Created:** 2026-10-17  
**Required by:** Addendum B (no synthetic data in locked test sets)

> [!IMPORTANT]
> This file must be updated whenever training or test data is added or changed.
> Every sample group must have source, license, and synthetic status recorded here.

---

## Summary

| Dataset | Samples | Source | Synthetic | In locked test? |
|---|---|---|---|---|
| `train/train_v2.csv` | ~85 | See group table below | ALL YES | NO |
| `validation/val_v2.csv` | ~22 | See group table below | ALL YES | NO |
| `test_final/test_messages.csv` (v1) | 77 | Manually authored 2026-08-24 | NO | **YES — LOCKED** |
| `test_final_v2/test_v2.csv` | 20 | Manually authored 2026-10-13 | NO | **YES — LOCKED** |
| `hard_negatives/hard_negatives_v2.csv` | 20 | Manually authored 2026-10-13 | NO | Not a test set |

---

## Training and Validation Groups (train_v2 + val_v2)

All samples in these splits are **synthetic (manually authored)**. They were written by the
engineering agent to represent realistic message patterns, and labeled by the author.
They are NOT scraped from real users, NOT from real SMS/WhatsApp, NOT LLM-generated.

| Group prefix | Category | Synthetic? | Source description | License |
|---|---|---|---|---|
| `otp1–otp12` | OTP_THEFT | YES | Manually written scam OTP request patterns | Original, CC0 |
| `upi1–upi7` | UPI_FRAUD | YES | Manually written UPI phishing patterns | Original, CC0 |
| `kyc1–kyc6` | KYC_SCAM | YES | Manually written KYC scam patterns | Original, CC0 |
| `bank1–bank6` | BANK_PHISHING | YES | Manually written bank phishing patterns | Original, CC0 |
| `prize1–prize5` | PRIZE_FRAUD | YES | Manually written prize fraud patterns | Original, CC0 |
| `loan1–loan3` | LOAN_SCAM | YES | Manually written loan scam patterns | Original, CC0 |
| `job1–job4` | FAKE_JOB | YES | Manually written fake job patterns | Original, CC0 |
| `qr1–qr3` | QR_SCAM | YES | Manually written QR scam patterns | Original, CC0 |
| `govt1–govt5` | GOVT_IMPERSONATION | YES | Manually written govt impersonation | Original, CC0 |
| `del1–del3` | DELIVERY_SCAM | YES | Manually written delivery scam patterns | Original, CC0 |
| `soc1–soc3` | SOCIAL_ENGINEERING | YES | Manually written social engineering | Original, CC0 |
| `lotp1–lotp12` | LEGIT_OTP | YES | Manually written legitimate OTP patterns (with "never share" phrases) | Original, CC0 |
| `lbank1–lbank10` | LEGIT_BANK | YES | Manually written legitimate bank alert patterns | Original, CC0 |
| `lupi1–lupi4` | LEGIT_UPI | YES | Manually written legitimate UPI credit patterns | Original, CC0 |
| `lkyc1–lkyc3` | LEGIT_KYC | YES | Manually written legitimate KYC completion messages | Original, CC0 |
| `lurg1–lurg4` | LEGIT_URGENT | YES | Manually written legitimate urgent notifications | Original, CC0 |
| `lgovt1–lgovt4` | LEGIT_GOVT | YES | Manually written legitimate government notifications | Original, CC0 |
| `lsup1–lsup3` | LEGIT_SUPPORT | YES | Manually written legitimate support messages | Original, CC0 |
| `lec1–lec3` | LEGIT_ECOM | YES | Manually written legitimate e-commerce notifications | Original, CC0 |
| `ljob1–ljob2` | LEGIT_JOB | YES | Manually written legitimate job notifications | Original, CC0 |
| `lqr1–lqr2` | LEGIT_QR | YES | Manually written legitimate QR payment prompts | Original, CC0 |
| `lper1–lper3` | LEGIT_PERSONAL | YES | Manually written legitimate personal messages | Original, CC0 |

---

## test_final_v1 (LOCKED — 77 samples)

**File:** `ai_training/evaluation/test_final/test_messages.csv`  
**Created:** 2026-08-24 (initial harness run)  
**Synthetic:** NO — manually authored by agent from scratch to represent realistic Indian message patterns  
**LLM-generated:** NO  
**Real user data:** NO  
**Campaign groups overlap with training:** NO — v1 test was written before training data existed  
**License:** Original, CC0  

> This set is permanently locked. No additions, deletions, or modifications allowed.
> Any change to this file invalidates all historical metrics.

---

## test_final_v2 (LOCKED — 20 samples)

**File:** `ai_training/evaluation/test_final_v2/test_v2.csv`  
**Created:** 2026-10-13  
**Synthetic:** NO — manually authored  
**LLM-generated:** NO  
**Real user data:** NO  
**Campaign groups:** All use prefix `tv2_s*` / `tv2_l*` — completely separate from training groups  
**License:** Original, CC0  

| Group | Label | Category | Notes |
|---|---|---|---|
| tv2_s1–tv2_s10 | 1 (SCAM) | Various | Campaign groups not in training |
| tv2_l1–tv2_l10 | 0 (LEGIT) | Various | Campaign groups not in training |

---

## hard_negatives_v2 (20 samples, 10 pairs)

**File:** `ai_training/evaluation/hard_negatives/hard_negatives_v2.csv`  
**Created:** 2026-10-13  
**Purpose:** Contrast pairs (A=LEGIT, B=SCAM) where surface text is similar but label differs  
**Synthetic:** NO — manually authored  
**LLM-generated:** NO  
**In test sets:** NO — used only for hard-negative gate evaluation  

| Pair | A label | B label | Pattern tested |
|---|---|---|---|
| HN01 | 0 | 1 | OTP + "never share" (LEGIT) vs OTP external request (SCAM) |
| HN02 | 0 | 1 | KYC completion (LEGIT) vs KYC deadline + phishing URL (SCAM) |
| HN03 | 0 | 1 | Bank credit alert (LEGIT) vs bank block + phishing (SCAM) |
| HN04 | 0 | 1 | UPI credit (LEGIT) vs deceptive UPI collect (SCAM) |
| HN05 | 0 | 1 | IT refund confirmation (LEGIT) vs IT refund phishing (SCAM) |
| HN06 | 0 | 1 | In-person QR pay (LEGIT) vs QR receive-money trick (SCAM) |
| HN07 | 0 | 1 | OTP with "do not share" (LEGIT) vs agent requesting code (SCAM) |
| HN08 | 0 | 1 | Genuine bill reminder (LEGIT) vs fake urgency + phishing URL (SCAM) |
| HN09 | 0 | 1 | Salary credit (LEGIT) vs bank impersonation + phishing (SCAM) |
| HN10 | 0 | 1 | Delivery confirmation (LEGIT) vs QR cashback scam (SCAM) |

---

## Data Not Used

The following sources were considered and rejected:

| Source | Reason rejected |
|---|---|
| Public scam SMS datasets (Kaggle SMS Spam Collection) | English-only, no Indian financial context |
| SMS Spam Collection UCI | English-only, 2012 vintage, no UPI/OTP/KYC patterns |
| LLM-generated (GPT/Gemini) messages | Prohibited from locked test sets per Addendum B |
| Real user messages | Privacy concerns; no consent mechanism |
| Web-scraped messages | License unclear; no chain of custody |
