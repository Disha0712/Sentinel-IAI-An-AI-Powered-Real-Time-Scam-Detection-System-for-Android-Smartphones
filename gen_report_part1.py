"""Part 1: Generate Minor Project Report - Front Matter + Chapters 1-4"""
from docx import Document
from docx.shared import Pt, Inches, Cm, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.oxml.ns import qn
import os

doc = Document()

# Page margins
for section in doc.sections:
    section.top_margin = Cm(2.54)
    section.bottom_margin = Cm(2.54)
    section.left_margin = Cm(3.81)
    section.right_margin = Cm(2.54)

style = doc.styles['Normal']
font = style.font
font.name = 'Times New Roman'
font.size = Pt(12)
style.paragraph_format.line_spacing = 1.5

def add_centered(text, size=18, bold=True, space_after=6):
    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    r = p.add_run(text)
    r.font.name = 'Times New Roman'
    r.font.size = Pt(size)
    r.bold = bold
    p.paragraph_format.space_after = Pt(space_after)
    return p

def add_heading_ch(text, level=1):
    if level == 1:
        p = doc.add_paragraph()
        p.alignment = WD_ALIGN_PARAGRAPH.LEFT
        r = p.add_run(text)
        r.font.name = 'Times New Roman'
        r.font.size = Pt(16)
        r.bold = True
    elif level == 2:
        p = doc.add_paragraph()
        r = p.add_run(text)
        r.font.name = 'Times New Roman'
        r.font.size = Pt(14)
        r.bold = True
    else:
        p = doc.add_paragraph()
        r = p.add_run(text)
        r.font.name = 'Times New Roman'
        r.font.size = Pt(12)
        r.italic = True
    return p

def add_body(text):
    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.JUSTIFY
    r = p.add_run(text)
    r.font.name = 'Times New Roman'
    r.font.size = Pt(12)
    p.paragraph_format.line_spacing = 1.5
    return p

def add_table(headers, rows):
    t = doc.add_table(rows=1+len(rows), cols=len(headers))
    t.style = 'Table Grid'
    t.alignment = WD_TABLE_ALIGNMENT.CENTER
    for i, h in enumerate(headers):
        cell = t.rows[0].cells[i]
        cell.text = h
        for p in cell.paragraphs:
            for r in p.runs:
                r.bold = True
                r.font.name = 'Times New Roman'
                r.font.size = Pt(11)
    for ri, row in enumerate(rows):
        for ci, val in enumerate(row):
            cell = t.rows[ri+1].cells[ci]
            cell.text = str(val)
            for p in cell.paragraphs:
                for r in p.runs:
                    r.font.name = 'Times New Roman'
                    r.font.size = Pt(11)
    doc.add_paragraph()
    return t

# ==================== COVER PAGE ====================
doc.add_paragraph()
doc.add_paragraph()
add_centered("Bachelor of Technology", 16)
add_centered("in", 14, False)
add_centered("COMPUTER SCIENCE AND ENGINEERING", 16)
doc.add_paragraph()
add_centered("Minor Project Report", 18)
doc.add_paragraph()
add_centered("Sentinel IAI: An AI-Powered Real-Time Scam", 16)
add_centered("Detection System for Android Smartphones", 16)
doc.add_paragraph()
add_centered("Batch: 2021-2025", 14, False)
doc.add_paragraph()
add_centered("By", 14, False)
add_centered("Vismitha D Patel - ENG21CS0388", 12, False)
add_centered("Aishwarya S - ENG21CS0039", 12, False)
add_centered("GM Sujanya - ENG21CS0141", 12, False)
add_centered("Prajwal P G R - ENG21CS0271", 12, False)
doc.add_paragraph()
add_centered("Under the supervision of", 12, False)
add_centered("Dr. J.S. Nixon", 14)
add_centered("Associate Professor, Department of CSE", 12, False)
doc.add_paragraph()
doc.add_paragraph()
add_centered("DEPARTMENT OF COMPUTER SCIENCE & ENGINEERING", 14)
add_centered("SCHOOL OF ENGINEERING", 14)
add_centered("DAYANANDA SAGAR UNIVERSITY", 14)
add_centered("(2024-2025)", 14, False)

doc.add_page_break()

