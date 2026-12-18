'use strict';
const fs=require('node:fs');
const path=require('node:path');
const crypto=require('node:crypto');
const scrypt=require('node:util').promisify(crypto.scrypt);
const {fail}=require('./sources.cjs');

const token=(n=24)=>crypto.randomBytes(n).toString('base64url');
function same(a,b){
  const x=Buffer.from(String(a||'')),y=Buffer.from(String(b||''));
  return x.length>0&&x.length===y.length&&crypto.timingSafeEqual(x,y);
}
async function derive(pw,salt){
  if(typeof pw!=='string'||pw.length<12||pw.length>200)fail('Wähle ein Passwort mit 12 bis 200 Zeichen.');
  const key=await scrypt(pw,salt,32,{N:65536,r:8,p:1,maxmem:96*1024*1024});
  return key.toString('hex');
}
const VERSION=2;
// v1 -> v2: getrennter M3U-Schlüssel (alte Links bleiben gültig, weil key = bisheriges Passwort),
// Pakete und Auftragsschlüssel gegen doppelte Erstellung.
function migrate(value){
  if(value.v===1){
    for(const d of value.devices){d.key??=d.pass;d.pkgs??=[];}
    value.packages??=[];value.nextPkg??=1;value.jobs??={};value.v=2;
  }
}
function createStore(dir,keyFile){
  fs.mkdirSync(dir,{recursive:true,mode:0o700});
  const file=path.join(dir,'streamdock.dat'),secret=keyFile||path.join(dir,'server.key'),setup=path.join(dir,'start-code.txt');
  if(!fs.existsSync(secret)){
    if(keyFile)throw Error('Externer Schlüssel fehlt. Den bisherigen Schlüssel wiederherstellen.');
    if(fs.existsSync(file))throw Error('server.key fehlt. Nicht neu anlegen, sondern den Schlüssel aus der Sicherung laden.');
    fs.writeFileSync(secret,crypto.randomBytes(32),{mode:0o600,flag:'wx'});
  }
  const key=fs.readFileSync(secret);
  if(key.length!==32)throw Error('Schlüsseldatei beschädigt.');
  let value,migrated=false,byUser=new Map();
  const index=()=>{byUser=new Map(value.devices.map(d=>[d.user,d]));};
  if(fs.existsSync(file)){
    const bytes=fs.readFileSync(file);
    const dec=crypto.createDecipheriv('aes-256-gcm',key,bytes.subarray(0,12));
    dec.setAuthTag(bytes.subarray(12,28));
    value=JSON.parse(Buffer.concat([dec.update(bytes.subarray(28)),dec.final()]));
    if(value.v>VERSION||!(value.v>=1))throw Error('Diese Daten stammen von einer neueren StreamDock-Version. Bitte die passende Version starten.');
    if(value.v<VERSION){
      // Vor jeder Strukturänderung eine wiederherstellbare, weiterhin verschlüsselte Kopie anlegen.
      const backups=path.join(dir,'backups');fs.mkdirSync(backups,{recursive:true,mode:0o700});
      fs.copyFileSync(file,path.join(backups,'streamdock.v'+value.v+'.'+new Date().toISOString().replace(/[:.]/g,'-')+'.dat'),fs.constants.COPYFILE_EXCL);
      migrate(value);
      migrated=true;
    }
  }else{
    value={v:VERSION,admin:null,next:3,nextPkg:1,devices:[],packages:[],jobs:{},accounts:{},channels:[
      {id:1,name:'Nordlicht',group:'Testsignale',provider:'demo',format:'demo'},
      {id:2,name:'Abendrot',group:'Testsignale',provider:'demo',format:'demo'}
    ]};
    if(!fs.existsSync(setup))fs.writeFileSync(setup,token(18)+'\n',{mode:0o600,flag:'wx'});
  }
  function change(fn){
    const copy=structuredClone(value);
    const out=fn(copy);
    const iv=crypto.randomBytes(12);
    const enc=crypto.createCipheriv('aes-256-gcm',key,iv);
    const blob=Buffer.concat([enc.update(JSON.stringify(copy)),enc.final()]);
    const tmp=file+'.'+token(8);
    fs.writeFileSync(tmp,Buffer.concat([iv,enc.getAuthTag(),blob]),{mode:0o600,flag:'wx',flush:true});
    fs.renameSync(tmp,file);
    value=copy;index();
    return out;
  }
  index();
  if(migrated)change(()=>{});
  return {change,get data(){return value;},user:name=>byUser.get(name),get code(){return !value.admin&&fs.existsSync(setup)?fs.readFileSync(setup,'utf8').trim():'';},
    complete(){fs.rmSync(setup,{force:true});}};
}
module.exports={token,same,derive,createStore,VERSION,migrate};
