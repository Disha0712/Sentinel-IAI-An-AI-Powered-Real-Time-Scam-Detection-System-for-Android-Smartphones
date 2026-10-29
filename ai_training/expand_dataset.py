"""
Phase 2 — Expand training dataset for DistilBERT fine-tuning.

All new rows are tagged synthetic=true per Hard Rule #3.
Groups are unique per template to prevent leakage per Hard Rule #4.
"""

import csv
import os

# ── New training samples ──────────────────────────────────────────────────────
# Each tuple: (text, label, group, category, lang, synthetic)
# label: 1=scam, 0=legitimate
# Groups must be unique to prevent leakage across splits

NEW_SAMPLES = [
    # ═══════════════════════════════════════════════════════════════════════
    # LEGITIMATE BANK (label=0)
    # ═══════════════════════════════════════════════════════════════════════
    ("SBI: Rs 25,000 credited to your a/c XXXX1234 on 15-Oct. Available balance: Rs 45,678.90.", 0, "legit_bank_s1", "LEGIT_BANK", "en", True),
    ("HDFC Bank: Your credit card bill of Rs 12,450 is due on 20-Nov. Pay now to avoid late charges.", 0, "legit_bank_s2", "LEGIT_BANK", "en", True),
    ("ICICI: Fixed deposit Rs 2,00,000 opened successfully. Maturity date: 15-Oct-2027. Rate: 7.25%.", 0, "legit_bank_s3", "LEGIT_BANK", "en", True),
    ("Axis Bank: Your home loan EMI of Rs 18,500 has been debited from a/c XXXX5678.", 0, "legit_bank_s4", "LEGIT_BANK", "en", True),
    ("Kotak: Cheque no. 456789 for Rs 10,000 cleared on 12-Oct-2026. Balance: Rs 32,100.", 0, "legit_bank_s5", "LEGIT_BANK", "en", True),
    ("PNB: Your NEFT transfer of Rs 50,000 to XXXX9876 is successful. Ref: NEFT1234567890.", 0, "legit_bank_s6", "LEGIT_BANK", "en", True),
    ("Canara Bank: Interest of Rs 4,500 credited to your savings account for Q3 2026.", 0, "legit_bank_s7", "LEGIT_BANK", "en", True),
    ("Union Bank: Your debit card ending 3456 has been dispatched. Track at https://unionbank.co.in", 0, "legit_bank_s8", "LEGIT_BANK", "en", True),
    ("BOB: Salary Rs 65,000 credited to your account on 01-Oct-2026. Ref: SAL20261001.", 0, "legit_bank_s9", "LEGIT_BANK", "en", True),
    ("Yes Bank: Your recurring deposit of Rs 5,000 has been debited for October 2026.", 0, "legit_bank_s10", "LEGIT_BANK", "en", True),
    ("IndusInd Bank: You have earned 2,450 reward points this month. Redeem at https://indusind.com/rewards", 0, "legit_bank_s11", "LEGIT_BANK", "en", True),
    ("Federal Bank: Your account statement for Sep 2026 is ready. View at https://federalbank.co.in", 0, "legit_bank_s12", "LEGIT_BANK", "en", True),

    # ═══════════════════════════════════════════════════════════════════════
    # LEGITIMATE OTP (label=0)
    # ═══════════════════════════════════════════════════════════════════════
    ("Your OTP for SBI Net Banking is 483921. Valid for 5 minutes. Do not share this OTP with anyone.", 0, "legit_otp_s1", "LEGIT_OTP", "en", True),
    ("Amazon OTP: 728394. Use this to verify your order. Do not share with anyone.", 0, "legit_otp_s2", "LEGIT_OTP", "en", True),
    ("Your Flipkart verification code is 593817. This code expires in 10 minutes.", 0, "legit_otp_s3", "LEGIT_OTP", "en", True),
    ("IRCTC: Your OTP for ticket booking is 194726. Valid for 3 minutes. Never share your OTP.", 0, "legit_otp_s4", "LEGIT_OTP", "en", True),
    ("DigiLocker: Your verification code is 847261. Do not share this code with anyone.", 0, "legit_otp_s5", "LEGIT_OTP", "en", True),
    ("Aadhaar: Your OTP for authentication is 639284. This OTP is valid for 10 minutes.", 0, "legit_otp_s6", "LEGIT_OTP", "en", True),
    ("HDFC Securities: 572918 is your OTP for login. Do not share with anyone. Valid for 5 min.", 0, "legit_otp_s7", "LEGIT_OTP", "en", True),
    ("Paytm: 849371 is your OTP. It is valid for 5 minutes. Paytm never asks for your OTP.", 0, "legit_otp_s8", "LEGIT_OTP", "en", True),
    ("WhatsApp: Your code is 482-156. You can also tap on this link to verify: v.whatsapp.com/w", 0, "legit_otp_s9", "LEGIT_OTP", "en", True),
    ("Google verification code: 847291. Don't share this code with anyone.", 0, "legit_otp_s10", "LEGIT_OTP", "en", True),

    # ═══════════════════════════════════════════════════════════════════════
    # LEGITIMATE UPI / TRANSACTION (label=0)
    # ═══════════════════════════════════════════════════════════════════════
    ("Rs 500 sent to Ravi Kumar via PhonePe. UPI Ref: 412839274. Balance: Rs 12,340.", 0, "legit_upi_s1", "LEGIT_UPI", "en", True),
    ("Google Pay: Rs 1,200 paid to BigBasket. Transaction ID: GPY2026101512345.", 0, "legit_upi_s2", "LEGIT_UPI", "en", True),
    ("Rs 200 received from Amit via UPI. UTR 987654321. Available balance: Rs 8,500.", 0, "legit_upi_s3", "LEGIT_UPI", "en", True),
    ("Paytm: Rs 99 paid for mobile recharge. Order ID: PT20261015. Balance: Rs 450.", 0, "legit_upi_s4", "LEGIT_UPI", "en", True),
    ("BHIM: Rs 5,000 transferred to a/c XXXX4567 successfully. UPI Ref: BHIM12345.", 0, "legit_upi_s5", "LEGIT_UPI", "en", True),
    ("PhonePe: Cashback of Rs 50 credited for your recharge. Check PhonePe for details.", 0, "legit_upi_s6", "LEGIT_UPI", "en", True),
    ("Rs 15,000 debited from your account via UPI. If not you, call 1800-xxx-xxxx.", 0, "legit_upi_s7", "LEGIT_UPI", "en", True),
    ("Google Pay: Your AutoPay of Rs 299 for Spotify has been processed successfully.", 0, "legit_upi_s8", "LEGIT_UPI", "en", True),

    # ═══════════════════════════════════════════════════════════════════════
    # LEGITIMATE SERVICE / E-COMMERCE (label=0)
    # ═══════════════════════════════════════════════════════════════════════
    ("Your Amazon order #404-1234567-8901234 has been shipped. Track: https://amazon.in/track", 0, "legit_ecom_s1", "LEGIT_ECOM", "en", True),
    ("Zomato: Your order from Domino's is being prepared. ETA: 30 mins.", 0, "legit_ecom_s2", "LEGIT_ECOM", "en", True),
    ("Swiggy: Your refund of Rs 250 has been processed. It will be credited in 5-7 days.", 0, "legit_ecom_s3", "LEGIT_ECOM", "en", True),
    ("Flipkart: Your return request for item #FL123 has been accepted. Pickup on 18-Oct.", 0, "legit_ecom_s4", "LEGIT_ECOM", "en", True),
    ("BESCOM: Your electricity bill of Rs 1,890 for Oct 2026 is due on 25-Nov. Pay online.", 0, "legit_ecom_s5", "LEGIT_SERVICE", "en", True),
    ("Airtel: Your postpaid bill of Rs 799 is generated. Due date: 15-Nov-2026.", 0, "legit_ecom_s6", "LEGIT_SERVICE", "en", True),
    ("Jio: Your recharge of Rs 349 is successful. Validity: 28 days. Data: 2GB/day.", 0, "legit_ecom_s7", "LEGIT_SERVICE", "en", True),
    ("Netflix: Your subscription renewed. Next billing: Rs 649 on 15-Nov-2026.", 0, "legit_ecom_s8", "LEGIT_SERVICE", "en", True),
    ("Uber: Your ride is confirmed. Driver Rahul, KA01AB5678, arriving in 5 minutes.", 0, "legit_ecom_s9", "LEGIT_SERVICE", "en", True),
    ("Ola: Trip completed. Fare: Rs 245. Paid via Ola Money. Rate your ride.", 0, "legit_ecom_s10", "LEGIT_SERVICE", "en", True),
    ("MakeMyTrip: Your flight booking PNR ABC123 confirmed. Bangalore to Delhi, 20-Nov.", 0, "legit_ecom_s11", "LEGIT_SERVICE", "en", True),
    ("Myntra: Sale starts tonight! Up to 80% off on top brands. Shop now.", 0, "legit_ecom_s12", "LEGIT_SERVICE", "en", True),

    # ═══════════════════════════════════════════════════════════════════════
    # LEGITIMATE GOVT / FINANCE (label=0)
    # ═══════════════════════════════════════════════════════════════════════
    ("PM Kisan: Rs 2,000 credited to your account for Oct 2026 installment.", 0, "legit_govt_s1", "LEGIT_GOVT", "en", True),
    ("Income Tax: Your ITR for AY 2026-27 has been successfully filed. Ack: IT1234567.", 0, "legit_govt_s2", "LEGIT_GOVT", "en", True),
    ("EPFO: Your PF contribution of Rs 1,800 for Sep 2026 has been received.", 0, "legit_govt_s3", "LEGIT_GOVT", "en", True),
    ("DigiLocker: Your driving license is now available. Download at https://digilocker.gov.in", 0, "legit_govt_s4", "LEGIT_GOVT", "en", True),
    ("CIBIL: Your credit score updated to 758. View report at https://www.cibil.com", 0, "legit_govt_s5", "LEGIT_GOVT", "en", True),
    ("LIC: Premium of Rs 12,000 for policy 12345678 is due on 01-Dec-2026.", 0, "legit_govt_s6", "LEGIT_GOVT", "en", True),
    ("IRCTC: PNR 2345678901 confirmed. Train 12301, Coach B4, Seat 52. Dep: 20-Nov 18:00.", 0, "legit_govt_s7", "LEGIT_GOVT", "en", True),
    ("NPS: Your National Pension contribution of Rs 5,000 for Oct 2026 credited.", 0, "legit_govt_s8", "LEGIT_GOVT", "en", True),

    # ═══════════════════════════════════════════════════════════════════════
    # LEGITIMATE PERSONAL / CASUAL (label=0)
    # ═══════════════════════════════════════════════════════════════════════
    ("Hey, are we still meeting at 6pm today? Let me know the restaurant.", 0, "legit_personal_s1", "LEGIT_PERSONAL", "en", True),
    ("Happy birthday! Wishing you a wonderful year ahead. Enjoy your special day!", 0, "legit_personal_s2", "LEGIT_PERSONAL", "en", True),
    ("Mom: Beta, aaj raat dinner ke liye kya banana hai? Ghar aake bata dena.", 0, "legit_personal_s3", "LEGIT_PERSONAL", "hinglish", True),
    ("Bhai kal cricket match hai. 4 baje aa jana ground pe.", 0, "legit_personal_s4", "LEGIT_PERSONAL", "hinglish", True),
    ("Office meeting postponed to 3pm. Please update your calendar.", 0, "legit_personal_s5", "LEGIT_PERSONAL", "en", True),
    ("Hey, I transferred Rs 500 for the dinner yesterday. Check your account.", 0, "legit_personal_s6", "LEGIT_PERSONAL", "en", True),
    ("Congratulations on your new job! Really happy for you.", 0, "legit_personal_s7", "LEGIT_PERSONAL", "en", True),
    ("Reminder: Dentist appointment tomorrow at 10am. Dr. Sharma's clinic.", 0, "legit_personal_s8", "LEGIT_PERSONAL", "en", True),

    # ═══════════════════════════════════════════════════════════════════════
    # LEGITIMATE KYC / VERIFICATION COMPLETE (label=0)
    # ═══════════════════════════════════════════════════════════════════════
    ("Your Paytm KYC has been verified successfully. You can now use all features.", 0, "legit_kyc_s1", "LEGIT_KYC", "en", True),
    ("Aadhaar verification completed for your Jio SIM. No further action needed.", 0, "legit_kyc_s2", "LEGIT_KYC", "en", True),
    ("HDFC Bank: Your video KYC is successfully completed. Thank you for banking with us.", 0, "legit_kyc_s3", "LEGIT_KYC", "en", True),
    ("Your PAN card has been linked with Aadhaar successfully. Ref: PAN-LINK-12345.", 0, "legit_kyc_s4", "LEGIT_KYC", "en", True),

    # ═══════════════════════════════════════════════════════════════════════
    # SCAM: OTP THEFT (label=1)
    # ═══════════════════════════════════════════════════════════════════════
    ("Your SBI account is at risk! Share your OTP 483921 with our executive to secure it immediately.", 1, "scam_otp_s1", "OTP_THEFT", "en", True),
    ("Dear customer, send your OTP to helpline number 9876543210 to prevent account suspension.", 1, "scam_otp_s2", "OTP_THEFT", "en", True),
    ("RBI Alert: Your account will be frozen. Forward your OTP to our agent for verification.", 1, "scam_otp_s3", "OTP_THEFT", "en", True),
    ("Customer care here. Please share the OTP you received to complete your refund of Rs 5,000.", 1, "scam_otp_s4", "OTP_THEFT", "en", True),
    ("Urgent: Give your OTP to our team now or your PhonePe wallet will be permanently blocked.", 1, "scam_otp_s5", "OTP_THEFT", "en", True),
    ("Bhai turant OTP bhej de, tere account mein problem hai. Jaldi kar nahi to block ho jayega.", 1, "scam_otp_s6", "OTP_THEFT", "hinglish", True),
    ("We detected unauthorized access. Tell us your OTP so we can secure your account.", 1, "scam_otp_s7", "OTP_THEFT", "en", True),
    ("Your Amazon order has a payment issue. Please provide OTP to our support team.", 1, "scam_otp_s8", "OTP_THEFT", "en", True),

    # ═══════════════════════════════════════════════════════════════════════
    # SCAM: UPI FRAUD (label=1)
    # ═══════════════════════════════════════════════════════════════════════
    ("Your PhonePe account has been suspended. Click http://phonepe-verify.xyz to reactivate now.", 1, "scam_upi_s1", "UPI_FRAUD", "en", True),
    ("Google Pay: Unauthorized transaction of Rs 10,000 detected. Verify immediately: http://gpay-alert.tk", 1, "scam_upi_s2", "UPI_FRAUD", "en", True),
    ("Accept this UPI collect request of Rs 5,000 to receive your cashback. Pay now.", 1, "scam_upi_s3", "UPI_FRAUD", "en", True),
    ("Your UPI ID is linked to a fraud case. Contact our helpline 9999888877 within 2 hours.", 1, "scam_upi_s4", "UPI_FRAUD", "en", True),
    ("Scan this QR code to receive Rs 2,000 cashback. Limited time offer from GPay.", 1, "scam_upi_s5", "UPI_FRAUD", "en", True),
    ("Paytm account blocked due to suspicious activity. Update KYC at http://paytm-secure.ml", 1, "scam_upi_s6", "UPI_FRAUD", "en", True),
    ("BHIM UPI: Your pending refund of Rs 15,000 will expire today. Claim: http://bhim-refund.top", 1, "scam_upi_s7", "UPI_FRAUD", "en", True),
    ("Your UPI limit exceeded. Verify your identity now or account will be permanently blocked.", 1, "scam_upi_s8", "UPI_FRAUD", "en", True),

    # ═══════════════════════════════════════════════════════════════════════
    # SCAM: KYC SCAM (label=1)
    # ═══════════════════════════════════════════════════════════════════════
    ("Your KYC is expiring today. Update immediately at http://sbi-kyc.xyz or account will be blocked.", 1, "scam_kyc_s1", "KYC_SCAM", "en", True),
    ("Aadhaar-PAN linking deadline extended to today only. Link now: http://aadhaar-pan.ml", 1, "scam_kyc_s2", "KYC_SCAM", "en", True),
    ("Dear customer, your bank account will be suspended in 24 hours. Complete eKYC: http://kyc-update.tk", 1, "scam_kyc_s3", "KYC_SCAM", "en", True),
    ("RBI mandate: Update your Aadhaar details within 48 hours to avoid account freeze.", 1, "scam_kyc_s4", "KYC_SCAM", "en", True),
    ("Your PAN card is about to expire. Renew it at http://pan-renew.buzz. Last date: today.", 1, "scam_kyc_s5", "KYC_SCAM", "en", True),
    ("HDFC KYC alert: Submit documents before tomorrow or face account deactivation.", 1, "scam_kyc_s6", "KYC_SCAM", "en", True),

    # ═══════════════════════════════════════════════════════════════════════
    # SCAM: PRIZE FRAUD (label=1)
    # ═══════════════════════════════════════════════════════════════════════
    ("Congratulations! You won Rs 25,00,000 in Jio Lucky Draw! Claim now: http://jio-prize.xyz", 1, "scam_prize_s1", "PRIZE_FRAUD", "en", True),
    ("You have been selected for Rs 10 lakh reward from TATA. Pay Rs 999 processing fee to claim.", 1, "scam_prize_s2", "PRIZE_FRAUD", "en", True),
    ("Winner! Your mobile number selected for Rs 5 crore lottery. Call 8888777766 to collect.", 1, "scam_prize_s3", "PRIZE_FRAUD", "en", True),
    ("Congratulations dear! You won iPhone 16 Pro! Register at http://free-iphone.tk to claim.", 1, "scam_prize_s4", "PRIZE_FRAUD", "en", True),
    ("Aapko 50 lakh ka prize mila hai. Registration fee Rs 500 bhejein: 9876543210@ybl", 1, "scam_prize_s5", "PRIZE_FRAUD", "hinglish", True),
    ("KBC Winner! Amitabh Bachchan has selected you. Claim Rs 25 lakh now: http://kbc-winner.ml", 1, "scam_prize_s6", "PRIZE_FRAUD", "en", True),

    # ═══════════════════════════════════════════════════════════════════════
    # SCAM: FAKE JOB (label=1)
    # ═══════════════════════════════════════════════════════════════════════
    ("Work from home job! Earn Rs 50,000 per month. No experience needed. Join WhatsApp: wa.me/91xxxx", 1, "scam_job_s1", "FAKE_JOB", "en", True),
    ("Data entry job from home. Earn Rs 2,000 daily. No investment. WhatsApp 9876543210.", 1, "scam_job_s2", "FAKE_JOB", "en", True),
    ("Simple typing job! Earn Rs 500 per task. Join now on Telegram: t.me/easymoney", 1, "scam_job_s3", "FAKE_JOB", "en", True),
    ("Amazon hiring home workers. Rs 25,000/month guaranteed. No experience. Apply: http://amazon-jobs.xyz", 1, "scam_job_s4", "FAKE_JOB", "en", True),
    ("Ghar baithe kamao Rs 1,500 daily. Simple work, no investment. WhatsApp pe contact karein.", 1, "scam_job_s5", "FAKE_JOB", "hinglish", True),
    ("Part-time job for students! Earn Rs 10,000 weekly. Join Telegram group: t.me/earnfromhome", 1, "scam_job_s6", "FAKE_JOB", "en", True),

    # ═══════════════════════════════════════════════════════════════════════
    # SCAM: BANK PHISHING (label=1)
    # ═══════════════════════════════════════════════════════════════════════
    ("SBI Alert: Your account will be closed. Update details at http://sbi-login.xyz immediately.", 1, "scam_phish_s1", "BANK_PHISHING", "en", True),
    ("HDFC Bank: Suspicious login detected. Verify now: http://hdfc-secure.tk/login", 1, "scam_phish_s2", "BANK_PHISHING", "en", True),
    ("ICICI: Your internet banking password expired. Reset at http://icici-reset.ml", 1, "scam_phish_s3", "BANK_PHISHING", "en", True),
    ("Axis Bank security alert: Your card is compromised. Block it at http://axis-block.top", 1, "scam_phish_s4", "BANK_PHISHING", "en", True),
    ("Your bank account access restricted. Login at http://192.168.1.100/bank to verify identity.", 1, "scam_phish_s5", "BANK_PHISHING", "en", True),
    ("PNB: Urgent! Verify your mobile number linked to account: http://pnb-verify.buzz", 1, "scam_phish_s6", "BANK_PHISHING", "en", True),

    # ═══════════════════════════════════════════════════════════════════════
    # SCAM: LOAN SCAM (label=1)
    # ═══════════════════════════════════════════════════════════════════════
    ("Pre-approved personal loan of Rs 5,00,000 at 0% interest! Apply now: http://quickloan.xyz", 1, "scam_loan_s1", "LOAN_SCAM", "en", True),
    ("Instant loan Rs 3,00,000 in 5 minutes. No documents needed. Call 9876543210.", 1, "scam_loan_s2", "LOAN_SCAM", "en", True),
    ("Guaranteed loan approval! Rs 10,00,000 without paperwork. Processing fee Rs 999 only.", 1, "scam_loan_s3", "LOAN_SCAM", "en", True),
    ("Your CIBIL score qualifies for Rs 15 lakh loan at 0% EMI. Pay Rs 500 registration fee.", 1, "scam_loan_s4", "LOAN_SCAM", "en", True),

    # ═══════════════════════════════════════════════════════════════════════
    # SCAM: QR CODE SCAM (label=1)
    # ═══════════════════════════════════════════════════════════════════════
    ("Scan this QR code to receive Rs 5,000 refund directly to your account.", 1, "scam_qr_s1", "QR_SCAM", "en", True),
    ("Pay Rs 1 via QR code to get Rs 500 cashback in your wallet immediately.", 1, "scam_qr_s2", "QR_SCAM", "en", True),
    ("I'm the buyer, scan this QR to receive payment of Rs 10,000 for your product.", 1, "scam_qr_s3", "QR_SCAM", "en", True),
    ("OLX buyer: Please scan attached QR code to receive the amount for your listed item.", 1, "scam_qr_s4", "QR_SCAM", "en", True),

    # ═══════════════════════════════════════════════════════════════════════
    # SCAM: GOVT IMPERSONATION (label=1)
    # ═══════════════════════════════════════════════════════════════════════
    ("TRAI Notice: Your mobile number will be disconnected in 2 hours. Press 1 to speak to officer.", 1, "scam_govt_s1", "GOVT_IMPERSONATION", "en", True),
    ("CBI/Police: Your Aadhaar is linked to money laundering case. Surrender Rs 50,000 or face arrest.", 1, "scam_govt_s2", "GOVT_IMPERSONATION", "en", True),
    ("Income Tax Department: Unpaid tax of Rs 2,45,000 detected. Pay immediately to avoid legal action.", 1, "scam_govt_s3", "GOVT_IMPERSONATION", "en", True),
    ("Customs: Your parcel contains illegal items. Pay Rs 10,000 fine or FIR will be filed.", 1, "scam_govt_s4", "GOVT_IMPERSONATION", "en", True),
    ("RBI Alert: Your account flagged for suspicious activity. Transfer funds to safe account immediately.", 1, "scam_govt_s5", "GOVT_IMPERSONATION", "en", True),
    ("Telecom Authority: Last warning — verify your SIM or it will be blocked permanently.", 1, "scam_govt_s6", "GOVT_IMPERSONATION", "en", True),

    # ═══════════════════════════════════════════════════════════════════════
    # SCAM: SOCIAL ENGINEERING / DELIVERY (label=1)
    # ═══════════════════════════════════════════════════════════════════════
    ("Hi dear, I found your number on Instagram. You seem very sweet. Let's be friends on WhatsApp.", 1, "scam_social_s1", "SOCIAL_ENGINEERING", "en", True),
    ("I am a US Army soldier. I have $5 million. I need your help to transfer. 50% will be yours.", 1, "scam_social_s2", "SOCIAL_ENGINEERING", "en", True),
    ("Your parcel from DHL is stuck at customs. Pay Rs 2,500 delivery charge: http://dhl-pay.xyz", 1, "scam_delivery_s1", "DELIVERY_SCAM", "en", True),
    ("India Post: Your package could not be delivered. Update address: http://indiapost-update.tk", 1, "scam_delivery_s2", "DELIVERY_SCAM", "en", True),
    ("FedEx: Package held due to unpaid fee. Pay Rs 500 at http://fedex-fee.ml to release.", 1, "scam_delivery_s3", "DELIVERY_SCAM", "en", True),
    ("BlueDart delivery failed. Reschedule at http://bluedart-redeliver.top before package returns.", 1, "scam_delivery_s4", "DELIVERY_SCAM", "en", True),
]

