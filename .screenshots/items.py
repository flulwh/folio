path=r'C:\Users\lwh\Desktop\12\android\app\src\main\java\com\folio\reader\ui\SettingsScreen.kt'
for i,l in enumerate(open(path,encoding='utf-8'),1):
    s=l.rstrip()
    stripped=s.lstrip()
    if stripped.startswith('item(') or stripped.startswith('item ('):
        print(f'{i}: {s[:120]}')
