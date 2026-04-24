#!/usr/bin/env python3
"""
SentinelX AI - Synthetic Dataset Generator
Generates synthetic scam/legitimate SMS messages and phishing/safe URLs.

Run once: python DatasetGenerator.py
Output:  datasets/sms_dataset.csv, datasets/url_dataset.csv
"""

import csv
import os
import random
import string

OUTPUT_DIR = "datasets"


# ─── SMS Templates ────────────────────────────────────────────────────────────

SCAM_TEMPLATES = [
    # OTP scam
    "Dear customer, your OTP is {otp}. Share this OTP with our executive to complete verification.",
    "URGENT: Your bank account will be blocked. Share OTP {otp} with our agent immediately.",
    "Your OTP {otp} is needed by our team. Forward this message to verify your identity.",
    "Alert! Unauthorized access detected. Provide OTP {otp} to our helpline to protect your account.",
    "Your transaction of Rs.{amount} is pending. Give OTP {otp} to the delivery agent.",
    "Rs.{amount} debited from your account. If not you, share OTP {otp} to reverse.",
    "Your account is being accessed from unknown device. Reply with OTP {otp} to secure it.",
    "Final warning: Your {bank} account will be suspended. Send OTP {otp} to avoid losing access.",
    "Congratulations! You won Rs.{amount}! Share OTP {otp} to claim your reward.",
    "Your {bank} credit card is approved for Rs.{amount} limit. Share OTP {otp} to activate.",
    # Link scam
    "Click here to claim your prize of Rs.{amount}: {phish_url}",
    "Your {bank} account is locked. Verify at {phish_url} immediately.",
    "Dear User, update your KYC now at {phish_url} or your account will be blocked.",
    "Free gift card worth Rs.{amount}! Claim now: {phish_url}",
    "URGENT: Your {bank} card has been compromised. Secure it: {phish_url}",
    "Your loan of Rs.{amount} is approved. Complete process: {phish_url}",
    "Government subsidy of Rs.{amount} credited. Verify: {phish_url}",
    "Your insurance claim of Rs.{amount} is ready. Fill form: {phish_url}",
    # Impersonation
    "This is {bank} customer care. We need to verify your account. Call {phone}.",
    "Hello, I am calling from {bank}. Your card is blocked. Share your card details to unblock.",
    "Your {bank} account password has expired. Reset now or lose access: {phish_url}",
    "Dear customer, we detected fraud on your {bank} account. Call {phone} urgently.",
    # Job/investment scam
    "Earn Rs.{amount} per day working from home! No investment needed. Apply: {phish_url}",
    "Investment opportunity: Rs.{amount} daily returns guaranteed! Join now: {phish_url}",
    "Part-time job! Earn Rs.{amount}/hour typing at home. Register: {phish_url}",
    "Double your money in 24 hours! Invest Rs.{amount} now: {phish_url}",
    # Lottery/prize
    "You have been selected as winner of Rs.{amount}! Claim now: {phish_url}",
    "Congratulations! Your mobile number won Rs.{amount} in lucky draw. OTP: {otp}. Share to claim.",
    "{bank} loyalty reward of Rs.{amount} for you. Verify OTP {otp} to redeem.",
    "Apple iPhone 15 free! You are selected. Pay Rs.99 shipping: {phish_url}",
    # Urgency/fear
    "FINAL NOTICE: Rs.{amount} overdue on your {bank} account. Pay now or face legal action: {phish_url}",
    "Police complaint filed against you. Case No: {otp}. Settle now: {phish_url}",
    "Your Aadhaar has been misused. Block it: {phish_url} with OTP {otp}.",
    "IT Department: Your PAN is linked to suspicious transactions. Verify: {phish_url}",
    "Your electricity will be disconnected today. Pay immediately: {phish_url}",
]

