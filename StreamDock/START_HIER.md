# StreamDock · Erste Schritte

**Dieses Paket ist eine lokale Testversion mit zwei eigenen Testkanälen.** Erst den PC testen. Dafür brauchst Du weder einen gemieteten Server noch einen Streaming-Account.

## An Opus übergeben

Lade die ZIP in einer Arbeitsumgebung mit Dateizugriff hoch. Falls sie ZIPs nicht öffnen kann, entpacke sie und öffne den Projektordner. Die Datei Masterprompt_StreamDock_Opus_5.5.md enthält den vollständigen Auftrag. Sende als erste Nachricht diesen Text.

> Öffne die beigefügten Projektdateien und lies Masterprompt_StreamDock_Opus_5.5.md vollständig. Führe diesen Arbeitsauftrag aus. Prüfe zuerst den vorhandenen Stand, erhalte meine bisherigen Entwicklungen und mache mit den offenen Schritten weiter. Kein Serverkauf und kein öffentliches Deployment.

## Am Windows-PC starten

1. Im Explorer Rechtsklick auf das ZIP, dann **Alle extrahieren**. Öffne den entpackten Ordner StreamDock.
2. Wenn noch kein Node.js vorhanden ist, installiere [Node.js 24 LTS](https://nodejs.org/de/download) für Windows. Die Anwendung benötigt mindestens Node.js 22. Du brauchst keine zusätzlichen npm-Pakete.
3. Doppelklick auf **01-Start-PC.cmd**. Lass das Fenster offen. Falls der Browser nicht aufgeht, öffne [127.0.0.1:8787](http://127.0.0.1:8787/) auf demselben PC. Der erste Startcode steht im Fenster und bis zur Einrichtung in `%LOCALAPPDATA%\StreamDock\start-code.txt`.
4. Lege ein eigenes Admin-Passwort mit mindestens zwölf Zeichen fest und speichere es in Deinem Passwortmanager. Diese Testversion hat keine Funktion zum Zurücksetzen des Passworts.
5. Unter **Sender** siehst Du Nordlicht und Abendrot. Das Dreieck öffnet die lokale Videovorschau. Der kurze Ton markiert den Bild- und Tontest. Zum Hören die Stummschaltung aufheben.
6. Unter **Zugänge erstellen** die Anzahl wählen, zum Beispiel 15. Den Namen kannst Du leer lassen, einen gemeinsamen Titel oder genau 15 Zeilen eingeben. Die beiden Testsender sind vorausgewählt. Klicke **Zugänge generieren**. Jeder Zugang erhält getrennte Daten.
7. Öffne bei einem Zugang **Daten**. Klicke **M3U speichern** und öffne diese Datei auf demselben PC in einem IPTV-Player, zum Beispiel [VLC](https://www.videolan.org/vlc/). Alternativ in einem passenden Player die M3U-Adresse oder die drei Xtream-Felder verwenden. Falls der Player ein Ausgabeformat verlangt, für die beiden Testsignale HLS bzw. M3U8 wählen. Eine automatische Erkennung durch jeden Player ist noch nicht geprüft.
8. Teste mit einem weiteren Zugang, ob Sperren oder Passwortwechsel des ersten Zugangs nur dessen Wiedergabe betrifft. Ein schon gefüllter Videopuffer kann kurz weiterlaufen. Bei schnellen Kanalwechseln zählt die Testversion Abrufe noch 18 Sekunden mit.
9. Zum Stoppen ins Serverfenster klicken und Strg+C drücken. Die Daten bleiben gespeichert. Zum Wiederöffnen dieselbe Startdatei verwenden.

## Das eigene Handy verbinden

Der PC bleibt bei diesem Test in Betrieb und darf nicht in den Energiesparmodus wechseln. Die PC-Adresse 127.0.0.1 verweist auf einem Handy immer auf das Handy selbst.

1. Zunächst den PC-Test abschließen und den lokalen Dienst stoppen. Installiere [Tailscale](https://tailscale.com/download) auf PC und Android-Handy und melde beide eigenen Geräte unter Deinem persönlichen Konto an. Nutze ein privates Netz und prüfe die Gerätenamen. Bei Aktivierung von HTTPS werden die DNS-Namen des Geräts und des privaten Netzes im öffentlichen Zertifikatsprotokoll sichtbar.
2. Prüfe in PowerShell mit `tailscale serve status`, ob bereits ein Dienst auf HTTPS-Port 443 liegt. Vorhandene Dienste unangetastet lassen. Wenn der Port frei ist, **02-Start-VPN.cmd** öffnen. Dieser Start fragt vor der privaten Freigabe mit Tailscale Serve nach. Wenn Tailscale ausdrücklich um die Aktivierung von HTTPS oder MagicDNS bittet, den Vorgang in der eigenen Verwaltung prüfen. Kein Funnel aktivieren. Am Router keinen öffentlichen Streaming-Port öffnen.
3. Die neue HTTPS-Adresse aus dem Fenster im Browser öffnen. Auf **Zugänge → Daten** gehen und die neue M3U-Adresse oder die Xtream-Felder verwenden. Lokale Listen vom ersten Test neu herunterladen. Ein QR-Code enthält das Geheimnis für den Zugang. Nicht öffentlich teilen.
4. Zum Gegencheck am Handy WLAN ausschalten und nur Mobilfunk mit aktivem Tailscale verwenden. Für das eigene Tailscale-Konto das optionale VPN-Feld leer lassen. Teste zuerst die beiden eigenen Signale mit einem HLS-fähigen Player. Prüfe danach, dass ohne VPN kein neuer Abruf möglich ist. Anmeldung und Playerunterstützung auf echten Geräten sind noch zu testen.
5. Für weitere Personen genügt ein M3U-Link allein nicht. Der Zugang muss im VPN separat freigegeben sein. Die persönliche Netzidentität kommt bei der Bearbeitung des jeweiligen Zugangs ins Feld **Tailscale-Konto**. Ohne Eintrag ist das Konto im VPN für die Serveridentität vorgesehen. Die Freigabe eines Geräts kann auch andere Dienste betreffen. Vor Freigabe an weitere Personen eigene Zugriffsregeln für den Server festlegen und testen.
6. Zum Abschalten von StreamDock Strg+C drücken. Die Serve-Konfiguration kann bestehen bleiben. Kontrolliere `tailscale serve status`. Nur wenn dieser private HTTPS-Dienst von StreamDock eingerichtet wurde, kannst Du ihn mit `tailscale serve --bg --https=443 http://127.0.0.1:8787 off` abschalten. Kontrolliere den Status erneut. Keine globale Rücksetzung.

## Anbieter und echte Medien

Die vier Anbieterprofile speichern eine Bezeichnung und führen zur offiziellen Seite. Trage dort kein Abo-Passwort ein. Diese Testversion stellt keine Pay-TV-Sender bereit. Voraussetzungen für weitere Sender sind eigene oder ausdrücklich freigegebene Quellen für den gewünschten Empfängerkreis. Unter **Quelle hinzufügen** kannst Du einen HTTPS-Einzelstream, eine M3U-Datei oder Adresse bzw. einen freigegebenen Xtream-Zugang mit get.php eintragen. Angaben für Xtream beziehen sich auf einen solchen IPTV-Dienst. Ein normales Streaming-Abo ist kein Xtream-Zugang.

Unterstützt werden öffentliche HTTPS-Quellen mit IPv4 auf Port 443 oder 8443, HLS ohne Verschlüsselung oder Schlüsselverweise und MPEG-TS. Das System entfernt keinen Kopierschutz. Bei einer Liste werden URLs geprüft und Einträge übernommen. Die tatsächliche Wiedergabe jedes Senders muss separat getestet werden. Keine Verwendung als öffentlicher Server. Keine echten fremden Zugangsdaten für einen Test verwenden.

## Ablage und technische Prüfung

Die Daten und der lokale Schlüssel liegen im Windows-Benutzerprofil unter `%LOCALAPPDATA%\StreamDock`, bei Linux unter `~/.streamdock`. Die Umgebungsvariable `STREAMDOCK_DATA` kann das Verzeichnis abweichend festlegen. Diese privaten Ordner niemals an Opus mitgeben. Die Sicherung muss Daten und passenden Schlüssel enthalten, getrennt geschützt. Ohne Schlüssel sind die gespeicherten Werte nicht wieder lesbar. Vor einem Umzug beide sicher sichern und eine Kopie testen.

Im Projektordner startet `node server/index.cjs` den lokalen Dienst. `node --test tests/local.test.cjs` führt eine lokale Prüfung mit eigenen temporären Daten auf 127.0.0.1:18787 durch. Testdaten werden danach entfernt. Die ausführliche Übergabe benennt die Grenzen dieses Tests. Die in der Software gebündelten Drittanbieter-Lizenzen stehen im Ordner licenses. Die Videos enthalten eigens erzeugte Testsignale.

**Stand der Testversion** · Windows-Start, Handy, VPN und Betrieb auf Netcup sind vorbereitet bzw. beschrieben und noch nicht auf diesen Geräten erprobt. Das Paket enthält keinen gemieteten Server, keine aktiven VPN-Freigaben, keine echten Passwörter und keine vorinstallierten Streaming-Abonnements.
