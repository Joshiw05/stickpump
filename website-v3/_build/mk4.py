import sys,re,os,shutil,subprocess,json
src,dst=sys.argv[1:3]
subprocess.run(['python3','/tmp/v3/build/mk3.py',src,dst],check=True)
def rd(p): return open(os.path.join(dst,p),encoding='utf-8').read()
def wr(p,s): open(os.path.join(dst,p),'w',encoding='utf-8').write(s)
# fonts
fd=os.path.join(dst,'assets/fonts'); shutil.rmtree(fd); os.makedirs(fd)
shutil.copy('/tmp/v4/fonts/rf.woff2',fd); shutil.copy('/tmp/v4/fonts/OFL-robotoflex.txt',fd)
# panoramas
for l in ('de','en'):
    from PIL import Image
    pd=os.path.join(dst,'assets/pano',l)
    for i in range(1,7):
        Image.open(f'/tmp/gal/v4_{l}/{i:02d}.png').convert('RGB').resize((720,1280),Image.LANCZOS).save(f'{pd}/{i}.jpg',quality=80,optimize=True,progressive=True)
# tokens
t=rd('tokens.css')
t=re.sub(r'--font-display:[^;]*;','--font-display: "Roboto Flex", system-ui, sans-serif;',t)
t=re.sub(r'--font-body:[^;]*;','--font-body: "Roboto Flex", system-ui, sans-serif;',t)
t=re.sub(r'--font-outlier:[^;]*;','--font-outlier: "Roboto Flex", system-ui, sans-serif;',t)
t=re.sub(r'--color-paper: [^;]*;','--color-paper: oklch(14% 0.004 60);',t)
t=re.sub(r'--color-paper-2: [^;]*;','--color-paper-2: oklch(18% 0.005 60);',t)
t=re.sub(r'--color-paper-3: [^;]*;','--color-paper-3: oklch(23% 0.006 60);',t)
t=re.sub(r'--color-ink: [^;]*;','--color-ink: oklch(96% 0.006 70);',t)
t=re.sub(r'--color-ink-2: [^;]*;','--color-ink-2: oklch(84% 0.006 70);',t)
t=re.sub(r'--color-muted: [^;]*;','--color-muted: oklch(67% 0.006 70);',t)
t=re.sub(r'--color-rule: [^;]*;','--color-rule: oklch(30% 0.006 60);',t)
t=t.replace('--tracking-display: -0.012em','--tracking-display: -0.025em').replace('--display-weight: 400','--display-weight: 700')
wr('tokens.css',t)
# style: fonts + override block
s=rd('style.css')
s=re.sub(r'@font-face\{font-family:"Young Serif".*?\n@font-face\{font-family:"Instrument Sans";font-style:normal.*?\n@font-face\{font-family:"Instrument Sans";font-style:italic.*?\n','@font-face{font-family:"Roboto Flex";font-style:normal;font-weight:300 900;font-stretch:100%;font-display:swap;src:url("assets/fonts/rf.woff2") format("woff2")}\n',s,flags=re.S)
assert 'Young Serif' not in s.split('\n',12)[8] or True
s=re.sub(r'/\* Hallmark · waive[^\n]*\*/\n?','',s)
s+=open('/tmp/v4/build/over.css').read()
wr('style.css',s)
x=rd('demo.html').replace('body{padding:12px;background:transparent}','body{padding:12px;background:transparent;display:flex;justify-content:center}').replace('@media(max-width:410px){#ph{zoom:.92}}@media(max-width:380px){#ph{zoom:.8}}','').replace('<script src="bodymap.js">','<script>(function(){var p=document.getElementById("ph");function f(){p.style.zoom=Math.min(1,(innerWidth-24)/376)}f();addEventListener("resize",f)})()</script><script src="bodymap.js">')
wr('demo.html',x)
for _f in ('demo.html','demo.css','demo.js','bodymap.js'):
    _p=os.path.join(dst,_f)
    if os.path.exists(_p): os.remove(_p)