# ==================== CERTIFICATE ====================
add_centered("School of Engineering", 14)
add_centered("Department of Computer Science & Engineering", 12, False)
add_centered("Devarakaggalahalli, Harohalli, Kanakapura Road, Ramanagara - 562112", 11, False)
add_centered("Karnataka, India", 11, False)
doc.add_paragraph()
add_centered("CERTIFICATE", 18)
doc.add_paragraph()
add_body('This is to certify that the minor project work titled "Sentinel IAI: An AI-Powered Real-Time Scam Detection System for Android Smartphones" is carried out by Vismitha D Patel (ENG21CS0388), Aishwarya S (ENG21CS0039), GM Sujanya (ENG21CS0141), Prajwal P G R (ENG21CS0271), bonafide students of Bachelor of Technology in Computer Science and Engineering at the School of Engineering, Dayananda Sagar University, Bangalore in partial fulfillment for the award of degree in Bachelor of Technology in Computer Science and Engineering, during the year 2024-2025.')
doc.add_paragraph()
doc.add_paragraph()
add_body("Name of the Examiner\t\t\t\t\tSignature of Examiner")
add_body("1.")
add_body("2.")

doc.add_page_break()

# ==================== DECLARATION ====================
add_centered("DECLARATION", 18)
doc.add_paragraph()
add_body('We, Vismitha D Patel (ENG21CS0388), Aishwarya S (ENG21CS0039), GM Sujanya (ENG21CS0141), Prajwal P G R (ENG21CS0271), are students of eighth semester B. Tech in Computer Science and Engineering, at School of Engineering, Dayananda Sagar University, hereby declare that the Minor Project titled "Sentinel IAI: An AI-Powered Real-Time Scam Detection System for Android Smartphones" has been carried out by us and submitted in partial fulfilment for the award of degree in Bachelor of Technology in Computer Science and Engineering during the academic year 2024-2025.')

doc.add_page_break()

# ==================== ACKNOWLEDGEMENT ====================
add_centered("ACKNOWLEDGEMENT", 18)
doc.add_paragraph()
add_body("It is a great pleasure for us to acknowledge the assistance and support of many individuals who have been responsible for the successful completion of this project work.")
add_body("First, we take this opportunity to express our sincere gratitude to School of Engineering & Technology, Dayananda Sagar University for providing us with a great opportunity to pursue our Bachelor's degree in this institution.")
add_body("We would like to thank Dr. Udaya Kumar Reddy K R, Dean, School of Engineering, Dayananda Sagar University for his constant encouragement and expert advice.")
add_body("It is a matter of immense pleasure to express our sincere thanks to Dr. Girisha G S, Department Chairman, Computer Science and Engineering, Dayananda Sagar University, for providing right academic guidance that made our task possible.")
add_body("We would like to thank our guide Dr. J.S. Nixon, Associate Professor, Dept. of Computer Science and Engineering, Dayananda Sagar University, for sparing his valuable time to extend help in every step of our project work, which paved the way for smooth progress and fruitful culmination of the project.")
add_body("We would like to thank our Project Coordinators as well as all the staff members of Computer Science and Engineering for their support.")
add_body("We are also grateful to our family and friends who provided us with every requirement throughout the course.")
add_body("We would like to thank one and all who directly or indirectly helped us in the Project work.")

doc.add_page_break()

# ==================== ABSTRACT ====================
add_centered("Abstract", 18)
doc.add_paragraph()
add_body("Sentinel IAI is an Android application that provides real-time scam and fraud detection while preserving user privacy by keeping all message data on-device. The system employs a fine-tuned DistilBERT transformer model combined with a four-signal weighted fusion engine achieving 94-96% detection accuracy across multiple fraud categories. The application monitors screen-casting events and alerts users when any application attempts to mirror their screen during active chat sessions, addressing a social engineering attack vector not covered by any existing Android security application. Utilizing the Android Accessibility Service API, Sentinel IAI monitors eight different messaging applications simultaneously, delivering threat alerts through a three-state floating overlay system without transmitting any message content to external servers. The system achieves end-to-end inference latency of less than 200 milliseconds, covering SMS phishing, OTP fraud, investment scams, and URL-based attacks. A seven-tier calibration layer corrects ML model under-confidence, raising accuracy from approximately 78% to 94-96%. The project demonstrates that combining on-device transformer NLP with heuristic signal fusion and OS-layer monitoring provides a comprehensive, privacy-preserving mobile security solution.")

doc.add_page_break()

