/* Pont entre la page SOS VDG et Android. Chargé avant le reste de la page, seulement dans l'appli Android.
   La page écoute « devicemotion » et « deviceorientation » comme sur le web : ici, ce sont les capteurs natifs qui répondent. */
(function(){
const A=window.SOSAndroid, caps=JSON.parse(A.info());
try{ localStorage.setItem('fa.instLater','true'); }catch(e){}   // l'encart d'installation parle de l'iPhone

/* ---- écran allumé pendant le suivi ---- */
let locks=0;
Object.defineProperty(navigator,'wakeLock',{configurable:true,value:{request:async()=>{ let on=true; locks++; A.keepOn(true); return {release:async()=>{ if(on){ on=false; if(--locks<=0){ locks=0; A.keepOn(false); } } }}; }}});

/* ---- capteurs ---- */
const L={devicemotion:new Set(),deviceorientation:new Set(),deviceorientationabsolute:new Set()};
const add0=window.addEventListener, rem0=window.removeEventListener;
let active=false, t0=0;
const oriented=()=>L.deviceorientation.size>0;
function refresh(){
  const on=Object.values(L).some(s=>s.size>0);
  if(on!==active){ active=on; t0=performance.now(); gotNorth=gotRel=gotAcc=false; A.sensors(on); }
  ui();
}
window.addEventListener=function(t,f,o){ if(L[t]){ if(t==='deviceorientation'&&!L[t].size) t0=performance.now(); L[t].add(f); refresh(); } else add0.call(window,t,f,o); };
window.removeEventListener=function(t,f,o){ if(L[t]){ L[t].delete(f); refresh(); } else rem0.call(window,t,f,o); };
if(!('ondeviceorientationabsolute' in window)) window.ondeviceorientationabsolute=null;
// les capteurs natifs n'ont pas besoin de l'autorisation demandée par les navigateurs
for(const E of [window.DeviceMotionEvent,window.DeviceOrientationEvent]) if(E) try{ Object.defineProperty(E,'requestPermission',{value:undefined,configurable:true}); }catch(e){}

const mod=a=>((a%360)+360)%360;
let gotNorth=false, gotRel=false, gotAcc=false, acc=3;
let shift=0, lastRel=null, lastNorth=null, reanchor=true;   // après une pause, le gyroscope repart d'un zéro différent
let skew=null, clock=0;
let manual=0;                                               // direction donnée à la main, sans boussole
const emit=(t,e)=>{ for(const f of [...L[t]]) f(e); };

const SOSN=window.SOSN={
  restart(){ reanchor=true; },
  accuracy(a){ acc=a; ui(); },
  sense(m,rel,north,at){
    // Chaque mesure porte son heure réelle : si l'écran a pris du retard, les pas reçus d'un coup sont quand même tous comptés.
    const k0=m.length/3, real=performance.now();
    if(at!=null&&(skew==null||Math.abs(real-at-skew)>3000||real-at<skew)) skew=real-at;
    if(at!=null) performance.now=()=>clock;
    try{ for(let i=0;i+2<m.length;i+=3){ clock=at==null?real:at+skew-(k0-1-i/3)*1000/60; gotAcc=true; emit('devicemotion',{accelerationIncludingGravity:{x:m[i],y:m[i+1],z:m[i+2]}}); } }finally{ delete performance.now; }
    if(north!=null) gotNorth=true;
    if(rel!=null){
      if(reanchor&&(north!=null||!caps.compass||performance.now()-t0>1500)){
        const turned=north!=null&&lastNorth!=null?north-lastNorth:0;
        shift=lastRel==null?-rel:lastRel+turned-rel; reanchor=false;
      }
      if(!reanchor){ gotRel=true; lastRel=mod(rel+shift); if(north!=null) lastNorth=north; emit('deviceorientation',{absolute:false,alpha:mod(-(lastRel+manual))}); }
    } else if(!caps.gyro&&north!=null) lastNorth=north;
    if(north!=null) emit('deviceorientationabsolute',{absolute:true,alpha:mod(-north)});
    // ni boussole ni gyroscope : la direction est celle réglée à la main
    if(!gotNorth&&!gotRel&&performance.now()-t0>1200) emit('deviceorientation',{absolute:false,alpha:mod(-manual)});
    const k=mode(); if(k!==shown) ui();
  },
  back(){ // bouton retour d'Android : ferme le panneau, puis la carte, puis l'appli
    const q=s=>document.querySelector(s);
    if(q('#busy.on')) return true;
    if(!q('#view.on')) return false;
    const c=q('#shPick.on')?'pkCancel':q('#shCal.on')?'calCancel':q('#shSet.on')?'sClose':q('#shNorth.on')?'nOk':'back';
    document.getElementById(c).click(); return true;
  },
  /* Lecture native de la carte : renvoie null si ce format doit passer par le chemin habituel. */
  async openImport(){
    try{
      const i=await (await fetch('/native/open')).json(); if(!i.w) return null;
      const load=async(x,y,w,h,s)=>{
        const r=await fetch(`/native/region?x=${x}&y=${y}&w=${w}&h=${h}&s=${s}`); if(!r.ok) throw new Error('lecture native');
        return createImageBitmap(await r.blob());
      };
      return {w:i.w,h:i.h,close:()=>fetch('/native/close').catch(()=>{}),
        async draw(x,sx,sy,sw,sh,dw,dh){ // zone de la carte → canevas, à sa vraie définition
          const X=Math.floor(sx),Y=Math.floor(sy),X1=Math.min(i.w,Math.ceil(sx+sw)),Y1=Math.min(i.h,Math.ceil(sy+sh));
          let s=1; while(sw/dw>=s*4) s*=2;                    // vue d'ensemble : lecture déjà réduite
          const b=await load(X,Y,X1-X,Y1-Y,s), k=b.width/(X1-X), l=b.height/(Y1-Y);
          x.drawImage(b,(sx-X)*k,(sy-Y)*l,Math.min(sw*k,b.width),Math.min(sh*l,b.height),0,0,dw,dh); b.close();
        }};
    }catch(e){ console.error(e); return null; }
  }
};

/* ---- messages selon le téléphone ---- */
let bar=null, shown='';
function mode(){
  if(!active) return '';
  const wait=performance.now()-t0<1500;
  if(!caps.accel||(!wait&&!gotAcc)) return 'noacc';
  if(!oriented()||wait) return '';
  if(!gotNorth) return gotRel?'nocomp':'none';
  if(performance.now()-t0>4000&&acc<=1) return 'calib';
  return '';
}
const TXT={
  noacc:"Ce téléphone ne détecte pas les mouvements : l'appli ne peut pas compter tes pas. Sers-toi de « Je suis ici » pour te situer.",
  nocomp:"Pas de boussole. Règle le cône bleu vers où tu regardes ; le gyroscope suivra ensuite tes virages.",
  none:"Ni boussole ni gyroscope. À chaque virage, tourne toi-même le cône bleu avec ces flèches.",
  calib:"Boussole imprécise : dessine quelques 8 dans l'air avec le téléphone, loin du métal."
};
function ui(){
  if(!bar) return;
  const k=mode(); shown=k;
  bar.hidden=!k; if(k) bar.querySelector('span').textContent=TXT[k];
  for(const b of bar.querySelectorAll('button')) b.hidden=!(k==='nocomp'||k==='none');
}
add0.call(window,'DOMContentLoaded',()=>{
  const st=document.createElement('style');
  st.textContent='#sosBar{position:absolute;left:8px;right:64px;top:calc(100px + var(--sat));display:flex;gap:8px;align-items:center;background:#0a1428f2;border:1px solid var(--warn);border-radius:12px;padding:8px 10px;font-size:14px;line-height:1.25}#sosBar[hidden],#sosBar button[hidden]{display:none}#sosBar span{flex:1}#sosBar button{min-width:48px;padding:0;font-size:22px}#toast{top:calc(190px + var(--sat))!important;z-index:3}#sosPhone{background:var(--panel);border:1px solid var(--line);border-radius:14px;padding:12px 14px;margin:16px 0 0;font-size:14px;color:var(--dim)}#sosPhone b{color:var(--ink)}';
  document.head.appendChild(st);
  bar=document.createElement('div'); bar.id='sosBar'; bar.hidden=true;
  bar.innerHTML='<span role="status"></span><button data-d="-10" aria-label="Tourner la direction à gauche">↺</button><button data-d="10" aria-label="Tourner la direction à droite">↻</button>';
  bar.addEventListener('click',e=>{ const b=e.target.closest('button'); if(b) manual=mod(manual+ +b.dataset.d); });
  document.querySelector('#view .bar').before(bar);
  const p=document.createElement('div'); p.id='sosPhone';
  p.innerHTML='<b>Ce téléphone : </b>'+(!caps.accel?'aucun détecteur de mouvement, le suivi des pas est impossible. La carte reste utilisable.'
    :caps.gyro&&caps.compass?'détecteur de mouvement, gyroscope et boussole présents. Tout est là pour le suivi.'
    :caps.compass?'pas de gyroscope. Les virages sont suivis à la boussole seule, donc moins sûrs près du métal : recale-toi plus souvent.'
    :caps.gyro?'pas de boussole. Au démarrage, tu règles une fois la direction à la main, puis le gyroscope suit tes virages.'
    :'ni gyroscope ni boussole. Les pas sont comptés, mais tu devras indiquer chaque virage à la main.');
  document.querySelector('#home .notes').before(p);
  setInterval(()=>{ if(active) ui(); },500);
});
})();
