const fs = require('fs');
const { Document, Packer, Paragraph, TextRun, HeadingLevel, Table, TableRow, TableCell, WidthType, ShadingType,
  AlignmentType, LevelFormat, TableOfContents, PageBreak, Footer, PageNumber, BorderStyle } = require('docx');

const CYAN = '1E88B8';
const p = (text, opts = {}) => new Paragraph({ spacing: { after: 120 }, ...opts, children: Array.isArray(text) ? text : [new TextRun(text)] });
const b = (t) => new TextRun({ text: t, bold: true });
const t = (s) => new TextRun(s);
const h1 = (s) => new Paragraph({ heading: HeadingLevel.HEADING_1, spacing: { before: 360, after: 160 }, children: [new TextRun(s)] });
const h2 = (s) => new Paragraph({ heading: HeadingLevel.HEADING_2, spacing: { before: 240, after: 120 }, children: [new TextRun(s)] });
const bullet = (runs) => new Paragraph({ numbering: { reference: 'bul', level: 0 }, spacing: { after: 60 }, children: Array.isArray(runs) ? runs : [t(runs)] });
const step = (runs, ref = 'num') => new Paragraph({ numbering: { reference: ref, level: 0 }, spacing: { after: 60 }, children: Array.isArray(runs) ? runs : [t(runs)] });
const tip = (s) => new Paragraph({
  spacing: { before: 80, after: 160 }, indent: { left: 240 },
  border: { left: { style: BorderStyle.SINGLE, size: 18, color: CYAN, space: 8 } },
  children: [new TextRun({ text: 'Tipp: ', bold: true, color: CYAN }), t(s)],
});

const W = 9026; // A4 Textbreite bei 2,54 cm Raendern
function table(headers, rows, widths) {
  const cell = (txt, head) => new TableCell({
    width: { size: 0, type: WidthType.DXA },
    shading: head ? { type: ShadingType.CLEAR, fill: '1E3A5F', color: 'auto' } : undefined,
    margins: { top: 60, bottom: 60, left: 100, right: 100 },
    children: [new Paragraph({ children: [new TextRun({ text: txt, bold: head, color: head ? 'FFFFFF' : undefined, size: 20 })] })],
  });
  const mk = (cells, head) => new TableRow({ tableHeader: head, children: cells.map((c, i) => { const x = cell(c, head); x.options; return new TableCell({
    width: { size: widths[i], type: WidthType.DXA },
    shading: head ? { type: ShadingType.CLEAR, fill: '1E3A5F', color: 'auto' } : (rowsIndex(cells) % 2 ? { type: ShadingType.CLEAR, fill: 'EEF5FA', color: 'auto' } : undefined),
    margins: { top: 60, bottom: 60, left: 100, right: 100 },
    children: [new Paragraph({ children: [new TextRun({ text: c, bold: head || i === 0, color: head ? 'FFFFFF' : undefined, size: 20 })] })],
  }); }) });
  let idx = 0; const rowsIndex = () => idx;
  const trs = [mk(headers, true)];
  rows.forEach((r, i) => { idx = i; trs.push(mk(r, false)); });
  return new Table({ width: { size: W, type: WidthType.DXA }, columnWidths: widths, rows: trs });
}

const c = [];
// Titelseite
c.push(new Paragraph({ spacing: { before: 2400, after: 200 }, alignment: AlignmentType.CENTER, children: [new TextRun({ text: 'PowerIPTV', bold: true, size: 64, color: '1E3A5F' })] }));
c.push(new Paragraph({ alignment: AlignmentType.CENTER, spacing: { after: 600 }, children: [new TextRun({ text: 'Bedienungsanleitung', size: 40, color: CYAN })] }));
c.push(new Paragraph({ alignment: AlignmentType.CENTER, children: [t('Für Handy, Tablet, Fire TV und Android TV')] }));
c.push(new Paragraph({ alignment: AlignmentType.CENTER, spacing: { before: 120 }, children: [new TextRun({ text: 'Stand: Version 1.1.268 · Dezember 2026', color: '666666' })] }));
c.push(new Paragraph({ children: [new PageBreak()] }));
c.push(new Paragraph({ heading: HeadingLevel.HEADING_1, children: [t('Inhalt')] }));
c.push(new TableOfContents('Inhalt', { hyperlink: true, headingStyleRange: '1-2' }));
c.push(new Paragraph({ children: [new PageBreak()] }));

// 1
c.push(h1('1. Was die App kann'));
c.push(p('PowerIPTV ist ein IPTV-Player für Live-TV, Filme und Serien deines Anbieters (Xtream Codes oder M3U). Eine einzige App-Datei läuft auf Handy, Tablet, Fire TV und Android TV und passt die Oberfläche automatisch an. Zusätzlich gibt es eine eigene Version für Windows-PCs (Kapitel 14) und für Samsung Smart TVs ab 2018 (Kapitel 15) sowie für iPhone & iPad (Kapitel 17).'));
table; c.push(table(['Bereich', 'Funktionen'], [
  ['Anmeldung', 'Xtream Codes, M3U-Link oder M3U-Datei; mehrere Profile'],
  ['Live-TV', 'Senderliste im Bild, letzter Sender, Timeshift (Pause), Aufnahmen, Catch-up, Multi-View'],
  ['Filme & Serien', 'Weiterschauen ab Stopp, nächste Folge automatisch, Intro überspringen, FSK, Vorschaubilder beim Spulen'],
  ['Programmführer', 'EPG-Zeitraster, Jetzt/Danach im Player, Erinnerungen, Aufnahme planen'],
  ['Player', 'Audiospur, Untertitel (inkl. Größe), Bildformat, Geschwindigkeit, Sleep-Timer, VLC-Kompatibilitätsmodus'],
  ['Organisation', 'Favoriten, eigene Listen, Zuletzt gesehen, Kategorien anheften/ausblenden, Suche, Filter'],
  ['Weitere', 'Offline-Downloads, VPN mit Kill-Switch, Kindersicherung, KI-Empfehlungen, Google Cast/Smart View, Backup'],
], [2400, 6626]));

// 2
c.push(h1('2. Installation & Updates'));
c.push(p('Alle Dateien liegen im Release bereit. Der Quellcode ist auf GitHub nach Geräten getrennt: Ordner „Android“, „iOS“, „Tizen Samsung“, „Windows“, „Fire TV Vega“ (neue Amazon-Sticks mit Vega OS) und „Enigma IPK“ (Enigma2-Receiver).'));
c.push(h2('Handy und Tablet'));
c.push(step('Auf GitHub unter „Releases“ die neueste Version öffnen.', 'n1'));
c.push(step('Die APK-Datei herunterladen und antippen.', 'n1'));
c.push(step('Falls gefragt: „Installation aus unbekannten Quellen“ für den Browser erlauben.', 'n1'));
c.push(h2('Fire TV / Android TV'));
c.push(tip('Gilt für alle Fire TV mit Fire OS (Android): Fire TV Stick (Lite/3. Gen.), Fire TV Stick 4K, 4K Max, 4K Plus, Fire TV Cube. Die NEUEN Sticks mit Vega OS (Fire TV Stick 4K Select, Fire TV Stick HD 2026, Fire TV Stick 4K 2026) können keine APK installieren – dafür gibt es die eigene Fire-TV-Vega-Version (Kapitel 18). Welcher Stick? Einstellungen → Mein Fire TV → Info.'));
c.push(step('App „Downloader“ aus dem Amazon App Store installieren.', 'n2'));
c.push(step('Einstellungen → Mein Fire TV → Entwickleroptionen → „Apps unbekannter Herkunft“ für Downloader aktivieren.', 'n2'));
c.push(step('In Downloader den Code 1665340 eingeben (oder den Link github.com/Schnielz87/PowerIPTV/releases/latest/download/PowerIPTV.apk), laden und installieren. Der Code führt immer zur neuesten Version.', 'n2'));
c.push(tip('Updates werden einfach über die vorhandene App installiert – Profile und Einstellungen bleiben erhalten.'));
c.push(h2('Updates direkt in der App'));
c.push(p('PowerIPTV prüft alle 24 Stunden selbst bei GitHub, ob es eine neue Version gibt (ohne Play Store, ohne GitHub-Konto). Gibt es eine, erscheint ein Hinweis auf der Startseite und die Kachel „Update verfügbar!“.'));
c.push(step('Kachel „Update“ (unten neben „Einstellungen“) antippen – PowerIPTV sucht sofort nach der neuesten Version, lädt sie herunter und startet die Installation automatisch.', 'n5'));
c.push(step('Beim ersten Mal fragt Android, ob PowerIPTV Apps installieren darf → erlauben, zurück und erneut antippen.', 'n5'));
c.push(step('Den Android-Installer mit „Aktualisieren“ bestätigen – Zugänge, Favoriten und Einstellungen bleiben erhalten.', 'n5'));
c.push(p('Unter „Update“ lässt sich die automatische Prüfung abschalten und jederzeit manuell „Nach Updates suchen“. Unter Windows lädt PowerIPTV das neue Setup, schließt sich kurz und der Installer aktualisiert die App.'));
c.push(p('Playlist und TV-Guide werden ebenfalls automatisch alle 24 Stunden aktualisiert – auch wenn die App länger geöffnet bleibt. Sofort geht es über die zwei Pfeile oben.'));
c.push(tip('Uhrzeit: Auf der Startseite steht oben neben dem PowerIPTV-Logo die aktuelle Uhrzeit mit Wochentag und Datum (Handy, Fire TV, Samsung, iPhone; unter Windows in der linken Leiste unter dem Logo).'));
c.push(tip('PowerIPTV Link (an anderes Gerät senden): Im Player oben rechts das runde blaue Abzeichen mit „P“ und „LINK“ (Samsung: Knopf „PowerIPTV Link“). Es öffnet die Liste der PowerIPTV-Geräte im selben Netz; das „i“ oben im Fenster erklärt kurz die Funktion. Gerät antippen bzw. mit OK wählen – der Film läuft dort an derselben Stelle weiter.'));
c.push(tip('Anzahl je Kategorie (alle Geräte, auch Windows): In der Kategorie-Liste links steht hinter jeder Kategorie, wie viele Titel bzw. Sender sie enthält – auch bei „Alle“, „Favoriten“ und „Zuletzt gesehen“, egal welche Sprache oben gewählt ist. Beim ersten Öffnen zählt PowerIPTV einmal sparsam beim Anbieter (dauert je nach Liste einige Sekunden) und merkt sich die Zahlen bis zur nächsten Playlist-Aktualisierung – danach sind sie sofort da.'));
c.push(tip('Fernbedienung in Live TV, Filme und Serien: Beim Öffnen steht die Auswahl gleich auf der ersten (bzw. zuletzt gewählten) Kategorie – nicht oben auf dem Zurück-Pfeil. Öffnest du eine Serie, steht sie auf der zuletzt gesehenen Folge (sonst auf Folge 1); die Staffel ist schon passend gewählt.'));
c.push(tip('Einzelne Titel aus „Weiterschauen“ und „Zuletzt gesehen“ entfernen: Handy/Tablet lange drücken; Fire TV/Android TV OK halten oder Menü-Taste ☰; Samsung-TV OK halten oder rote Taste; Windows Rechtsklick bzw. ⋮; iPhone lange drücken. Im Menü „Entfernen“ wählen.'));
c.push(tip('Auswahl bleibt erhalten (Fernbedienung): Gehst du in einen Film, eine Serie, eine Kategorie oder eine Liste hinein und kommst mit Zurück wieder heraus, steht die Auswahl wieder auf derselben Kachel bzw. Zeile – in Filmen, Serien, Live TV, Kategorien, Suche, Favoriten, „Zuletzt gesehen“ und bei den Folgen einer Serie.'));
c.push(tip('Startseite am Fernseher: Am linken Rand einer Kachelzeile nach links drücken springt ans rechte Ende derselben Zeile (z. B. von „Suche“ auf „TV-Guide“), am rechten Rand nach rechts wieder an den Anfang. Kommst du von einer Seite zurück, steht die Auswahl wieder auf der zuletzt gewählten Kachel – die Startseite springt nicht mehr nach oben zu Live TV.'));
c.push(tip('Symbole in einer Zeile am Fernseher (QR-Code, Bearbeiten und Löschen bei den Zugängen, Herz in der Senderliste): Zeile anwählen → Pfeil rechts springt auf die Symbole, Pfeil links zurück auf die Zeile.'));
c.push(tip('Mit dem Handy eingeben (Fernseher/Fire TV): Neben jedem Eingabefeld sitzt ein QR-Symbol. Anwählen → OK → QR-Code mit der Handy-Kamera scannen (Handy im selben WLAN). Auf der Seite, die sich am Handy öffnet, den Text tippen oder einfügen (z. B. API-Schlüssel kopieren und einfügen) und „An den Fernseher senden“ antippen – er steht sofort im Feld. Der Code gilt 10 Minuten und nur einmal.'));
c.push(tip('Eingabefelder am Fernseher (z.B. API-Schlüssel in den Einstellungen, Zugangsdaten): mit den Pfeilen wird ein Feld nur angewählt – die Bildschirmtastatur öffnet sich erst mit OK. „Fertig“ auf der Tastatur oder Pfeil hoch/runter beendet die Eingabe, Zurück schließt nur die Tastatur.'));
c.push(tip('Auf jeder Seite steht oben links das PowerIPTV-„P“ – ein Tipp (am Fernseher: Pfeil hoch, OK) führt direkt zur Startseite.'));
c.push(tip('Im Player: links Helligkeit, rechts Lautstärke (senkrechte Regler zum Ziehen oder Antippen; am Fernseher regelt das die Fernbedienung). Bei Filmen und Serien unten unter dem Zeitstrahl: Seitenverhältnis – Geschwindigkeit – Untertitel (ein/aus). Bei Live TV erscheint unten die Sender-Infoleiste – bei jedem Umschalten und beim Antippen: Senderlogo, „Jetzt“ mit Uhrzeit und Fortschrittsbalken, „Weiter“ (nächste Sendung) und darunter Mehrfachbildschirm – Seitenverhältnis – Senderliste (Mehrfachbildschirm nur Android und Windows). Die Senderliste öffnet sich rechts im Bild. Oben in der Liste: ⟳ „EPG aktualisieren“ (holt das Programm sofort neu vom Anbieter – wie im TV-Guide) und ✕ zum Schließen. Am Griff nach rechts ziehen schiebt die Liste ganz zu. Am Griff links an der Liste lässt sie sich breiter nach links ziehen (Handy, Tablet, iPhone, Windows): Dann steht bei jedem Sender, was gerade läuft (mit Uhrzeit und Fortschrittsbalken) und was danach kommt; zurück nach rechts ziehen macht sie wieder schmal. Solange die Liste offen ist, sind Helligkeit und Lautstärke ausgeblendet, damit das Blättern in der Liste nichts verstellt. Das Zahnrad oben öffnet rechts die Einstellungsleiste: Videospuren, Audiospuren (mit Codec, kb/s, Hz), Untertitelspuren, Untertitel-Einstellungen (Schriftgröße, Hintergrund) und Sleep-Timer.'));
c.push(h2('Windows-PC'));
c.push(p('Siehe Kapitel 14 – dort steht die Installation der Windows-Version.'));
c.push(h2('Samsung Smart TV'));
c.push(p('Siehe Kapitel 15 – Installation über den Entwicklermodus des Fernsehers (einmalig mit dem PC).'));

