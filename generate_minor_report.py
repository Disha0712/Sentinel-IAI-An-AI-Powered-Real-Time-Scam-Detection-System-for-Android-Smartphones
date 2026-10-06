import docx
from docx.shared import Pt, Cm, Inches
from docx.enum.text import WD_ALIGN_PARAGRAPH
import re
import os

def set_normal_font(doc):
    style = doc.styles['Normal']
    font = style.font
    font.name = 'Times New Roman'
    font.size = Pt(12)
    style.paragraph_format.line_spacing = 1.5

def create_report():
    doc = docx.Document()
    
    # Set page margins: Top: 2.54, Bottom: 2.54, Left: 3.81, Right: 2.54
    for section in doc.sections:
        section.top_margin = Cm(2.54)
        section.bottom_margin = Cm(2.54)
        section.left_margin = Cm(3.81)
        section.right_margin = Cm(2.54)

    set_normal_font(doc)

    # Add custom styles if they don't exist
    styles = doc.styles
    
    if 'Chapter Title' not in styles:
        chapter_style = styles.add_style('Chapter Title', docx.enum.style.WD_STYLE_TYPE.PARAGRAPH)
        chapter_style.font.name = 'Times New Roman'
        chapter_style.font.size = Pt(18)
        chapter_style.font.bold = True
        chapter_style.paragraph_format.alignment = WD_ALIGN_PARAGRAPH.CENTER
        
    if 'Heading 1 Format' not in styles:
        h1_style = styles.add_style('Heading 1 Format', docx.enum.style.WD_STYLE_TYPE.PARAGRAPH)
        h1_style.font.name = 'Times New Roman'
        h1_style.font.size = Pt(16)
        h1_style.font.bold = True
        
    if 'Heading 2 Format' not in styles:
        h2_style = styles.add_style('Heading 2 Format', docx.enum.style.WD_STYLE_TYPE.PARAGRAPH)
        h2_style.font.name = 'Times New Roman'
        h2_style.font.size = Pt(14)
        h2_style.font.bold = True
        
    if 'Heading 3 Format' not in styles:
        h3_style = styles.add_style('Heading 3 Format', docx.enum.style.WD_STYLE_TYPE.PARAGRAPH)
        h3_style.font.name = 'Times New Roman'
        h3_style.font.size = Pt(12)
        h3_style.font.italic = True
        h3_style.font.bold = False

    # --- COVER PAGE ---
    doc.add_paragraph()
    p = doc.add_paragraph('Bachelor of Technology')
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.runs[0].font.size = Pt(14)
    
    p = doc.add_paragraph('in')
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    
    p = doc.add_paragraph('COMPUTER SCIENCE AND ENGINEERING')
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.runs[0].font.size = Pt(14)
    p.runs[0].bold = True
    
    doc.add_paragraph()
    p = doc.add_paragraph('Minor Project Report')
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.runs[0].font.size = Pt(16)
    
    doc.add_paragraph()
    p = doc.add_paragraph('Sentinel: An AI-Powered Real-Time Scam Detection System for Android Smartphones')
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.runs[0].font.size = Pt(18)
    p.runs[0].bold = True
    
    p = doc.add_paragraph('Batch: 2021-2025')
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    
    doc.add_paragraph()
    p = doc.add_paragraph('By')
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.runs[0].bold = True
    
    students = ['Vismitha D Patel - ENG21CS0413', 'Aishwarya S - ENG21CS0019', 'GM Sujanya - ENG21CS0131', 'Prajwal P G R - ENG21CS0286']
    for student in students:
        p = doc.add_paragraph(student)
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
        
    doc.add_paragraph()
    doc.add_paragraph()
    p = doc.add_paragraph('Under the supervision of')
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.runs[0].bold = True
    
    p = doc.add_paragraph('Dr. J.S. Nixon')
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.runs[0].bold = True
    
    p = doc.add_paragraph('Associate Professor, Dept. of CSE')
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    
    doc.add_paragraph()
    doc.add_paragraph()
    
    p = doc.add_paragraph('DEPARTMENT OF COMPUTER SCIENCE & ENGINEERING')
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.runs[0].bold = True
    
    p = doc.add_paragraph('SCHOOL OF ENGINEERING')
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.runs[0].bold = True
    
    p = doc.add_paragraph('DAYANANDA SAGAR UNIVERSITY')
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.runs[0].bold = True
    
    p = doc.add_paragraph('(2024-2025)')
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    
    doc.add_page_break()
    
    # --- CERTIFICATE ---
    p = doc.add_paragraph('School of Engineering')
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.runs[0].bold = True
    
    p = doc.add_paragraph('Department of Computer Science & Engineering')
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.runs[0].bold = True
    
    p = doc.add_paragraph('Devarakaggalahalli, Harohalli, Kanakapura Road, Ramanagara - 562112\nKarnataka, India')
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    
    doc.add_paragraph()
    p = doc.add_paragraph('CERTIFICATE')
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.runs[0].bold = True
    p.runs[0].font.size = Pt(16)
    
    cert_text = "This is to certify that the minor project work titled 'Sentinel: An AI-Powered Real-Time Scam Detection System for Android Smartphones' is carried out by Vismitha D Patel (ENG21CS0413), Aishwarya S (ENG21CS0019), GM Sujanya (ENG21CS0131), Prajwal P G R (ENG21CS0286), bonafide students of Bachelor of Technology in Computer Science and Engineering at the School of Engineering, Dayananda Sagar University, Bangalore in partial fulfillment for the award of degree in Bachelor of Technology in Computer Science and Engineering, during the year 2024-2025."
    p = doc.add_paragraph(cert_text)
    p.alignment = WD_ALIGN_PARAGRAPH.JUSTIFY
    
    doc.add_paragraph()
    doc.add_paragraph()
    doc.add_paragraph('Name of the Examiner\t\t\t\t\t\tSignature of Examiner')
    doc.add_paragraph('1.')
    doc.add_paragraph('2.')
    doc.add_page_break()
    
    # --- DECLARATION ---
    p = doc.add_paragraph('DECLARATION')
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.runs[0].bold = True
    p.runs[0].font.size = Pt(16)
    
    decl_text = "We, Vismitha D Patel (ENG21CS0413), Aishwarya S (ENG21CS0019), GM Sujanya (ENG21CS0131), Prajwal P G R (ENG21CS0286), are students of eighth semester B. Tech in Computer Science and Engineering, at School of Engineering, Dayananda Sagar University, hereby declare that the Minor Project titled 'Sentinel: An AI-Powered Real-Time Scam Detection System for Android Smartphones' has been carried out by us and submitted in partial fulfilment for the award of degree in Bachelor of Technology in Computer Science and Engineering during the academic year 2024-2025."
    p = doc.add_paragraph(decl_text)
    p.alignment = WD_ALIGN_PARAGRAPH.JUSTIFY
    doc.add_page_break()
    
    # --- ACKNOWLEDGEMENT ---
    p = doc.add_paragraph('ACKNOWLEDGEMENT')
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.runs[0].bold = True
    p.runs[0].font.size = Pt(16)
    
    ack_text = "We are grateful to our project guide Dr. J.S. Nixon, Associate Professor, Dept. of CSE, for his guidance throughout this project. We would like to thank one and all who directly or indirectly helped us in the Project work."
    p = doc.add_paragraph(ack_text)
    p.alignment = WD_ALIGN_PARAGRAPH.JUSTIFY
    doc.add_page_break()

    # --- PARSE MARKDOWN CONTENT ---
    with open('report_content.md', 'r', encoding='utf-8') as f:
        md_content = f.read()
        
    lines = md_content.split('\\n')
    
    in_table = False
    
    for line in lines:
        line = line.strip()
        if not line:
            if not in_table:
                doc.add_paragraph()
            continue
            
        if line.startswith('---'):
            continue
            
        if line.startswith('|'):
            in_table = True
            # Simple text addition for tables to avoid complex parsing logic for now
            doc.add_paragraph(line)
            continue
        else:
            in_table = False
            
        if line.startswith('## I. '):
            doc.add_page_break()
            p = doc.add_paragraph('CHAPTER 1: INTRODUCTION', style='Chapter Title')
            continue
            
        if line.startswith('## II. '):
            doc.add_page_break()
            p = doc.add_paragraph('CHAPTER 2: LITERATURE REVIEW', style='Chapter Title')
            continue
            
        if line.startswith('## III. '):
            doc.add_page_break()
            p = doc.add_paragraph('CHAPTER 3: DESIGN & METHODOLOGY', style='Chapter Title')
            continue
            
        if line.startswith('## IV. '):
            doc.add_page_break()
            p = doc.add_paragraph('CHAPTER 4: SYSTEM ARCHITECTURE', style='Chapter Title')
            continue
            
        if line.startswith('## V. ') or line.startswith('## VI. ') or line.startswith('## VII. '):
            p = doc.add_paragraph(line.replace('## ', '').upper(), style='Heading 1 Format')
            continue
            
        if line.startswith('## VIII. '):
            doc.add_page_break()
            p = doc.add_paragraph('CHAPTER 5: RESULTS AND DISCUSSION', style='Chapter Title')
            continue
            
        if line.startswith('## XIII. '):
            doc.add_page_break()
            p = doc.add_paragraph('CHAPTER 6: CONCLUSION', style='Chapter Title')
            continue
            
        if line.startswith('## '):
            text = line.replace('## ', '')
            if text.upper() == 'ABSTRACT':
                doc.add_page_break()
                p = doc.add_paragraph('ABSTRACT', style='Chapter Title')
            elif text.upper() == 'REFERENCES':
                doc.add_page_break()
                p = doc.add_paragraph('REFERENCES', style='Chapter Title')
            else:
                p = doc.add_paragraph(text.upper(), style='Heading 1 Format')
            continue
            
        if line.startswith('### '):
            p = doc.add_paragraph(line.replace('### ', '').title(), style='Heading 2 Format')
            continue
            
        if line.startswith('#### '):
            p = doc.add_paragraph(line.replace('#### ', '').title(), style='Heading 3 Format')
            continue
            
        if line.startswith('**') and line.endswith('**') and len(line.split()) < 10:
            p = doc.add_paragraph(line.replace('**', ''), style='Heading 3 Format')
            continue
            
        # Normal paragraph
        # Basic bold processing
        p = doc.add_paragraph()
        p.alignment = WD_ALIGN_PARAGRAPH.JUSTIFY
        parts = re.split(r'(\*\*.*?\*\*)', line)
        for part in parts:
            if part.startswith('**') and part.endswith('**'):
                run = p.add_run(part[2:-2])
                run.bold = True
            else:
                p.add_run(part)

    doc.save('Sentinel_Minor_Project_Report_Formatted.docx')
    print("Report generated successfully as Sentinel_Minor_Project_Report_Formatted.docx")

if __name__ == '__main__':
    create_report()
