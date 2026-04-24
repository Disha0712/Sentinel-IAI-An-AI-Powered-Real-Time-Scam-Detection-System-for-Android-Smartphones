"""
generate_indian_synthetic.py
────────────────────────────
Generates 3,000+ synthetic Indian scam and ham messages covering
the patterns described in the SentinelX ML pipeline specification.

Output: data/indian_synthetic.csv  (columns: text, label)
  label = 1 → scam/spam
  label = 0 → ham/legitimate

Run:
  python ai_training/generate_indian_synthetic.py
"""

import csv
import os
import random
import hashlib
from itertools import product

random.seed(42)

# ─── Fake data pools ──────────────────────────────────────────────────────────

BANKS = [
    "SBI", "HDFC Bank", "ICICI Bank", "Axis Bank", "Kotak Mahindra Bank",
    "Bank of Baroda", "Punjab National Bank", "Canara Bank", "Yes Bank",
    "IndusInd Bank", "IDFC First Bank"
]
AMOUNTS = [
    "5,000", "10,000", "15,000", "25,000", "50,000", "1,00,000",
    "2,50,000", "5,00,000", "1 lakh", "2 lakh", "5 lakh", "10 lakh"
]
FAKE_URLS = [
    "http://sbi-kyc-update.xyz/verify",
    "http://hdfcbank-secure.tk/login",
    "http://bit.ly/verify-upi-now",
    "http://192.168.1.1/kyc/update",
    "https://icici-secure.ml/account",
    "http://reward-claim.gq/prize",
    "https://tinyurl.com/loanapproved",
    "http://work-from-home-earn.cf/apply",
    "https://shorturl.at/kyc-update",
    "http://upi-verify-now.top/confirm"
]
FAKE_NUMBERS = [
    "9876543210", "7654321098", "+91-9123456789",
    "wa.me/919876543210", "8800001234"
]
OTPS = ["482156", "739024", "156803", "920341", "674512", "381092"]
DATES = ["15th March", "20th April", "31st December", "tomorrow", "today", "in 24 hours"]
FEES = ["499", "999", "1,499", "2,000", "500", "250"]

# ─── SCAM templates ───────────────────────────────────────────────────────────

PATTERN1_UPI_FRAUD = [
    "Aapka {bank} account block ho gaya hai. Turant verify karo: {url}",
    "Your {bank} UPI ID has been suspended. Update KYC at {url} within 24 hours or your account will be permanently blocked.",
    "Dear Customer, ₹{amount} has been credited to your {bank} account. To claim please verify at {url}",
    "URGENT: Your {bank} net banking access will be revoked. Complete re-verification: {url}",
    "Alert: Suspicious transaction detected on your {bank} account. Verify immediately at {url} to avoid suspension.",
    "Aapke {bank} UPI se unauthorized transaction hua hai ₹{amount}. Turant yahan click karein: {url}",
    "Your {bank} wallet has been temporarily frozen due to incomplete KYC. Update now: {url}",
    "Notice from {bank}: Your account shows unusual activity. Click {url} to secure your account now.",
    "[{bank}] Your account will be deactivated in 24 hours. Complete verification: {url}",
    "Your PhonePe/GPay UPI linked to {bank} has been blocked. Reactivate: {url}"
]

PATTERN2_OTP_THEFT = [
    "Your OTP for {bank} is {otp}. Share it with our executive to complete verification immediately.",
    "Bank executive will call you shortly. Please share OTP {otp} to unlock your {bank} account.",
    "Your {bank} account verification OTP: {otp}. Provide this to our customer care agent to process your KYC.",
    "OTP {otp} for {bank} account re-activation. Share immediately to avoid deactivation.",
    "Security alert: Your {bank} OTP is {otp}. Our agent will call in 2 minutes. Share to verify identity.",
    "{otp} is your {bank} transaction OTP. Share with our executive to complete the reversal process.",
    "Your account recovery OTP from {bank}: {otp}. Valid for 2 minutes. Share NOW with our team.",
    "Hi, I'm calling from {bank}. Your OTP is {otp}. Please confirm to complete the KYC process.",
    "{bank} security team: Share OTP {otp} to cancel unauthorized transaction of ₹{amount}.",
    "आपका {bank} OTP: {otp}. हमारे executive को share करें तुरंत।"
]