// 3
c.push(h1('3. Erste Einrichtung'));
c.push(tip('Serienseite: Oben stehen Cover, Titel, FSK, Genre, Erscheinungsjahr, Bewertung, Anzahl der Staffeln, Darsteller und die Beschreibung, darunter die Staffeln und Folgen. Am Fernseher ist beim Öffnen die zuletzt gesehene Folge angewählt; mit Pfeil hoch bis zum Knopf „Zu Liste hinzufügen“ springt die Seite ganz nach oben, sodass Titelbild und alle Infos vollständig zu sehen sind.'));
c.push(tip('Hintergrundbild auf der Film-/Serienseite (Tablet, Fernseher, PC): Liefert der Anbieter kein eigenes Hintergrundbild, nimmt PowerIPTV bei Serien ein Szenenbild der ersten Folge, sonst das Cover – so hat jede Seite ein Bild im Hintergrund.'));
c.push(tip('DAZN Darts: Kachel auf der Startseite (kommt von Pluto TV) (neben „Update“). Spielt den kostenlosen Sender „DAZN Darts x Pluto TV“ von Pluto TV direkt im PowerIPTV-Player – ohne Anmeldung und ohne Pluto-App, mit Pluto-Werbung. Das ist keine offizielle Schnittstelle von Pluto TV: Ändert Pluto etwas, kann die Kachel zeitweise nicht funktionieren. Läuft nur in Ländern, in denen Pluto den Sender anbietet (z.B. Deutschland).'));
c.push(tip('Start-Animation „Lichtsprung“: Beim Öffnen rasen Lichtstreifen heran, das PowerIPTV-Logo erscheint mit einem sanften Streicher-Klang („Kinosaal“), fliegt dann auf dich zu und gibt die Startseite frei – gut 3½ Sekunden, gleich auf Handy, Fernseher, Fire TV, Samsung, Windows und iPhone. Eine Taste, ein Klick oder ein Tipp überspringt sie. Den Klang schaltest du unter Einstellungen → System → „Start-Klang“ ab (iPhone: Stummschalter).'));
c.push(step('App öffnen → „Profil hinzufügen“.', 'n3'));
c.push(step([t('Typ wählen: '), b('Xtream Codes'), t(' (Server, Benutzername, Passwort), '), b('M3U-Link'), t(' oder '), b('M3U-Datei'), t('.')], 'n3'));
c.push(step('Speichern – die Senderlisten werden geladen und zwischengespeichert.', 'n3'));
c.push(p('Die Listen werden automatisch alle 24 Stunden aktualisiert; über das Aktualisieren-Symbol geht es jederzeit manuell.'));

// 4
c.push(h1('4. Startseite'));
c.push(bullet([b('Kopfzeile: '), t('Logo, Benutzer-Männchen, Cast, Suche, Aktualisieren und VPN-Status – gleich groß und gleichmäßig verteilt.')]));
c.push(bullet([b('Benutzer-Männchen (oben neben dem Logo): '), t('antippen → Liste aller Zugänge; der aktive ist blau mit Haken markiert. Ein Tipp auf einen anderen Zugang wechselt sofort. Bearbeiten und Löschen gibt es nur unter „Benutzer wechseln“.')]));
c.push(tip('Schaut gerade jemand? In derselben Liste steht unter jedem Xtream-Zugang, ob er gerade benutzt wird – PowerIPTV fragt dafür direkt beim Anbieter nach, solange die Liste offen ist alle 5 Sekunden neu – schaut jemand an einem anderen Gerät, springt die Anzeige von selbst um. Das klappt auch unterwegs: grün „frei“, gelb „1 von 2 belegt – noch frei“, rot „in Benutzung (1 von 1)“, grau „Belegung unbekannt“ (Anbieter meldet es nicht). Man sieht nur, dass geschaut wird, nicht wer oder was. Nach dem Ausschalten zeigt der Anbieter oft noch 1–2 Minuten „in Benutzung“. Bei M3U-Links gibt es diese Angabe nicht. Gleich auf Handy, Fernseher, Fire TV, Samsung, Windows und iPhone.'));
c.push(bullet([b('Große Kacheln: '), t('Live TV, Filme, Serien.')]));
c.push(bullet([b('Mitteilung vom Anbieter: '), t('schickt dein IPTV-Anbieter eine Nachricht (z.B. Wartung, Verlängerung), erscheint sie beim Start einmal als Hinweis und bleibt danach im Konto-Bereich der Startseite lesbar (Windows: Feld „✉ Mitteilung vom Anbieter“, Samsung-TV/Fire TV: Kachel unter „Mehr“, Enigma2: in der Kopfzeile). Eine neue oder geänderte Mitteilung wird wieder einmal angezeigt. Gilt für alle Geräte.')]));
c.push(bullet([b('Kleine Kacheln: '), t('Suche, Programmführer, Mediathek, Favoriten, Aufnahmen, Downloads, Empfehlungen, Multi-View, VPN, Einstellungen.')]));
c.push(bullet([b('Mediathek (ARD, ZDF, Arte & Co.): '), t('kostenlose Sendungen der öffentlich-rechtlichen Sender – unabhängig von deinem IPTV-Zugang. Links (Handy hochkant: oben) den Sender wählen – ARD, ZDF, Arte, 3sat, ZDFneo, ZDFinfo, Phoenix, KiKA, ZDFtivi, die dritten Programme (BR, WDR, NDR, SWR, MDR, HR, RBB, SR, Radio Bremen), ORF, SRF und DW – oder „Alle Sender“. Die neuesten Sendungen stehen oben; über das Suchfeld findest du Sendungen und Themen (z.B. Tatort, Tagesschau, Terra X). OK spielt ab (meist in HD), Weiterschauen funktioniert wie bei Filmen. Unten „Weitere Sendungen laden“. Kurze Clips sowie Fassungen mit Audiodeskription/Gebärdensprache werden ausgeblendet. Die Liste stammt aus der freien MediathekView-Datenbank; manche Sendungen sind nur in Deutschland abrufbar.')]));
c.push(bullet([b('Weiterschauen: '), t('angefangene Filme mit Fortschritt und Restzeit sowie die zuletzt gesehene Folge jeder Serie.')]));
c.push(bullet([b('Zuletzt gesehen: '), t('getrennt nach Live TV, Filme und Serien. Ein Tipp auf „Alle anzeigen ›“ öffnet die große Übersicht mit Reitern; lange drücken entfernt einen Eintrag.')]));
c.push(bullet([b('Benutzer wechseln (Kachel): '), t('zeigt alle Zugänge zum Bearbeiten, Löschen und Neu-Anlegen. Der aktive Zugang ist blau umrandet und mit „AKTIV“ markiert. Mit der Zurück-Taste (oder dem Pfeil oben) geht es ohne Wechsel zurück zur Startseite.')]));

// 5
c.push(h1('5. Live TV, Filme & Serien durchsuchen'));
c.push(bullet([b('Kategorie-Spalte links: '), t('Favoriten, Zuletzt gesehen, Alle und die Kategorien des Anbieters. Eigene Listen findest du unter „Favoriten & Listen“ auf der Startseite.')]));
c.push(bullet([b('Sprache (Globus): '), t('zeigt nur Kategorien einer Sprache, z.B. DE.')]));
c.push(bullet([b('Filter (Trichter): '), t('Sortierung, Genre, Bewertung, Jahr – bleibt gespeichert.')]));
c.push(bullet([b('Suche: '), t('sucht in der gewählten Kategorie („Nur hier“) oder überall.')]));
c.push(bullet([b('Kategorien anheften/ausblenden: '), t('Kategorie lange drücken (TV: OK gedrückt halten oder Menü-Taste) → „Oben anheften“ bzw. „Ausblenden“. Ausgeblendete lassen sich unten in der Liste wieder anzeigen.')]));
c.push(tip('Am TV: Im Suchfeld mit OK die Tastatur öffnen, mit ↓ oder „Suchen“ zu den Treffern springen, mit Zurück nur das Suchfeld verlassen.'));

// 6
c.push(h1('6. Den Player bedienen'));
c.push(p('Beide Player (Standard und VLC) sehen gleich aus: oben Titel und Optionen, in der Mitte die Steuerung, unten der Zeitstrahl. Die Leisten verschwinden 5 Sekunden nach der letzten Bedienung.'));
c.push(tip('Vollbild (Android-Handy/Tablet und iPhone/iPad): Oben das Vollbild-Symbol tippen – das Bild füllt dann den ganzen Bildschirm (oben/unten bzw. links/rechts wird etwas abgeschnitten, keine schwarzen Ränder mehr). Nochmal tippen = Original-Seitenverhältnis. Genauso geht es mit zwei Fingern: auseinanderziehen = Vollbild, zusammenziehen = Original. Die Wahl wird gemerkt. Status- und Navigationsleiste des Handys sind im Player immer ausgeblendet (Wischen vom Rand holt sie kurz zurück). Windows: Vollbild-Symbol oben, Taste F oder Doppelklick; Zoom über das Zahnrad → Seitenverhältnis. Fernseher, Fire TV und Receiver zeigen immer Vollbild. Weiterschauen öffnet den Film auf allen Geräten direkt an der gemerkten Stelle.'));
c.push(table(['Inhalt', 'Pfeile in der Mitte'], [
  ['Live-TV', '⏮ voriger Sender · ⏸ · ⏭ nächster Sender (kein Spulen bei Live)'],
  ['Serie', '⏮ vorige Folge · ⟲ 10 s · ⏸ · ⟳ 10 s · ⏭ nächste Folge'],
  ['Film', '⟲ 10 s zurück · ⏸ · ⟳ 10 s vor'],
], [2200, 6826]));
c.push(table(['Aktion', 'Handy / Tablet', 'Fernbedienung (Fire TV)'], [
  ['Leiste ein/aus', 'Einmal tippen', 'OK (Zurück blendet aus)'],
  ['10 s spulen', 'Doppelt tippen rechts/links', '→ / ← (mehrmals drücken = Sprünge addieren sich)'],
  ['Beliebige Stelle', 'Zeitstrahl ziehen (mit Vorschaubild)', 'Zeitstrahl anwählen, ←/→'],
  ['Pause / Weiter', 'Mittlerer Knopf', 'Play/Pause-Taste oder OK bei Leiste'],
  ['Einstellungen', 'Zahnrad oben rechts', 'Menü-Taste (≡) oder ↑ zum Zahnrad'],
  ['Sender wechseln (Live)', 'Pfeile ⏮ / ⏭ in der Mitte', '↑ / ↓'],
  ['Nächste Folge / Intro', 'Knopf antippen', 'OK, solange der Knopf sichtbar ist'],
  ['Senderliste (Live)', '„Senderliste“ unten in der Infoleiste (öffnet rechts)', '→'],
  ['Letzter Sender (Live)', 'Pfeil-Symbol oben', '←'],
  ['Bildformat schnell', 'Zahnrad → Bildformat', 'Blaue Taste'],
  ['Player schließen', 'Zurück-Pfeil', 'Zurück (bei ausgeblendeter Leiste)'],
], [2600, 3200, 3226]));
c.push(h2('Das Zahnrad-Menü'));
c.push(bullet([b('Audiospur: '), t('z.B. Deutsch 5.1 oder Englisch Stereo.')]));
c.push(bullet([b('Untertitel: '), t('Aus oder Sprache wählen; Größe (Klein bis Sehr groß) und dunkler Hintergrund.')]));
c.push(bullet([b('Geschwindigkeit: '), t('0,5× bis 2× (Filme und Serien).')]));
c.push(bullet([b('Bildformat: '), t('Original, Zoom, Strecken, 16:9, 4:3, 21:9, 1,85:1 – das aktive Format wird kurz eingeblendet.')]));
c.push(bullet([b('Sleep-Timer: '), t('15 Minuten bis 2 Stunden; eine Minute vorher kommt ein Hinweis.')]));

// 7
c.push(h1('7. Filme & Serien'));
c.push(bullet([b('Weiterschauen: '), t('Beim Abspielen eines angefangenen Titels fragt die App „Weiterschauen ab …“ oder „Von vorne beginnen“. Die Stelle wird während des Schauens alle 15 Sekunden gesichert – auch wenn der Film hängt, neu verbindet oder die App abstürzt, geht es danach an dieser Stelle weiter (Handy/TV-Stick ab 1.1.250; Windows, Samsung und iPhone schon vorher).')]));
c.push(bullet([b('Nächste Folge: '), t('Am Ende einer Folge erscheint „Nächste Folge in … s“ mit 30 Sekunden Countdown. Auch über Staffelgrenzen: Nach der letzten Folge einer Staffel geht es mit Folge 1 der nächsten Staffel weiter (auf der Karte steht dann „Staffel 2 · …“). OK/„Jetzt abspielen“ startet sofort, Zurück/„Abbrechen“ bleibt bei der Folge.')]));
c.push(bullet([b('Intro überspringen: '), t('Der Knopf „Intro überspringen“ erscheint nur, wenn PowerIPTV das Intro der Serie kennt – wie bei Netflix. Es lernt das Intro selbst: im Standard-Player über den Ton (Vergleich der ersten 12 Minuten zweier Folgen, auch wenn vorher eine unterschiedlich lange Anfangsszene kommt, z. B. Breaking Bad) oder wenn du das Intro einmal mit ⏩ überspringst. Ohne bekanntes Intro gibt es keinen Knopf mehr – früher sprang er pauschal 85 s weit und übersprang bei Serien mit Anfangsszene die Handlung.')]));
c.push(bullet([b('Abspann erkennen (alles nur auf dem Gerät): '), t('PowerIPTV erkennt den Abspann selbst – ohne Internet-Datenbank, es wird nichts verschickt. Im Standard-Player hört die App in den letzten 8 Minuten jeder Folge mit und vergleicht den Ton mit früheren Folgen derselben Serie (die Abspann-Musik ist immer gleich). Ab der zweiten, dritten Folge erkennt sie den Abspann so in jeder Folge genau: Dann erscheint „Nächste Folge in 30 s“ zum Abspann-Beginn und danach startet die nächste Folge (wie bei Netflix). Seit 1.1.246 klappt das auch bei Serien mit langem Abspann (über 3 Minuten Musik und Laufschrift) – vorher kam die Karte dort erst ganz am Ende. Dafür muss nach dem Update noch einmal eine Folge bis zum Schluss laufen. Zusätzlich lernt PowerIPTV mit, wenn du während des Abspanns ⏭ drückst. Dieser gelernte Wert zeigt die Karte nur an – umgeschaltet wird dann erst am echten Ende der Folge, nie mehr zu früh. Drückst du bei einer zu früh erscheinenden Karte auf „Nächste Folge“, korrigiert PowerIPTV den Wert. Gilt auf Handy/Tablet, TV-Stick, Windows, iPhone und Samsung-TV; die Ton-Erkennung läuft im Standard-Player (Android/Fire TV).')]));
c.push(bullet([b('Intro überspringen: '), t('Der Knopf erscheint für 7 Sekunden; OK auf der Fernbedienung löst ihn aus. Die App lernt den Vorspann jeder Serie selbst (siehe unten).')]));
c.push(bullet([b('Gesehen-Markierung: '), t('Fertig geschaute Filme und Folgen bekommen einen grünen Haken (✓), angefangene einen Fortschrittsbalken – in der Übersicht, in der Suche und bei den Folgen. Von Hand umschalten: beim Film über „Gesehen/Ungesehen“ auf der Detailseite, bei Folgen durch langes Drücken (TV: OK gedrückt halten).')]));
c.push(bullet([b('Detailseite: '), t('Großes Hintergrundbild, FSK-Kennzeichen, Laufzeit (bei Filmen, z. B. „1 Std. 52 Min.“ – vom Anbieter; fehlt sie dort, mit TMDB-Schlüssel von TMDB), Beschreibung, Besetzung, Download und Liste. Bei Serien ist die zuletzt gesehene Folge markiert, angefangene Folgen zeigen einen Fortschrittsbalken.')]));
c.push(tip('Lange Beschreibung am Fernseher lesen: Von den Knöpfen (Abspielen, Liste …) einmal nach unten – auf dem Samsung-TV nach oben – auf die Beschreibung gehen (weißer Rahmen). Dann blättern Runter/Hoch den Text weiter; am Ende bzw. Anfang geht es wieder zu den Knöpfen.'));
c.push(bullet([b('Vorschaubilder beim Spulen: '), t('Beim Ziehen über den Zeitstrahl. Erlaubt dein Zugang nur 1 Verbindung, hält der Film beim Ziehen kurz an und läuft danach an der Zielstelle mit derselben Tonspur weiter – so sind nie zwei Verbindungen gleichzeitig offen. „Immer parallel“ (Einstellungen → Player) lässt den Film weiterlaufen, braucht aber eine 2. Verbindung.')]));
c.push(tip('TMDB-Schlüssel kostenlos holen: Auf themoviedb.org ein Konto anlegen und die E-Mail bestätigen → Profilbild → Einstellungen → API → „Developer Plan (Free)“ wählen. Im Formular: Anwendungsname z. B. „PowerIPTV privat“, Anwendungs-URL https://example.com (eine reservierte Beispiel-Adresse, die auf niemanden verweist), Nutzungsart „Desktop/Mobile Application“, Übersicht z. B. „Private IPTV-App für deutsche Beschreibungen, FSK und Folgenbilder, nicht kommerziell“. Die Kontaktangaben verlangt TMDB für die Nutzungsbedingungen; es fallen keine Kosten an. Danach den „API Key“ (32 Zeichen) kopieren und in PowerIPTV unter Einstellungen → Dienste eintragen – am Fernseher am einfachsten über das QR-Symbol neben dem Feld (mit dem Handy einfügen) oder auf dem Handy eintragen und auf dem Fernseher „Synchronisieren“. Ohne Schlüssel funktioniert PowerIPTV genauso, nur ohne diese Zusatzinfos.'));
c.push(tip('Englische Beschreibung bei deutschen Filmen? Die Beschreibung kommt so von deinem Anbieter. Mit einem kostenlosen TMDB-Schlüssel (themoviedb.org → Konto → Einstellungen → API) unter Einstellungen → „Altersfreigaben (FSK) & deutsche Beschreibungen“ zeigt PowerIPTV die deutsche Beschreibung und deutsche Genres an – und die offizielle FSK bei fast allen Titeln. Hat TMDB für einen Titel keinen deutschen Text, bleibt der des Anbieters.'));
c.push(h2('Wie die App den Vorspann lernt'));
c.push(p('Es gibt zwei Verfahren, die sich ergänzen:'));
c.push(bullet([b('Ton-Erkennung (automatisch, Standard-Player): '), t('Die App hört in den ersten 10 Minuten jeder Folge mit und bildet einen Ton-Fingerabdruck. Nach zwei Folgen kennt sie die Vorspann-Musik. Ab der dritten Folge erkennt sie den Vorspann live, egal wo er beginnt, und springt genau an sein Ende. Erkennt sie ihn einmal nicht, lernt sie neu (z.B. neue Staffel).')]));
c.push(bullet([b('Lernen durch Vorspulen (beide Player): '), t('Spulst du in den ersten 10 Minuten über den Vorspann (20 s bis 5 Min.), merkt sich die App Beginn und Ende. In den nächsten Folgen erscheint der Knopf genau dort.')]));
c.push(bullet([b('Zusammenspiel: '), t('Per Ton erkannte Vorspann-Zeiten werden zusätzlich gespeichert – so profitiert auch der VLC-Player davon.')]));
c.push(bullet([b('Gilt für alle Zugänge (ab 1.1.245): '), t('Gelerntes Intro und Abspann merkt sich die App nach dem Seriennamen (ohne „DE:“, „# DE“, „HD“ usw.) – nicht nur nach der Nummer, die der Anbieter der Serie gibt. Was sie auf Zugang 1 über „Dexter“ gelernt hat, gilt damit sofort auch auf Zugang 2, selbst wenn dieser über einen anderen Server des Anbieters läuft. Gleichnamige verschiedene Serien trennt die App über das Jahr. Bisher Gelerntes übernimmt sie beim ersten Start automatisch. Das Wissen bleibt auf dem jeweiligen Gerät (Handy, Stick, PC, Samsung lernen jeweils selbst).')]));
c.push(p('Grenzen: Serien ohne wiederkehrende Vorspann-Musik werden nicht automatisch erkannt. Bei Dolby-Durchleitung an einen AV-Receiver hört die App den Ton nicht mit – dann gilt das Lernen durch Vorspulen.'));

