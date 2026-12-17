package com.keiranhaas.stream

object AdScripts {

    val GUARD: String by lazy {
        TEMPLATE.replace(
            "__ALLOWED__",
            Config.ALLOWED_HOSTS.joinToString(",") { "'" + it.lowercase() + "'" }
        )
    }

    private val TEMPLATE = """
(function(){
if(window.__streamGuard)return;
window.__streamGuard=true;
try{
  var noop=function(){};
  var stub=new Proxy(function(){},{get:function(){return noop;},apply:function(){}});
  Object.defineProperty(window,'aclib',{value:stub,writable:false,configurable:false});
}catch(e){}
var isTop=window===window.top;
var ALLOWED=[__ALLOWED__];
var SL={co:1,com:1,org:1,net:1,gov:1,edu:1,ac:1};
function host(u){try{return new URL(u,location.href).hostname.toLowerCase();}catch(e){return '';}}
function root(h){var p=h.split('.');if(p.length<=2)return h;var n=(SL[p[p.length-2]]&&p[p.length-1].length===2)?3:2;return p.slice(-n).join('.');}
function same(h){return root(h)===root(location.hostname);}
function trusted(h){
  if(same(h))return true;
  for(var i=0;i<ALLOWED.length;i++){var d=ALLOWED[i];if(h===d||h.endsWith('.'+d))return true;}
  return false;
}
var kw=/(^|[\/._-])(ads?|adserver|adsystem|adservice|adverts?|advertising|banners?|popunder|popup|popads|doubleclick|syndication|exoclick|propeller\w*|clickadu|adsterra|adcash|taboola|outbrain|mgid|monetag|onclick\w*)([\/._-]|${'$'})/i;
var adult=/(porn|xxx|nsfw|hookup|escort|camgirl|livejasmin|chaturbate|stripchat|bongacams|(^|[\/._-])(sex|adult|dating|milf)([\/._-]|${'$'}))/i;
function bad(u,h,t){return kw.test(t)||adult.test(u);}
function report(h){try{if(window.StreamBridge)window.StreamBridge.report(h);}catch(e){}}

var last=null,replay=false;
document.addEventListener('click',function(e){
  if(e.isTrusted&&!replay)last={time:Date.now(),href:location.href,prevented:undefined};
},true);
window.addEventListener('click',function(e){
  if(last&&e.isTrusted)last.prevented=e.defaultPrevented;
},false);

function isFloater(el){
  var s=getComputedStyle(el);
  return (s.position==='fixed'||s.position==='absolute')&&(parseInt(s.zIndex,10)||0)>=100&&(el.innerText||'').trim()==='';
}

function retry(){try{if(window.StreamBridge)window.StreamBridge.blocked();}catch(e){}}

function replayAt(px,py){
  var l=last;
  if(l&&Date.now()-l.time<1500&&(l.prevented===false||location.href!==l.href))return;
  var dpr=window.devicePixelRatio||1,x=px/dpr,y=py/dpr;
  var els=document.elementsFromPoint?document.elementsFromPoint(x,y):[];
  for(var i=0;i<els.length;i++){
    var an=els[i].closest?els[i].closest('a[href]'):null;
    if(an&&!/^javascript:/i.test(an.getAttribute('href')||'')){
      var h=host(an.href);
      if(h&&trusted(h)){location.href=an.href;return;}
    }
  }
  for(var j=0;j<els.length;j++){
    var el=els[j];
    if(el===document.documentElement||el===document.body)continue;
    if(el.tagName==='IFRAME'){
      var fh=host(el.src||'');
      if(!fh||!trusted(fh)){
        var p=el;
        while(p.parentElement&&p.parentElement!==document.body&&isFloater(p.parentElement))p=p.parentElement;
        if(fh)report(fh);
        p.remove();
        continue;
      }
    }
    if(isFloater(el)){el.remove();continue;}
    replay=true;
    try{el.click();}catch(e){}
    replay=false;
    return;
  }
}
if(isTop)window.__streamReplay=replayAt;

var fakeOpen=function(){retry();return null;};
try{Object.defineProperty(window,'open',{value:fakeOpen,writable:false,configurable:false});}
catch(e){try{window.open=fakeOpen;}catch(e2){}}

var oc=HTMLAnchorElement.prototype.click;
HTMLAnchorElement.prototype.click=function(){
  var h=host(this.href);
  if(this.target==='_blank'||(h&&!trusted(h))){retry();return;}
  return oc.apply(this,arguments);
};

document.addEventListener('click',function(e){
  var a=e.target&&e.target.closest?e.target.closest('a'):null;
  if(!a)return;
  var h=host(a.href);
  if(h&&!trusted(h)){e.preventDefault();e.stopPropagation();retry();}
  else if(a.target==='_blank'){a.removeAttribute('target');}
},true);

document.addEventListener('submit',function(e){
  var f=e.target;
  if(f&&f.target==='_blank'){e.preventDefault();e.stopPropagation();}
},true);

var css='ins.adsbygoogle,[id^="google_ads"],[id^="div-gpt-ad"],[class*="adsbygoogle"],[class*="banner-ad"],[id*="banner-ad"],[class*="ad-banner"],[class*="ad-container"],[class*="ad-slot"],[id*="ad-slot"],[class*="advert"],[id*="advert"],[class~="ad"],[class~="ads"],[id="ad"],[id="ads"],iframe[src*="doubleclick.net"],iframe[src*="googlesyndication"]{display:none!important}';

var SIZES=[[300,250],[728,90],[320,50],[468,60],[300,600],[160,600],[970,250],[320,100],[336,280],[250,250],[120,600],[300,50],[970,90]];
function adSize(w,h){
  for(var i=0;i<SIZES.length;i++){if(Math.abs(w-SIZES[i][0])<=3&&Math.abs(h-SIZES[i][1])<=3)return true;}
  return false;
}

function overlays(){
  var b=document.body;
  if(!b||b.querySelector('video'))return;
  var vw=innerWidth,vh=innerHeight,c=b.children;
  for(var i=c.length-1;i>=0;i--){
    var el=c[i];
    if(el.tagName==='SCRIPT'||el.tagName==='STYLE')continue;
    var s=getComputedStyle(el);
    if(s.position!=='fixed'&&s.position!=='absolute')continue;
    if(el.offsetWidth<vw*0.9||el.offsetHeight<vh*0.9)continue;
    if((parseInt(s.zIndex,10)||0)<100)continue;
    if((el.innerText||'').trim()!==''||el.querySelector('video,canvas,input,button,select,textarea'))continue;
    var f=el.querySelector('iframe');
    if(f){var fh=host(f.src||'');if(fh&&trusted(fh))continue;}
    el.remove();
  }
}

function floaters(){
  var b=document.body;
  if(!b)return;
  var fr=b.querySelectorAll('iframe');
  for(var i=0;i<fr.length;i++){
    var f=fr[i],h=host(f.src||'');
    if(!h||trusted(h))continue;
    var el=f,hit=null;
    while(el&&el!==b){
      var s=getComputedStyle(el);
      if((s.position==='fixed'||s.position==='absolute')&&(parseInt(s.zIndex,10)||0)>=100)hit=el;
      el=el.parentElement;
    }
    if(hit&&!hit.querySelector('video')&&(hit.innerText||'').trim().length<40){
      report(h);hit.remove();
    }
  }
}

function scan(){
  var els=document.querySelectorAll('script[src],iframe[src],img[src],a[href]');
  for(var i=0;i<els.length;i++){
    var e=els[i],tag=e.tagName,u=tag==='A'?e.href:e.src;
    if(!u)continue;
    var h=host(u);
    if(!h||trusted(h))continue;
    if(tag==='IFRAME'){
      var r=e.getBoundingClientRect();
      if(r.width<5||r.height<5||adSize(r.width,r.height)){report(h);e.remove();continue;}
    }
    var t=tag==='IMG'?h:u;
    if(bad(u,h,t)){
      report(h);
      if(tag==='A'){e.removeAttribute('target');e.removeAttribute('href');}
      else{e.remove();}
    }
  }
  if(isTop){overlays();floaters();}
}

var timer=null;
function sched(){
  if(timer)return;
  timer=setTimeout(function(){timer=null;try{scan();}catch(e){}},300);
}

var st=document.createElement('style');
st.textContent=css;
(document.head||document.documentElement).appendChild(st);
new MutationObserver(sched).observe(document.documentElement,{childList:true,subtree:true});
setInterval(sched,1500);
sched();

var lastVideoSrc=null,videoPauseState=false;
function findVideo(){
  var v=document.querySelector('video');
  if(v)return v;
  var ifr=document.querySelectorAll('iframe');
  for(var i=0;i<ifr.length;i++){
    try{var iv=ifr[i].contentDocument&&ifr[i].contentDocument.querySelector('video');if(iv)return iv;}catch(e){}
  }
  return null;
}
function checkVideo(){
  var v=findVideo();
  var src=v&&(v.currentSrc||v.src)||null;
  if(src&&/^(blob:|data:)/i.test(src))src=null;
  if(src!==lastVideoSrc){
    lastVideoSrc=src;
    try{if(window.CastBridge)window.CastBridge.videoFound(src||'');}catch(e){}
  }
}
window.__streamSetCasting=function(active){
  var v=findVideo();
  if(!v)return;
  if(active){videoPauseState=!v.paused;try{v.pause();}catch(e){}}
  else if(videoPauseState){try{v.play();}catch(e){}}
};
if(isTop)setInterval(checkVideo,1500);
})();
""".trimIndent()
}