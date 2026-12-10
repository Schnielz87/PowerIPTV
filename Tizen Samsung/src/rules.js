// Regeln – uebertragen aus der Android-App (CategoryRules.kt, ContentFilter.kt, ParentalControl.kt, XtreamSource.kt).

export const CAT_FAV = '__fav__';
export const CAT_RECENT = '__recent__';
export const CAT_ALL = '__all__';

const langRegex = /^\W*([A-Za-z]{2,4})\s*[|:\-–]/;

/** Sprach-/Laender-Praefix einer Kategorie, z.B. "EN | MOVIES LATEST" -> "EN". */
export function categoryLanguage(name) {
  const m = langRegex.exec(name || '');
  return m ? m[1].toUpperCase() : null;
}

/** Name ohne Sprach-Praefix. */
export function stripLanguage(name) {
  const m = langRegex.exec(name || '');
  if (!m) return name;
  return name.substring(m.index + m[0].length).trim().replace(/^[|:\-–\s]+/, '').trim();
}

/** Alle Praefixe, die mindestens zweimal vorkommen (sonst kein Sprachschema). */
export function detectLanguages(categories) {
  const counts = {};
  for (const c of categories) {
    const l = categoryLanguage(c.name);
    if (l) counts[l] = (counts[l] || 0) + 1;
  }
  return Object.keys(counts).filter((k) => counts[k] >= 2).sort((a, b) => counts[b] - counts[a]);
}

/** Alle Woerter der Suche muessen im Namen vorkommen. */
export function matchesQuery(name, q) {
  const words = (q || '').trim().toLowerCase().split(/\s+/).filter(Boolean);
  if (!words.length) return true;
  const n = (name || '').toLowerCase();
  return words.every((w) => n.indexOf(w) >= 0);
}

const adultRegex = /(xxx|adult|erotic|erotik|porn|\b18\s*\+|\+\s*18\b|for adults|nur für erwachsene)/i;
export const isAdult = (name) => adultRegex.test(name || '');

const yearRegex = /\b(19[3-9]\d|20[0-4]\d)\b/;
/** Jahr aus Datum/Jahr-Feld oder aus dem Titel, z.B. "Film (2019)". */
export function yearOf(field, name) {
  const a = field && yearRegex.exec(field);
  if (a) return +a[1];
  const b = name && /\((19[3-9]\d|20[0-4]\d)\)/.exec(name);
  return b ? +b[1] : null;
}

export const SORTS = [
  ['DEFAULT', 'Standard'], ['NAME_ASC', 'A – Z'], ['NAME_DESC', 'Z – A'],
  ['NEWEST', 'Neu hinzugefügt'], ['RATING', 'Beste Bewertung'], ['YEAR_DESC', 'Neueste Jahre'],
];

export function applySort(list, sort) {
  const l = list.slice();
  switch (sort) {
    case 'NAME_ASC': return l.sort((a, b) => a.name.localeCompare(b.name));
    case 'NAME_DESC': return l.sort((a, b) => b.name.localeCompare(a.name));
    case 'NEWEST': return l.sort((a, b) => (b.added || 0) - (a.added || 0));
    case 'RATING': return l.sort((a, b) => (b.rating || 0) - (a.rating || 0));
    case 'YEAR_DESC': return l.sort((a, b) => (b.year || 0) - (a.year || 0));
    default: return l;
  }
}

/** Serien-Komfort (wie Android EpisodeFlow). */
export const EPISODE = {
  NEXT_BEFORE_END: 30000, // ohne gelernten Abspann: Countdown in den letzten 30 s
  NEXT_COUNTDOWN: 30000,  // mit gelerntem Abspann: 30 s ab Abspann-Beginn, dann naechste Folge
  OUTRO_MIN: 15000, OUTRO_MAX: 360000,
  INTRO_SHOW_MS: 7000,
  INTRO_SKIP: 85000,
  INTRO_WINDOW_START: 5000,
  LEARN_WITHIN: 600000, LEARN_MIN: 20000, LEARN_MAX: 300000,
};

