# StreamDock 0.3.0

Stand 18.12.2026. Die App lässt sich lokal mit zwei mitgelieferten Testsignalen betreiben. Der Betrieb auf Netcup ist vorbereitet. Eine Installation bei Netcup und eine kommerzielle Anbieterintegration haben noch nicht stattgefunden.

[Start am PC und Android](START_HIER.md) · [Server, Sicherung und Quellen](deploy/README.md) · [Prüfprotokoll](PRUEFPROTOKOLL.txt) · [Lastmessungen](tests/messung-2026-12-18.csv)

## Ausgangspunkt und Bestandsschutz

Basis ist der Ordner StreamDock im Repository Schnielz87/PowerIPTV, Commit `0b929f34dad57edaa5a3133de3d05d33f2f3372f`, Version 0.2.0. Der ursprüngliche Masterprompt beschreibt die frühere Übergabe und bleibt unverändert. Alle Entwicklungsarbeiten dieser Version betreffen ausschließlich den eigenständigen Server im Ordner StreamDock. Keine Änderung an den Playern, Signaturen, Builds oder Veröffentlichungen anderer Plattformen.

Die verschlüsselte lokale Datenablage bleibt im Format v2. Zusätzliche Katalog- und Sicherheitsfelder sind optional. Die bisherige Migration von v1 legt vor dem Umstieg eine verschlüsselte Kopie im Datenordner an. Für eine Rückkehr zu einer älteren Version immer zuerst den damaligen Bestand getrennt sichern. Frühere Versionen kennen neuere Sicherheitsfunktionen wie TOTP möglicherweise nicht.

## Enthaltene Funktionen

* Mehrfaches Anlegen von 1 bis 100 Zugängen je Vorgang ohne feste Gesamtgrenze. Getrennte zufällige Benutzernamen, Passwörter und M3U-Schlüssel. Auftragsschlüssel gegen doppelte Erstellung. Suche, Pakete, Filter, serverseitige Seitenauswahl, Sperren, Ablauf und Wechsel der Zugangsdaten.
* M3U-Links, persönliche Downloads, lokal erzeugte QR-Codes und Zugangszettel. Die Verwaltung exportiert M3U-Dateien direkt aus der zugewiesenen Senderauswahl, auch für andere VPN-Geräte. StreamDock-Zugänge und VPN-Schlüssel bleiben getrennt.
* Die Live-API unterstützt Xtream-Anmeldung, Kategorien, Senderlisten, get.php und Live-Endpunkte. Eigene Testsignale können als HLS oder laufendes MPEG-TS abgespielt werden. Die mitgelieferten TS-Pakete erhalten bei Wiederholungen fortlaufende Zähler und für die TS-Dauerausgabe fortlaufende Zeitstempel.
* HTTPS-Einzelquellen, Listen und regelmäßiger Katalogabgleich mit fünf Minuten gültiger Vorschau. Bekannte Signaturparameter können bei stabiler Senderidentität erneuert werden. Neue Sender werden nicht automatisch verteilt. Nach bestätigter Entfernung werden Freigaben, laufende Ausgaben und interne Referenzen der betroffenen Sender entfernt. Bei Fehlern bleibt der letzte Bestand erhalten.
* Optionale Programmdaten im JSON-Partnerkatalog. `get_short_epg`, `get_simple_data_table` und `xmltv.php` liefern nur das für diesen Nutzer verfügbare Programm. Ohne Programmdaten bleiben die Ausgaben leer.
* Die Verwaltung erfordert nach zehn Minuten erneut das Passwort vor dem Abruf von Zugangsdaten. Die Sitzung läuft nach acht Stunden ab. Optionaler zweiter Faktor mit Authenticator und einmaligem Wiederherstellungscode. Passwortwechsel beendet andere Sitzungen. Sichere Offline-Sicherung, Prüfung, Wiederherstellung und Admin-Neueinrichtung in separater Kopie.
* Für Windows lokaler Start oder privates Tailscale Serve. Für Linux eigener Systembenutzer, systemd, getrennte Schlüsselablage, WireGuard-Gerätebindung, nftables-Regeln, SSH-Tunnel für die Verwaltung, Installation, Aktualisierung und Rückweg. Der Netzweg ist noch auf dem Zielserver zu testen.

