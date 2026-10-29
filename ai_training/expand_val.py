"""Expand validation set with synthetic samples — matched to new training categories."""
import csv

NEW_VAL = [
    # LEGIT samples
    ("BOI: Rs 8,000 credited to your account. Balance: Rs 34,567.", 0, "val_legit_bank_s1", "LEGIT_BANK", "en", True),
    ("Your OTP for Zerodha login is 739284. Valid for 5 min. Never share your OTP.", 0, "val_legit_otp_s1", "LEGIT_OTP", "en", True),
    ("Rs 1,500 paid to Swiggy via GPay. Transaction ID: GPY2026. Balance: Rs 6,200.", 0, "val_legit_upi_s1", "LEGIT_UPI", "en", True),
    ("Your Myntra order has been delivered. Rate your experience.", 0, "val_legit_ecom_s1", "LEGIT_ECOM", "en", True),
    ("EPFO: Rs 1,800 PF contribution for Oct 2026 received.", 0, "val_legit_govt_s1", "LEGIT_GOVT", "en", True),
    ("Hey, kal movie chalte hai. 7 baje PVR pe milte hai.", 0, "val_legit_personal_s1", "LEGIT_PERSONAL", "hinglish", True),
    ("Your Airtel Xstream subscription renewed. Next billing: 15-Dec.", 0, "val_legit_service_s1", "LEGIT_SERVICE", "en", True),
    ("SBI KYC verification completed successfully. No action required.", 0, "val_legit_kyc_s1", "LEGIT_KYC", "en", True),
    ("Rapido: Your auto is arriving in 3 minutes. Driver: Suresh.", 0, "val_legit_service_s2", "LEGIT_SERVICE", "en", True),
    ("Dear parent, your ward's attendance for Oct is 92%. PTM on 5-Nov.", 0, "val_legit_personal_s2", "LEGIT_PERSONAL", "en", True),
    # SCAM samples
    ("Forward your OTP to our agent 9876543210 to prevent account block.", 1, "val_scam_otp_s1", "OTP_THEFT", "en", True),
    ("Your GPay account suspended. Reactivate: http://gpay-fix.xyz", 1, "val_scam_upi_s1", "UPI_FRAUD", "en", True),
    ("KYC expiring in 24 hours. Update now: http://kyc-renew.tk", 1, "val_scam_kyc_s1", "KYC_SCAM", "en", True),
    ("Congratulations! Rs 10 lakh lottery prize. Pay Rs 500 fee to claim.", 1, "val_scam_prize_s1", "PRIZE_FRAUD", "en", True),
    ("Earn Rs 3,000 daily from home. No experience. WhatsApp: 9876543210.", 1, "val_scam_job_s1", "FAKE_JOB", "en", True),
    ("Your SBI account at risk. Login now: http://sbi-alert.ml/verify", 1, "val_scam_phish_s1", "BANK_PHISHING", "en", True),
    ("Scan QR to receive Rs 2,000 refund into your wallet.", 1, "val_scam_qr_s1", "QR_SCAM", "en", True),
    ("CBI case registered against you. Transfer Rs 1 lakh to safe account.", 1, "val_scam_govt_s1", "GOVT_IMPERSONATION", "en", True),
    ("Pre-approved loan Rs 10 lakh at 0% interest. No documents. Call now.", 1, "val_scam_loan_s1", "LOAN_SCAM", "en", True),
    ("Your FedEx parcel held. Pay Rs 800 customs fee: http://fedex-pay.top", 1, "val_scam_delivery_s1", "DELIVERY_SCAM", "en", True),
]

def main():
    existing = []
    with open("ai_training/evaluation/validation/val_v2.csv", 'r', encoding='utf-8') as f:
        for row in csv.DictReader(f):
            existing.append(row)
    existing_groups = {r['group'] for r in existing}

    new_rows = []
    for text, label, group, category, lang, synthetic in NEW_VAL:
        if group not in existing_groups:
            new_rows.append({'text': text, 'label': str(label), 'group': group,
                             'category': category, 'lang': lang, 'synthetic': str(synthetic)})

    all_rows = existing + new_rows
    with open("ai_training/evaluation/validation/val_v3.csv", 'w', encoding='utf-8', newline='') as f:
        writer = csv.DictWriter(f, fieldnames=['text', 'label', 'group', 'category', 'lang', 'synthetic'])
        writer.writeheader()
        writer.writerows(all_rows)

    labels = [int(r['label']) for r in all_rows]
    print(f"Val set: {len(all_rows)} (was {len(existing)}), scam={sum(labels)}, legit={len(labels)-sum(labels)}")

if __name__ == "__main__":
    main()

