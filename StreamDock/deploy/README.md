# Privater Linux-Server mit WireGuard

**Für den PC-Test ist kein Server nötig.** Dieses Installationspaket ist für einen separaten Linux-Server vorgesehen. Es wurde noch auf keinem Kundenserver ausgeführt. Vor dem Einsatz sind ein Pilot mit einem eigenen Endgerät, eine Wiederherstellungsprobe und ein externer Lasttest erforderlich.

## Größe und Kosten für 10 bis 15 Zuschauer

Für einen späteren Pilotbetrieb mit Reserve würde ich den **RS 1000 G12.5** mit einem Monat Mindestlaufzeit wählen. Vier dedizierte Kerne und die höhere Drosselungsschwelle sind für eine noch unbekannte Abendlast sinnvoll. Für wenige Betriebsstunden und typische HD-Quellen ist der VPS 1000 die günstigere Testoption.

| Netcup am 18.12.2026 | [RS 1000 G12.5](https://www.netcup.com/de/server/root-server/rs-1000-g12.5-24m-eu) | [VPS 1000 G12.5](https://www.netcup.com/de/server/vps/vps-1000-g12.5-24m-eu) |
| --- | ---: | ---: |
| CPU und RAM | 4 dedizierte Kerne, 8 GB | 4 vCores, 8 GB |
| Speicher | 128 GB NVMe | 128 GB SSD |
| Angegebene Schnittstelle | 2,5 Gbit/s | 2,5 Gbit/s |
| Über der Schwelle in 24 Stunden | 3 TB, danach 300 Mbit/s | 2 TB, danach 200 Mbit/s |
| Europa, ein Monat, rechnerisch | 18,47 € + 6,53 € = 25,00 € | 12,32 € + 4,36 € = 16,68 € |
| Mit Standort Nürnberg | 27,78 € | 18,54 € |

Die Preisbeispiele enthalten 19 % MwSt. und IPv4 plus IPv6, ohne kostenpflichtige Backups. Sie stammen aus dem angezeigten Grundpreis und den Aufschlägen des Konfigurators. Die Links können mit 24 Monaten vorausgewählt öffnen. Die Bestellung wurde nicht durchgespielt. Standortverfügbarkeit, Endpreis, Abrechnungszeitraum, Kündigungsfrist, Zählweise des Datenverkehrs und Zulässigkeit des konkreten Betriebs sind vor einer Bestellung zu bestätigen.

Ohne Umwandlung ergeben 15 × 8 Mbit/s mit 30 % Reserve **156 Mbit/s je Richtung**. Bei 12 Mbit/s sind es **234 Mbit/s je Richtung**. Bei vier Stunden täglich und je einem separaten Quellabruf ergeben sich in beiden Richtungen zusammen 432 bzw. 648 GB pro Tag. Rund um die Uhr wären es 2,592 bzw. 3,888 TB. Darin stecken weder Reserve noch Protokollaufwand. Für 24-Stunden-Betrieb mit hohen Datenraten die Drosselung vorher abklären. Die Portgeschwindigkeit ist keine garantierte Nutzdatenrate.

## Netz und Voraussetzungen

| Zweck | Ziel | Zugriff |
| --- | --- | --- |
| Verwaltung | 127.0.0.1 TCP 8787 | Auf dem Server oder per SSH-Tunnel vom eigenen PC |
| Wiedergabe | 10.78.0.1 TCP 8788 | Nur über das Interface sdwg0 und einen passenden StreamDock-Zugang |
| VPN | Öffentliche Server-IP UDP 51827 | WireGuard, eigener Schlüssel pro Gerät |
| Quelle | HTTPS TCP 443 oder 8443 | Ausgehend über die normale Serververbindung |

Der Client verbindet sich mit einer HTTP-Adresse innerhalb des verschlüsselten WireGuard-Tunnels. Der SSH-Tunnel schützt die Verwaltung separat. Das Gerät behält seine übliche Internetverbindung. Das Server-VPN ist kein allgemeiner Internetzugang. Die Netzregeln erlauben kein Weiterleiten zwischen Zuschauern. Ein TV ohne VPN-Client braucht eine eigene geprüfte Netzlösung.

Verwende einen frischen Server mit Linux, funktionierendem WireGuard-Kernelmodul, systemd ab 247, Node.js ab 22 unter `/usr/bin/node`, Bash, wireguard-tools, iproute2, nftables, curl, util-linux und den normalen Systemwerkzeugen. Für den Test ist Node.js 24 vorgesehen. Der Host muss die Programmversion aus `package.json` und die mitgelieferten Schriften und Testsignale vollständig enthalten. Standardnetz 10.78.0.0/24 und Ports müssen frei sein. Prüfe auch überlappende größere Routen.

Vorher Zugang zur Netcup-Konsole und SSH-Wiederzugriff sicherstellen. SSH auf autorisierte Admin-Adressen begrenzen, vorhandene Regeln prüfen. An der öffentlichen Schnittstelle nur den benötigten WireGuard-Port zusätzlich erlauben. TCP 8787 und 8788 öffentlich geschlossen lassen. Vorhandene Firewall-Regeln können den VPN-Verkehr zusätzlich blockieren. Auf sdwg0 sind nur Zugriffe auf 10.78.0.1 TCP 8788 vorgesehen. Niemals eine vorhandene Firewall global leeren.

## Erstinstallation nach Freigabe

1. Übertrage ausschließlich den geprüften Ordner StreamDock ohne persönliche Daten auf den vorgesehenen Server. Arbeite aus diesem Verzeichnis. Verwende eine unveränderte, vertrauenswürdige Kopie. Die Skripte laufen bei der Installation mit Systemrechten.
2. Führe erst den Prüflauf aus. Bei fehlenden Werkzeugen oder belegten Ressourcen behebe den konkreten Konflikt. Der Prüflauf zeigt mögliche Konflikte an und installiert nichts.

```bash
bash deploy/install.sh --check
node --test tests/*.test.cjs
```

3. Starte die Installation erst auf dem ausgewählten Ziel. Das Skript richtet den Systembenutzer streamdock, Dienstdateien, die Schnittstelle, eine eigene nftables-Tabelle und getrennte Schlüssel ein. Andere Installationen werden nicht überschrieben. Ein abgebrochener Erstlauf kann bereits Dateien angelegt haben. In diesem Fall den Fehler und den vorhandenen Stand prüfen.

```bash
sudo bash deploy/install.sh --install
sudo systemctl status streamdock.service streamdock-media.socket wg-quick@sdwg0
sudo bash deploy/peer.sh info
sudo cat /var/lib/streamdock/start-code.txt
```

4. Den einmaligen Startcode ausschließlich im eigenen Terminal verwenden. Vom eigenen Windows-PC mit beendetem lokalen StreamDock in PowerShell einen Tunnel öffnen. Ersetze den Benutzernamen und den Servernamen durch die tatsächlichen SSH-Daten.

```powershell
ssh -N -o ExitOnForwardFailure=yes -L 127.0.0.1:8787:127.0.0.1:8787 BENUTZER@SERVER
```

5. Öffne [die Verwaltung](http://127.0.0.1:8787/) im Browser. Richte das Admin-Konto und danach unter **Server** den zweiten Faktor ein. Beende den SSH-Tunnel zum Schluss mit Strg+C. Das beendet die Wiedergabe der Nutzer nicht.

## Ein Gerät verbinden

1. Erzeuge in der [WireGuard-App](https://www.wireguard.com/install/) auf dem Endgerät ein eigenes Schlüsselpaar. Der private Schlüssel bleibt dort. Der Server benötigt nur den öffentlichen Schlüssel.
2. Verwende `sudo bash deploy/peer.sh add 2` für Dein erstes Gerät, anschließend z. B. `sudo bash deploy/peer.sh add 3` für ein weiteres. Gib den öffentlichen Geräteschlüssel ein. `sudo bash deploy/peer.sh info` zeigt den öffentlichen Serverschlüssel und die belegten IP-Adressen.
3. Verwende für Gerät 3 die folgenden Einstellungen. Für das erste Gerät endet die eigene Adresse auf .2. Nur die Platzhalter ersetzen. Erzeuge und speichere den privaten Schlüssel direkt auf dem Gerät.

```ini
[Interface]
PrivateKey = PRIVATER_SCHLUESSEL_NUR_AUF_DEM_GERAET
Address = 10.78.0.3/32

[Peer]
PublicKey = OEFFENTLICHER_SERVERSCHLUESSEL
Endpoint = SERVERADRESSE:51827
AllowedIPs = 10.78.0.1/32
PersistentKeepalive = 25
```

4. Hinterlege in StreamDock unter **Zugänge** für genau diesen Zugang `10.78.0.3` ohne /32. Leere Zuordnungen sind für 10.78.0.2 reserviert. Bei 15 zusätzlichen Geräten kannst Du die Adressen 10.78.0.3 bis 10.78.0.17 jeweils in einer Zeile eintragen, nachdem Du die Geräte einzeln registriert hast. Das vorgegebene Netz hat 253 nutzbare Geräteadressen. Die Anzahl gespeicherter App-Konten ist davon unabhängig.
5. Lade eine neue M3U-Datei oder verwende die Xtream-Daten. Teste beide Signale über Mobilfunk. Prüfe mit einem zweiten eigenen Testgerät, dass ein fremder Zugang abgelehnt wird. Verwaltungsseiten und SSH dürfen über die Zuschauerverbindung nicht erreichbar sein. Ohne VPN muss ein neuer Abruf fehlschlagen.
6. Bei Entzug zuerst den App-Zugang sperren und dann bei Bedarf `sudo bash deploy/peer.sh remove 3` ausführen. Erneuere beide StreamDock-Geheimnisse vor einer Neuvergabe. Prüfe, dass keine frühere aktive Zuordnung für diese IP übrig ist.

## Sicherung, Wiederherstellung und Updates

```bash
sudo env STREAMDOCK_BACKUP_KEY=/etc/streamdock/server.key /usr/bin/node server/maintenance.cjs backup /var/lib/streamdock /root/streamdock-vor-update.sdb
sudo /usr/bin/node server/maintenance.cjs verify /root/streamdock-vor-update.sdb
sudo /usr/bin/node server/maintenance.cjs restore /root/streamdock-vor-update.sdb /root/streamdock-probe
```

Wähle für jede Sicherung einen neuen Dateinamen. Das Archiv ist mit einem separaten Passwort verschlüsselt, enthält Schlüssel und alle App-Daten und wird nach dem Schreiben geprüft. Die Wiederherstellung legt ausschließlich ein neues Verzeichnis an. Bei verlorenem Admin-Zugang ersetzt `recover-admin` den Befehl `restore`. Sichere die WireGuard-Konfiguration `/etc/wireguard/sdwg0.conf` gesondert verschlüsselt. Sie enthält den privaten Serverschlüssel. Hinterlege nichts davon im Git-Repo.

Für eine Rücksicherung auf Linux zuerst eine unabhängige Kopie des bisherigen Zustands erstellen. Dienst und Socket stoppen. Bewahre das bisherige Datenverzeichnis und den dazugehörigen Schlüssel gemeinsam in einer geschützten Sicherung auf. Übernimm aus dem geprüften Verzeichnis nur `streamdock.dat` und gegebenenfalls den neuen Startcode nach `/var/lib/streamdock` mit Besitzer streamdock und Modus 0600. Übernimm den passenden `server.key` getrennt nach `/etc/streamdock/server.key`, Besitzer root, Modus 0600. Ein normaler Restore darf keinen alten Startcode wiederverwenden. Vor dem Start prüfen, ob Zugangssperren nach dem Sicherungsdatum erneut gesetzt werden müssen. Dienst und Socket wieder starten und mit einem Testgerät prüfen. Die Probekopie anschließend sicher verwahren.

```bash
sudo bash deploy/install.sh --update
sudo systemctl status streamdock.service streamdock-media.socket
```

Bei Bedarf wechselt `sudo bash deploy/install.sh --rollback` zur vorherigen Programmversion. Das Skript verweigert ungeprüfte Änderungen an Dienstdateien und Netzregeln. Vor dem Versionswechsel wird ein verschlüsselter Datenstand unter `/opt/streamdock/rollback-data` aufbewahrt. Ein Rollback der Software setzt die Daten nicht automatisch zurück. Sichere vor jeder Änderung auch extern. Prüfe nach dem Neustart App, VPN, Sperren und die Startreihenfolge nach einem Reboot.

Der Server schreibt keine vollständigen Medienadressen in ein Zugriffsprotokoll. Prüfe auf dem Ziel die Aufbewahrung des Systemjournals und die Backups. Fehler beim Abruf werden ohne Quellgeheimnisse gemeldet. Die Datenbank ist verschlüsselt. systemd reicht den separat abgelegten Datenschlüssel als Dienstzugangsdaten ein. Eine kompromittierte laufende Instanz kann weiterhin auf die für den Betrieb nötigen Daten zugreifen.

## Partnerkatalog

Ein autorisierter HTTPS-Dienst kann eine M3U-Liste oder bei **Partnerzugang mit API-Schlüssel** auch folgendes JSON liefern. Die aufgeführten Adressen und Zeiten sind ein Schema für die Implementierung. Es gibt keinen externen Testsender hinter dieser Adresse.

```json
{
  "channels": [
    {
      "id": "own-channel-1",
      "name": "Eigener Kanal",
      "group": "Veranstaltungen",
      "format": "hls",
      "url": "https://media.example.org/1/master.m3u8",
      "programs": [
        {"start": 1800000000, "stop": 1800003600, "title": "Eigenproduktion", "description": "Beispiel"}
      ]
    }
  ]
}
```

Der Bearer-Schlüssel wird nur beim Abruf des Katalogs verwendet. Tokenbasierte Kataloge und Xtream-Importe folgen keiner Weiterleitung. Die Medien selbst benötigen direkt abrufbare HTTPS-URLs ohne zusätzliche Header. Erlaubte Formate sind `hls` und `ts`. Optional sind bis zu 500 Programme pro Sender in UTC als ganze Unix-Sekunden möglich. Der JSON-Abruf ist auf 3 MiB begrenzt. Die Installation verwaltet bis zu 2.000 Sender einschließlich Testkanälen.

Für die automatische Linkerneuerung müssen Kennung, Name, Gruppe, Format, Host, Pfad und alle für die Zuordnung relevanten URL-Parameter gleich bleiben. Nur bekannte Signaturparameter werden bei vorhandener Senderkennung aus dem Vergleich genommen. Eine geänderte Identität erfordert eine neue Freigabe. Stündlich erneuerte URLs müssen lange genug gültig bleiben. Ein erfolgreicher Katalogabruf bestätigt keine Wiedergabe aller enthaltenen Sender.

[Zurück zum PC-Start](../START_HIER.md) · [WireGuard](https://www.wireguard.com/quickstart/) · [systemd-Sockets](https://www.freedesktop.org/software/systemd/man/latest/systemd.socket.html) · [systemd-Zugangsdaten](https://systemd.io/CREDENTIALS/)
