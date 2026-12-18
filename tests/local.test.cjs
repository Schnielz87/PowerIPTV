'use strict';
const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs'),path=require('node:path'),os=require('node:os');
const {randomUUID}=require('node:crypto'),{once}=require('node:events');
const {start,createDevices}=require('../server/index.cjs');
const {parseList,external,rewriteHls}=require('../server/sources.cjs');
const {createStore}=require('../server/store.cjs');
const {promisify}=require('node:util');
const exec=promisify(require('node:child_process').execFile);
const temp=()=>fs.mkdtempSync(path.join(os.tmpdir(),'streamdock-test-'));
const remove=dir=>fs.rmSync(dir,{recursive:true,force:true});
const close=async app=>{const done=once(app,'close');app.close();app.closeAllConnections();await done;};
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
const port=18787;
const home='http://127.0.0.1:'+port;
function build(dir){
  return start({port,dir,quiet:true});
}
test('M3U-Parser, Medienreferenzen und Netzgrenzen',()=>{
  const text='#EXTM3U\n#EXTINF:-1 group-title="Kultur",Kanal 1\nhttps://media.example.org/1.m3u8\nhttps://media.example.org/1.m3u8\nhttp://127.0.0.1/a.ts\n';
  const x=parseList(text);
  assert.equal(x.invalid,2);assert.equal(x.entries[0].name,'Kanal 1');assert.equal(x.entries[0].group,'Kultur');
  for(const u of ['https://127.0.0.1','http://media.example.org','https://100.64.0.1','https://192.168.9.4','https://[::1]','https://[::ffff:127.0.0.1]','https://localhost','https://169.254.169.254','file:///c:/','https://10.1.1.1:8443'])assert.throws(()=>external(u));
  const refs=[];
  const h=rewriteHls('#EXTM3U\n#EXT-X-TARGETDURATION:4\n#EXT-X-MAP:URI="init.mp4"\n#EXTINF:4,\nclip.ts\n','https://example.org/h/live.m3u8?xyz', (url,kind)=>{refs.push({url,kind});return '/opaque';});
  assert.equal(refs.length,2);assert.equal(refs[0].url,'https://example.org/h/init.mp4');assert.ok(!h.includes('example.org'));
  assert.throws(()=>rewriteHls('#EXTM3U\n#EXT-X-TARGETDURATION:4\n#EXT-X-KEY:METHOD=AES-128,URI="locked"\n','https://example.org/',()=>'/a'));
});
test('Wiederholte Erzeugung von 1.000 eindeutigen Zugängen im Speicher',()=>{
  const data={devices:[],channels:[{id:1}]};
  for(let i=0;i<10;i++)createDevices(data,{ids:[1],amount:100});
  for(const k of ['user','pass','id'])assert.equal(new Set(data.devices.map(d=>d[k])).size,1000);
  assert.throws(()=>createDevices(data,{ids:[1],amount:101}));
});
test('Verschlüsselte Speicherung, Neustart und Erkennung einer veränderten Testdatei',()=>{
  const dir=temp();
  try{
    const s=createStore(dir),word=randomUUID();s.change(data=>{data.accounts.custom=word;});
    const f=path.join(dir,'streamdock.dat'),b=fs.readFileSync(f);
    assert.ok(!b.includes(word));assert.equal(createStore(dir).data.accounts.custom,word);
    b[b.length-1]^=1;fs.writeFileSync(f,b);assert.throws(()=>createStore(dir));
  }finally{remove(dir);}
});
test('HTTP-Test von Einrichtung, 15 Zugängen, M3U, Xtream, Rechteentzug und Medienabruf',async t=>{
  const dir=temp(),pw=randomUUID();let app=build(dir);await once(app,'listening');
  let session='';
  async function post(api,b,code=200){
    const res=await fetch(home+'/api/'+api,{method:'POST',headers:{'content-type':'application/json','x-streamdock':'1',cookie:session},body:JSON.stringify(b)});
    assert.equal(res.status,code,api+' HTTP '+res.status);
    if(res.headers.get('set-cookie'))session=res.headers.get('set-cookie').split(';')[0];
    return res.json();
  }
  async function get(url,code=200){
    const r=await fetch(url);assert.equal(r.status,code,'GET HTTP '+r.status);return r;
  }
  try{
    assert.equal(app.address().address,'127.0.0.1');
    assert.equal((await (await get(home+'/api/state')).json()).setup,true);
    for(const f of ['/','/icons.js','/ui.js','/style.css','/400.woff','/700.woff','/mark.svg'])assert.ok((await (await get(home+f)).arrayBuffer()).byteLength>50);
    await post('create',{amount:1,ids:[1]},401);
    await post('login',{code:'wrong',password:pw},401);
    const code=fs.readFileSync(path.join(dir,'start-code.txt'),'utf8').trim();
    await post('login',{code,password:pw});assert.ok(!fs.existsSync(path.join(dir,'start-code.txt')));
    await post('create',{amount:15,ids:[1],names:'A\nB'},400);
    const b=await post('create',{amount:15,ids:[1],limit:1,names:'Test'});
    assert.equal(b.created.length,15);assert.ok(b.created.every(d=>!d.pass&&!d.key));assert.equal(b.counts.total,15);
    b.created=b.created.map(d=>d.id);
    const details=await Promise.all(b.created.map(id=>post('details',{id})));
    assert.equal(new Set(details.map(d=>d.url)).size,15);
    const files=await Promise.all(details.map(async d=>{
      assert.ok(d.qr.length>20);
      const m=await (await get(d.url)).text();
      assert.equal(m.split('#EXTINF').length,2);
      const url=m.trim().split('\n').pop();assert.ok(url===d.streams[0].url);
      const live=await (await get(url)).text();assert.ok(live.includes('#EXT-X-MEDIA-SEQUENCE:'));
      return live.trim().split('\n').pop();
    }));
    const first=details[0],id=b.created[0],live=first.streams[0].url;
    const api=first.xtreamUrl.replace('/get.php','/player_api.php');
    assert.equal((await (await get(api)).json()).user_info.auth,1);
    for(const a of ['get_live_categories','get_live_streams'])assert.equal((await (await get(api+'&action='+a)).json()).length,1);
    await get(live.replace(/\/1\.m3u8$/,'/2.m3u8'),403);
    const sample=Buffer.from(await (await get(files[0])).arrayBuffer());assert.equal(sample[0],71);assert.equal(sample[188],71);
    if(process.env.STREAMDOCK_MEDIA_TEST==='1'){
      try{
        const r=await exec('ffmpeg',['-hide_banner','-v','error','-i',live,'-t','12','-f','null','-'],{timeout:25000});
        if(r.stderr) throw {stderr:r.stderr};t.diagnostic('FFmpeg dekodierte 12 Sekunden HLS-Video und Audio ohne Fehlermeldung.');
      }catch(err){throw Error('FFmpeg-Test gescheitert. '+String(err.stderr||'Installation und HLS prüfen.').replace(/https?:\/\/[^\s]+/g,'[lokal]').slice(0,600));}
    }
    const rounds=Number(process.env.STREAMDOCK_ROUNDS||4);
    let bytes=0,peak=0;const tic=performance.now();
    for(let i=0;i<rounds;i++){
      await Promise.all(files.map(async url=>{
        const buf=await (await get(url)).arrayBuffer();assert.ok(buf.byteLength>150000);bytes+=buf.byteLength;
      }));
      peak=Math.max(peak,process.memoryUsage().rss);if(rounds>4)await sleep(Math.max(0,(i+1)*200-(performance.now()-tic)));
    }
    const seconds=(performance.now()-tic)/1000;
    t.diagnostic('Loopback: '+(15*rounds)+' Segmentabrufe, '+(bytes/1e6).toFixed(2)+' MB in '+seconds.toFixed(2)+' s, '+(bytes*8/1e6/seconds).toFixed(1)+' Mbit/s, höchster erfasster RSS von Server und Testclient zusammen '+Math.round(peak/1048576)+' MiB.');
    const two=await post('device',{id,action:'edit',ids:[1,2],limit:1});
    assert.equal((await post('device-get',{id})).ids.length,2);await get(live);await get(live.replace(/\/1\.m3u8$/,'/2.m3u8'),429);
    await post('device',{id,action:'edit',ids:[2],limit:1});
    await get(live,403);await get(files[0],403);
    await post('device',{id,action:'rotate'});
    await get(first.url,403);await get(details[1].url);
    const newer=await post('details',{id});await get(newer.url);assert.ok(newer.pass!==first.pass);
    await post('device',{id,action:'enable',enabled:false});await get(newer.url,403);
    await post('device',{id,action:'enable',enabled:true});await get(newer.url);
    await post('device',{id,action:'edit',ids:[1],until:Date.now()-1});await get(newer.url,403);
    await post('device',{id,action:'delete'});await post('details',{id},404);
    const imp=await post('import',{mode:'file',provider:'custom',text:'#EXTM3U\n#EXTINF:-1,Sample\nhttps://test.example.org/video.m3u8'});
    assert.equal(imp.imported,1);assert.ok(!JSON.stringify(imp).includes('test.example.org'));
    await post('logout',{});await post('details',{id:b.created[1]},401);
    await close(app);await sleep(150);app=build(dir);await once(app,'listening');
    const again=await post('login',{password:pw});assert.equal(again.counts.total,14);
    await get(details[1].url);
  }finally{await close(app);remove(dir);}
});

