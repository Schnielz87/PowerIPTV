'use strict';
// Accept a small, explicit JSON schedule. No scraping or XML parsing.
const {Buffer}=require('node:buffer');
const escape=s=>s.replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&apos;'}[c]));
const when=t=>new Date(t*1000).toISOString().slice(0,19).replace('T',' ');
const xmlTime=t=>when(t).replace(/[ :\-]/g,'')+' +0000';
const b64=s=>Buffer.from(s).toString('base64');
function schedule(list,clean,fail){
  if(list===undefined)return undefined;
  if(!Array.isArray(list)||list.length>500)fail('Programmdaten müssen je Sender höchstens 500 Einträge enthalten.');
  const result=list.map(p=>{
    if(!p||![p.start,p.stop].every(n=>Number.isSafeInteger(n)&&n>=0&&n<=253402300799)||
      p.stop<=p.start||typeof p.title!=='string'||!clean(p.title)||/https?:\/\//i.test(p.title+' '+(p.description||'')))
      fail('Ungültige Programmdaten. UTC-Zeiten in Sekunden und Texte ohne Links verwenden.');
    return {start:p.start,stop:p.stop,title:clean(p.title,200),description:clean(p.description,1000)};
  });
  return result.sort((a,b)=>a.start-b.start);
}
function xmltv(channels){
  const events=[],ids=[];
  for(const c of channels){
    if(!c.programs?.length)continue;
    const id='sd.'+c.id;
    ids.push('<channel id="'+id+'"><display-name>'+escape(c.name)+'</display-name></channel>');
    for(const p of c.programs)events.push('<programme channel="'+id+'" start="'+xmlTime(p.start)+'" stop="'+xmlTime(p.stop)+'"><title>'+escape(p.title)+'</title><desc>'+escape(p.description)+'</desc></programme>');
  }
  return '<?xml version="1.0" encoding="UTF-8"?>\n<tv generator-info-name="StreamDock">\n'+ids.concat(events).join('\n')+'\n</tv>\n';
}
function listings(c,short,max){
  const now=Math.floor(Date.now()/1000);
  const items=(c?.programs||[]).filter(p=>!short||p.stop>now).slice(0,short?Math.min(50,Math.max(1,Number(max)||4)):500);
  return {epg_listings:items.map(p=>({id:c.id+'-'+p.start,channel_id:'sd.'+c.id,title:b64(p.title),description:b64(p.description),
    start:when(p.start),end:when(p.stop),start_timestamp:String(p.start),stop_timestamp:String(p.stop),now_playing:Number(now>=p.start&&now<p.stop),has_archive:0}))};
}
module.exports={schedule,xmltv,listings};
