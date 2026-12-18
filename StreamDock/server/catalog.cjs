'use strict';
const {createHash}=require('node:crypto');
const {external,clean,fail,importInput}=require('./sources.cjs');
const {token}=require('./store.cjs');

const providers=new Set(['custom','rtl','sky','dazn','netflix']);
function config(b){
  if(!['url','xtream','partner'].includes(b.mode)||!providers.has(b.provider))fail('Unbekannte Katalogart.');
  const url=external(b.url);
  const title=clean(b.title,60);
  if(!title)fail('Der Katalog braucht einen Namen.');
  const input={url,mode:b.mode,group:clean(b.group,60)||title};
  if(b.mode==='xtream')input.username=String(b.username||'');
  if(b.mode!=='url'){
    input.secret=String(b.secret||'');
    if(!input.secret||input.secret.length>2048)fail('Bitte den Schlüssel des freigegebenen Dienstes eingeben.');
  }
  return {id:token(12),title,provider:b.provider,input,interval:b.automatic?60:0};
}

// Never transfer rights based on a display name, order, or tvg-id alone.
// A new path, a routing parameter or an altered programme identity means a new grant.
function identity(row){
  const u=new URL(row.url);
  if(row.tvg)for(const k of [...u.searchParams.keys()]){
    if(/^(?:token|signature|sig|expires|exp|hdnts|hdnea|policy|key-pair-id)$/i.test(k))u.searchParams.delete(k);
  }
  const tuple=[row.tvg||'',row.name,row.group,row.format,u.href];
  return createHash('sha256').update(JSON.stringify(tuple)).digest('hex');
}
function diff(data,feed,parsed){
  const managed=data.channels.filter(c=>c.feed===feed.id);
  const matches=new Map(managed.map(c=>[c.origin,c]));
  const add=[],refresh=[],seen=new Set(),urls=new Set();
  const other=new Set(data.channels.filter(c=>c.feed!==feed.id).map(c=>c.url));
  for(const row of parsed.entries){
    const origin=identity(row);
    if(seen.has(origin)||urls.has(row.url))fail('Doppelte Senderkennung oder Adresse. Katalog bitte prüfen.',422);
    seen.add(origin);urls.add(row.url);
    const old=matches.get(origin);
    const {tvg,...publicRow}=row;
    if(!old){
      if(other.has(row.url))fail('Ein Sender ist bereits einer anderen Quelle zugeordnet. Bitte zuerst die Zuordnung prüfen.',409);
      add.push({...publicRow,origin,feed:feed.id,provider:feed.provider});
    }else if(old.url!==row.url||JSON.stringify(old.programs)!==JSON.stringify(row.programs)){
      refresh.push({id:old.id,url:row.url,programs:row.programs});
    }
  }
  const missing=managed.filter(c=>!seen.has(c.origin));
  if(!parsed.entries.length||parsed.invalid)fail('Unvollständige Liste. Die bisherigen Sender bleiben unverändert.',422);
  if(data.channels.length+add.length-missing.length>2000)fail('Zu viele Sender. Maximal 2.000 einschließlich Testsignalen.');
  return {add,refresh,missing,stable:managed.length-missing.length};
}
function summary(changes){
  const names=a=>a.map(({name,group})=>({name,group}));
  return {add:names(changes.add),missing:names(changes.missing),refresh:changes.refresh.length,stable:changes.stable};
}
function removeChannels(data,ids){
  data.channels=data.channels.filter(c=>!ids.has(c.id));
  const nonempty=new Set();
  for(const pkg of data.packages||[]){
    pkg.ids=pkg.ids.filter(id=>!ids.has(id));
    if(pkg.ids.length)nonempty.add(pkg.id);
  }
  for(const device of data.devices){
    device.ids=device.ids.filter(id=>!ids.has(id));
    if(!device.ids.length&&!device.pkgs?.some(id=>nonempty.has(id)))device.enabled=false;
  }
}
function createCatalog(store,live,load=importInput){
  const previews=new Map(),busy=new Set();
  let stopped=false;
  const feeds=()=>store.data.feeds||[];
  function get(id){
    const f=feeds().find(f=>f.id===id);
    if(!f)fail('Katalog nicht mehr vorhanden.',404);
    return f;
  }
  function publicState(){
    return feeds().map(({id,provider,title,input,interval,checked,status,pending})=>({
      id,provider,title,mode:input.mode,interval,checked,status,pending,
      count:store.data.channels.filter(c=>c.feed===id).length
    }));
  }
  function version(data,f){
    const rows=data.channels.filter(c=>c.feed===f.id).map(c=>[c.id,c.name,c.origin,c.url,c.group,c.programs]);
    return createHash('sha256').update(JSON.stringify([rows,f.rev])).digest('hex');
  }
  async function check(b,session){
    let feed=b.id?get(b.id):config(b);
    if(b.id&&b.replace){
      const next=config(b);
      if(feed.provider!==next.provider||feed.input.mode!==next.input.mode||
        new URL(feed.input.url).origin!==new URL(next.input.url).origin)
        fail('Anbieter, Adresse des Dienstes und Katalogart müssen gleich bleiben. Andernfalls einen neuen Katalog anlegen.');
      feed={...feed,title:next.title,input:next.input,interval:next.interval};
    }
    const rev=version(store.data,feed);
    const parsed=await load(feed.input);
    const changes=diff(store.data,feed,parsed);
    if(previews.size>=20)previews.delete(previews.keys().next().value);
    const ticket=token();
    previews.set(ticket,{feed,parsed,session,rev,expires:Date.now()+300000,existing:!!b.id});
    return {ticket,title:feed.title,...summary(changes)};
  }
  function apply(b,session){
    const item=previews.get(b.ticket);
    if(!item||item.session!==session||item.expires<=Date.now())fail('Vorschau abgelaufen. Bitte erneut prüfen.',409);
    const feed=item.existing?get(item.feed.id):item.feed;
    if(item.rev!==version(store.data,feed))fail('Die Liste wurde inzwischen geändert. Bitte nochmals prüfen.',409);
    const changes=diff(store.data,feed,item.parsed);
    if(changes.missing.length&&b.confirmRemove!==true)fail('Bitte den Entzug der fehlenden Sender bestätigen.',409);
    const removed=new Set(changes.missing.map(c=>c.id));
    store.change(data=>{
      data.feeds??=[];
      if(!item.existing)data.feeds.push(feed);
      const f=data.feeds.find(x=>x.id===feed.id);
      if(removed.size)removeChannels(data,removed);
      const updates=new Map(changes.refresh.map(c=>[c.id,c]));
      for(const row of data.channels)if(updates.has(row.id))Object.assign(row,updates.get(row.id));
      for(const row of changes.add)data.channels.push({...row,id:data.next++});
      Object.assign(f,{input:item.feed.input,title:item.feed.title,interval:item.feed.interval,checked:Date.now(),rev:token(),status:'ok',pending:0});
    });
    previews.delete(b.ticket);
    live.invalidate(removed);live.recheck();
  }
  function modify(b){
    const f=get(b.id),removed=new Set();
    store.change(data=>{
      const row=data.feeds.find(x=>x.id===f.id);
      if(b.action==='toggle'){row.interval=row.interval?0:60;row.rev=token();}
      else if(b.action==='remove'&&b.confirmRemove===true){
        data.feeds=data.feeds.filter(x=>x.id!==f.id);
        for(const c of data.channels)if(c.feed===f.id)removed.add(c.id);
        if(removed.size)removeChannels(data,removed);
      }else fail('Ungültige Katalogaktion.');
    });
    for(const [id,p] of previews)if(p.feed.id===f.id)previews.delete(id);
    live.invalidate(removed);live.recheck();
  }
  async function sync(id){
    if(stopped||busy.has(id))return;
    const f=get(id);if(!f.interval)return;
    const rev=version(store.data,f);
    busy.add(id);
    let status='ok',pending=0,updates=new Map();
    try{
      const parsed=await load(f.input);
      const delta=diff(store.data,f,parsed);
      pending=delta.add.length+delta.missing.length;
      if(pending)status='review';
      updates=new Map(delta.refresh.map(r=>[r.id,r]));
    }catch{status='error';}
    finally{busy.delete(id);}
    const now=feeds().find(x=>x.id===id);
    if(stopped||!now||!now.interval||version(store.data,now)!==rev)return;
    store.change(data=>{
      for(const c of data.channels)if(updates.has(c.id))Object.assign(c,updates.get(c.id));
      const row=data.feeds.find(x=>x.id===id);
      Object.assign(row,{checked:Date.now(),status,pending});
    });
  }
  let tickRunning=false;
  async function tick(){
    if(tickRunning||stopped)return;
    tickRunning=true;
    try{
      for(const [t,p] of previews)if(p.expires<=Date.now())previews.delete(t);
      for(const f of feeds()){
        if(f.interval&&Date.now()-f.checked>=f.interval*60000&&!stopped)
          await sync(f.id).catch(()=>console.warn('Katalogabgleich fehlgeschlagen.'));
      }
    }finally{tickRunning=false;}
  }
  const clock=setInterval(tick,60000);clock.unref();
  return {check,apply,modify,sync,tick,publicState,close(){stopped=true;previews.clear();clearInterval(clock);}};
}
module.exports={createCatalog,removeChannels,identity};
