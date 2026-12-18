'use strict';
const fs=require('node:fs'),path=require('node:path'),os=require('node:os');
const http=require('node:http'),crypto=require('node:crypto');
const {token,same,derive,createStore}=require('./store.cjs');
const {makeLive,send,asset}=require('./live.cjs');
const {createCatalog,removeChannels}=require('./catalog.cjs');
const {wireIdentity,wireSetup}=require('./wire.cjs');
const {enroll,counter,verifyMfa}=require('./mfa.cjs');
const {fail,clean,importInput}=require('./sources.cjs');
const QR=require('./QRCode');
const providers=new Set(['dazn','rtl','sky','netflix','custom']);
function qrCode(text){const qr=new QR(0,0);qr.addData(text);qr.make();return qr.modules;}
function number(input,min,max){
  const n=Number(input);if(!Number.isInteger(n)||n<min||n>max)fail('Zahl außerhalb des Bereichs '+min+' bis '+max+'.');return n;
}
function channelSelection(ids,data,allowEmpty=false){
  if(ids===undefined&&allowEmpty)ids=[];
  if(!Array.isArray(ids)||(!ids.length&&!allowEmpty))fail('Bitte mindestens einen Sender wählen.');
  const valid=new Set(data.channels.map(c=>c.id));
  if(!ids.every(x=>valid.has(x)))fail('Die Senderliste hat sich geändert. Bitte neu laden.');
  return [...new Set(ids)];
}
function packageSelection(ids,data){
  if(ids===undefined)return [];
  const valid=new Set((data.packages||[]).map(p=>p.id));
  if(!Array.isArray(ids)||!ids.every(x=>valid.has(x)))fail('Die Paketliste hat sich geändert. Bitte neu laden.');
  return [...new Set(ids)];
}
function settings(b,data){
  const vpn=String(b.vpn||'').trim().toLowerCase();
  if(vpn&&!/^[^@\s,]{1,125}@[^@\s,]{1,125}$/.test(vpn)&&!wireIdentity(vpn))fail('Gültige Tailscale-Adresse oder WireGuard-Geräte-IP angeben.');
  const until=Number(b.until||0);
  if(!Number.isSafeInteger(until)||until<0||until>8640000000000000)fail('Ablaufdatum ungültig.');
  const ids=channelSelection(b.ids,data,true),pkgs=packageSelection(b.pkgs,data);
  if(!ids.length&&!pkgs.length)fail('Bitte mindestens ein Paket oder einen Sender wählen.');
  return {ids,pkgs,vpn,until,limit:number(b.limit??2,1,25)};
}
function createDevices(data,b){
  const opts=settings(b,data),amount=number(b.amount??1,1,100);
  const peers=String(b.peers||'').split(/\r?\n/).map(x=>x.trim().toLowerCase()).filter(Boolean);
  if(peers.length&&(opts.vpn||peers.length!==amount||new Set(peers).size!==amount))fail('Eine eigene VPN-Zuordnung je Zugang angeben. Bitte keine doppelten Einträge.');
  if(opts.vpn&&amount>1)fail('Für mehrere Zugänge bitte eine Zeile je VPN-Gerät verwenden.');
  if(opts.until&&opts.until<=Date.now())fail('Das Ablaufdatum muss in der Zukunft liegen.');
  const users=new Set(data.devices.map(d=>d.user));
  const ids=new Set(data.devices.map(d=>d.id));
  const used=new Set(data.devices.flatMap(d=>[d.pass,d.key]));
  const unique=(set,n)=>{let value;do{value=token(n);}while(set.has(value));set.add(value);return value;};
  const names=String(b.names||'').split('\n').map(s=>clean(s,60)).filter(Boolean);
  if(names.length>1&&names.length!==amount)fail('Bitte genau einen Namen je Zugang eintragen oder nur einen gemeinsamen Namen.');
  const newIds=[];
  for(let i=0;i<amount;i++){
    let user;
    do{user='sd'+crypto.randomBytes(6).toString('hex');}while(users.has(user));users.add(user);
    const name=names.length>1?names[i]:(names[0]||'Zugang')+(amount===1&&names[0]?'':' '+String(data.devices.length+1).padStart(2,'0'));
    const id=unique(ids,12);newIds.push(id);
    // pass = Xtream-Passwort (144 Bit), key = getrennter Schlüssel für die M3U-Adresse (144 Bit).
    const vpn=peers.length?settings({...b,vpn:peers[i]},data).vpn:opts.vpn;
    data.devices.push({...opts,vpn,id,user,pass:unique(used,18),key:unique(used,18),name,enabled:true,created:Math.floor(Date.now()/1000)});
  }
  return newIds;
}
const JOB=/^[A-Za-z0-9_-]{16,64}$/;
// Ein Auftragsschlüssel je geöffnetem Dialog: Doppelklick oder Wiederholung nach Verbindungsabbruch
// liefert dasselbe Ergebnis, statt eine zweite Charge anzulegen. Die Charge wird atomar geschrieben.
function createJob(data,b){
  if(b.job!==undefined&&!JOB.test(String(b.job)))fail('Auftragsschlüssel ungültig.');
  data.jobs??={};
  if(b.job&&data.jobs[b.job])return {ids:data.jobs[b.job].ids,repeated:true};
  const ids=createDevices(data,b);
  if(b.job){
    data.jobs[b.job]={ids,at:Date.now()};
    const keys=Object.keys(data.jobs);
    for(const k of keys)if(data.jobs[k].at<Date.now()-7*86400000)delete data.jobs[k];
    for(const k of Object.keys(data.jobs).slice(0,-500))delete data.jobs[k];
  }
  return {ids,repeated:false};
}
function listDevices(store,live,b){
  const q=String(b.q||'').trim().toLowerCase().slice(0,100),filter=String(b.filter||''),sort=String(b.sort||'new');
  const size=number(b.size??50,1,100),page=number(b.page??0,0,1e6);
  let items=store.data.devices.map(d=>({d,s:live.devices(d)}));
  if(q)items=items.filter(({d})=>(d.name+' '+d.user).toLowerCase().includes(q));
  if(filter==='active')items=items.filter(x=>x.s.active);
  else if(filter==='playing')items=items.filter(x=>x.s.playing.length);
  else if(filter==='inactive')items=items.filter(x=>!x.s.active);
  else if(filter.startsWith('pkg:'))items=items.filter(({d})=>(d.pkgs||[]).includes(Number(filter.slice(4))));
  if(sort==='name')items.sort((a,b)=>a.d.name.localeCompare(b.d.name,'de'));
  else if(sort==='old')items=items.slice();
  else if(sort==='until')items.sort((a,b)=>(a.d.until||Infinity)-(b.d.until||Infinity));
  else items=items.slice().reverse();
  return {total:items.length,page,size,items:items.slice(page*size,page*size+size).map(({d,s})=>publicDevice(d,s))};
}
function publicDevice({pass,key,...d},s){return {...d,...s};}
async function body(req){
  if(req.method!=='POST'||req.headers['x-streamdock']!=='1'||!/^application\/json\b/.test(req.headers['content-type']||''))fail('Anfrage abgelehnt.',403);
  const bytes=[];let n=0;
  for await (const chunk of req){n+=chunk.length;if(n>4*1024*1024)fail('Maximal 4 MB.',413);bytes.push(chunk);}
  try{const x=JSON.parse(Buffer.concat(bytes));if(!x||typeof x!=='object'||Array.isArray(x))throw Error();return x;}catch{fail('Eingabe nicht lesbar.');}
}
function start({dir,port=8787,vpn=null,open=false,quiet=false,activate=null,wire=null,feedLoader,upstream,revealMs=600000}){
  if(wire&&vpn)fail('Nur einen VPN-Modus wählen.');
  const local='127.0.0.1:'+port,base=vpn?'https://'+vpn.host:'http://'+local;
  const mediaBase=wire?wire.base:base;
  const store=createStore(dir,wire?.keyFile),live=makeLive(store,mediaBase,wire?'10.78.0.2':vpn?.owner,upstream);
  const catalog=createCatalog(store,live,feedLoader);
  const sessions=new Map(),attempts=new Map(),unlocked=new Map();
  const forget=sid=>{sessions.delete(sid);unlocked.delete(sid);};
  const forgetAll=()=>{sessions.clear();unlocked.clear();pair=null;};
  function authorize(id){sessions.set(id,Date.now()+8*3600000);unlocked.set(id,Date.now()+revealMs);}
  let authenticating=false,pair=null;
  const second=()=>!!store.data.admin?.factor;
  function throttle(key){
    const tries=(attempts.get(key)||[]).filter(t=>t>Date.now()-60000);
    if(tries.length>=5||authenticating)fail('Bitte etwas warten und erneut anmelden.',429);
    tries.push(Date.now());attempts.set(key,tries);authenticating=true;
  }
  function snapshot(){
    const {devices,channels,accounts}=store.data;
    return {base:mediaBase,vpn:!!(vpn||wire),network:wire?'wireguard':vpn?'tailscale':'local',mfa:second(),
      feeds:catalog.publicState(),accounts,channels:channels.map(({id,name,group,provider,format,feed})=>({id,name,group,provider,format,feed})),
      stats:{...live.stats,rss:Math.round(process.memoryUsage().rss/1048576)},
      packages:store.data.packages||[],counts:live.counts(),
      recent:devices.slice(-4).reverse().map(d=>publicDevice(d,live.devices(d)))};
  }
  async function route(req,res,isWire=false){
    for(const [name,value] of Object.entries({
      'Cache-Control':'private, no-store','X-Content-Type-Options':'nosniff','Referrer-Policy':'no-referrer',
      'Cross-Origin-Resource-Policy':'same-origin','X-Frame-Options':'DENY',
      'Content-Security-Policy':"default-src 'self'; base-uri 'none'; frame-ancestors 'none'; object-src 'none'; form-action 'self'; img-src 'self' blob: data:; media-src 'self'; style-src 'self' 'unsafe-inline'; script-src 'self'"
    }))res.setHeader(name,value);
    const host=req.headers.host;
    if(isWire){
      const peer=req.socket.remoteAddress;
      if(host!==new URL(mediaBase).host||!wireIdentity(peer)||!['GET','HEAD'].includes(req.method)||
        req.headers.origin||req.headers['x-forwarded-for']||req.headers['tailscale-user-login'])fail('Kein Zugriff.',403);
      const url=new URL(req.url,mediaBase);
      if(url.origin!==mediaBase||!/^\/(?:(?:m3u|live|part)\/|(?:get|player_api|xmltv)\.php$)/.test(url.pathname))
        fail('Auf diesem Anschluss sind nur Medien erreichbar.',403);
      return live.handle(req,res,url,peer);
    }
    const remote=!!vpn&&host===vpn.host;
    const identity=String(req.headers['tailscale-user-login']||'').trim().toLowerCase();
    if((!remote&&host!==local)||(remote&&!identity)||(!remote&&(vpn||identity||req.headers['x-forwarded-for'])))fail('Falscher Host oder VPN-Identität fehlt.',403);
    if(!/^\/(?![\/\\])/.test(req.url))fail('Ungültiger Pfad.');
    const u=new URL(req.url,base),k=u.pathname;
    if(u.origin!==base||req.headers.origin&&req.headers.origin!==base||req.headers['sec-fetch-site']==='cross-site')fail('Externe Anfrage abgelehnt.',403);
    if(['/get.php','/player_api.php','/xmltv.php'].includes(k)||/^\/(part|live|m3u)\//.test(k)){
      if(wire)fail('Wiedergabe nur über WireGuard.',403);
      if(!['GET','HEAD'].includes(req.method))fail('Nur GET oder HEAD.',405);
      return live.handle(req,res,u,remote?identity:'');
    }
    if(remote&&identity!==vpn.owner)fail('Verwaltung nur für das Serverkonto.',403);
    const types={'/':'text/html; charset=utf-8','/ui.js':'application/javascript; charset=utf-8','/icons.js':'application/javascript; charset=utf-8','/style.css':'text/css','/400.woff':'font/woff','/700.woff':'font/woff','/mark.svg':'image/svg+xml'};
    if(Object.hasOwn(types,k))return send(res,fs.readFileSync(path.join(__dirname,'..','public',k==='/'?'index.html':k.slice(1))),types[k]);
    const sid=req.headers.cookie?.match(/(?:^|; *)sd=([A-Za-z0-9_-]+)/)?.[1];
    const signed=(sessions.get(sid)||0)>Date.now();
    const cookie='; Path=/; HttpOnly; SameSite=Strict'+(vpn?'; Secure':'');
    if(k==='/api/state')return send(res,signed?snapshot():{setup:!store.data.admin,mfa:second()});
    if(k==='/api/login'){
      const b=await body(req);
      const addr=identity||'local';
      throttle(addr);
      try{
        const a=store.data.admin;
        if(!a){
          if(!same(b.code,store.code))fail('Bitte den Startcode aus dem Serverfenster eingeben.',401);
          const salt=token(),hash=await derive(b.password,salt);
          store.change(data=>{data.admin={salt,hash};});store.complete();
        }else if(!same(await derive(b.password,a.salt),a.hash))fail('Das Passwort stimmt nicht.',401);
        let recovered=false;
        if(a?.factor){
          const factor=verifyMfa(a.factor,b.otp);
          if(!factor){forgetAll();recovered=true;}
          store.change(data=>{data.admin.factor=factor;});
        }
        const id=token(32);forget(sid);
        for(const [key,expiry] of sessions)if(expiry<=Date.now())forget(key);
        authorize(id);attempts.delete(addr);
        res.setHeader('Set-Cookie','sd='+id+cookie);return send(res,{...snapshot(),recovered});
      }finally{authenticating=false;}
    }
    if(!signed)fail('Bitte neu anmelden.',401);
    if(/^\/preview\/[12]\.mp4$/.test(k)){
      const filename=asset(k.slice(9)),length=fs.statSync(filename).size;
      const r=req.headers.range?.match(/^bytes=(\d+)-(\d*)$/);
      const start=r?Number(r[1]):0,end=r?.[2]?Math.min(+r[2],length-1):length-1;
      if(start>end)fail('Ungültiger Bereich.',416);
      res.setHeader('Accept-Ranges','bytes');
      if(r){res.statusCode=206;res.setHeader('Content-Range','bytes '+start+'-'+end+'/'+length);}
      res.setHeader('Content-Length',end-start+1);res.setHeader('Content-Type','video/mp4');
      const stream=fs.createReadStream(filename,{start,end});res.on('close',()=>stream.destroy());stream.on('error',()=>res.destroy());return stream.pipe(res);
    }
    if(!k.startsWith('/api/'))fail('Nicht vorhanden.',404);
    const b=await body(req);
    if(!(sessions.get(sid)>Date.now()))fail('Bitte neu anmelden.',401);
    if(k==='/api/logout'){forget(sid);if(pair?.sid===sid)pair=null;res.setHeader('Set-Cookie','sd=; Max-Age=0'+cookie);return send(res,{});}
    if(k==='/api/create'){
      const {ids,repeated}=store.change(data=>createJob(data,b));
      const created=ids.map(id=>store.data.devices.find(d=>d.id===id)).filter(Boolean);
      return send(res,{...snapshot(),created:created.map(d=>publicDevice(d,live.devices(d))),repeated});
    }
    if(k==='/api/devices')return send(res,listDevices(store,live,b));
    if(k==='/api/device-get'){
      const d=store.data.devices.find(x=>x.id===b.id);if(!d)fail('Zugang fehlt.',404);
      return send(res,publicDevice(d,live.devices(d)));
    }
    if(k==='/api/password'||k==='/api/factor'||k==='/api/unlock'){
      const key='admin-change';throttle(key);
      try{
        const a=store.data.admin;
        if(k==='/api/factor'&&b.action==='confirm'){
          if(second()||!pair||pair.sid!==sid||pair.until<Date.now())fail('Einrichtung abgelaufen. Bitte neu starten.',409);
          const f=pair.data,last=counter(f.secret,b.otp);
          store.change(data=>{data.admin.factor={...f,last};});
        }else{
          if(!same(await derive(String(b.old||''),a.salt),a.hash))fail('Das bisherige Passwort stimmt nicht.',401);
          if(!sessions.has(sid))fail('Sitzung beendet.',401);
          if(k==='/api/unlock'){
            unlocked.set(sid,Date.now()+revealMs);attempts.delete(key);return send(res,{ok:true});
          }else if(k==='/api/password'){
            if(b.password!==b.again)fail('Die neuen Passwörter stimmen nicht überein.');
            const salt=token(),hash=await derive(b.password,salt);
            store.change(data=>{data.admin={...data.admin,salt,hash,changed:Date.now()};});
          }else if(!second()&&b.action==='begin'){
            const x=enroll();
            pair={sid,data:x.privateData,until:Date.now()+300000};
            attempts.delete(key);
            return send(res,{manual:x.manual,rescue:x.rescue,qr:qrCode(x.uri)});
          }else if(second()&&b.action==='disable'){
            verifyMfa(a.factor,b.otp);
            store.change(data=>{delete data.admin.factor;});
          }else fail('Unzulässige Sicherheitsänderung.');
        }
        pair=null;attempts.delete(key);
        const id=token(32);forgetAll();authorize(id);
        res.setHeader('Set-Cookie','sd='+id+cookie);return send(res,{ok:true,mfa:second()});
      }finally{authenticating=false;}
    }
    if(k==='/api/package'){
      store.change(data=>{
        data.packages??=[];data.nextPkg??=1;
        if(b.action==='create'){
          const name=clean(b.name,60);if(!name)fail('Bitte das Paket benennen.');
          data.packages.push({id:data.nextPkg++,name,ids:channelSelection(b.ids,data)});
        }else{
          const p=data.packages.find(x=>x.id===b.id);if(!p)fail('Paket fehlt.',404);
          if(b.action==='edit'){p.name=clean(b.name,60)||p.name;p.ids=channelSelection(b.ids,data);}
          else if(b.action==='delete'){
            data.packages=data.packages.filter(x=>x!==p);
            for(const d of data.devices){d.pkgs=(d.pkgs||[]).filter(x=>x!==p.id);if(!d.pkgs.length&&!d.ids.length)d.enabled=false;}
          }else fail('Aktion fehlt.');
        }
      });
      live.recheck();return send(res,snapshot());
    }
    if(k==='/api/details'||k==='/api/export'){
      if(!(unlocked.get(sid)>Date.now()))fail('Bitte für den Abruf der Zugangsdaten erneut bestätigen.',428);
      const d=store.data.devices.find(x=>x.id===b.id);if(!d)fail('Zugang fehlt.',404);
      if(k==='/api/export')return send(res,live.exportFile(d));
      const info=live.details(d);return send(res,{...info,qr:qrCode(info.url)});
    }
    if(k==='/api/device'){
      store.change(data=>{
        const d=data.devices.find(x=>x.id===b.id);if(!d)fail('Zugang nicht gefunden.',404);
        switch(b.action){
          case 'edit':Object.assign(d,settings(b,data),{name:clean(b.name,60)||d.name});break;
          case 'enable':d.enabled=!!b.enabled;break;
          case 'rotate':d.pass=token(18);d.key=token(18);break;
          case 'rotate-link':d.key=token(18);break;
          case 'delete':data.devices=data.devices.filter(x=>x!==d);break;
          default:fail('Aktion fehlt.');
        }
      });
      live.stop(b.id);return send(res,snapshot());
    }
    if(k==='/api/channel'){
      store.change(data=>{
        const c=data.channels.find(x=>x.id===b.id);if(!c)fail('Sender fehlt.');
        if(b.action==='delete'&&c.format!=='demo'){
          removeChannels(data,new Set([c.id]));
        }else if(b.action==='edit'&&clean(b.name)){c.name=clean(b.name);c.group=clean(b.group,60)||c.group;}
        else fail('Unzulässige Änderung.');
      });
      if(b.action==='delete')live.invalidate(new Set([b.id]));
      live.recheck();return send(res,snapshot());
    }
    if(k==='/api/feed-preview'){
      const result=await catalog.check(b,sid);
      if(!(sessions.get(sid)>Date.now()))fail('Bitte neu anmelden.',401);
      return send(res,result);
    }
    if(k==='/api/feed-apply'){catalog.apply(b,sid);return send(res,snapshot());}
    if(k==='/api/feed'){catalog.modify(b);return send(res,snapshot());}
    if(k==='/api/profile'&&providers.has(b.provider)){
      store.change(data=>{data.accounts[b.provider]=clean(b.label,100);});return send(res,snapshot());
    }
    if(k==='/api/import'&&providers.has(b.provider)){
      const {entries,invalid}=await importInput(b);
      if(!(sessions.get(sid)>Date.now()))fail('Anmeldung abgelaufen.',401);
      const imported=store.change(data=>{
        const seen=new Set(data.channels.map(c=>c.url));
        const add=entries.filter(c=>!seen.has(c.url));
        if(add.length+data.channels.length>2000)fail('Diese Version verwaltet bis zu 2.000 Sender pro Installation.');
        for(const c of add)data.channels.push({...c,id:data.next++,provider:b.provider});
        return add.length;
      });
      return send(res,{...snapshot(),imported,skipped:invalid+entries.length-imported});
    }
    fail('Funktion fehlt.',404);
  }
  const listener=isWire=>http.createServer({requestTimeout:30000,headersTimeout:12000},(req,res)=>route(req,res,isWire).catch(e=>{
    if(res.headersSent||res.destroyed){res.destroy();return;}
    send(res,{error:e.codeHTTP?e.message:'Anfrage gescheitert. Quelle oder Server prüfen.'},undefined,e.codeHTTP||500);
  }));
  const server=listener(false),media=wire?listener(true):null;
  server.on('close',()=>{catalog.close();live.close();if(media){media.close();media.closeAllConnections();}});
  server.listen(port,'127.0.0.1',()=>{
    if(media){
      media.once('error',()=>{console.error('VPN-Socket fehlt.');server.close();server.closeAllConnections();process.exitCode=1;});
      media.listen(wire.socket);
    }
    if(activate){
      try{
        const result=activate(port);
        if(result.host!==vpn.host||result.owner!==vpn.owner)throw Error('Das VPN-Konto hat sich geändert. Bitte neu starten.');
      }catch(e){console.error(e.message);server.close();server.closeAllConnections();process.exitCode=1;return;}
    }
    if(!quiet){
      console.log('\nStreamDock   '+base+'\nModus: '+(wire?'Medien über WireGuard, Verwaltung lokal':vpn?'Tailscale Serve':'nur dieser PC')+'\n');
      if(store.code&&process.stdout.isTTY)console.log('Einmaliger Startcode: '+store.code+'\n');
      if(store.code&&!process.stdout.isTTY)console.log('Startcode in '+path.join(dir,'start-code.txt'));
    }
    if(open&&process.platform==='win32'){
      const link=base+'/'+(store.code?'#'+store.code:'');
      require('node:child_process').spawn('explorer.exe',[link],{detached:true,stdio:'ignore'}).on('error',()=>{}).unref();
    }
  });
  return server;
}
module.exports={start,createDevices};
if(require.main===module){
  if(Number(process.versions.node.split('.')[0])<22)throw Error('Node.js 22 oder neuer erforderlich.');
  const port=8787;
  const dir=process.env.STREAMDOCK_DATA||path.join(process.env.LOCALAPPDATA||os.homedir(),process.platform==='win32'?'StreamDock':'.streamdock');
  const vpn=require('./vpn.cjs');
  try{
    if(process.argv.includes('--activate-vpn')&&!fs.existsSync(path.join(dir,'streamdock.dat')))throw Error('Zuerst den lokalen Zugang einrichten.');
    const activate=process.argv.includes('--activate-vpn')?vpn.activate:null;
    const network=activate||process.argv.includes('--vpn')?vpn.info():null;
    const wire=process.argv.includes('--wireguard')?wireSetup():null;
    start({dir,port,vpn:network,activate,wire,open:process.argv.includes('--open')}).on('error',e=>{
      console.error(e.code==='EADDRINUSE'?'Port 8787 belegt. Läuft StreamDock bereits?':'Serverstart fehlgeschlagen: '+e.code);process.exitCode=1;});
  }catch(e){console.error('Start nicht möglich: '+e.message);process.exitCode=1;}
}
