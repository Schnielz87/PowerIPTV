'use strict';
const cp=require('node:child_process');
const fs=require('node:fs');
const path=require('node:path');
function bin(){
  if(process.platform==='win32'){
    const p=path.join(process.env.ProgramFiles||'C:\\Program Files','Tailscale','tailscale.exe');
    if(fs.existsSync(p))return p;
  }
  return 'tailscale';
}
function run(args){
  return cp.execFileSync(bin(),args,{encoding:'utf8',timeout:12000,stdio:['ignore','pipe','pipe']});
}
function info(){
  let s;
  try{s=JSON.parse(run(['status','--json']));}catch{throw Error('Tailscale installieren, starten und anmelden. Danach den VPN-Start wiederholen.');}
  const host=s.Self?.DNSName?.replace(/\.$/,'').toLowerCase();
  const owner=String(s.User?.[s.Self?.UserID]?.LoginName||'').trim().toLowerCase();
  if(s.BackendState!=='Running'||!host||!/^[a-z0-9.-]+\.ts\.net$/.test(host)||!owner)
    throw Error('Ein persönliches, angemeldetes Tailscale-Gerät mit MagicDNS ist erforderlich.');
  return {host,owner};
}
function activate(port){
  const v=info();
  const target='http://127.0.0.1:'+port;
  let cfg;
  try{cfg=JSON.parse(run(['serve','status','--json'])||'{}')||{};}catch{throw Error('Tailscale Serve nicht verfügbar. Bitte Tailscale aktualisieren und Berechtigungen prüfen.');}
  if(Object.values(cfg.AllowFunnel||{}).some(Boolean))throw Error('Funnel ist aktiv. Bitte ein Gerät ohne öffentliche Freigabe einsetzen.');
  const existing=cfg.Web?.[v.host+':443']?.Handlers?.['/']?.Proxy;
  if(existing===target||existing===target+'/')return v;
  if(cfg.TCP?.['443']||Object.keys(cfg.Web||{}).some(x=>x.endsWith(':443')))
    throw Error('Port 443 von Tailscale Serve wird bereits verwendet. Die vorhandene Konfiguration bleibt erhalten.');
  const status=cp.spawnSync(bin(),['serve','--bg','--https=443',target],{stdio:'inherit'}).status;
  if(status!==0)throw Error('VPN-Freigabe nicht eingerichtet. HTTPS in Tailscale aktivieren und erneut starten.');
  return v;
}
module.exports={info,activate};
