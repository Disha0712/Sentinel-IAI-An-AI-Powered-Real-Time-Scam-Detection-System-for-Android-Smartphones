from docx import Document
from docx.shared import Pt, Cm, Emu
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.enum.table import WD_TABLE_ALIGNMENT
doc = Document()
for s in doc.sections:
    s.top_margin=Cm(2.54); s.bottom_margin=Cm(2.54); s.left_margin=Cm(3.81); s.right_margin=Cm(2.54)
ns = doc.styles['Normal']
ns.font.name='Times New Roman'; ns.font.size=Pt(12); ns.paragraph_format.line_spacing=1.5

def ch_head(t):
    p=doc.add_paragraph(); p.alignment=WD_ALIGN_PARAGRAPH.CENTER; p.paragraph_format.space_before=Pt(24); p.paragraph_format.space_after=Pt(18)
    r=p.add_run(t); r.font.name='Times New Roman'; r.font.size=Pt(18); r.bold=True
def h1(t):
    p=doc.add_paragraph(); r=p.add_run(t); r.font.name='Times New Roman'; r.font.size=Pt(16); r.bold=True
def h2(t):
    p=doc.add_paragraph(); r=p.add_run(t); r.font.name='Times New Roman'; r.font.size=Pt(14); r.bold=True
def h3(t):
    p=doc.add_paragraph(); r=p.add_run(t); r.font.name='Times New Roman'; r.font.size=Pt(12); r.italic=True
def body(t):
    p=doc.add_paragraph(); p.alignment=WD_ALIGN_PARAGRAPH.JUSTIFY; p.paragraph_format.line_spacing=1.5
    r=p.add_run(t); r.font.name='Times New Roman'; r.font.size=Pt(12)
def tbl(hdrs, rows):
    t=doc.add_table(rows=1+len(rows),cols=len(hdrs)); t.style='Table Grid'; t.alignment=WD_TABLE_ALIGNMENT.CENTER
    for i,h in enumerate(hdrs):
        c=t.rows[0].cells[i]; c.text=h
        for p in c.paragraphs:
            for r in p.runs: r.bold=True; r.font.name='Times New Roman'; r.font.size=Pt(11)
    for ri,row in enumerate(rows):
        for ci,v in enumerate(row):
            c=t.rows[ri+1].cells[ci]; c.text=str(v)
            for p in c.paragraphs:
                for r in p.runs: r.font.name='Times New Roman'; r.font.size=Pt(11)
    doc.add_paragraph()

# CH1
ch_head("CHAPTER 1   INTRODUCTION")
doc.add_page_break()
h1("INTRODUCTION")
body("Smartphone usage in India has witnessed exponential growth, bringing with it a corresponding increase in SMS phishing, OTP collection scams, and investment fraud schemes. The total financial losses attributed to these digital attacks amount to several billion rupees annually, with the worst impact falling on elderly citizens, students, and populations in rural areas. Most existing anti-spam software relies on cloud-based blacklists that introduce communication delays, route personal messages through third-party servers, and remain ineffective against novel scam patterns not yet included in their databases.")
body("Existing Android security applications address the problem in a fragmented manner: some scan links, others filter calls, but no application combines NLP-based classification, behavioral analysis, and screen-casting detection in a single system that operates entirely offline. Sentinel IAI addresses this gap directly. Built using Kotlin and Jetpack Compose, the application runs a fine-tuned DistilBERT model on-device through TensorFlow Lite, monitors eight messaging applications simultaneously through the Accessibility Service API, and detects screen-casting attempts before OTP data can be exposed to external attackers. All message data remains on the device at all times.")
body("The key contributions of this project are: (1) a fully on-device scam detection pipeline with sub-200 ms latency; (2) a four-signal fusion engine combining ML, URL, OTP, and behavioral signals with weighted scoring; (3) a screen-casting detection mechanism operating at the OS layer using the MediaProjection API; (4) a seven-tier calibration layer (ScamSignalBooster) that improves classification accuracy from approximately 78% to 94-96%; and (5) a unified three-state overlay alert system functioning across eight messaging applications.")