// 8
c.push(h1('8. Live-TV-Funktionen'));
c.push(bullet([b('Timeshift: '), t('Pause bei Live-TV puffert die Sendung; Play spielt zeitversetzt weiter, „LIVE“ springt zurück.')]));
c.push(bullet([b('Aufnahme: '), t('Roter Punkt (oder rote Taste) → bis Sendungsende oder 30–180 Minuten. Während der Aufnahme kommt das Bild direkt aus der Aufnahme – so reicht eine Verbindung. Stoppen: roter Punkt → „Aufnahme stoppen“ oder über die Benachrichtigung.')]));
c.push(bullet([b('Catch-up: '), t('Verpasste Sendungen im Programmführer nachträglich ansehen (wenn der Anbieter es unterstützt).')]));
c.push(bullet([b('VLC-Modus: '), t('Sender mit älterem Videoformat (z.B. RTL, ProSieben, VOX) wechseln automatisch in den VLC-Player.')]));
c.push(bullet([b('Sender wechseln: '), t('Die Pfeile ⏮ / ⏭ in der Bildmitte schalten zum vorherigen bzw. nächsten Sender der Liste (wie CH+/CH- auf der Fernbedienung).')]));
c.push(bullet([b('Umschalten mit der Fernbedienung: '), t('Pfeil hoch/runter (oder CH+/CH-) schaltet einen Sender weiter – auch mehrmals hintereinander. Nach dem Umschalten erscheinen nur die Sender-Infos; erst OK holt die Bedienknöpfe (Pause, Vor/Zurück). Von dort Pfeil hoch = obere Leiste (Einstellungen, Übertragen, An Gerät senden, Favorit, Aufnahme), Pfeil runter aus der oberen Leiste = zurück. Die Menü-Taste ☰ öffnet die Einstellungen direkt. Links = zuletzt gesehener Sender, rechts = Senderliste. Uhrzeiten stehen immer im 24-Stunden-Format.')]));
c.push(bullet([b('Live-Vorschau (Android TV / Fire TV): '), t('In der Senderliste läuft der angewählte Sender klein rechts neben der Liste, darunter „Jetzt“ und „Danach“ aus dem TV-Guide. Die Vorschau startet, sobald du kurz auf einem Sender stehen bleibst; OK schaltet ins Vollbild. Die Vorschau gibt ihre Verbindung vorher frei – auch Zugänge mit nur einer Verbindung funktionieren.')]));

// 9
c.push(h1('9. Programmführer (EPG) & Erinnerungen'));
c.push(p('Die Kachel „Programm“ zeigt ein Zeitraster aller Sender. Über „🌐 Sprache“ ganz links lassen sich die Kategorien nach Sprache filtern (gleiche Einstellung wie bei Live TV, Filmen und Serien). Einen Sender lange drücken = Favorit. Eine Sendung antippen öffnet die Optionen:'));
c.push(bullet('Live ansehen bzw. von Beginn an (Timeshift)'));
c.push(bullet('Nachträglich ansehen (Catch-up)'));
c.push(bullet([b('Erinnern: '), t('5 Minuten vor Beginn kommt eine Benachrichtigung; „Jetzt ansehen“ startet den Sender direkt.')]));
c.push(bullet('Aufnahme planen'));

// 10
c.push(h1('10. Favoriten, Listen, Downloads'));
c.push(bullet([b('Favoriten: '), t('Überall möglich: Herz auf der Detailseite und im Player (oben), oder lange drücken (TV: OK halten) auf ein Poster, einen Sender, im Programmführer, in der Suche, bei „Weiterschauen“/„Zuletzt gesehen“. Favoriten tragen ein rotes Herz.')]));
c.push(bullet([b('Menü bei langem Drücken: '), t('Zu Favoriten hinzufügen/entfernen, Zu Liste hinzufügen (neue Liste anlegen oder vorhandene wählen – auch für Live-TV-Sender), Teilen (WhatsApp & Co. – geteilt wird nur der Titel, nie der Stream-Link mit deinen Zugangsdaten) und bei „Weiterschauen“/„Zuletzt gesehen“ zusätzlich „Aus Liste entfernen“ (der Titel selbst bleibt erhalten).')]));
c.push(bullet([b('Eigene Listen: '), t('„Liste“ auf der Detailseite, z.B. „Filmabend“ oder „Kinder“ – oder lange auf einen Film, eine Serie oder einen Live-TV-Sender drücken (TV: OK halten) → „Zu Liste hinzufügen“. Dort eine neue Liste anlegen oder den Titel in eine vorhandene Liste legen (Häkchen = schon drin). Sender, Filme und Serien können in derselben Liste stehen, z.B. „Sport“ mit Sport-Sendern und Sport-Filmen.')]));
c.push(tip('Schon in einer Liste? In jeder Film- und Serienübersicht und in der Suche zeigt ein rotes Herz oben links auf dem Poster, dass der Titel in den Favoriten oder in einer deiner eigenen Listen steckt (der grüne Haken bleibt „Gesehen“). Auf der Film- bzw. Serienseite steht dann unter dem Titel „In deinen Listen:“ mit einem Schildchen je Liste, z. B. „❤ Favoriten“ und „✓ Bud Spencer & Terence Hill“; der Listen-Knopf zeigt „In 2 Listen“. Gilt auf Handy, Fernseher, Fire TV, Samsung, Windows und iPhone.'));
c.push(bullet([b('Liste anlegen am TV-Stick: '), t('Auf der Seite „Favoriten & Listen“ stehen oben die Knöpfe „＋ Neue Liste“, „Umbenennen“, „Liste löschen“ und „Synchronisieren“ – mit der Fernbedienung direkt erreichbar. Bei „Neue Liste“ öffnet sich die Bildschirmtastatur sofort; Namen eingeben, „Fertig“ und dann „Speichern“.')]));
c.push(h2('Synchronisieren: Favoriten, Listen und Weiterschauen auf allen Geräten'));
c.push(p('Mit „Synchronisieren“ gleichst du Favoriten, eigene Listen und „Weiterschauen“ zwischen deinen Geräten ab – ohne Cloud, direkt über dein Heimnetz (PowerIPTV Link). Abgeglichen wird nur mit Geräten, auf denen derselbe Benutzer (gleicher Server, Benutzername und Passwort bzw. gleicher M3U-Link) eingerichtet ist. So hat jeder Benutzer seine eigenen Favoriten – auf jedem Gerät.'));
c.push(step('Auf beiden Geräten PowerIPTV öffnen (gleiches WLAN oder LAN). Auf dem anderen Gerät muss derselbe Zugang eingerichtet sein – er muss dort aber nicht gerade ausgewählt sein.', 'n18'));
c.push(step('„Favoriten & Listen“ öffnen → „Synchronisieren“. Wo der Knopf ist: Handy/Tablet/TV-Stick und Windows oben auf der Seite, iPhone/iPad ganz oben in der Liste, Samsung-TV und Fire TV (Vega) oben auf der Seite, Enigma2-Receiver: Kachel „Favoriten“ → „⟳ Synchronisieren“.', 'n18'));
c.push(step('PowerIPTV sucht alle Geräte im Heimnetz und gleicht nacheinander mit jedem ab. Danach steht da z.B. „Synchronisiert mit Wohnzimmer-TV, iPhone – 5 neu oder aktualisiert, 1 entfernt“.', 'n18'));
c.push(tip('Was passiert bei Unterschieden? Jede Änderung merkt sich die Uhrzeit. Pro Titel gewinnt die neuere Änderung: Hast du am Handy einen Film aus den Favoriten genommen, verschwindet er beim nächsten Synchronisieren auch am TV-Stick (gelöschte Listen ebenso). Neue Titel von beiden Seiten werden zusammengeführt – nichts geht verloren. Beim allerersten Synchronisieren werden die vorhandenen Favoriten beider Geräte einfach zusammengelegt. Bei „Weiterschauen“ gilt die zuletzt gesehene Stelle: Film am Handy bis 45:00 gesehen → am Fernseher geht es bei 45:00 weiter, bei Serien mit der zuletzt gesehenen Folge. Der Zeitstand kommt mit: Nach dem Synchronisieren steht der Film auf dem anderen Gerät unter „Weiterschauen“ und startet an derselben Stelle (Live TV hat keinen Zeitstand).'));
c.push(tip('Automatisch (ab 1.1.234): Du musst nicht mehr selbst auf „Synchronisieren“ drücken. Handy, Tablet und TV-Stick gleichen beim Öffnen bzw. Zurückkehren in die App ab (höchstens alle 5 Minuten), Windows und Samsung-TV 20 Sekunden nach dem Start und danach alle 10 Minuten – still im Hintergrund, eine kurze Meldung kommt nur, wenn sich etwas geändert hat. Voraussetzung bleibt: Die Geräte sind gleichzeitig an, PowerIPTV ist auf beiden geöffnet und sie sind im selben WLAN. Ein Gerät, das gerade aus ist, holt die Änderungen beim nächsten gemeinsamen Abgleich nach.'));
c.push(tip('Zuletzt gesehen (ab 1.1.235): Auch die Startseite wird abgeglichen – „Zuletzt gesehen“ mit Filmen, Serien und Sendern steht auf Handy, TV-Stick und PC in derselben Reihenfolge, „Weiterschauen“ mit demselben Fortschritt. Entfernst du einen Eintrag auf einem Gerät, verschwindet er beim nächsten Abgleich auch auf den anderen. Samsung-TV und iPhone übernehmen „Zuletzt gesehen“ noch nicht (Favoriten, Listen und Weiterschauen schon).'));
c.push(tip('Gleichnamige Listen (ab 1.1.234): Hast du auf mehreren Geräten jeweils eine Liste „Filme“ oder „Serien“ angelegt, werden sie beim Abgleich zu einer Liste zusammengeführt – mit allen Titeln von allen Geräten. Vorher galten sie als verschiedene Listen und wurden nicht zusammengelegt.'));
c.push(tip('Samsung-Fernseher können andere Geräte anfragen, aber selbst nicht angefragt werden – also am Samsung-TV auf „Synchronisieren“ drücken (dabei werden beide Seiten aktualisiert). Lokal importierte M3U-Dateien können nicht abgeglichen werden. Ab 1.1.159 erkennt PowerIPTV denselben Zugang auch, wenn er auf einem Gerät als M3U-Link (mit username/password im Link) und auf dem anderen mit Server, Benutzername und Passwort eingetragen ist – ebenso mit/ohne http(s)://, :80, „/“ am Ende oder Leerzeichen. Dafür müssen alle Geräte 1.1.159 oder neuer haben. Alte PowerIPTV-Versionen melden „zu alt – bitte dort aktualisieren“.'));
c.push(bullet([b('Downloads: '), t('„Offline“ lädt Filme und Folgen herunter (mehrere Verbindungen parallel, wenn der Zugang es erlaubt). Ab 1.1.174 bleibt der Download auch bei ausgeschaltetem Bildschirm schnell (WLAN und Gerät gehen währenddessen nicht in den Stromsparmodus), und drosselt der Anbieter eine Verbindung nach einiger Zeit, verbindet PowerIPTV sie automatisch neu – an derselben Stelle. Ab 1.1.176 merkt sich PowerIPTV, nach wie vielen Sekunden der Anbieter drosselt, und verbindet kurz vorher neu – so bleibt das Tempo durchgehend hoch (wie wenn man von Hand Pause/Weiter drückt, nur automatisch). Bei Zugängen mit nur 1 Verbindung wartet PowerIPTV dabei kurz, bis der Anbieter die alte Verbindung freigegeben hat.')]));

