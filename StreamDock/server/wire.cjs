'use strict';
const net=require('node:net');
const os=require('node:os');
function wireIdentity(addr){
  return net.isIPv4(addr)&&addr.startsWith('10.78.0.')&&+addr.split('.')[3]>=2&&+addr.split('.')[3]<=254;
}
function wireSetup(){
  if(process.platform!=='linux'||process.env.LISTEN_PID!==String(process.pid)||
    process.env.LISTEN_FDS!=='1'||process.env.LISTEN_FDNAMES!=='streamdock-media'||!process.env.CREDENTIALS_DIRECTORY||
    !os.networkInterfaces().sdwg0?.some(x=>x.address==='10.78.0.1')){
    throw Error('WireGuard erfordert sdwg0 und den privaten systemd-Socket. Kein Ausweichen auf eine öffentliche Adresse.');
  }
  return {base:'http://10.78.0.1:8788',socket:{fd:3},keyFile:require('node:path').join(process.env.CREDENTIALS_DIRECTORY,'server.key')};
}
module.exports={wireIdentity,wireSetup};
