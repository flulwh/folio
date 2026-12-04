import re
text=open(r'C:\Users\lwh\Desktop\12\.screenshots\ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'(?:text|content-desc)="([^"]{1,80})"', text):
    v=m.group(1).strip()
    if v:
        print(v)