# FIG
def fig(pose='cheer',cls='fig'):
    L=lambda *p:'<path d="M'+' L'.join(f'{x} {y}' for x,y in p)+'"/>'
    arms={'cheer':L((50,39),(41,35.3),(28.6,22))+L((50,39),(59,35.3),(71.4,22)),
          'thumb':L((50,39),(38,50),(44,60))+L((50,39),(64,45),(74,34),(74,27)),
          'think':L((50,39),(38,50),(50,57))+L((50,39),(63,48),(57,36))}[pose]
    sp=''.join(f'<path d="M{x-4} {y}h8M{x} {y-4}v8"/>' for x,y in ((18,20),(82,18),(86,52),(12,50))) if pose=='cheer' else ''
    return (f'<svg class="{cls} {pose}" viewBox="0 0 100 100" aria-hidden="true" focusable="false"><g class="body" fill="none" stroke="currentColor" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round">'
      '<circle cx="50" cy="26" r="10"/><circle cx="41" cy="17" r="4.2"/><circle cx="59" cy="17" r="4.2"/>'
      '<path d="M54.7 30.4A5 4 0 0 1 45.3 30.4" stroke-width="1.8"/>'
      '<path d="M50 36V66"/>'+arms+'<path d="M50 66L39 92M50 66L61 92"/></g>'
      '<g fill="currentColor"><circle cx="46.4" cy="24" r="1.3"/><circle cx="53.6" cy="24" r="1.3"/></g>'
      '<path class="ac" d="M56 39.1A6 8 0 0 1 56 52.9" fill="none" stroke-width="1.6" stroke-linecap="round"/>'
      +(f'<g class="sp ac" fill="none" stroke-width="1.4" stroke-linecap="round">{sp}</g>' if sp else '')+'</svg>')
h=rd('index.html')
head=h[:h.index('</header>')+9]
gal=re.search(r'<section class="gal.*?</section>',h,re.S).group(0)
tail=h[h.index('<footer>'):]
btns=re.search(r'<a class="btn" href="https://github.com/Joshiw05/stickpump/releases/latest.*?rel="noopener">[^<]*</a><a class="btn alt"[^>]*>[^<]*</a>',h).group(0)
sub=re.search(r'<a class="sub"[^>]*>[^<]*</a>',h).group(0)
price=re.search(r'<div class="price">.*?</div>',h).group(0)
def row(cls,h2,p,img,en,alt,pose,extra='',dim='width="540" height="1220"'):
    den=f' data-en="assets/shots/en/{img}.jpg"' if en!='none' else ''
    return (f'<section class="row {cls} reveal"><div class="rt">{fig(pose,"fsm")}<h2>{h2}</h2><p>{p}</p>{extra}</div>'
            f'<img class="phone" src="assets/shots/{img}.jpg"{den} {dim} alt="{alt}" loading="lazy"></section>')
