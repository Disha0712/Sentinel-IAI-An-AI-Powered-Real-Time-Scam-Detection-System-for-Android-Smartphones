"""Merge Part A and Part B into final report"""
from docx import Document
from copy import deepcopy

doc1 = Document(r"c:\Users\prajw\AndroidStudioProjects\Minorproject\_rpt_a.docx")
doc2 = Document(r"c:\Users\prajw\AndroidStudioProjects\Minorproject\_rpt_b.docx")
doc1.add_page_break()
for el in doc2.element.body:
    if not el.tag.endswith('sectPr'):
        doc1.element.body.append(deepcopy(el))
out = r"c:\Users\prajw\AndroidStudioProjects\Minorproject\Sentinel_IAI_Report_Content.docx"
doc1.save(out)
print(f"Saved: {out}")
import os
os.remove(r"c:\Users\prajw\AndroidStudioProjects\Minorproject\_rpt_a.docx")
os.remove(r"c:\Users\prajw\AndroidStudioProjects\Minorproject\_rpt_b.docx")
print("Done!")