def main():
    out_path = "ai_training/evaluation/train/train_v3.csv"
    existing_path = "ai_training/evaluation/train/train_v2.csv"

    # Read existing
    existing = []
    with open(existing_path, 'r', encoding='utf-8') as f:
        reader = csv.DictReader(f)
        for row in reader:
            existing.append(row)

    # Existing groups
    existing_groups = {r['group'] for r in existing}

    # Build new
    new_rows = []
    for text, label, group, category, lang, synthetic in NEW_SAMPLES:
        if group in existing_groups:
            print(f"SKIP duplicate group: {group}")
            continue
        new_rows.append({
            'text': text,
            'label': str(label),
            'group': group,
            'category': category,
            'lang': lang,
            'synthetic': str(synthetic)
        })

    all_rows = existing + new_rows

    with open(out_path, 'w', encoding='utf-8', newline='') as f:
        writer = csv.DictWriter(f, fieldnames=['text', 'label', 'group', 'category', 'lang', 'synthetic'])
        writer.writeheader()
        writer.writerows(all_rows)

    # Stats
    labels = [int(r['label']) for r in all_rows]
    scam = sum(labels)
    legit = len(labels) - scam
    synth = sum(1 for r in all_rows if r.get('synthetic', '').lower() == 'true')
    real = len(all_rows) - synth

    print(f"\nDataset: {out_path}")
    print(f"Total: {len(all_rows)} (was {len(existing)})")
    print(f"Scam: {scam}, Legit: {legit}")
    print(f"Synthetic: {synth}, Real: {real}")
    print(f"Balance: {legit/len(all_rows)*100:.1f}% legit / {scam/len(all_rows)*100:.1f}% scam")

    # Category breakdown
    from collections import Counter
    cats = Counter(r['category'] for r in all_rows)
    print("\nCategory breakdown:")
    for cat, count in sorted(cats.items()):
        label_dist = Counter(int(r['label']) for r in all_rows if r['category'] == cat)
        print(f"  {cat:25s} {count:3d}  (legit={label_dist.get(0,0)} scam={label_dist.get(1,0)})")

if __name__ == "__main__":
    main()