h2("Objective")
body("1. To develop a production-grade Android scam detection application with dual detection surfaces: an in-app manual scanner and a real-time overlay detector.")
body("2. To implement a fine-tuned DistilBERT transformer model for on-device NLP inference using TensorFlow Lite, achieving sub-200 ms latency.")
body("3. To design a four-signal weighted fusion engine combining ML probability (70%), URL risk analysis (15%), OTP risk detection (10%), and behavioral risk scoring (5%).")
body("4. To implement a seven-tier calibration layer (ScamSignalBooster) that raises detection accuracy from approximately 78% (ML-only) to 94-96%.")
body("5. To develop real-time screen-casting detection at the OS layer using the MediaProjection API.")
body("6. To monitor eight messaging applications simultaneously using the Android Accessibility Service API.")
body("7. To ensure complete user privacy by performing all inference on-device with zero message data transmission to external servers.")

h2("Scope")
body("The scope of this project encompasses the design, development, and testing of a complete Android application targeting API 34 (Android 14) with minimum SDK 26 (Android 8.0). The system includes a fine-tuned multilingual DistilBERT model trained on 50,000+ labeled samples, a Kotlin-based threat fusion engine, an Accessibility Service for real-time monitoring, a floating overlay alert system, a local Room database for scan history and analytics, and Firebase Authentication for user management.")
body("The project has significant social impact, particularly in India where digital payment fraud disproportionately affects senior citizens and first-time smartphone users. By performing all inference on-device, Sentinel IAI eliminates the privacy risks associated with cloud-based solutions and complies with India's Digital Personal Data Protection Act (2023). The application's offline capability ensures functionality in low-connectivity environments prevalent in rural India.")
doc.add_page_break()

# CH2
ch_head("CHAPTER 2   PROBLEM DEFINITION")
doc.add_page_break()
body("Despite the growing threat of digital fraud in India, no existing mobile security application provides a unified, privacy-preserving solution that combines on-device NLP-based message classification, real-time multi-app monitoring, and screen-casting attack detection. Current solutions suffer from the following limitations:")
body("1. Cloud-based processing: Existing anti-spam applications such as Truecaller route message data through external servers, introducing privacy risks, latency, and dependency on internet connectivity.")
body("2. Rule-based filtering: Simple keyword matching and blacklist-based systems cannot generalize to new scam templates or evolving fraud patterns, producing high false-negative rates.")
body("3. Single attack vector coverage: Most applications address only one type of threat without providing comprehensive protection across multiple communication platforms.")
body("4. No screen-casting detection: A widely used social engineering attack involves convincing victims to share their screen via TeamViewer or AnyDesk. No existing Android security application detects this.")
body("5. Limited language support: General English-language NLP models fail to identify fraud patterns specific to Indian digital payment systems, including UPI scams and code-mixed Hinglish phishing messages.")
body("There is a critical need for a comprehensive, offline-capable scam detection system that protects users across multiple communication platforms simultaneously while keeping all sensitive message data on the device. Sentinel IAI addresses all five limitations through a multi-layered detection architecture.")
doc.add_page_break()

# CH3
ch_head("CHAPTER 3   LITERATURE REVIEW")
doc.add_page_break()
body("This chapter presents a critical review of existing work in mobile scam detection, NLP for security applications, and on-device machine learning.")
h2("3.1 Survey on Smishing Detection")
body('Mishra et al. (2022) [1] conducted a comprehensive survey on smishing detection using machine learning and identified that most existing approaches rely on URL blacklists or cloud-based classifiers, which suffer from latency and privacy concerns. Their analysis highlighted the need for on-device detection systems, particularly for low-connectivity environments prevalent in developing nations.')
h2("3.2 DistilBERT Architecture")
body('Sanh et al. (2019) [2] introduced DistilBERT, a distilled version of BERT that retains 97% of the original model\'s language understanding while being 60% smaller and 60% faster. Sentinel IAI uses the multilingual variant (distilbert-base-multilingual-cased) to handle code-mixed Hinglish and regional language scam messages.')
h2("3.3 Transformer Architecture")
body('Vaswani et al. (2017) [3] proposed the Transformer architecture in "Attention Is All You Need," replacing recurrent layers with self-attention mechanisms. This forms the foundation of BERT and DistilBERT used in Sentinel IAI.')
h2("3.4 TensorFlow Lite")
body('TensorFlow Lite (Google, 2023) [4] provides the inference runtime used by Sentinel IAI for on-device model execution with int8 quantization support.')
h2("3.5 BERT for Language Understanding")
body('Devlin et al. (2019) [5] presented BERT for language understanding tasks. Sentinel IAI builds on this using the distilled variant for mobile deployment.')
h2("3.6 Android APIs")
body('The AccessibilityService API [6] and MediaProjection API [7] are used for real-time cross-application monitoring and screen-casting detection respectively.')
h2("3.7 NLP for Cybersecurity")
body('Karbab et al. (2019) [8] demonstrated transformer-based text classification for cybersecurity. Jain and Gupta (2019) [9] proposed phishing URL detection using random forest classifiers.')
h2("3.8 Indian Context")
body('Gupta et al. (2016) [10] presented rule-based SMS spam filtering for Indian languages. Roy et al. (2020) [11] demonstrated that multi-signal fusion outperforms single-classifier systems for fraud detection.')
h2("3.9 Summary of Gaps")
body("No existing system combines (a) on-device transformer NLP, (b) multi-signal fusion with calibration, (c) real-time multi-app overlay monitoring, and (d) OS-layer screen-casting detection in a single privacy-preserving Android application. Sentinel IAI addresses all four gaps.")
doc.add_page_break()

