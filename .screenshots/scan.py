import subprocess, time, re, sys, io
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8", errors="replace")
adb = ["adb","-s","127.0.0.1:16384"]
# go to settings tab
subprocess.run(adb+["shell","input","tap","1600","1060"], capture_output=True)
time.sleep(1)
# scroll to top
for _ in range(6):
    subprocess.run(adb+["shell","input","swipe","960","250","960","900","300"], capture_output=True)
    time.sleep(0.4)
time.sleep(1)
found = False
for i in range(12):
    subprocess.run(adb+["shell","uiautomator","dump","/sdcard/uis.xml"], capture_output=True)
    subprocess.run(adb+["shell","rm","-f","/sdcard/uis.xml"], capture_output=False) if False else None
    subprocess.run(adb+["pull","/sdcard/uis.xml",r"C:\Users\lwh\Desktop\12\.screenshots\uis.xml"], capture_output=True)
    text=open(r"C:\Users\lwh\Desktop\12\.screenshots\uis.xml",encoding="utf-8",errors="ignore").read()
    labels=[]
    for m in re.finditer(r'<node([^>]+)>', text):
        a=m.group(1)
        t=re.search(r'text="([^"]*)"',a); d=re.search(r'content-desc="([^"]*)"',a)
        label=((t.group(1) if t else '') or (d.group(1) if d else '')).strip()
        if label: labels.append(label)
    has = [l for l in labels if '书籍下载' in l or '奇书网公开' in l or '公告中心' in l or '关于 Folio' in l]
    print(f"--- scroll {i} ---")
    for h in has: print("FOUND:",h)
    # print a few key labels for orientation
    for l in labels:
        if any(k in l for k in ['连接','同步','排版','翻页','外观','本机','书籍下载','公告','关于','字体商店']):
            print("  ",l)
    if any('书籍下载' in h for h in has):
        found=True
        break
    subprocess.run(adb+["shell","input","swipe","960","850","960","450","350"], capture_output=True)
    time.sleep(0.8)
print("FOUND_ANY",found)
