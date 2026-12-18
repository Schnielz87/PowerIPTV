'use strict';
// Rendering logic only. Does not claim visual or touch testing in a browser.
const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs'),path=require('node:path'),vm=require('node:vm');
test('Verwaltung erzeugt Ansichten und Dialoge für die drei Netzmodi, 15 Personen und die Bandbreitenplanung',async()=>{
  const read=file=>fs.readFileSync(path.join(__dirname,'..','public',file),'utf8');
  const dialog={open:false,addEventListener(){},showModal(){this.open=true;},close(){this.open=false;}};
  const form={},root={},calc={},fields={},selector={value:'partner'};
  const elements={'#root':root,'#dialog':dialog,'#form':form,'#login':form,'#feed-fields':fields,'dialog [name=mode]':selector,'#calc':calc};
  const document={querySelector:q=>elements[q]||null,querySelectorAll:()=>[15,8,12,15,4,30].map(value=>({value,checkValidity:()=>true})),addEventListener(){}};
  const channels=[{id:1,provider:'demo',name:'Bild & Ton',group:'Test',format:'demo'}];
  const users=Array.from({length:15},(_,i)=>({id:String(i),user:'u'+i,name:'Test '+i,playing:[1],pkgs:[],ids:[1],enabled:true,active:true}));
  const feed={title:'Quelle <Test>',provider:'custom',interval:60,status:'ok',count:1,checked:1,id:'a'};
  const data={base:'http://127.0.0.1:8787',channels,feeds:[feed],recent:users.slice(0,4),accounts:{},counts:{total:15,active:15,playing:15},packages:[],stats:{out:0,rss:10,hits:0}};
  const ctx=vm.createContext({document,window:{scrollTo(){}},location:{hash:''},crypto:globalThis.crypto,btoa,setInterval(){},users,data,
    fetch:async url=>({ok:true,json:async()=>url.endsWith('details')?{user:'u0',streams:[],qr:[[true]]}:url.endsWith('device-get')?users[0]:data})});
  const run=code=>vm.runInContext(code,ctx);
  run(read('icons.js'));run(read('ui.js'));await new Promise(r=>setImmediate(r));
  assert.match(root.innerHTML,/Server läuft/);
  for(const network of ['local','tailscale','wireguard']){
    data.network=network;data.vpn=network!=='local';
    for(const view of ['home','providers','channels','packages','users','server']){
      run('show("'+view+'")');assert.ok(root.innerHTML.includes('<h1>'));
      if(view==='providers')assert.match(root.innerHTML,/Quelle &lt;Test&gt;/);
    }
    run('formDevice()');assert.match(dialog.innerHTML,/VPN-Zuordnung/);
    run('catalogForm("custom")');assert.match(fields.innerHTML,/Bearer-Schlüssel/);
    run('factorForm()');assert.match(dialog.innerHTML,/QR-Code erzeugen/);
    run('finishBatch(users)');assert.equal((dialog.innerHTML.match(/data-a="details"/g)||[]).length,15);
    await run('details("0")');assert.match(dialog.innerHTML,/M3U speichern/);
  }
  run('calc()');
  for(const target of ['156 Mbit/s','234 Mbit/s','216 GB','12,96 TB'])assert.ok(calc.innerHTML.includes(target));
  run('login(false,true)');assert.match(root.innerHTML,/Wiederherstellungscode/);
});
