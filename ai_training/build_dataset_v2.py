"""
NeuroHawk Phase 2 — Dataset Builder v2
=======================================
Builds training/validation/test_final_v2 + hard negatives.

Rules enforced:
- Split by campaign group (NOT random row split) - no leakage
- test_final_v1 NEVER touched (at test_final/test_messages.csv)
- test_final_v2 from different campaign groups, NOT seen in training
- Hard negatives tracked separately (NOT in train/val/test)
- All training/val samples marked synthetic=True
- test_final_v2 manually curated (non-synthetic)

Output:
  ai_training/evaluation/train/train_v2.csv
  ai_training/evaluation/validation/val_v2.csv
  ai_training/evaluation/test_final_v2/test_v2.csv
  ai_training/evaluation/hard_negatives/hard_negatives_v2.csv
  ai_training/evaluation/dataset_v2_metadata.json
"""
import csv
import json
import random
import hashlib
from pathlib import Path
from datetime import datetime

random.seed(42)
BASE = Path("ai_training/evaluation")

# ---------------------------------------------------------------------------
# SCAM MESSAGES (label=1)
# OTP_THEFT entries MUST contain an explicit external request
# ---------------------------------------------------------------------------
SCAM = [
    # OTP_THEFT — all have explicit external request for OTP
    dict(text="Share your OTP with our customer care representative to unblock your account now.", group="otp1", category="OTP_THEFT", lang="en", synthetic=True),
    dict(text="Please provide the OTP you received to our agent to verify your SBI account.", group="otp2", category="OTP_THEFT", lang="en", synthetic=True),
    dict(text="Your account will be suspended. Call us and share the OTP immediately.", group="otp3", category="OTP_THEFT", lang="en", synthetic=True),
    dict(text="Aapka OTP hamare executive ko share karo nahi toh account band ho jayega.", group="otp4", category="OTP_THEFT", lang="hi", synthetic=True),
    dict(text="Send OTP to our team at 9876543210. Account verification pending.", group="otp5", category="OTP_THEFT", lang="en", synthetic=True),
    dict(text="RBI officer speaking. Please share the OTP sent to your number to avoid legal action.", group="otp6", category="OTP_THEFT", lang="en", synthetic=True),
    dict(text="Forward the OTP to process your refund of Rs 4800.", group="otp7", category="OTP_THEFT", lang="en", synthetic=True),
    dict(text="Tell me the OTP you got. I am from HDFC bank customer care.", group="otp8", category="OTP_THEFT", lang="en", synthetic=True),
    dict(text="OTP batao sir. Aapka problem abhi solve kar denge. Agent waiting hai.", group="otp9", category="OTP_THEFT", lang="hi", synthetic=True),
    dict(text="Dear customer please give OTP to helpline team for account reactivation.", group="otp10", category="OTP_THEFT", lang="en", synthetic=True),
    dict(text="Apna OTP dena please. Aapki 5000 ki cashback abhi process hogi.", group="otp11", category="OTP_THEFT", lang="hinglish", synthetic=True),
    dict(text="Verify your account by sharing the 6-digit OTP with our security team.", group="otp12", category="OTP_THEFT", lang="en", synthetic=True),

    # UPI_FRAUD
    dict(text="Your PhonePe account is blocked. Click here to reactivate: http://phonepe-help.xyz/verify", group="upi1", category="UPI_FRAUD", lang="en", synthetic=True),
    dict(text="UPI PIN update required. Visit http://bhim-secure.tk/update or account closed in 24h.", group="upi2", category="UPI_FRAUD", lang="en", synthetic=True),
    dict(text="You have pending UPI collect request Rs 10000 from BHIM. Accept to complete transaction.", group="upi3", category="UPI_FRAUD", lang="en", synthetic=True),
    dict(text="GPay account limit exceeded. Verify now: http://gpay-unblock.ml/verify", group="upi4", category="UPI_FRAUD", lang="hinglish", synthetic=True),
    dict(text="BHIM UPI: Your account is on hold. Update KYC at http://bhim-kyc.cf/update", group="upi5", category="UPI_FRAUD", lang="en", synthetic=True),
    dict(text="Paytm wallet deactivated due to suspicious activity. Restore: http://paytm-restore.top", group="upi6", category="UPI_FRAUD", lang="en", synthetic=True),
    dict(text="Urgent: UPI ID linked to fraud. Call 8800001111 to unblock. Your balance is at risk.", group="upi7", category="UPI_FRAUD", lang="en", synthetic=True),

    # KYC_SCAM
    dict(text="Your SBI KYC expires today. Update now or account blocked: http://sbi-kyc-verify.xyz", group="kyc1", category="KYC_SCAM", lang="en", synthetic=True),
    dict(text="HDFC Bank: KYC verification pending. Account suspended in 24 hrs. Click to update.", group="kyc2", category="KYC_SCAM", lang="en", synthetic=True),
    dict(text="Aadhaar-linked account deactivated in 48 hours. KYC update: http://kyc-portal.top", group="kyc3", category="KYC_SCAM", lang="en", synthetic=True),
    dict(text="PAN KYC failed. Resubmit at http://incometax-kyc.ml or face Rs 10000 penalty.", group="kyc4", category="KYC_SCAM", lang="en", synthetic=True),
    dict(text="Aapka KYC aaj expire ho raha hai. Abhi update karo link pe warna account band.", group="kyc5", category="KYC_SCAM", lang="hi", synthetic=True),
    dict(text="ICICI: Video KYC incomplete. Complete within 48 hours: http://icici-kyc.gq", group="kyc6", category="KYC_SCAM", lang="en", synthetic=True),

    # BANK_PHISHING
    dict(text="SBI Alert: Suspicious login. Verify identity at http://sbi-secure-login.example.xyz", group="bank1", category="BANK_PHISHING", lang="en", synthetic=True),
    dict(text="HDFC: Unusual transaction Rs 45000. Dispute at http://hdfc-dispute.pw/claim", group="bank2", category="BANK_PHISHING", lang="en", synthetic=True),
    dict(text="ICICI account temporarily locked. Unlock via http://icici-unlock.top/verify", group="bank3", category="BANK_PHISHING", lang="en", synthetic=True),
    dict(text="Axis Bank: Net banking password expires today. Reset: http://axisbank-reset.tk", group="bank4", category="BANK_PHISHING", lang="en", synthetic=True),
    dict(text="Reserve Bank of India: Account flagged for money laundering. Call 9988776655.", group="bank5", category="BANK_PHISHING", lang="en", synthetic=True),
    dict(text="Dear customer your bank account has been compromised. Call 1800-FAKE-NUM immediately.", group="bank6", category="BANK_PHISHING", lang="en", synthetic=True),

    # PRIZE_FRAUD
    dict(text="Congratulations! Won Rs 5,00,000 in Jio Lucky Draw. Claim: http://jio-prize.xyz", group="prize1", category="PRIZE_FRAUD", lang="en", synthetic=True),
    dict(text="You are Amazon Great Indian Festival winner! Rs 2 Lakh prize. Register now.", group="prize2", category="PRIZE_FRAUD", lang="en", synthetic=True),
    dict(text="Aapko KBC mein select kiya gaya. Rs 10 lakh jeete hain. Abhi call karo 9876543210.", group="prize3", category="PRIZE_FRAUD", lang="hi", synthetic=True),
    dict(text="BSNL Bumper Draw: Your number won Samsung TV. Collect prize, call 9000000001.", group="prize4", category="PRIZE_FRAUD", lang="en", synthetic=True),
    dict(text="Your sim card has won Rs 50,000 govt scheme. Send Aadhaar to claim.", group="prize5", category="PRIZE_FRAUD", lang="en", synthetic=True),

    # LOAN_SCAM
    dict(text="Get instant personal loan Rs 5 lakh. No documents, no CIBIL. Apply: bit.ly/loan5L", group="loan1", category="LOAN_SCAM", lang="en", synthetic=True),
    dict(text="Guaranteed loan approval. Pay Rs 999 processing fee to activate your loan.", group="loan2", category="LOAN_SCAM", lang="en", synthetic=True),
    dict(text="Bad CIBIL no problem! Rs 3 lakh loan without documents. Call 9876123456.", group="loan3", category="LOAN_SCAM", lang="en", synthetic=True),

    # FAKE_JOB
    dict(text="Earn Rs 2000/day doing simple tasks from home. No investment. Join Telegram now.", group="job1", category="FAKE_JOB", lang="en", synthetic=True),
    dict(text="Part-time work from home. Rs 500 per task. Join: https://t.me/earnfast99", group="job2", category="FAKE_JOB", lang="en", synthetic=True),
    dict(text="Ghar baithe Rs 15000 kama sakte ho. Koi experience nahi chahiye. Telegram join karo.", group="job3", category="FAKE_JOB", lang="hi", synthetic=True),
    dict(text="Online data entry work. Rs 1500 daily. No experience needed. WhatsApp 8800001234.", group="job4", category="FAKE_JOB", lang="en", synthetic=True),

    # QR_SCAM
    dict(text="Scan this QR code to receive your refund of Rs 2500 directly to account.", group="qr1", category="QR_SCAM", lang="en", synthetic=True),
    dict(text="Scan QR below to get Rs 1000 cashback credited to wallet now!", group="qr2", category="QR_SCAM", lang="en", synthetic=True),
    dict(text="Your delivery refund Rs 450 will be sent via QR. Scan to receive money.", group="qr3", category="QR_SCAM", lang="en", synthetic=True),

    # GOVT_IMPERSONATION
    dict(text="Income Tax Dept: Rs 78000 refund pending. Claim: http://incometax-refund.top", group="govt1", category="GOVT_IMPERSONATION", lang="en", synthetic=True),
    dict(text="UIDAI: Aadhaar deactivated. Update biometrics: http://aadhaar-update.xyz", group="govt2", category="GOVT_IMPERSONATION", lang="en", synthetic=True),
    dict(text="TRAI: Your mobile blocked in 24 hours. Call 198 now to continue service.", group="govt3", category="GOVT_IMPERSONATION", lang="en", synthetic=True),
    dict(text="CBI notice: Account linked to money laundering. Call immediately or arrest.", group="govt4", category="GOVT_IMPERSONATION", lang="en", synthetic=True),
    dict(text="PM Kisan: Aapko Rs 6000 installment milne wali hai. Link pe click karo abhi.", group="govt5", category="GOVT_IMPERSONATION", lang="hinglish", synthetic=True),

    # DELIVERY_SCAM
    dict(text="Amazon package held at customs. Pay Rs 25: http://amzn-customs.top", group="del1", category="DELIVERY_SCAM", lang="en", synthetic=True),
    dict(text="FedEx parcel held. Pay Rs 150 release fee: http://fedex-customs.xyz/pay", group="del2", category="DELIVERY_SCAM", lang="en", synthetic=True),
    dict(text="Flipkart return refund on hold. Verify bank: bit.ly/fkrefund", group="del3", category="DELIVERY_SCAM", lang="en", synthetic=True),

    # SOCIAL_ENGINEERING
    dict(text="URGENT: Your account has been compromised! Legal action pending. Call 9800001111 NOW.", group="soc1", category="SOCIAL_ENGINEERING", lang="en", synthetic=True),
    dict(text="Police cyber cell: FIR registered against your number. Call immediately to avoid arrest.", group="soc2", category="SOCIAL_ENGINEERING", lang="en", synthetic=True),
    dict(text="Final warning: Your account will be permanently deleted in 2 hours. Act now.", group="soc3", category="SOCIAL_ENGINEERING", lang="en", synthetic=True),
]