// 11
c.push(h1('11. Auf den Fernseher bringen'));
c.push(bullet([b('Google Cast: '), t('Cast-Symbol → Chromecast, Google TV oder Fernseher mit „Chromecast built-in“ im gleichen WLAN.')]));
c.push(bullet([b('Smart View / Bildschirm spiegeln: '), t('Für Samsung-Fernseher und Fire TV (dort „Display-Mirroring“ einschalten). Wird das Handy abgelehnt: am Samsung-TV unter Allgemein → Externe Geräteverwaltung → Geräteverbindungs-Manager → Geräteliste freigeben.')]));
c.push(bullet([b('Multi-View: '), t('Bis zu 4 Sender gleichzeitig (Kachel „Multi-View“). Leeres Fenster antippen = Sender wählen; Fenster antippen = dessen Ton hören (blauer Rahmen); lange drücken = Sender wechseln. Die Bedienknöpfe blenden sich nach 4 Sekunden aus und kommen mit einem Tipp zurück. Unten: Umschalten zwischen 2 und 4 Fenstern. Die App erkennt, wie viele Streams dein Zugang gleichzeitig erlaubt (Anzeige „Streams: x / y“): Reicht das Limit nicht für alle Fenster, laufen nur die zuletzt angetippten – die übrigen zeigen „Pausiert (Limit des Zugangs)“ mit dem letzten Bild und starten beim Antippen. Laufende Aufnahmen zählen mit. Hinweis: 4 Sender in Full-HD brauchen eine schnelle Internetleitung (ca. 40 MBit/s).')]));
c.push(bullet([b('Multi-View – Sender wählen: '), t('großes Fenster mit drei Spalten: Sprache | Kategorie | Sender. Mit der Fernbedienung hoch/runter in einer Spalte, links/rechts zwischen den Spalten. Eine angewählte Kategorie zeigt sofort ihre Sender; die Sprache wird mit OK gewählt. Ohne Favoriten startet die Auswahl direkt mit der ersten Kategorie.')]));
c.push(bullet([b('Bild-in-Bild: '), t('Auf dem Handy läuft der Sender beim Verlassen der App im kleinen Fenster weiter.')]));

// 12
c.push(h1('12. Einstellungen'));
c.push(p('Die Einstellungen sind in Reiter aufgeteilt (Handy, Tablet, TV-Stick). Am Handy/Tablet kannst du auch unterhalb der Reiter einfach nach links oder rechts wischen, um zum nächsten Reiter zu blättern. Am Fernseher wechselt der Inhalt schon beim Ansteuern eines Reiters mit links/rechts; mit „runter“ geht es in die Einstellungen des Reiters.'));
c.push(table(['Reiter', 'Was man dort einstellen kann'], [
  ['Wiedergabe', 'Player: Automatisch / Standard / VLC, gemerkte VLC-Sender zurücksetzen, VLC-Leistung (Automatisch / Schnell / Qualität), Bildwiederholrate automatisch anpassen (AFR), Vorschaubilder beim Spulen, Bildformat. Dazu das Live-TV-Stream-Format (TS/HLS).'],
  ['Bild & Netz', 'Mobile-Daten-Modus (SD-Version unterwegs), Bildschärfe (Aus/Leicht/Stark), User-Agent (nur ändern, wenn der Anbieter es verlangt).'],
  ['Sicherheit', 'VPN & Kill-Switch („nur mit VPN abspielen“), Kindersicherung (erst mit festgelegter PIN aktiv – sperrt Kategorien und Erwachseneninhalte überall, auch in Verlauf, Weiterschauen und Favoriten), Aufnahmen.'],
  ['Daten', 'Sichern & Wiederherstellen (alles als Datei, optional mit Zugangsdaten und Passwort; am Fernseher direkt in den Ordner „Download“), Downloads (parallele Verbindungen).'],
  ['Dienste', 'KI-Empfehlungen („Mit ChatGPT anmelden“ oder ChatGPT-Schlüssel, Modell, Adresse), Altersfreigaben (FSK) & deutsche Beschreibungen (TMDB-Schlüssel).'],
  ['System', 'Darstellung & Klang (Bildschirmausrichtung auf Handy/Tablet, Start-Klang), Info zur Version.'],
  ['Störungen', 'Fehlerzusammenfassung und ausführlicher Störungsbericht: woran Hänger und Abbrüche lagen (Internet, WLAN, Anbieter-Server, belegter Zugang, App); darunter das Protokoll für die Fehlersuche (QR-Code, Anzeigen, Löschen).'],
], [2200, 6826]));
c.push(p('Windows hat dieselben Reiter als Knöpfe oben: Wiedergabe (Player, Tastenkürzel), Zugang & Netz (aktiver Zugang, Playlist aktualisieren, Zugänge verwalten, User-Agent), Sicherheit (Kindersicherung, VPN), Daten (Downloads & Aufnahmen, Sichern & Wiederherstellen), Dienste (KI, FSK/TMDB), System (Start-Klang, Vollbild, Bilder-Cache, Über). Auf iPhone, Samsung-TV und Receiver sind die Einstellungen kurz genug und bleiben eine Liste mit Abschnitten.'));
c.push(tip('Beim Umzug vom Handy auf den Fire TV: Sicherung mit Passwort erstellen, Datei z.B. per Cloud auf das andere Gerät bringen und dort unter „Sicherung laden“ wiederherstellen.'));

// 13
c.push(h1('13. Hilfe bei Problemen'));
c.push(p('Am Windows-PC (ab 1.1.235): Einstellungen → System → „Protokoll für die Fehlersuche“ – genauso mit „Als QR-Code“, „Anzeigen“ und „Löschen“, zusätzlich „Kopieren“ (dann einfach im Chat mit Strg+V einfügen). Es enthält Player-Ereignisse (Start, Ladezeit, Bildformat, Nachladen, Hänger), Updates, Abgleich, EPG und Abstürze.'));
c.push(h2('Störungs-Analyse: Liegt es am Anbieter oder an mir?'));
c.push(p('Handy, Tablet, Fire TV und Android TV (ab 1.1.254): Hängt das Bild 3–4 Sekunden (auch eingefroren bei laufendem Ton) oder bricht die Wiedergabe ab, prüft PowerIPTV sofort im Hintergrund: Hat das Gerät Internet (neutraler Test bei Google)? Wie schnell ist die Leitung (2-MB-Test bei Cloudflare)? Antwortet der Server des Anbieters und wie schnell? Sind alle Verbindungen des Zugangs belegt? Wie viele Daten kamen vom Sender vorher und im Moment der Störung? Wie gut ist der WLAN-Empfang? Daraus ergibt sich das Ergebnis: Internet bei dir, WLAN bei dir, Anbieter-Server, Zugang anderweitig belegt, App/Gerät oder unklar.'));
c.push(step('Einstellungen → Reiter „Störungen“ → „Fehlerzusammenfassung“: wie oft welche Ursache, welche Sender am häufigsten, Einschätzung.', 'nS'));
c.push(step('„Ausführlicher Bericht (TXT)“: jede Störung mit Uhrzeit, Sender und allen Messwerten. Am Handy „Teilen / Kopieren“ (z. B. per WhatsApp oder Mail an den Anbieter) oder „Als TXT speichern“ (Download-Ordner); am Fernseher „Als QR-Code“ und mit dem Handy scannen.', 'nS'));
c.push(tip('„Anbieter“ heißt im Störungsbericht immer der IPTV-Anbieter (der Server, von dem Sender, Filme und die Xtream-/M3U-Liste kommen) – nicht dein Internetanbieter. Probleme der eigenen Leitung stehen als „Internet bei dir“ bzw. „WLAN bei dir“ drin.'));
c.push(tip('Ab 1.1.261 schaut die Prüfung auch in den Player: Kamen noch Daten vom Sender (und wann zuletzt)? Wie viel Vorrat lag im Puffer? Hat das Gerät Bilder verworfen? Hat der Sender mitten im Stream das Bildformat gewechselt? Daraus werden genauere Ergebnisse statt „Unklar“: „Sender beim Anbieter“ (keine oder zu wenig Daten, Formatwechsel), „App/Gerät“ (Gerät kam nicht hinterher) oder „Bilddaten oder Decoder“ (Daten da, aber kein neues Bild). „Unklar“ bleibt nur noch, wenn wirklich alles normal aussah.'));
c.push(tip('Zugangsdaten stehen nie im Bericht. Für den Internet-Test fragt die App nur neutrale Adressen ab – ohne Angabe, was geschaut wird. Höchstens eine Prüfung alle 45 Sekunden, die letzten 60 Störungen bleiben gespeichert.'));
c.push(p('Protokoll für die Fehlersuche (früher „Fehlerprotokoll“; Probleme melden): Wichtig: Es ist ein Tagebuch, keine Fehlerliste – die Seitenzahl sagt nichts über die Zahl der Fehler. Normale Messwerte stehen höchstens einmal pro Minute drin, auffällige öfter. Die Android-App (Handy, Tablet, TV-Stick) schreibt mit, was beim Abspielen passiert – welcher Player startet, wie lange das Laden dauert, welche Bild-/Tonformate der Film hat, warum zu VLC gewechselt wird, Hänger, Fehler und Abstürze. Wenn etwas nicht klappt: direkt danach Einstellungen → Reiter „Störungen“ → „Protokoll für die Fehlersuche“ → „Als QR-Code“. Den Code mit der Handy-Kamera scannen, den Text kopieren und an den Support schicken (Seite 1 = neueste Ereignisse, mit „Älter ▶“ weitere Seiten). „Anzeigen“ zeigt die letzten Ereignisse zum Abfotografieren. Benutzername und Passwort werden nie mitgeschrieben; das Protokoll bleibt auf dem Gerät.'));
c.push(table(['Problem', 'Lösung'], [
  ['Bild bleibt beim Spulen stehen', 'Behoben ab 1.1.79: Bei Zugängen mit nur 1 Stream öffnet die Vorschau keine 2. Verbindung mehr. Ab 1.1.80 gibt es die Vorschaubilder dort trotzdem wieder: Der Film hält beim Ziehen kurz an. Ab 1.1.84 spult der Player schneller: mehrere Tipps auf ⏪10/10⏩ werden zu einem Sprung zusammengefasst und es wird zum nächsten Schlüsselbild gesprungen (kein langes Nachladen bis zur exakten Sekunde). Hängt das Bild länger als 10 Sekunden, lädt der Player den Stream automatisch an derselben Stelle neu.'],
  ['Bild-in-Bild (Mini-Fenster)', 'Ab 1.1.171 mit Knöpfen im kleinen Bild: einmal antippen, dann ⏪ 10 s zurück, ⏸ Pause/▶ Weiter, ⏩ 10 s vor (Live TV: nur Pause/Weiter). Läuft ein Film oder Sender und du drückst die Home-Taste bzw. wischst nach Hause („Kreis“), spielt das Video in einem kleinen Fenster weiter – in beiden Playern (Standard und VLC). Das Fenster lässt sich verschieben; antippen und vergrößern bringt dich zurück, ✕ beendet die Wiedergabe. Nur Handy/Tablet (Fire TV unterstützt es für fremde Apps nicht). Klappt es nicht, ist Bild-in-Bild für die App in Android ausgeschaltet – PowerIPTV zeigt dann einen Hinweis: Einstellungen → Apps → PowerIPTV → Bild-in-Bild einschalten (bei Samsung: Einstellungen → Apps → ⋮ → Spezieller Zugriff → Bild-in-Bild).'],
  ['Live TV: nur Ton, kein Bild (oft SD-Sender)', 'Behoben ab 1.1.97: Viele SD-Sender senden im älteren MPEG-2-Format, das der Standard-Player auf Handys/Tablets nicht anzeigen kann. Läuft der Ton 6 Sekunden ohne Bild, wechselt PowerIPTV automatisch zu VLC und merkt sich das für diesen Sender.'],
  ['Film läuft ohne Ton', 'Behoben ab 1.1.80: Viele Filme haben DTS- oder TrueHD-Ton, den der Standard-Player auf den meisten Handys/Tablets nicht abspielen kann. PowerIPTV erkennt das und wechselt automatisch auf VLC (spielt DTS ab). Im Player-Zahnrad unter „Audiospur“ wählst du die Sprache (z. B. Deutsch / Englisch); Spuren mit „(mit VLC)“ wechseln beim Antippen auf VLC.'],
  ['Serie: alle Folgen zeigen dasselbe Vorschaubild / englische Beschreibung', 'Manche Anbieter liefern bei jeder Folge nur das Serien-Cover. Mit einem kostenlosen TMDB-Schlüssel (Einstellungen → Dienste) holt PowerIPTV für jede Folge das passende Szenenbild und die deutsche Beschreibung von TMDB (Handy, Tablet, Fire TV, Samsung und ab 1.1.220 auch Windows; iPhone noch nicht). Mit Schlüssel werden die TMDB-Szenenbilder immer bevorzugt; fehlt bei TMDB ein Bild, bleibt das des Anbieters. Bei sehr neuen oder seltenen Serien hat TMDB manchmal (noch) keine Bilder. Wichtig: Der Schlüssel wird je Gerät eingetragen – am Windows-PC also auch unter Einstellungen → Dienste → TMDB-API-Schlüssel. Unter Windows zeigten bis 1.1.222 trotz Schlüssel alle Folgen das Serien-Cover, weil ein bereits geladenes Bild Vorrang hatte – behoben in 1.1.223.'],
  ['Ton nicht lippensynchron (VLC)', 'Im Player das Zahnrad öffnen → „Ton-Versatz (Lippensynchron)“: Kommt der Ton nach den Lippen, „Ton früher“ wählen; kommt er vorher, „Ton später“ (je 100 ms). Die Einstellung wird für diesen Film/Sender gemerkt; „Zurücksetzen“ stellt 0 ms ein.'],
  ['Windows: „Failed to launch JVM“ nach einem Update', 'Das Update wurde installiert, während PowerIPTV noch nicht ganz beendet war – dadurch sind die Programmdateien halb ersetzt. Lösung: Die neueste „Portiva-Windows-Setup.exe“ von GitHub (Releases) herunterladen und ausführen; startet es dann immer noch nicht, vorher PowerIPTV unter Windows-Einstellungen → Apps deinstallieren. Zugänge, Favoriten und Verlauf bleiben erhalten (liegen unter %APPDATA%\\Portiva). Ab 1.1.221 wartet das automatische Update, bis PowerIPTV wirklich beendet ist. Hinweis: Bei 1.1.219–1.1.221 kam die Meldung auch durch einen Programmfehler beim Start mit gespeichertem Zugang – behoben in 1.1.222, einfach dieses Setup installieren.'],
  ['Windows: kein EPG (TV-Guide leer, keine „Jetzt“-Zeile)', 'Behoben in 1.1.224: Enthielt die Programmdatei des Anbieters ein ungewöhnliches Sonderzeichen (z.B. &nbsp;), las die Windows-Version das komplette EPG nicht ein – Handy, TV-Stick und Samsung waren nicht betroffen. Außerdem brachen die Programmabfragen auf den Live-TV-Kacheln beim Neuaufbau der Liste ab. Nach dem Update ggf. im TV-Guide einmal ⟳ „EPG aktualisieren“ drücken.'],
  ['TV-Stick, VLC-Player: Links/Rechts auf „Geschwindigkeit“ spult statt zu „Seitenverhältnis“/„Untertitel“ zu wechseln', 'Behoben in 1.1.228: Die untere Knopfleiste wurde im VLC-Player nicht als angewählt erkannt. Jetzt wechselt ←/→ dort zwischen Seitenverhältnis, Geschwindigkeit und Untertitel, OK öffnet den Knopf. Gespult wird mit ←/→, wenn kein Knopf angewählt ist (oder auf dem Zeitstrahl).'],
  ['VLC: grauer Bildschirm, Ton läuft, Bild ruckelt stark (v.a. nach längerer Pause)', 'Behoben in 1.1.229: VLC hat kurz nach dem Start Ruckeln vermutet und auf den Software-Decoder gewechselt – der ist auf TV-Sticks für Full-HD-Filme oft zu langsam, und die Umstellung galt dann für alle weiteren Filme bis zum Schließen der App. Ab 1.1.230 wechselt VLC wegen verworfener Bilder gar nicht mehr automatisch – für jeden Film und jede Serie gilt: Es bleibt beim schnellen Hardware-Decoder. Nur wenn das Bild wirklich hängt (Zeit bleibt stehen), startet VLC diesen einen Titel ohne Hardware-Decoder neu. Oben im Player steht, welcher Decoder gerade läuft.'],
  ['Film friert abends ein / stockt, mittags lief er (VLC)', 'Oft liefert der Anbieter abends langsamer. Ab 1.1.233 hält der VLC-Player bei Filmen und Serien 6 s Vorrat (vorher 1,5 s) – kurze Einbrüche werden überbrückt; der Start dauert dafür ein paar Sekunden länger. Im Protokoll steht dann „Lädt nach (Puffer … %)“. Zusätzlich gilt: Manche Dateien sind sehr anspruchsvoll (z.B. Full HD mit 60 Bildern pro Sekunde im alten MPEG-4-Format – steht im Protokoll unter „Spielt nach …“). Die schafft der Fire TV Stick nicht ganz flüssig; dann eine andere Fassung desselben Films wählen.'],
  ['Windows: „VPN aktiv“, obwohl kein VPN läuft', 'Behoben in 1.1.236: PowerIPTV hat Windows-eigene Tunnel-Adapter (z.B. „Teredo Tunneling“) für ein VPN gehalten. Jetzt zählt nur ein eingeschalteter VPN-Adapter mit Adresse (WireGuard, NordVPN, Surfshark, ProtonVPN, OpenVPN …). Unter „VPN & Sicherheit“ steht, welcher Adapter erkannt wurde, und im Protokoll für die Fehlersuche stehen beim Start der erkannte VPN-Adapter und alle eingeschalteten Netzwerkadapter (nur Namen, keine Adressen).'],
  ['Live TV stockt', 'Beide Player puffern Live TV jetzt größer (Standard-Player bis 60 s, nach einem Aussetzer erst mit 6 s Vorrat weiter; VLC 4 s) und verbinden sich nach Unterbrechungen automatisch neu. Unter Windows: Einstellungen → Player → Puffer „Groß“.'],
  ['Wann wird VLC benutzt?', 'Im Modus „Automatisch“ startet immer zuerst der Standard-Player. Nur wenn er einen bestimmten Stream nicht abspielen kann (z.B. seltene Ton- oder Bildformate), wechselt die App für genau diesen Titel zu VLC. Bei „Immer Standard-Player“ wechselt die App nie von selbst zu VLC (ab 1.1.184) – nur wenn du im Player-Zahnrad selbst eine Tonspur „(mit VLC)“ wählst. Läuft ein Titel dann nicht, kommt ein Hinweis; mit „Automatisch“ würde er über VLC laufen.'],
  ['TV-Stick: Beim Sichern kommt man nicht auf „Speichern“', 'Ab 1.1.158 speichert PowerIPTV am Fernseher die Sicherung ohne Speichern-Fenster direkt in den Ordner „Download“ (Knopf „Sicherung in „Download“ speichern“, beim ersten Mal die Speicher-Berechtigung erlauben). In älteren Versionen: im Speichern-Fenster unten das Feld mit dem Dateinamen anwählen, OK drücken und auf der Bildschirmtastatur die Bestätigen-Taste (unten rechts, „Weiter“/„Fertig“/→) drücken – das speichert die Datei.'],
  ['Update: „App nicht installiert“', 'Meist ist zu wenig Speicher frei (Fire TV Sticks haben wenig Platz; Android braucht beim Installieren etwa das Dreifache der App-Größe). Ab 1.1.156 löscht PowerIPTV alte Update-Dateien selbst, prüft vor dem Laden den freien Speicher und erkennt abgebrochene Downloads. Abhilfe: Am Stick Einstellungen → Anwendungen → Installierte Anwendungen verwalten → nicht benötigte Apps deinstallieren bzw. bei großen Apps „Cache leeren“; in der Downloader-App alte Dateien löschen. Danach das Update erneut starten. Wichtig: PowerIPTV NICHT deinstallieren und nicht „Daten löschen“ – sonst sind Zugänge und Favoriten weg (vorher unter Einstellungen sichern).'],
  ['VLC ruckelt oder hängt', 'Einstellungen → Player → VLC-Leistung auf „Schnell“ stellen (bei TV-Sticks automatisch). Ab 1.1.155: Wechselt der Standard-Player zu VLC, wartet VLC kurz, bis die erste Verbindung geschlossen ist (viele Anbieter erlauben nur 1 Verbindung). Bleibt bei einem Film oder einer Serie das Bild stehen, startet VLC automatisch an derselben Stelle ohne Hardware-Beschleunigung neu („Bild hing – VLC startet ohne Hardware-Beschleunigung neu …“) – das hilft z.B. auf dem Fire TV Stick bei manchen Serien-Dateien.'],
  ['Nur Ton, kein Bild', 'Der Sender nutzt ein altes Format – die App wechselt automatisch zu VLC. Sonst Einstellungen → Player → VLC.'],
  ['Bild bleibt bei Aufnahme stehen', 'Der Zugang erlaubt nur eine Verbindung. Den aufgenommenen Sender schauen oder die Aufnahme stoppen.'],
  ['Update lässt sich nicht installieren', 'Immer die APK aus den Releases verwenden (gleiche Signatur).'],
  ['Cast findet den Fernseher nicht', 'Samsung- und Fire-TV-Geräte können kein Google Cast – „Bildschirm spiegeln“ nutzen.'],
  ['Fire TV / Android TV: App-Kachel ohne Logo (durchgestrichenes Bild)', 'Bekannter Fehler der Fire-TV-Startseite bei allen Apps, die nicht aus dem Amazon-Appstore stammen: Nach einem Update ist das Logo da, später fehlt es zeitweise wieder. PowerIPTV liefert festes Logo und Banner für Fernseher; mehr kann eine App nicht tun. Hilft oft: Stick neu starten (Auswahl + Play/Pause 5 Sekunden halten), Fire-OS-Updates installieren; Notlösung: Bedienungshilfen → „Text-Banner“ zeigt den App-Namen.'],
  ['„An Gerät senden“ findet den TV-Stick nicht (Handy-Hotspot)', 'Hängt der TV-Stick am Hotspot des Handys, während das Handy selbst im WLAN (z. B. Reha, Hotel) ist, sucht PowerIPTV ab 1.1.201 in beiden Netzen. PowerIPTV muss auf dem Stick geöffnet sein. Findet es den Stick trotzdem nicht, im Fenster „Gerät per IP-Adresse hinzufügen …“ wählen und die IP-Adresse des Sticks eingeben (Fire TV: Einstellungen → Mein Fire TV → Info → Netzwerk). Am Fernseher ist das gefundene Gerät gleich angewählt – einmal OK sendet.'],
  ['Film-/Serienseite am Fernseher: Cover und Titel oben abgeschnitten', 'Behoben ab 1.1.206: Bei langen Beschreibungen hat der Fernseher die Seite beim Öffnen ein Stück hochgeschoben, sodass Titel und Cover unter der oberen Leiste verschwanden. Jetzt steht der Kopf (Cover, Titel, FSK, Angaben, Abspielen) bei allen Filmen und Serien immer vollständig da.'],
  ['Ruckeln seit Bluetooth-Kopfhörer verbunden (Fire TV)', 'Ab 1.1.209 erkennt der VLC-Player, wenn während des Films Kopfhörer verbunden oder getrennt werden, und startet nach gut einer Sekunde an derselben Stelle neu – so wird der Ton passend für das neue Gerät eingerichtet (vorher blieb z. B. Dolby-Digital-Ton für den Fernseher eingestellt: komischer Ton, ruckelndes Bild). Ein kurzes Ruckeln beim Umschalten ist normal. Außerdem: Bluetooth und WLAN teilen sich im TV-Stick dieselbe Funkantenne. Im 2,4-GHz-WLAN (oft auch bei Handy-Hotspots) bremst eine aktive Bluetooth-Verbindung den Empfang spürbar – Filme ruckeln. Abhilfe: WLAN bzw. Hotspot auf 5 GHz umstellen (Samsung-Handy: Einstellungen → Verbindungen → Mobiler Hotspot → Band → 5 GHz) oder ohne Kopfhörer testen. Im Fehlerprotokoll zeigt die Datenrate (kbit/s), ob zu wenig ankommt.'],
  ['TV-Stick: Film ohne Ton, am Handy aber mit Ton', 'Meist eine Dolby-Tonspur (AC3) mit nur einem Kanal (Mono). Der Stick hat sie bisher unverändert an den Fernseher weitergereicht, und manche Fernseher bleiben dabei stumm. Ab 1.1.251 wandelt PowerIPTV Dolby-Ton mit 1–2 Kanälen selbst um (wie andere IPTV-Apps); echter 5.1-Ton für einen AV-Receiver geht weiter unverändert durch. Player dafür auf „Automatisch“ lassen.'],
  ['Bild läuft, aber kein Ton (Audiospur-Auswahl leer)', 'Der Standard-Player hat in der Datei keine Tonspur gefunden. Ab 1.1.247 wechselt die App dann nach 4 Sekunden von selbst zum VLC-Player (Einstellung „Automatisch“), wie schon bei fehlendem Bild oder nicht abspielbarem Tonformat. Steht der Player fest auf „Standard“, erscheint nur ein Hinweis – dann für diesen Film kurz „VLC“ wählen.'],
  ['Film ruckelt (VLC), Zeit läuft aber weiter', 'Der VLC-Player schreibt jede Minute ins Protokoll, wie viele Bilder er zeigt und verwirft, wie viele Daten ankommen, dazu beim Start Bildrate des Films und Hz des Fernsehers sowie jedes Nachladen. Ein Teil verworfener Bilder (beim Fire TV Stick 10–20 %) ist normal. Seit 1.1.230 wechselt VLC deswegen nicht mehr automatisch den Decoder – das hatte bei Full-HD-Filmen mehr geschadet. Ruckelt es: kurz danach das Protokoll als QR-Code schicken.'],
  ['Film ruckelt nach Verlassen und Zurückkehren in die App', 'Behoben ab 1.1.205: Verlässt du PowerIPTV während eines Films (Home-Taste), schließt die App jetzt die Verbindung zum Anbieter und merkt sich die Stelle. Kommst du zurück, verbindet sie frisch und spielt dort weiter – vorher blieb eine pausierte Verbindung offen bzw. wurde vom Anbieter gekappt, was zu Dauer-Ruckeln führte.'],
  ['Film startet erst nach 15–30 Sekunden (VLC)', 'Manche Anbieter brauchen bei älteren Dateiformaten lange bis zum ersten Bild. PowerIPTV wartet beim Start bis zu 45 Sekunden (Live 25 s) und lädt während der Wiedergabe erst nach 30 Sekunden Stillstand neu – also kurz Geduld haben. Ab dem zweiten Mal startet so ein Film direkt in VLC.'],
  ['Senderliste veraltet', 'Aktualisieren-Symbol in der Kategorie-Ansicht antippen.'],
], [3000, 6026]));

