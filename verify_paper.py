import sys
sys.stdout.reconfigure(encoding='utf-8')
from docx import Document

doc = Document('Sentinel_IAI_IEEE_Paper_Corrected.docx')
text = '\n'.join([p.text for p in doc.paragraphs])

print("=== CHECKING OLD ERRORS ARE FIXED ===")
old_errors = [
    'a enhanced', 'a external', 'a impostor', 'called  samples',
    'Hpytorch', 'clarified for estimately', 'falls short of billions',
    'uncertain link', 'independent on cloud', 'seven-tier calibration layer maps',
    'Spurious detection', 'screen-casting event', 'cent percent',
    'Media case study API', 'coordinatng'
]
for e in old_errors:
    status = "STILL PRESENT" if e in text else "FIXED"
    print(f"  '{e}': {status}")

print("\n=== CHECKING KEY CORRECTIONS PRESENT ===")
corrections = [
    ('Fusion weight 0.70', '0.70'),
    ('Fusion weight 0.20', '0.20'),
    ('Three-tier', 'three-tier'),
    ('3 levels', 'SAFE, WARNING, and DANGER'),
    ('UnifiedThreatEngine', 'UnifiedThreatEngine'),
    ('StructuralRuleEngine', 'StructuralRuleEngine'),
    ('Cache 1000', '1,000 entries'),
    ('Screen-cast in Future', 'Screen-casting detection: implementing MediaProjection'),
    ('VPN in Future', 'Network packet inspection: implementing'),
    ('TABLE II data', 'Bank Phishing'),
    ('TABLE III data', 'DistilBERT/TFLite'),
    ('accounted for approximately', 'accounted for approximately'),
]
for name, check in corrections:
    status = "PRESENT" if check in text else "MISSING"
    print(f"  {name}: {status}")

print("\n=== SECTION COUNT ===")
sections = [l for l in text.split('\n') if l.strip().startswith(('I.','II.','III.','IV.','V.','VI.','VII.','VIII.','IX.','X.','Acknowledgment','References','Abstract','Keywords'))]
for s in sections:
    print(f"  {s.strip()[:60]}")

# Count tables
tables = doc.tables
print(f"\n=== TABLES: {len(tables)} ===")
for i, t in enumerate(tables):
    print(f"  Table {i+1}: {len(t.rows)} rows x {len(t.columns)} cols")
    print(f"    Headers: {[c.text for c in t.rows[0].cells]}")
