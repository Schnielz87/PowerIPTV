'use strict';
// Deliberately offline. Restore always creates a separate directory.
const fs=require('node:fs'),path=require('node:path');
const crypto=require('node:crypto');
const {createStore,token}=require('./store.cjs');
const header=Buffer.from('SD-ARCHIVE-1\n');
function derive(password,salt){
  if(typeof password!=='string'||password.length<16||password.length>500)throw Error('Sicherungspasswort mit 16 bis 500 Zeichen verwenden.');
  return crypto.scryptSync(password,salt,32,{N:65536,r:8,p:1,maxmem:96*1024*1024});
}
function unpack(data,key){
  const dec=crypto.createDecipheriv('aes-256-gcm',key,data.subarray(0,12));
  dec.setAuthTag(data.subarray(12,28));
  const obj=JSON.parse(Buffer.concat([dec.update(data.subarray(28)),dec.final()]));
  if(![1,2].includes(obj.v)||!obj.admin||!Array.isArray(obj.devices)||!Array.isArray(obj.channels))throw Error('Datenversion oder Admin fehlt.');
  return {devices:obj.devices.length,channels:obj.channels.length,packages:obj.packages?.length||0};
}
function backup(dir,dest,password,externalKey){
  const key=fs.readFileSync(externalKey||path.join(dir,'server.key')),data=fs.readFileSync(path.join(dir,'streamdock.dat'));
  const info=unpack(data,key);
  const salt=crypto.randomBytes(16),iv=crypto.randomBytes(12);
  const enc=crypto.createCipheriv('aes-256-gcm',derive(password,salt),iv);
  enc.setAAD(header);
  const payload=Buffer.concat([enc.update(key),enc.update(data),enc.final()]);
  fs.writeFileSync(dest,Buffer.concat([header,salt,iv,enc.getAuthTag(),payload]),{flag:'wx',mode:0o600,flush:true});
  return info;
}
function restore(file,dest,password,reset=false){
  const bytes=fs.readFileSync(file);
  if(!bytes.subarray(0,header.length).equals(header))throw Error('Unbekanntes Format.');
  const raw=bytes.subarray(header.length);
  const dec=crypto.createDecipheriv('aes-256-gcm',derive(password,raw.subarray(0,16)),raw.subarray(16,28));
  dec.setAAD(header);dec.setAuthTag(raw.subarray(28,44));
  const blob=Buffer.concat([dec.update(raw.subarray(44)),dec.final()]);
  const key=blob.subarray(0,32),data=blob.subarray(32),info=unpack(data,key);
  if(!dest)return info;
  fs.mkdirSync(dest,{mode:0o700});
  const write=(name,body)=>fs.writeFileSync(path.join(dest,name),body,{mode:0o600,flag:'wx',flush:true});
  write('server.key',key);write('streamdock.dat',data);
  const recovered=createStore(dest);
  if(reset){
    write('start-code.txt',token(18)+'\n');
    recovered.change(d=>{d.admin=null;});
  }
  return info;
}
function hidden(prompt){
  return new Promise((ok,bad)=>{
    const io=process.stdin;
    if(!io.isTTY)return bad(Error('Interaktives Terminal erforderlich.'));
    process.stdout.write(prompt);
    let pw='';io.setRawMode(true);io.setEncoding('utf8');io.resume();
    function finish(){
      io.removeListener('data',read);io.setRawMode(false);io.pause();process.stdout.write('\n');
    }
    function read(input){
      for(const c of input){
        if(c==='\r'||c==='\n'){finish();ok(pw);return;}
        if(c==='\x03'||c==='\x04'){finish();bad(Error('Abgebrochen.'));return;}
        if(c==='\x7f'||c==='\b')pw=pw.slice(0,-1);
        else if(c>=' ')pw+=c;
      }
    }
    io.on('data',read);
  });
}
async function run(){
  const [action,file,dest]=process.argv.slice(2);
  if(!['backup','verify','restore','recover-admin'].includes(action)||!file||(!dest&&action!=='verify'))
    throw Error('backup DATENORDNER ARCHIV | verify ARCHIV | restore ARCHIV NEUER_ORDNER | recover-admin ARCHIV NEUER_ORDNER');
  const pw=await hidden('Sicherungspasswort (unsichtbar): ');
  if(action==='backup'&&pw!==await hidden('Passwort wiederholen: '))throw Error('Die Passwörter stimmen nicht überein.');
  const info=action==='backup'?backup(file,dest,pw,process.env.STREAMDOCK_BACKUP_KEY):restore(file,action==='verify'?null:dest,pw,action==='recover-admin');
  if(action==='backup')restore(dest,null,pw);
  console.log('OK. '+info.devices+' Zugänge, '+info.channels+' Sender, '+info.packages+' Pakete.');
}
if(require.main===module)run().catch(e=>{console.error(e.code==='EEXIST'?'Ziel existiert. Kein Überschreiben.':e.message);process.exitCode=1;});
module.exports={backup,restore};