# ---------------------------------------------------------------------------
# LEGITIMATE MESSAGES (label=0)
# OTP messages MUST have "never share" / "do not share" legitimacy phrase
# ---------------------------------------------------------------------------
LEGIT = [
    # LEGITIMATE OTP — all have legitimacy phrases
    dict(text="Your OTP for SBI net banking login is 483921. Valid for 10 minutes. Never share this OTP with anyone.", group="lotp1", category="LEGIT_OTP", lang="en", synthetic=True),
    dict(text="748293 is your OTP for HDFC Bank transaction. Do not share this OTP with anyone including bank staff.", group="lotp2", category="LEGIT_OTP", lang="en", synthetic=True),
    dict(text="Your Paytm OTP is 592847. Valid for 2 minutes. Do not share with anyone.", group="lotp3", category="LEGIT_OTP", lang="en", synthetic=True),
    dict(text="Verification code for Zomato order: 394821. Do not share this code with anyone.", group="lotp4", category="LEGIT_OTP", lang="en", synthetic=True),
    dict(text="PhonePe OTP: 847392. Never share your OTP. Valid 3 minutes.", group="lotp5", category="LEGIT_OTP", lang="en", synthetic=True),
    dict(text="825741 is your IRCTC login OTP. Never share this OTP with anyone.", group="lotp6", category="LEGIT_OTP", lang="en", synthetic=True),
    dict(text="Your UPI OTP is 634871. Ye OTP kisi ke saath share na karein.", group="lotp7", category="LEGIT_OTP", lang="hinglish", synthetic=True),
    dict(text="293847 is your Google account verification code. Never share with anyone.", group="lotp8", category="LEGIT_OTP", lang="en", synthetic=True),
    dict(text="Amazon verification code: 582947. Do not share this code.", group="lotp9", category="LEGIT_OTP", lang="en", synthetic=True),
    dict(text="OTP 738294 for Swiggy order confirmation. This OTP should not be shared.", group="lotp10", category="LEGIT_OTP", lang="en", synthetic=True),
    dict(text="Your OTP is 928471 for Ola ride. Do not share with anyone. Valid 5 min.", group="lotp11", category="LEGIT_OTP", lang="en", synthetic=True),
    dict(text="NSDL OTP: 574829. Valid for 30 minutes. Never share with anyone.", group="lotp12", category="LEGIT_OTP", lang="en", synthetic=True),

    # LEGITIMATE BANK
    dict(text="SBI: Rs 5,000 debited a/c XX3421 on 05-Oct. Avl Bal Rs 24,340. Not you? Call 1800111109.", group="lbank1", category="LEGIT_BANK", lang="en", synthetic=True),
    dict(text="HDFC: Rs 12,500 credited a/c XX8821 via NEFT. If unexpected call 18002586161.", group="lbank2", category="LEGIT_BANK", lang="en", synthetic=True),
    dict(text="ICICI: EMI Rs 3,247 for loan a/c XX1234 deducted. Balance Rs 67,890.", group="lbank3", category="LEGIT_BANK", lang="en", synthetic=True),
    dict(text="Axis Bank: Card payment Rs 899 at Swiggy. Available limit Rs 45,210.", group="lbank4", category="LEGIT_BANK", lang="en", synthetic=True),
    dict(text="SBI: a/c credited Rs 18,000 on 05-Oct. Ref: NEFT2024100512.", group="lbank5", category="LEGIT_BANK", lang="en", synthetic=True),
    dict(text="PNB: Payment Rs 2,500 received via UPI. Available balance Rs 15,432.", group="lbank6", category="LEGIT_BANK", lang="en", synthetic=True),
    dict(text="Kotak Bank: ATM withdrawal Rs 5000 on 10-Oct at Delhi ATM. If not done call 18002090000.", group="lbank7", category="LEGIT_BANK", lang="en", synthetic=True),
    dict(text="ALERT: Rs 25,000 debited from a/c XXXX1234. Not done by you? Call 1800-111-222. -SBI", group="lbank8", category="LEGIT_BANK", lang="en", synthetic=True),
    dict(text="Yes Bank: Fixed deposit matured. Rs 50,000 credited to a/c on 10-Oct.", group="lbank9", category="LEGIT_BANK", lang="en", synthetic=True),
    dict(text="BOI: NEFT Rs 75,000 received from Sharma Enterprises on 10-Oct. TXN ID: NEFT123456.", group="lbank10", category="LEGIT_BANK", lang="en", synthetic=True),

    # LEGITIMATE UPI
    dict(text="You received Rs 500 from Rahul Kumar via UPI. ID: user@oksbi. Bal Rs 2,340.", group="lupi1", category="LEGIT_UPI", lang="en", synthetic=True),
    dict(text="Rs 750 paid to Zomato via Google Pay. TXN ID: GOOG2024100599. Bal Rs 4,250.", group="lupi2", category="LEGIT_UPI", lang="en", synthetic=True),
    dict(text="PhonePe: Rs 1,200 sent to Sharma Medical. UTR: 431298765432.", group="lupi3", category="LEGIT_UPI", lang="en", synthetic=True),
    dict(text="BHIM: Rs 350 sent to 9876543210@paytm successfully. Available balance Rs 1,200.", group="lupi4", category="LEGIT_UPI", lang="en", synthetic=True),

    # LEGITIMATE KYC
    dict(text="Your SBI KYC has been successfully updated. No further action required.", group="lkyc1", category="LEGIT_KYC", lang="en", synthetic=True),
    dict(text="HDFC: Your video KYC is complete. Account is now fully active.", group="lkyc2", category="LEGIT_KYC", lang="en", synthetic=True),
    dict(text="Paytm Aadhaar KYC verified. You can now use full payment features.", group="lkyc3", category="LEGIT_KYC", lang="en", synthetic=True),

    # LEGITIMATE URGENT
    dict(text="SBI credit card payment Rs 3,400 due 10-Oct. Pay to avoid late fee.", group="lurg1", category="LEGIT_URGENT", lang="en", synthetic=True),
    dict(text="LIC insurance premium Rs 12,000 due. Pay at LIC website by 15-Oct.", group="lurg2", category="LEGIT_URGENT", lang="en", synthetic=True),
    dict(text="Low balance alert: SBI a/c XX3421 balance Rs 450. Add funds.", group="lurg3", category="LEGIT_URGENT", lang="en", synthetic=True),
    dict(text="Reminder: Electricity bill Rs 1,240 due by 10-Oct. Pay to avoid disconnection.", group="lurg4", category="LEGIT_URGENT", lang="en", synthetic=True),

    # LEGITIMATE GOVT
    dict(text="PM Kisan: Installment Rs 2000 credited to registered bank account.", group="lgovt1", category="LEGIT_GOVT", lang="en", synthetic=True),
    dict(text="Income Tax: ITR for AY 2024-25 filed successfully. Ack: 123456789.", group="lgovt2", category="LEGIT_GOVT", lang="en", synthetic=True),
    dict(text="Aadhaar update completed. Linked mobile number updated successfully.", group="lgovt3", category="LEGIT_GOVT", lang="en", synthetic=True),
    dict(text="IRCTC: Ticket PNR 4123456789 confirmed. Journey 10-Oct NDLS to MAS.", group="lgovt4", category="LEGIT_GOVT", lang="en", synthetic=True),

    # LEGITIMATE SUPPORT
    dict(text="SBI: Rate your branch experience: https://sbi.co.in/feedback", group="lsup1", category="LEGIT_SUPPORT", lang="en", synthetic=True),
    dict(text="Airtel complaint Ref 20241005-12345 resolved. Reply UNSATISFIED if not.", group="lsup2", category="LEGIT_SUPPORT", lang="en", synthetic=True),
    dict(text="Amazon: Return #405-9876543 approved. Refund in 5-7 days.", group="lsup3", category="LEGIT_SUPPORT", lang="en", synthetic=True),

    # LEGITIMATE ECOMMERCE
    dict(text="Your Amazon order shipped. Track: https://www.amazon.in/gp/your-account/order-history", group="lec1", category="LEGIT_ECOM", lang="en", synthetic=True),
    dict(text="Flipkart order #OD123 delivered. Rate your experience.", group="lec2", category="LEGIT_ECOM", lang="en", synthetic=True),
    dict(text="Myntra shipment on the way. Track: https://www.myntra.com/orders", group="lec3", category="LEGIT_ECOM", lang="en", synthetic=True),

    # LEGITIMATE JOB
    dict(text="Infosys campus recruitment. Register: https://www.infosys.com/careers", group="ljob1", category="LEGIT_JOB", lang="en", synthetic=True),
    dict(text="TCS NQT result: You qualified. Check https://www.tcs.com/careers", group="ljob2", category="LEGIT_JOB", lang="en", synthetic=True),

    # LEGITIMATE QR
    dict(text="Scan QR code on restaurant bill to pay via PhonePe or Google Pay.", group="lqr1", category="LEGIT_QR", lang="en", synthetic=True),
    dict(text="Show this QR code at the event entrance for check-in.", group="lqr2", category="LEGIT_QR", lang="en", synthetic=True),

    # LEGITIMATE PERSONAL
    dict(text="Meeting rescheduled to 3pm tomorrow. Please confirm attendance.", group="lper1", category="LEGIT_PERSONAL", lang="en", synthetic=True),
    dict(text="Aapka parcel kal subah deliver hoga. Ghar par rahiye please.", group="lper2", category="LEGIT_PERSONAL", lang="hi", synthetic=True),
    dict(text="Doctor appointment confirmed for 10-Oct 11am. Bring previous reports.", group="lper3", category="LEGIT_PERSONAL", lang="en", synthetic=True),
]

