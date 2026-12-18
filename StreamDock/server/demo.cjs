'use strict';
// A test signal is a fixed loop of four MPEG-TS segments. HLS discontinuities
// describe clock resets, but some demuxers still check the packet counters.
const fs=require('node:fs');
const path=require('node:path');
const sources=new Map();
function readLoop(id){
  if(id!==1&&id!==2)throw Error('Unbekanntes Testsignal.');
  const counts=new Map();
  const parts=Array.from({length:4},(_,i)=>{
    const bytes=fs.readFileSync(path.join(__dirname,'..','assets',id+'-'+i+'.ts'));
    if(bytes.length%188)throw Error('Fehlerhaftes Testsignal.');
    for(let n=0;n<bytes.length;n+=188){
      if(bytes[n]!==0x47)throw Error('Fehlerhaftes Testsignal.');
      const pid=bytes.readUInt16BE(n+1)&8191;
      if(bytes[n+3]&16)counts.set(pid,((counts.get(pid)||0)+1)&15);
    }
    return bytes;
  });
  return {parts,counts,recent:new Map()};
}
function sample(id,index,sequence){
  if(!sources.has(id))sources.set(id,readLoop(id));
  const {parts,counts,recent}=sources.get(id);
  const loop=Math.floor(sequence/4)%16;
  if(!loop)return parts[index];
  const key=loop*4+index;
  if(recent.has(key))return recent.get(key);
  const buf=Buffer.from(parts[index]);
  for(let n=0;n<buf.length;n+=188){
    const pid=buf.readUInt16BE(n+1)&8191;
    const shift=(counts.get(pid)||0)*loop;
    buf[n+3]=(buf[n+3]&240)|((buf[n+3]+shift)&15);
  }
  if(recent.size>=8)recent.delete(recent.keys().next().value);
  recent.set(key,buf);return buf;
}

// The TS output has no HLS discontinuity tags. Shift PCR, PTS and DTS in the
// two bundled signals by 8 s per loop (90 kHz clock, 33-bit wrap). No encoder.
function tsPart(id,sequence){
  const part=sample(id,sequence%4,sequence);
  const shift=Math.floor(sequence/4)*720000;
  if(!shift)return part;
  const bytes=Buffer.from(part),wrap=2**33;
  function stamp(k){
    const value=(bytes[k]>>1&7)*2**30+(bytes.readUInt16BE(k+1)>>1)*32768+(bytes.readUInt16BE(k+3)>>1);
    const t=(value+shift)%wrap;
    bytes[k]=(bytes[k]&0xf1)|(Math.floor(t/2**30)<<1);
    bytes.writeUInt16BE((Math.floor(t/32768)%32768)*2+1,k+1);
    bytes.writeUInt16BE((t%32768)*2+1,k+3);
  }
  for(let n=0;n<bytes.length;n+=188){
    const af=bytes[n+3]&32;
    if(af&&bytes[n+4]>=7&&(bytes[n+5]&16)){
      const at=(bytes.readUInt32BE(n+6)*2+(bytes[n+10]>>7)+shift)%wrap;
      bytes.writeUInt32BE(Math.floor(at/2),n+6);
      bytes[n+10]=(bytes[n+10]&127)|((at%2)<<7);
    }
    const p=n+4+(af?1+bytes[n+4]:0);
    if(!(bytes[n+1]&64)||p+19>n+188||bytes.readUIntBE(p,3)!==1)continue;
    if(bytes[p+7]&128)stamp(p+9);
    if(bytes[p+7]&64)stamp(p+14);
  }
  return bytes;
}
async function *continuous(id,signal){
  const {setTimeout:wait}=require('node:timers/promises');
  for(let sequence=0;!signal.aborted;sequence++){
    yield tsPart(id,sequence);
    await wait(2000,undefined,{signal});
  }
}
module.exports={sample,continuous,tsPart};
