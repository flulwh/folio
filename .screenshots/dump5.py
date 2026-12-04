import re, sys, io
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8", errors="replace")
text=open(r"C:\Users\lwh\Desktop\12\.screenshots\ui5.xml",encoding="utf-8",errors="ignore").read()
for m in re.finditer(r"<node([^>]+)>", text):
    a=m.group(1)
    t=re.search(r'text="([^"]*)"',a); d=re.search(r'content-desc="([^"]*)"',a)
    b=re.search(r'bounds="(\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\])"',a)
    label=((t.group(1) if t else '') or (d.group(1) if d else '')).strip()
    if label and any(k in label for k in ['书籍下载','奇书','公告','关于','同步状','连接']):
        print(label,'=>',b.group(1) if b else '')