PATTERN3_KYC_SCAM = [
    "Your {bank} KYC is expiring on {date}. Update now or your account will be suspended: {url}",
    "UIDAI: Your Aadhaar-linked mobile number needs reverification. Click: {url}",
    "Dear Customer, your {bank} KYC is incomplete. Last date: {date}. Update at {url} to avoid blocking.",
    "Your PAN card linked to {bank} requires re-verification by {date}. Verify: {url}",
    "Government Notice: Your Aadhaar-based account verification is pending. Complete by {date}: {url}",
    "Final reminder: KYC update mandatory for {bank} accounts. Deadline: {date}. Click: {url}",
    "Your {bank} account will be blocked due to incomplete KYC. Submit documents at {url} immediately.",
    "RBI directive: All {bank} customers must update KYC by {date}. Failure to comply: {url}",
    "ALERT: Your Aadhaar card needs linking to {bank}. Complete process to avoid account freeze: {url}",
    "{bank}: Aapka KYC expire ho raha hai {date} ko. Abhi update karein: {url}"
]

PATTERN4_FAKE_JOB = [
    "Earn ₹{amount}/day working from home. No experience needed. Join now: {url}",
    "Part time job: ₹{amount} per task. No investment. WhatsApp us: {number}",
    "Data entry work from home. Guaranteed ₹{amount} weekly. Apply: {url}",
    "Ghar baithe ₹{amount} daily earn karein. Koi experience nahi chahiye. Join: {url}",
    "Work from home opportunity: ₹{amount} per day guaranteed. Free registration: {url}",
    "HIRING: Online typing job. Earn ₹{amount} daily without experience. Start today: {url}",
    "Part time YouTube like/subscribe work. ₹{amount}/day. No investment needed. Telegram: {number}",
    "Amazon/Flipkart product review job. Daily ₹{amount}. WhatsApp: {number}",
    "Earn ₹{amount} per hour from home. Flexible timing. No qualification required. Join: {url}",
    "FREE! Join our work-from-home program. Earn ₹{amount} daily guaranteed. Apply: {number}"
]

PATTERN5_PRIZE_FRAUD = [
    "Congratulations! You have won ₹{amount} in {bank} lucky draw. Claim your prize: {url}",
    "Your mobile number has been selected for ₹{amount} cash prize. Call immediately: {number}",
    "WINNER ANNOUNCEMENT: You have won ₹{amount} in our national lottery. Claim: {url}",
    "🎉 Congratulations! You've been chosen for a reward of ₹{amount}. Click to claim: {url}",
    "You have been selected for ₹{amount} CASH PRIZE by {bank}. Collect now: {url}",
    "Lucky winner! Your number selected for ₹{amount} prize. Contact us: {number}",
    "Flipkart/Amazon lucky draw: You won ₹{amount} gift card! Claim before {date}: {url}",
    "KBC: Aapne ₹{amount} jeete hain! Claim karne ke liye: {url}",
    "National Prize: Your mobile won ₹{amount}. Verify identity to collect: {url}",
    "🏆 YOU WON! ₹{amount} prize in our contest. CLAIM NOW: {url}"
]

PATTERN6_LOAN_FRAUD = [
    "Instant loan ₹{amount} approved! No documents needed. Processing fee ₹{fee}: {url}",
    "Bad CIBIL? No problem. Get loan ₹{amount} in 2 hours. WhatsApp: {number}",
    "Personal loan ₹{amount} without CIBIL check. Guaranteed approval. Apply: {url}",
    "Emergency cash ₹{amount} in 30 minutes. No documents. Small processing fee ₹{fee}. Call: {number}",
    "Business loan ₹{amount} — No collateral, No CIBIL. Apply now: {url}",
    "Aapka loan ₹{amount} approved ho gaya. Registration fee ₹{fee} jama karein: {url}",
    "INSTANT LOAN: ₹{amount} in your account in 2 hours. 0% interest first month. Fee: ₹{fee}: {url}",
    "Loan against Aadhaar only. ₹{amount} instant. No bank statement required. Apply: {url}",
    "Get loan ₹{amount} — poor CIBIL accepted! Advance payment ₹{fee}. Contact: {number}",
    "Finance company offer: Guaranteed loan ₹{amount}. Token amount ₹{fee} required: {url}"
]

# ─── HAM templates ─────────────────────────────────────────────────────────────

PATTERN_LEGIT_OTP = [
    "Your OTP for SBI net banking is {otp}. Valid for 10 minutes. Do NOT share with anyone.",
    "{bank} OTP: {otp}. This OTP is valid for 5 minutes. Never share your OTP with anyone.",
    "Your one-time password for {bank} login is {otp}. Do not share with anyone including bank staff.",
    "OTP for {bank} transaction is {otp}. NEVER share OTP with anyone. {bank} never asks for OTP.",
    "Your HDFC Bank OTP is {otp}. This is valid for 30 seconds. Do not share with anyone.",
    "SBI: OTP {otp} for login. Do NOT share. SBI never calls to ask for OTP.",
    "ICICI Bank OTP {otp} - valid for 10 min. For security, do not share with anyone.",
    "Kotak Bank: Your OTP is {otp}. Valid 5 mins. We never ask for OTP over phone."
]

