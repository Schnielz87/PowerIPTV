# StreamDock · Projektstand (für die nächste Sitzung)

Stand 18.12.2026, Version 0.2.0. Ausgangsversion 0.1.0 ist als erster Git-Commit unverändert erhalten.
Auftrag: `Masterprompt_StreamDock_Opus_5.5.md`. Bedienung: `START_HIER.md`. Prüfergebnisse: `PRUEFPROTOKOLL.txt`.

## Neu in 0.2.0
- **Datenformat v2** mit automatischer Migration. Vorher wird die alte, weiterhin verschlüsselte Datei nach
  `<Datenordner>/backups/streamdock.v1.<Zeit>.dat` gesichert. Zurück zur 0.1.0 heißt: diese Sicherung als
  `streamdock.dat` zurückkopieren (derselbe `server.key`).
- **Getrennter M3U-Schlüssel**: Die Listenadresse ist `/m3u/<benutzer>/<schlüssel>.m3u` und enthält kein Xtream-Passwort.
  Die Senderpfade in dieser Liste nutzen ebenfalls den Schlüssel. Xtream (`player_api.php`, `get.php`) gilt nur mit dem Passwort.
  „Neuer Listenlink“ erneuert nur den Schlüssel, „Alles erneuern“ beides. Alte 0.1.0-Links bleiben nach der Migration gültig
  (Schlüssel = bisheriges Passwort), bis man sie erneuert.
- **Pakete**: Senderbündel, die Zugängen zugewiesen werden. Rechte = Pakete + einzelne Sender, bei jedem Abruf neu
  berechnet. Laufende Verbindungen ohne Recht werden sofort beendet (`live.recheck`).
- **Auftragsschlüssel** (`job`) je Erstell-Dialog: Doppelklick oder Wiederholung legt nichts doppelt an. Die Charge wird in einer
  Änderung atomar geschrieben. Die letzten 500 Aufträge bzw. 7 Tage werden gemerkt.
- **Serverseitige Seitenauswahl** `/api/devices` (Suche, Filter inkl. Paket, Sortierung, 50 pro Seite).
  `/api/state` liefert nur noch Zähler und die letzten 4 Zugänge.
- **Admin-Passwortwechsel** unter Server. Er beendet alle anderen Sitzungen.
- Zugangszettel als Textdatei speichern (lokal erzeugt, kein Fremddienst). Hinweis zur statischen M3U-Datei und zu weitergegebenen Links.
- Benutzer-Index im Speicher (kein lineares Suchen pro Medienabruf).

## Entscheidungen
- JSON-Ablage bleibt vorerst: 10.001 Konten = 2,4 MB, Schreiben ~40 ms. SQLite erst bei Mehrprozessbetrieb
  oder deutlich größerem Bestand (`node:sqlite` ist in Node 22 noch experimentell).
- Gleichzeitigkeit zählt weiterhin je Zugang + Sender + Client-Adresse (18 s Nachlauf). Zwei Geräte hinter einer NAT
  mit demselben Sender zählen einfach. Eine echte Geräteerkennung ist offen.

## Offene Arbeiten (Reihenfolge)
1. Klärung Quellen und Nutzungsrechte mit Niels (siehe unten). Erst danach Ausbau von Import und Abgleich.
2. Netzweg ohne Tailscale-Relais: Direkt-WireGuard oder öffentliches HTTPS mit Token, Ratenbegrenzung
   und Admin nur über SSH-Tunnel. Entscheidung durch Niels.
3. Linux-Paket: systemd-Unit (unprivilegierter Benutzer), Installations-/Update-/Rollback-Skript, Sicherung + Wiederherstellungstest.
4. Zweiter Faktor für den Admin, Wiederherstellung des Admin-Zugangs, Protokoll-Aufbewahrung.
5. Quellenabgleich mit Vorschau, stabilen IDs und Freigaberegel. XMLTV nur aus nutzbaren Quellen.
6. Gerätetests: Windows-PC, Android, M3U- und Xtream-Player, Lasttest mit externen Clients.

## Grenze (unverändert, nicht aufweichen)
Keine Anbindung oder Weiterverteilung von DAZN, Sky, RTL+, Netflix oder anderen Abos ohne offizielle, schriftliche
Freigabe zur Weiterverteilung. Kein Auslesen von Sitzungen, keine DRM-Umgehung, kein „ein Abo für viele“.
Nur eigene oder nachweislich für den Empfängerkreis lizenzierte Quellen.
