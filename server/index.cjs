'use strict';
const fs=require('node:fs'),path=require('node:path'),os=require('node:os');
const http=require('node:http'),crypto=require('node:crypto');
const {token,same,derive,createStore}=require('./store.cjs');
const {makeLive,send,asset}=require('./live.cjs');
const {fail,clean,importInput}=require('./sources.cjs');
const QR=require('./QRCode');
const providers=new Set(['dazn','rtl','sky','netflix','custom']);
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
  if(vpn&&!/^[^@\s,]{1,125}@[^@\s,]{1,125}$/.test(vpn))fail('VPN-Konto als E-Mail-Adresse angeben.');
  const until=Number(b.until||0);
  if(!Number.isSafeInteger(until)||until<0||until>8640000000000000)fail('Ablaufdatum ungültig.');
  const ids=channelSelection(b.ids,data,true),pkgs=packageSelection(b.pkgs,data);
  if(!ids.length&&!pkgs.length)fail('Bitte mindestens ein Paket oder einen Sender wählen.');
  return {ids,pkgs,vpn,until,limit:number(b.limit??2,1,25)};
}
function createDevices(data,b){
  const opts=settings(b,data),amount=number(b.amount??1,1,100);
  if(opts.vpn&&amount>1)fail('Lege die Gruppe ohne gemeinsames VPN-Konto an und ordne jeder Person anschließend ihr eigenes Konto zu.');
  if(opts.until&&opts.until<=Date.now())fail('Das Ablaufdatum muss in der Zukunft liegen.');
  const users=new Set(data.devices.map(d=>d.user));
  const names=String(b.names||'').split('\n').map(s=>clean(s,60)).filter(Boolean);
  if(names.length>1&&names.length!==amount)fail('Bitte genau einen Namen je Zugang eintragen oder nur einen gemeinsamen Namen.');
  const newIds=[];
  for(let i=0;i<amount;i++){
    let user;
    do{user='sd'+crypto.randomBytes(6).toString('hex');}while(users.has(user));users.add(user);
    const name=names.length>1?names[i]:(names[0]||'Zugang')+(amount===1&&names[0]?'':' '+String(data.devices.length+1).padStart(2,'0'));
    const id=token(12);newIds.push(id);
    // pass = Xtream-Passwort (144 Bit), key = getrennter Schlüssel für die M3U-Adresse (144 Bit).
    data.devices.push({...opts,id,user,pass:token(18),key:token(18),name,enabled:true,created:Math.floor(Date.now()/1000)});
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
function start({dir,port=8787,vpn=null,open=false,quiet=false,activate=null}){
  const local='127.0.0.1:'+port,base=vpn?'https://'+vpn.host:'http://'+local;
  const store=createStore(dir),live=makeLive(store,base,vpn?.owner);
  const sessions=new Map(),attempts=new Map();
  let authenticating=false;
  function snapshot(){
    const {devices,channels,accounts}=store.data;
    return {base,vpn:!!vpn,accounts,channels:channels.map(({url,...c})=>c),
      stats:{...live.stats,rss:Math.round(process.memoryUsage().rss/1048576)},
      packages:store.data.packages||[],counts:live.counts(),
      recent:devices.slice(-4).reverse().map(d=>publicDevice(d,live.devices(d)))};
  }
  async function route(req,res){
    for(const [name,value] of Object.entries({
      'Cache-Control':'private, no-store','X-Content-Type-Options':'nosniff','Referrer-Policy':'no-referrer',
      'Cross-Origin-Resource-Policy':'same-origin','X-Frame-Options':'DENY',
      'Content-Security-Policy':"default-src 'self'; base-uri 'none'; frame-ancestors 'none'; object-src 'none'; form-action 'self'; img-src 'self' blob: data:; media-src 'self'; style-src 'self' 'unsafe-inline'; script-src 'self'"
    }))res.setHeader(name,value);
    const host=req.headers.host;
    const remote=!!vpn&&host===vpn.host;
    const identity=String(req.headers['tailscale-user-login']||'').trim().toLowerCase();
    if((!remote&&host!==local)||(remote&&!identity)||(!remote&&(vpn||identity||req.headers['x-forwarded-for'])))fail('Falscher Host oder VPN-Identität fehlt.',403);
    if(!/^\/(?![\/\\])/.test(req.url))fail('Ungültiger Pfad.');
    const u=new URL(req.url,base),k=u.pathname;
    if(u.origin!==base||req.headers.origin&&req.headers.origin!==base||req.headers['sec-fetch-site']==='cross-site')fail('Externe Anfrage abgelehnt.',403);
    if(['/get.php','/player_api.php'].includes(k)||/^\/(part|live|m3u)\//.test(k)){
      if(!['GET','HEAD'].includes(req.method))fail('Nur GET oder HEAD.',405);
      return live.handle(req,res,u,remote?identity:'');
    }
    if(remote&&identity!==vpn.owner)fail('Verwaltung nur für das Serverkonto.',403);
    const types={'/':'text/html; charset=utf-8','/ui.js':'application/javascript; charset=utf-8','/icons.js':'application/javascript; charset=utf-8','/style.css':'text/css','/400.woff':'font/woff','/700.woff':'font/woff','/mark.svg':'image/svg+xml'};
    if(Object.hasOwn(types,k))return send(res,fs.readFileSync(path.join(__dirname,'..','public',k==='/'?'index.html':k.slice(1))),types[k]);
    const sid=req.headers.cookie?.match(/(?:^|; *)sd=([A-Za-z0-9_-]+)/)?.[1];
    const signed=(sessions.get(sid)||0)>Date.now();
    const cookie='; Path=/; HttpOnly; SameSite=Strict'+(vpn?'; Secure':'');
    if(k==='/api/state')return send(res,signed?snapshot():{setup:!store.data.admin});
    if(k==='/api/login'){
      const b=await body(req);
      const addr=identity||'local';
      const tries=(attempts.get(addr)||[]).filter(t=>t>Date.now()-60000);
      if(tries.length>=5||authenticating)fail('Bitte etwas warten und erneut anmelden.',429);
      tries.push(Date.now());attempts.set(addr,tries);authenticating=true;
      try{
        const a=store.data.admin;
        if(!a){
          if(!same(b.code,store.code))fail('Bitte den Startcode aus dem Serverfenster eingeben.',401);
          const salt=token(),hash=await derive(b.password,salt);
          store.change(data=>{data.admin={salt,hash};});store.complete();
        }else if(!same(await derive(b.password,a.salt),a.hash))fail('Das Passwort stimmt nicht.',401);
        const id=token(32);sessions.delete(sid);
        for(const [key,expiry] of sessions)if(expiry<=Date.now())sessions.delete(key);
        sessions.set(id,Date.now()+8*3600000);attempts.delete(addr);
        res.setHeader('Set-Cookie','sd='+id+cookie);return send(res,snapshot());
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
    if(k==='/api/logout'){sessions.delete(sid);res.setHeader('Set-Cookie','sd=; Max-Age=0'+cookie);return send(res,{});}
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
    if(k==='/api/password'){
      const a=store.data.admin;
      if(!same(await derive(String(b.old||''),a.salt),a.hash))fail('Das bisherige Passwort stimmt nicht.',401);
      if(b.password!==b.again)fail('Die neuen Passwörter stimmen nicht überein.');
      const salt=token(),hash=await derive(b.password,salt);
      store.change(data=>{data.admin={salt,hash,changed:Date.now()};});
      // Alle anderen Sitzungen beenden, nur diese bleibt angemeldet.
      const id=token(32);sessions.clear();sessions.set(id,Date.now()+8*3600000);
      res.setHeader('Set-Cookie','sd='+id+cookie);return send(res,{ok:true});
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
    if(k==='/api/details'){
      const d=store.data.devices.find(x=>x.id===b.id);if(!d)fail('Zugang fehlt.',404);
      const info=live.details(d);const qr=new QR(0,0);qr.addData(info.url);qr.make();
      return send(res,{...info,qr:qr.modules});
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
      const affected=store.data.devices.filter(x=>live.rights(x).has(b.id)).map(x=>x.id);
      store.change(data=>{
        const c=data.channels.find(x=>x.id===b.id);if(!c)fail('Sender fehlt.');
        if(b.action==='delete'&&c.format!=='demo'){
          data.channels=data.channels.filter(x=>x!==c);
          for(const p of data.packages||[])p.ids=p.ids.filter(x=>x!==c.id);
          for(const d of data.devices){d.ids=d.ids.filter(x=>x!==c.id);if(!live.rights(d).size)d.enabled=false;}
        }else if(b.action==='edit'&&clean(b.name)){c.name=clean(b.name);c.group=clean(b.group,60)||c.group;}
        else fail('Unzulässige Änderung.');
      });
      affected.forEach(live.stop);return send(res,snapshot());
    }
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
  const server=http.createServer({requestTimeout:30000,headersTimeout:12000},(req,res)=>route(req,res).catch(e=>{
    if(res.headersSent||res.destroyed){res.destroy();return;}
    send(res,{error:e.codeHTTP?e.message:'Anfrage gescheitert. Quelle oder Server prüfen.'},undefined,e.codeHTTP||500);
  }));
  server.on('close',()=>live.close());
  server.listen(port,'127.0.0.1',()=>{
    if(activate){
      try{
        const result=activate(port);
        if(result.host!==vpn.host||result.owner!==vpn.owner)throw Error('Das VPN-Konto hat sich geändert. Bitte neu starten.');
      }catch(e){console.error(e.message);server.close();server.closeAllConnections();process.exitCode=1;return;}
    }
    if(!quiet){
      console.log('\nStreamDock   '+base+'\nModus: '+(vpn?'Tailscale Serve':'nur dieser PC')+'\n');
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
    start({dir,port,vpn:network,activate,open:process.argv.includes('--open')}).on('error',e=>{
      console.error(e.code==='EADDRINUSE'?'Port 8787 belegt. Läuft StreamDock bereits?':'Serverstart fehlgeschlagen: '+e.code);process.exitCode=1;});
  }catch(e){console.error('Start nicht möglich: '+e.message);process.exitCode=1;}
}