// 14
c.push(h1('14. PowerIPTV für Windows'));
c.push(p('Für den Windows-PC gibt es eine eigene Version mit gleicher Optik – angepasst an Maus und Tastatur. Der Player (VLC) ist bereits enthalten, es muss nichts zusätzlich installiert werden.'));
c.push(h2('Installieren'));
c.push(step('Auf GitHub unter „Releases“ die neueste Version öffnen (fester Link: …/releases/latest/download/Portiva-Windows-Setup.exe).', 'n4'));
c.push(step('„Portiva-Windows-Setup-v1.1.X.exe“ herunterladen und doppelklicken.', 'n4'));
c.push(step('Warnt Windows („Der Computer wurde durch Windows geschützt“): „Weitere Informationen“ → „Trotzdem ausführen“.', 'n4'));
c.push(step('Danach startet PowerIPTV über das Startmenü oder die Desktop-Verknüpfung.', 'n4'));
c.push(p('Ohne Installation: „Portiva-Windows-Portable-…zip“ entpacken und „Portiva.exe“ starten. Updates: einfach die neue Setup-Datei ausführen – Zugänge, Favoriten und Verlauf bleiben erhalten.'));
c.push(h2('Bedienung'));
c.push(bullet([b('Linke Leiste: '), t('Start, Live TV, Filme, Serien, Favoriten, Suche, Einstellungen und der aktive Zugang.')]));
c.push(bullet([b('Startseite: '), t('wie am Handy: große Kacheln, darunter die kleinen Kacheln (Suche, Playlist aktualisieren, Favoriten, Benutzer wechseln, Einstellungen …), Weiterschauen und „Zuletzt gesehen“ für Live TV, Filme und Serien. Oben rechts das Benutzer-Männchen zum schnellen Wechseln. Mit „bald“ markierte Kacheln folgen mit den nächsten Updates.')]));
c.push(bullet([b('Kategorien: '), t('genau wie in der Android-App – Sprache (Globus, z.B. DE/EN), Kategorie-Filter (Trichter), Favoriten, Zuletzt gesehen, Alle. Rechtsklick auf eine Kategorie: oben anheften oder ausblenden. Rechts daneben: Suche („Nur hier“/„Überall“), Filter & Sortierung (Bewertung, Jahr, Genre).')]));
c.push(bullet([b('Vollbild: '), t('F, F11 oder Doppelklick – deckt den ganzen Bildschirm ab (ohne Titel- und Taskleiste). Esc beendet das Vollbild. Kino-Filme haben oben und unten schwarze Balken; Taste Z (Zoomen) füllt den Bildschirm.')]));
c.push(bullet([b('Rechtsklick '), t('auf Sender, Film, Serie oder Folge: Favorit, „Zu Liste hinzufügen …“ (neue Liste oder vorhandene), gesehen markieren, aus „Weiterschauen“ entfernen.')]));

