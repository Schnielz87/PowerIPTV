'use strict';
const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs'),path=require('node:path'),os=require('node:os');
const {randomUUID}=require('node:crypto'),{once}=require('node:events');
const {start}=require('../server/index.cjs');
const {createStore}=require('../server/store.cjs');
const {parseList,importInput,mediaCache,rewriteHls}=require('../server/sources.cjs');
const {createCatalog}=require('../server/catalog.cjs');
const {otp,base32,counter}=require('../server/mfa.cjs');
const {backup,restore}=require('../server/maintenance.cjs');
const {wireIdentity,wireSetup}=require('../server/wire.cjs');
const {makeLive}=require('../server/live.cjs');
const port=18793,base='http://127.0.0.1:'+port;
function temporary(t){
  const dir=fs.mkdtempSync(path.join(os.tmpdir(),'sd3-'));
  t.after(()=>fs.rmSync(dir,{recursive:true,force:true}));return dir;
}
async function harness(t,options={}){
  const dir=temporary(t),password=randomUUID(),app=start({dir,port,quiet:true,...options});
  await once(app,'listening');
  t.after(async()=>{const finished=once(app,'close');app.close();app.closeAllConnections();await finished;});
  let cookie='';
  async function post(api,b,code=200){
    const res=await fetch(base+'/api/'+api,{method:'POST',headers:{'content-type':'application/json','x-streamdock':'1',cookie,connection:'close'},body:JSON.stringify(b)});
    const result=await res.json();
    assert.equal(res.status,code,api+' HTTP '+res.status+' '+(result.error||''));
    const rotated=res.headers.get('set-cookie');if(rotated)cookie=rotated.split(';')[0];
    return result;
  }
  await post('login',{code:fs.readFileSync(path.join(dir,'start-code.txt'),'utf8').trim(),password});
  return {post,dir,password};
}
const source={title:'Eigener Katalog',mode:'url',url:'https://catalog.example.org/channels?key=private-source-value',provider:'custom',automatic:true};
const list=(sig,extra=false,name='Musik')=>parseList('#EXTM3U\n#EXTINF:-1 tvg-id="a" group-title="A, B",'+name+'\nhttps://media.example.org/1.m3u8?channel=1&token='+sig+'\n'+(extra?'#EXTINF:-1 tvg-id="b",Kultur\nhttps://media.example.org/2.m3u8\n':''));
test('Abgleich über die Benutzer-API, Bindung an Sitzung, Paketentzug und Erneuerung',async t=>{
  let rows=list('old',true);
  const {post,dir}=await harness(t,{feedLoader:async()=>rows});
  const preview=await post('feed-preview',source);
  assert.deepEqual(preview.add.map(c=>c.name),['Musik','Kultur']);
  assert.ok(!JSON.stringify(preview).includes('example.org'));
  const first=await post('feed-apply',{ticket:preview.ticket});
  assert.equal(first.channels.length,4);assert.equal(first.feeds[0].interval,60);
  assert.ok(!JSON.stringify(first).includes('private-source-value'));
  assert.ok(!fs.readFileSync(path.join(dir,'streamdock.dat')).includes('private-source-value'));
  await post('feed-apply',{ticket:preview.ticket},409);
  const feedId=first.feeds[0].id,id=first.channels[3].id;
  const pkg=(await post('package',{action:'create',name:'Test',ids:[id]})).packages[0];
  const d=(await post('create',{amount:1,pkgs:[pkg.id]})).created[0];
  const det=await post('details',{id:d.id});
  const res=await fetch(det.url);const playlist=await res.text();
  assert.equal((await post('export',{id:d.id})).text,playlist);
  assert.equal((await fetch(base+'/api/export',{method:'POST',body:'{}'})).status,401);
  assert.ok(!playlist.includes('example.org')&&playlist.includes('Kultur'));
  rows=list('next');
  const removed=await post('feed-preview',{id:feedId});
  assert.equal(removed.missing.length,1);assert.equal(removed.refresh,1);
  await post('feed-apply',{ticket:removed.ticket},409);
  const next=await post('feed-apply',{ticket:removed.ticket,confirmRemove:true});
  assert.equal(next.channels[2].id,first.channels[2].id);assert.deepEqual(next.packages[0].ids,[]);
  assert.equal((await fetch(det.streams[0].url)).status,403);
  const stale=await post('feed-preview',{id:feedId});
  await post('feed',{action:'toggle',id:feedId});
  await post('feed-apply',{ticket:stale.ticket},409);
  await post('feed-preview',{...source,id:feedId,replace:true,url:'https://other.example.org/channels'},400);
  const changed=await post('feed-preview',{...source,id:feedId,replace:true,url:'https://catalog.example.org/v2'});
  await post('feed-apply',{ticket:changed.ticket});
  assert.equal(createStore(dir).data.feeds[0].input.url,'https://catalog.example.org/v2');
  const last=await post('feed',{action:'remove',id:feedId,confirmRemove:true});
  assert.equal(last.channels.length,2);
});
test('Stündlicher Abruf erneuert nur bekannte Signaturen. Fehler und neue Sender ändern keine Rechte',async t=>{
  const dir=temporary(t),st=createStore(dir),live=makeLive(st,base);
  let rows=list('old');
  const manager=createCatalog(st,live,async()=>rows);
  t.after(()=>{live.close();manager.close();});
  const session=randomUUID(),preview=await manager.check(source,session);
  assert.throws(()=>manager.apply(preview,'wrong'));
  manager.apply(preview,session);
  const id=manager.publicState()[0].id,channel=st.data.channels[2].id;
  st.change(d=>{d.feeds[0].checked=1;});
  rows=list('new',true);await manager.tick();
  assert.equal(manager.publicState()[0].status,'review');assert.equal(st.data.channels.length,3);
  assert.equal(st.data.channels[2].id,channel);assert.match(st.data.channels[2].url,/token=new$/);
  rows=list('third',false,'Identität geändert');await manager.sync(id);
  assert.equal(manager.publicState()[0].pending,2);
  assert.equal(st.data.channels[2].name,'Musik');
  rows=list('bad');rows.invalid=1;await manager.sync(id);
  assert.equal(manager.publicState()[0].status,'error');assert.match(st.data.channels[2].url,/token=new$/);
  rows=list('evil');rows.entries[0].url='https://media.example.org/1.m3u8?channel=123&token=evil';
  await manager.sync(id);assert.equal(manager.publicState()[0].pending,2);
  assert.match(st.data.channels[2].url,/channel=1&token=new$/);
});
test('Partnerkatalog und Xtream mit simuliertem Anbieter, ohne echte Geheimnisse',async ()=>{
  const ch={id:'A',name:'Station',url:'https://source.example.org/a.m3u8',format:'hls'};
  const secret=randomUUID();
  const r=await importInput({...source,mode:'partner',secret},async(url,limit,opts)=>{
    assert.equal(opts.bearer,secret);assert.equal(opts.acceptRedirect,false);
    return {text:JSON.stringify({channels:[ch]}),final:url};
  });
  assert.equal(r.entries[0].tvg,'A');
  const x=await importInput({...source,mode:'xtream',url:'https://example.org/',username:'demo',secret},async(url,limit,opts)=>{
    assert.equal(opts.acceptRedirect,false);assert.equal(new URL(url).pathname,'/get.php');
    return {text:'#EXTM3U\n#EXTINF:-1,Demo\nhttps://example.org/1.ts',final:url};
  });
  assert.equal(x.entries[0].format,'ts');
  for(const url of ['http://example.org/unsafe','https://127.0.0.1/v']){
    await assert.rejects(importInput({...source,mode:'partner',secret},async()=>({text:JSON.stringify({channels:[{...ch,url}]})})));
  }
  assert.throws(()=>rewriteHls('#EXTM3U\n#EXT-X-TARGETDURATION:2\n #EXT-X-KEY:METHOD=AES-128,URI="locked"\n','https://example.org',()=>'/a'));
  const cache=mediaCache(),ref=cache.add(3,'https://example.org','playlist');
  assert.equal(cache.add(3,'https://example.org','playlist'),ref);
  assert.throws(()=>cache.get(4,ref));
  cache.invalidate(new Set([3]));assert.throws(()=>cache.get(3,ref));
});
test('TOTP-Testvektor, Wiederholungssperre, Login, Wiederherstellung und Passwortwechsel',async t=>{
  const testSecret=Buffer.from('12345678901234567890');
  assert.equal(base32(testSecret),'GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ');
  assert.equal(otp(testSecret.toString('hex'),1),'287082');
  assert.throws(()=>counter(testSecret.toString('hex'),'287082',1,59000));
  const {post,password,dir}=await harness(t);
  const pair=await post('factor',{action:'begin',old:password});
  const symbols='ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';
  const bits=[...pair.manual].map(c=>symbols.indexOf(c).toString(2).padStart(5,'0')).join('');
  const key=Buffer.from(bits.match(/.{8}/g).map(s=>parseInt(s,2))).toString('hex');
  const n=Math.floor(Date.now()/30000);
  await post('factor',{action:'confirm',otp:otp(key,n-1)});
  assert.equal(createStore(dir).data.admin.factor.secret,key);
  const newPassword=randomUUID();
  await post('password',{old:password,password:newPassword,again:newPassword});
  await post('logout',{});
  await post('login',{password:newPassword},401);
  const verified=await post('login',{password:newPassword,otp:otp(key,Math.floor(Date.now()/30000))});
  assert.equal(verified.mfa,true);assert.ok(!JSON.stringify(verified).includes(key));
  await post('logout',{});
  const recovered=await post('login',{password:newPassword,otp:pair.rescue});
  assert.equal(recovered.recovered,true);assert.equal(recovered.mfa,false);
});
test('Verschlüsselte Sicherung in separatem Verzeichnis mit Wiederherstellung und Admin-Notfall',async t=>{
  const {post,dir}=await harness(t);
  const batch=await post('create',{ids:[1],amount:15,peers:Array.from({length:15},(_,i)=>'10.78.0.'+(i+3)).join('\n')});
  assert.equal(batch.created[14].vpn,'10.78.0.17');
  await post('create',{ids:[1],amount:2,peers:'10.78.0.3\n10.78.0.3'},400);
  const file=path.join(dir,'backup.sdb'),pw=randomUUID(),target=path.join(dir,'copy');
  const before=fs.readFileSync(path.join(dir,'streamdock.dat'));
  assert.equal(backup(dir,file,pw).devices,15);
  assert.throws(()=>restore(file,target,randomUUID()));
  assert.ok(!fs.existsSync(target));
  assert.equal(restore(file,target,pw).devices,15);
  assert.throws(()=>restore(file,target,pw));
  assert.deepEqual(createStore(target).data,createStore(dir).data);
  const fresh=path.join(dir,'recover');restore(file,fresh,pw,true);
  const copy=createStore(fresh);assert.equal(copy.data.admin,null);assert.ok(copy.code&&copy.data.devices.length===15);
  assert.deepEqual(before,fs.readFileSync(path.join(dir,'streamdock.dat')));
});
test('WireGuard ohne systemd-Gerätebindung startet nicht. Keine lokale Medienausgabe im VPN-Modus',async t=>{
  assert.throws(()=>wireSetup());
  assert.ok(wireIdentity('10.78.0.2')&&wireIdentity('10.78.0.254'));
  for(const addr of ['10.78.0.1','10.78.0.255','127.0.0.1','10.79.0.2','10.78.0.03'])assert.ok(!wireIdentity(addr));
  const {post}=await harness(t,{wire:{base:'http://10.78.0.1:8788',socket:{host:'127.0.0.1',port:18794}}});
  const {created}=await post('create',{amount:1,ids:[1],vpn:'10.78.0.3'});
  const data=await post('details',{id:created[0].id});
  assert.equal(data.base,'http://10.78.0.1:8788');
  const file=await post('export',{id:created[0].id});
  assert.ok(file.text.includes(data.streams[0].url)&&!file.text.includes(data.pass));
  assert.equal((await fetch(base+new URL(data.url).pathname)).status,403);
  assert.equal((await fetch('http://127.0.0.1:18794/api/state')).status,403);
});

