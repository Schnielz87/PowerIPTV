'use strict';
const $=q=>document.querySelector(q), all=q=>[...document.querySelectorAll(q)];
const root=$('#root'),dlg=$('#dialog');
const e=x=>String(x??'').replace(/[<>"'&]/g,k=>({'<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;','&':'&amp;'}[k]));
const ic=(k,n=18)=>`<svg aria-hidden="true" class="ico" width="${n}" height="${n}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round">${(icons[k]||icons.CircleHelp).map(([tag,attr])=>'<'+tag+' '+Object.entries(attr).map(([a,b])=>a+'="'+e(b)+'"').join(' ')+'/>').join('')}</svg>`;
const providers={dazn:['DAZN','<b>DA<br>ZN</b>','https://www.dazn.com/de-DE'],rtl:['RTL+','<b><i>R</i><i>T</i><i>L</i>+</b>','https://plus.rtl.de/'],sky:['Sky Go','<b>sky<em>go</em></b>','https://www.sky.de/hilfe/apps/bedienung/sky-go/sky-go-installieren'],netflix:['Netflix','<b>NETFLIX</b>','https://www.netflix.com/de/'],custom:['Eigene Quelle'],demo:['Testsignal']};
const nav=[['home','LayoutGrid','Übersicht'],['providers','Layers','Anbieter'],['channels','Radio','Sender'],['packages','ListVideo','Pakete'],['users','UsersRound','Zugänge'],['server','Server','Server']];
const known=new Map();let page=null,sort='new';
const remember=list=>{for(const d of list)known.set(d.id,d);return list;};
const jobKey=()=>{const b=new Uint8Array(18);crypto.getRandomValues(b);return btoa(String.fromCharCode(...b)).replace(/\+/g,'-').replace(/\//g,'_').replace(/=+$/,'');};
const logo='<div class="brand"><img alt="" src="/mark.svg"><span>StreamDock</span></div>';
const btn=(a,t,i,cls='',id='',tip='')=>`<button type="button" class="${cls}" data-a="${a}" data-id="${e(id)}" aria-label="${e(tip||t)}" title="${e(tip||t)}">${i?ic(i):''}${e(t)}</button>`;
const submit=t=>`<button class="primary" type="submit">${e(t)}${ic('ArrowRight')}</button>`;
const label=(s,html,small='')=>`<label class="field">${s}${html}${small?'<small>'+small+'</small>':''}</label>`;
const field=(s,name,value='',attr='',help='')=>label(s,`<input name="${name}" value="${e(value)}" ${attr}>`,help);
const pick=(s,name,items,v)=>label(s,`<select name="${name}">${items.map(([a,b])=>`<option value="${e(a)}" ${v==a?'selected':''}>${e(b)}</option>`).join('')}</select>`);
const note=s=>'<div class="notice">'+s+'</div>';
const status=(s,on)=>`<span class="status ${on?'ok':''}">${e(s)}</span>`;
const section=(s,action='')=>`<div class="split section"><h2>${s}</h2>${action}</div>`;
const tag=i=>`<div class="tagicon">${ic(i,20)}</div>`;
const fmt=v=>v.toLocaleString('de-DE',{maximumFractionDigits:2});
const wave=()=>`<svg class="wave" viewBox="0 0 590 220" preserveAspectRatio="none" aria-hidden="true"><defs><linearGradient id="t"><stop stop-color="#6b59fa" stop-opacity="0"/><stop offset=".47" stop-color="#9777ff"/><stop offset="1" stop-color="#47efec"/></linearGradient></defs>${Array.from({length:44},(_,i)=>`<path d="M-20 ${150+i*1.6} C180 ${221-i*2.7} 190 ${-57+i*6.6} 326 ${100+i*1.83} S476 ${-18+i*5} 620 ${22+i*1.7}" stroke="url(#t)" stroke-opacity="${.83-i*.012}" stroke-width="1.25" fill="none"/>`).join('')}</svg>`;
let state,view='home',current,filter='',query='',modalAction=null,pending=false,tt;
let setupCode=location.hash.slice(1);if(setupCode)history.replaceState(null,'','/');
function tell(s,bad=false){
  if(dlg.open){const line=$(bad?'dialog .error':'dialog .toast');if(line){line.textContent=s;line.scrollIntoView({block:'nearest'});return;}}
  const t=$('#toast');t.hidden=false;t.textContent=s;clearTimeout(tt);tt=setTimeout(()=>t.hidden=true,3700);
}
async function request(path,data){
  const res=await fetch('/api/'+path,data===undefined?{}:{method:'POST',headers:{'X-StreamDock':'1','Content-Type':'application/json'},body:JSON.stringify(data)});
  const x=await res.json();
  if(!res.ok){
    if(res.status===401&&path!=='login'){dlg.close();login(false);}
    throw Error(x.error||'Anfrage fehlgeschlagen.');
  }return x;
}
function login(first){
  state=null;root.innerHTML=`<div class="signin">${wave()}<form id="login" class="login gap">${logo}<div><h1>${first?'Verwaltung einrichten':'Willkommen zurück'}</h1><p>${first?'Lege ein Passwort für Deinen eigenen Server fest.':'Melde Dich an, um Deine Sender und Zugänge zu verwalten.'}</p></div>
  ${first?field('Einmaliger Startcode','code',setupCode,'type="password" autocomplete="off" required',setupCode?'Aus dem lokalen Start übernommen.':'Den Code findest Du im Serverfenster oder in start-code.txt.') :''}
  ${field('Admin-Passwort','password','','type="password" autocomplete="'+(first?'new':'current')+'-password" required minlength="12" maxlength="200"',first?'Mindestens 12 Zeichen. Kein Anbieterpasswort.':'')}
  ${first?field('Passwort bestätigen','again','','type="password" required autocomplete="new-password"'):''}<div class="error" role="alert"></div>${submit(first?'Verwaltung starten':'Anmelden')}</form></div>`;
  $('#login').onsubmit=async ev=>{ev.preventDefault();const f=ev.currentTarget,values=Object.fromEntries(new FormData(f));
    if(first&&values.password!==values.again){$('#login .error').textContent='Die Passwörter stimmen nicht überein.';return;}
    f.querySelector('button').disabled=true;
    try{state=await request('login',values);setupCode='';show('home');}catch(er){$('#login .error').textContent=er.message;f.querySelector('button').disabled=false;}
  };
}
function modal(title,content,handler=null){
  current=null;modalAction=handler;
  dlg.innerHTML=`<div class="split top"><h2>${e(title)}</h2>${btn('close','','X','flat','','Schließen')}</div><form class="gap" id="form">${content}<div class="error" role="alert"></div><div class="toast" role="status"></div></form>`;
  $('#form').onsubmit=async ev=>{
    ev.preventDefault();if(!modalAction||pending)return;
    const fd=new FormData(ev.currentTarget),b=Object.fromEntries(fd);
    b.ids=fd.getAll('ids').map(Number);b.pkgs=fd.getAll('pkgs').map(Number);
    const submitter=ev.submitter;if(submitter)submitter.disabled=true;pending=true;
    try{await modalAction(b);}catch(er){tell(er.message,true);}finally{pending=false;if(submitter)submitter.disabled=false;}
  };
  if(!dlg.open)dlg.showModal();dlg.scrollTop=0;
}
dlg.addEventListener('close',()=>{if(!dlg.open){dlg.innerHTML='';current=null;}});
dlg.addEventListener('cancel',ev=>{if(pending)ev.preventDefault();});
function tiles(){return '<div class="tiles">'+Object.keys(providers).slice(0,4).map(k=>{
  const count=state.channels.filter(c=>c.provider===k).length;
  return `<button type="button" class="tile" data-a="profile" data-id="${k}"><span class="mark ${k}">${providers[k][1]}</span><span class="split"><span class="truncate"><h3>${providers[k][0]}</h3><small>${count?count+' Sender':state.accounts[k]?'Profil angelegt':'Profil einrichten'}</small></span>${ic('ChevronRight',16)}</span></button>`;
}).join('')+'</div>';}
const newButton=()=>btn('new','Zugänge erstellen','Plus','primary');
const sourceButton=()=>btn('source','Quelle hinzufügen','Plus','primary');
function dashboard(){
  const active=state.counts.active,playing=state.counts.playing;remember(state.recent);
  return `<div class="hero">${wave()}<div class="split">${status('Server läuft',false)}${btn('nav','Serverdetails','ArrowUpRight','flat','server')}</div>
  <h2>${state.vpn?'Privater VPN-Zugang':'Lokaler Betrieb'}</h2><p>${state.vpn?'Zugriff über Tailscale Serve':'Nur auf diesem PC erreichbar'}</p>
  <div class="statgrid">${[[state.channels.length,'Sender'],[state.counts.total,'Zugänge gesamt'],[active,'Davon aktiv'],[playing,'Wiedergaben jetzt']].map(([n,s])=>`<div><strong>${n}</strong><small>${s}</small></div>`).join('')}</div></div>
  ${section('Meine Anbieter',btn('nav','Alle anzeigen','ArrowUpRight','link','providers'))}${tiles()}
  ${section('Zugänge',btn('nav','Verwalten','ArrowUpRight','link','users'))}
  <div class="stack">${state.recent.length?state.recent.map(deviceRow).join(''):`<div class="empty">${tag('KeyRound')}<div><h3>Noch keine Zugänge</h3><p>Starte mit den zwei Testsignalen oder füge eine eigene Quelle hinzu.</p></div><div class="row wrap">${btn('nav','Testsignale ansehen','CirclePlay','','channels')}${btn('source','Quelle hinzufügen','Plus')}</div></div>`}</div>`;
}
function deviceRow(d){
  const label=d.playing.length?'Abruf':d.active?'Aktiv':!d.enabled?'Gesperrt':'Abgelaufen';
  const pk=(d.pkgs||[]).map(id=>state.packages.find(p=>p.id===id)?.name).filter(Boolean);
  return `<div class="listrow">${tag(d.playing.length?'Activity':'KeyRound')}<div class="grow"><h3>${e(d.name)}</h3><small>${e(d.user)} · ${pk.length?e(pk.join(', '))+(d.ids.length?' + ':''):''}${d.ids.length||!pk.length?d.ids.length+' Sender':''}${d.until?' · bis '+new Date(d.until-1).toLocaleDateString('de-DE'):''}</small></div>${status(label,d.active)}<div class="actions">${btn('details','Daten','', 'smallbtn',d.id,'Zugangsdaten') }${btn('edit','','SlidersHorizontal','flat',d.id,'Zugang bearbeiten')}</div></div>`;
}
function channelRow(c){
  return `<div class="listrow">${tag('Radio')}<div class="grow"><h3>${e(c.name)}</h3><small>${e(c.group)} · ${e(providers[c.provider][0])}</small></div>${status(c.format==='ts'?'MPEG-TS':c.format==='demo'?'Demo':'HLS')}<div class="actions">${c.format==='demo'?btn('preview','','Play','flat',c.id,'Vorschau'):''}${btn('channel','','SquarePen','flat',c.id,'Sender bearbeiten')}</div></div>`;
}
async function loadUsers(more=false){
  const next=more&&page?page.page+1:0;
  const x=await request('devices',{q:query,filter,sort,page:next,size:50});
  remember(x.items);page={...x,items:more&&page?[...page.items,...x.items]:x.items};
  if(view!=='users'||!$('#items'))return;
  const shown=page.items.length;
  $('#count').textContent=page.total.toLocaleString('de-DE')+' Treffer';
  $('#items').innerHTML=shown?page.items.map(deviceRow).join('')+(page.total>shown?`<div class="listrow">${btn('more','Weitere anzeigen ('+(page.total-shown)+')','ChevronDown','link')}</div>`:''):`<div class="empty">${tag('Search')}<h3>${!state.counts.total?'Erstelle Deinen ersten Zugang':'Keine Treffer'}</h3></div>`;
}
function packagesPane(){
  return note('Ein Paket fasst Sender zusammen. Änderst Du ein Paket, gilt das sofort für alle Zugänge mit diesem Paket – unter derselben Listenadresse.')+
  '<div class="stack">'+(state.packages.length?state.packages.map(p=>`<div class="listrow">${tag('ListVideo')}<div class="grow"><h3>${e(p.name)}</h3><small>${p.ids.length} Sender</small></div><div class="actions">${btn('pkgusers','Zugänge','','smallbtn',p.id)}${btn('pkg','','SquarePen','flat',p.id,'Paket bearbeiten')}</div></div>`).join(''):`<div class="empty">${tag('ListVideo')}<div><h3>Noch keine Pakete</h3><p>Lege zum Beispiel „Testsignale“ an und weise es neuen Zugängen zu.</p></div></div>`)+'</div>';
}
function packageForm(p){
  const chosen=new Set(p?p.ids:[]);
  modal(p?'Paket bearbeiten':'Paket anlegen',field('Name','name',p?.name||'','required maxlength="60"')+
   `<div class="checks"><div class="split"><b>Sender im Paket</b>${btn('toggle','Alle umschalten','','link')}</div><div class="scroll">${state.channels.map(c=>`<label class="checkrow"><input type="checkbox" name="ids" value="${c.id}" ${chosen.has(c.id)?'checked':''}>${e(c.name)} <small>${e(c.group)}</small></label>`).join('')}</div></div>`+
   (p?`<div class="split wrap">${btn('pkgdel','Paket löschen','Trash2','danger',p.id)}</div>`:'')+submit(p?'Speichern':'Paket anlegen'),
   b=>save('package',{...b,action:p?'edit':'create',id:p?.id},'packages',p?'Paket gespeichert. Alle Zugänge mit diesem Paket sind aktualisiert.':'Paket angelegt.'));
}
function results(){
  if(!$('#items'))return;
  const users=view==='users';
  if(users)return loadUsers().catch(er=>tell(er.message,true));
  let items=(users?[...state.devices].reverse():state.channels).filter(d=>[d.name,d.group,d.user].join(' ').toLowerCase().includes(query.toLowerCase()));
  if(filter)items=items.filter(d=>users?(filter==='active'?d.active:filter==='playing'?d.playing.length:!d.active):d.provider===filter);
  $('#items').innerHTML=items.length?items.slice(0,rows).map(users?deviceRow:channelRow).join('')+(items.length>rows?`<div class="listrow">${btn('more','Weitere anzeigen ('+(items.length-rows)+')','ChevronDown','link')}</div>`:''):`<div class="empty">${tag('Search')}<h3>${users&&!state.devices.length?'Erstelle Deinen ersten Zugang':'Keine Treffer'}</h3></div>`;
}
let rows=60;
function listing(users){
  const options=users?[['','Alle Zugänge'],['active','Aktiv'],['playing','Aktuelle Abrufe'],['inactive','Gesperrt oder abgelaufen'],...state.packages.map(p=>['pkg:'+p.id,'Paket: '+p.name])]:[['','Alle Anbieter'],...Object.entries(providers).map(([k,p])=>[k,p[0]])];
  return `<div class="toolbar"><input id="query" aria-label="Suche" placeholder="${users?'Name oder Benutzer suchen':'Sender oder Gruppe suchen'}" value="${e(query)}"><select id="filter" aria-label="Filtern">${options.map(([k,a])=>`<option value="${e(k)}" ${k===filter?'selected':''}>${e(a)}</option>`).join('')}</select>${users?`<select id="sort" aria-label="Sortieren">${[['new','Neueste zuerst'],['old','Älteste zuerst'],['name','Name A–Z'],['until','Läuft bald ab']].map(([k,a])=>`<option value="${k}" ${k===sort?'selected':''}>${a}</option>`).join('')}</select>`:''}</div>${users?'<small id="count" aria-live="polite"></small>':''}<div class="stack" id="items"></div>`;
}
function serverPane(){
  return `<div class="panel gap"><div class="split"><h2>Verbindung</h2>${status(state.vpn?'VPN-Modus':'Lokal',state.vpn)}</div><code>${e(state.base)}</code>
  ${note(state.vpn?'Über Tailscale Serve gestartet. Prüfe die Wiedergabe auf dem zweiten Gerät mit aktivem VPN.':'Der Server ist nur auf diesem PC erreichbar. Für Dein Handy zuerst Tailscale auf beiden Geräten anmelden. Dann den lokalen Server beenden und „02-Start-VPN.cmd“ öffnen. Danach die neuen Links verwenden.')}
  <p><b>Zählweise:</b> „Wiedergaben jetzt“ zählt je Zugang, Sender und Gerät-Adresse einmal – Playlist-, Ton- und Segmentabrufe derselben Wiedergabe werden nicht doppelt gezählt. Zwei Geräte hinter demselben Router mit demselben Sender zählen dabei als eine Wiedergabe (gemessen, kein Schätzwert).</p>
  <p>${fmt(state.stats.rss)} MiB Prozessspeicher · ${fmt(state.stats.out/1e6)} MB Mediendaten seit Start · ${state.stats.hits} Medienanfragen</p></div>
  ${section('Bandbreite planen')}<div class="panel gap" id="calculator"><div class="twocol">${[['Zuschauer','n',15,1,10000],['Mbit/s je Stream','b',8,.1,1000],['Stunden pro Tag','hours',4,.1,24],['Reserve in %','buffer',30,0,500]].map(([s,k,v,min,max])=>field(s,k,v,`type="number" step="any" min="${min}" max="${max}" required`)).join('')}</div><div id="calc"></div><p>Schätzung ohne Video-Umwandlung. Pro Zuschauer ein Quellabruf. Die Datenmenge enthält keine Reserve und keinen Protokollaufwand.</p></div>
  ${section('Admin-Passwort ändern')}<form class="panel gap" id="pwform">${field('Bisheriges Passwort','old','','type="password" autocomplete="current-password" required')}${field('Neues Passwort','password','','type="password" autocomplete="new-password" required minlength="12" maxlength="200"','Mindestens 12 Zeichen. Alle anderen Anmeldungen werden beendet.')}${field('Neues Passwort bestätigen','again','','type="password" autocomplete="new-password" required')}<div class="error" role="alert"></div>${submit('Passwort ändern')}</form>`;
}
function calc(){
  const a=all('#calculator input');if(!a.every(x=>x.checkValidity())){$('#calc').textContent='Bitte Werte im gültigen Bereich angeben.';return;}
  const [n,b,h,r]=a.map(x=>+x.value),rate=n*b,peak=rate*(1+r/100),gb=rate*.45*h;
  $('#calc').innerHTML=`<div class="twocol resp"><div><div class="value">${fmt(peak)} Mbit/s</div><small>je Richtung, inklusive Reserve</small></div><div><div class="value">${fmt(gb*2)} GB</div><small>pro Tag für beide Richtungen</small></div></div><br>${note('Ohne Reserve je Richtung '+fmt(rate)+' Mbit/s und '+fmt(gb)+' GB am Tag.')}`;
}
function show(next=view,reset=true){
  if(reset){query='';filter='';rows=60;window.scrollTo(0,0);}
  view=next;
  const title=nav.find(x=>x[0]===view)[2],desc={packages:'Sender bündeln und Zugängen zuweisen.',home:'Dein Streaming-Server auf einen Blick.',providers:'Konten zuordnen und offizielle Angebote öffnen.',channels:'Testsignale und eigene, freigegebene Quellen.',users:'Persönliche M3U-Listen und Xtream-Zugänge.',server:'Verbindung, Auslastung und Kapazitätsplanung.'};
  root.innerHTML=`<aside class="sidebar">${logo}<div class="kicker">Verwaltung</div>${nav.map(([k,i,t])=>`<button data-a="nav" data-id="${k}" class="${view===k?'active':''}" aria-label="${t}">${ic(i,20)}<span>${t}</span></button>`).join('')}
  <div class="bottom"><div class="user"><div class="avatar">NL</div><div class="grow"><b>Niels</b><br><small>Administrator</small></div>${btn('logout','','LogOut','flat','','Abmelden')}</div></div></aside>
  <div class="content"><div class="page"><div class="split mobile">${logo}${btn('logout','','LogOut','flat','','Abmelden')}</div>
  <div class="head"><div><h1>${title}</h1><p>${desc[view]}</p></div>${['home','users'].includes(view)?newButton():view==='server'?btn('reload','Aktualisieren','RefreshCw'):view==='packages'?btn('pkg','Paket anlegen','Plus','primary'):sourceButton()}</div>
  ${view==='home'?dashboard():view==='server'?serverPane():view==='packages'?packagesPane():view==='providers'?tiles()+section('Quellen zuordnen')+note('Profile öffnen die offiziellen Anbieter. Ein Kontoname stellt keine Sender bereit. Importiere nur eigene oder für die Weitergabe freigegebene Medienquellen.')+section('Eigene Quellen')+'<div class="stack">'+state.channels.slice(0,5).map(channelRow).join('')+'</div>':listing(view==='users')}
  </div></div>`;
  if($('#query')){let wait;$('#query').oninput=ev=>{query=ev.target.value;clearTimeout(wait);wait=setTimeout(results,view==='users'?250:0);};$('#filter').onchange=ev=>{filter=ev.target.value;results();};if($('#sort'))$('#sort').onchange=ev=>{sort=ev.target.value;results();};results();}
  if($('#pwform'))$('#pwform').onsubmit=async ev=>{ev.preventDefault();const f=ev.currentTarget,v=Object.fromEntries(new FormData(f));
    if(v.password!==v.again){f.querySelector('.error').textContent='Die neuen Passwörter stimmen nicht überein.';return;}
    f.querySelector('button').disabled=true;try{await request('password',v);f.reset();f.querySelector('.error').textContent='';tell('Passwort geändert. Andere Anmeldungen wurden beendet.');}catch(er){f.querySelector('.error').textContent=er.message;}finally{f.querySelector('button').disabled=false;}};
  if($('#calculator')){$('#calculator').oninput=calc;calc();}
}
function profile(k){
  const [name,logo,url]=providers[k];
  modal(name,`<div class="mark ${k}">${logo}</div>
  <a class="btn" target="_blank" rel="noopener noreferrer" href="${url}">${ic('ExternalLink')} Offizielle Seite öffnen</a>
  ${field('Kontoname (optional)','label',state.accounts[k]||'','maxlength="100" placeholder="z. B. Sport-Abo"','Nur zur Zuordnung. Bitte kein Passwort eingeben.')}
  ${note('Die Anmeldung erfolgt beim Anbieter. StreamDock wandelt dieses Abo nicht in eine Senderliste um. Für die Wiedergabe brauchst Du eine separat freigegebene Quelle.')}
  ${btn('source','Freigegebene Quelle zuordnen','Plus','',k)}${submit('Profil speichern')}`,async b=>save('profile',{...b,provider:k},'providers','Profil gespeichert.'));
}
async function save(path,b,destination,message){
  state=await request(path,b);dlg.close();show(destination);tell(message);
}
function source(provider){
  modal('Quelle hinzufügen',`${pick('Zuordnung','provider',Object.entries(providers).filter(([k])=>k!=='demo').map(([k,p])=>[k,p[0]]),provider||'custom')}
  ${pick('Art der Quelle','mode',[['single','Einzelstream'],['file','M3U-Datei oder Text'],['url','M3U-Adresse'],['xtream','Xtream-Quelle (get.php)']],'single')}<div id="sourceFields" class="gap"></div>
  ${field('Gruppe','group','','placeholder="Eigene Sender" maxlength="60"')}${note('Nutze ausschließlich eigene oder für Deine Empfänger freigegebene Quellen. Unterstützt werden unverschlüsseltes HLS und MPEG-TS über öffentlich erreichbare HTTPS-Server.')}
  ${submit('Importieren')}`,async b=>{
    if(b.file?.size){if(b.file.size>3000000)throw Error('Datei zu groß.');b.text=await b.file.text();}
    delete b.file;state=await request('import',b);dlg.close();show('channels');tell(state.imported+' importiert, '+state.skipped+' übersprungen.');
  });
  const mode=$('dialog [name=mode]');
  function refresh(){
    const m=mode.value;
    $('#sourceFields').innerHTML=(m==='file'?label('M3U-Datei','<input type="file" name="file" accept=".m3u,.m3u8,.txt">')+label('Oder M3U-Text','<textarea name="text" placeholder="#EXTM3U"></textarea>'):field(m==='xtream'?'Basisadresse':'HTTPS-Adresse','url','','type="url" required placeholder="https://…" autocomplete="off"'))+
    (m==='single'?field('Sendername','name','','required maxlength="100"')+pick('Format','format',[['hls','HLS (.m3u8)'],['ts','MPEG-TS']],'hls'):m==='xtream'?note('Nur die Zugangsdaten einer freigegebenen Xtream-Quelle eingeben. Keine Streaming-Abo-Passwörter.')+field('Xtream-Benutzer','username','','required autocomplete="off"')+field('Xtream-Passwort','secret','','type="password" required autocomplete="off"'):'');
  }mode.onchange=refresh;refresh();
}
function formDevice(d){
  const first=!d,chosen=new Set(d?d.ids:state.packages.length?[]:[1,2]),pchosen=new Set(d?d.pkgs||[]:[]),job=jobKey();
  const date=d?.until?new Date(d.until-1):null;
  const day=date?new Date(+date-date.getTimezoneOffset()*60000).toISOString().slice(0,10):'';
  modal(first?'Zugänge erstellen':'Zugang bearbeiten',`${first?field('Anzahl','amount',1,'type="number" min="1" max="100" required','Bis zu 100 je Vorgang. Du kannst weitere Durchgänge starten.')+label('Namen oder gemeinsamer Titel (optional)','<textarea name="names" placeholder="Ein Name je Zeile oder z. B. Sportgruppe"></textarea>'):field('Anzeigename','name',d.name,'maxlength="60" required')}
    ${state.packages.length?`<div class="checks"><b>Pakete</b><div class="scroll">${state.packages.map(p=>`<label class="checkrow"><input type="checkbox" name="pkgs" value="${p.id}" ${pchosen.has(p.id)?'checked':''}>${e(p.name)} <small>${p.ids.length} Sender</small></label>`).join('')}</div></div>`:''}
    <div class="checks"><div class="split"><b>${state.packages.length?'Zusätzliche einzelne Sender':'Freigegebene Sender'}</b>${btn('toggle','Alle umschalten','','link')}</div><div class="scroll">${state.channels.map(c=>`<label class="checkrow"><input type="checkbox" name="ids" value="${c.id}" ${chosen.has(c.id)?'checked':''}>${e(c.name)} <small>${e(c.group)}</small></label>`).join('')}</div></div>
    <div class="twocol resp">${field('Gültig bis (optional)','expires',day,'type="date"','Bis zum Ende des gewählten Tages.') }${field('Parallele Abrufe','limit',d?.limit||2,'type="number" min="1" max="25" required','Pro Zugang. 18 Sekunden Nachlauf.')}</div>
    ${field('Tailscale-Konto (optional)','vpn',d?.vpn||'','type="email" placeholder="name@beispiel.de"','Leer lassen für Deine Geräte. Für weitere Personen einzeln zuordnen. Eine Einladung zum VPN erfolgt separat.')}
    ${first?note('Pro Zugang werden Benutzername, Passwort, M3U-Link und Xtream-Daten automatisch erzeugt.'):`<div class="split wrap">${btn('enable',d.enabled?'Sperren':'Freigeben','Lock','',d.id)}${btn('rotate-link','Neuer Listenlink','KeyRound','',d.id,'Nur die M3U-Adresse erneuern')}${btn('rotate','Alles erneuern','RefreshCw','',d.id,'Passwort und M3U-Adresse erneuern')}${btn('delete','Löschen','Trash2','danger',d.id)}</div>`}
    ${submit(first?'Zugänge generieren':'Speichern')}`,async b=>{
      if(b.expires){const until=new Date(b.expires+'T00:00:00');until.setDate(until.getDate()+1);b.until=until.getTime();}
      if(!first)return save('device',{...b,action:'edit',id:d.id},'users','Zugang aktualisiert.');
      state=await request('create',{...b,job});remember(state.created);show('users');
      if(state.created.length===1)await details(state.created[0].id);else finishBatch(state.created);
    });
}
function finishBatch(list){
  const ch=new Set(list.flatMap(d=>d.ids)),pk=new Set(list.flatMap(d=>d.pkgs||[]));
  modal(list.length+' Zugänge erstellt',note('Jede Person hat eigene Daten. Zugeordnet: '+[...pk].map(id=>state.packages.find(p=>p.id===id)?.name).filter(Boolean).map(e).join(', ')+(pk.size&&ch.size?' und ':'')+(ch.size?ch.size+' einzelne Sender':'')+'. Öffne jeweils „Daten“ für M3U, QR-Code, Zugangszettel und Xtream-Anmeldung.')+'<div class="stack">'+list.map(deviceRow).join('')+'</div>');
}
async function details(id){
  const x=await request('details',{id});
  const d=known.get(id)||remember([await request('device-get',{id})])[0];
  const out=(title,key,sensitive=false)=>label(title,`<div class="out"><input id="${key}" type="${sensitive?'password':'text'}" readonly value="${e(x[key])}">${sensitive?btn('eye','','Eye','',key,'Anzeigen oder verbergen'):''}${btn('copy','','Copy','',key,'Kopieren')}</div>`);
  const modules=x.qr.length;
  const path=x.qr.map((row,y)=>row.map((v,i)=>v?'M'+i+' '+y+'h1v1h-1z':'').join('')).join('');
  modal(d.name,`${!d.active?note('Dieser Zugang ist derzeit nicht aktiv.'):''}${!state.vpn?note('Lokaler Test. Die Adresse funktioniert nur auf diesem PC. Für das Handy im VPN-Modus starten und die neue Adresse verwenden.'):note('Nur im freigegebenen VPN nutzbar. Zugangsdaten vertraulich behandeln.')}
  <h3>Xtream Codes</h3>${out('Serveradresse','base') }${out('Benutzername','user')}${out('Passwort','pass',true)}
  <h3>M3U</h3>${out('Persönliche Listenadresse','url',true)}
  ${note('Die Adresse bleibt gleich und zeigt immer den aktuellen Stand. Eine gespeicherte M3U-<i>Datei</i> aktualisiert sich nicht selbst – entzogene Sender lassen sich aber auch daraus nicht mehr abspielen. Wer den Link kennt, kann ihn bis zur Erneuerung nutzen: bei Weitergabe „Neuer Listenlink“ wählen.')}
  <div class="row wrap"><a class="btn primary" href="${e(x.url)}" download="${x.user}.m3u">${ic('Download')} M3U speichern</a>${btn('copy','Zugangszettel kopieren','Copy','','all')}${btn('sheet','Zugangszettel speichern','Download','','all')}</div>
  <details><summary>QR-Code mit persönlichem M3U-Link anzeigen</summary><svg class="qr" viewBox="-4 -4 ${modules+8} ${modules+8}" shape-rendering="crispEdges"><path d="${path}"/></svg></details>
  <details><summary>${x.streams.length} einzelne Senderlinks</summary><div class="scroll">${x.streams.map(s=>`<div class="split checkrow"><span>${e(s.name)}</span>${btn('copy','Link','Copy','smallbtn','s'+s.id)}</div>`).join('')}</div></details>
  ${btn('edit','Zugang bearbeiten','SlidersHorizontal','',id)}`);
  current=x;
}
const sheet=x=>`StreamDock · Zugangszettel\n\nXtream Codes\nServer: ${x.base}\nBenutzername: ${x.user}\nPasswort: ${x.pass}\n\nM3U-Adresse (aktualisiert sich selbst):\n${x.url}\n\nVertraulich behandeln. Nicht weitergeben.\n`;
async function click(a,id){
  const d=known.get(id),c=state.channels.find(v=>v.id===Number(id)),p=state.packages.find(v=>v.id===Number(id));
  switch(a){
   case 'close':dlg.close();break;
   case 'nav':show(id);break;
   case 'logout':await request('logout',{});login(false);break;
   case 'reload':await boot();break;
   case 'new':formDevice();break;
   case 'source':source(id);break;
   case 'profile':profile(id);break;
   case 'preview':modal(c.name,`<video controls autoplay muted loop playsinline width="100%" src="/preview/${c.id}.mp4"></video><p>Lokale Vorschau des Testsignals. Für einen echten Streamingtest die M3U-Liste im Player öffnen.</p>`);break;
   case 'channel':modal('Sender bearbeiten',field('Titel','name',c.name,'required')+field('Gruppe','group',c.group,'required')+(c.format==='demo'?'':btn('remove','Sender entfernen','Trash2','danger',id))+submit('Speichern'),b=>save('channel',{...b,id:c.id,action:'edit'},'channels','Gespeichert.'));break;
   case 'remove':if(confirm('Sender aus allen Zugängen entfernen?'))await save('channel',{id:c.id,action:'delete'},'channels','Entfernt.');break;
   case 'edit':formDevice(d);break;
   case 'details':await details(id);break;
   case 'toggle':{const checks=all('dialog input[name=ids]'),on=checks.some(x=>!x.checked);checks.forEach(x=>x.checked=on);break;}
   case 'enable':case 'delete':case 'rotate':case 'rotate-link':{
     if(a!=='enable'&&!confirm(a==='delete'?'Zugang endgültig löschen?':a==='rotate'?'Passwort und Listenlink werden sofort ungültig. Fortfahren?':'Der bisherige M3U-Link wird sofort ungültig, das Xtream-Passwort bleibt. Fortfahren?'))return;
     const body={action:a,id,enabled:!d.enabled};
     if(a==='delete')known.delete(id);
     if(a.startsWith('rotate')){state=await request('device',body);show('users');await details(id);}else{known.delete(id);await save('device',body,'users','Zugang aktualisiert.');}break;
   }
   case 'eye':{const input=$('#'+id);input.type=input.type==='password'?'text':'password';break;}
   case 'copy':{
    const x=current;
    const value=id==='all'?sheet(x):id.startsWith('s')?x.streams.find(s=>'s'+s.id===id)?.url:x[id];
    try{await navigator.clipboard.writeText(value);tell('Kopiert.');}catch{tell('Kopieren nicht möglich. Feld markieren und manuell kopieren.',true);}break;
   }
   case 'more':if(view==='users')await loadUsers(true);else{rows+=60;results();}break;
   case 'pkg':packageForm(p);break;
   case 'pkgdel':if(confirm('Paket löschen? Zugänge ohne weitere Sender werden gesperrt, aber nicht gelöscht.'))await save('package',{action:'delete',id:p.id},'packages','Paket gelöscht.');break;
   case 'pkgusers':show('users');filter='pkg:'+p.id;$('#filter').value=filter;results();break;
   case 'sheet':{const x=current,url=URL.createObjectURL(new Blob([sheet(x)],{type:'text/plain;charset=utf-8'}));const l=document.createElement('a');l.href=url;l.download='Zugang-'+x.user+'.txt';l.click();setTimeout(()=>URL.revokeObjectURL(url),1000);tell('Zugangszettel gespeichert.');break;}
  }
}
document.addEventListener('click',ev=>{
  const b=ev.target.closest('button[data-a]');if(!b||pending)return;
  b.disabled=true;click(b.dataset.a,b.dataset.id).catch(err=>tell(err.message,true)).finally(()=>b.disabled=false);
});
async function boot(){
  const data=await request('state');
  if('setup' in data){login(data.setup);return;}
  state=data;show(view,false);
}
setInterval(async()=>{
  if(!state||dlg.open||document.hidden||!['home','users'].includes(view)||document.activeElement?.type==='text'||$('#query')===document.activeElement||$('#filter')===document.activeElement)return;
  const v=view,old=state;
  try{
    const data=await request('state');if(state!==old||v!==view||dlg.open)return;
    if('setup' in data)return login(data.setup);
    if(JSON.stringify([data.counts,data.recent])!==JSON.stringify([old.counts,old.recent])||data.channels.length!==old.channels.length){state=data;show(v,false);}
  }catch{tell('Verbindung zum Server unterbrochen.',true);}
},10000);
boot().catch(()=>{root.textContent='Server nicht erreichbar. Starte StreamDock und lade die Seite neu.';});