c.push(bullet([b('Player: '), t('Klick = Pause, Doppelklick = Vollbild. Mausrad verstellt Helligkeit/Lautstärke nur direkt über dem jeweiligen Regler (sonst nichts – z. B. beim Blättern in der Senderliste). Zahnrad: Bildformat, Tonspur, Untertitel, Geschwindigkeit. Bei Serien „Nächste Folge“ 40 Sekunden vor Schluss.')]));
c.push(table(['Taste', 'Funktion'], [
  ['Leertaste / K', 'Pause / Weiter'],
  ['← / →', '10 Sekunden zurück / vor (mit Umschalt: 1 Minute)'],
  ['↑ / ↓', 'Lautstärke; bei Live TV: Sender wechseln'],
  ['Bild ↑ / Bild ↓', 'Sender wechseln'],
  ['M', 'Ton aus / an'],
  ['Z', 'Zoomen an / aus (schwarze Balken weg)'],
  ['R', 'Aufnahme starten (Live TV)'],
  ['B', 'Zurück zum vorherigen Sender'],
  ['Enter', 'Intro überspringen (wenn eingeblendet)'],
  ['F, F11, Doppelklick', 'Vollbild an / aus'],
  ['L', 'Senderliste (Live TV)'],
  ['N', 'Nächste Folge'],
  ['Esc', 'Vollbild verlassen bzw. Player schließen'],
], [3000, 6026]));
c.push(tip('Dein Passwort wird mit dem Windows-Datenschutz (DPAPI) verschlüsselt gespeichert – nur dein Windows-Konto auf diesem PC kann es lesen. Alle Daten liegen unter %APPDATA%\\Portiva.'));
c.push(bullet([b('Detailseite Filme & Serien: '), t('Wie am Fernseher/Tablet liegt das Szenenbild groß im Hintergrund, rechts oben, nach links und unten weich auslaufend; helle Bilder werden automatisch stärker abgedunkelt, damit die Schrift lesbar bleibt. Hat der Anbieter kein Szenenbild, bleibt der Hintergrund dunkel (früher wurde dann das Hochformat-Cover gestreckt). Mit TMDB-Schlüssel zeigt jede Folge ihr eigenes Vorschaubild und die deutsche Beschreibung. Nach der letzten Folge einer Staffel geht es mit Folge 1 der nächsten Staffel weiter.')]));
c.push(bullet([b('Zurück-Pfeil (ab 1.1.240): '), t('Führt immer genau dorthin zurück, wo du herkamst – mit demselben Reiter (z.B. deine Liste unter „Favoriten & Listen“), derselben Suche und derselben Stelle in langen Film- und Serienlisten. Vorher sprang die Windows-Version zurück auf „Favoriten“ bzw. nach ganz oben.')]));
c.push(bullet([b('Startseite – Reihen verschieben (ab 1.1.237): '), t('„Weiterschauen“, „Zuletzt gesehen“ und „Meine Favoriten“ lassen sich mit der Maus verschieben: Pfeil links/rechts am Rand der Reihe anklicken (erscheint nur, wenn es dort weitergeht), mit gedrückter Maustaste ziehen oder Umschalt + Mausrad. „Alle anzeigen ›“ öffnet die komplette Liste – jetzt auch bei Live TV und den Favoriten.')]));
c.push(bullet([b('Live TV mit Vorschau: '), t('Unter „Live TV“ steht auf jeder Sender-Kachel, was gerade läuft (mit Fortschrittsbalken) und was danach kommt („Danach: 20:15 …“). Kennt der Programmführer einen Sender nicht, holt PowerIPTV die Infos direkt beim Anbieter. Ein Klick auf einen Sender startet rechts die Live-Vorschau (mit Ton, oben 🔇 zum Stummschalten, ✕ zum Schließen) mit Logo, „Jetzt“ samt Restzeit und Beschreibung sowie „Danach“. Nochmal auf denselben Sender klicken, auf das Vorschaubild klicken oder „Vollbild“ öffnet den Player. Die Vorschau stoppt vorher, damit auch Zugänge mit nur einer Verbindung funktionieren. Ist das Fenster sehr schmal, öffnet ein Klick direkt den Player. In der Kategorie-Liste links steht hinter jeder Kategorie die Anzahl der Sender bzw. Titel.')]));
c.push(bullet([b('TV-Guide (EPG): '), t('linke Leiste „TV-Guide“ oder Kachel – Zeitraster wie am Handy (Sprache, Favoriten, Gruppen). Sendung anklicken: Live ansehen, von Beginn an/Catch-up (bei Archiv-Sendern), 🔔 Erinnern. Die Erinnerung erscheint 5 Minuten vorher als Windows-Benachrichtigung und als Hinweis mit „Jetzt ansehen“ (PowerIPTV muss dafür geöffnet sein). In der Senderliste und im Player steht, was gerade läuft und was danach kommt.')]));
c.push(h2('Alle Funktionen wie am Handy'));
c.push(p('Die Windows-Version kann dasselbe wie die Android-App – vieles läuft sogar mit demselben Programmcode (Kindersicherung, FSK, KI-Empfehlungen, Aufnahme-Mitschnitt, Downloads, TV-Guide, Kategorien, Filter).'));
c.push(bullet([b('Aufnahmen: '), t('im TV-Guide „Aufnahme planen“ bzw. „Jetzt aufnehmen“ oder im Live-Player mit dem roten Punkt (Taste R) – Dauer wählen oder bis Sendungsende. Kachel „Aufnahmen“: abspielen, stoppen, löschen, Ordner öffnen. PowerIPTV muss zur Aufnahmezeit geöffnet sein.')]));
c.push(bullet([b('Downloads: '), t('Detailseite „Herunterladen“ (Filme) bzw. Download-Symbol bei jeder Folge. Kachel „Downloads“: Fortschritt, Geschwindigkeit, pausieren/fortsetzen, offline abspielen. Ordner unter Einstellungen → Downloads & Aufnahmen.')]));
c.push(bullet([b('Multi-Screen: '), t('2 oder 4 Sender gleichzeitig. Fenster anklicken = dessen Ton; „Wechseln“ = anderer Sender. Das Stream-Limit des Zugangs wird beachtet wie am Handy („Pausiert (Limit des Zugangs)“, „Streams: x / y“).')]));
c.push(bullet([b('KI-Empfehlungen: '), t('Einstellungen → Dienste → „Mit ChatGPT anmelden“ (oder OpenAI-Schlüssel eintragen), dann Kachel „KI-Empfehlungen“.')]));
c.push(tip('So findet die KI passende Titel (ab 1.1.227): Schreib deinen Wunsch frei ins Feld, z.B. „Serie über Drogenkartelle, auf Deutsch“ oder „lustiger Film für einen Abend zu zweit“. ChatGPT nennt aus seinem Wissen rund 40 passende Titel (mit Original- und deutschem Titel), PowerIPTV sucht sie dann in deinem kompletten Angebot – auch wenn der Anbieter Zusätze wie „# DE“ oder „[4K]“ anhängt. Oben stehen alle, die du sofort schauen kannst (antippen = Detailseite), darunter einige weitere, die passen würden, die dein Anbieter aber nicht hat. Sprache: Standard ist die deutsche Fassung, wenn es sie gibt; schreibst du „auf Englisch“ oder „auf Deutsch“, werden nur Fassungen in dieser Sprache gezeigt. Schon Gesehenes wird nicht empfohlen.'));
c.push(tip('Mit ChatGPT anmelden (Handy, Tablet, Windows; TV-Stick nur mit installiertem Browser): Einstellungen → Dienste → KI-Empfehlungen → „Mit ChatGPT anmelden“. Der Browser öffnet die ChatGPT-Anmeldung, du bestätigst die Freigabe, danach springt es zurück zu PowerIPTV (Windows: Browser-Tab schließen). Die KI-Empfehlungen laufen dann über dein ChatGPT-Abo (Plus oder Pro) – kein API-Schlüssel, keine Extra-Kosten; die Nutzung zählt zum Kontingent deines Abos. Darunter lässt sich das Modell wählen, „Testen“ prüft die Verbindung, „Abmelden“ trennt sie. Die Anmeldung gilt nur für dieses Gerät und kommt nicht in Sicherungen. Übertragen werden wie bisher nur Titel aus Verlauf, Favoriten und Katalog – nie Zugangsdaten. Samsung-TV, iPhone, Fire TV (Vega) und Receiver haben keine KI-Empfehlungen bzw. keinen Browser für die Anmeldung.'));
c.push(bullet([b('Kindersicherung: '), t('PIN festlegen, Erwachseneninhalte automatisch sperren, einzelne Kategorien sperren, Einstellungen schützen – gesperrte Inhalte sind überall ausgeblendet (Listen, Suche, Verlauf, Favoriten, TV-Guide) und nur mit PIN erreichbar.')]));
c.push(bullet([b('Zuletzt gesehen ohne Erwachseneninhalte: '), t('Sender, Filme und Serien für Erwachsene (am Namen oder an der Kategorie erkannt, z. B. „XXX“, „Adult“, „18+“) werden auf allen Geräten nie in „Zuletzt gesehen“ gespeichert – auch ohne Kindersicherung. Bereits vorhandene Einträge werden automatisch entfernt.')]));
c.push(bullet([b('VPN & Sicherheit: '), t('WireGuard-Konfiguration (.conf) importieren und verbinden (einmalig „WireGuard für Windows“ installieren; Windows fragt beim Verbinden nach Administrator-Rechten). Kill-Switch blockiert ohne VPN Login, Listen, Bilder und Streams. Externe VPNs (NordVPN, Surfshark …) werden erkannt. Startseite oben: „VPN aktiv“ / „Kein VPN“ (am Handy im Hochformat als kleines Schutzschild mit „VPN“: rot = kein VPN, grün = aktiv).')]));
c.push(bullet([b('Favoriten & Listen: '), t('eigene Listen anlegen, umbenennen, löschen. Rechtsklick auf jeden Titel: Favorit, „Zu Liste hinzufügen …“, gesehen markieren, per WhatsApp teilen (nur der Titel, nie der Stream-Link).')]));
c.push(bullet([b('Player-Extras: '), t('Favorit-Herz, Aufnahme (R), zurück zum vorherigen Sender (B), Sleep-Timer und Untertitel im Zahnrad-Menü, „Intro überspringen“ (lernt wie am Handy aus deinem Vorspulen), Vorschaubilder beim Spulen, Auf Fernseher übertragen (Chromecast / Android TV im Heimnetz).')]));
c.push(bullet([b('Sichern & Wiederherstellen: '), t('Einstellungen → Sichern & Wiederherstellen. Gleiches Dateiformat wie die Handy-App: eine Handy-Sicherung kann am PC eingespielt werden (Zugänge, Favoriten & Listen, Verlauf, Weiterschauen, Kindersicherung, Kategorien, Schlüssel) – und umgekehrt.')]));
c.push(bullet([b('FSK: '), t('mit TMDB-Schlüssel (Einstellungen) die offizielle deutsche Freigabe sowie deutsche Beschreibung und Genres, sonst die Angaben des Anbieters.')]));
c.push(bullet([b('Zugänge: '), t('bearbeiten (Stift) und löschen wie am Handy; Passwörter mit dem Windows-Datenschutz verschlüsselt.')]));
c.push(bullet([b('Update: '), t('Kachel „Update“ neben „Einstellungen“ – ein Klick: sucht bei GitHub, lädt das neue Setup und installiert es (PowerIPTV schließt sich dafür kurz). Zusätzlich automatische Prüfung alle 24 Stunden.')]));

// 15 Samsung Smart TV (Tizen)
c.push(new Paragraph({ children: [new PageBreak()] }));
c.push(h1('15. PowerIPTV für Samsung Smart TV (Tizen)'));
c.push(p('Für Samsung-Fernseher ab Baujahr 2018 (Tizen 4.0, z. B. UE49NU8009) gibt es eine eigene App mit dem Samsung-Videoplayer des Fernsehers. Sie wird einmalig vom PC aus installiert. Samsung erlaubt Apps außerhalb des Samsung-Stores nur mit einem eigenen, kostenlosen Samsung-Zertifikat, das an deinen Fernseher gebunden ist.'));
c.push(h2('Was die TV-Version kann'));
c.push(p('Zugänge (Xtream/M3U, mehrere Benutzer), Live TV, Filme und Serien mit Kategorien und Sprachauswahl, Favoriten, Verlauf, Weiterschauen, TV-Guide mit Catch-up und Erinnerungen, Suche, Kindersicherung, KI-Empfehlungen, eigene Listen, Tonspur, Untertitel, Bildformat, Sleep-Timer, nächste Folge und „Intro überspringen“. Nicht möglich auf dem Fernseher: Aufnahmen, Downloads, VPN und Multi-Screen.'));
c.push(tip('Ton: Samsung-Fernseher ab 2018 können kein DTS mehr abspielen. Hat ein Film mehrere Tonspuren, mit der grünen Taste eine andere wählen (z. B. AC3).'));
c.push(h2('1. Software am PC installieren'));
c.push(step([b('Tizen Studio herunterladen: '), t('https://developer.tizen.org/development/tizen-studio/download (Variante „with IDE installer“ für Windows, Mac oder Linux) und installieren.')], 'n6'));
c.push(step([b('Samsung-Anleitung (falls nötig): '), t('https://developer.samsung.com/smarttv/develop/getting-started/setting-up-sdk/installing-tv-sdk.html')], 'n6'));
c.push(step('Im Package Manager unter „Extension SDK“ installieren: „TV Extensions-4.0“ (oder neuer) und „Samsung Certificate Extension“.', 'n6'));
c.push(h2('2. Entwicklermodus am Fernseher'));
c.push(step('PC und Fernseher ins selbe Heimnetz. IP-Adresse des PCs notieren (Windows: Eingabeaufforderung → ipconfig → IPv4-Adresse).', 'n7'));
c.push(step('Am Fernseher Home drücken → „Apps“ öffnen → auf der Fernbedienung 1 2 3 4 5 eingeben.', 'n7'));
c.push(step('„Developer mode“ auf „On“ stellen, die IP-Adresse des PCs eintragen, OK.', 'n7'));
c.push(step('Fernseher neu starten (Ein/Aus-Taste gedrückt halten oder kurz vom Strom trennen).', 'n7'));
c.push(step('IP-Adresse des Fernsehers notieren: Einstellungen → Allgemein → Netzwerk → Netzwerkstatus → IP-Einstellungen.', 'n7'));
c.push(h2('3. Verbinden und Zertifikat erstellen (einmalig)'));
c.push(step('Tizen Studio → Tools → Device Manager → Remote Device Manager → „+“ → IP des Fernsehers eintragen → Verbindung einschalten.', 'n8'));
c.push(step('Tools → Certificate Manager → „+“ → Samsung → TV → Profilname „PortivaTV“.', 'n8'));
c.push(step('Neues Author-Zertifikat anlegen (Name, Passwort) und mit dem kostenlosen Samsung-Konto anmelden.', 'n8'));
c.push(step('Neues Distributor-Zertifikat, Stufe „Public“ – die DUID des verbundenen Fernsehers wird automatisch eingetragen → Fertig.', 'n8'));
c.push(h2('4. App signieren und installieren'));
c.push(step('Auf GitHub unter „Releases“ die neueste Version öffnen und „PowerIPTV-Tizen-v1.1.X.zip“ herunterladen und entpacken.', 'n9'));
c.push(step('Eingabeaufforderung im entpackten Ordner „PowerIPTV-Tizen“ öffnen (das Programm „tizen“ liegt in tizen-studio\\tools\\ide\\bin).', 'n9'));
c.push(step([b('Signieren: '), t('tizen package -t wgt -s PortivaTV')], 'n9'));
c.push(step([b('Installieren: '), t('tizen install -n Portiva.wgt -s <IP-des-Fernsehers>:26101')], 'n9'));
c.push(step('Fertig – „PowerIPTV“ erscheint am Fernseher unter „Apps“. Beim ersten Start den Zugang einrichten (OK auf einem Feld öffnet die Fernseher-Tastatur).', 'n9'));
c.push(p('Startseite: unter den großen Kacheln stehen „Weiterschauen“ sowie getrennt „Live TV – zuletzt gesehen“, „Filme – zuletzt gesehen“ und „Serien – zuletzt gesehen“. Serienseite: jede Folge mit Bild und kurzer Inhaltsangabe. Liefert der Anbieter keine (oder nur englische), holt PowerIPTV deutsche Beschreibungen und Folgenbilder von TMDB – dafür unter Einstellungen → „Folgen-Beschreibungen (TMDB)“ den kostenlosen TMDB-Schlüssel eintragen. Einfacher: Ist der Schlüssel am Handy oder PC hinterlegt, übernimmt der Fernseher ihn automatisch beim „Synchronisieren“.'));
c.push(p('Sprache der Kategorien (Live TV, Filme, Serien): oben links steht das Auswahlfeld „Sprache  Alle ▾“. OK öffnet die Liste aller Sprachen (DE, EN, TR …) – danach zeigt die Liste nur Kategorien dieser Sprache; „Alle Sprachen“ zeigt wieder alles.'));
c.push(h2('Fernbedienung'));
c.push(table(['Taste', 'Funktion'], [
  ['Pfeile / OK / Zurück', 'Bedienen; auf der Startseite fragt Zurück, ob PowerIPTV beendet werden soll'],
  ['▶❚❚, ■, ⏪ ⏩', 'Pause/Weiter, Stopp, 30 Sekunden zurück/vor'],
  ['← / → (Leiste aus)', 'Film/Serie 10 Sekunden zurück/vor'],
  ['CH+ / CH− oder ↑ / ↓', 'Sender umschalten; 0–9 = Sendernummer direkt'],
  ['Rot / Grün / Gelb / Blau', 'Favorit / Tonspur (TV-Guide, Sortieren) / Untertitel (Kategorie-Menü) / Bildformat'],
  ['CH LIST, INFO, GUIDE', 'Senderliste, Infoleiste, Programm des Senders'],
], [3000, 6000]));
c.push(h2('Updates'));
c.push(p('Eigene Listen: OK auf einem Sender, Film oder einer Serie lange gedrückt halten (oder die blaue Taste) → „Zu Liste hinzufügen …“ → „Neue Liste anlegen“ oder eine vorhandene Liste wählen (✓ = schon drin, nochmal OK nimmt den Titel wieder heraus). Die Listen stehen auf der Seite „Favoriten & Listen“: Rot = aus der Liste entfernen, Grün = neue Liste, Gelb = Liste umbenennen oder löschen. Oben auf der Seite stehen außerdem die Knöpfe „⟳ Synchronisieren“ und „＋ Neue Liste“ (siehe Kapitel 10). Auf der Detailseite eines Films/einer Serie gibt es dafür den Knopf „☰ Zu Liste“. Gilt genauso für die Fire-TV-Vega-App.'));
c.push(p('Ab Version 1.1.167 aktualisiert sich PowerIPTV auf dem Samsung-TV selbst – ohne PC: Alle 6 Stunden (oder über die Kachel „Update“ → „Nach Updates suchen“) lädt die App eine neue Version der Oberfläche von GitHub, prüft deren digitale Unterschrift und startet sie beim nächsten Öffnen. Auf der Update-Seite geht es mit „Jetzt neu starten“ sofort; auf der Startseite steht dann „Update bereit“. Ohne gültige Unterschrift wird nichts übernommen. Startet eine neue Version zweimal hintereinander nicht richtig, nimmt PowerIPTV automatisch wieder die installierte Version.'));
c.push(p('Einmalig nötig: Version 1.1.167 (oder neuer) noch einmal wie oben (Schritt 4) vom PC aufspielen – sie enthält die „Startrampe“ für die Selbst-Aktualisierung. Danach braucht es den PC nur noch, wenn sich die App-Grundlage ändert (z.B. neue Berechtigungen); das zeigt die Update-Seite dann ausdrücklich an. Zugänge, Favoriten und Verlauf bleiben immer erhalten. Gilt genauso für die Fire-TV-App mit Vega OS.'));
c.push(tip('Die Zertifikat-Dateien (author.p12, distributor.p12) gut aufheben und nie weitergeben. Mit einem neuen Zertifikat muss die App vorher deinstalliert werden.'));

