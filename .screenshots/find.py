import re, sys, io
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8", errors="replace")
text=open(r"C:\Users\lwh\Desktop\12\.screenshots\ui.xml",encoding="utf-8",errors="ignore").read()
pat = re.compile(r'<node[^>]*(?:text|content-desc)="([^"]*)"[^>]*bounds="(\[[^\]]+\]\[[^\]]+\])"[^>]*/?>')
# also handle attributes in any order - easier to parse per node
for m in re.finditer(r'<node([^>]+)>', text):
    attrs=m.group(1)
    t=re.search(r'text="([^"]*)"',attrs)
    d=re.search(r'content-desc="([^"]*)"',attrs)
    b=re.search(r'bounds="(\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\])"',attrs)
    txt=(t.group(1) if t else '').strip()
    desc=(d.group(1) if d else '').strip()
    bounds=b.group(1) if b else ''
    label=txt or desc
    if label and any(k in label for k in ['书籍下载','奇书','全部','重试','403','分类','排行','设置','同步']):
        print(label,'=>',bounds)
