import sys
root=sys.argv[1]  # project folder; also writes a preview to build/icons.html
def circle(x,y,r): return f"M{x-r},{y}a{r},{r} 0 1,0 {2*r},0a{r},{r} 0 1,0 {-2*r},0z"
def rr(x,y,w,h,r): return f"M{x+r},{y}h{w-2*r}a{r},{r} 0 0 1 {r},{r}v{h-2*r}a{r},{r} 0 0 1 {-r},{r}h{-(w-2*r)}a{r},{r} 0 0 1 {-r},{-r}v{-(h-2*r)}a{r},{r} 0 0 1 {r},{-r}z"
SKIN,EDGE,INK='#FFD25A','#E0A92E','#4A3420'
# (group rotation, pivot x, pivot y, [(path, fill, stroke, width)])
no=[(-9,45,56,[
  (circle(45,56,21),SKIN,None,0),
  ("M31,45.5L41,50",None,INK,3.4),("M59,45.5L49,50",None,INK,3.4),
  (circle(38,54.5,2.7),INK,None,0),(circle(52,54.5,2.7),INK,None,0),
  ("M36.5,69Q45,60.5 53.5,69",None,INK,3.4)]),
 (6,75,66,[
  (rr(68,37.5,7.4,27,3.7),SKIN,EDGE,1.2),
  (rr(68,57,16.4,16,5),SKIN,EDGE,1.2),
  (rr(74.9,54.5,4.9,10.5,2.4),SKIN,EDGE,1.2),
  (rr(79.5,56,4.9,9.5,2.4),SKIN,EDGE,1.2),
  (rr(66.5,63.5,12,5.8,2.9),SKIN,EDGE,1.2)]),
 (0,0,0,[("M69.5,36Q67,39.5 67.5,43.5",None,'#FFFFFF',2.4),("M82.5,38Q84.5,41.5 83.5,46",None,'#FFFFFF',2.4)])]
yes=[(0,0,0,[
  ("M54,28C38,28 27,38 27,51.5C27,59 30.5,65.5 36.5,69.5L34,81L46.5,74C49,74.6 51.4,75 54,75C70,75 81,65 81,51.5C81,38 70,28 54,28z",'#FFFFFF',None,0),
  (circle(54,51.5,18),SKIN,None,0),
  (circle(47.5,48,2.5),INK,None,0),(circle(60.5,48,2.5),INK,None,0),
  ("M45,55.5Q54,65 63,55.5",None,INK,3.2)])]
def vec(gs):
    o='<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n'
    for a,x,y,ps in gs:
        o+=f'    <group android:rotation="{a}" android:pivotX="{x}" android:pivotY="{y}">\n'
        for d,f,s,w in ps:
            o+=f'        <path android:pathData="{d}"'
            if f:o+=f' android:fillColor="{f}"'
            if s:o+=f' android:strokeColor="{s}" android:strokeWidth="{w}" android:strokeLineCap="round" android:strokeLineJoin="round"'
            o+=' />\n'
        o+='    </group>\n'
    return o+'</vector>\n'
def svg(gs,bg,mask,px):
    o=f'<svg width="{px}" height="{px}" viewBox="18 18 72 72" style="border-radius:{mask};flex:none"><rect width="108" height="108" fill="{bg}"/>'
    for a,x,y,ps in gs:
        o+=f'<g transform="rotate({a} {x} {y})">'+''.join(f'<path d="{d}" fill="{f or "none"}"'+(f' stroke="{s}" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round"' if s else '')+'/>' for d,f,s,w in ps)+'</g>'
    return o+'</svg>'
W=lambda p,t:open(f'{root}/{p}','w',encoding='utf-8',newline='\n').write(t)
W('res/drawable/face_no.xml',vec(no)); W('res/drawable/face_texts.xml',vec(yes))
for n,c in(('no','icon_calls_back'),('texts','icon_texts_back')):
    W(f'res/mipmap-anydpi-v26/icon_{"calls" if n=="no" else "texts"}.xml',f'<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n    <background android:drawable="@color/{c}" />\n    <foreground android:drawable="@drawable/face_{n}" />\n</adaptive-icon>\n')
W('res/values/colors.xml','<resources>\n    <color name="icon_calls_back">#C8443F</color>\n    <color name="icon_texts_back">#2E7D6B</color>\n</resources>\n')
W('build/icons.html','<body style="margin:24px;background:#ddd;display:flex;flex-wrap:wrap;gap:24px;align-items:center">'+''.join(svg(g,b,m,p) for g,b in((no,'#C8443F'),(yes,'#2E7D6B')) for m,p in(('50%',250),('50%',64)))+'</body>')
