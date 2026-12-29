#!/usr/bin/env python3
"""Fabrique la page de l'appli Android à partir de ../index.html (la version web n'est jamais modifiée).
Chaque remplacement doit trouver son texte exactement une fois, sinon la fabrication s'arrête."""
import re, sys
src, out = sys.argv[1:3]
s = open(src, encoding='utf-8').read()
def rep(a, b):
    global s
    n = s.count(a)
    if n != 1: sys.exit(f'patch-web : texte trouvé {n} fois au lieu d\'une : {a[:70]!r}')
    s = s.replace(a, b)
rep('<head>\n', '<head>\n<script src="android.js"></script>\n<link rel="stylesheet" href="fonts.css">\n')
rep('<link rel="manifest" href="manifest.webmanifest">\n', '')
s, n = re.subn(r'<link [^>]*https://fonts\.[^>]*>\n', '', s)
if n != 2: sys.exit('patch-web : liens de polices inattendus')
rep("if('serviceWorker' in navigator &&", "if(false &&")
rep("Ouvre l'appli une fois avec du réseau et ajoute-la à l'écran d'accueil. ", "L'appli marche sans réseau dès l'installation. ")
# Import : lecture native, morceau par morceau, à la définition d'origine
rep("const img=new Image(); img.src=url; await img.decode();\n    const w0=img.naturalWidth,h0=img.naturalHeight;",
    "const img=new Image(), nat=await SOSN.openImport(); if(!nat){ img.src=url; await img.decode(); }\n    const w0=nat?nat.w:img.naturalWidth,h0=nat?nat.h:img.naturalHeight;")
rep("if(k===1) x.drawImage(img,q*TILE", "if(nat) await nat.draw(x,q*TILE/k,r*TILE/k,tw/k,th/k,tw,th);\n      else if(k===1) x.drawImage(img,q*TILE")
rep("x.drawImage(img,0,0,c.width,c.height);", "if(nat){ await nat.draw(x,0,0,w0,h0,c.width,c.height); nat.close(); } else x.drawImage(img,0,0,c.width,c.height);")
# « inset » n'existe pas dans les WebView d'avant 2021 (Chrome 87)
if 'inset:0' not in s: sys.exit('patch-web : inset introuvable')
s = s.replace('inset:0', 'top:0;right:0;bottom:0;left:0')
open(out, 'w', encoding='utf-8').write(s)