test('Versiegelter Linux-Schlüssel, Sicherung und Wiederanlauf ohne Schlüsselkopie im Datenordner',t=>{
  const root=temporary(t),dir=path.join(root,'data'),key=path.join(root,'protected.key');
  assert.throws(()=>createStore(dir,key));
  fs.writeFileSync(key,require('node:crypto').randomBytes(32));
  const store=createStore(dir,key);store.change(d=>{d.admin={salt:randomUUID(),hash:randomUUID()};});
  const archive=path.join(root,'linux.sdb'),pw=randomUUID(),target=path.join(root,'restored');
  assert.equal(backup(dir,archive,pw,key).channels,2);
  assert.equal(restore(archive,target,pw).channels,2);
  assert.deepEqual(createStore(target).data,createStore(dir,key).data);
  assert.ok(!fs.existsSync(path.join(dir,'server.key')));
});
test('Laufende TS-Ausgabe sperren, zweite Verbindung begrenzen, andere Person bleibt aktiv',async t=>{
  const {post}=await harness(t);
  const {created}=await post('create',{amount:2,limit:1,ids:[1]});
  const [a,b]=await Promise.all(created.map(d=>post('details',{id:d.id})));
  const url=d=>d.base+'/live/'+d.user+'/'+d.pass+'/1.ts';
  const ctrl=new AbortController();t.after(()=>ctrl.abort());
  const first=await fetch(url(a),{signal:ctrl.signal,redirect:'error'});
  const reader=first.body.getReader();
  assert.equal(first.headers.get('content-type'),'video/mp2t');
  assert.equal((await reader.read()).value[0],71);
  assert.equal((await fetch(url(a),{signal:ctrl.signal})).status,429);
  await post('device',{id:created[0].id,action:'enable',enabled:false});
  assert.equal((await fetch(url(a))).status,403);
  const timer=setTimeout(()=>ctrl.abort(),2200);
  try{
    await assert.rejects(async()=>{while(!(await reader.read()).done){}});
    assert.equal(ctrl.signal.aborted,false);
    assert.equal((await fetch(b.streams[0].url)).status,200);
  }finally{clearTimeout(timer);}
});
test('Verschachtelte HLS-Liste, Audiospur, Initialsegment und Bytebereiche ohne Quellgeheimnisse',async t=>{
  const {Readable}=require('node:stream');
  const secret=randomUUID();
  const upstream={
    async readText(url){
      return {final:url,text:url.includes('main.m3u8')?
        '#EXTM3U\n#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="sound",URI="sound.m3u8?access='+secret+'"\n#EXT-X-STREAM-INF:BANDWIDTH=100,AUDIO="sound"\nvideo.m3u8?access='+secret:
        '#EXTM3U\n#EXT-X-TARGETDURATION:5\n#EXT-X-MAP:URI="init.mp4"\n#EXTINF:5,\n#EXT-X-BYTERANGE:4@1\nvideo.m4s?access='+secret};
    },
    async openURL(url,options){
      assert.ok(url.includes(secret));assert.equal(options.range,'bytes=1-4');
      const source=Readable.from([Buffer.from('test')]);
      source.statusCode=206;source.headers={'content-type':'video/mp4','content-range':'bytes 1-4/10'};
      return {source};
    }
  };
  const {post}=await harness(t,{upstream});
  const s=await post('import',{provider:'custom',mode:'file',text:'#EXTM3U\n#EXTINF:-1,Kino\nhttps://media.example.org/main.m3u8?access='+secret});
  const id=s.channels[2].id,d=(await post('create',{amount:1,ids:[id]})).created[0];
  const info=await post('details',{id:d.id});
  const master=await (await fetch(info.streams[0].url)).text();
  assert.ok(!master.includes(secret)&&!master.includes('example.org'));
  const child=await (await fetch(master.trim().split('\n').pop())).text();
  assert.ok(!child.includes(secret)&&child.includes('#EXT-X-MAP:URI="'+base+'/part/'));
  const seg=child.trim().split('\n').pop();
  assert.ok(seg.endsWith('.m4s'));
  const r=await fetch(seg,{headers:{Range:'bytes=1-4'}});
  assert.equal(r.status,206);assert.equal(r.headers.get('content-range'),'bytes 1-4/10');
  assert.equal(await r.text(),'test');
  await post('device',{id:d.id,action:'rotate-link'});
  assert.equal((await fetch(seg)).status,403);
});

