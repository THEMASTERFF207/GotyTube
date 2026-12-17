"""Iconly (react-iconly, MIT) SVG -> Android VectorDrawable. Uso: python3 icons.py render.json"""
import json,sys,re,os,xml.etree.ElementTree as ET
def tr(a):
    """'translate(x y) rotate(r)' en el mismo orden que aplica un <group> de Android."""
    a=a or ''
    m=re.search(r'translate\(([-\d.]+)(?:[ ,]+([-\d.]+))?\)',a); r=re.search(r'rotate\(([-\d.]+)\)',a)
    return (float(m[1]) if m else 0, float(m[2] or 0) if m else 0, float(r[1]) if r else 0)
def circle(cx,cy,r): return f"M{cx-r},{cy}a{r},{r} 0 1,0 {2*r},0a{r},{r} 0 1,0 {-2*r},0Z"
def walk(e,chain,st,out):
    tag=e.tag.split('}')[1]
    if e.get('transform'): chain=chain+[tr(e.get('transform'))]
    st={**st,**{k:v for k,v in e.attrib.items() if k in('fill','stroke','stroke-width')}}
    d=None
    f=lambda k: float(e.get(k,0))
    if tag=='path': d=e.get('d')
    elif tag=='circle': d=circle(f('cx'),f('cy'),f('r'))
    elif tag=='line': d=f"M{f('x1')},{f('y1')}L{f('x2')},{f('y2')}"
    elif tag in('polyline','polygon'):
        p=re.split(r'[ ,]+',e.get('points').strip()); d='M'+' L'.join(f'{p[i]},{p[i+1]}' for i in range(0,len(p),2))+('Z' if tag=='polygon' else '')
    elif tag=='rect':
        a,b,w,h,r=f('x'),f('y'),f('width'),f('height'),f('rx')
        d=f"M{a+r},{b}h{w-2*r}a{r},{r} 0 0 1 {r},{r}v{h-2*r}a{r},{r} 0 0 1 {-r},{r}h{-(w-2*r)}a{r},{r} 0 0 1 {-r},{-r}v{-(h-2*r)}a{r},{r} 0 0 1 {r},{-r}z"
    elif tag not in('svg','g'): raise Exception(tag)
    if d: out.append((d,chain,st))
    for c in e: walk(c,chain,st,out)
def vector(svg):
    out=[]; walk(ET.fromstring(svg),[],{},out); s=''
    for d,chain,st in out:
        a=''
        if st.get('fill','none')!='none': a+=' android:fillColor="#FFFFFFFF"'
        if st.get('stroke','none')!='none': a+=f' android:strokeColor="#FFFFFFFF" android:strokeWidth="{float(str(st.get("stroke-width",1.5)).replace("px",""))+0.15}" android:strokeLineCap="round" android:strokeLineJoin="round"'
        p=f'<path android:pathData="{d}"{a}/>'
        for x,y,r in reversed(chain): p=f'<group android:translateX="{x}" android:translateY="{y}" android:rotation="{r}">{p}</group>'
        s+=p+'\n'
    return '<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">\n'+s+'</vector>\n'
for name,svg in json.load(open(sys.argv[1])).items(): open(f'res/drawable/{name}.xml','w').write(vector(svg))
# Iconos propios (no existen en el set libre), mismo trazo redondeado sobre rejilla de 24
S='fill="none" stroke="c" stroke-width="1.5"'; F='fill="c" stroke="c" stroke-width="1.5"'
own={
'ic_next':f'<g {F}><path d="M5 6.8c0-1 1.1-1.6 1.9-1L14 10.800c.8.55.8 1.85 0 2.4L6.900 18.200c-.8.6-1.9 0-1.9-1z"/></g><path fill="none" stroke="c" stroke-width="2.4" d="M18.500 6v12"/>',
'ic_prev':f'<g {F}><path d="M19 6.8c0-1-1.1-1.6-1.9-1L10 10.800c-.8.55-.8 1.85 0 2.4l7.1 5c.8.6 1.9 0 1.9-1z"/></g><path fill="none" stroke="c" stroke-width="2.4" d="M5.500 6v12"/>',
'ic_shuffle':f'<g {S}><path d="M3 7h2.5c5.500 0 7 10 12.500 10h2.500"/><path d="M3 17h2.500c2.300 0 3.800-1.700 5.100-3.700M13.400 10.700C14.700 8.700 16.200 7 18 7h2.500"/><path d="M18 4.500L20.7 7 18 9.500M18 14.500l2.700 2.500-2.700 2.500"/></g>',
'ic_repeat':f'<g {S}><path d="M4 12.500V11a4 4 0 0 1 4-4h11.500M20 11.500V13a4 4 0 0 1-4 4H4.500"/><path d="M17 4.500L19.7 7 17 9.500M7 14.500L4.300 17 7 19.500"/></g>',
'ic_repeat_one':f'<g {S}><path d="M4 12.500V11a4 4 0 0 1 4-4h11.500M20 11.500V13a4 4 0 0 1-4 4H4.500"/><path d="M17 4.500L19.7 7 17 9.500M7 14.500L4.300 17 7 19.500"/><path d="M11 10.800l1.500-.8v4.500"/></g>',
'ic_queue':f'<g {S}><path d="M4 6.500h13M4 11.500h9M4 16.500h6"/><path d="M19 17V10.500c.3 1.200 1.300 1.700 2.200 1.900"/><circle cx="17" cy="17.200" r="2"/></g>',
'ic_note':f'<g {S}><path d="M9.500 17.500V6.800c0-.6.4-1.100 1-1.200l7.500-1.500c.8-.2 1.5.4 1.5 1.2v10.200"/><circle cx="7" cy="17.500" r="2.500"/><circle cx="17" cy="15.500" r="2.500"/></g>',
'ic_close':f'<g {S}><path d="M6.500 6.500l11 11M17.500 6.500l-11 11"/></g>',
}
for n,body in own.items():
    svg='<svg xmlns="http://www.w3.org/2000/svg">'+body.replace('"c"','"#fff"')+'</svg>'
    open(f'res/drawable/{n}.xml','w').write(vector(svg))