test('VPN-Rollen mit simulierten Proxy-Headern, ohne echtes VPN',async()=>{
  const dir=temp(),host='test.private.ts.net',owner='owner@example.org',guest='guest@example.org';
  const data=createStore(dir);
  data.change(d=>{
    createDevices(d,{ids:[2],vpn:guest,amount:1});
    createDevices(d,{ids:[1],amount:1});
  });
  const app=start({port,dir,vpn:{host,owner},quiet:true});await once(app,'listening');
  const get=(url,name)=>new Promise((resolve,reject)=>{
    const headers={host};if(name)headers['tailscale-user-login']=name;
    const r=require('node:http').get({host:'127.0.0.1',port,path:url,headers},res=>{
      let text='';res.on('data',x=>text+=x);res.on('end',()=>resolve({code:res.statusCode,text}));
    });r.on('error',reject);
  });
  try{
    assert.equal((await get('/api/state',guest)).code,403);
    assert.equal((await get('/api/state',owner)).code,200);
    assert.equal((await get('/api/state')).code,403);
    const [guestD,self]=data.data.devices;
    const link=d=>'/get.php?username='+d.user+'&password='+d.pass;
    const r=await get(link(guestD),guest);assert.equal(r.code,200);
    assert.ok(r.text.includes('https://'+host+'/live/')&&!r.text.includes('127.0.0.1'));
    assert.equal((await get(link(self),guest)).code,403);
    assert.equal((await get(link(guestD),owner)).code,403);
    assert.equal((await get(link(self),owner)).code,200);
  }finally{await close(app);remove(dir);}
});