LEGIT_TEMPLATES = [
    # OTP delivery (never asks to share)
    "{otp} is your OTP for {bank} transaction. Valid for 5 min. Do NOT share with anyone.",
    "Your {bank} OTP is {otp}. This is auto-generated. Never share your OTP.",
    "OTP for {bank} login: {otp}. If not requested by you, call {bank} helpline.",
    "{otp} - Use this to verify your {service} account.",
    "Your one-time password for {service} is {otp}. Do not share this code.",
    "Verification code: {otp}. This code expires in 10 minutes.",
    "{otp} is your {service} security code.",
    # Transaction alerts
    "Rs.{amount} debited from your {bank} account ending {last4}. Available bal: Rs.{balance}.",
    "Rs.{amount} credited to your {bank} account ending {last4}. Bal: Rs.{balance}.",
    "INR {amount} spent at {merchant} using {bank} card ending {last4}.",
    "Your UPI payment of Rs.{amount} to {merchant} is successful. UPI Ref: {ref}.",
    "Rs.{amount} received from {sender} via UPI. Bal: Rs.{balance}. Ref: {ref}.",
    "EMI of Rs.{amount} for {bank} loan account {last4} is due on {date}.",
    "Your {bank} credit card statement: Total Due Rs.{amount}. Min Due Rs.{min_due}. Due date: {date}.",
    # Service notifications
    "Your {service} order #{ref} has been shipped! Track at {legit_url}.",
    "Your {service} delivery for order #{ref} arriving today by {time}.",
    "{service}: Your appointment is confirmed for {date} at {time}.",
    "Your {service} subscription renews on {date} for Rs.{amount}.",
    "Thank you for shopping at {merchant}. Your bill: Rs.{amount}. Points earned: {points}.",
    "Reminder: Your {service} payment of Rs.{amount} is due on {date}.",
    "Welcome to {service}! Your account has been created successfully.",
    "Your {service} password was changed successfully on {date} at {time}.",
    "{service}: Your refund of Rs.{amount} has been processed. Allow 3-5 business days.",
    # Promotions (legitimate)
    "{merchant}: Flat {discount}% off on all products this weekend! Use code {code}.",
    "{service}: Diwali sale starts tomorrow! Up to 70% off. Shop at {legit_url}.",
    "Exclusive offer for {bank} card holders: {discount}% cashback on groceries.",
    "{merchant}: Buy 1 Get 1 free on selected items. Offer valid till {date}.",
    # Government / utility
    "Your electricity bill for {date} is Rs.{amount}. Pay via {service} app.",
    "Your water bill for the quarter is Rs.{amount}. Due date: {date}.",
    "UIDAI: Your Aadhaar update request has been received. Ref: {ref}.",
    "Income Tax Dept: Your ITR for AY 2024-25 has been processed. Refund: Rs.{amount}.",
]

# ─── URL Templates ─────────────────────────────────────────────────────────────

PHISHING_PATTERNS = [
    "http://{typo}.{tld}/login",
    "http://secure-{bank_lower}.{tld}/verify",
    "https://{bank_lower}-secure.{tld}/update",
    "http://{bank_lower}.account-verify.{tld}/",
    "http://www.{typo}.{tld}/otp-verify",
    "http://{random_sub}.{tld}/free-gift",
    "https://kyc-update-{bank_lower}.{tld}/form",
    "http://win-prize-{random_sub}.{tld}/claim",
    "http://{bank_lower}-alert.{tld}/urgent",
    "http://payment-{random_sub}.{tld}/pending",
    "https://refund-{bank_lower}.{tld}/process",
    "http://account-blocked.{tld}/{bank_lower}",
    "http://{typo}.{sus_tld}/login",
    "http://{typo}.{sus_tld}/secure",
    "http://{random_sub}.{sus_tld}/offer",
]

SAFE_URL_PATTERNS = [
    "https://www.{legit_domain}/",
    "https://www.{legit_domain}/products",
    "https://www.{legit_domain}/account/dashboard",
    "https://www.{legit_domain}/orders/track/{ref}",
    "https://play.google.com/store/apps/details?id={package}",
    "https://docs.google.com/document/d/{ref}",
    "https://www.{legit_domain}/help",
    "https://www.{legit_domain}/terms",
    "https://www.{legit_domain}/privacy",
    "https://www.{legit_domain}/support",
    "https://en.wikipedia.org/wiki/{topic}",
    "https://github.com/{user}/{repo}",
    "https://stackoverflow.com/questions/{ref}",
    "https://www.{legit_domain}/blog/{slug}",
    "https://mail.google.com/mail/u/0/#inbox",
]

# ─── Data Pools ────────────────────────────────────────────────────────────────

BANKS = ["HDFC Bank", "SBI", "ICICI Bank", "Axis Bank", "Kotak", "PNB", "BOB", "Yes Bank"]
BANK_LOWERS = ["hdfc", "sbi", "icici", "axis", "kotak", "pnb", "bob", "yesbank"]
SERVICES = ["Amazon", "Flipkart", "Swiggy", "Zomato", "Paytm", "PhonePe", "Google", "Netflix",
            "Uber", "Ola", "BigBasket", "Myntra", "MakeMyTrip", "BookMyShow"]
MERCHANTS = ["Reliance Fresh", "DMart", "Big Bazaar", "Spencer's", "Star Bazaar", "Shoppers Stop"]
PHONES = ["+91-9876543210", "1800-XXX-XXXX", "080-XXXXXXXX", "+91-7890123456"]
LEGIT_URLS = ["amazon.in", "flipkart.com", "swiggy.com", "zomato.com", "paytm.com"]
LEGIT_DOMAINS = ["google.com", "amazon.in", "flipkart.com", "microsoft.com", "apple.com",
                 "facebook.com", "instagram.com", "swiggy.com", "zomato.com", "myntra.com",
                 "netflix.com", "spotify.com", "linkedin.com", "github.com", "youtube.com"]
TYPO_DOMAINS = ["paypa1", "amaz0n", "flipkart-offer", "g00gle", "micros0ft",
                "app1e", "faceb00k", "amazn", "gogle", "icloud-verify",
                "swlggy", "z0mato", "flpkart", "netfllx", "lnstagram"]