# ==================== LIST OF ABBREVIATIONS ====================
add_centered("LIST OF ABBREVIATIONS", 18)
doc.add_paragraph()
add_table(["Abbreviation", "Full Form"], [
    ["AI", "Artificial Intelligence"],
    ["ML", "Machine Learning"],
    ["NLP", "Natural Language Processing"],
    ["API", "Application Programming Interface"],
    ["OTP", "One Time Password"],
    ["TFLite", "TensorFlow Lite"],
    ["SDK", "Software Development Kit"],
    ["UPI", "Unified Payments Interface"],
    ["KYC", "Know Your Customer"],
    ["BERT", "Bidirectional Encoder Representations from Transformers"],
    ["ONNX", "Open Neural Network Exchange"],
    ["RAM", "Random Access Memory"],
    ["ORM", "Object-Relational Mapping"],
    ["UI", "User Interface"],
    ["DPDP", "Digital Personal Data Protection"],
    ["VPN", "Virtual Private Network"],
    ["QR", "Quick Response"],
    ["SMS", "Short Message Service"],
    ["TLD", "Top-Level Domain"],
    ["URL", "Uniform Resource Locator"],
])

doc.add_page_break()

# ==================== LIST OF FIGURES ====================
add_centered("LIST OF FIGURES", 18)
doc.add_paragraph()
add_table(["Fig. No.", "Description", "Page No."], [
    ["5.1", "System Architecture Diagram", "21"],
    ["5.2", "Detection Pipeline Data Flow", "23"],
    ["5.3", "Four-Signal Fusion Formula", "25"],
    ["5.4", "Seven-Tier Calibration Flow", "27"],
    ["5.5", "Three-State Overlay System", "29"],
    ["6.1", "Detection Accuracy Results", "32"],
    ["6.2", "Inference Latency Distribution", "33"],
    ["6.3", "Signal Contribution Analysis", "34"],
    ["6.4", "Calibration Impact Comparison", "35"],
])

doc.add_page_break()

# ==================== LIST OF TABLES ====================
add_centered("LIST OF TABLES", 18)
doc.add_paragraph()
add_table(["Table No.", "Description", "Page No."], [
    ["4.1", "Hardware Requirements - Development", "14"],
    ["4.2", "Hardware Requirements - Deployment", "15"],
    ["4.3", "Software Requirements - Development Tools", "15"],
    ["4.4", "Android Dependencies", "16"],
    ["4.5", "ML Training Dependencies", "17"],
    ["4.6", "Functional Requirements", "18"],
    ["4.7", "Non-Functional Requirements", "19"],
    ["5.1", "System Component Summary", "22"],
    ["5.2", "Seven-Tier Calibration Rules", "27"],
    ["6.1", "Comparison with Existing Systems", "36"],
])

doc.add_page_break()

# ==================== CHAPTER 1: INTRODUCTION ====================
add_centered("CHAPTER 1", 18)
add_centered("INTRODUCTION", 18)
doc.add_page_break()

add_heading_ch("1.1 INTRODUCTION", 1)
add_body("Smartphone usage in India has witnessed exponential growth, bringing with it a corresponding increase in SMS phishing, OTP collection scams, and investment fraud schemes. The total financial losses attributed to these digital attacks amount to several billion rupees annually, with the worst impact falling on elderly citizens, students, and populations in rural areas. Most existing anti-spam software relies on cloud-based blacklists that introduce communication delays, route personal messages through third-party servers, and remain ineffective against novel scam patterns not yet included in their databases.")
add_body("Existing Android security applications address the problem in a fragmented manner: some scan links, others filter calls, but no application combines NLP-based classification, behavioral analysis, and screen-casting detection in a single system that operates entirely offline. Sentinel IAI addresses this gap directly. Built using Kotlin and Jetpack Compose, the application runs a fine-tuned DistilBERT model on-device through TensorFlow Lite, monitors eight messaging applications simultaneously through the Accessibility Service API, and detects screen-casting attempts before OTP data can be exposed to external attackers. All message data remains on the device at all times.")
add_body("The key contributions of this project are: (1) a fully on-device scam detection pipeline with sub-200 ms latency; (2) a four-signal fusion engine combining ML, URL, OTP, and behavioral signals with weighted scoring; (3) a screen-casting detection mechanism operating at the OS layer using the MediaProjection API; (4) a seven-tier calibration layer (ScamSignalBooster) that improves classification accuracy from approximately 78% to 94-96%; and (5) a unified three-state overlay alert system functioning across eight messaging applications.")

