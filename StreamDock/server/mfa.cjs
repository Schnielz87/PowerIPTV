'use strict';
const {createHmac,randomBytes,createHash}=require('node:crypto');
const {same}=require('./store.cjs');
const {fail}=require('./sources.cjs');

const alphabet='ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';
function base32(raw){
  let bits=0,v=0,s='';
  for(const n of raw){
    v=(v<<8)|n;bits+=8;
    while(bits>=5){bits-=5;s+=alphabet[(v>>>bits)&31];}
  }
  if(bits)s+=alphabet[(v<<(5-bits))&31];
  return s;
}
function otp(secret,n){
  const block=Buffer.alloc(8);
  block.writeBigUInt64BE(BigInt(n));
  const digest=createHmac('sha1',Buffer.from(secret,'hex')).update(block).digest();
  return String((digest.readUInt32BE(digest[19]&15)&0x7fffffff)%1000000).padStart(6,'0');
}
function counter(secret,code,last=-1,now=Date.now()){
  const n=Math.floor(now/30000);
  for(const value of [n,n-1,n+1])if(value>last&&same(otp(secret,value),String(code).trim()))return value;
  fail('Prüfcode ungültig oder schon verwendet. Bitte den nächsten Code abwarten.',401);
}
const hash=s=>createHash('sha256').update(String(s).replace(/[\s-]/g,'').toUpperCase()).digest('hex');
function enroll(){
  const raw=randomBytes(20),manual=base32(raw);
  const rescue=base32(randomBytes(20)).match(/.{4}/g).join('-');
  return {
    privateData:{secret:raw.toString('hex'),recovery:hash(rescue)},
    manual,rescue,uri:'otpauth://totp/StreamDock:Admin?secret='+manual+'&issuer=StreamDock&algorithm=SHA1&digits=6&period=30'
  };
}
function verifyMfa(factor,code){
  if(factor.recovery&&same(hash(code),factor.recovery)){
    // A one-time rescue key allows entry to re-enrol a lost device.
    return null;
  }
  return {...factor,last:counter(factor.secret,code,factor.last)};
}
module.exports={enroll,counter,verifyMfa,base32,otp};