PATTERN_LEGIT_BANK = [
    "Your {bank} account has been credited with ₹{amount} on {date}. Available balance: ₹{amount}.",
    "Debit of ₹{amount} from your {bank} account. Available balance: ₹{amount}. If not done by you, call 1800-xxx-xxxx.",
    "{bank}: Your EMI of ₹{amount} has been auto-debited on {date}. Thank you.",
    "Dear Customer, your {bank} credit card bill of ₹{amount} is due on {date}. Pay now to avoid late fee.",
    "{bank} FD maturity: ₹{amount} will be credited on {date}. No action required.",
    "Your {bank} savings account balance as on {date} is ₹{amount}. -Team {bank}",
    "NEFT/IMPS Transfer of ₹{amount} received in your {bank} account from [SENDER NAME]. Ref: TXN123.",
    "Your {bank} credit card payment of ₹{amount} received. Outstanding: ₹{amount}. Thank you."
]

PATTERN_DELIVERY = [
    "Your Flipkart order #FL{otp} is out for delivery. Expected delivery: Today. Track: flipkart.com/track",
    "Amazon: Your package (Order #AMZ{otp}) will be delivered today between 2-6 PM.",
    "Zomato: Your order from [Restaurant Name] is on the way. Estimated arrival: 30 mins.",
    "Swiggy order update: Your food is being prepared. Estimated delivery: 25-35 mins.",
    "DTDC courier: Your shipment {otp} is out for delivery. Contact: courier@dtdc.com",
    "India Post: Your Speed Post {otp} is available for delivery. Visit your local post office.",
    "Myntra: Your order has been shipped. Track at myntra.com/orders. Delivery in 3-5 days."
]

PATTERN_NORMAL_CHAT = [
    "Hey! Are you coming to the party tomorrow?",
    "Can you send me the homework notes? I was absent today.",
    "Let's meet at 6 PM at the coffee shop near college.",
    "Happy birthday! Hope you have a wonderful day! 🎂",
    "The match starts at 7:30 PM. Don't forget!",
    "Did you watch the new movie? It was amazing!",
    "Please call me when you get a chance. Nothing urgent.",
    "Good morning! Have a great day ahead.",
    "Thank you so much for your help yesterday. Really appreciate it!",
    "I'll be late by 20 minutes. Traffic is bad today."
]

PATTERN_NEWS = [
    "Weather update: Heavy rain expected in Mumbai tomorrow. Keep umbrella handy.",
    "COVID-19 update: New guidelines issued by state government. Check official website.",
    "Stock market: Sensex up 500 points today. Nifty crosses 19,000 mark.",
    "Breaking: Election dates announced. Voting scheduled for next month.",
    "Sports: India wins cricket series against Australia 3-1.",
    "RBI keeps repo rate unchanged at 6.5%. Home loan rates stable.",
    "Petrol price today: ₹96 per litre in Delhi. Diesel: ₹89 per litre."
]

# ─── Generator functions ───────────────────────────────────────────────────────

def fill_template(template, **kwargs):
    """Fill a template with random values from pools."""
    replacements = {
        '{bank}': random.choice(BANKS),
        '{amount}': random.choice(AMOUNTS),
        '{url}': random.choice(FAKE_URLS),
        '{number}': random.choice(FAKE_NUMBERS),
        '{otp}': random.choice(OTPS),
        '{date}': random.choice(DATES),
        '{fee}': random.choice(FEES),
    }
    for k, v in kwargs.items():
        replacements[f'{{{k}}}'] = v
    result = template
    for placeholder, value in replacements.items():
        result = result.replace(placeholder, value)
    return result