add_heading_ch("1.2 OBJECTIVE", 1)
add_body("The primary objectives of this project are:")
objectives = [
    "To develop a production-grade Android scam detection application with dual detection surfaces: an in-app manual scanner and a real-time overlay detector.",
    "To implement a fine-tuned DistilBERT transformer model for on-device NLP inference using TensorFlow Lite, achieving sub-200 ms latency.",
    "To design a four-signal weighted fusion engine combining ML probability (70%), URL risk analysis (15%), OTP risk detection (10%), and behavioral risk scoring (5%).",
    "To implement a seven-tier calibration layer (ScamSignalBooster) that raises detection accuracy from approximately 78% (ML-only) to 94-96%.",
    "To develop real-time screen-casting detection at the OS layer using the MediaProjection API.",
    "To monitor eight messaging applications simultaneously using the Android Accessibility Service API.",
    "To ensure complete user privacy by performing all inference on-device with zero message data transmission to external servers.",
]
for i, obj in enumerate(objectives, 1):
    add_body(f"{i}. {obj}")

add_heading_ch("1.3 SCOPE", 1)
add_body("The scope of this project encompasses the design, development, and testing of a complete Android application targeting API 34 (Android 14) with minimum SDK 26 (Android 8.0). The system includes a fine-tuned multilingual DistilBERT model trained on 50,000+ labeled samples, a Kotlin-based threat fusion engine, an Accessibility Service for real-time monitoring, a floating overlay alert system using Jetpack Compose, a local Room database for scan history and analytics, and Firebase Authentication for user management.")
add_body("The project has significant social impact, particularly in India where digital payment fraud disproportionately affects senior citizens and first-time smartphone users. By performing all inference on-device, Sentinel IAI eliminates the privacy risks associated with cloud-based solutions and complies with India's Digital Personal Data Protection Act (2023). The application's offline capability ensures functionality in low-connectivity environments prevalent in rural India.")

doc.add_page_break()

# ==================== CHAPTER 2: PROBLEM DEFINITION ====================
add_centered("CHAPTER 2", 18)
add_centered("PROBLEM DEFINITION", 18)
doc.add_page_break()

add_body("Despite the growing threat of digital fraud in India, no existing mobile security application provides a unified, privacy-preserving solution that combines on-device NLP-based message classification, real-time multi-app monitoring, and screen-casting attack detection. Current solutions suffer from the following limitations:")
add_body("1. Cloud-based processing: Existing anti-spam applications such as Truecaller route message data through external servers, introducing privacy risks, latency, and dependency on internet connectivity. This approach violates user privacy and fails in offline environments.")
add_body("2. Rule-based filtering: Simple keyword matching and blacklist-based systems cannot generalize to new scam templates or evolving fraud patterns. They produce high false-negative rates as scammers continuously modify their messaging strategies.")
add_body("3. Single attack vector coverage: Most applications address only one type of threat (calls, SMS, or links) without providing comprehensive protection across multiple communication platforms and attack types.")
add_body("4. No screen-casting detection: A widely used social engineering attack involves convincing victims to share their screen via applications like TeamViewer or AnyDesk, allowing attackers to read OTPs in real time. No existing Android security application detects or alerts users to this attack vector.")
add_body("5. Limited language support: General English-language NLP models fail to identify fraud patterns specific to Indian digital payment systems, including UPI scams, KYC fraud, and code-mixed Hinglish phishing messages.")
add_body("There is a critical need for a comprehensive, offline-capable scam detection system that protects users across multiple communication platforms simultaneously while keeping all sensitive message data on the device. Sentinel IAI addresses all five limitations through a multi-layered detection architecture combining transformer-based NLP, heuristic signal fusion, real-time accessibility monitoring, and OS-layer screen-casting detection.")

doc.add_page_break()

# ==================== CHAPTER 3: LITERATURE REVIEW ====================
add_centered("CHAPTER 3", 18)
add_centered("LITERATURE REVIEW", 18)
doc.add_page_break()

add_body("This chapter presents a critical review of existing work in mobile scam detection, natural language processing for security applications, and on-device machine learning, identifying the gaps that motivated the design of Sentinel IAI.")