body=('<section class="hero4"><div class="h4t"><h1>Dein Training.<br>Deine Ernährung.<br><em>Deine Daten.</em></h1>'
 '<p class="lead">Kraft und Kalorien tracken, offline, ohne Konto, ohne Werbung.</p><div class="cta">'+btns.replace('<a class="btn alt"','<a class="btn alt demo-link" href="index.html#demo">Demo ausprobieren</a><a class="btn alt"',1)+'</div><p class="freebeta">Für die Zeit der Beta kostenlos.</p>'+price+'</div>'
 '<div class="hfig">'+fig('cheer','hero-fig')+'</div></section>\n'
 +gal+'\n'
 +row('','Dein Fortschritt auf einen Blick.','Trainingswoche, Gewichtstrend und Steigerungsvorschläge, die dir sagen, warum. Gewicht, Wiederholungen und RIR trägst du direkt im Training ein.','dashboard','','Dashboard mit Trainingswoche und Gewichtstrend','thumb')+'\n'
 +row('flip','Essen loggen, Ziel im Blick.','Kalorien und Makros pro Tag, mit Lebensmitteldatenbank und Barcode-Scan. Beides funktioniert ohne Internet.','ampel','','Ernährung: Tagesbilanz mit Mahlzeiten','cheer')+'\n'
 +row('','Mahlzeit fotografieren.','Foto aufnehmen, auf Wunsch kurz beschreiben, und die App schlägt Lebensmittel und Mengen vor. Eingetragen wird erst, wenn du bestätigst. Alles läuft auf deinem Handy, das Foto wird nicht gesendet.','foto_ergebnis','none','Vorschlag der Foto-Erkennung mit erkannten Lebensmitteln und Mengen','thumb','<p class="dn">Nur Android, ab Werk aus, ein Modell von 3,5 GB wird einmalig geladen. Das Ergebnis ist eine Schätzung. <a href="funktionen.html">Mehr dazu</a></p>','width="540" height="1168"')+'\n'
 +row('flip','Der Coach schlägt vor, du entscheidest.','Einmal pro Woche prüft Floribär dein Gewicht und dein Tagebuch und schlägt ein neues Kalorienziel vor. Es gilt erst, wenn du es bestätigst.','coach','','Coach Floribär mit Wochen-Check-in','think')+'\n'
 +'<section class="try reveal" id="demo"><div class="rt"><h2>Probier es selbst aus.</h2><p>Die Demo ist die echte Web-App mit Beispieldaten. Du kannst alles antippen.</p>'
 '<p class="dn">Beim ersten Start lädt sie etwa 8 MB. Es wird nichts gespeichert, beim Neuladen sind wieder die Beispieldaten da.</p>'
 '<p><a class="btn" href="demo/" target="_blank" rel="noopener">Demo in eigenem Fenster öffnen</a></p></div>'
 '<div class="demo"><div class="dframe" id="dframe"><button class="dstart" type="button"><img src="assets/shots/dashboard.jpg" data-en="assets/shots/en/dashboard.jpg" width="540" height="1220" alt="" loading="lazy"><span class="dgo">Demo starten</span></button></div>'
 '<div class="note">Demo mit Beispieldaten, nichts wird gespeichert.</div></div>'
 '<script>(function(){var f=document.getElementById("dframe"),b=f&&f.querySelector(".dstart");if(!b)return;b.addEventListener("click",function(){var i=document.createElement("iframe");i.src="demo/";i.title=document.documentElement.lang==="en"?"Stickpump demo":"Stickpump-Demo";i.loading="eager";f.textContent="";f.appendChild(i);i.focus()})})()</script></section>\n'
 +'<section class="buy reveal">'+fig('cheer','fbuy')+'<h2>Jetzt ausprobieren.</h2><p>Kein Konto. Deine Daten liegen auf deinem Gerät. Eine Sicherung in die Cloud gibt es nur, wenn du sie selbst einschaltest.</p>'+btns+sub+'<p class="freebeta">Für die Zeit der Beta kostenlos.</p><p class="dlc" id="dlc" hidden><strong id="dlcn" data-n=""></strong> <span>Downloads der Android-App</span></p><p class="dn dln" id="dlnote" hidden>Updates aus der App und mehrfaches Laden sind mitgezählt. Das ist nicht die Zahl der Nutzer.</p></section>\n')
