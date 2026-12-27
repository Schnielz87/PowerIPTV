// Startseite wie Android: grosse Kacheln (Live TV, Filme, Serien), Weiterschauen, zuletzt gesehene Sender,
// kleine Kacheln fuer alle weiteren Bereiche, Benutzer-Maennchen zum schnellen Wechseln.
import { h, clear, dateDE, toast, storage } from '../util';
import { focusable, getFocus, setFocus } from '../focus';
import { app, go, choose, activateProfile, askPin, showServerMessage } from '../app';
import { profiles, parental } from '../store';
import { T, createSource } from '../sources';
import { usageInfo } from '../rules';
import { updates } from '../update';
import { topbar, iconButton, imgDiv, ICON, itemCard } from './common';
import { KEY } from '../keys';
import { plutoUrl, DAZN_DARTS } from '../pluto';

export default function home() {
  const accountLine = h('span.account-line');
  const userBtn = iconButton(ICON.user, app.profile ? app.profile.name : '', quickSwitch);
  const bar = topbar('', [
    iconButton(ICON.search, null, () => go('search')),
    iconButton(ICON.sync, null, refreshPlaylist),
    userBtn,
  ], { noBack: true });
  bar.insertBefore(accountLine, bar.querySelector('.spacer'));

  const big = h('div.big-tiles.wrap-row', null,
    bigTile('LIVE TV', 'Sender & TV-Guide', 'assets/live_tv_collage.webp', T.LIVE),
    bigTile('FILME', 'Filme & Neuheiten', 'assets/movies_collage.webp', T.MOVIE),
    bigTile('SERIEN', 'Serien & Staffeln', 'assets/series_collage.webp', T.SERIES),
  );
  const rows = h('div');
  const updateTile = smallTile(ICON.update, 'Update', () => go('update'));
  const msgTile = smallTile(ICON.update, '✉ Mitteilung vom Anbieter', () => { if (app.account && app.account.message) showServerMessage(app.account.message); });
  const tiles = h('div.small-tiles.wrap-row', null,
    smallTile(ICON.search, 'Suche', () => go('search')),
    smallTile(ICON.sync, 'Playlist aktualisieren', refreshPlaylist),
    smallTile(ICON.epg, 'TV-Guide (EPG)', () => go('epg')),
    smallTile(ICON.mediathek, 'Mediathek (ARD, ZDF …)', () => go('mediathek')),
    smallTile(ICON.ai, 'KI-Empfehlungen', () => go('ai')),
    smallTile(ICON.fav, 'Favoriten & Listen', () => go('favorites')),
    smallTile(ICON.user, 'Benutzer wechseln', () => go('profiles')),
    smallTile(ICON.settings, 'Einstellungen', openSettings),
    smallTile(ICON.epg, 'DAZN Darts (Pluto TV)', () => {
      toast('DAZN Darts wird geladen …');
      plutoUrl(DAZN_DARTS).then((url) => go('player', { item: { id: 'pluto:' + DAZN_DARTS.id, name: DAZN_DARTS.title, type: T.LIVE, url, mediathek: true } }))
        .catch(() => toast('Pluto TV ist gerade nicht erreichbar'));
    }),
    updateTile,
  );
  const body = h('div.home-body.scroll-y.grow', null, big, rows, h('div.section-title', null, 'Mehr'), tiles);
  const el = h('div.page', null, bar, body);

  function bigTile(title, sub, image, type) {
    const t = h('div.big-tile' + (type === T.LIVE ? '.autofocus' : ''), { style: { backgroundImage: `url("${image}")` } }, h('div.t', null, title), h('div.s', null, sub));
    return focusable(t, () => go('browse', { type }));
  }

  function renderRows() {
    clear(rows);
    const lib = app.library;
    if (!lib) return;
    const cont = lib.continueWatching().filter((x) => !parental.isItemBlocked(app.profile.id, x.item)).slice(0, 15);
    if (cont.length) {
      rows.appendChild(h('div.section-title', null, 'Weiterschauen', h('span.hint', null, '   Entfernen: OK halten oder rote Taste')));
      rows.appendChild(h('div.hrow.scroll-x', null, cont.map((e) => { const c = wideCard(e); c._remove = { item: e.item, kind: 'cont' }; c._onHold = () => removeMenu(c); return c; })));
    }
    // Zuletzt gesehen – getrennt nach Live TV, Filmen und Serien (wie am Handy)
    const recent = (type) => lib.history.filter((x) => x.item.type === type && !parental.isItemBlocked(app.profile.id, x.item)).slice(0, 15);
    const live = recent(T.LIVE);
    if (live.length) {
      rows.appendChild(h('div.section-title', null, 'Live TV – zuletzt gesehen'));
      rows.appendChild(h('div.hrow.scroll-x', null, live.map((e) => { const c = wideCard(e); c._remove = { item: e.item, kind: 'recent' }; c._onHold = () => removeMenu(c); return c; })));
    }
    [[T.MOVIE, 'Filme – zuletzt gesehen'], [T.SERIES, 'Serien – zuletzt gesehen']].forEach(([type, title]) => {
      const list = recent(type);
      if (!list.length) return;
      rows.appendChild(h('div.section-title', null, title));
      rows.appendChild(h('div.hrow.scroll-x', null, list.map((e) => {
        const card = itemCard(e.item, () => go('detail', { item: e.item }),
          { progress: e.duration > 0 && e.item.type === T.MOVIE ? Math.min(1, e.position / e.duration) : null });
        card.setAttribute('data-fk', 'r|' + type + '|' + (e.item.key || e.item.id || e.item.name));
        card._remove = { item: e.item, kind: 'recent' };
        card._onHold = () => removeMenu(card);
        return card;
      })));
    });
  }

  function wideCard(e) {
    const img = imgDiv('img', e.episode && e.episode.image ? e.episode.image : e.item.logo);
    if (e.item.type === T.LIVE) img.style.backgroundSize = 'contain';
    if (e.duration > 0 && e.item.type !== T.LIVE) img.appendChild(h('div.bar', { style: { width: Math.round(Math.min(1, e.position / e.duration) * 100) + '%' } }));
    const title = e.episode ? `${e.item.name} · S${e.episode.season} E${e.episode.episodeNum}` : e.item.name;
    return focusable(h('div.wide-card', { 'data-fk': 'w|' + e.item.type + '|' + (e.item.key || e.item.id || e.item.name) }, img, h('div.n.ellipsis', null, title)), () => {
      if (e.item.type === T.LIVE) go('player', { item: e.item });
      else if (e.episode) go('player', { item: e.item, episode: e.episode, startAt: e.position });
      else go('player', { item: e.item, startAt: e.position });
    });
  }

  function refreshAccount() {
    const a = app.account;
    if (!a) { accountLine.textContent = ''; if (msgTile.parentNode) msgTile.parentNode.removeChild(msgTile); return; }
    const parts = [];
    if (a.expiresAt) parts.push('Gültig bis ' + dateDE(a.expiresAt));
    if (a.maxConnections) parts.push(`${a.maxConnections} ${a.maxConnections === '1' ? 'Verbindung' : 'Verbindungen'}`);
    accountLine.textContent = parts.join(' · ');
    // Kachel nur im DOM, wenn es eine Mitteilung gibt (versteckte Elemente koennten sonst Fokus bekommen)
    if (a.message && !msgTile.parentNode) tiles.insertBefore(msgTile, tiles.firstChild);
    if (!a.message && msgTile.parentNode) msgTile.parentNode.removeChild(msgTile);
  }

  function refreshUpdate() {
    const av = updates.available;
    updateTile.querySelector('.l').textContent = updates.installed ? 'Update bereit' : av ? 'Update verfügbar!' : 'Update';
    updateTile.classList.toggle('highlight', !!av);
  }

  /**
   * Belegung je Zugang: fragt den Anbieter, wie viele Verbindungen gerade offen sind (nur Xtream).
   * Solange die Liste offen ist, alle 5 Sekunden neu; der alte Stand bleibt bis zur Antwort stehen.
   */
  function usageLine(p) {
    if (p.type !== 'XTREAM') return null;
    const line = h('div.usage.checking', null, 'prüfe Belegung …');
    const src = createSource(p);
    let busy = false;
    const show = (acc) => {
      const u = usageInfo(acc);
      line.className = 'usage ' + u.cls;
      line.textContent = u.text;
    };
    const ask = () => {
      if (busy) return;
      busy = true;
      let answered = false;
      const answer = (acc) => { if (answered) return; answered = true; busy = false; show(acc); };
      setTimeout(() => answer(null), 8000);
      Promise.resolve(src.accountInfo()).then(answer, () => answer(null));
    };
    // Liste geschlossen -> aufhoeren
    const timer = setInterval(() => { if (document.body.contains(line)) ask(); else clearInterval(timer); }, 5000);
    ask();
    return line;
  }

  function quickSwitch() {
    const all = profiles.list();
    choose('Benutzer wechseln', all.map((p) => ({
      label: p.name, active: app.profile && app.profile.id === p.id, sub: usageLine(p),
      onSelect: () => {
        if (app.profile && app.profile.id === p.id) return;
        activateProfile(p);
        parental.unlocked = false;
        go('home', {}, { replace: true });
        toast(`Benutzer: ${p.name}`);
      },
    })).concat([{ label: '＋ Zugang hinzufügen', onSelect: () => go('profileEdit', {}) }]));
  }

  /** Rote Taste oder OK lange halten auf einer Karte: einzeln aus "Weiterschauen" bzw. "Zuletzt gesehen" entfernen. */
  function onKey(code) {
    const f = getFocus();
    if (code !== KEY.RED || !f || !f._remove || !app.library) return false;
    removeMenu(f);
    return true;
  }
  function removeMenu(f) {
    if (!f || !f._remove || !app.library) return;
    const { item, kind } = f._remove;
    const lib = app.library;
    choose(item.name, [
      kind === 'cont'
        ? { label: 'Aus „Weiterschauen“ entfernen', onSelect: () => { lib.removeContinue(item); renderRows(); toast('Aus „Weiterschauen“ entfernt'); } }
        : { label: 'Aus „Zuletzt gesehen“ entfernen', onSelect: () => { lib.removeHistory(item); renderRows(); toast('Aus „Zuletzt gesehen“ entfernt'); } },
      { label: lib.isFavorite(item) ? 'Aus Favoriten entfernen' : 'Zu Favoriten hinzufügen', onSelect: () => { lib.toggleFavorite(item); toast(lib.isFavorite(item) ? 'Zu Favoriten hinzugefügt' : 'Aus Favoriten entfernt'); } },
    ]);
  }

  return {
    el,
    onKey,
    refresh() { refreshAccount(); },
    onShow() {
      userBtn.querySelector('span:last-child').textContent = app.profile ? app.profile.name : '';
      // Zuletzt gewaehlte Karte merken: die Reihen werden neu gebaut -> danach dieselbe Karte wieder anwaehlen
      const prev = getFocus();
      const fk = prev && rows.contains(prev) ? prev.getAttribute('data-fk') : null;
      renderRows();
      if (fk) {
        const again = Array.prototype.find.call(rows.querySelectorAll('[data-fk]'), (x) => x.getAttribute('data-fk') === fk);
        if (again) setFocus(again);
        else { const first = rows.querySelector('.focusable'); setFocus(first || big.querySelector('.focusable')); }
      }
      refreshAccount();
      refreshUpdate();
      autoRefreshPlaylist();
      updates.autoCheck().then(refreshUpdate);
    },
  };
}

function smallTile(icon, label, onEnter) {
  return focusable(h('div.small-tile', null, h('div.ico', null, icon), h('div.l', null, label)), onEnter);
}

export function openSettings() {
  if (parental.settingsNeedPin()) askPin(() => go('settings'));
  else go('settings');
}

function refreshPlaylist() {
  if (!app.source) return;
  app.source.clearCache();
  storage.set('playlist.refreshed', Date.now());
  toast('Playlist wird neu geladen …');
  ['LIVE', 'MOVIE', 'SERIES'].forEach((t) => app.source.categories(t).catch(() => {}));
  app.source.items(T.LIVE).then((l) => toast(`Playlist aktualisiert · ${l.length} Sender`)).catch((e) => toast('Aktualisieren fehlgeschlagen: ' + e.message));
}

/** Wie Android: Playlist alle 24 Stunden automatisch frisch laden. */
function autoRefreshPlaylist() {
  const last = storage.get('playlist.refreshed', 0);
  if (Date.now() - last > 24 * 3600000) {
    storage.set('playlist.refreshed', Date.now());
    if (last && app.source) app.source.clearCache();
  }
}
