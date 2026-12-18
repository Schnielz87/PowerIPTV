'use strict';
// Local transport benchmark. The mock supplies 1-second payloads, NOT playable
// video. No network request to a provider. Run concurrent.cjs for decoder tests.
const fs=require('node:fs'),path=require('node:path'),os=require('node:os');
const {Readable}=require('node:stream');
const {once}=require('node:events');
const {setTimeout:wait}=require('node:timers/promises');
const {start,createDevices}=require('../server/index.cjs');
const {createStore}=require('../server/store.cjs');
const port=18799;
const seconds=Number(process.env.STREAMDOCK_SECONDS||3);
const p95=values=>Math.round(values.slice().sort((a,b)=>a-b)[Math.ceil(values.length*.95)-1]||0);
async function run(count,mbps,same){
  const dir=fs.mkdtempSync(path.join(os.tmpdir(),'sd-capacity-')),store=createStore(dir);
  const bytes=Buffer.alloc(mbps*125000,0x47);
  let manifests=0,parts=0,total=0,incoming=0,failed=0,late=0,high=0;
  const first=[],latency=[];
  const upstream={
    async readText(url){
      manifests++;
      return {text:'#EXTM3U\n#EXT-X-TARGETDURATION:1\n#EXTINF:1,\nchunk.ts?n='+manifests,final:url};
    },
    async openURL(){
      parts++;incoming+=bytes.length;
      const source=Readable.from([bytes]);
      source.statusCode=200;source.headers={'content-type':'video/mp2t','content-length':String(bytes.length)};
      return {source};
    }
  };
  store.change(d=>{
    for(let i=0;i<count;i++){
      const id=d.next++;
      d.channels.push({name:'Test '+i,group:'Lokal',id,format:'hls',url:'https://mock.example.org/'+id+'/index.m3u8'});
      createDevices(d,{ids:[same?3:id],amount:1,limit:1});
    }
  });
  const urls=store.data.devices.map(d=>'http://127.0.0.1:'+port+'/live/'+d.user+'/'+d.key+'/'+d.ids[0]+'.m3u8');
  const app=start({port,dir,quiet:true,upstream});await once(app,'listening');
  try{
    const cpu=process.cpuUsage(),start=performance.now();
    for(let tick=0;tick<seconds;tick++){
      await Promise.all(urls.map(async url=>{
        const begin=performance.now();
        try{
          const manifest=await fetch(url,{signal:AbortSignal.timeout(4000)});
          if(!manifest.ok)throw Error();
          const part=(await manifest.text()).trim().split('\n').pop();
          if(!part.startsWith('http://127.0.0.1:'+port+'/part/'))throw Error();
          const request=performance.now();
          const res=await fetch(part,{signal:AbortSignal.timeout(4000)});
          const received=(await res.arrayBuffer()).byteLength;
          if(!res.ok||received!==bytes.length)throw Error();
          total+=received;latency.push(performance.now()-request);
          if(!tick)first.push(performance.now()-begin);
          if(performance.now()-begin>1000)late++;
        }catch{failed++;}
      }));
      high=Math.max(high,process.memoryUsage().rss);
      await wait(Math.max(0,(tick+1)*1000-(performance.now()-start)));
    }
    const took=performance.now()-start,u=process.cpuUsage(cpu);
    console.log([count,same?1:count,mbps,took.toFixed(0),manifests,parts,(incoming/1e6).toFixed(2),(total/1e6).toFixed(2),failed,late,p95(first),p95(latency),((u.user+u.system)/(10*took)).toFixed(1),Math.ceil(high/1048576)].join(','));
    if(failed||incoming!==total||parts!==count*seconds)process.exitCode=1;
  }finally{
    const done=once(app,'close');app.close();app.closeAllConnections();await done;
    fs.rmSync(dir,{recursive:true,force:true});
  }
}
(async()=>{
  if(!Number.isInteger(seconds)||seconds<1||seconds>60)throw Error('1 bis 60 Sekunden wählen.');
  console.log('clients,channels,mbit_each,ms,manifests,segments,in_MB,out_MB,errors,over_1s,first_p95_ms,part_p95_ms,cpu_one_core_pct,rss_MiB');
  for(const n of [1,5,10,15,20,25])for(const rate of [8,12])for(const same of [true,false])await run(n,rate,same);
  await run(1,25,true);
})().catch(()=>{console.error('Lokale Messung fehlgeschlagen. Testport 18799 und Arbeitsspeicher prüfen.');process.exitCode=1;});