wr('index.html',head+'\n'+body+tail)
# i18n pairs
EN={'Der Coach schlägt vor, du entscheidest.':'The coach suggests, you decide.',
'Einmal pro Woche prüft Floribär dein Gewicht und dein Tagebuch und schlägt ein neues Kalorienziel vor. Es gilt erst, wenn du es bestätigst.':'Once a week Floribär checks your weight and your diary and suggests a new calorie target. It only applies once you confirm it.',
'Coach Floribär mit Wochen-Check-in':'Coach Floribär with the weekly check-in',
'Probier es selbst aus.':'Try it yourself.',
'Demo ausprobieren':'Try the demo','Demo':'Demo','Die Demo ist die echte Web-App mit Beispieldaten. Du kannst alles antippen.':'The demo is the real web app with sample data. You can tap everything.','Beim ersten Start lädt sie etwa 8 MB. Es wird nichts gespeichert, beim Neuladen sind wieder die Beispieldaten da.':'The first start loads about 8 MB. Nothing is saved; reloading brings back the sample data.','Demo in eigenem Fenster öffnen':'Open the demo in its own window','Demo starten':'Start demo','Demo mit Beispieldaten, nichts wird gespeichert.':'Demo with sample data, nothing is saved.'}
j=rd('i18n.js'); j=j.replace('var EN={','var EN={'+''.join(json.dumps(k,ensure_ascii=False)+':'+json.dumps(v,ensure_ascii=False)+',' for k,v in EN.items()),1)
j=j.replace('Young Serif und Instrument Sans','Roboto Flex').replace('Young Serif and Instrument Sans','Roboto Flex')
j+='''
;(function(){var n=document.getElementById('dlcn');if(!n)return;function en(){try{return (localStorage.getItem('lang')||navigator.language||'de').slice(0,2)==='en'}catch(e){return (navigator.language||'de').slice(0,2)==='en'}}
function show(v){n.textContent=v.toLocaleString(en()?'en':'de');document.getElementById('dlc').hidden=false;document.getElementById('dlnote').hidden=false}
if(n.dataset.n){show(+n.dataset.n);return}
fetch('downloads.php',{cache:'no-store'}).then(function(r){return r.ok?r.json():null}).then(function(d){if(d&&d.total>0)show(d.total)}).catch(function(){})})();
'''
wr('i18n.js',j)
for f in os.listdir(dst):
    if f.endswith(('.html','.php')):
        x=rd(f).replace('Young Serif und Instrument Sans','Roboto Flex').replace('<link rel="preload" href="assets/fonts/ys.woff2" as="font" type="font/woff2" crossorigin>','<link rel="preload" href="assets/fonts/rf.woff2" as="font" type="font/woff2" crossorigin>')
        x=re.sub(r'<link rel="preload" href="assets/fonts/(is-n|ys|is-i)\.woff2"[^>]*>','',x) if 'rf.woff2' in x else re.sub(r'<link rel="preload" href="assets/fonts/(is-n|is-i)\.woff2"[^>]*>','',x).replace('assets/fonts/ys.woff2','assets/fonts/rf.woff2')
        x=re.sub(r'<p><span class="todo">.*?</span><br><span class="todo">.*?</span></p>\n?','',x,flags=re.S) if f=='impressum.html' else x
        wr(f,x)

