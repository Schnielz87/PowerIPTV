'use strict';
const dns = require('node:dns').promises;
const net = require('node:net');
const https = require('node:https');
const {randomBytes} = require('node:crypto');
const {schedule}=require('./guide.cjs');

function fail(message,code=400) {throw Object.assign(new Error(message), {codeHTTP:code});}
function clean(s,n=100){
  return String(s??'').replace(/[\x00-\x1f\x7f"\u2028\u2029]/g,' ').replace(/\s+/g,' ').trim().slice(0,n);
}
const blocked = new net.BlockList();
for(const cidr of ['0.0.0.0/8','10.0.0.0/8','100.64.0.0/10','127.0.0.0/8',
  '169.254.0.0/16','172.16.0.0/12','192.0.0.0/24','192.0.2.0/24','192.88.99.0/24',
  '192.168.0.0/16','198.18.0.0/15','198.51.100.0/24','203.0.113.0/24','224.0.0.0/3',
  '168.63.129.16/32']) {
  const [addr,len]=cidr.split('/');blocked.addSubnet(addr,+len);
}
function validAddr(ip){return net.isIPv4(ip)&&!blocked.check(ip);}
function external(value,base) {
  let url;
  try {url=new URL(value,base);}catch{fail('Die Quelladresse ist ungültig.');}
  const h=url.hostname.replace(/\.$/,'');
  if(url.href.length>5000||url.protocol!=='https:'||url.username||url.password||
    !['','8443'].includes(url.port)||!h.includes('.')||!/^[-a-z0-9.]+$/.test(h)||
    /(?:^|\.)(?:localhost|local|internal|home|ts\.net|arpa|lan)$/.test(h)||
    (net.isIP(h)&&!validAddr(h)))fail('Nutze eine öffentliche HTTPS-Quelle auf Port 443 oder 8443, ohne Benutzerinfo im Host.');
  url.hash='';return url.href;
}
async function resolvePublic(host) {
  const results=net.isIP(host)?[host]:await dns.resolve4(host);
  if(!results.length||!results.every(validAddr))fail('Private und reservierte Netzadressen sind gesperrt.',403);
  return results[0];
}
// Validate every hop. Connect to the checked IPv4 only, retaining the TLS host name.
async function openURL(value, {signal,range,acceptRedirect=true,bearer}={},depth=0){
  const url = new URL(external(value));
  let ip;
  try{ip=await resolvePublic(url.hostname);}catch(e){if(e.codeHTTP)throw e;fail('Die Quelle ist über IPv4 nicht erreichbar.',502);}
  const headers={'User-Agent':'StreamDock/1.0','Accept-Encoding':'identity'};
  if(bearer){
    if(typeof bearer!=='string'||!/^[\x21-\x7e]{1,2048}$/.test(bearer))fail('Ungültiger API-Schlüssel.');
    headers.Authorization='Bearer '+bearer;
    acceptRedirect=false;
  }
  if(range&&/^bytes=\d+-\d*$/.test(range))headers.Range=range;
  const source=await new Promise((ok,bad)=>{
    const req=https.request({hostname:url.hostname, port:url.port||443,path:url.pathname+url.search,
      headers, signal, agent:false, family:4, autoSelectFamily:false,lookup:(_h,_o,done)=>done(null,ip,4),
      timeout:12000},ok);
    req.on('timeout',()=>req.destroy(new Error('timeout')));
    req.on('error',()=>bad(Object.assign(new Error('Keine Antwort von der HTTPS-Quelle. Adresse und Zertifikat prüfen.'),{codeHTTP:502})));
    req.end();
  });
  const status=source.statusCode;
  if([301,302,303,307,308].includes(status)&&source.headers.location){
    source.destroy();
    if(!acceptRedirect||depth>=4)fail('Weiterleitung der Quelle abgelehnt. Bitte die endgültige HTTPS-Adresse verwenden.',502);
    return openURL(external(source.headers.location,url),{signal,range,acceptRedirect},depth+1);
  }
  if(![200,206].includes(status)|| (source.headers['content-encoding']&&!/^identity$/i.test(source.headers['content-encoding']))){
    source.destroy();fail('Die Quelle lieferte keine nutzbaren Daten (HTTP '+status+').',502);
  }
  return {source,final:url.href};
}
async function readText(url,max=1024*1024,options={}){
  const {source,final}=await openURL(url,{...options,signal:options.signal?AbortSignal.any([options.signal,AbortSignal.timeout(16000)]):AbortSignal.timeout(16000)});
  let n=0; const chunks=[];
  for await (const b of source){n+=b.length;if(n>max)fail('Die Liste ist zu groß oder kein Text.',413);chunks.push(b);}
  return {text:Buffer.concat(chunks).toString('utf8').replace(/^\uFEFF/,'').trim(),final};
}
function parseList(text,base,group='Eigene Sender'){
  const entries=[], seen=new Set();let title='',cat='',tvg='',invalid=0;
  if(!/^#EXTM3U\b/i.test(text)||/^#EXT-X-/mi.test(text))fail('Hier wird eine Senderliste erwartet. Für einen HLS-Sender bitte „Einzelstream“ wählen.');
  for(let row of text.split(/\r?\n/)){
    row=row.trim();if(!row)continue;
    if(/^#EXTINF:/i.test(row)){
      const meta=row.match(/^#EXTINF:((?:[^",]|"[^"]*")*),(.*)$/i);
      title=clean(meta?.[2]||'');
      tvg=clean(row.match(/\btvg-id="([^"]*)"/i)?.[1],150);
      cat=clean(row.match(/\bgroup-title="([^"]*)"/i)?.[1],60);continue;
    }
    if(row.startsWith('#'))continue;
    try{
      const url=external(row,base);
      if(!seen.has(url)){
        const path=new URL(url).pathname;
        if(/\.(?:mpd|mkv|avi|mp4|mp3|mov|flv|m4a|webm)$/i.test(path))invalid++;
        else {seen.add(url); entries.push({name:title||'Sender '+(entries.length+1),group:cat||group,url,tvg,format:/\.ts$/i.test(path)?'ts':'hls'});}
      }else invalid++;
    }catch{invalid++;}
    if(entries.length>2000)fail('Maximal 2.000 Sender pro Installation. Bitte die Liste verkleinern.');
    title='';cat='';tvg='';
  }
  if(!entries.length)fail('Keine geeigneten HTTPS-Sender gefunden. Unterstützt werden klares HLS und MPEG-TS.');
  return {entries,invalid};
}
function rewriteHls(text,base,wrap){
  text=text.split(/\r?\n/).map(x=>x.trim()).join('\n');
  if(!/^#EXTM3U\b/.test(text)||!/^#EXT-X-(?:STREAM-INF|TARGETDURATION|I-FRAME-STREAM-INF):/m.test(text))fail('Die Quelle liefert keine HLS-Wiedergabeliste.',422);
  if(/^#EXT-X-(?:SESSION-KEY|KEY|DEFINE|CONTENT-STEERING|SESSION-DATA):/mi.test(text))fail('Nur unverschlüsselte HLS-Streams ohne Schlüssel, DRM oder Variablen werden unterstützt.',422);
  let next='segment';
  return text.split(/\r?\n/).map(s=>{
    s=s.trim();if(!s)return '';
    if(!s.startsWith('#')){
      const result=wrap(external(s,base),next); next='segment'; return result;
    }
    if(!s.startsWith('#EXT'))return '';
    if(/^#EXT-X-STREAM-INF:/.test(s))next='playlist';
    const kind=/^#EXT-X-(MEDIA|I-FRAME-STREAM-INF|RENDITION-REPORT|IMAGE-STREAM-INF):/.test(s)?'playlist':'segment';
    if(/\bURI\s*=/i.test(s)){
      if(!/^#EXT-X-(?:MEDIA|MAP|I-FRAME-STREAM-INF|PART|PRELOAD-HINT|RENDITION-REPORT|IMAGE-STREAM-INF):/.test(s))fail('Nicht unterstützte HLS-Referenz.',422);
      const rest=s.replace(/([,:])URI="[^"]+"/g,'$1');
      if(/\bURI\s*=|https?:\/\//i.test(rest))fail('Unerwartetes HLS-Format.',422);
      return s.replace(/([,:])URI="([^"]+)"/g,(_,p,x)=>p+'URI="'+wrap(external(x,base),kind)+'"');
    }
    if(/https?:\/\//i.test(s))return '';
    return s;
  }).join('\n')+'\n';
}
async function importInput(data,read=readText){
  const {mode}=data,group=clean(data.group,60)||'Eigene Sender';
  if(mode==='single'){
    const url=external(data.url);
    const name=clean(data.name);
    if(!name)fail('Bitte den Sender benennen.');
    const format=data.format==='ts'?'ts':'hls';
    if(format==='hls'){
      const {text,final}=await readText(url);
      rewriteHls(text,final,()=>'/test');
    }else{
      const {source}=await openURL(url,{signal:AbortSignal.timeout(14000)});
      let head=Buffer.alloc(0);
      for await(const b of source){head=Buffer.concat([head,b]);if(head.length>=377)break;}
      if(head[0]!==71||head[188]!==71||head[376]!==71)fail('Kein MPEG-TS-Signal erkannt.');
    }
    return {entries:[{name,group,url,format}],invalid:0};
  }
  if(mode==='file')return parseList(String(data.text||'').trim(),undefined,group);
  if(!['url','xtream','partner'].includes(mode))fail('Unbekannter Import.');
  let url=external(data.url);
  if(mode==='xtream'){
    const u=new URL(url);
    if(u.search||!data.username||!data.secret||String(data.secret).length>256||String(data.username).length>160)fail('Basisadresse, Xtream-Benutzer und Xtream-Passwort erforderlich.');
    u.pathname=u.pathname.replace(/\/$/,'')+'/get.php';
    u.search=new URLSearchParams({username:data.username,password:data.secret,type:'m3u_plus',output:'m3u8'}).toString();url=u.href;
  }
  const {text,final}=await read(url,3*1024*1024,{acceptRedirect:mode==='url',bearer:mode==='partner'?data.secret:undefined});
  if(mode==='partner'&&text.startsWith('{')){
    let rows;
    try{rows=JSON.parse(text).channels;}catch{fail('Ungültiger Partnerkatalog.');}
    if(!Array.isArray(rows)||!rows.length||rows.length>2000)fail('Der Katalog muss 1 bis 2.000 Sender enthalten.');
    const entries=rows.map(c=>{
      if(!c||!clean(c.id)||!clean(c.name)||!['hls','ts'].includes(c.format)||typeof c.url!=='string'||c.drm)
        fail('Ungültiger oder geschützter Kanal im Partnerkatalog.');
      const programs=schedule(c.programs,clean,fail);
      return {tvg:clean(c.id,150),name:clean(c.name),group:clean(c.group,60)||group,url:external(c.url,final),format:c.format,...(programs?{programs}:{})};
    });
    return {entries,invalid:0};
  }
  return parseList(text,final,group);
}
// The client receives only opaque, short-lived media references. No arbitrary URL proxy.
function mediaCache(){
  const items=new Map(),index=new Map();
  const drop=(id)=>{const entry=items.get(id);if(entry)index.delete(entry.key);items.delete(id);};
  return {
    add(channel,url,kind,ttl=1800000){
      const key=channel+'\n'+kind+'\n'+url,prev=index.get(key),old=items.get(prev);
      if(old&&old.until>Date.now()){
        old.until=Date.now()+ttl;items.delete(prev);items.set(prev,old);return prev;
      }
      if(old)drop(prev);
      // Some players reject opaque HLS paths without a recognized extension.
      // Keep just the allowlisted suffix, never a source filename or query.
      const suffix=kind==='playlist'?'.m3u8':(new URL(url).pathname.match(/\.(?:ts|m4s|mp4|aac|m4a|vtt|mp3)$/i)?.[0]||'.ts').toLowerCase();
      const id=randomBytes(18).toString('base64url')+suffix;
      if(items.size>=24000)drop(items.keys().next().value);
      items.set(id,{channel,url,kind,until:Date.now()+ttl,key});index.set(key,id);return id;
    },
    get(channel,id){
      const x=items.get(id);if(!x||channel!==x.channel||x.until<Date.now())fail('Der Stream muss neu geöffnet werden.',410);
      if(x.kind==='playlist')x.until=Date.now()+1800000;
      return x;
    },
    prune(){for(const [id,x] of items)if(x.until<Date.now())drop(id);},
    invalidate(channels){for(const [id,x] of items)if(channels.has(x.channel))drop(id);}
  };
}
module.exports={openURL,readText,rewriteHls,importInput,mediaCache,clean,fail,parseList,external,validAddr};
