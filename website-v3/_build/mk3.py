import sys,re,os,shutil,json,glob
from PIL import Image
src,dst=sys.argv[1],sys.argv[2]
if os.path.exists(dst): shutil.rmtree(dst)
shutil.copytree(src,dst)
SC='/tmp/v3/scaf'
# --- fonts
os.makedirs(dst+'/assets/fonts',exist_ok=True)
for f in ('ys.woff2','is-n.woff2','is-i.woff2','OFL-youngserif.txt','OFL-instrumentsans.txt'): shutil.copy('/tmp/v3/fonts/'+f,dst+'/assets/fonts/'+f)
# --- pano (v3 look)
shutil.rmtree(dst+'/assets/pano',ignore_errors=True)
for l in ('de','en'):
    os.makedirs(f'{dst}/assets/pano/{l}')
    for i in range(1,7):
        Image.open(f'/tmp/gal/v3_{l}/{i:02d}.png').convert('RGB').resize((720,1280),Image.LANCZOS).save(f'{dst}/assets/pano/{l}/{i}.jpg',quality=80,optimize=True,progressive=True)
# --- tokens/base
t=open(SC+'/tokens.css').read()
t=t.replace('--color-accent: oklch(77% 0.09 30); --color-accent-2: oklch(86% 0.06 30); --color-accent-ink: oklch(15% 0.012 60); --color-focus: oklch(86% 0.06 30);','--color-accent: oklch(74% 0.15 40); --color-accent-2: oklch(83% 0.11 42); --color-accent-ink: oklch(15% 0.012 60); --color-focus: oklch(83% 0.11 42); --site-w: 1200px;').replace('--container: 1440px','--container: 1200px')
assert '--site-w' in t
open(dst+'/tokens.css','w').write('/* Hallmark tokens · Spore with the Stickpump coral as the accent (brand kept) */\n'+t)
shutil.copy(SC+'/base.css',dst+'/base.css')
css=open('/tmp/v3/build/site.css').read().replace('#000 8%,#000 78%','var(--color-ink) 8%,var(--color-ink) 78%')
css+='''
.home header,.home .hero,.home .row,.home .buy,.home footer,.home .fgrid{width:calc(100% - 2*var(--gutter));max-width:calc(var(--site-w) - 2*var(--gutter));margin-inline:auto}
'''
open(dst+'/style.css','w').write(css)
# --- demo.css: demo base from the old style.css + old demo.css, tokenised
old=open(src+'/style.css').read()
a=old.index('.demo{justify-self:center;width:320px}'); b=old.index('.hint{color:#6fd39b;font-size:12px}')+len('.hint{color:#6fd39b;font-size:12px}')
base=old[a:b]
d=base+'\n'+open(src+'/demo.css').read()
for k,v in {'var(--coral)':'var(--d-coral)','var(--mut)':'var(--d-mut)','var(--text)':'var(--d-text)','var(--ease)':'var(--ease-out)','var(--bg)':'var(--d-bg)','var(--panel)':'var(--d-panel)'}.items(): d=d.replace(k,v)
d=re.sub(r'var\(--muted,#aaa\)','var(--d-mut)',d)
hexes={}
def rep(m):
    h=m.group(0).lower()
    if h not in hexes: hexes[h]=f'--d{len(hexes)+1}'
    return f'var({hexes[h]})'
