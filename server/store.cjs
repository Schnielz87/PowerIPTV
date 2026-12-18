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
function createStore(dir){
  fs.mkdirSync(dir,{recursive:true,mode:0o700});
  const file=path.join(dir,'streamdock.dat'),secret=path.join(dir,'server.key'),setup=path.join(dir,'start-code.txt');
  if(!fs.existsSync(secret)){
    if(fs.existsSync(file))throw Error('server.key fehlt. Nicht neu anlegen, sondern den Schlüssel aus der Sicherung laden.');
    fs.writeFileSync(secret,crypto.randomBytes(32),{mode:0o600,flag:'wx'});
  }
  const key=fs.readFileSync(secret);
  if(key.length!==32)throw Error('Schlüsseldatei beschädigt.');
  let value;
  if(fs.existsSync(file)){
    const bytes=fs.readFileSync(file);
    const dec=crypto.createDecipheriv('aes-256-gcm',key,bytes.subarray(0,12));
    dec.setAuthTag(bytes.subarray(12,28));
    value=JSON.parse(Buffer.concat([dec.update(bytes.subarray(28)),dec.final()]));
    if(value.v!==1)throw Error('Andere Datenversion.');
  }else{
    value={v:1,admin:null,next:3,devices:[],accounts:{},channels:[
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
    value=copy;
    return out;
  }
  return {change,get data(){return value;},get code(){return !value.admin&&fs.existsSync(setup)?fs.readFileSync(setup,'utf8').trim():'';},
    complete(){fs.rmSync(setup,{force:true});}};
}
module.exports={token,same,derive,createStore};
