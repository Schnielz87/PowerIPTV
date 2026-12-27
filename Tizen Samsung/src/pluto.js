// Kostenlose Sender von Pluto TV (ohne Anmeldung): Sitzung holen und daraus die HLS-Adresse bauen.
// Keine offizielle Schnittstelle fuer fremde Apps – Pluto kann sie jederzeit aendern.
export const DAZN_DARTS = { id: '64b67f0424ade50008a3be17', title: 'DAZN Darts (Pluto TV)' };

function uuid() {
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0;
    return (c === 'x' ? r : (r & 3) | 8).toString(16);
  });
}

const clientId = uuid();

export function plutoUrl(ch) {
  const q = {
    appName: 'web', appVersion: '9.10.0', deviceVersion: '120.0.0', deviceModel: 'web', deviceMake: 'chrome',
    deviceType: 'web', clientID: clientId, clientModelNumber: '1.0.0', serverSideAds: 'false', channelID: ch.id,
  };
  const qs = Object.keys(q).map((k) => k + '=' + encodeURIComponent(q[k])).join('&');
  return fetch('https://boot.pluto.tv/v4/start?' + qs).then((r) => {
    if (!r.ok) throw new Error('HTTP ' + r.status);
    return r.json();
  }).then((j) => {
    const stitcher = (j.servers && j.servers.stitcher) || 'https://cfd-v4-service-channel-stitcher-use1-1.prd.pluto.tv';
    if (!j.stitcherParams || !j.sessionToken) throw new Error('keine Sitzung');
    return `${stitcher}/v2/stitch/hls/channel/${ch.id}/master.m3u8?${j.stitcherParams}&jwt=${j.sessionToken}&masterJWTPassthrough=true`;
  });
}
