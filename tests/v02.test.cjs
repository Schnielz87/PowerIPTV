'use strict';
// Prüfungen für Version 0.2: Migration, getrennter M3U-Schlüssel, Pakete, Auftragsschlüssel,
// serverseitige Seitenauswahl und Admin-Passwortwechsel. Eigener Port, damit die Testdateien parallel laufen können.
const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs'),path=require('node:path'),os=require('node:os'),crypto=require('node:crypto');
const {once}=require('node:events');
const {start}=require('../server/index.cjs');
const {createStore}=require('../server/store.cjs');
const port=18788,home='http://127.0.0.1:'+port;
const temp=()=>fs.mkdtempSync(path.join(os.tmpdir(),'streamdock-v02-'));
const close=async app=>{const done=once(app,'close');app.close();app.closeAllConnections();await done;};

async function session(dir){
  await new Promise(r=>setTimeout(r,200)); // Keep-Alive-Verbindungen des vorherigen Tests auslaufen lassen
  const app=start({port,dir,quiet:true});await once(app,'listening');
  let cookie='';
  async function post(api,b,code=200){
    const res=await fetch(home+'/api/'+api,{method:'POST',headers:{'content-type':'application/json','x-streamdock':'1',cookie},body:JSON.stringify(b)});
    const x=await res.json();
    assert.equal(res.status,code,api+' HTTP '+res.status+' '+(x.error||''));
    if(res.headers.get('set-cookie'))cookie=res.headers.get('set-cookie').split(';')[0];
    return x;
  }
  const get=async(url,code=200)=>{const r=await fetch(url,{redirect:'manual'});assert.equal(r.status,code,'GET '+url.replace(/\/[A-Za-z0-9_-]{20,}/g,'/…')+' HTTP '+r.status);return r;};
  return {app,post,get,setCookie:c=>{cookie=c;},get cookie(){return cookie;}};
}
async function setup(dir,pw){
  const s=await session(dir);
  const code=fs.readFileSync(path.join(dir,'start-code.txt'),'utf8').trim();
  await s.post('login',{code,password:pw});
  return s;
}

test('Migration v1 → v2: Sicherung, alte Links gültig, getrennter Schlüssel',async()=>{
  const dir=temp();
  try{
    // Datei im Format von Version 0.1.0 erzeugen (gleiche Verschlüsselung, v:1, ohne key/pkgs).
    const key=crypto.randomBytes(32);fs.writeFileSync(path.join(dir,'server.key'),key,{mode:0o600});
    const old={v:1,admin:null,next:3,devices:[{id:'a1',user:'sdaaaaaaaaaaaa',pass:'altesPasswortAltesPasswort',name:'Alt',ids:[1],vpn:'',until:0,limit:2,enabled:true,created:1}],accounts:{},
      channels:[{id:1,name:'Nordlicht',group:'Testsignale',provider:'demo',format:'demo'},{id:2,name:'Abendrot',group:'Testsignale',provider:'demo',format:'demo'}]};
    const iv=crypto.randomBytes(12),enc=crypto.createCipheriv('aes-256-gcm',key,iv);
    const blob=Buffer.concat([enc.update(JSON.stringify(old)),enc.final()]);
    fs.writeFileSync(path.join(dir,'streamdock.dat'),Buffer.concat([iv,enc.getAuthTag(),blob]));
    const st=createStore(dir);
    assert.equal(st.data.v,2);assert.equal(st.data.devices[0].key,old.devices[0].pass);
    const backups=fs.readdirSync(path.join(dir,'backups'));assert.equal(backups.length,1);assert.match(backups[0],/^streamdock\.v1\./);
    // Die Sicherung ist mit demselben Schlüssel lesbar und unverändert v1.
    const b=fs.readFileSync(path.join(dir,'backups',backups[0])),dec=crypto.createDecipheriv('aes-256-gcm',key,b.subarray(0,12));dec.setAuthTag(b.subarray(12,28));
    assert.equal(JSON.parse(Buffer.concat([dec.update(b.subarray(28)),dec.final()])).v,1);
    // Zweiter Start migriert nicht erneut.
    createStore(dir);assert.equal(fs.readdirSync(path.join(dir,'backups')).length,1);
    // Alte get.php-Adresse funktioniert nach der Migration weiter.
    const app=start({port,dir,quiet:true});await once(app,'listening');
    try{
      const r=await fetch(home+'/get.php?username=sdaaaaaaaaaaaa&password=altesPasswortAltesPasswort&type=m3u_plus');
      assert.equal(r.status,200);assert.match(await r.text(),/Nordlicht/);
    }finally{await close(app);}
  }finally{fs.rmSync(dir,{recursive:true,force:true});}
});