d=re.sub(r'(?<![\w&%])#[0-9a-fA-F]{3,8}\b(?![-\w])',rep,d)
toks=':root{--d-coral:#FF8A65;--d-mut:#a9a39e;--d-text:#f4f1ee;--d-bg:#111111;--d-panel:#181818;'+''.join(f'{v}:{k};' for k,v in hexes.items())+'}\n'
open(dst+'/demo.css','w').write('/* Hallmark · the demo phone is the product\'s own screen; its palette is declared here as tokens */\n'+toks+d)
# --- demo page (own document, own stylesheet; the product's screen)
open(dst+'/demo.html','w',encoding='utf-8').write('<!doctype html><html lang="de"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="color-scheme" content="dark"><meta name="robots" content="noindex"><title>Stickpump Demo</title><link rel="stylesheet" href="demo.css"><style>html,body{margin:0;overflow:hidden}body{padding:12px;background:transparent}@media(max-width:410px){#ph{zoom:.92}}@media(max-width:380px){#ph{zoom:.8}}</style></head><body><div class="ph" id="ph"></div><script src="bodymap.js"></script><script src="demo.js"></script></body></html>')
# --- html pages
MARK='<svg class="mark" viewBox="0 0 100 100" aria-hidden="true"><circle class="a" cx="50" cy="26" r="11"/><path class="b" d="M12 80L38 52M88 80L62 52M50 40V80" stroke-width="9" stroke-linecap="round"/><circle class="c" cx="14" cy="82" r="11"/><circle class="c" cx="86" cy="82" r="11"/></svg>'
OLDMARK=re.compile(r'<svg class="mark".*?</svg>',re.S)
FOOT='<footer><span>© 2026 Stickpump</span><span class="fl"><a href="support.html">Support</a><a href="datenschutz.html">Datenschutz</a><a href="impressum.html">Impressum</a></span></footer>'
EN={}
def edit(f,fn):
    p=f'{dst}/{f}';h=open(p,encoding='utf-8').read();h2=fn(h);open(p,'w',encoding='utf-8').write(h2)
def common(h):
    h=OLDMARK.sub(MARK,h)
    h=re.sub(r'<footer>.*?</footer>',FOOT,h,flags=re.S)
    h=h.replace('<link rel="stylesheet" href="style.css">','<script>document.documentElement.classList.add("js")</script><link rel="preload" href="assets/fonts/ys.woff2" as="font" type="font/woff2" crossorigin><link rel="stylesheet" href="style.css">',1)
    return h
def titles(h):
    def r(m):
        t=m.group(1)
        if ' – Stickpump' in t:
            n=t.replace(' – Stickpump',': Stickpump'); EN[n]=None; return '<title>'+n+'</title>'
        return m.group(0)
    return re.sub(r'<title>(.*?)</title>',r,h)
for f in ('funktionen.html','installation.html','support.html','datenschutz.html','impressum.html','kontakt.php'):
    edit(f,lambda h:titles(common(h)))
def imp(h):
    add='<p>Schriften: Young Serif und Instrument Sans, SIL Open Font License 1.1.</p>'
    assert '</main>' in h; return h.replace('</main>',add+'</main>',1)
edit('impressum.html',imp)
EN['Schriften: Young Serif und Instrument Sans, SIL Open Font License 1.1.']='Fonts: Young Serif and Instrument Sans, SIL Open Font License 1.1.'
def idx(h):
    h=common(h)
    h=h.replace('<body><div class="wrap">','<body class="home">',1)
    h=h.replace('</footer></div>','</footer>',1)
    h=h.replace('<header><a class="brand"','<header><a class="brand"',1)
    oldlead='<p class="lead">Stickpump trackt Kraft und Kalorien. Offline, ohne Konto, ohne Werbung.</p>'
    assert oldlead in h
    newlead='<p class="lead">Kraft und Kalorien tracken, offline, ohne Konto, ohne Werbung.</p>'
    h=h.replace(oldlead,newlead)
    EN['Kraft und Kalorien tracken, offline, ohne Konto, ohne Werbung.']='Track strength and calories, offline, no account, no ads.'
    # hero: drop the GitHub sub link (stays in the buy section)
    hero_sub='<a class="sub" href="https://github.com/Joshiw05/stickpump/releases" rel="noopener">Alle Android-Versionen auf GitHub</a><div class="price">'
    assert hero_sub in h; h=h.replace(hero_sub,'<div class="price">',1)
    h=h.replace('<button type="button" data-d="-1" aria-label="Zurück">‹</button><button type="button" data-d="1" aria-label="Weiter">›</button>','<button type="button" data-d="-1">Zurück</button><button type="button" data-d="1">Weiter</button>')
    h=h.replace('class="pbtn"','class="gbtn"').replace(".pbtn button",".gbtn button")
    old='<div class="demo"><div class="ph" id="ph"></div><div class="note">'
    assert old in h
    h=h.replace(old,'<div class="demo"><iframe class="demoframe" src="demo.html" title="Interaktive Demo der Stickpump-App" loading="lazy"></iframe><div class="note">')
    EN['Interaktive Demo der Stickpump-App']='Interactive demo of the Stickpump app'
    h=h.replace('<link rel="stylesheet" href="demo.css">','')
    h=h.replace('<script src="bodymap.js"></script><script src="demo.js"></script>','')
    old_t='<title>Stickpump – Krafttraining und Ernährung tracken</title>'
    assert old_t in h
    h=h.replace(old_t,'<title>Stickpump: Krafttraining und Ernährung tracken</title>')
    EN['Stickpump: Krafttraining und Ernährung tracken']='Stickpump: track strength training and nutrition'
    return h