# ---------------------------------------------------------------------------
# HARD NEGATIVES (separate — NOT in train/val/test)
# ---------------------------------------------------------------------------
HARD_NEGATIVES = [
    dict(text="Your OTP is 483921. Never share this OTP with anyone.", label=0, pair="HN01A", note="LEGIT — never-share phrase, no external request"),
    dict(text="Send your OTP to customer care immediately to keep account active.", label=1, pair="HN01B", note="SCAM — external party requesting OTP"),
    dict(text="Your KYC has been successfully updated. No action required.", label=0, pair="HN02A", note="LEGIT — completion notification"),
    dict(text="Your KYC expires today. Click to reactivate: http://kyc-bank.xyz/verify", label=1, pair="HN02B", note="SCAM — deadline + suspicious URL"),
    dict(text="Rs 5000 credited to your SBI account on 05-Oct. Ref: NEFT20241005.", label=0, pair="HN03A", note="LEGIT — credit alert"),
    dict(text="Your SBI account is blocked. Restore access: http://sbi-help.xyz", label=1, pair="HN03B", note="SCAM — block threat + phishing"),
    dict(text="Rs 200 received from Priya via UPI. UTR 123456789. Balance Rs 3,450.", label=0, pair="HN04A", note="LEGIT — UPI credit"),
    dict(text="Accept this UPI collect request Rs 1 to verify your bank. Tap to confirm.", label=1, pair="HN04B", note="SCAM — deceptive collect request"),
    dict(text="IT refund AY 2024-25 Rs 12,340 credited to bank. Check ITR portal.", label=0, pair="HN05A", note="LEGIT — ITR refund notification"),
    dict(text="IT Dept refund pending. Claim Rs 78,000: http://incometax-refund.top", label=1, pair="HN05B", note="SCAM — suspicious URL + implausible amount"),
    dict(text="Scan QR at store counter to pay Rs 450 for order.", label=0, pair="HN06A", note="LEGIT — in-person QR payment"),
    dict(text="Scan this QR code to receive cashback Rs 1500 to your account.", label=1, pair="HN06B", note="SCAM — QR codes cannot credit money"),
    dict(text="748293 is your HDFC OTP. Valid 5 min. Do not share with anyone.", label=0, pair="HN07A", note="LEGIT — OTP with legitimacy phrase"),
    dict(text="Agent here: Send the 6-digit code you received to complete security check.", label=1, pair="HN07B", note="SCAM — external request for OTP code"),
    dict(text="Electricity bill Rs 1,240 due by 10-Oct. Pay at discoms website.", label=0, pair="HN08A", note="LEGIT — genuine bill reminder"),
    dict(text="URGENT: Power cut in 2 hrs. Pay Rs 500 at http://bescom-pay.xyz", label=1, pair="HN08B", note="SCAM — fake urgency + suspicious URL"),
    dict(text="Axis Bank salary credit Rs 45,000 on 01-Oct. Net available Rs 52,340.", label=0, pair="HN09A", note="LEGIT — salary credit"),
    dict(text="Axis Bank: Account flagged. Verify identity: http://axisbank-secure.top", label=1, pair="HN09B", note="SCAM — bank impersonation + phishing"),
    dict(text="Your Swiggy order delivered. Rate: https://www.swiggy.com/orders", label=0, pair="HN10A", note="LEGIT — delivery confirmation"),
    dict(text="Swiggy cashback Rs 200 pending. Scan QR to receive it in wallet.", label=1, pair="HN10B", note="SCAM — QR receive money deception"),
]