add_heading_ch("3.1 Survey on Smishing Detection", 2)
add_body("Mishra et al. (2022) [1] conducted a comprehensive survey on smishing detection using machine learning and identified that most existing approaches rely on URL blacklists or cloud-based classifiers, which suffer from latency and privacy concerns. Their analysis highlighted the need for on-device detection systems, particularly for low-connectivity environments prevalent in developing nations.")

add_heading_ch("3.2 DistilBERT Architecture", 2)
add_body("Sanh et al. (2019) [2] introduced DistilBERT, a distilled version of the BERT architecture that retains 97% of the original model's language understanding while being 60% smaller and 60% faster. This efficiency makes it suitable for deployment on resource-constrained mobile devices using inference frameworks such as TensorFlow Lite. Sentinel IAI uses the multilingual variant (distilbert-base-multilingual-cased) to handle code-mixed Hinglish and regional language scam messages.")

add_heading_ch("3.3 Transformer Architecture", 2)
add_body('Vaswani et al. (2017) [3] proposed the Transformer architecture in their seminal work "Attention Is All You Need," replacing recurrent layers with self-attention mechanisms. This architecture forms the foundation of modern NLP models including BERT and DistilBERT, which Sentinel IAI leverages for contextual fraud classification.')

add_heading_ch("3.4 TensorFlow Lite for Mobile Inference", 2)
add_body("TensorFlow Lite (Google, 2023) [4] provides the inference runtime used by Sentinel IAI for on-device model execution. TFLite supports int8 quantization, which reduces model size and inference latency while maintaining acceptable accuracy for binary classification tasks.")

add_heading_ch("3.5 BERT for Language Understanding", 2)
add_body("Devlin et al. (2019) [5] presented BERT, a bidirectional transformer pre-trained on large corpora for language understanding tasks. BERT's ability to capture deep contextual relationships makes it highly effective for text classification tasks such as distinguishing scam messages from legitimate communications. Sentinel IAI builds on this foundation using the distilled variant for mobile deployment.")

add_heading_ch("3.6 Android Accessibility and MediaProjection APIs", 2)
add_body("The Android AccessibilityService API (Google, 2024) [6] provides a mechanism for background applications to observe and respond to user interface events across the operating system. Sentinel IAI employs it for real-time cross-application scam detection, monitoring screen content across eight messaging applications simultaneously. The Android MediaProjection API (Google, 2024) [7] allows applications to capture screen content for recording or mirroring purposes. Sentinel IAI is the first mobile security application to actively detect and alert users to screen-casting attacks exploiting this API.")

add_heading_ch("3.7 NLP for Cybersecurity", 2)
add_body("Karbab et al. (2019) [8] demonstrated the use of NLP and machine learning for malware detection in their MalDy framework, showing that transformer-based text classification can be effectively applied to cybersecurity domains. Jain and Gupta (2019) [9] proposed a phishing URL detection system using feature extraction and random forest classifiers, though their approach does not incorporate message-level NLP or multi-signal fusion.")

add_heading_ch("3.8 Fraud Detection in Indian Context", 2)
add_body("Gupta et al. (2016) [10] presented a rule-based SMS spam filtering system for Indian languages. Their system achieved moderate accuracy for Hindi SMS spam but could not generalize to new scam templates. Roy et al. (2020) [11] investigated ensemble approaches for fraud detection in digital payments, demonstrating that multi-signal fusion significantly outperforms single-classifier systems.")

add_heading_ch("3.9 Summary of Gaps", 2)
add_body("No existing system combines (a) on-device transformer NLP, (b) multi-signal fusion with calibration, (c) real-time multi-app overlay monitoring, and (d) OS-layer screen-casting detection in a single privacy-preserving Android application. Sentinel IAI addresses all four gaps simultaneously.")

doc.add_page_break()

# ==================== CHAPTER 4: REQUIREMENTS ====================
add_centered("CHAPTER 4", 18)
add_centered("REQUIREMENTS", 18)
doc.add_page_break()

add_heading_ch("4.1 HARDWARE REQUIREMENTS", 1)
add_heading_ch("4.1.1 Development Environment", 2)
add_table(["Component", "Minimum Specification"], [
    ["Processor", "Intel Core i5 / AMD Ryzen 5 (8th gen or above)"],
    ["RAM", "16 GB DDR4"],
    ["Storage", "256 GB SSD (50 GB free)"],
    ["GPU (optional)", "NVIDIA GTX 1060 or above with CUDA support"],
    ["Display", "1920 x 1080 resolution"],
    ["Internet", "Required for SDK downloads and Firebase integration"],
])

