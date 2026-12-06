from PIL import Image, ImageDraw, ImageFont, ImageFilter
import sys
FONT=sys.argv[1]; W,H=1280,720; S=2
def font(sz,w,wt=[500]):
    f=ImageFont.truetype(FONT,sz*S)
    ax=f.get_variation_axes(); v=[a['default'] for a in ax]
    for i,a in enumerate(ax):
        if a['name'] in (b'Weight','Weight'): v[i]=min(a['maximum'],wt[0])
    try: f.set_variation_by_axes(v)
    except Exception as e: print(e)
    return f
def bez(p0,p1,p2,p3,n=30):
    return [tuple((1-t)**3*a+3*(1-t)**2*t*b+3*(1-t)*t*t*c+t**3*d for a,b,c,d in zip(p0,p1,p2,p3)) for t in [i/n for i in range(n+1)]]
def grad(c1,c2,vertical=True):
    im=Image.new('RGB',(W*S,H*S)); d=ImageDraw.Draw(im)
    for y in range(H*S):
        t=y/(H*S); d.line([(0,y),(W*S,y)],fill=tuple(int(a+(b-a)*t) for a,b in zip(c1,c2)))
    return im
def glow(im,cx,cy,r,col,alpha=140):
    g=Image.new('RGBA',im.size,(0,0,0,0)); ImageDraw.Draw(g).ellipse([(cx-r)*S,(cy-r)*S,(cx+r)*S,(cy+r)*S],fill=col+(alpha,))
    g=g.filter(ImageFilter.GaussianBlur(r*S*0.5)); im.paste(g,(0,0),g)
def rocket(im,cx,cy,k,line,ring,flame,hole):
    d=ImageDraw.Draw(im); w=int(3.6*k*S)
    P=lambda x,y:((cx+x*k)*S,(cy+y*k)*S)
    body=bez((0,-24),(9,-17),(10.5,-5),(9,8),120)+[(-9,8)]+bez((-9,8),(-10.5,-5),(-9,-17),(0,-24),120)
    for p in body: X,Y=P(*p); d.ellipse([X-w/2,Y-w/2,X+w/2,Y+w/2],fill=line)
    d.line([P(*p) for p in body],fill=line,width=w)
    for seg in [[(-8.5,-1),(-16,11),(-9,9.5)],[(8.5,-1),(16,11),(9,9.5)]]:
        d.line([P(*p) for p in seg],fill=line,width=w,joint='curve')
    for x,y in [(0,-24),(9,8),(-9,8),(-16,11),(16,11)]:
        X,Y=P(x,y); d.ellipse([X-w/2,Y-w/2,X+w/2,Y+w/2],fill=line)
    X,Y=P(0,-8); r=5.5*k*S; d.ellipse([X-r,Y-r,X+r,Y+r],fill=ring); r=2.5*k*S; d.ellipse([X-r,Y-r,X+r,Y+r],fill=hole)
    for x,y in [(-7,19),(0,23),(7,19)]:
        X,Y=P(x,y); r=3*k*S; d.ellipse([X-r,Y-r,X+r,Y+r],fill=flame)
def stars(im,pts,col):
    d=ImageDraw.Draw(im)
    for x,y,r in pts: d.ellipse([(x-r)*S,(y-r)*S,(x+r)*S,(y+r)*S],fill=col)
def text(im,x,y,s,sz,col,anchor='lm'):
    ImageDraw.Draw(im).text((x*S,y*S),s,font=font(sz,0),fill=col,anchor=anchor)
NAVY=(11,46,66); TEAL=(0,131,143); ORANGE=(245,124,0)
# A: icon colors, light sky, rocket left + wordmark
a=grad((236,248,250),(198,232,238)).convert('RGBA'); glow(a,300,470,120,(255,170,60),110)
stars(a,[(140,130,9),(520,110,7),(110,560,6),(1180,90,8),(1210,640,6),(760,620,5)],(140,175,185))
rocket(a,300,360,9,NAVY,TEAL,ORANGE,(225,243,246))
text(a,500,330,'Fugueti',150,NAVY); text(a,512,470,'TV  ·  home screen',52,TEAL)
# B: night sky, white outline rocket centered, wordmark under
b=grad((8,22,38),(20,58,82)).convert('RGBA')
import random; random.seed(3); stars(b,[p for p in [(random.randint(0,W),random.randint(0,H),random.choice([2,2,3,4])) for _ in range(90)] if not (300<p[0]<980 and 120<p[1]<640)],(200,220,235))
glow(b,640,330,140,(255,150,40),120)
rocket(b,640,250,7.5,(255,255,255),(90,210,220),ORANGE,(14,40,60))
text(b,640,560,'Fugueti TV',110,(255,255,255),'mm')
# C: bold orange, navy rocket tilted feel: big rocket right, text left
c=grad((255,150,40),(240,96,20)).convert('RGBA')
stars(c,[(80,90,7),(620,640,6),(1220,80,9),(900,660,5),(560,110,5)],(255,214,170))
glow(c,1000,520,140,(255,235,170),150)
rocket(c,1000,380,10,NAVY,(255,255,255),(255,245,220),(246,120,30))
text(c,90,300,'Fugueti',160,NAVY); text(c,96,450,'TV',120,(255,255,255))
for n,im in [('A',a),('B',b),('C',c)]:
    im=im.convert('RGB').resize((W,H),Image.LANCZOS); im.save(f'banner_{n}_1280x720.png'); im.resize((320,180),Image.LANCZOS).save(f'banner_{n}_320x180.png')
