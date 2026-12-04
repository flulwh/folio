import re, sys, io
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8", errors="replace")
text=open(r"C:\Users\lwh\Desktop\12\.screenshots\ui3.xml",encoding="utf-8",errors="ignore").read()
for m in re.finditer(r"<node([^>]+)>", text):
    attrs=m.group(1)
    t=re.search(r'text="([^"]*)"',attrs); d=re.search(r'content-desc="([^"]*)"',attrs)
    b=re.search(r'bounds="(\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\])"',attrs)
    label=((t.group(1) if t else '') or (d.group(1) if d else '')).strip()
    if label: print(label,'=>',b.group(1) if b else '')