test('Guide mit Xtream und XMLTV beschränkt sich auf freigegebene Sender und wird aktualisiert',async t=>{
  const now=Math.floor(Date.now()/1000),programs=[{start:now-600,stop:now+60,title:'Fußball & Musik',description:'Daten <aus> Freigabe'}];
  async function loader(){
    const row=(id,title)=>({id,name:'Sender '+id,format:'hls',url:'https://test.example.org/'+id+'.m3u8',programs:[{...programs[0],title}]});
    return importInput({...source,mode:'partner',secret:'test'},async url=>({final:url,text:JSON.stringify({channels:[row(1,programs[0].title),row(2,'Gesperrt')]})}));
  }
  const {post}=await harness(t,{feedLoader:loader});
  const preview=await post('feed-preview',{...source,mode:'partner',secret:'test'});
  const feed=await post('feed-apply',{ticket:preview.ticket});
  const id=feed.channels[2].id,blocked=feed.channels[3].id;
  const d=(await post('create',{amount:1,ids:[id]})).created[0];
  const info=await post('details',{id:d.id});
  const url=info.xtreamUrl.replace('get.php','xmltv.php');
  const xml=await (await fetch(url)).text();
  assert.ok(xml.includes('Fußball &amp; Musik')&&xml.includes('&lt;aus&gt;')&&!xml.includes('Gesperrt'));
  const api=url.replace('xmltv.php','player_api.php')+'&action=get_short_epg&stream_id=';
  const epg=async n=>(await (await fetch(api+n)).json()).epg_listings;
  assert.equal(Buffer.from((await epg(id))[0].title,'base64').toString(),programs[0].title);
  assert.deepEqual(await epg(blocked),[]);
  programs[0].title='Aktualisiert';
  const next=await post('feed-preview',{id:feed.feeds[0].id});
  await post('feed-apply',{ticket:next.ticket});
  assert.ok((await (await fetch(url)).text()).includes('Aktualisiert'));
  await post('device',{action:'enable',id:d.id,enabled:false});
  assert.equal((await fetch(url)).status,403);
});
test('Geheimnisse erfordern nach Ablauf der Freigabe eine erneute Admin-Bestätigung',async t=>{
  const {post,password}=await harness(t,{revealMs:300});
  const id=(await post('create',{amount:1,ids:[1]})).created[0].id;
  await new Promise(resolve=>setTimeout(resolve,350));
  await post('details',{id},428);await post('export',{id},428);
  await post('unlock',{old:randomUUID()},401);
  await post('export',{id},428);
  await post('unlock',{old:password});
  assert.match((await post('export',{id})).text,/^#EXTM3U/);
});
