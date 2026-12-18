'use strict';
// Separate media smoke test. Never accesses a user database or an external provider.
const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs'),path=require('node:path'),os=require('node:os');
const {randomUUID}=require('node:crypto'),{once}=require('node:events');
const {start}=require('../server/index.cjs');
const exec=require('node:util').promisify(require('node:child_process').execFile);
const ts=process.env.STREAMDOCK_PLAYER==='ts';
test('15 unabhängige '+(ts?'Xtream/TS':'HLS')+'-Player mit jeweils 12 Sekunden Bild und Ton',async t=>{
  const dir=fs.mkdtempSync(path.join(os.tmpdir(),'sd-players-')),port=18797;
  const app=start({port,dir,quiet:true});
  await once(app,'listening');
  try{
    let cookie='';
    const post=async(name,b)=>{
      const r=await fetch('http://127.0.0.1:'+port+'/api/'+name,{method:'POST',headers:{cookie,'content-type':'application/json','x-streamdock':'1'},body:JSON.stringify(b)});
      assert.equal(r.status,200);
      if(r.headers.has('set-cookie'))cookie=r.headers.get('set-cookie').split(';')[0];
      return r.json();
    };
    await post('login',{code:fs.readFileSync(path.join(dir,'start-code.txt'),'utf8').trim(),password:randomUUID()});
    const {created}=await post('create',{amount:15,limit:1,ids:[1,2]});
    const urls=await Promise.all(created.map(async(a,i)=>{
      if(!ts){
        const file=await post('export',{id:a.id});
        return file.text.split('\n').filter(l=>l.startsWith('http://'))[i%2];
      }
      const d=await post('details',{id:a.id});
      const api=d.xtreamUrl.replace('/get.php','/player_api.php');
      const auth=await (await fetch(api)).json();
      assert.equal(auth.user_info.auth,1);
      const list=await (await fetch(api+'&action=get_live_streams')).json();
      return d.base+'/live/'+d.user+'/'+d.pass+'/'+list[i%2].stream_id+'.ts';
    }));
    assert.equal(new Set(urls).size,15);
    const results=await Promise.all(urls.map(async url=>{
      try{
        const {stdout,stderr}=await exec('ffmpeg',['-hide_banner','-nostdin','-v','error','-xerror','-threads','1','-i',url,'-map','0:v:0','-map','0:a:0','-t','12','-progress','pipe:1','-threads','1','-f','null','-'],{timeout:45000});
        const times=[...stdout.matchAll(/out_time_us=(\d+)/g)].map(m=>Number(m[1]));
        if(stderr||!stdout.includes('progress=end')||Math.max(...times)<11900000)return false;
        return true;
      }catch{return false;}
    }));
    const total=results.filter(Boolean).length;
    t.diagnostic('Vollständig dekodiert: '+total+'/15. Nur Loopback und eigene Testsignale.');
    assert.equal(total,15,'FFmpeg, Decoder und lokale Erreichbarkeit prüfen.');
  }finally{
    const done=once(app,'close');app.close();app.closeAllConnections();await done;
    fs.rmSync(dir,{recursive:true,force:true});
  }
});