test('Auftragsschlüssel, Pakete, getrennter Schlüssel, Seitenauswahl und Passwortwechsel',async()=>{
  const dir=temp(),pw=crypto.randomUUID();const s=await setup(dir,pw);
  try{
    // Doppelklick / Wiederholung: derselbe Auftrag legt nur einmal an.
    const job=crypto.randomBytes(16).toString('base64url');
    const [x,y]=await Promise.all([s.post('create',{amount:15,ids:[1],job}),s.post('create',{amount:15,ids:[1],job})]);
    assert.deepEqual(x.created.map(d=>d.id),y.created.map(d=>d.id));
    const z=await s.post('create',{amount:15,ids:[1],job});assert.equal(z.repeated,true);assert.equal(z.counts.total,15);
    // Zweiter Durchgang überschreibt den ersten nicht.
    const second=await s.post('create',{amount:15,ids:[1],job:crypto.randomBytes(16).toString('base64url')});assert.equal(second.counts.total,30);
    const all=[...x.created,...second.created].map(d=>d.id);
    const det=await Promise.all(all.map(id=>s.post('details',{id})));
    for(const k of ['user','pass','url'])assert.equal(new Set(det.map(d=>d[k])).size,30,k+' doppelt');
    assert.ok(det.every(d=>!d.url.includes(d.pass)),'M3U-Adresse darf das Xtream-Passwort nicht enthalten');

    // Pakete: A nur Nordlicht, B nur Abendrot, C beide (über zwei Pakete).
    let st=await s.post('package',{action:'create',name:'Nord',ids:[1]});
    st=await s.post('package',{action:'create',name:'Abend',ids:[2]});
    const [pN,pA]=st.packages.map(p=>p.id);
    const mk=async(name,pkgs)=>(await s.post('create',{amount:1,names:name,ids:[],pkgs,limit:3,job:crypto.randomBytes(16).toString('base64url')})).created[0].id;
    const A=await s.post('details',{id:await mk('A',[pN])}),B=await s.post('details',{id:await mk('B',[pA])}),C=await s.post('details',{id:await mk('C',[pN,pA])});
    assert.equal(A.streams.length,1);assert.equal(B.streams.length,1);assert.equal(C.streams.length,2);
    const pathOf=(d,ch)=>home+'/live/'+d.user+'/'+d.pass+'/'+ch+'.m3u8';
    await s.get(pathOf(A,1));await s.get(pathOf(A,2),403);await s.get(pathOf(B,2));await s.get(pathOf(B,1),403);
    // A kommt auch mit dem bekannten Pfad von B (eigene Daten eingesetzt) nicht an Abendrot.
    await s.get(B.streams[0].url.replace(B.user,A.user),403);
    // Xtream-Listen und Kategorien folgen dem Paket.
    const api=C.xtreamUrl.replace('/get.php','/player_api.php');
    assert.equal((await (await s.get(api+'&action=get_live_streams')).json()).length,2);

    // Getrennter Schlüssel: M3U-Schlüssel ist kein Xtream-Passwort und umgekehrt.
    const keyOf=d=>d.url.match(/\/m3u\/[^/]+\/([^/.]+)\.m3u$/)[1];
    assert.equal((await (await s.get(home+'/player_api.php?username='+A.user+'&password='+keyOf(A))).json()).user_info.auth,0);
    await s.get(home+'/m3u/'+A.user+'/'+A.pass+'.m3u',403);
    const segs=(await (await s.get(A.streams[0].url)).text()).trim().split('\n').filter(l=>!l.startsWith('#'));
    assert.ok(segs.length>0&&segs.every(u=>!u.includes(A.pass)),'Segmente aus der M3U nutzen nicht das Passwort');

    // Rechteentzug über das Paket wirkt sofort, auch für heruntergeladene Listen und Teilsegmente.
    const listA=await (await s.get(A.url)).text();
    await s.post('package',{action:'edit',id:pN,name:'Nord',ids:[2]});
    await s.get(listA.trim().split('\n').pop(),403);await s.get(segs[0],403);
    await s.get(pathOf(A,2));await s.get(pathOf(C,1),403);await s.get(pathOf(C,2));
    // Nur Link erneuern: alte Liste scheitert, Xtream-Anmeldung bleibt.
    const aId=(await s.post('devices',{q:'a',size:100})).items.find(d=>d.name==='A').id;
    await s.post('device',{id:aId,action:'rotate-link'});
    await s.get(A.url,403);assert.equal((await (await s.get(A.xtreamUrl.replace('/get.php','/player_api.php'))).json()).user_info.auth,1);
    // Paket löschen: Zugang ohne Rechte wird gesperrt, andere laufen weiter.
    await s.post('package',{action:'delete',id:pN});
    assert.equal((await s.post('device-get',{id:aId})).active,false);await s.get(pathOf(B,2));

    // Serverseitige Seitenauswahl, Suche und Filter.
    let p=await s.post('devices',{size:10,page:0});assert.equal(p.total,33);assert.equal(p.items.length,10);
    p=await s.post('devices',{size:10,page:3});assert.equal(p.items.length,3);
    assert.ok(p.items.every(d=>!('pass' in d)&&!('key' in d)));
    p=await s.post('devices',{q:A.user});assert.equal(p.total,1);
    p=await s.post('devices',{filter:'pkg:'+pA});assert.equal(p.total,2);
    p=await s.post('devices',{filter:'inactive'});assert.equal(p.total,1);
    p=await s.post('devices',{sort:'name',size:3});assert.equal(p.items[0].name,'A');
    await s.post('devices',{size:1000},400);

    // Passwortwechsel: falsches altes Passwort scheitert, andere Sitzungen enden, neues Passwort gilt.
    const before=s.cookie;
    await s.post('password',{old:'falsch-falsch-falsch',password:'neu-'+pw,again:'neu-'+pw},401);
    await s.post('password',{old:pw,password:'neu-'+pw,again:'neu-'+pw});
    assert.notEqual(s.cookie,before);await s.post('devices',{});
    s.setCookie(before);await s.post('devices',{},401);
    await s.post('login',{password:pw},401);await s.post('login',{password:'neu-'+pw});
  }finally{await close(s.app);fs.rmSync(dir,{recursive:true,force:true});}
});

test('10.000 gespeicherte Zugänge: Änderung und Seitenabruf bleiben schnell',async()=>{
  const dir=temp(),pw=crypto.randomUUID();const s=await setup(dir,pw);
  try{
    for(let i=0;i<100;i++)await s.post('create',{amount:100,ids:[1,2],job:crypto.randomBytes(16).toString('base64url')});
    let t=performance.now();const r=await s.post('devices',{q:'zugang 99',size:50});const listMs=performance.now()-t;
    t=performance.now();await s.post('create',{amount:1,ids:[1]});const writeMs=performance.now()-t;
    assert.equal((await s.post('devices',{size:1})).total,10001);assert.ok(r.items.length>0);
    test.diagnostic?.('');
    console.log('10.001 Zugänge: Suche+Seite '+listMs.toFixed(0)+' ms, Anlegen inkl. verschlüsseltem Schreiben '+writeMs.toFixed(0)+' ms, Datei '+Math.round(fs.statSync(path.join(dir,'streamdock.dat')).size/1024)+' KiB');
    assert.ok(listMs<1500&&writeMs<1500);
  }finally{await close(s.app);fs.rmSync(dir,{recursive:true,force:true});}
});