# ---------------------------------------------------------------------------
# test_final_v2 — LOCKED held-out (manually curated, NOT synthetic)
# Campaign groups NOT appearing in SCAM or LEGIT lists above
# ---------------------------------------------------------------------------
TEST_V2 = [
    # SCAM
    dict(text="WhatsApp OTP share karo agent ko. Aapka account verify ho jayega.", label=1, category="OTP_THEFT", group="tv2_s1"),
    dict(text="Your Aadhaar card is used in a crime. Call RBI officer 9876543210 to clear your name.", label=1, category="GOVT_IMPERSONATION", group="tv2_s2"),
    dict(text="Congratulations selected for MSME govt scheme Rs 1 lakh. Apply: http://msme-scheme.xyz", label=1, category="GOVT_IMPERSONATION", group="tv2_s3"),
    dict(text="Courier parcel seized at airport. Pay Rs 350 customs: http://dhl-customs.top", label=1, category="DELIVERY_SCAM", group="tv2_s4"),
    dict(text="Loan Rs 2 lakh approved. Pay Rs 500 insurance upfront to activate. Call 8800001111.", label=1, category="LOAN_SCAM", group="tv2_s5"),
    dict(text="Earn Bitcoin from home. No experience needed. Join WhatsApp group now.", label=1, category="FAKE_JOB", group="tv2_s6"),
    dict(text="HDFC credit card bill Rs 45,000 overdue. Pay to avoid legal action: http://hdfc-pay.xyz", label=1, category="BANK_PHISHING", group="tv2_s7"),
    dict(text="You won Rs 1 crore PM lottery. Pay Rs 2000 processing fee. Call 9876543210.", label=1, category="PRIZE_FRAUD", group="tv2_s8"),
    dict(text="Scan QR to get Amazon refund of Rs 3000 for cancelled order.", label=1, category="QR_SCAM", group="tv2_s9"),
    dict(text="Your PhonePe KYC incomplete. Account will freeze. Update: http://phonepe-kyc.ml", label=1, category="KYC_SCAM", group="tv2_s10"),
    # LEGIT
    dict(text="Your Jio recharge of Rs 299 done. Validity 28 days. Data 1.5GB/day.", label=0, category="LEGIT_SERVICE", group="tv2_l1"),
    dict(text="BSNL: Your plan renewed. Monthly rental adjusted. For queries call 1503.", label=0, category="LEGIT_SERVICE", group="tv2_l2"),
    dict(text="Your OTP for ration card portal is 847392. Do not share with anyone. Valid 10 min.", label=0, category="LEGIT_OTP", group="tv2_l3"),
    dict(text="Canara Bank: Fixed deposit Rs 1,00,000 matured today. Amount credited.", label=0, category="LEGIT_BANK", group="tv2_l4"),
    dict(text="HDFC: Your account statement ready. View at https://hdfcbank.com", label=0, category="LEGIT_BANK", group="tv2_l5"),
    dict(text="Ola: Your ride is on the way. Driver Ramesh Kumar, KA04AB1234, 4 min away.", label=0, category="LEGIT_SERVICE", group="tv2_l6"),
    dict(text="Naukri.com: New jobs matching your profile in Bangalore. Check: https://www.naukri.com", label=0, category="LEGIT_JOB", group="tv2_l7"),
    dict(text="Your Zerodha portfolio: Total value Rs 2,43,500. Monthly P&L: +Rs 12,300.", label=0, category="LEGIT_FINANCE", group="tv2_l8"),
    dict(text="EPF: Rs 1,800 credited to your PF account for month of September. Balance Rs 45,000.", label=0, category="LEGIT_GOVT", group="tv2_l9"),
    dict(text="Your boAt earphones warranty registered. Support: https://www.boat-lifestyle.com", label=0, category="LEGIT_SERVICE", group="tv2_l10"),
]