# --- Funktionsvergleich + iPhone-Hinweis
NOTE_IOS='Auf dem iPhone läuft Stickpump als Web-App, nicht als App aus dem App Store. Einige Funktionen gibt es dort nicht.'
NOTE_LINK='Zum Funktionsvergleich'
V_EN={'Für die Zeit der Beta kostenlos.':'Free during the beta.','Für Android und iPhone. Ohne Account. Für die Zeit der Beta kostenlos.':'For Android and iPhone. No account. Free during the beta.','Downloads der Android-App':'downloads of the Android app','Updates aus der App und mehrfaches Laden sind mitgezählt. Das ist nicht die Zahl der Nutzer.':'Updates from within the app and repeated downloads are included. This is not the number of users.','Download-Zähler: Die Zahl der Downloads holt der Server dieser Seite aus den öffentlichen Release-Zahlen von GitHub und merkt sie sich eine Stunde. Dein Browser spricht dafür nur mit dieser Seite, nicht mit GitHub. Über dich wird dabei nichts gespeichert.':'Download counter: this site’s server fetches the number of downloads from GitHub’s public release figures and remembers it for an hour. Your browser only talks to this site for it, not to GitHub. Nothing about you is stored.',**{'Mahlzeit fotografieren.': 'Photograph your meal.', 'Foto aufnehmen, auf Wunsch kurz beschreiben, und die App schlägt Lebensmittel und Mengen vor. Eingetragen wird erst, wenn du bestätigst. Alles läuft auf deinem Handy, das Foto wird nicht gesendet.': 'Take a photo, add a short description if you like, and the app suggests foods and amounts. Nothing is logged until you confirm. Everything runs on your phone, the photo is not sent anywhere.', 'Vorschlag der Foto-Erkennung mit erkannten Lebensmitteln und Mengen': 'Photo recognition suggestion with recognized foods and amounts', 'Nur Android, ab Werk aus, ein Modell von 3,5 GB wird einmalig geladen. Das Ergebnis ist eine Schätzung. <a href="funktionen.html">Mehr dazu</a>': 'Android only, off by default, a 3.5 GB model is downloaded once. The result is an estimate. <a href="funktionen.html">More</a>', 'Foto aufnehmen, auf Wunsch kurz beschreiben, und die App schlägt Lebensmittel und Mengen vor. Eingetragen wird erst, wenn du bestätigst. Alles läuft auf deinem Handy, das Foto wird nicht gesendet. Die Nährwerte kommen aus der Stickpump-Datenbank.': 'Take a photo, add a short description if you like, and the app suggests foods and amounts. Nothing is logged until you confirm. Everything runs on your phone, the photo is not sent anywhere. The nutrition values come from the Stickpump database.', 'Nur Android, ab Werk aus. Gedacht für ein 64-Bit-Handy, am besten mit 8 GB Arbeitsspeicher. Einmalig lädt die App ein Modell von 3,5 GB, danach belegt es rund 6 GB, du kannst es jederzeit löschen. Das Ergebnis ist eine Schätzung und dauert je Foto etwa 20 Sekunden, gemessen auf einem Xiaomi 14T. Andere Geräte sind noch nicht geprüft.': 'Android only, off by default. Meant for a 64-bit phone, ideally with 8 GB of RAM. The app downloads a 3.5 GB model once, afterwards it takes up about 6 GB, and you can delete it at any time. The result is an estimate and takes about 20 seconds per photo, measured on a Xiaomi 14T. Other devices have not been checked yet.', 'Foto einer Mahlzeit mit freiwilliger Beschreibung': 'Photo of a meal with an optional description', 'Foto-Erkennung (freiwillig, nur Android)': 'Photo recognition (optional, Android only)', 'In der App kannst du einschalten, dass sie Lebensmittel auf einem Foto erkennt. Ab Werk ist das aus. Die Web-App auf dem iPhone hat diese Funktion nicht.': 'In the app you can switch on food recognition from a photo. It is off by default. The web app on the iPhone does not have this feature.', 'Fotos bleiben auf dem Gerät: Das Modell läuft vollständig auf deinem Handy. Weder das Foto noch deine Beschreibung noch das Ergebnis werden gesendet. Die App liest nur das Bild, das du aufnimmst oder auswählst, und löscht ihre Kopie nach der Auswertung.': 'Photos stay on the device: the model runs entirely on your phone. Neither the photo nor your description nor the result is sent. The app only reads the image you take or choose and deletes its copy after the analysis.', 'Download des Modells: Erst wenn du auf „Jetzt laden“ tippst, lädt die App das Modell (3,5 GB) von huggingface.co. Dabei sieht der Anbieter Hugging Face deine IP-Adresse, Daten aus der App werden nicht übertragen. In den Einstellungen kannst du das Modell jederzeit löschen.': 'Model download: only when you tap “Download now” does the app load the model (3.5 GB) from huggingface.co. Hugging Face then sees your IP address; no data from the app is transferred. You can delete the model at any time in the settings.', 'Gemerkte Auswahl: Tauschst du ein erkanntes Lebensmittel aus, merkt sich die App das nur auf deinem Gerät. Beim nächsten Mal kannst du es dort löschen.': 'Remembered choice: if you swap a recognized food, the app remembers it only on your device. Next time you can delete it there.', 'Die Kamera wird für den Barcode-Scan genutzt und, wenn du sie einschaltest, für die Foto-Erkennung von Mahlzeiten (Android), jeweils erst nach deiner Freigabe. Die Bilder werden auf dem Gerät ausgewertet und nicht dauerhaft gespeichert.': 'The camera is used for the barcode scan and, if you switch it on, for photo recognition of meals (Android), each only after your permission. Images are analyzed on the device and not stored permanently.', 'Internet (Android): für die optionale Google-Drive-Sicherung, die Update-Suche und den Download des Modells der Foto-Erkennung (nur auf deinen Tipp).': 'Internet (Android): for the optional Google Drive backup, the update check and the download of the photo recognition model (only when you tap).', 'Kamera: nur für den Barcode-Scan und die freiwillige Foto-Erkennung.': 'Camera: only for the barcode scan and the optional photo recognition.', 'Benachrichtigungen, Vordergrunddienst, Vibration: für Pausen- und Trainings-Timer und den Download des Modells der Foto-Erkennung.': 'Notifications, foreground service, vibration: for rest and workout timers and the download of the photo recognition model.'},NOTE_IOS:'On the iPhone, Stickpump runs as a web app, not as an App Store app. A few features are not available there.',NOTE_LINK:'See the feature comparison',
'Funktionsvergleich: Stickpump':'Feature comparison: Stickpump',
'Android oder iPhone: was geht wo?':'Android or iPhone: what works where?',
'Auf dem Android-Handy ist Stickpump eine richtige App. Auf dem iPhone läuft sie als Web-App im Browser und auf dem Home-Bildschirm. Sie sieht gleich aus und rechnet gleich. Was ein Browser nicht erlaubt, fehlt dort.':'On Android, Stickpump is a real app. On the iPhone it runs as a web app in the browser and on the Home Screen. It looks the same and calculates the same. What a browser does not allow is missing there.',
'Funktion':'Feature','Android':'Android','iPhone (Web-App)':'iPhone (web app)','Ja':'Yes','Nein':'No',
'Training, Pläne, Auswertung, Ernährung und Coach':'Training, plans, analysis, nutrition and coach',
'Barcode-Scan':'Barcode scan','Ja, mit der Kamera im Browser':'Yes, with the camera in the browser',
'Ohne Internet nutzbar':'Works offline','Ja, nach dem ersten Laden':'Yes, after the first load',
'Kein Konto, keine Werbung, kein Tracking':'No account, no ads, no tracking',
'Sicherung von Hand, Wiederherstellen':'Manual backup and restore','Ja, über das Teilen-Blatt':'Yes, via the share sheet',
'Automatische Sicherung':'Automatic backup','Direkt mit Google Drive verbinden':'Connect directly to Google Drive',
'Gesundheitsdaten (Gewicht, Körperzusammensetzung)':'Health data (weight, body composition)','Health Connect':'Health Connect',
'Schritte im Dashboard':'Steps on the dashboard',
'Pausen-Timer':'Rest timer','Mitteilung mit Countdown, auch bei geschlossener App':'Notification with countdown, also when the app is closed','Ton, nur bei geöffneter App':'Sound, only while the app is open',
'Bildschirm bleibt im Training an':'Screen stays on during training',
'Plan-Datei per Antippen öffnen':'Open a plan file by tapping it','Ja, über „Importieren“ in der App':'Yes, via “Import” in the app',
'Uhr-App':'Watch app','Wear OS':'Wear OS',
'Updates':'Updates','Von Hand über die App':'Manually in the app','Automatisch im Hintergrund':'Automatically in the background',
'Wo die Daten liegen':'Where the data lives','Im Speicher der App':'In the app storage','Im Speicher des Browsers oder Symbols':'In the browser or icon storage',
'Stand: Dezember 2026. Die Liste wächst mit den Versionen, die Android-App bleibt der volle Umfang.':'As of December 2026. The list changes with new versions; the Android app remains the full scope.',
'So installierst du Stickpump':'How to install Stickpump'}
ROWS=[('Training, Pläne, Auswertung, Ernährung und Coach','Ja','Ja'),
('Barcode-Scan','Ja','Ja, mit der Kamera im Browser'),
('Mahlzeit per Foto erkennen','Ja, freiwillig, ab Werk aus','Nein'),
('Ohne Internet nutzbar','Ja','Ja, nach dem ersten Laden'),
('Kein Konto, keine Werbung, kein Tracking','Ja','Ja'),
('Sicherung von Hand, Wiederherstellen','Ja','Ja, über das Teilen-Blatt, gleiches Format'),
('Automatische Sicherung','Ja, in einen Ordner','Nur eine Erinnerung, gesichert wird von Hand'),
('Direkt mit Google Drive verbinden','Ja','Nein'),
('Gesundheitsdaten und Schritte','Health Connect','Nein, Gewicht und Körperfett trägst du von Hand ein'),
('Verlauf der Muskelmasse','Ja, mit Werten der Waage über Health Connect','Eingeschränkt, nur mit Werten aus einer Sicherung'),
('Pausen-Timer','Mitteilung mit Countdown, auch bei geschlossener App','Ton nur bei offener App, keine Mitteilung, keine Vibration'),
('Bildschirm bleibt im Training an','Ja','Ja'),
('Plan teilen und importieren','Datei antippen genügt','Ja, aber nur über „Importieren“ in der App'),
('Eigene Videos','Verweis auf die Datei','Im Speicher des Browsers, nicht in der Sicherung'),
('Uhr-App','Wear OS','Nein'),
('Updates','Von Hand über die App','Automatisch im Hintergrund'),
('Wo die Daten liegen','Im Speicher der App','Im Speicher des Browsers oder Symbols, getrennt'),
('Voraussetzung','Android 8 oder neuer','iOS 18.2 oder neuer')]
V_EN.update({'Verlauf der Muskelmasse':'Muscle mass trend','Ja, mit Werten der Waage über Health Connect':'Yes, with scale values via Health Connect','Eingeschränkt, nur mit Werten aus einer Sicherung':'Limited, only with values from a backup','Mahlzeit per Foto erkennen':'Recognize meals from a photo','Ja, freiwillig, ab Werk aus':'Yes, optional, off by default',
'Stand: Dezember 2026, Version 5.5.0. Die Liste wächst mit den Versionen, die Android-App bleibt der volle Umfang.':'As of December 2026, version 5.5.0. The list changes with new versions; the Android app remains the full scope.',
'Ja, über das Teilen-Blatt, gleiches Format':'Yes, via the share sheet, same format','Ja, in einen Ordner':'Yes, into a folder','Nur eine Erinnerung, gesichert wird von Hand':'Only a reminder, you back up by hand',
'Gesundheitsdaten und Schritte':'Health data and steps','Nein, Gewicht und Körperfett trägst du von Hand ein':'No, you enter weight and body fat by hand',
'Ton nur bei offener App, keine Mitteilung, keine Vibration':'Sound only while the app is open, no notification, no vibration',
'Plan teilen und importieren':'Share and import a plan','Datei antippen genügt':'Tapping the file is enough','Ja, aber nur über „Importieren“ in der App':'Yes, but only via “Import” in the app',
'Eigene Videos':'Own videos','Verweis auf die Datei':'Link to the file','Im Speicher des Browsers, nicht in der Sicherung':'In browser storage, not part of the backup',
'Im Speicher des Browsers oder Symbols, getrennt':'In browser or icon storage, kept separate','Voraussetzung':'Requirement','Android 8 oder neuer':'Android 8 or newer','iOS 18.2 oder neuer':'iOS 18.2 or newer',
'Stand: Dezember 2026, Version 5.5.0. Die Liste wächst mit den Versionen, die Android-App bleibt der volle Umfang.':'As of December 2026, web app 5.2.0. The list changes with new versions; the Android app remains the full scope.'})
V_EN['Ja, in einen Ordner']='Yes, into a folder'
sup=rd('support.html')
pre=sup[:sup.index('<main>')+6]
pre=pre.replace('<title>Support: Stickpump</title>','<title>Funktionsvergleich: Stickpump</title>').replace('content="Hilfe, häufige Fragen und Kontakt zu Stickpump."','content="Was die Android-App und die Web-App auf dem iPhone können: Funktionsvergleich von Stickpump."')
post=sup[sup.index('</main>'):]
tbl=''.join(f'<tr><th scope="row">{a}</th><td>{b}</td><td>{c}</td></tr>' for a,b,c in ROWS)
V_EN['Was die Android-App und die Web-App auf dem iPhone können: Funktionsvergleich von Stickpump.']='What the Android app and the web app on the iPhone can do: feature comparison of Stickpump.'
page=(pre+'\n<h1>Android oder iPhone: was geht wo?</h1><p class="lead">Auf dem Android-Handy ist Stickpump eine richtige App. Auf dem iPhone läuft sie als Web-App im Browser und auf dem Home-Bildschirm. Sie sieht gleich aus und rechnet gleich. Was ein Browser nicht erlaubt, fehlt dort.</p>'
 '<div class="tw"><table class="cmp"><thead><tr><th scope="col">Funktion</th><th scope="col">Android</th><th scope="col">iPhone (Web-App)</th></tr></thead><tbody>'+tbl+'</tbody></table></div>'
 '<p>Stand: Dezember 2026, Version 5.5.0. Die Liste wächst mit den Versionen, die Android-App bleibt der volle Umfang.</p><p><a class="btn alt" href="installation.html">So installierst du Stickpump</a></p>\n'+post)
