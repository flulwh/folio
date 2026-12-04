path=r'C:\Users\lwh\Desktop\12\android\app\src\main\java\com\folio\reader\ui\SettingsScreen.kt'
for i,l in enumerate(open(path,encoding='utf-8'),1):
    s=l.rstrip()
    if any(x in s for x in ['item("sources")','item("notices")','item("sync")','item("typography")','item("about")','LazyColumn']):
        print(f'{i}: {s[:140]}')