edit('index.html',idx)
# --- screenshots from the 5.1.1 web app (de + en)
MAP={'dashboard':'dash','training':'workout','plan_gen':'plan','ampel':'food','coach':'coach','geschafft':'done'}
os.makedirs(dst+'/assets/shots/en',exist_ok=True)
for old,new in MAP.items():
    for l in ('de','en'):
        im=Image.open(f'/tmp/pwa/{l}_{new}.png').convert('RGB').resize((540,1220),Image.LANCZOS)
        im.save(f'{dst}/assets/shots/{old}.jpg' if l=='de' else f'{dst}/assets/shots/en/{old}.jpg',quality=82,optimize=True,progressive=True)
for f in ('index.html','funktionen.html'):
    def addEn(h):
        for old in MAP: h=h.replace(f'src="assets/shots/{old}.jpg"',f'src="assets/shots/{old}.jpg" data-en="assets/shots/en/{old}.jpg" width="540" height="1220"')
        return h
    edit(f,addEn)
# --- meta descriptions, first image eager
DESC={'index.html':('Stickpump trackt Krafttraining und Ernährung offline, ohne Konto und ohne Werbung. Für Android und iPhone.','Stickpump tracks strength training and nutrition offline, with no account and no ads. For Android and iPhone.'),
'funktionen.html':('Die wichtigsten Funktionen von Stickpump: erklärte Steigerungen, Plan-Generator, Ernährung mit Ampel und Coach Floribär.','The main features of Stickpump: progression that explains itself, plan generator, nutrition with a traffic light and Coach Floribär.'),
'installation.html':('So installierst du Stickpump auf Android und dem iPhone und ziehst auf Version 5.0 um.','How to install Stickpump on Android and iPhone and how to move to version 5.0.'),
'support.html':('Hilfe, häufige Fragen und Kontakt zu Stickpump.','Help, frequently asked questions and contact for Stickpump.'),
'datenschutz.html':('Datenschutzerklärung von Stickpump: welche Daten die App verarbeitet und was die Webseite speichert.','Privacy policy of Stickpump: what data the app processes and what the website stores.'),
'impressum.html':('Impressum und Anbieterangaben von Stickpump.','Legal notice and provider details of Stickpump.')}
for f,(de,en) in DESC.items():
    def md(h,de=de):
        if 'name="description"' not in h: h=h.replace('<title>','<meta name="description" content="'+de+'"><title>',1)
        return h
    edit(f,md); EN[de]=en
def eager(h):
    h=h.replace(' loading="lazy"',' fetchpriority="high"',1); return h
for f in ('funktionen.html','installation.html'): edit(f,eager)
# --- i18n
p=dst+'/i18n.js';j=open(p,encoding='utf-8').read()
old_en=json.loads(re.search(r'var EN=(\{.*?\});\nvar KEY',j,re.S).group(1)) if re.search(r'var EN=(\{.*?\});\nvar KEY',j,re.S) else {}
for k in list(EN):
    if EN[k] is None:
        o=k.replace(': Stickpump',' – Stickpump'); EN[k]=old_en.get(o,o).replace(' – ',': ') if o in old_en else k
pairs=''.join(json.dumps(k,ensure_ascii=False)+': '+json.dumps(v,ensure_ascii=False)+', ' for k,v in EN.items())
j=j.replace('var EN={','var EN={'+pairs,1).replace("attrs=['alt','aria-label','title']","attrs=['alt','aria-label','title','content']");open(p,'w',encoding='utf-8').write(j)
print('built',dst,len(hexes),'demo colours tokenised')
