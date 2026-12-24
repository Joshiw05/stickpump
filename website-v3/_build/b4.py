import json,sys,base64,pathlib
from PIL import Image
lang,store=sys.argv[1],'play'   # store: apple|play
S=json.load(open(f'/tmp/gal/i18n/{lang}.json'));P=lang[:2]
MAP={'dashboard':'dash','training':'workout','plan_gen':'plan','ampel':'food','coach':'coach','geschafft':'done'}
W,H=(1290,2796) if store=='apple' else (1080,1920)
N=len(S['slides'])
SH='/home/user/stickpump/website-v2/assets/shots/'
out=pathlib.Path('/tmp/gen_crop');out.mkdir(exist_ok=True)
def crop(n):
    im=Image.open(f'/tmp/pwa/{P}_{n}.png').convert('RGB'); im.save(out/(f'{P}_{n}.png')); return 'file://'+str(out/(f'{P}_{n}.png'))
ph=int(W*0.60); pw=ph  # phone outer width
iw=lambda: None
def phone(n,cx,top,scale,dim=0,rot=0):
    w=int(W*0.60*scale); h=0
    return f'<div class="ph" style="left:{cx-w/2}px;top:{top}px;width:{w}px;transform:rotate({rot}deg);filter:brightness({1-dim})"><img src="{crop(n)}"></div>'
html=[]
for i,s in enumerate(S['slides']):
    cx=(i+0.5)*W
    html.append(f'<div class="t" style="left:{i*W}px;width:{W}px"><div class="k">{s["kicker"]}</div><h1>{s["title"]}</h1>'+(f'<p>{s["sub"]}</p>' if s.get('sub') else '')+'</div>')
back=''.join(phone(S['back'][i],(i+1)*W if i<N-1 else N*W-0.05*W,H*0.50+(i%2)*H*0.05,1.0,0.35,[-7,7][i%2]) for i in range(N-1))
main=''.join(phone(MAP[s['shot']],(i+0.5)*W,H*(0.235 if store=='apple' else 0.30),(1.2 if store=='apple' else 1.1)) for i,s in enumerate(S['slides']))
# continuous progress line across all slides
pts=[(0,0.93),(0.5,0.9),(1,0.86),(1.6,0.88),(2.2,0.80),(3,0.82),(3.7,0.74),(4.4,0.76),(5.2,0.68),(6,0.62)]
path='M'+' L'.join(f'{x*W},{y*H}' for x,y in pts)
page=f'''<html><style>@font-face{{font-family:'RF';font-weight:300 900;src:url('file:///tmp/v4/fonts/rf.woff2')}}
*{{box-sizing:border-box}}body{{margin:0;width:{W*N}px;height:{H}px;position:relative;overflow:hidden;font-family:'RF';color:#f4f1ee;
background:#0c0c0c}}
.bg{{position:absolute;inset:0;background:
 {','.join(f'radial-gradient(circle at {(i+1)*W}px {H*(0.55+0.2*(i%2))}px,rgba(255,138,101,.38),transparent {W*0.55}px)' for i in range(N-1))}}}
svg{{position:absolute;inset:0}}
.t{{position:absolute;top:{H*0.055}px;text-align:center;padding:0 {W*0.06}px}}
.k{{color:#FF8A65;font-weight:700;font-size:{W*0.04}px;letter-spacing:.02em;text-transform:none;letter-spacing:.02em;margin-bottom:{W*0.02}px}}
h1{{margin:0;font-family:'RF';font-size:{W*0.092}px;line-height:1.02;letter-spacing:-.03em;font-weight:800}}
p{{margin:{W*0.025}px 0 0;color:#b5ab9c;font-size:{W*0.036}px}}
.ph{{position:absolute;border-radius:{W*0.07}px;border:{W*0.012}px solid #2a2a2a;background:#000;overflow:hidden;box-shadow:0 {W*0.03}px {W*0.08}px #000a,0 0 0 2px #3a3a3a}}
.ph img{{display:block;width:100%}}
</style><body><div class="bg"></div>
<svg width="{W*N}" height="{H}"><path d="{path}" fill="none" stroke="#f9875e" stroke-opacity=".9" stroke-width="{W*0.012}" stroke-linecap="round" stroke-linejoin="round"/></svg>
{back}{''.join(html)}{main}</body></html>'''
pathlib.Path('/tmp/gen_page.html').write_text(page)
od=pathlib.Path(f'/tmp/gal/v4_{lang}');od.mkdir(parents=True,exist_ok=True)
import subprocess; subprocess.run(['node','/tmp/gal/shot.js',str(W*N),str(H)],check=True)
pan=Image.open('/tmp/gen_pan.png').convert('RGB')
for i in range(N): pan.crop((i*W,0,(i+1)*W,H)).save(od/f'{i+1:02d}.png')
pan.resize((W*N//4,H//4)).save(f'/tmp/prev4_{lang}.jpg',quality=85)
print(od)