/** FSK aus Anbieter-Angaben ("16", "FSK 12", "PG-13", "R" ...). */
export function fskOf(age) {
  const a = (age || '').trim().toUpperCase();
  if (!a) return null;
  const m = /\b(0|6|12|16|18)\b/.exec(a);
  if (m) return +m[1];
  const us = { G: 0, PG: 6, 'PG-13': 12, R: 16, 'NC-17': 18 };
  return us[a] != null ? us[a] : null;
}

// ---------- Abgebrochene Streams (wie Android/Windows/iOS) ----------
const QUALITY_TAG = /(\b|_)(f?hd|uhd|4k|8k|hevc|h\.?265|1080[pi]?|720p|2160p|50fps)(\b|_)|[\s*+]*\b(raw|backup)\b/gi;

/** Sendername ohne Qualitaets-/Backup-Zusatz ("Sky Sport 1 HD" und "Sky Sport 1 RAW" -> gleich). */
export function baseName(name) {
  return String(name || '').replace(QUALITY_TAG, ' ').toLowerCase().replace(/[^a-z0-9äöüßéèàçñ]+/g, ' ').trim();
}

/** Xtream-Live-Adresse im jeweils anderen Format (.ts <-> .m3u8), sonst null. */
export function altFormatUrl(url) {
  const m = /(\/live\/[^/]+\/[^/]+\/[^/.?]+)\.(ts|m3u8)(\?.*)?$/i.exec(url || '');
  if (!m) return null;
  return url.slice(0, m.index) + m[1] + '.' + (m[2].toLowerCase() === 'ts' ? 'm3u8' : 'ts') + (m[3] || '');
}

/** Hinweis, wenn der Zugang keine freie Verbindung hat (Xtream active_cons >= max_connections), sonst null. */
export function connectionsFullText(acc) {
  const max = parseInt(acc && acc.maxConnections, 10);
  const active = parseInt(acc && acc.activeConnections, 10);
  if (!(max > 0) || isNaN(active) || active < max) return null;
  return `Zugang wird gerade woanders genutzt (${active}/${max} Verbindungen belegt) – dort beenden oder kurz warten. Am Server liegt es nicht.`;
}

/** Belegung eines Zugangs fuer die Benutzer-Liste: { cls: 'free'|'partial'|'full'|'unknown', text }. */
export function usageInfo(acc) {
  const max = parseInt(acc && acc.maxConnections, 10);
  const active = parseInt(acc && acc.activeConnections, 10);
  if (!acc || isNaN(active)) return { cls: 'unknown', text: 'Belegung unbekannt' };
  if (active <= 0) return { cls: 'free', text: 'frei' };
  if (!(max > 0)) return { cls: 'partial', text: `${active} in Benutzung` };
  if (active >= max) return { cls: 'full', text: `in Benutzung (${active} von ${max})` };
  return { cls: 'partial', text: `${active} von ${max} belegt – noch frei` };
}

/**
 * Serie unabhaengig vom Zugang erkennen (wie Android SeriesIdentity): "Dexter: Wiedererwachen # DE" und
 * "DE: Dexter: Wiedererwachen (2025)" ergeben denselben Schluessel; das Jahr trennt gleichnamige Serien.
 */
export function seriesNameKey(name) {
  let n = String(name || '');
  for (let i = 0; i < 2; i++) n = n.replace(/^\s*(\[[A-Za-z]{2,3}\]\*?|[A-Z]{2,3}\s*\*?\s*[:|\-–])\s*/, '');
  n = n.replace(/\s*#.*$/, '').replace(/\((19|20)\d{2}\)/g, ' ')
    .replace(/\b(hd|fhd|uhd|4k|sd|ger|german|deutsch|multi|dubbed|subbed|omu)\b/gi, ' ');
  n = n.toLowerCase().replace(/[^0-9a-zà-ÿäöüß]+/g, ' ').trim();
  return n.length >= 2 ? 'N:' + n : null;
}

export function seriesYear(item) {
  const y = +(item && item.year);
  if (y >= 1900 && y <= 2100) return y;
  const m = /\((19|20)\d{2}\)/.exec((item && item.name) || '');
  return m ? +m[0].slice(1, 5) : null;
}

export function sameYear(a, b) { return a == null || b == null || +a === +b; }
