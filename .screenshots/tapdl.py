import subprocess, time, re, sys, io
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8", errors="replace")
adb=["adb","-s","127.0.0.1:16384"]
subprocess.run(adb+["shell","input","tap","1600","1060"],capture_output=True); time.sleep(1)
for _ in range(6):
    subprocess.run(adb+["shell","input","swipe","960","250","960","900","300"],capture_output=True); time.sleep(0.3)
time.sleep(0.8)
for i in range(15):
    subprocess.run(adb+["shell","uiautomator","dump","/sdcard/uis.xml"],capture_output=True)
    subprocess.run(adb+["pull","/sdcard/uis.xml",r"C:\Users\lwh\Desktop\12\.screenshots\uis.xml"],capture_output=True)
    text=open(r"C:\Users\lwh\Desktop\12\.screenshots\uis.xml",encoding="utf-8",errors="ignore").read()
    # find 书籍下载 row - look for the one with caption 奇书网公开
    for m in re.finditer(r'<node([^>]+)>', text):
        a=m.group(1)
        t=re.search(r'text="([^"]*)"',a)
        label=(t.group(1) if t else '').strip()
        if '奇书网公开' in label:
            b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',a)
            if b:
                x1,y1,x2,y2=map(int,b.groups())
                cx,cy=(x1+x2)//2,(y1+y2)//2
                print('tap',cx,cy)
                subprocess.run(adb+["shell","input","tap",str(cx),str(cy)],capture_output=True)
                time.sleep(4)
                subprocess.run(adb+["shell","uiautomator","dump","/sdcard/ui_dl2.xml"],capture_output=True)
                subprocess.run(adb+["pull","/sdcard/ui_dl2.xml",r"C:\Users\lwh\Desktop\12\.screenshots\ui_dl2.xml"],capture_output=True)
                t2=open(r"C:\Users\lwh\Desktop\12\.screenshots\ui_dl2.xml",encoding="utf-8",errors="ignore").read()
                labels=[(re.search(r'text="([^"]*)"',m2.group(1)) or re.search(r'content-desc="([^"]*)"',m2.group(1))) for m2 in re.finditer(r'<node([^>]+)>',t2)]
                labels=[x.group(1).strip() for x in labels if x and x.group(1).strip()]
                for l in labels[:40]: print(' ',l)
                sys.exit(0)
    subprocess.run(adb+["shell","input","swipe","960","850","960","450","350"],capture_output=True); time.sleep(0.7)
print('not found')