# CH4
ch_head("CHAPTER 4   REQUIREMENTS")
doc.add_page_break()
h1("FUNCTIONAL REQUIREMENTS")
tbl(["ID","Requirement","Description"],[
    ["FR-01","User Authentication","Firebase email/password login with email verification"],
    ["FR-02","In-App Text Scanning","Manual paste-and-scan with per-signal score breakdown"],
    ["FR-03","Real-Time Monitoring","Background Accessibility Service monitoring 8 messaging apps"],
    ["FR-04","Threat Classification","Three-level classification: SAFE, WARNING, DANGER"],
    ["FR-05","Four-Signal Fusion","Combine ML (70%), URL (15%), OTP (10%), Behavioral (5%)"],
    ["FR-06","Calibration","ScamSignalBooster 7-tier calibration for accuracy improvement"],
    ["FR-07","Explanations","ThreatExplanationEngine generates up to 5 reasons per scan"],
    ["FR-08","Screen-Cast Detection","Detect and alert when screen recording/mirroring is active"],
    ["FR-09","QR Code Scanning","Camera-based QR scan with threat pipeline integration"],
    ["FR-10","Scan History","Room database stores all scans with dashboard visualization"],
    ["FR-11","Overlay Alerts","Three-state overlay: SAFE badge, WARNING sheet, DANGER alert"],
])
h1("NON-FUNCTIONAL REQUIREMENTS")
tbl(["ID","Requirement","Target"],[
    ["NFR-01","Inference Latency","< 200 ms end-to-end pipeline"],
    ["NFR-02","Detection Accuracy",">= 94% on mixed dataset"],
    ["NFR-03","False Positive Rate","< 5%"],
    ["NFR-04","Battery Impact","< 2% additional drain per hour"],
    ["NFR-05","RAM Usage","< 150 MB for model + app"],
    ["NFR-06","Privacy","Zero message data transmitted externally"],
    ["NFR-07","Offline Capability","Full detection without internet"],
    ["NFR-08","Model Size","< 70 MB (int8 quantized TFLite)"],
])
h1("HARDWARE AND SOFTWARE REQUIREMENTS")
h2("Hardware - Development")
tbl(["Component","Specification"],[
    ["Processor","Intel Core i5 / AMD Ryzen 5 (8th gen+)"],["RAM","16 GB DDR4"],
    ["Storage","256 GB SSD (50 GB free)"],["GPU","NVIDIA GTX 1060+ (optional, for training)"],
])
h2("Hardware - Deployment (Target Device)")
tbl(["Component","Minimum","Recommended"],[
    ["Processor","Snapdragon 450","Snapdragon 695+"],["RAM","4 GB","6 GB+"],
    ["Storage","500 MB free","1 GB free"],["Android","7.0 (API 24)","14 (API 34)"],
])
h2("Software Requirements")
tbl(["Software","Version","Purpose"],[
    ["Android Studio","Hedgehog 2023.1+","IDE"],["JDK","Java 11","Compilation"],
    ["Gradle","8.2+ Kotlin DSL","Build"],["Kotlin","2.0.21","Language"],
    ["TensorFlow Lite","2.14.0","ML inference"],["Jetpack Compose BOM","2024.11.00","UI"],
    ["Room","2.6.1","Database ORM"],["Firebase BOM","34.9.0","Authentication"],
    ["CameraX","1.4.1","Camera"],["ZXing","3.5.3","QR decoding"],
])

doc.save(r"c:\Users\prajw\AndroidStudioProjects\Minorproject\_rpt_a.docx")
print("Part A done")