// 16 PowerIPTV Link
c.push(new Paragraph({ children: [new PageBreak()] }));
c.push(h1('16. PowerIPTV Link: Zugang übertragen & an Gerät senden'));
c.push(p('PowerIPTV-Geräte im selben WLAN arbeiten zusammen – ohne Konto, ohne Cloud, ohne Chromecast. Übertragen wird immer nur der eine Zugang, den du auswählst.'));
c.push(h2('Zugang auf Handy/Tablet übertragen (mit Kamera)'));
c.push(step('Am Gerät mit dem Zugang: Benutzer wechseln („Wer schaut?“) → beim gewünschten Zugang auf das QR-Symbol (links neben Stift und Mülleimer) tippen. Der Code erscheint groß; schließen mit dem Kreuz oder durch Tippen daneben.', 'n10'));
c.push(step('Am neuen Handy/Tablet: Benutzer wechseln → „Neuer Zugang“ → „QR-Code scannen“ → Code scannen. Fertig – der Zugang ist eingerichtet und aktiv.', 'n10'));
c.push(h2('Zugang auf TV-Stick, Fernseher oder PC übertragen (ohne Kamera)'));
c.push(step('Am TV-Stick / Android TV: Benutzer wechseln → „Neuer Zugang“ → „Vom anderen Gerät empfangen“. Samsung-TV: Benutzer wechseln → „Vom Handy empfangen“. Windows: Zugänge → „Vom Handy empfangen“. Enigma2-Receiver: PowerIPTV → Benutzer wechseln → ganz oben „Zugang vom Handy empfangen“. Es erscheint ein QR-Code, darunter IP-Adresse und Code.', 'n11'));
c.push(step('Am Handy: Benutzer wechseln → beim gewünschten Zugang auf das QR-Symbol tippen → „Auf Receiver / TV übertragen (QR scannen)“ → den Code am Receiver/TV scannen. Fertig – der Receiver übernimmt Zugang und Passwort automatisch und schaltet darauf um.', 'n11'));
c.push(tip('Ohne Kamera (Windows-PC, TV-Stick, Samsung-TV) oder wenn das Scannen nicht klappt: beim Zugang „Code eingeben“ wählen und die am Receiver angezeigte IP-Adresse und den 6-stelligen Code eintragen. Den gleichen Zugang zweimal zu übertragen legt ihn nicht doppelt an.'));
c.push(step('Der Zugang erscheint sofort auf dem TV und wird aktiviert. Beim Samsung-TV dauert es einige Sekunden (der Fernseher holt den Zugang beim Handy ab – PowerIPTV am Handy so lange geöffnet lassen).', 'n11'));
c.push(tip('Der QR-Code eines Zugangs enthält die Zugangsdaten – nur dir selbst zeigen. Lokale M3U-Dateien lassen sich nicht übertragen (dort fehlt das QR-Symbol).'));
c.push(tip('Passiert nach dem Scannen nichts? Ab 1.1.177 sagt das Handy, woran es liegt: Handy nicht im WLAN (mobile Daten), ein VPN am Handy ist aktiv, oder das Gerät ist nicht erreichbar – mit den Adressen beider Geräte. Beginnen sie unterschiedlich (z.B. Handy 192.168.…, Stick 10.50.…), hängen die Geräte in verschiedenen Netzen. In Hotel-, Firmen- und Gast-WLANs dürfen Geräte oft nicht miteinander sprechen: dann den TV-Stick kurz mit dem Hotspot des Handys verbinden, Zugang übertragen und den Stick wieder ins normale WLAN zurückschalten – oder den Zugang am Stick von Hand eintragen.'));
c.push(h2('Wiedergabe an ein anderes Gerät senden'));
c.push(step('Im Player oben auf das Übertragen-Symbol (wie bei Chromecast) oder das Fernseher-Symbol „An Gerät senden“ tippen (Samsung-TV: Knopf „📲 Senden“). Das Fenster bleibt offen, bis du es schließt – auch wenn die Suche etwas dauert.', 'n12'));
c.push(tip('Wird ein Gerät nicht gefunden: Alle Geräte müssen im selben Heimnetz hängen – WLAN oder LAN-Kabel ist egal. Klappt die automatische Suche trotzdem nicht, im Fenster „An Gerät senden“ unten die IP-Adresse des Geräts eingeben und „Verbinden“ drücken (Samsung-TV: „＋ Gerät per IP-Adresse …“). Das Gerät wird gemerkt und beim nächsten Mal automatisch angezeigt.'));
c.push(step('Unter „PowerIPTV-Geräte“ erscheinen alle Geräte mit geöffnetem PowerIPTV im Heimnetz (TV-Stick, Tablet, Handy, Windows-PC) → Gerät wählen. Darüber stehen wie bisher Chromecast-Geräte.', 'n12'));
c.push(step('Der Film läuft dort an derselben Stelle weiter (Live TV: derselbe Sender), hier wird gestoppt. Der Enigma2-Receiver wartet dafür, bis der Film geladen und spulbar ist, springt dann an die Stelle und prüft, ob es geklappt hat (unten erscheint „▶ Weiter ab 30:00“) – das kann ein paar Sekunden dauern.', 'n12'));
c.push(tip('Sicherheit: PowerIPTV Link nimmt nur Anfragen aus deinem eigenen Heimnetz an (Router-Adressen wie 192.168.x.x, 10.x.x.x). Webseiten im Browser können keine Befehle schicken. Nach 5 falschen Codes ist das anfragende Gerät für 10 Minuten gesperrt („Zu viele falsche Codes“), damit niemand den Code durchprobieren kann. Angenommen werden nur echte Stream-Adressen (http/https). Der Zugangs-QR und die Passwort-Eingabe sind am Android-Gerät vor Bildschirmfotos und der Vorschau unter „Zuletzt verwendet“ geschützt.'));
c.push(tip('PowerIPTV muss auf dem Zielgerät geöffnet sein (Android ab Version 10 erlaubt Apps im Hintergrund nicht, sich selbst zu öffnen). Samsung-Fernseher können senden, aber nichts empfangen. Windows fragt beim ersten Mal nach der Firewall – „Zulassen“ wählen.'));

// 17 iPhone & iPad
c.push(new Paragraph({ children: [new PageBreak()] }));
c.push(h1('17. PowerIPTV für iPhone & iPad'));
c.push(p('Die iOS-Version nutzt denselben Player wie Android und Windows: VLC. Damit laufen auch DTS-, AC3- und MKV-Filme. Sie kann Zugänge (auch per QR-Code), Live TV, Filme und Serien mit Sprachauswahl, Weiterschauen, Favoriten und eigene Listen (lange auf einen Sender, Film oder eine Serie drücken → „Zu Liste hinzufügen …“; verwalten unter „Favoriten & Listen“ mit ＋ und ⋯), Suche, TV-Guide mit Catch-up, Player mit Helligkeit/Lautstärke, Seitenverhältnis, Geschwindigkeit, Untertiteln und Einstellungsleiste sowie „An Gerät senden“.'));
c.push(tip('Apple erlaubt Apps außerhalb des App Stores nur mit einer Apple-ID-Signatur. Mit einer kostenlosen Apple-ID läuft die App 7 Tage und muss dann neu aufgespielt werden (Zugänge bleiben erhalten). Mit einem Apple-Entwicklerkonto (99 €/Jahr) gilt sie 1 Jahr.'));
c.push(h2('Installation mit Sideloadly (Windows oder Mac)'));
c.push(step('Am PC: Sideloadly von https://sideloadly.io herunterladen und installieren. Unter Windows zusätzlich iTunes und iCloud von der Apple-Webseite (nicht aus dem Microsoft Store).', 'n13'));
c.push(step('Auf GitHub unter „Releases“ die neueste Version öffnen und „Portiva-iOS-v1.1.X.ipa“ herunterladen.', 'n13'));
c.push(step('iPhone/iPad per Kabel anschließen, entsperren und „Vertrauen“ bestätigen.', 'n13'));
c.push(step('Sideloadly öffnen, die .ipa hineinziehen, deine Apple-ID eintragen und „Start“ klicken.', 'n13'));
c.push(step('Am iPhone: Einstellungen → Datenschutz & Sicherheit → Entwicklermodus einschalten (iOS 16+, Neustart). Danach Einstellungen → Allgemein → VPN & Geräteverwaltung → deine Apple-ID → „Vertrauen“.', 'n13'));
c.push(step('PowerIPTV öffnen. Beim ersten Start fragt iOS nach „Lokales Netzwerk“ – erlauben (für QR-Übertragung und „An Gerät senden“).', 'n13'));
c.push(p('Zugang am schnellsten: Benutzer wechseln → „+“ → „QR-Code scannen“ und am anderen Gerät beim Zugang auf das QR-Symbol tippen.'));

// 18
c.push(h1('18. PowerIPTV für die neuen Fire TV Sticks (Vega OS)'));
c.push(p('Amazon hat bei den neuen Sticks Android durch das eigene Betriebssystem „Vega OS“ ersetzt. Betroffen sind der Fire TV Stick 4K Select, der Fire TV Stick HD (2026), der Fire TV Stick 4K (2026) und alle kommenden Sticks. Dort laufen keine APKs und es gibt kein „Apps unbekannter Herkunft“ mehr. Deshalb gibt es eine eigene Version: „Portiva-FireTV-Vega-v1.1.X.vpkg“ (auf GitHub im Ordner „Fire TV Vega“, im Release mit „🆕 NEUE Amazon Fire TV Sticks“ gekennzeichnet).'));
c.push(tip('Welcher Stick? Einstellungen → Mein Fire TV → Info. Steht dort „Fire OS“, nimm die normale APK (Kapitel 2). Steht dort „Vega OS“, nimm diese Version.'));
c.push(p('Die Oberfläche ist dieselbe wie beim Samsung-Fernseher (Fernbedienung, Live-TV-Infoleiste, EPG, Favoriten, PowerIPTV Link). Das Bild kommt vom Hardware-Player des Sticks. Aufnahmen, Downloads, VPN und Mehrfachbildschirm gibt es dort nicht.'));
c.push(h2('Einmalig: Amazon-Entwicklerkonto & Vega-Werkzeug'));
c.push(step('Kostenloses Amazon-Entwicklerkonto auf developer.amazon.com anlegen und das Appstore-Entwicklerprofil vollständig ausfüllen (ohne Bank-/Steuerdaten). Ohne vollständiges Profil klappt der Entwicklermodus nicht.', 'n14'));
c.push(step('Am PC (Windows mit WSL/Ubuntu, Linux oder Mac) das Vega-Werkzeug installieren: curl -fsSL https://sdk-installer.vega.labcollab.net/get_vvm.sh | bash und danach source ~/vega/env.', 'n14'));
c.push(step('Anmelden: vega devmode login → den angezeigten Code auf amazon.com/code bestätigen.', 'n14'));
c.push(h2('Entwicklermodus am Stick einschalten'));
c.push(step('Am Stick: Einstellungen → Mein Fire TV → Info → 7-mal auf den Gerätenamen drücken („Du bist jetzt Entwickler“).', 'n15'));
c.push(step('Zurück → Entwickleroptionen → Entwicklermodus → Weiter. Der Fernseher zeigt einen 6-stelligen Code (gilt ca. 5 Minuten).', 'n15'));
c.push(step('Am PC: vega devmode enable-device --code <Code>. Der Stick startet neu.', 'n15'));
c.push(step('Entwickleroptionen → Verbindungsart „Netzwerk“ wählen (oder per USB-Kabel verbinden). Prüfen mit: vega device list (zeigt die Seriennummer).', 'n15'));
c.push(h2('PowerIPTV installieren & aktualisieren'));
c.push(step('Auf GitHub unter „Releases“ die Datei „Portiva-FireTV-Vega-v1.1.X.vpkg“ herunterladen.', 'n16'));
c.push(step('Installieren: vega device -d <Seriennummer> install-app --packagePath Portiva-FireTV-Vega-v1.1.X.vpkg', 'n16'));
c.push(step('Starten: über die Kachel „PowerIPTV“ bei den Apps (ggf. nach einem Neustart) oder vega device -d <Seriennummer> launch-app --appName app.portiva.firetv.main', 'n16'));
c.push(step('Zugang am bequemsten per „Vom Handy empfangen“ einrichten (Kapitel 16).', 'n16'));
c.push(tip('Updates genauso installieren – Zugänge und Favoriten bleiben erhalten. Die App zeigt unter „Update“, wenn es eine neue Version gibt.'));
c.push(tip('Hinweis: Diese Version ist neu und noch nicht auf jedem Stick erprobt. Klappt ein Sender oder Film nicht, im Anbieter-Portal bzw. in den Einstellungen das Live-Format „HLS (m3u8)“ wählen; MKV-Filme mit DTS-Ton spielen die neuen Sticks evtl. ohne Ton ab.'));

