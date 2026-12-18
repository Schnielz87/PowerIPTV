# StreamDock 0.3.0 auf dem PC starten

Für den ersten Test brauchst Du nur Deinen Windows-PC. Zwei eigene Sender mit Bild und Ton sind dabei. Dafür musst Du weder einen Server mieten noch ein Abo verbinden.

## In fünf Schritten zum ersten Bild

1. Entpacke die GitHub-ZIP vollständig. Öffne im entpackten Projekt den Ordner **StreamDock**. Falls eine ältere Installation läuft, beende sie zuerst mit Strg+C. Bewahre die alte Version und eine Kopie des bisherigen Datenordners getrennt auf.
2. Installiere bei Bedarf [Node.js für Windows](https://nodejs.org/de/download). Empfohlen ist Version 24, mindestens Version 22. Du brauchst weder weitere npm-Pakete noch FFmpeg für die Wiedergabe.
3. Öffne **01-Start-PC.cmd** per Doppelklick. Lass das Fenster offen. Die Verwaltung öffnet sich im Browser. Falls nötig, öffne [StreamDock auf diesem PC](http://127.0.0.1:8787/) von Hand. Der einmalige Startcode steht im Fenster und bis zur Einrichtung in `%LOCALAPPDATA%\StreamDock\start-code.txt`. Lege ein eigenes Admin-Passwort mit mindestens zwölf Zeichen fest.
4. Wähle **Zugänge erstellen**, gib zunächst **1** ein und markiere **Nordlicht** und **Abendrot**. Klicke **Zugänge generieren**. In der Datenansicht kannst Du **M3U speichern** wählen. Öffne die gespeicherte Datei auf demselben PC mit Deinem IPTV-Player oder [VLC](https://www.videolan.org/vlc/). Das Dreieck im Bereich **Sender** zeigt nur die Vorschau. Die M3U-Datei prüft den tatsächlichen Stream.
5. Lege einen zweiten Zugang mit nur einem Sender an. Sperre den ersten in **Zugänge → Zugang bearbeiten → Sperren**. Prüfe, dass der zweite Zugang weiterläuft und der erste keine neuen Daten erhält. Ein bereits gefüllter Videopuffer kann kurz weiterlaufen.

Zum Beenden im Serverfenster Strg+C drücken. Die Daten bleiben gespeichert. Öffne beim nächsten Mal dieselbe Startdatei. Bei einer bestehenden Installation liest StreamDock den bisherigen Datenordner. Starte nie zwei Instanzen mit demselben Datenordner.

## 15 Personen verwalten

1. Lege unter **Pakete** eine Sendergruppe an, etwa „Sport“. Wähle nur für diese Personen freigegebene Sender.
2. Öffne **Zugänge erstellen**. Gib 15 ein. Du kannst einen gemeinsamen Titel oder genau 15 Anzeigenamen untereinander eintragen. Markiere das Paket und bei Bedarf einzelne zusätzliche Sender. Ein zusätzlich markierter Sender bleibt auch nach dem Entzug des Pakets verfügbar.
3. Für einen reinen PC-Test bleibt das VPN-Feld leer. Für mehrere externe Geräte braucht jedes eine eigene VPN-Zuordnung, eine pro Zeile. Die Einrichtung des VPN ist ein eigener Schritt. Im WireGuard-Modus entspricht ein leeres Feld dem Gerät 10.78.0.2.
4. Lege bei Bedarf Ablaufdatum und parallele Abrufe fest. Bei HLS zählt jede Kombination aus Zugang, Sender und Geräteadresse 18 Sekunden. Schnelles Umschalten kann bei Limit 1 kurz blockiert sein. Jede offene TS-Verbindung zählt einzeln.
5. Wähle nach dem Erstellen je Person **Daten**. Dort stehen Benutzername, Xtream-Passwort, Serveradresse, eine eigene M3U-Adresse, QR-Code, Datei und einzelne Senderlinks bereit. Gib jeder Person ausschließlich ihre eigenen Daten. Auch QR-Code, Links und Zugangszettel sind geheim. Nach zehn Minuten verlangt die Verwaltung vor einem erneuten Abruf das Admin-Passwort.

Du kannst weitere Gruppen mit je bis zu 100 Zugängen anlegen. Es gibt keine feste Gesamtzahl an Konten. Die praktisch mögliche Anzahl gleichzeitiger Streams hängt von der Quelle, der Verbindung und dem Server ab. **Server → Bandbreite planen** zeigt eine Schätzung.

**Dynamischer Link oder Datei?** Der persönliche Link liefert beim Neuladen die aktuelle Liste. Eine heruntergeladene Datei behält ihre alten Einträge. Gesperrte Sender liefern trotzdem keine neuen Daten. **Neuer Listenlink** ersetzt den M3U-Schlüssel. **Alles erneuern** ersetzt zusätzlich das Xtream-Passwort. Bei einer alten Installation aus Version 0.1 mit früher geteilten Links einmal **Alles erneuern** wählen.

## Am eigenen Android-Handy testen

1. Schließe zuerst den PC-Test ab. Beende den lokalen Server. Installiere [Tailscale](https://tailscale.com/download) auf PC und Handy und melde beide unter Deinem eigenen Konto an. Der PC muss während der Wiedergabe eingeschaltet und wach bleiben.
2. Prüfe in PowerShell mit `tailscale serve status`, ob Port 443 bereits genutzt wird. Vorhandene Dienste unangetastet lassen. Öffne **02-Start-VPN.cmd** und bestätige die private HTTPS-Freigabe, falls der Port frei ist. MagicDNS und HTTPS müssen im eigenen Netz verfügbar sein. Keine öffentliche Freigabe über Funnel oder Router. Bei HTTPS-Zertifikaten können die DNS-Namen des Geräts und des privaten Netzes öffentlich sichtbar werden.
3. Verwende die neue HTTPS-Adresse aus dem Fenster. Öffne **Zugänge → Daten** erneut und lade die Liste für das Handy neu. Eine Adresse mit 127.0.0.1 funktioniert nur auf dem PC selbst. Für weitere Tailscale-Personen muss die eigene Konto-E-Mail im Feld **VPN-Zuordnung** stehen. Prüfe zusätzlich die Netzregeln. Andere Dienste auf dem PC sollen privat bleiben.
4. Teste mit aktivem Tailscale über Mobilfunk. Starte danach bei ausgeschaltetem VPN einen neuen Abruf. Dieser muss scheitern. Die Anzeige „VPN-Modus“ allein bestätigt keine funktionierende Verbindung.
5. Stoppe StreamDock mit Strg+C. Die Serve-Freigabe kann unabhängig davon bestehen bleiben. Prüfe `tailscale serve status`. Nur falls genau diese Route von StreamDock eingerichtet wurde, entferne sie mit `tailscale serve --bg --https=443 http://127.0.0.1:8787 off`. Prüfe den Status erneut.

Für einen eigenen Linux-Server, den nötigen Anschluss und die getrennte WireGuard-Einrichtung siehe [Anleitung für den Server](deploy/README.md).

## Eigene Sender und freigegebene Anbieterquellen

Die Profile DAZN, RTL+, Sky Go und Netflix dienen zur Zuordnung und öffnen die offizielle Seite. Ein Profil allein enthält keine Sender. Für eine Weiterverteilung fehlt im Projekt ein freigegebener Anbieterzugang. Trage dort keine privaten Abo-Passwörter ein.

* **Anbieter → Katalog verbinden** übernimmt eine freigegebene M3U-Adresse, eine Xtream-Quelle mit get.php oder einen Partnerkatalog. Vergib einen Namen, rufe die Vorschau ab und bestätige sie innerhalb von fünf Minuten.
* Der stündliche Abruf erneuert bestimmte signierte Links und passende Programmdaten bekannter Sender. Geänderte oder neue Sender musst Du selbst prüfen und zuweisen. Beim bestätigten Entfernen verliert auch eine gespeicherte Datei den Zugriff. Bei einem Fehler bleibt die vorherige Liste bestehen. Bereits abgelaufene Quelllinks können dennoch ausfallen.
* **Sender → Quelle hinzufügen** übernimmt Einzelstreams, Dateien und einmalige Importe. Bei einem einmaligen Listenimport können ungültige Zeilen übersprungen werden. Prüfe nach dem Import die tatsächliche Wiedergabe.
* Verwende öffentliche IPv4-Quellen über HTTPS auf Port 443 oder 8443. Unterstützt sind unverschlüsseltes HLS und MPEG-TS. Das System entfernt keinen Kopierschutz. Bei reinen HLS-Sendern möglichst M3U8 wählen. Eine TS-Anfrage an eine externe HLS-Quelle wird auf HLS umgeleitet. Die beiden Testsignale liefern beide Formate.
* Wenn die Quelle ein Programm liefert, können Xtream-Player den Programmführer und XMLTV abrufen. Das [Katalogformat](deploy/README.md#partnerkatalog) beschreibt die Voraussetzungen.

## Passwort, zweiter Faktor und Sicherung

Unter **Server → Zweiten Faktor einrichten** kannst Du eine Authenticator-App verbinden. Bewahre den einmaligen Wiederherstellungscode getrennt auf. Zusammen mit dem Admin-Passwort ersetzt er beim nächsten Login den App-Code und deaktiviert den verlorenen Faktor. Richte ihn anschließend neu ein.

**03-Sicherung.cmd** legt nach der Einrichtung eine verschlüsselte Sicherung im Ordner `%USERPROFILE%\StreamDock-Backups` an und prüft sie. Verwende ein eigenes Passwort mit mindestens 16 Zeichen. Die Sicherung enthält den Schlüssel und alle Zugänge. Kopiere sie auf einen sicheren zweiten Datenträger. Ein vergessenes Sicherungspasswort lässt sich nicht zurücksetzen.

Für eine Wiederherstellungsprobe öffne PowerShell im Projektordner **StreamDock**. Setze den tatsächlichen Dateinamen ein und verwende einen neuen Zielordner. Das Passwort gibst Du erst auf Nachfrage ein.

```powershell
$Archiv = "$env:USERPROFILE\StreamDock-Backups\DEINE-DATEI.sdb"
node server/maintenance.cjs verify "$Archiv"
node server/maintenance.cjs restore "$Archiv" "$env:LOCALAPPDATA\StreamDock-Probe"
```

Bei vergessenem Admin-Passwort verwende statt `restore` den Befehl `recover-admin` mit einem neuen, noch ungenutzten Ordner. Damit bekommst Du einen neuen Startcode für die wiederhergestellte Kopie. Bestehende Konten und Freigaben bleiben darin enthalten. Für die Probe erst die reguläre Instanz stoppen, dann im selben PowerShell-Fenster starten.

```powershell
$env:STREAMDOCK_DATA = "$env:LOCALAPPDATA\StreamDock-Probe"
node server/index.cjs --open
```

Nach der Probe mit Strg+C beenden und dieses PowerShell-Fenster schließen. Die normale Startdatei verwendet wieder den ursprünglichen Datenbestand. Unter Windows liegen Schlüssel und verschlüsselte Daten standardmäßig gemeinsam im Benutzerprofil. Wer beides kopieren kann, kann die Daten lesen. Schütze das Windows-Konto und gib den Datenordner niemals weiter.

[Projektstand](PROJEKTSTAND.md) · [Prüfprotokoll](PRUEFPROTOKOLL.txt) · [Lizenzen](licenses/)
