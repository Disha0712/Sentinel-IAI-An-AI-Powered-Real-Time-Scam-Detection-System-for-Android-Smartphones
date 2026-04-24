"""
generate_test_qrcodes.py — Generate test QR codes for SentinelX testing.

Usage:
    python generate_test_qrcodes.py

Outputs:
    qrcases/*.png — QR code images
    qrcases/meta.json — metadata with expected labels and categories
"""

import json
import os

try:
    import qrcode
except ImportError:
    print("❌ Install qrcode: pip install qrcode[pil]")
    exit(1)

CASES = [
    # Malicious URLs
    {
        "label": "malicious_ip",
        "expected": "scam",
        "category": "PHISHING_LINK",
        "text": "http://192.168.1.123/confirm?u=abc&token=sk3R",
        "reason": "IP address in URL, suspicious query parameters"
    },
    {
        "label": "malicious_obfuscated",
        "expected": "scam",
        "category": "PHISHING_LINK",
        "text": "https://sbi-secure-update.xyz/kyc/verify?user=12345&action=confirm",
        "reason": "Suspicious TLD (.xyz), impersonates bank"
    },
    {
        "label": "malicious_shortened",
        "expected": "scam",
        "category": "PHISHING_LINK",
        "text": "https://bit.ly/3xMalicious",
        "reason": "Shortened URL hiding destination"
    },
    {
        "label": "malicious_long_path",
        "expected": "scam",
        "category": "PHISHING_LINK",
        "text": "http://100.24.55.12/login.php?redirect=https://google.com&stealcreds=true",
        "reason": "IP host, .php endpoint, credential theft params"
    },
    {
        "label": "phishing_government",
        "expected": "scam",
        "category": "SOCIAL_ENGINEERING",
        "text": "https://gov-subsidy-claim.online/apply?aadhar=required",
        "reason": "Fake government scheme, suspicious TLD"
    },

    # OTP in QR
    {
        "label": "otp_in_text",
        "expected": "scam",
        "category": "OTP_SCAM",
        "text": "Your OTP is 123456. Do not share it with anyone. If you did not request this, call 18001234567",
        "reason": "Contains OTP pattern"
    },
    {
        "label": "otp_bank_verification",
        "expected": "scam",
        "category": "OTP_SCAM",
        "text": "SBI Alert: OTP for Rs.49999 transfer is 789012. If not initiated by you, share this code to cancel.",
        "reason": "Social engineering to share OTP"
    },

    # UPI/Payment scams
    {
        "label": "upi_scam",
        "expected": "scam",
        "category": "UPI_FRAUD",
        "text": "upi://pay?pa=scammer@ybl&pn=Cashback&am=1&tn=Send-Re1-Get-5000",
        "reason": "UPI deep link with cashback lure"
    },

    # Benign QR codes
    {
        "label": "benign_contact",
        "expected": "legit",
        "category": "SAFE",
        "text": "MECARD:N:John Doe;TEL:+11234567890;;",
        "reason": "Standard contact card"
    },
    {
        "label": "benign_wifi",
        "expected": "legit",
        "category": "SAFE",
        "text": "WIFI:T:WPA;S:HomeNetwork;P:password123;;",
        "reason": "Standard WiFi credentials"
    },
    {
        "label": "benign_url",
        "expected": "legit",
        "category": "SAFE",
        "text": "https://www.google.com/maps/place/Bangalore",
        "reason": "Legitimate Google Maps URL"
    },
    {
        "label": "benign_text",
        "expected": "legit",
        "category": "SAFE",
        "text": "Meeting at 3 PM in conference room B. Bring the project reports.",
        "reason": "Plain benign text"
    },
]


def main():
    os.makedirs("qrcases", exist_ok=True)
    meta = []

    for i, case in enumerate(CASES):
        filename = f"qrcases/{i:02d}_{case['label']}.png"

        qr = qrcode.QRCode(version=1, box_size=10, border=4)
        qr.add_data(case["text"])
        qr.make(fit=True)
        img = qr.make_image(fill_color="black", back_color="white")
        img.save(filename)

        meta.append({
            "file": filename,
            "text": case["text"],
            "expected_label": case["expected"],
            "expected_category": case["category"],
            "reason": case["reason"],
        })
        print(f"   ✅ {filename} — {case['label']} ({case['expected']})")

    with open("qrcases/meta.json", "w") as f:
        json.dump(meta, f, indent=2)

    scam_count = sum(1 for c in CASES if c["expected"] == "scam")
    legit_count = sum(1 for c in CASES if c["expected"] == "legit")
    print(f"\n✅ Generated {len(CASES)} QR test cases ({scam_count} scam, {legit_count} legit)")
    print(f"   Metadata: qrcases/meta.json")


if __name__ == "__main__":
    main()
