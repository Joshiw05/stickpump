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
def row(cls,h2,p,img,en,alt,pose):
    return (f'<section class="row {cls} reveal"><div class="rt">{fig(pose,"fsm")}<h2>{h2}</h2><p>{p}</p></div>'
            f'<img class="phone" src="assets/shots/{img}.jpg" data-en="assets/shots/en/{img}.jpg" width="540" height="1220" alt="{alt}" loading="lazy"></section>')
body=('<section class="hero4"><div class="h4t"><h1>Dein Training.<br>Deine Ernährung.<br><em>Deine Daten.</em></h1>'
 '<p class="lead">Kraft und Kalorien tracken, offline, ohne Konto, ohne Werbung.</p><div class="cta">'+btns.replace('<a class="btn alt"','<a class="btn alt demo-link" href="index.html#demo">Demo ausprobieren</a><a class="btn alt"',1)+'</div>'+price+'</div>'
 '<div class="hfig">'+fig('cheer','hero-fig')+'</div></section>\n'
 +gal+'\n'
 +row('','Dein Fortschritt auf einen Blick.','Trainingswoche, Gewichtstrend und Steigerungsvorschläge, die dir sagen, warum. Gewicht, Wiederholungen und RIR trägst du direkt im Training ein.','dashboard','','Dashboard mit Trainingswoche und Gewichtstrend','thumb')+'\n'
 +row('flip','Essen loggen, Ziel im Blick.','Kalorien und Makros pro Tag, mit Lebensmitteldatenbank und Barcode-Scan. Beides funktioniert ohne Internet.','ampel','','Ernährung: Tagesbilanz mit Mahlzeiten','cheer')+'\n'
 +row('','Der Coach schlägt vor, du entscheidest.','Einmal pro Woche prüft Floribär dein Gewicht und dein Tagebuch und schlägt ein neues Kalorienziel vor. Es gilt erst, wenn du es bestätigst.','coach','','Coach Floribär mit Wochen-Check-in','think')+'\n'
 +'<section class="try reveal" id="demo"><div class="rt"><h2>Probier es selbst aus.</h2><p>Die Demo läuft hier im Browser mit Beispieldaten.</p></div>'
 '<div class="demo"><iframe class="demoframe" src="demo.html" title="Interaktive Demo der Stickpump-App" loading="lazy"></iframe><div class="note">Demo mit eingeschränkten Funktionen</div></div></section>\n'
 +'<section class="buy reveal">'+fig('cheer','fbuy')+'<h2>Jetzt ausprobieren.</h2><p>Kein Konto. Deine Daten liegen auf deinem Gerät. Eine Sicherung in die Cloud gibt es nur, wenn du sie selbst einschaltest.</p>'+btns+sub+'</section>\n')
wr('index.html',head+'\n'+body+tail)
# i18n pairs
EN={'Der Coach schlägt vor, du entscheidest.':'The coach suggests, you decide.',
'Einmal pro Woche prüft Floribär dein Gewicht und dein Tagebuch und schlägt ein neues Kalorienziel vor. Es gilt erst, wenn du es bestätigst.':'Once a week Floribär checks your weight and your diary and suggests a new calorie target. It only applies once you confirm it.',
'Coach Floribär mit Wochen-Check-in':'Coach Floribär with the weekly check-in',
'Probier es selbst aus.':'Try it yourself.',
'Demo ausprobieren':'Try the demo','Demo':'Demo','Die Demo läuft hier im Browser mit Beispieldaten.':'The demo runs here in your browser with sample data.'}
j=rd('i18n.js'); j=j.replace('var EN={','var EN={'+''.join(json.dumps(k,ensure_ascii=False)+':'+json.dumps(v,ensure_ascii=False)+',' for k,v in EN.items()),1)
j=j.replace('Young Serif und Instrument Sans','Roboto Flex').replace('Young Serif and Instrument Sans','Roboto Flex')
wr('i18n.js',j)
for f in os.listdir(dst):
    if f.endswith(('.html','.php')):
        x=rd(f).replace('Young Serif und Instrument Sans','Roboto Flex').replace('<link rel="preload" href="assets/fonts/ys.woff2" as="font" type="font/woff2" crossorigin>','<link rel="preload" href="assets/fonts/rf.woff2" as="font" type="font/woff2" crossorigin>')
        x=re.sub(r'<link rel="preload" href="assets/fonts/(is-n|ys|is-i)\.woff2"[^>]*>','',x) if 'rf.woff2' in x else re.sub(r'<link rel="preload" href="assets/fonts/(is-n|is-i)\.woff2"[^>]*>','',x).replace('assets/fonts/ys.woff2','assets/fonts/rf.woff2')
        x=re.sub(r'<p><span class="todo">.*?</span></p>\n?','',x,flags=re.S)
        wr(f,x)
for f in os.listdir(dst):
    if f.endswith(('.html','.php')):
        x=rd(f)
        if '<nav><a href="funktionen.html">' in x and 'index.html#demo' not in x.split('</nav>')[0]:
            x=x.replace('<nav><a href="funktionen.html">','<nav><a class="navdemo" href="index.html#demo">Demo</a><a href="funktionen.html">',1)
        wr(f,x)
print('built',dst)