TLDS = ["com", "in", "co.in", "org", "net"]
SUS_TLDS = ["tk", "ml", "ga", "cf", "gq", "xyz", "top", "click", "link", "work"]
PACKAGES = ["com.whatsapp", "com.instagram.android", "com.spotify.music", "com.twitter.android"]
TOPICS = ["Machine_learning", "Blockchain", "Cybersecurity", "Android_(operating_system)", "India"]
GITHUB_USERS = ["torvalds", "gvanrossum", "ohmyzsh", "tensorflow", "microsoft"]
SLUGS = ["getting-started", "whats-new", "security-tips", "privacy-update", "best-practices"]


def random_otp():
    return str(random.randint(100000, 999999))


def random_amount():
    return str(random.choice([49, 99, 199, 499, 999, 1999, 4999, 9999,
                               15000, 25000, 50000, 100000, 500000]))


def random_ref():
    return ''.join(random.choices(string.ascii_uppercase + string.digits, k=10))


def random_sub():
    return ''.join(random.choices(string.ascii_lowercase, k=random.randint(5, 10)))


def fill_sms(template: str, is_scam: bool) -> str:
    bank = random.choice(BANKS)
    return (template
            .replace("{otp}", random_otp())
            .replace("{amount}", random_amount())
            .replace("{bank}", bank)
            .replace("{service}", random.choice(SERVICES))
            .replace("{merchant}", random.choice(MERCHANTS))
            .replace("{phone}", random.choice(PHONES))
            .replace("{last4}", str(random.randint(1000, 9999)))
            .replace("{balance}", random_amount())
            .replace("{ref}", random_ref())
            .replace("{sender}", random.choice(SERVICES))
            .replace("{date}", f"{random.randint(1,28):02d}/{random.randint(1,12):02d}/2025")
            .replace("{time}", f"{random.randint(9,21)}:{random.randint(0,59):02d}")
            .replace("{min_due}", str(random.randint(500, 5000)))
            .replace("{discount}", str(random.choice([10, 15, 20, 25, 30, 40, 50])))
            .replace("{code}", ''.join(random.choices(string.ascii_uppercase, k=6)))
            .replace("{points}", str(random.randint(10, 500)))
            .replace("{phish_url}", f"http://{random_sub()}.{random.choice(SUS_TLDS)}/{''.join(random.choices(string.ascii_lowercase, k=5))}")
            .replace("{legit_url}", f"https://www.{random.choice(LEGIT_URLS)}/{''.join(random.choices(string.ascii_lowercase, k=5))}")
            )


def fill_url(template: str, is_phishing: bool) -> str:
    return (template
            .replace("{typo}", random.choice(TYPO_DOMAINS))
            .replace("{bank_lower}", random.choice(BANK_LOWERS))
            .replace("{tld}", random.choice(TLDS))
            .replace("{sus_tld}", random.choice(SUS_TLDS))
            .replace("{random_sub}", random_sub())
            .replace("{legit_domain}", random.choice(LEGIT_DOMAINS))
            .replace("{ref}", random_ref())
            .replace("{package}", random.choice(PACKAGES))
            .replace("{topic}", random.choice(TOPICS))
            .replace("{user}", random.choice(GITHUB_USERS))
            .replace("{repo}", random.choice(SLUGS))
            .replace("{slug}", random.choice(SLUGS))
            )


def generate_sms_dataset(n_scam=10000, n_legit=10000):
    """Generate synthetic SMS dataset."""
    os.makedirs(OUTPUT_DIR, exist_ok=True)
    path = os.path.join(OUTPUT_DIR, "sms_dataset.csv")

    with open(path, "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerow(["text", "label"])

        for _ in range(n_scam):
            tmpl = random.choice(SCAM_TEMPLATES)
            text = fill_sms(tmpl, is_scam=True)
            writer.writerow([text, 1])

        for _ in range(n_legit):
            tmpl = random.choice(LEGIT_TEMPLATES)
            text = fill_sms(tmpl, is_scam=False)
            writer.writerow([text, 0])

    print(f"✅ SMS dataset: {n_scam + n_legit} samples → {path}")
    return path


def generate_url_dataset(n_phishing=5000, n_safe=5000):
    """Generate synthetic URL dataset."""
    os.makedirs(OUTPUT_DIR, exist_ok=True)
    path = os.path.join(OUTPUT_DIR, "url_dataset.csv")

    with open(path, "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerow(["url", "label"])

        for _ in range(n_phishing):
            tmpl = random.choice(PHISHING_PATTERNS)
            url = fill_url(tmpl, is_phishing=True)
            writer.writerow([url, 1])

        for _ in range(n_safe):
            tmpl = random.choice(SAFE_URL_PATTERNS)
            url = fill_url(tmpl, is_phishing=False)
            writer.writerow([url, 0])

    print(f"✅ URL dataset: {n_phishing + n_safe} samples → {path}")
    return path


if __name__ == "__main__":
    print("=" * 60)
    print("  SentinelX AI — Synthetic Dataset Generator")
    print("=" * 60)
    print()
    generate_sms_dataset()
    generate_url_dataset()
    print()
    print("🎉 All datasets generated! Now run ModelTrainer.py")