## Was ein Anbieterprofil leistet

DAZN, RTL+, Sky Go und Netflix lassen sich benennen und über die offizielle Seite öffnen. Die Profile bilden keine Anbieteranmeldung nach. Es liegt kein bestätigter Partnervertrag mit passender Schnittstelle zur Weiterverteilung an den vorgesehenen Empfängerkreis vor. Ein privates Abonnement oder VPN erzeugt keinen geeigneten Senderkatalog. Die Katalogschnittstelle ist generisch. Sie wird mit eigenen oder für den Empfängerkreis freigegebenen Quellen genutzt. Keine privaten Abo-Zugangsdaten in den Import eintragen.

## Grenzen und nächste Abnahme

1. **Windows und Android**. Die Skripte und tatsächlichen Clients vor Ort prüfen. Sichtprüfung auf schmalen Bildschirmen, Download und QR-Scan stehen aus. Die Auswertung des Client-Codes für Android, Windows, Tizen und Enigma ersetzt keinen Test auf dem jeweiligen Gerät.
2. **Player-Kompatibilität**. HLS bleibt bei einer externen HLS-Quelle HLS. Ein TS-Aufruf auf einen solchen Kanal wird umgeleitet. Player ohne Unterstützung für Weiterleitungen benötigen M3U8. Externe TS-Quellen werden als solche durchgereicht. Keine Transkodierung, VOD, Serien, zeitversetzte Wiedergabe oder Entschlüsselung.
3. **Zählen von Streams**. Jede laufende TS-Verbindung zählt einzeln. HLS wird nach Zugang, Sender und Clientadresse zusammengefasst. Auf derselben IP können mehrere Player desselben Kanals zusammenfallen. HLS hat 18 Sekunden Nachlauf. Für individuelle Zuordnung pro Gerät einen eigenen Zugang und eine eigene VPN-Adresse nutzen.
4. **Serverbetrieb**. Vor dem Kauf Hostertarif, Kosten und Freigabe prüfen. Anschließend auf dem konkret freigegebenen System mit zwei eigenen Geräten Zugriffsgrenzen, Reboot, Update, Rücksicherung und Widerruf prüfen. Auf einem neuen System keine bestehenden Kundendaten für Tests verwenden.
5. **Last im echten Netz**. Erst nach Freigabe eine Stunde mit 15 externen Clients und eigenen Quellen messen. Latenzen, Paketverluste, Rebuffering, Last, Leitung und Volumen dokumentieren. Lokale Kurztests liefern keinen Nachweis für Dauerbetrieb.
6. **Datenhaltung**. Eine Instanz pro Datenordner. Die verschlüsselte JSON-Datei wird bei Änderungen vollständig erneuert. Bei stark wachsender Datenmenge oder mehreren Prozessen auf transaktionale Datenhaltung umstellen. Die Messung mit 10.001 Konten bezieht sich auf kleine Testdatensätze.

## Einstieg in den Code

| Aufgabe | Datei |
| --- | --- |
| Start, Sitzungen, Rechteverwaltung und HTTP-Routen | `server/index.cjs` |
| Verschlüsselter Speicher und Migration | `server/store.cjs` |
| Senderimport, Zielprüfung und HLS-Verweise | `server/sources.cjs` |
| Vorschau und Katalogabgleich | `server/catalog.cjs` |
| Live-Ausgabe und Widerruf | `server/live.cjs` |
| Testsignale und Programmführer | `server/demo.cjs` und `server/guide.cjs` |
| Zwei-Faktor-Anmeldung und Sicherung | `server/mfa.cjs` und `server/maintenance.cjs` |
| Netzgrenzen | `server/vpn.cjs`, `server/wire.cjs` und `deploy/` |
| Oberfläche | `public/ui.js` und `public/style.css` |
| Automatisierte Tests und Messungen | `tests/` |