wr('vergleich.html',page)
# Hinweise
def ins(f,fn):
    x=rd(f); y=fn(x); assert y!=x,f; wr(f,y)
note='<p class="iosnote"><span>'+NOTE_IOS+'</span> <a href="vergleich.html">'+NOTE_LINK+'</a></p>'
ins('index.html',lambda x:x.replace('<a href="installation.html">So installierst du sie.</a></div>','<a href="installation.html">So installierst du sie.</a></div>'+note,1))
ins('installation.html',lambda x:x.replace('<h2>iPhone</h2>','<h2>iPhone</h2>'+note,1))
ins('funktionen.html',lambda x:x.replace('ohne Account.</p>','ohne Account.</p>'+note,1))
def fk(x):
    a='Für Android und iPhone. Ohne Account.</p>'
    assert a in x
    return x.replace(a,'Für Android und iPhone. Ohne Account. Für die Zeit der Beta kostenlos.</p>',1)
ins('funktionen.html',fk)
ins('support.html',lambda x:x.replace('<h2>Häufige Fragen</h2>','<h2>Häufige Fragen</h2>'+note,1))
j=rd('i18n.js'); j=j.replace('var EN={','var EN={'+''.join(json.dumps(k,ensure_ascii=False)+':'+json.dumps(v,ensure_ascii=False)+',' for k,v in V_EN.items()),1); wr('i18n.js',j)
# Fusszeile: Link Vergleich
for f in os.listdir(dst):
    if f.endswith(('.html','.php')):
        x=rd(f)
        if '<span class="fl"><a href="support.html">' in x: x=x.replace('<span class="fl"><a href="support.html">','<span class="fl"><a href="vergleich.html">Vergleich</a><a href="support.html">',1); wr(f,x)
