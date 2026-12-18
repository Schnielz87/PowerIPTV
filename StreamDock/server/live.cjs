'use strict';
const path=require('node:path');
const {pipeline}=require('node:stream/promises');
const {same}=require('./store.cjs');
const {sample,continuous}=require('./demo.cjs');
const {xmltv,listings}=require('./guide.cjs');
const {openURL,readText,rewriteHls,mediaCache,clean,fail}=require('./sources.cjs');

const asset=filename=>path.join(__dirname,'..','assets',filename);
function send(res,body,type='application/json; charset=utf-8',code=200){
  if(typeof body!=='string'&&!Buffer.isBuffer(body))body=JSON.stringify(body);
  res.writeHead(code,{'Content-Type':type,'Content-Length':Buffer.byteLength(body)});
  res.end(body);
}
const hls='application/vnd.apple.mpegurl';
function active(d){return d&&d.enabled&&(!d.until||d.until>Date.now());}
const groups=list=>Array.from(new Set(list.map(c=>c.group)));
function makeLive(store,base,owner,upstream={openURL,readText}){
  const cache=mediaCache(),watching=new Map(),outputs=new Map();
  const stats={started:Date.now(),out:0,hits:0};
  const baseURL=new URL(base);
  // Effektive Rechte = einzeln freigegebene Sender + Sender aller zugewiesenen Pakete.
  // Wird bei jedem Abruf neu berechnet: Änderungen an Paketen wirken sofort unter derselben Adresse.
  function rights(d){
    const set=new Set(d.ids);
    for(const id of d.pkgs||[]){const p=(store.data.packages||[]).find(x=>x.id===id);if(p)for(const c of p.ids)set.add(c);}
    return set;
  }
  const secretOk=(d,secret)=>same(secret,d.key)||same(secret,d.pass);
  const recent=id=>[...watching.values()].filter(x=>x.id===id&&x.time>Date.now()-18000);
  const timer=setInterval(()=>{
    for(const [k,x] of watching)if(x.time<Date.now()-18000)watching.delete(k);
    for(const [res,x] of outputs){
      const d=store.data.devices.find(v=>v.id===x.id);
      if(!active(d)||!rights(d).has(x.channel)||!secretOk(d,x.secret)){res.destroy();outputs.delete(res);}
      else if(x.ts)watching.set(x.key,{...watching.get(x.key),id:x.id,channel:x.channel,time:Date.now()});
    }
    cache.prune();
  },3000);
  timer.unref();
  function stop(id){
    for(const [res,x] of outputs)if(x.id===id){res.destroy();outputs.delete(res);}
    for(const [k,x] of watching)if(x.id===id)watching.delete(k);
  }
  function devices(d){return {active:active(d),playing:recent(d.id).map(x=>x.channel)};}
  function counts(){
    const list=store.data.devices;let act=0,playing=0;
    const now=new Set();for(const [key,x] of watching)if(x.time>Date.now()-18000)now.add(key);
    for(const d of list)if(active(d))act++;
    playing=now.size;
    return {total:list.length,active:act,playing,viewers:new Set([...now].map(k=>k.split(':')[0])).size};
  }
  // Senderlinks in Listen nutzen den M3U-Schlüssel, nie das Xtream-Passwort.
  function streamPath(d,c,secret=d.key){return '/live/'+d.user+'/'+secret+'/'+c.id+(c.format==='ts'?'.ts':'.m3u8');}
  function details(d){
    const args=new URLSearchParams({username:d.user,password:d.pass,type:'m3u_plus',output:'m3u8'});
    const r=rights(d);
    return {user:d.user,pass:d.pass,base,url:base+'/m3u/'+d.user+'/'+d.key+'.m3u',xtreamUrl:base+'/get.php?'+args,
      streams:store.data.channels.filter(c=>r.has(c.id)).map(c=>({name:c.name,id:c.id,url:base+streamPath(d,c)}))};
  }
  function playlist(d,list){
    return '#EXTM3U\n'+list.map(c=>'#EXTINF:-1 tvg-id="sd.'+c.id+'" tvg-name="'+clean(c.name)+'" group-title="'+clean(c.group)+'",'+clean(c.name)+'\n'+base+streamPath(d,c)+'\n').join('');
  }
  function xtream(d,channels,params){
    const categoryIds=new Map(groups(store.data.channels).map((g,i)=>[g,String(i+1)]));
    const category=c=>categoryIds.get(c.group);
    const action=params.get('action')||'',cat=params.get('category_id');
    if(action==='get_live_categories')return groups(channels).map(group=>({category_id:category({group}),category_name:group,parent_id:0}));
    if(action==='get_live_streams')return channels.filter(c=>!cat||cat==='0'||cat==='all'||category(c)===cat).map((c,i)=>({
      num:i+1,name:c.name,stream_type:'live',stream_id:c.id,stream_icon:'',epg_channel_id:'sd.'+c.id,added:String(d.created),
      is_adult:'0',category_id:category(c),category_ids:[Number(category(c))],custom_sid:'',tv_archive:0,tv_archive_duration:0,direct_source:''}));
    if(action==='get_short_epg'||action==='get_simple_data_table')return listings(channels.find(c=>c.id===Number(params.get('stream_id'))),action==='get_short_epg',params.get('limit'));
    if(action)return [];
    const now=new Date();
    return {user_info:{username:d.user,password:d.pass,message:'StreamDock',auth:1,status:'Active',exp_date:d.until?String(Math.floor(d.until/1000)):null,
      is_trial:'0',active_cons:String(recent(d.id).length),created_at:String(d.created),max_connections:String(d.limit),allowed_output_formats:['m3u8','ts']},
      server_info:{url:baseURL.hostname,port:baseURL.port||'443',https_port:'443',server_protocol:baseURL.protocol.slice(0,-1),
      timezone:'UTC',timestamp_now:Math.floor(+now/1000),time_now:now.toISOString().slice(0,19).replace('T',' ')}};
  }
  function mark(d,c,req,res,secret,streaming){
    const client=owner&&req.headers['tailscale-user-login']
      ? String(req.headers['x-forwarded-for']||req.socket.remoteAddress).split(',').pop().trim()
      : req.socket.remoteAddress;
    // Two continuous TS connections really are two separate viewers, even behind one address.
    const key=d.id+':'+c.id+':'+client+(streaming?':'+stats.hits:'');
    const live=recent(d.id);
    if(!live.includes(watching.get(key))&&live.length>=d.limit)fail('Zu viele gleichzeitige Abrufe. Nach einem Senderwechsel bis zu 18 Sekunden warten.',429);
    watching.set(key,{id:d.id,channel:c.id,client,time:Date.now()});
    outputs.set(res,{id:d.id,channel:c.id,secret,ts:streaming,key});
    res.once('close',()=>{outputs.delete(res);if(streaming)watching.delete(key);});
    stats.hits++;
  }
  function signal(d,c,res,seg,secret,sequence){
    if(seg!==undefined){
      if(!/^[0-3]\.ts$/.test(seg))fail('Segment fehlt.',404);
      const n=Number(sequence),index=Number(seg[0]);
      if(sequence!==null&&(!Number.isSafeInteger(n)||n<0||n%4!==index))fail('Ungültige Testsequenz.',400);
      const data=sample(c.id,index,n);stats.out+=data.length;
      return send(res,data,'video/mp2t');
    }
    // Four 2-second segments per loop. Discontinuities signal a timestamp restart.
    const start=Math.floor(Date.now()/2000)-3;
    let out='#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:2\n#EXT-X-MEDIA-SEQUENCE:'+start+'\n#EXT-X-DISCONTINUITY-SEQUENCE:'+Math.floor(start/4)+'\n';
    for(let i=start;i<start+4;i++){
      if(i!==start&&i%4===0)out+='#EXT-X-DISCONTINUITY\n';
      out+='#EXTINF:2.000,\n'+base+'/part/'+d.user+'/'+secret+'/'+c.id+'/'+(i%4)+'.ts?n='+i+'\n';
    }
    return send(res,out,hls);
  }
  async function handle(req,res,url,identity){
    const p=url.searchParams;
    const list=url.pathname.match(/^\/m3u\/([A-Za-z0-9_-]+)\/([A-Za-z0-9_-]+)\.m3u$/);
    const match=url.pathname.match(/^\/(live|part)\/([A-Za-z0-9_-]+)\/([A-Za-z0-9_-]+)\/([0-9]+)(?:\.(m3u8|ts)|\/([a-zA-Z0-9_.-]+))?$/);
    const [type,user,pass,id,ext,item]=match?match.slice(1):list?['',list[1],list[2]]:['',p.get('username'),p.get('password')];
    const d=store.user(String(user||''));
    // Xtream-Anmeldung (player_api.php, get.php) nur mit dem Passwort, die M3U-Adresse nur mit dem M3U-Schlüssel,
    // Senderpfade mit beidem (Xtream-Clients bauen sie selbst aus dem Passwort).
    const ok=d&&(list?same(d.key,pass):match?secretOk(d,pass):same(d.pass,pass));
    if(!active(d)||!ok||(identity&&identity!==(d.vpn||owner))){
      if(url.pathname==='/player_api.php')return send(res,{user_info:{auth:0,status:'Disabled'}});
      fail('Kein Zugriff.',403);
    }
    if(!match){
      const ids=rights(d),channels=store.data.channels.filter(c=>ids.has(c.id));
      if(list){
        res.setHeader('Content-Disposition','attachment; filename="'+d.user+'.m3u"');
        return send(res,playlist(d,channels),'audio/x-mpegurl; charset=utf-8');
      }
      if(url.pathname==='/player_api.php')return send(res,xtream(d,channels,p));
      if(url.pathname==='/xmltv.php')return send(res,xmltv(channels),'application/xml; charset=utf-8');
      if(url.pathname==='/get.php'){
        res.setHeader('Content-Disposition','attachment; filename="'+d.user+'.m3u"');
        return send(res,playlist(d,channels),'audio/x-mpegurl; charset=utf-8');
      }
      fail('Unbekannter Abruf.',404);
    }
    const c=store.data.channels.find(x=>x.id===Number(id));
    if(!c||!rights(d).has(c.id)||(type==='part'&&!item)||(type==='live'&&item))fail('Sender nicht freigegeben.',403);
    // Externe HLS-Kataloge bleiben HLS. Die beiden lokalen Testsignale haben auch eine echte TS-Ausgabe.
    if(type==='live'&&ext==='ts'&&c.format==='hls'){res.writeHead(307,{Location:streamPath(d,c,pass)});return res.end();}
    const raw=c.format==='demo'&&ext==='ts';
    const ref=item&&c.format!=='demo'?cache.get(c.id,item):{kind:c.format==='ts'?'ts':'playlist',url:c.url};
    if(req.method==='HEAD'){
      res.writeHead(200,{'Content-Type':raw||c.format==='ts'||(c.format==='demo'&&item)?'video/mp2t':ref.kind==='playlist'?hls:'application/octet-stream'});return res.end();
    }
    mark(d,c,req,res,pass,raw||c.format==='ts');
    if(c.format==='demo'&&!raw)return signal(d,c,res,item,pass,p.get('n'));
    const control=new AbortController();
    res.once('close',()=>control.abort());
    if(raw){
      res.writeHead(200,{'Content-Type':'video/mp2t'});
      const {signal}=control;
      async function *packets(){
        for await(const part of continuous(c.id,signal)){stats.out+=part.length;yield part;}
      }
      return pipeline(packets(),res,{signal});
    }
    if(ref.kind==='playlist'){
      const {text,final}=await upstream.readText(ref.url,1024*1024,{signal:control.signal});
      const result=rewriteHls(text,final,(uri,kind)=>base+'/part/'+d.user+'/'+pass+'/'+c.id+'/'+cache.add(c.id,uri,kind));
      return send(res,result,hls);
    }
    const {source}=await upstream.openURL(ref.url,{signal:control.signal,range:req.headers.range});
    const ct=(source.headers['content-type']||'').split(';')[0].trim();
    if(/html|javascript|mpegurl|xml|json/i.test(ct)){source.destroy();fail('Keine Mediendaten.',422);}
    res.setHeader('Content-Type',/^(video\/(mp2t|mp4|iso\.segment)|audio\/(aac|mp4|mpeg)|text\/vtt)$/i.test(ct)?ct:(ref.kind==='ts'?'video/mp2t':'application/octet-stream'));
    for(const k of ['content-length','content-range','accept-ranges'])if(source.headers[k])res.setHeader(k,source.headers[k]);
    res.statusCode=source.statusCode;
    source.on('data',chunk=>{stats.out+=chunk.length;});
    await pipeline(source,res,{signal:control.signal});
  }
  function recheck(){
    for(const [res,x] of outputs){const d=store.data.devices.find(v=>v.id===x.id);if(!active(d)||!rights(d).has(x.channel)){res.destroy();outputs.delete(res);}}
    for(const [k,x] of watching){const d=store.data.devices.find(v=>v.id===x.id);if(!active(d)||!rights(d).has(x.channel))watching.delete(k);}
  }
  function invalidate(ids){
    cache.invalidate(ids);
    for(const [res,x] of outputs)if(ids.has(x.channel)){res.destroy();outputs.delete(res);}
    for(const [k,x] of watching)if(ids.has(x.channel))watching.delete(k);
  }
  function exportFile(d){
    const ids=rights(d);
    return {filename:d.user+'.m3u',text:playlist(d,store.data.channels.filter(c=>ids.has(c.id)))};
  }
  return {handle,details,exportFile,devices,counts,rights,recheck,stop,invalidate,stats,close(){clearInterval(timer);for(const r of outputs.keys())r.destroy();}};
}
module.exports={makeLive,send,asset};