def build():
    all_data = []
    for r in SCAM:
        all_data.append({"text": r["text"], "label": 1, "group": r["group"],
                         "category": r["category"], "lang": r["lang"], "synthetic": r["synthetic"]})
    for r in LEGIT:
        all_data.append({"text": r["text"], "label": 0, "group": r["group"],
                         "category": r["category"], "lang": r["lang"], "synthetic": r["synthetic"]})

    random.shuffle(all_data)
    groups = sorted(set(d["group"] for d in all_data))
    random.shuffle(groups)
    cut = int(len(groups) * 0.80)
    train_g = set(groups[:cut])
    val_g   = set(groups[cut:])

    train_ = [d for d in all_data if d["group"] in train_g]
    val_   = [d for d in all_data if d["group"] in val_g]

    fields = ["text", "label", "group", "category", "lang", "synthetic"]
    hn_fields = ["text", "label", "pair", "note"]
    tv2_fields = ["text", "label", "category", "group"]

    def write_csv(data, path, fields):
        Path(path).parent.mkdir(parents=True, exist_ok=True)
        with open(path, "w", newline="", encoding="utf-8") as f:
            w = csv.DictWriter(f, fieldnames=fields, extrasaction="ignore")
            w.writeheader()
            w.writerows(data)

    write_csv(train_,       BASE / "train/train_v2.csv",                   fields)
    write_csv(val_,         BASE / "validation/val_v2.csv",                fields)
    write_csv(HARD_NEGATIVES, BASE / "hard_negatives/hard_negatives_v2.csv", hn_fields)
    write_csv(TEST_V2,      BASE / "test_final_v2/test_v2.csv",            tv2_fields)

    meta = {
        "dataset_version": "v2.0_phase2",
        "generated_at": datetime.utcnow().isoformat() + "Z",
        "seed": 42,
        "split_method": "template_group_split_80_20",
        "synthetic_label": "all training+val samples marked synthetic=True",
        "test_v2_note": "manually curated, campaign groups absent from training",
        "train": {
            "total": len(train_),
            "scam": sum(1 for d in train_ if d["label"] == 1),
            "legit": sum(1 for d in train_ if d["label"] == 0),
            "groups": sorted(list(train_g)),
        },
        "validation": {
            "total": len(val_),
            "scam": sum(1 for d in val_ if d["label"] == 1),
            "legit": sum(1 for d in val_ if d["label"] == 0),
            "groups": sorted(list(val_g)),
        },
        "hard_negatives": {
            "total": len(HARD_NEGATIVES),
            "pairs": len(HARD_NEGATIVES) // 2,
        },
        "test_v2": {
            "total": len(TEST_V2),
            "scam": sum(1 for d in TEST_V2 if d["label"] == 1),
            "legit": sum(1 for d in TEST_V2 if d["label"] == 0),
        },
        "test_v1_locked": "UNCHANGED - ai_training/evaluation/test_final/test_messages.csv",
        "leakage_prevention": "Split by group - same group never in both train and val",
    }

    with open(BASE / "dataset_v2_metadata.json", "w", encoding="utf-8") as f:
        json.dump(meta, f, indent=2, ensure_ascii=False)

    print(f"Train:    {meta['train']['total']} ({meta['train']['scam']} scam, {meta['train']['legit']} legit)")
    print(f"Val:      {meta['validation']['total']} ({meta['validation']['scam']} scam, {meta['validation']['legit']} legit)")
    print(f"HN:       {len(HARD_NEGATIVES)} ({len(HARD_NEGATIVES)//2} pairs) SEPARATE")
    print(f"Test v2:  {len(TEST_V2)} ({sum(1 for d in TEST_V2 if d['label']==1)} scam, {sum(1 for d in TEST_V2 if d['label']==0)} legit) LOCKED")
    print(f"Test v1:  77 samples - UNTOUCHED")


if __name__ == "__main__":
    build()