// 19
c.push(h1('19. PowerIPTV für Enigma2-Receiver (.ipk)'));
c.push(p('Für Sat-/Kabel-Receiver mit Enigma2 (z. B. VU+, Dreambox, Gigablue, Octagon, Zgemma mit OpenATV, OpenPLi oder VTi) gibt es PowerIPTV als Plugin: Datei „PowerIPTV-Enigma2.ipk“ im Release (Quellcode im Ordner „Enigma IPK“).'));
c.push(h2('Installieren'));
c.push(step('Die Datei „PowerIPTV-Enigma2.ipk“ am PC herunterladen.', 'n17'));
c.push(step('Mit einem FTP-Programm (z. B. FileZilla; Adresse = IP des Receivers, Benutzer „root“, Passwort meist leer oder das des Images) in den Ordner /tmp des Receivers kopieren.', 'n17'));
c.push(step('Am Receiver: Menü → Plugins → „Lokale Erweiterungen installieren“ (je nach Image grüne/blaue Taste) und die Datei wählen. Alternativ per Telnet/SSH: opkg install /tmp/PowerIPTV-Enigma2.ipk', 'n17'));
c.push(tip('Nach dem Neustart der Oberfläche steht PowerIPTV direkt im Hauptmenü (MENU-Taste) – zusätzlich wie gewohnt unter Menü → Plugins.'));
c.push(step('GUI neu starten (Menü → Standby/Neustart → GUI neu starten).', 'n17'));
c.push(step('Menü → Plugins → PowerIPTV öffnen und den Zugang eintragen (Xtream Codes oder M3U-Link). OK bzw. Gelb öffnet die Bildschirmtastatur, Grün prüft und speichert.', 'n17'));
c.push(h2('Bedienung (mit der Fernbedienung)'));
c.push(bullet('Startseite wie bei den anderen Geräten: drei große Bild-Kacheln Live TV, Filme, Serien und darunter Weiterschauen, Suche, TV-Guide, Favoriten, Zuletzt gesehen, Benutzer wechseln, Vom Handy empfangen, Einstellungen, Update und Playlist aktualisieren. Pfeiltasten wählen, OK öffnet. Rot = Benutzer, Grün = Einstellungen, Blau = Suche.'));
c.push(bullet('Synchronisieren: Kachel „Favoriten“ → „⟳ Synchronisieren (mit Handy, PC, TV …)“. Gleicht Favoriten, eigene Listen und Weiterschauen mit allen Geräten im Heimnetz ab, auf denen derselbe Zugang eingerichtet ist (siehe Kapitel 10). Der Receiver kann auch selbst von den anderen Geräten angefragt werden.'));
c.push(bullet('Mediathek (Kachel „Mediathek“): Sender wählen (ARD, ZDF, Arte, 3sat, dritte Programme …) oder „Suchen …“ bzw. BLAU, dann erscheinen die Sendungen – neueste zuerst; rechts stehen Thema, Sendezeit, Länge und Beschreibung. OK spielt ab, bei angefangenen Sendungen mit „Weiterschauen ab …“. Die Startseite hat dafür jetzt 6 kleine Kacheln pro Reihe.'));
c.push(bullet('Kategorien: oben „♥ Favoriten“, darunter „Sprache: …“ (OK öffnet die Auswahl, z. B. DE – dann erscheinen nur Kategorien mit „DE“ davor, keine wie „BRASIL“ oder „IRAN“; auch „Alle“ zeigt dann nur deutsche Titel), deine eigenen Listen (☰), „Zuletzt gesehen“ und „Alle“. Rot = Kategorie mit PIN sperren/entsperren (Kindersicherung), Grün = Live-Kategorie als Bouquet in die normale Senderliste des Receivers übernehmen.'));
c.push(bullet('Filme und Serien erscheinen als Poster-Kacheln wie in der App (4 × 2 pro Seite, darunter Titel und Bewertung). Rechts daneben stehen – wie auf der Detailseite der App – Infos zum gewählten Titel: Genre, Erscheinungsdatum, Laufzeit, Bewertung, Regie, Handlung, Besetzung und ggf. „Weiterschauen ab …“. Pfeiltasten bewegen den leuchtenden Rahmen, CH+/CH− blättern seitenweise, OK öffnet. Unten stehen Titel, Jahr, Bewertung und die Position (z. B. 8 / 4092). Umschalten auf die Liste: MENU → „Ansicht: als Liste“ oder in den Einstellungen.'));
c.push(bullet('Hinter Titel und Infos rechts erscheint – wie auf der Detailseite der App – das Szenenbild des gewählten Films bzw. der Serie, abgedunkelt und nach unten weich auslaufend, damit die Handlung gut lesbar bleibt. Liefert der Anbieter kein Szenenbild, bleibt das Feld wie gewohnt dunkel.'));
c.push(bullet('In den Listen: rechts Jetzt/Weiter (Sender) bzw. Handlung, Genre, Bewertung (Filme). Rot = Sortieren, Gelb = Favorit, Blau = Filtern, MENU = mehr (Zu Liste hinzufügen – neue Liste anlegen oder vorhandene wählen, auch für Sender; Film herunterladen auf Festplatte/USB, Programm), INFO = Programm des Senders.'));
c.push(bullet('Live TV: Beim Umschalten erscheint unten die Info-Leiste mit Senderlogo, Name, Uhrzeit, „Jetzt“ mit Fortschrittsbalken und „Weiter“. Hoch/Runter bzw. CH+/CH- = Sender wechseln, Rot = letzter Sender, Gelb = Favorit, Blau = an ein anderes PowerIPTV-Gerät senden.'));
c.push(bullet('Neues Design: dunkle Glas-Optik mit Bild-Kacheln, leuchtendem Auswahlrahmen und Symbolen. In der Senderliste läuft nach kurzem Verweilen rechts oben eine Live-Vorschau des markierten Senders, darunter Jetzt/Danach mit Fortschrittsbalken. Filme und Serien zeigen das Cover. Die Vorschau lässt sich in den Einstellungen („Live-Vorschau in der Senderliste“) abschalten; beim Verlassen der Liste läuft wieder das vorherige Programm.'));
c.push(bullet('Zoom-Effekt: Läuft ein Sender in der Vorschau und du drückst OK, zieht das kleine Bild flüssig zum Vollbild auf – ohne neue Verbindung. Beim Verlassen des Players schrumpft es wieder ins kleine Fenster, und die Liste steht auf dem Sender, den du zuletzt gesehen hast.'));
c.push(bullet('Verbindungsschutz (wichtig bei Zugängen mit 1–2 Verbindungen): Es ist immer nur ein Stream offen. Vor jedem Wechsel wird der alte geschlossen und kurz gewartet, schnelles Blättern oder Zappen verbindet nur den Sender, auf dem man stehen bleibt (Vorschau höchstens alle 3 Sekunden). Läuft der Sender schon in der Vorschau, übernimmt der Vollbild-Player ihn ohne neue Verbindung. Auch mit nur einer Verbindung funktioniert die Vorschau. Ist die Verbindung woanders belegt (z. B. schaut jemand auf dem Handy), wartet die Vorschau und prüft alle 10 Sekunden, ob sie wieder frei ist.'));
c.push(bullet('OK im Live TV öffnet rechts die Senderliste; Grün „EPG aktualisieren“ lädt das Programm neu. EXIT schließt die Liste wieder.'));
c.push(bullet('INFO im Live TV zeigt das ganze Programm des Senders. Sendungen mit ► kann man nachträglich ansehen (Catch-up), wenn der Anbieter ein Archiv hat.'));
c.push(bullet('Filme und Folgen: Stelle wird gemerkt (Kachel „Weiterschauen“), die nächste Folge startet automatisch. Tonspur (AUDIO) und Untertitel (TEXT) wie beim Receiver gewohnt.'));
c.push(bullet('Zugänge: Kachel „Vom Handy empfangen“ oder „Benutzer wechseln“ → ganz oben „Zugang vom Handy empfangen“ zeigt einen QR-Code mit IP-Adresse und Code – in der PowerIPTV-App beim Zugang „Auf Receiver / TV übertragen“ wählen und scannen (oder IP + Code eingeben), der Zugang wird übertragen und aktiviert. In „Benutzer wechseln“ zeigt Blau den Zugang als QR-Code für ein anderes Gerät (nur dir selbst zeigen – enthält die Zugangsdaten).'));
c.push(bullet('PowerIPTV Link: Handy, Tablet oder PC finden den Receiver automatisch im Heimnetz („An Gerät senden“) und spielen den laufenden Film/Sender dort weiter – egal ob der Receiver per LAN-Kabel oder WLAN am Router hängt. Die Adresse des Receivers steht unten auf der Portiva-Startseite (z.B. „PowerIPTV Link: 192.168.178.40“). Findet die Suche ihn nicht (z.B. anderer Netzbereich), im Fenster „An Gerät senden“ diese IP-Adresse eintragen und „Verbinden“ drücken – sie wird gemerkt. Der Empfang läuft ab dem ersten Öffnen des Plugins, ein Neustart des Receivers ist nicht nötig.'));
c.push(bullet('Einstellungen: Player, Live-TV-Format, Gerätename, PIN der Kindersicherung, Erwachseneninhalte automatisch sperren, automatische Update-Prüfung. Kachel „Update“ installiert neue Versionen direkt von GitHub und startet die Oberfläche neu.'));
c.push(p('Nicht auf dem Receiver: Multi-Screen, Bild-in-Bild, VPN, Vorschaubilder beim Spulen und KI-Empfehlungen – dafür ist die Receiver-Hardware nicht gedacht.'));
c.push(tip('Ruckelt ein Sender oder fehlt Bild/Ton: Einstellungen → Player „exteplayer3 (5002)“ wählen (dafür das Paket ServiceApp aus dem Image-Feed installieren) oder Live-TV-Format „HLS (m3u8)“ probieren.'));

c.push(h2('Player auf Android: Standard-Player mit FFmpeg'));
c.push(p('Seit Version 1.1.117 spielt die Android-App Live TV, Filme und Serien standardmäßig mit dem Standard-Player (ExoPlayer) plus FFmpeg-Erweiterung – dieselbe Technik wie bei IPTV Smarters. Er startet schnell, spult flüssig und kann jetzt auch AC3-/DTS-Ton und SD-Sender (MPEG-2). Nur wenn ein Titel trotzdem nicht läuft, wechselt die Einstellung „Automatisch“ von selbst zum VLC-Player. Unter Einstellungen → Player lässt sich weiterhin „Immer VLC“ wählen.'));
c.push(p('Spulen über den Zeitstreifen: Der Film springt direkt an die gewählte Stelle. Vorschaubilder beim Ziehen gibt es in der Einstellung „Automatisch“ nur noch, wenn dein Zugang eine zweite Verbindung frei hat – bei nur einer Verbindung würde der Film sonst fürs Spulen angehalten und neu verbunden (das dauerte bis zu 20 Sekunden). Multi-Screen: In der Senderauswahl lässt sich jetzt die Sprache (z. B. DE) wählen.'));
c.push(h2('Bild & Verbindung: Mobile Daten, Bildschärfe'));
c.push(bullet([b('Mobile-Daten-Modus (Android, iPhone): '), t('erkennt selbst, ob du über Mobilfunk schaust. Dann nimmt die App die SD-Version eines Senders (z. B. „RTL“ statt „RTL FHD“, falls dein Anbieter beide hat) und bei mehrstufigen Streams die kleinere Stufe; Vorschaubilder beim Spulen entfallen. Im WLAN bleibt immer die volle Qualität. Einstellungen → Bild & Verbindung: Automatisch / Immer an / Aus.')]));
c.push(bullet([b('Automatische Rettung bei Abbrüchen (alle Geräte, auch Enigma2): '), t('Bricht ein Stream ab oder bleibt das Bild stehen (Live: wenn 12 Sekunden lang kein neues Bild kommt – auch wenn der Ton weiterläuft), verbindet PowerIPTV selbst neu. Hängt der Standard-Player intern („ERROR_CODE_TIMEOUT“), startet er sich neu; passiert das beim selben Sender noch einmal, übernimmt automatisch VLC (Filme an derselben Stelle). Hilft das bei einem Live-Sender nicht, probiert PowerIPTV das andere Format (TS bzw. HLS) und danach – falls in der Senderliste vorhanden – einen Ausweich-Sender gleichen Namens, z.B. „Sky Sport 1 RAW“ statt „Sky Sport 1 HD“. Unten steht jeweils kurz, was gerade passiert. Sind alle Verbindungen deines Zugangs belegt (z.B. weil auf einem anderen Gerät geschaut wird), steht das klar da: „Zugang wird gerade woanders genutzt (2/2)“ – dann liegt es nicht am Server.')]));
c.push(tip('Ausweich-Sender bei ständigem Haken (Handy, Tablet, Fire TV, Android TV ab 1.1.257): Hakt ein Live-Sender dreimal innerhalb von 10 Minuten, hängt er einmal 5 Sekunden oder länger, oder steht das Bild 5 Sekunden (ab 1.1.258; vorher 8), wechselt PowerIPTV von selbst auf einen Sender gleichen Namens in anderer Qualität – z. B. „Sport 1 HD“ → „Sport 1 FHD“ oder „Sky Sport 1 FHD“ → „Sky Sport 1 HD“. Gesucht wird erst in der aktuellen Liste, dann in der Kategorie des Senders. Das erkennt die App selbst; vom Anbieter-Panel braucht sie dafür keine Meldung. Gibt es keinen solchen Sender, steht das im Protokoll für die Fehlersuche.'));
c.push(tip('VLC-Player und Serien: Läuft eine Folge im VLC-Player (z.B. weil der Anbieter ein altes Videoformat liefert), kann PowerIPTV den Ton nicht mithören und Intro/Abspann nicht selbst erkennen. Dann erscheint ein kurzer Hinweis: einmal über das Intro spulen und im Abspann ⏭ drücken – PowerIPTV meldet „Intro gemerkt“ bzw. „Abspann gemerkt“, und ab der nächsten Folge kommen „Intro überspringen“ und „Nächste Folge“ automatisch.'));
c.push(tip('Ab 1.1.266 gleicht „Synchronisieren“ auch gelernte Intros und Abspänne ab (nach Serienname, für die ganze App): Was das Handy oder der PC bei einer Serie erkannt hat, kennt danach auch der Fire TV Stick – auch wenn er die Serie im VLC-Player abspielt.'));
c.push(tip('Ab 1.1.265: Der Standard-Player lädt höchstens so viel vor, wie der Speicher des Geräts verkraftet (1/5 des App-Speichers, 24–96 MB). Vorher konnten bei FHD-Sendern bis zu 60 Sekunden ≈ 190 MB im Speicher landen – auf dem Fire TV Stick stürzte die App dann ab (z.B. genau beim Wechsel auf den Ausweich-Sender).'));
c.push(tip('Ab 1.1.260: Ein eingefrorenes Bild, das nur ab und zu ein Einzelbild zeigt, oder ein Bild, das steht, während der Ton weiterläuft, zählt jetzt sicher als Stillstand – vorher setzte jedes Einzelbild die 5-Sekunden-Uhr zurück. Bricht ein Live-Sender wegen eines internen Player-Hängers ab, wechselt PowerIPTV zuerst auf den Ausweich-Sender.'));
c.push(bullet([b('Bildschärfe (Android, Windows, iPhone): '), t('dezenter Schärfe-Filter (Aus / Leicht / Stark), vor allem für SD-Sender. Auf schwachen TV-Sticks bei Ruckeln wieder ausschalten. Samsung-TV und Fire TV Vega schärfen selbst (Bildeinstellungen des Fernsehers).')]));
c.push(h1('20. Android aus dem Google Play Store'));
c.push(p('Neben der APK von GitHub gibt es eine eigene Variante für den Google Play Store. Sie wird bei jeder Änderung automatisch mitgebaut (App-Bundle .aab) und kann – einmal eingerichtet – automatisch an Google Play gesendet werden. Die Schritt-für-Schritt-Anleitung steht im Ordner „Android“: „Play-Store-Anleitung.docx“.'));
c.push(bullet('Play-Version: Updates kommen über den Play Store; es gibt dort keine eigene Update-Kachel und kein VPN (Google-Richtlinie). Alle anderen Funktionen sind gleich.'));
c.push(bullet('GitHub-Version (APK): unverändert mit eigener Update-Funktion und VPN.'));
c.push(bullet('Wechsel zwischen beiden Versionen nur nach Deinstallation (Zugänge vorher per Backup oder QR-Code sichern).'));

const doc = new Document({
  creator: 'PowerIPTV', title: 'PowerIPTV – Bedienungsanleitung',
  styles: {
    default: { document: { run: { font: 'Calibri', size: 22 } } },
    paragraphStyles: [
      { id: 'Heading1', name: 'Heading 1', basedOn: 'Normal', next: 'Normal', run: { size: 32, bold: true, color: '1E3A5F' } },
      { id: 'Heading2', name: 'Heading 2', basedOn: 'Normal', next: 'Normal', run: { size: 26, bold: true, color: CYAN } },
    ],
  },
  numbering: { config: [
    { reference: 'bul', levels: [{ level: 0, format: LevelFormat.BULLET, text: '•', alignment: AlignmentType.LEFT, style: { paragraph: { indent: { left: 540, hanging: 270 } } } }] },
    ...['n1', 'n2', 'n3', 'n4', 'n5', 'n6', 'n7', 'n8', 'n9', 'n10', 'n11', 'n12', 'n13', 'n14', 'n15', 'n16', 'n17', 'n18', 'nS', 'num'].map(r => ({ reference: r, levels: [{ level: 0, format: LevelFormat.DECIMAL, text: '%1.', alignment: AlignmentType.LEFT, style: { paragraph: { indent: { left: 540, hanging: 270 } } } }] })),
  ] },
  features: { updateFields: true },
  sections: [{
    properties: { page: { margin: { top: 1440, bottom: 1440, left: 1440, right: 1440 } } },
    footers: { default: new Footer({ children: [new Paragraph({ alignment: AlignmentType.CENTER, children: [new TextRun({ text: 'PowerIPTV – Bedienungsanleitung · Seite ', color: '888888', size: 18 }), new TextRun({ children: [PageNumber.CURRENT], color: '888888', size: 18 })] })] }) },
    children: c,
  }],
});
Packer.toBuffer(doc).then(buf => { fs.writeFileSync(require('path').join(__dirname, '../../docs/PowerIPTV-Anleitung.docx'), buf); console.log('ok'); });
