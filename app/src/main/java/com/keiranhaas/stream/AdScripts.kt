package com.keiranhaas.stream

object AdScripts {
    val GUARD = """
(function(){
if(window.__streamGuard)return;
window.__streamGuard=true;
var isTop=window===window.top;
var SL={co:1,com:1,org:1,net:1,gov:1,edu:1,ac:1};
function host(u){try{return new URL(u,location.href).hostname.toLowerCase();}catch(e){return '';}}
function root(h){var p=h.split('.');if(p.length<=2)return h;var n=(SL[p[p.length-2]]&&p[p.length-1].length===2)?3:2;return p.slice(-n).join('.');}
function same(h){return root(h)===root(location.hostname);}
var kw=/(^|[\/._-])(ads?|adserver|adsystem|adservice|adverts?|advertising|banners?|popunder|popup|popads|doubleclick|syndication|exoclick|propeller\w*|clickadu|adsterra|adcash|taboola|outbrain|mgid|monetag|onclick\w*)([\/._-]|$)/i;
function report(h){try{if(window.StreamBridge)window.StreamBridge.report(h);}catch(e){}}

try{Object.defineProperty(window,'open',{value:function(){return null;},writable:false,configurable:false});}
catch(e){try{window.open=function(){return null;};}catch(e2){}}

var oc=HTMLAnchorElement.prototype.click;
HTMLAnchorElement.prototype.click=function(){
  var h=host(this.href);
  if(this.target==='_blank'||(h&&!same(h)))return;
  return oc.apply(this,arguments);
};

document.addEventListener('click',function(e){
  var a=e.target&&e.target.closest?e.target.closest('a'):null;
  if(!a)return;
  var h=host(a.href);
  if(h&&!same(h)){e.preventDefault();e.stopPropagation();}
  else if(a.target==='_blank'){a.removeAttribute('target');}
},true);

var css='ins.adsbygoogle,[id^="google_ads"],[id^="div-gpt-ad"],[class*="adsbygoogle"],[class*="banner-ad"],[id*="banner-ad"],[class*="ad-banner"],[class*="ad-container"],[class*="ad-slot"],[id*="ad-slot"],[class*="advert"],[id*="advert"],[class~="ad"],[class~="ads"],[id="ad"],[id="ads"],iframe[src*="doubleclick.net"],iframe[src*="googlesyndication"]{display:none!important}';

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
    if(f&&!kw.test(f.src||''))continue;
    el.remove();
  }
}

function scan(){
  var els=document.querySelectorAll('script[src],iframe[src],img[src],a[href]');
  for(var i=0;i<els.length;i++){
    var e=els[i],tag=e.tagName,u=tag==='A'?e.href:e.src;
    if(!u)continue;
    var h=host(u);
    if(!h||same(h))continue;
    var t=tag==='IMG'?h:u;
    if(kw.test(t)){
      report(h);
      if(tag==='A'){e.removeAttribute('target');e.removeAttribute('href');}
      else{e.remove();}
    }
  }
  if(isTop)overlays();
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
setInterval(sched,2000);
sched();
})();
""".trimIndent()
}