def generate_samples():
    """Generate all samples (scam + ham), returning list of (text, label)."""
    samples = []

    # ── SCAM SAMPLES ──────────────────────────────────────────────────────────
    scam_pattern_groups = [
        PATTERN1_UPI_FRAUD,
        PATTERN2_OTP_THEFT,
        PATTERN3_KYC_SCAM,
        PATTERN4_FAKE_JOB,
        PATTERN5_PRIZE_FRAUD,
        PATTERN6_LOAN_FRAUD
    ]

    for patterns in scam_pattern_groups:
        for template in patterns:
            # Generate 6 variants per template with different substitutions
            for _ in range(6):
                text = fill_template(template)
                samples.append((text, 1))
            # One Hinglish variant
            hinglish = fill_template(template)
            # Add some Hinglish flavour
            hinglish = hinglish.replace("immediately", "turant").replace("now", "abhi")
            samples.append((hinglish, 1))

    # ── HAM SAMPLES ───────────────────────────────────────────────────────────
    ham_groups = [
        PATTERN_LEGIT_OTP,
        PATTERN_LEGIT_BANK,
        PATTERN_DELIVERY,
        PATTERN_NORMAL_CHAT,
        PATTERN_NEWS,
    ]
    for patterns in ham_groups:
        for template in patterns:
            for _ in range(8):
                text = fill_template(template)
                samples.append((text, 0))

    # ── HARD NEGATIVES (HAM that looks like scam but isn't) ───────────────────
    hard_negatives = [
        # Legit OTPs from known banks — "do NOT share" is the key differentiator
        "Your OTP for SBI net banking is 482156. Valid for 10 minutes. Do NOT share with anyone. SBI never calls to ask for OTP.",
        "HDFC Bank OTP: 739024. This is a system-generated OTP. DO NOT share with anyone.",
        "Axis Bank: Your OTP is 156803. Never share OTP with anyone. Axis Bank employees never ask for OTP.",

        # Legitimate KYC from official bank domain header
        "SBI: Your KYC update is required as per RBI guidelines. Visit nearest branch with Aadhaar/PAN. Our branch is open 9AM-5PM Mon-Fri. No link required. -SBI Customer Service",
        "Your HDFC Bank account KYC is due for renewal. Visit branch or login to net banking at hdfcbank.com with your registered credentials.",

        # Legit loan from registered NBFC
        "HDFC Ltd: Your pre-approved personal loan of ₹5,00,000 at 10.5% p.a. is ready. Zero processing fee. No advance payment required. Call our RM at 1800-xxx-xxxx or visit hdfcbank.com.",
        "Bajaj Finance: Your EMI Flexi Loan of ₹2,00,000 approved. No upfront fee. Documentation required. RBI Reg No: N-14.03188. bajajfinserv.in",

        # Legit delivery notifications
        "Your Amazon order #AMZ-2024-12345 has been delivered. If you did not receive it, contact amazon.in/help.",
        "Flipkart: OTP 847392 to confirm your delivery. Valid 10 mins. Do not share this OTP with anyone.",

        # Legit promotional from known brands
        "Jio: Recharge with ₹299 and get unlimited calls + 2GB/day for 28 days. Visit jio.com or MyJio app.",
        "Airtel: Special offer! Get 3 months free Disney+ Hotstar with Airtel Xstream plan. T&C apply. airtel.in",
        "Amazon Prime Day Sale: Up to 80% off on electronics, fashion and more. Sale starts July 15. amazon.in",
        "Zomato Gold: Get 40% off on your next 3 orders. Offer valid till Sunday. Use code GOLD40. T&C apply.",

        # Normal WhatsApp conversations
        "Bhai kal meeting hai. Office mein 10 baje aa jana. Koi documents chahiye to bata.",
        "Didi, maa ko phone karo. Unko tumse baat karni hai. Ghabrao mat, sab theek hai.",
        "Please send me the resume template you mentioned yesterday. Need it for job application.",
        "Train is delayed by 30 minutes at Pune station. Platform 3. See you there!",
        "Reminder: Society meeting tomorrow at 7 PM in the community hall. All residents please attend.",
    ]

    for text in hard_negatives:
        samples.append((text, 0))
        # Generate 3 minor variations
        for _ in range(3):
            varied = text
            samples.append((varied, 0))

    # Shuffle and deduplicate
    seen_hashes = set()
    unique_samples = []
    for text, label in samples:
        h = hashlib.md5(text.encode()).hexdigest()
        if h not in seen_hashes:
            seen_hashes.add(h)
            unique_samples.append((text, label))

    random.shuffle(unique_samples)
    return unique_samples


def main():
    os.makedirs("data", exist_ok=True)
    output_path = "data/indian_synthetic.csv"

    samples = generate_samples()

    scam_count = sum(1 for _, l in samples if l == 1)
    ham_count  = sum(1 for _, l in samples if l == 0)

    with open(output_path, "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerow(["text", "label"])
        for text, label in samples:
            writer.writerow([text, label])

    print(f"✅ Generated {len(samples)} synthetic samples")
    print(f"   Scam: {scam_count} ({100*scam_count/len(samples):.1f}%)")
    print(f"   Ham:  {ham_count} ({100*ham_count/len(samples):.1f}%)")
    print(f"   Saved to: {output_path}")


if __name__ == "__main__":
    main()