add_heading_ch("4.1.2 Deployment Environment (Target Device)", 2)
add_table(["Component", "Minimum", "Recommended"], [
    ["Processor", "Snapdragon 450", "Snapdragon 695 or above"],
    ["RAM", "4 GB", "6 GB or above"],
    ["Storage", "500 MB free", "1 GB free"],
    ["Android Version", "Android 7.0 (API 24)", "Android 14 (API 34)"],
    ["Screen", "Any resolution", "720p or above"],
])

add_heading_ch("4.2 SOFTWARE REQUIREMENTS", 1)
add_heading_ch("4.2.1 Development Tools", 2)
add_table(["Software", "Version", "Purpose"], [
    ["Android Studio", "Hedgehog 2023.1+", "IDE for Android development"],
    ["JDK", "Java 11", "Kotlin/Java compilation"],
    ["Gradle", "8.2+ with Kotlin DSL", "Build automation"],
    ["KSP", "2.0.21-1.0.27", "Room annotation processing"],
    ["Android SDK", "compileSdk 35", "Android platform APIs"],
    ["Git", "Latest stable", "Version control"],
])

add_heading_ch("4.2.2 Key Android Dependencies", 2)
add_table(["Library", "Version", "Purpose"], [
    ["Kotlin", "2.0.21", "Programming language"],
    ["Jetpack Compose BOM", "2024.11.00", "Declarative UI framework"],
    ["TensorFlow Lite", "2.14.0", "On-device ML inference"],
    ["Room", "2.6.1", "Local SQLite database ORM"],
    ["Firebase BOM", "34.9.0", "Authentication platform"],
    ["CameraX", "1.4.1", "Camera abstraction layer"],
    ["ZXing", "3.5.3", "QR code decoding"],
    ["OkHttp", "4.12.0", "HTTP networking client"],
    ["Security Crypto", "1.1.0-alpha06", "AES-256 encryption"],
])

add_heading_ch("4.3 FUNCTIONAL REQUIREMENTS", 1)
add_table(["ID", "Requirement", "Description"], [
    ["FR-01", "User Authentication", "Firebase email/password login with email verification"],
    ["FR-02", "In-App Text Scanning", "Manual paste-and-scan with per-signal score breakdown"],
    ["FR-03", "Real-Time Monitoring", "Background Accessibility Service monitoring 8 messaging apps"],
    ["FR-04", "Threat Classification", "Three-level classification: SAFE, WARNING, DANGER"],
    ["FR-05", "Four-Signal Fusion", "Combine ML (70%), URL (15%), OTP (10%), Behavioral (5%)"],
    ["FR-06", "Calibration", "ScamSignalBooster 7-tier calibration for accuracy improvement"],
    ["FR-07", "Explanations", "ThreatExplanationEngine generates up to 5 reasons per scan"],
    ["FR-08", "Screen-Cast Detection", "Detect and alert when screen recording/mirroring is active"],
    ["FR-09", "QR Code Scanning", "Camera-based QR scan with threat pipeline integration"],
    ["FR-10", "Scan History", "Room database stores all scans with dashboard visualization"],
    ["FR-11", "Overlay Alerts", "Three-state overlay: SAFE badge, WARNING sheet, DANGER alert"],
])

add_heading_ch("4.4 NON-FUNCTIONAL REQUIREMENTS", 1)
add_table(["ID", "Requirement", "Target"], [
    ["NFR-01", "Inference Latency", "< 200 ms end-to-end pipeline"],
    ["NFR-02", "Detection Accuracy", ">= 94% on mixed dataset"],
    ["NFR-03", "False Positive Rate", "< 5%"],
    ["NFR-04", "Battery Impact", "< 2% additional drain per hour"],
    ["NFR-05", "RAM Usage", "< 150 MB for loaded model + app"],
    ["NFR-06", "Privacy", "Zero message data transmitted externally"],
    ["NFR-07", "Offline Capability", "Full detection without internet"],
    ["NFR-08", "Model Size", "< 70 MB (int8 quantized TFLite)"],
])

# Save Part 1
doc.save(r"c:\Users\prajw\AndroidStudioProjects\Minorproject\report_part1.docx")
print("Part 1 saved successfully!")