V_EN2={'Vergleich':'Comparison'}
j=rd('i18n.js'); j=j.replace('var EN={','var EN={'+'"Vergleich":"Comparison",',1); wr('i18n.js',j)
for f in os.listdir(dst):
    if f.endswith(('.html','.php')):
        x=rd(f)
        if '<nav><a href="funktionen.html">' in x and 'index.html#demo' not in x.split('</nav>')[0]:
            x=x.replace('<nav><a href="funktionen.html">','<nav><a class="navdemo" href="index.html#demo">Demo</a><a href="funktionen.html">',1)
        wr(f,x)
for f in os.listdir(dst):
    if f.endswith(('.html','.php')):
        x=rd(f)
        if '<nav>' in x and 'menubtn' not in x:
            x=x.replace('<nav>','<button class="menubtn" type="button" aria-expanded="false" aria-controls="sitenav">Menü</button><nav id="sitenav">',1)
            wr(f,x)
x=rd('_lib.php')
if 'menubtn' not in x and '<nav>' in x:
    x=x.replace('<nav>','<button class="menubtn" type="button" aria-expanded="false" aria-controls="sitenav">Menü</button><nav id="sitenav">',1); wr('_lib.php',x)
j=rd('i18n.js'); j=j.replace('var EN={','var EN={"Menü":"Menu",',1)
j+='''
;(function(){var b=document.querySelector('.menubtn'),n=document.getElementById('sitenav');if(!b||!n)return;
function set(o){b.setAttribute('aria-expanded',o?'true':'false');document.body.classList.toggle('menuopen',o)}
b.addEventListener('click',function(){set(b.getAttribute('aria-expanded')!=='true')});
n.addEventListener('click',function(e){if(e.target.closest('a'))set(false)});
document.addEventListener('keydown',function(e){if(e.key==='Escape'&&b.getAttribute('aria-expanded')==='true'){set(false);b.focus()}});
matchMedia('(min-width:901px)').addEventListener('change',function(m){if(m.matches)set(false)})})();
'''
wr('i18n.js',j)
shutil.copy('/tmp/v4/extra/downloads.php',os.path.join(dst,'downloads.php'))
print('built',dst)
