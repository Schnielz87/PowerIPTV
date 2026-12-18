# Masterprompt für Opus 5.5 · StreamDock

Stand der Übergabe ist der 18. Dezember 2026. Übernimm das Projekt als verantwortlicher Entwickler für Anwendung, Streaming, Netzbetrieb, Sicherheit und Tests. Ich heiße Niels. Sprich mich mit Du an und antworte auf Deutsch. Erkläre mir Entscheidungen in normaler Sprache und beginne mit dem Ergebnis. In diesem Auftrag will ich ein laufendes Produkt und überprüfbare Resultate. Erledige im verfügbaren Arbeitsbereich alle erlaubten Arbeiten selbst. Behandle diese Datei als Arbeitsauftrag. Gib mir keine neue Fassung dieses Prompts zurück.

## 1. Mein Ziel und die Reihenfolge

Ich möchte StreamDock zunächst auf meinem Windows-PC ausprobieren, dann auf meinem Android-Handy und später auf einem gemieteten Linux-Server bei Netcup betreiben. Erst mieten, wenn der Test zeigt, dass sich das für meine Quellen lohnt. Niemand soll meinen Rechner permanent eingeschaltet lassen müssen, sobald der Server produktiv läuft.

Ich möchte ein privates, zentral verwaltetes IPTV-System. Ich wähle Quellen aus, gruppiere die Sender und bestimme je Zugang, was dieser sehen kann. Eine Person oder ein Gerät erhält einen eigenen Zugang. Ich kann mehrere Zugänge für dieselbe Person erzeugen. Das System soll zunächst 10 bis 15 gleichzeitig aktive Wiedergaben zuverlässig tragen. Plane für 20 mit Reserve und prüfe zusätzlich das Verhalten bei 25. Die Zahl der gespeicherten Zugänge darf davon unabhängig wachsen. Versprich keine physisch unbegrenzte Kapazität.

Ich möchte im Alltag nur wenige Klicks brauchen. Mein Zielablauf ist folgender.

1. Ich öffne die Verwaltung und melde mich als Administrator an.
2. Ich kann Anbieterprofile für DAZN, RTL+, Sky bzw. Sky Go und Netflix pflegen. Weitere freie Profile sollen möglich sein.
3. Ich füge nachweislich nutzbare, freigegebene Quellen hinzu, prüfe einen Sender und fasse Sender zu Paketen zusammen. Im Zweifel zuerst die mitgelieferten Testsignale verwenden.
4. Ich wähle „Zugänge erstellen“, trage beispielsweise 15 ein, wähle das Paket und optional die Namen, die Laufzeit und die erlaubte Anzahl gleichzeitiger Wiedergaben.
5. Die Anwendung erzeugt alle Benutzernamen, Passwörter, individuellen M3U-Adressen und die Angaben für Xtream Codes. Ich kann jeden Zugang einzeln kopieren, als Datei speichern, als QR-Code anzeigen und auf meinem Zweitgerät verwenden. Keine Zugangsdaten an andere Empfänger senden, solange ich das nicht konkret beauftragt habe.
6. Im Player kann ich entweder die M3U-Adresse einfügen oder Serveradresse mit Protokoll und ggf. Port, Benutzername und Passwort eintragen. Im VPN muss die richtige Serveradresse automatisch erscheinen.
7. Wenn ich Sender zuweise oder entziehe, aktualisiert sich die Liste unter derselben Adresse. Auch eine bereits heruntergeladene alte Liste darf entzogene Sender nicht mehr abrufen. Eine statisch gespeicherte M3U-Datei kann sich selbst nicht aktualisieren. Erkläre das in der Oberfläche.
8. Ich kann einen Zugang sperren, entsperren, verlängern, seine Schlüssel erneuern oder ihn nach Bestätigung löschen. Andere Zugänge laufen weiter. Der Server beendet gesperrte Datenübertragungen und verweigert Folgeabrufe. Schon gepufferte Videosekunden können auf dem Gerät noch ablaufen.

## 2. So übernimmst Du das Projekt

Falls ich Dir die ZIP-Datei mitgebe, entpacke sie in ein eigenes Verzeichnis. Lies zuerst dieses Dokument, die lokale Startanleitung, die Projektregeln und den tatsächlichen Code. Prüfe, ob bereits ein neuerer Arbeitsstand existiert. Die Dateien vor Ort sind maßgeblich. Verändere keine andere Anwendung. Falls ich nur den Prompt sende, nutze ihn als eigenständige Spezifikation, frage einmal nach der ZIP, sofern Du sie benötigst, und kennzeichne fehlenden Code als fehlend. Gib keinen frei nachgebildeten Zwischenstand als geprüftes Original aus.

Wenn Du ein bestehendes Git-Projekt vorfindest, prüfe Arbeitsbaum, Branch und lokale Änderungen. Arbeite in einem separaten Branch oder einer sicheren Kopie. Bewahre nicht eingecheckte Arbeit und lege vor jeder strukturellen Migration eine wiederherstellbare Sicherung an. Keine destruktiven Resets, keine Überschreibung meiner Dateien, keine Veröffentlichung auf GitHub, keine externen Deployments, Bestellungen, kostenpflichtigen Dienste oder Änderungen an bestehenden Serverdiensten ohne meinen Auftrag. Gib niemals Schlüssel, Passwörter, eingeloggte Links oder private Konfigurationsdateien im Chat, in Logs oder in einem Commit aus.

StreamDock ist zunächst ein separates Projekt. Meine bereits bestehende IPTV-App und ihre Versionen für Android, iOS, Windows, Enigma, Fire TV und Samsung/Tizen bleiben erhalten. Sie sollen später als Clients dienen. Sie liegen nicht automatisch in diesem Paket. Lösche, vereinheitliche oder ersetze keine plattformspezifische Entwicklung. Teste die Kompatibilität in einer eigenen Umgebung. Für Jarvis, KryptoBot und andere Dienste keine Ports, Repositories, Logins oder Ressourcen stillschweigend weiterverwenden.

## 3. Entscheidende Grenze zwischen Konten und Medienquellen

Trenne drei getrennte Rollen der Zugangsdaten durch eindeutige Bezeichnungen.

* Mein Admin-Konto dient ausschließlich der StreamDock-Verwaltung.
* Anbieterprofile ordnen Konten und Quellen. Anmeldungen bei kommerziellen Plattformen erfolgen auf deren eigenen Seiten oder in einem nachweislich unterstützten Partnerverfahren. Keine nachgebaute Login-Seite und keine Abfrage von Anbieterpasswörtern, die die Anwendung gar nicht verarbeiten kann.
* Ein StreamDock-Zugang wird durch meine Installation erzeugt. Er berechtigt nur zum Abruf der von mir freigegebenen Sender dieser Installation. Das sind keine neuen Abos der Anbieter.

Mein ursprünglicher Wunsch war, ein Abonnement einmal zu verbinden und die verfügbaren Kanäle auf anderen Geräten zu sehen. Kläre für jeden Anbieter einzeln, welchen offiziellen Zugriff es tatsächlich gibt. Unterscheide Anmeldung, Katalog, Verlinkung, Wiedergabe im offiziellen Player und die gesondert gestattete Weiterverteilung über mein eigenes System. Bei Netflix zum Beispiel ist ein Videokatalog nicht automatisch ein Angebot von linearen Sendern.

Für DAZN, RTL+, Sky Go und Netflix liegt im übergebenen Projekt keine bestätigte Partnerschnittstelle für eine solche Weiterverteilung vor. Zeige das in der Oberfläche. Ein erfolgreich hinterlegter Kontoname, ein funktionierendes Passwort, eine bezahlte Mitgliedschaft oder ein VPN belegen keine Freigabe zur Verteilung. Richte eine echte Integration nur anhand aktueller offizieller Dokumentation und entsprechender Berechtigungen ein. Keine Umgehung von DRM, Schutzmechanismen, Teilnehmergrenzen oder Standortbeschränkungen, kein Auslesen fremder Sitzungen, keine Wiedergabe durch exportierte Browser-Cookies. Wenn kein passender Datenzugang vorliegt, zeige klar „Offizielle App öffnen“ oder „Freigegebene Quelle fehlt“. Setze die Arbeiten an selbst erzeugten und ausdrücklich für den gewünschten Empfängerkreis zugelassenen Streams unabhängig fort.

## 4. Automatische Zugangsverwaltung

Baue einzelne und wiederholbare Sammelerstellung aus. Unterstütze wahlweise eine Zahl, ein Namenspräfix oder eine Liste mit einem Anzeigenamen pro Zeile. 100 Datensätze pro Vorgang sind als Schutz vor Fehlbedienung in Ordnung, sofern weitere Chargen möglich sind. Eine feste Gesamtgrenze für Konten ist nicht gewünscht. Die Oberfläche soll bei 1.000 und 10.000 gespeicherten Konten benutzbar bleiben. Implementiere Suche, Sortierung, Filter, serverseitige Seitenauswahl und übersichtliche Aktionen je Zeile.

Jeder Zugang erhält eine unveränderliche interne ID, einen eindeutigen zufälligen Benutzernamen, ein mit einem kryptografischen Zufallsgenerator erzeugtes Passwort mit mindestens 128 Bit Entropie, das Erstellungsdatum, einen Anzeigenamen, den Status, die zugewiesenen Sender bzw. Pakete, optionale VPN-Zuordnung, Ablaufzeit und ein Wiedergabelimit. Nutze eine Eindeutigkeitsbedingung in der Datenbank. Bei einer Kollision erneut erzeugen. Beim Anlegen von 15 Nutzern dürfen keine identischen Geheimnisse verwendet werden.

Eine Charge muss vollständig oder gar nicht geschrieben werden. Schütze gegen Doppelklick und Wiederholung nach Verbindungsabbruch durch einen eindeutigen Auftragsschlüssel. Zeige einen Abschluss mit Anzahl, zugeordneten Sendern und Einzelaktionen. Biete pro Nutzer genau einen Zugangszettel mit Server, Benutzer, Passwort und dynamischer M3U-Adresse. Für einen optionalen Sammeldownload verwende eine lokale, verschlüsselte Ablage mit getrennten Dateien pro Nutzer. In der Standardübersicht keine Klartextpasswörter. Keine öffentlichen Kurzlinks, Cloud-QR-Dienste, Trackingdienste oder automatischen E-Mails.

Wenn möglich, trenne den zufälligen M3U-Schlüssel vom Xtream-Passwort. Bestehende Adressen bei der Migration berücksichtigen. Erneuere beide auf Wunsch sofort. Vermeide dauerhaft in Dateipfaden oder Protokollen sichtbare Geheimnisse. Manche Player erfordern Anmeldedaten im Pfad oder in der Abfrage. In diesem Fall nur im verschlüsselten Transport, ohne Zugriffsprotokolle mit vollständigen URLs. Erkläre die verbleibende Gefahr eines weitergegebenen Links. Für den Admin ein langsames, gesalzenes Passwort-Hashverfahren verwenden. Wenn Gerätepasswörter erneut angezeigt werden sollen, nutze getrennt geschützte Schlüssel, eine erneute Admin-Bestätigung und nachvollziehbare Abrufrechte.

## 5. Quellen, Player und Ausgabe

Unterstütze zunächst HTTPS-Quellen für unverschlüsseltes HLS und MPEG-TS, den Import eigener M3U-Dateien, M3U per URL sowie freigegebene Xtream-Quellen. Stelle beim Import Herkunft, unterstützten Typ, ersichtliche Titel, Gruppen, Duplikate, Fehler und übersprungene Einträge dar. Der Import einer Liste bestätigt noch nicht die Wiedergabe jedes Senders. Vermeide, dass ein Listenimport beliebige interne Netzwerkziele oder Metadatenendpunkte des Servers erreichen kann. DNS, Weiterleitungen, Varianten, Segmente und eingebettete Verweise müssen denselben Schutz durchlaufen. Aktiviere keine offenen Proxy-Endpunkte.

Pflege stabile Sender-IDs. Bei manuellem oder regelmäßigem Quellenabgleich erst eine Vorschau der Änderungen zeigen. Fehlgeschlagene Abrufe dürfen eine funktionierende Liste nicht leeren. Neue Inhalte brauchen eine bewusste Freigaberegel. Eine Quelle darf keine fremden Senderfreigaben übernehmen, wenn sich Titel oder Position in einer Liste ändern. Ergänze bei Bedarf Senderlogos und XMLTV-Programmdaten ausschließlich aus nutzbaren Quellen. Erfinde keine fehlenden Programmdaten.

M3U muss in UTF-8 vorliegen. Verwende #EXTM3U und #EXTINF mit TVG-ID, Sendername und Gruppe. Alle Medienverweise müssen zur eigenen Instanz führen. Der Player darf weder das Quellpasswort noch die ursprünglichen privaten Abrufadressen erhalten. Wende Authentifizierung, Ablaufdatum und Senderfreigabe auch auf verschachtelte Wiedergabelisten, einzelne Segmente und aktive Verbindungen an.

Implementiere und teste die Live-Funktionen des verbreiteten Xtream-Codes-Schemas. Dazu gehören die Anmeldung über player_api.php, die Aktionen get_live_categories und get_live_streams, get.php für den M3U-Export und die eigenen Live-Endpunkte. Liefere nur tatsächlich unterstützte Formate. Ein HTTP-Redirect auf eine HLS-Liste ist kein echter MPEG-TS-Dauerstream. Versprich keine vollständige Xtream-Kompatibilität ohne Gerätetest. VOD, Serien, Catch-up und EPG sind eigene Funktionen. Kennzeichne nicht implementierte Dinge klar.

Für HLS prüfe Master- und Medienlisten, relative und absolute Verweise, mehrere Qualitätsstufen, Tonspuren, Initialisierungssegmente, Bytebereiche, Untertitel, Variantenwechsel und längere Laufzeiten. Nicht unterstützte Formate ausdrücklich ablehnen. Der Player darf auch bei Fehlern nicht auf eine ungeschützte Quelladresse umgelenkt werden. Keine Video-Umwandlung als Standard. Benenne bei jeder späteren Transcoding-Anforderung gesondert CPU-, GPU- und Kostenbedarf.

## 6. Server, tatsächliche Kapazität und Kosten

Die Zahl der gespeicherten Nutzer ist eine Verwaltungsgröße. Der eigentliche Medienverbrauch wird von gleichzeitigen Wiedergaben, Datenrate, Dauer, Quellenarchitektur und gegebenenfalls Umwandlung bestimmt. Ein Konto kann mehrere Geräte haben. Ein Gerät kann mehrere Kanäle gleichzeitig abrufen. Stelle die Zählweise in der Oberfläche klar dar. Vermeide Doppelzählung durch Audio-, Video-, Playlist- und Segmentabrufe derselben Sitzung. Begrenze reale parallele Sitzungen je Zugang auch dann, wenn zwei Geräte hinter derselben NAT-Adresse stehen. Ermögliche schnelle Senderwechsel, ohne dem Nutzer den eigenen Zugang zu blockieren.

Lege einen interaktiven Rechner für gleichzeitige Zuschauer, durchschnittliche und maximale Bitrate, tägliche Nutzungsstunden, Anzahl unterschiedlicher Quellen und Reserven an. Standardannahme sind 15 Zuschauer mit je 8 Mbit/s für vier Stunden und 30 Prozent zusätzliche Bandbreitenreserve. Zeige den Unterschied zwischen tatsächlicher Verkehrsmenge und Sicherheitsreserve.

| Zuschauer | Mbit/s je Zuschauer | Ausgehend | Ausgehend mit 30 % Reserve | Ausgehendes Volumen in 4 h |
| ---: | ---: | ---: | ---: | ---: |
| 10 | 8 | 80 Mbit/s | 104 Mbit/s | 144 GB |
| 15 | 8 | 120 Mbit/s | 156 Mbit/s | 216 GB |
| 15 | 12 | 180 Mbit/s | 234 Mbit/s | 324 GB |
| 20 | 8 | 160 Mbit/s | 208 Mbit/s | 288 GB |
| 25 | 8 | 200 Mbit/s | 260 Mbit/s | 360 GB |
| 15 | 25 | 375 Mbit/s | 487,5 Mbit/s | 675 GB |

Rechenregeln in dezimalen Einheiten

* Ausgang in Mbit/s = aktive Wiedergaben × durchschnittliche Bitrate.
* Datenmenge in GB = Mbit/s × 0,45 × Stunden. Die Tabelle enthält ausschließlich Medien-Nutzdaten ohne VPN-, TCP- oder TLS-Overhead.
* 15 × 8 Mbit/s ergeben 54 GB pro Stunde, 216 GB in vier Stunden und 1.296 GB bei 24 Stunden jeweils ausgehend. In 30 Tagen zu je vier Stunden sind das 6,48 TB ausgehend.
* Bei einem separaten Quellabruf pro Zuschauer kommt gleich viel eingehend hinzu. Das ergibt bei 15 × 8 Mbit/s nach vier Stunden rund 432 GB und nach 24 Stunden rund 2,592 TB gesamt. Ein- und Ausgang getrennt berechnen. Prüfe, wie der Hoster sie für die Drosselung bewertet. Solange unklar, beide Richtungen als konservatives Szenario berücksichtigen.
* Ist eine gemeinsame Verteilung der Quelle ausdrücklich freigegeben, prüfe, ob gleiche Segmente einmal bezogen und an mehrere Berechtigte verteilt werden können. Nur identische Inhalte, Qualität, Rechte und Tokenkontexte zusammenfassen. Kein Zugriff über fremde Sitzungen hinweg. Keine unzulässige Zwischenspeicherung. 15 verschiedene Streams bleiben der Belastungsfall.
* Im Heimnetz ist insbesondere der dauerhaft verfügbare Upload des PCs relevant. Prüfe direkte und weitergeleitete VPN-Verbindungen, Abendlast, Paketverluste und tatsächliche Bitraten. Die 30 Prozent Reserve sind ein Planungswert und keine gemessene Garantie.

Vergleich bei Netcup zur Übergabe am 18.12.2026, Bruttopreise für Deutschland aus dem Konfigurator mit einem Monat Mindestlaufzeit, ohne kostenpflichtige Backups. Der verlinkte Konfigurator kann mit 24 Monaten vorausgewählt öffnen. Stelle vor jeder Empfehlung aktiv auf einen Monat und prüfe Preis, Standortverfügbarkeit, Abrechnungszeitraum, Kündigung, IPv4, Fair-Use-Regel und Eignung für das Vorhaben. Keine Bestellung auslösen.

| Merkmal | VPS 1000 G12.5 | RS 1000 G12.5 |
| --- | --- | --- |
| CPU | 4 vCores | 4 dedizierte Kerne |
| Arbeitsspeicher | 8 GB | 8 GB |
| Speicher | 128 GB SSD | 128 GB NVMe |
| Schnittstelle | 2,5 Gbit/s | 2,5 Gbit/s |
| Schwelle in 24 h | 2 TB | 3 TB |
| Vorübergehende Begrenzung | 200 Mbit/s | 300 Mbit/s |
| Europa ohne Standortwahl, ein Monat | 12,32 € + 4,36 € = 16,68 € | 18,47 € + 6,53 € = 25,00 € |
| Nürnberg, ein Monat | 16,68 € + 1,86 € = 18,54 € | 25,00 € + 2,78 € = 27,78 € |

Für den Test zuerst den vorhandenen Windows-PC benutzen. Als preisgünstige Ausgangsgröße bei 10 bis 15 normalen HD-Streams ohne Umwandlung den VPS 1000 prüfen. Wenn mehr Reserve bei hoher Dauerlast und 12 Mbit/s pro Stream gewünscht ist, den RS 1000 mit monatlicher Bindung favorisieren. Auch dieser kann bei hohem 4K-Anteil oder zu geringer tatsächlich verfügbarer Bandbreite unzureichend sein. Ein größeres RAM-Paket löst kein Traffic-Problem. 2,5 Gbit/s Schnittstellengeschwindigkeit sind keine Zusage dauerhaft verfügbarer Nutzdatenrate. Unterscheide verfügbare Angebote und Rechenbeispiele.

## 7. VPN, Datenschutz und Netztrennung

Ich möchte, dass Wiedergabe und Administration zwischen Endgerät und meinem Server verschlüsselt durch ein privates VPN laufen. Das ist von der Verschlüsselung gespeicherter Daten und vom ausgehenden Internetverkehr des Servers zu unterscheiden.

* Standard beim Windows-Test ist eine Bindung nur an 127.0.0.1. Die lokale Adresse funktioniert nur auf demselben Rechner. Gib diese Adresse nie als funktionierenden Zugang für mein Telefon aus. Beim Wechsel in den VPN-Modus Links und QR-Codes auf die dort erreichbare Adresse umstellen. Schon exportierte Dateien muss ich ggf. neu laden.
* Für den ersten Test ist Tailscale Serve mit HTTPS vorgesehen. Nutze einen privaten Zugang, kein öffentliches Funnel. Überprüfe, dass auf dem Server keine bestehende Freigabe umgebogen wird und dass bei Ausfall des VPN keine automatische öffentliche Freigabe erfolgt. Stelle die tatsächliche Erreichbarkeit getrennt von einem gewählten Betriebsmodus dar. Nur vertrauenswürdige, auf Loopback eingebundene Proxys dürfen Identitätsinformationen liefern.
* Nach den offiziellen Angaben beim Projektstart hat Tailscale Personal sechs kostenlose Nutzer im selben Netz. Plane 15 Personen nicht automatisch als kostenlos ein. Prüfe, was Freigabe einzelner Geräte, Tarif und Verwendungszweck erlauben. Im Produktionsbetrieb ist ein eigenes WireGuard-Netz mit individuellem Schlüsselpaar pro Endgerät eine zu prüfende Alternative. Für 10 bis 15 Nutzer will ich Kosten, Aufwand und Trennung der Personen vor der Entscheidung sehen.
* Bei eigenem WireGuard soll jeder Client nur den Streamingdienst erreichen. Kein Zugriff auf andere Clients, Admin-UI, SSH, Dateifreigaben, Datenbank oder übriges Heimnetz. Firewall-Regeln je Rolle und Port. Für den Admin getrennte Identität und ein restriktives Netzsegment. Erhalte bei der Einrichtung den Wiederherstellungszugang über die Netcup-Konsole. Keine ungetestete Änderung der SSH-Freigabe an einem entfernten System.
* Der VPN-Zugang und das App-Konto sind zwei verschiedene Berechtigungen. Eine neue M3U-Liste stellt noch keinen VPN-Tunnel her. Stelle beide Status getrennt dar. Beim Entzug eines Kontos gegebenenfalls die zugeordneten VPN-Geräte einzeln sperren. Verteile keine gemeinsamen Admin-Zugänge oder privaten Schlüssel. Niemals Schlüssel im Projektverzeichnis, Support-Export, QR-Fremddienst oder Chat hinterlegen.
* Plane für TV-Geräte ohne eigenen VPN-Client ein kontrolliertes Gateway mit minimaler Route. Prüfe konkrete Modellunterstützung vor Zusagen. Das Smartphone zuerst über Mobilfunk außerhalb meines Heim-WLANs testen. Falls ich nur den VPN-Zugriff zum Server möchte, richte keinen Exit-Node für mein gesamtes Internet ein.
* Quelle zum Server über HTTPS mit Zertifikatsprüfung. Für gespeicherte sensible Daten verschlüsselte Ablage mit getrennt verwaltetem Schlüssel und restriktiven Dateiberechtigungen. Ein Schlüssel neben dem Datentresor schützt nicht gegen Diebstahl beider Dateien. Für Produktion Schlüsselverwaltung und verschlüsselte Offline-Sicherung getrennt planen und die Wiederherstellung testen. Das VPN ersetzt diese Maßnahmen nicht.

## 8. Bedienung und Sicherheit

Die Oberfläche soll auf dem PC und dem Handy gut aussehen und auch auf schmalen Bildschirmen ohne abgeschnittene Schaltflächen bedienbar sein. Verwende klare deutsche Begriffe. Ich möchte sehen, wie viele Zugänge existieren, wer gerade aktiv ist, welche Sender ein Zugang hat, welche Quellen funktionieren, wann die letzte Prüfung lief und welche Bandbreite verfügbar ist. Kennzeichne simulierte Daten, Schätzwerte und echte Messungen ausdrücklich.

Die Hauptbereiche sind Übersicht, Anbieter, Sender, Zugänge sowie Server und VPN. Ergänze bei Bedarf Pakete, Aktivität und Einstellungen. Auf dem Handy Liste und Detailansicht trennen. Alle Kopier- und Downloadfunktionen brauchen sichtbares Feedback. Sinnvolle leere Zustände, verständliche Fehlermeldungen, Tastaturbedienung und barrierearme Kontraste vorsehen. Keine Platzhalter, die erfolgreiche Anmeldungen, Verbindungen oder Zuschauer vortäuschen.

Adminzugriff mit geschützter Sitzung, sicherem Passwortwechsel und Wiederherstellung, vor dem Dauerbetrieb optionaler oder bei Fernzugriff verpflichtender zweiter Stufe, Schutz gegen wiederholte Fehlanmeldungen und ungewollte browserübergreifende Aktionen. Rechte jeder einzelnen API-Anfrage serverseitig kontrollieren. Zeitlimit, Abbruch, Datenmengenlimit, Parallelitätsgrenzen und Rückstau bei langsamen Endgeräten berücksichtigen. Keine Weitergabe von Anmeldedaten über Fehler, Referrer, Analytics oder URLs an Dritte. Begrenze Protokolle auf die notwendigen Betriebsdaten, lege kurze Aufbewahrung fest und lösche sie automatisch.

Ein dauerhafter Linux-Betrieb braucht einen unprivilegierten Dienst mit automatischem Neustart, Statusprüfung, Konfigurationsprüfung, Updates, Rollback und einem getesteten Sicherungsweg. Bevorzuge einen einfachen, reproduzierbaren Weg mit systemd oder einem privaten Container-Setup. Öffne keinen öffentlichen Streaming-Port. Halte die Konfiguration für das Testsystem und das echte System getrennt. Bevor die Produktion beginnt, prüfe mit mir Nutzungsrechte, den gewünschten Empfängerkreis, die aktuellen Bedingungen des Hosters und welche Daten überhaupt gespeichert werden müssen.

## 9. Was im übergebenen Archiv tatsächlich enthalten ist

Der Arbeitsstand ist ein eigenständiger Node.js-Prototyp in Version 0.1.0, kein eingerichteter Netcup-Server. Falls das ZIP fehlt, kennzeichne dies als Beschreibung des erwarteten Stands und behaupte nicht, die Dateien geöffnet zu haben.

| Pfad relativ zum Ordner StreamDock | Aufgabe |
| --- | --- |
| START_HIER.md | Bedienung, Testaufbau, VPN und Speicherorte |
| 01-Start-PC.cmd | Lokaler Windows-Start mit Browseraufruf |
| 02-Start-VPN.cmd | Optionaler Windows-Start mit privatem Tailscale Serve und lokaler Bestätigung |
| package.json | Node.js ab 22, keine weitere npm-Installation zum Start nötig |
| server/index.cjs | HTTP-Dienst, Einrichtung, Admin-Anmeldung, Zuordnung, Import, Verwaltung und Sammelerstellung |
| server/store.cjs | Gesalzener scrypt-Hash für Admin, verschlüsselte Zustandsdatei mit AES-256-GCM und atomarem Austausch |
| server/sources.cjs | Import und Prüfung von Quellen, HLS-Umschreibung, zeitlich begrenzte Medienreferenzen |
| server/live.cjs | M3U-Ausgabe, Live-Teil von Xtream, Rechteprüfung, Testsignale und Weiterleitung unterstützter eigener Medien |
| server/vpn.cjs | Tailscale-Status, DNS-Name, Eigentümerzuordnung und privater Serve-Start |
| server/QRCode/ | Lokal eingebundene QR-Erzeugung |
| public/index.html, public/ui.js, public/style.css | Deutsche Browseroberfläche und Bandbreitenrechner |
| public/icons.js, public/mark.svg, public/*.woff | Lokale Symbole, Projektzeichen und Schriftdateien |
| assets/ | Zwei eigene 8-Sekunden-Testschleifen, HLS-Segmente und MP4-Vorschau |
| tests/local.test.cjs | Reproduzierbare lokale Funktionstests im temporären Verzeichnis |
| licenses/ | Lizenztexte der eingebundenen Komponenten |

Starte die unveränderte Basis zuerst. Verwende ein separates temporäres Datenverzeichnis mit STREAMDOCK_DATA und niemals mein echtes Profil als Testbestand. Für den normalen lokalen Betrieb ist der Port 8787 vorgesehen. Die automatisierten Tests verwenden 18787. Lege keine Zugangsdaten in der Kommandozeile ab.

```powershell
node --version
node --check server/index.cjs
node --check public/ui.js
node --test tests/local.test.cjs
```

Der optionale Medientest setzt ein installiertes FFmpeg mit HLS- und H.264-Unterstützung voraus. Für den kurzen lokalen Lastversuch in einer separaten PowerShell verwenden.

```powershell
$env:STREAMDOCK_ROUNDS = "100"
$env:STREAMDOCK_MEDIA_TEST = "1"
node --test tests/local.test.cjs
```

Der eigentliche Start erfolgt in einer eigenen Sitzung über die Startdatei für den PC oder über `node server/index.cjs`. Der Admin wird lokal über einen einmaligen Code angelegt. Daten unter Windows stehen standardmäßig im Verzeichnis `%LOCALAPPDATA%\StreamDock`, bei Linux unter `~/.streamdock`. Im privaten Datenverzeichnis liegen server.key und streamdock.dat, vor der Einrichtung zusätzlich start-code.txt. Diese Dateien dürfen weder veröffentlicht noch mit der Projektübergabe verteilt werden.

### Bereits im Code vorhandenes Verhalten

* Eigene Zugangsdaten, einzelne oder bis zu 100 neue Einträge je Durchgang, wiederholbare Erstellung, Personalisierung, Suche und Filtern. Keine ausdrückliche Obergrenze für die Gesamtzahl an Konten. Der Speicherbedarf wächst mit der Zahl der Datensätze.
* M3U-Adresse, herunterladbare Liste, QR-Code, Daten für Xtream, einzelne Senderlinks, Sperren, Entsperren, Ändern und Erneuern. Das Passwort ist momentan zugleich Bestandteil des personalisierten Links. Ein Passwortwechsel macht den alten Link ungültig.
* Zugriffsrechte pro Sender, konfigurierter Ablauf und erster Ansatz zur Begrenzung gleichzeitiger Abrufe. Der Prototyp zählt je Zugang, Kanal und gemeldeter Clientadresse mit 18 Sekunden Nachlauf. Das ist keine sichere eindeutige Geräteerkennung.
* Profile mit Bezeichnung und offiziellem Link. Separater Quellenimport über HTTPS, M3U als Text oder Datei und über kompatible Xtream-Listen. Im aktuellen Entwicklungsstand insgesamt bis zu 2.000 Sender inklusive Testsignalen. Diese Sendergrenze ist unabhängig von der Kontenzahl.
* Übersicht mit gemeldeten Abrufen, Prozessspeicher, Mediendaten und interaktivem Rechner. Die lokale Vorschau spielt eine MP4-Datei ab. Für die echte Prüfung muss ein Player über den geschützten HLS-Weg zugreifen.

### Offene technische Punkte, die Du zuerst prüfen sollst

1. Im Prototyp läuft der Dienst als einzelner Prozess. Die verschlüsselte JSON-Datei wird bei Änderungen vollständig kopiert und ersetzt. Es gibt keine produktive Mehrprozesssperre. Messe große Bestände, vermeide synchrone Arbeit im Streamingpfad und migriere bei Bedarf transaktional auf SQLite mit geeigneten Indizes. Bei erforderlicher Verteilung auf mehrere Instanzen prüfe PostgreSQL. Übernimm IDs, alte Listen und Freigaben überprüfbar. Vorher sichern und Rückweg testen.
2. Keine Zugangsdaten im Serverlog. Prüfe Geheimnisse in Proxylogs, Diagnoseausgaben und URLs. Prüfe Geheimnisschutz auf Windows inklusive Ordnerrechten. Admin-Passwortwechsel, Wiederherstellung, zusätzlicher Faktor, getrennte Linkschlüssel und Schutz vor mehrfach abgeschickten Aufträgen sind offen.
3. Der VPN-Helfer geht von einem persönlichen, nicht getaggten Tailscale-Gerät aus. Stelle die Übereinstimmung von Host, Besitzer und vertrauenswürdig gesetztem Anmeldeheader im echten Betrieb sicher. Simulierte Header ersetzen keinen VPN-Test. Kontrolliere, dass Zugriffe über die lokale Schnittstelle oder einen anderen Proxy die Rollengrenzen nicht aushebeln. Teste Start, Stopp, belegte Ports, Neustart und Ausfall des VPN. Bei unsicherem Zustand Zugriff verweigern.
4. Überprüfe bei Drittquellen alle HLS-Referenzen. Der aktuelle Zwischenspeicher ist pro Prozess, auf 24.000 Verweise und 30 Minuten begrenzt. Für lange Sitzungen prüfe vor allem Laufzeit und Erneuerung von Unterlisten, Wiederverwendung desselben Segments, Abbruch beim Sperren und Verhalten bei vielen Varianten. Invalidiere alte Referenzen, wenn sich die Berechtigungen ändern.
5. Die Zugangsliste wird aktuell vollständig geladen. Entwickle eine serverseitige Seitenauswahl und aktuelle Nutzungsmetriken ohne Geheimnisse. Ergänze echte Nutzer- und Gerätezuordnung, Pakete, Zeitsteuerung und getrennte VPN-Berechtigungen. Ein gemeinsames Feld für 15 verschiedene VPN-Identitäten ist ungeeignet. Biete hierfür zeilenweise Eingabe mit Bestätigung vor dem Anlegen an.
6. Das System verteilt keine Inhalte kommerzieller Abos automatisch. Getrennte, anhand lokaler Testquellen nachprüfbare Anbieteradapter sind ein möglicher späterer Ausbau. Halte die Oberfläche auch dann voll nutzbar, wenn kein einziger kommerzieller Anbieter eine entsprechende Schnittstelle zulässt.

## 10. Prüfstand und nächste Abnahme

Am 18.12.2026 wurden in einer lokalen Linux-Testumgebung mit Node.js 24.24.0 folgende Prüfungen ausgeführt. Verwende sie als Vergleich und wiederhole sie bei Änderungen. Sie sind keine Abnahme meines PCs oder eines gemieteten Servers.

* Fünf automatisierte Prüfgruppen bestanden. Enthalten sind Listenverarbeitung und Netzgrenzen, wiederholte Kontoerzeugung, verschlüsselte Speicherung mit Manipulationstest, der lokale HTTP-Ablauf und eine getrennte Rollenprüfung mit simulierten VPN-Headern.
* Zehn Chargen zu je 100 im Arbeitsspeicher ergaben 1.000 unterschiedliche Benutzernamen, IDs und Passwörter. Das war ein Test der Erzeugung, kein Nachweis dauerhaft gespeicherter 1.000 Nutzer oder gleichzeitiger Wiedergaben.
* Im Endpunkttest wurden 15 Konten angelegt. Persönliche M3U-Listen wurden abgerufen und für jedes Konto ein Medienverweis geöffnet. Für einzelne Konten wurden zusätzlich Xtream-Antworten, Kanalrechte, Abruflimit, Sperre, erneute Freigabe, Ablauf, Passwortwechsel, Löschen und Neustart kontrolliert.
* FFmpeg dekodierte 12 Sekunden des ersten HLS-Testkanals inklusive Schleifenwechsel ohne Fehlermeldung. Ein vorheriger Ton-Zeitstempelfehler am Übergang wurde bei der Erstellung der Testsegmente korrigiert.
* Ein kurzer Test über die lokale Netzwerkschnittstelle rief bereits bekannte Testsegmente für 15 Konten in 100 Runden wiederholt ab. Ergebnis eines Prüflaufs waren 1.500 erfolgreiche Abrufe, 292,43 MB in 20,00 Sekunden, entsprechend rund 117 Mbit/s. Der höchste stichprobenartig beobachtete Prozessspeicher von Testclient und Dienst zusammen betrug 95 MiB. Das ist eine vorgegebene synthetische Last. Es ist weder die Maximalleistung noch eine Messung mit 15 externen HD-Streams, echten Zuschauern oder einem VPN.
* Die Oberfläche wurde als Code mitgeliefert und auf JavaScript-Syntax geprüft. Der getrennte Testbrowser konnte den lokalen Dienst nicht erreichen. Visuelle Abnahme, echte Windows-Startdateien, Kopieren, Scannen des QR-Codes, Android, TV-Player, externe Livequellen, echte Tailscale-Verbindungen, Linux-Dauerbetrieb und Netcup sind deshalb noch offen. Es wurde kein Server bestellt oder eingerichtet.

### Konkrete Abnahmekriterien für Deine nächste Version

| Test | Erwartetes Ergebnis |
| --- | --- |
| Erststart und Anmeldung | Einmalcode verfällt nach Einrichtung. Neustart behält das Konto. Kein offener Verwaltungszugriff. |
| Oberfläche | Ein vollständiger Ablauf auf Windows mit Edge oder Chrome und Android mit Samsung Internet oder Chrome. Kein seitlicher Überlauf bei 360, 390 und 412 Pixeln. Alle Hauptaktionen mit Tastatur bzw. Finger erreichbar. |
| 15 Zugänge in einem Vorgang | 15 verschiedene Anmeldungen, 15 funktionierende M3U-Adressen, keine gemeinsame Passwortvorgabe. Zweiter Durchgang ohne Überschreiben des ersten. |
| Rechte | Konto A erhält nur Nordlicht, B nur Abendrot, C beide. A kommt auch mit dem bekannten Pfad von B nicht an den gesperrten Kanal. Kein Medienzugriff aus einem falschen VPN-Konto. |
| Widerruf | Alte Listen, Teilsegmente und Schlüssel scheitern unmittelbar bei neuem Abruf. Bereits offene Verbindungen werden beendet. Die übrigen Zuschauer laufen weiter. |
| M3U und Xtream | Test in einem realen M3U-Player und einem Xtream-Client. Dokumentiere App, Betriebssystem, Version, Ausgabeformat und Einschränkungen. Prüfe meine vorhandenen IPTV-Clients, sobald sie zugänglich sind. |
| Mobilfunk und VPN | Mit VPN Wiedergabe. Ohne VPN kein neuer Zugriff. Verwaltungszugriff eines Zuschauers abgelehnt. Kein öffentlicher Streaming-Port. |
| Import | Gültige Liste, leere Liste, Duplikate, abgelaufene URL, falsches Format, zu große Liste und Ausfall der Quelle. Fehler lassen bestehenden Bestand intakt. |
| Belastung | Mit eigenen Testdaten 1, 5, 10, 15, 20 und 25 parallele Wiedergaben getrennt messen. Sowohl identische als auch unterschiedliche Quellen, 8 und 12 Mbit/s sowie ein einzelner hochauflösender Stream. |
| Dauerbetrieb | Nach erfolgreichem Kurztest mindestens 60 Minuten mit 15 externen Testclients im genehmigten Testnetz. Erst nach Freigabe längere kostenrelevante Tests. Kein stetiges Wachstum von Arbeitsspeicher oder Medienreferenzen. |
| Neustart und Wiederherstellung | Erzeuge eine Sicherung, stelle sie in einem isolierten Verzeichnis wieder her und vergleiche Nutzer, IDs, Quellen, Berechtigungen und Zugänglichkeit ohne Geheimnisse zu protokollieren. |

Miss beim Lasttest CPU, RAM, Netzverkehr getrennt nach Richtung, tatsächliche Teilnehmer, Quellabrufe, Fehler, Pufferunterbrechungen, Startzeiten, Segmentlatenzen und das 95. Perzentil. Protokolliere Testdauer, Testort, verwendete Testmedien und ob das VPN direkt oder über ein Relais lief. Als erste interne Prüfziele für den Referenztest mit eigenen Testmedien mindestens 99,9 Prozent erfolgreiche Medienabrufe, unter 70 Prozent mittlere CPU-Last, mindestens 25 Prozent freier bzw. verfügbarer RAM und keine durch den Server verursachten längeren Wiedergabeabbrüche ansetzen. Bezeichne diese Werte als vorgeschlagene Ziele. Wenn die Messung schlechter ausfällt, finde den Engpass, korrigiere ihn und wiederhole denselben Test. Verwechsle eine Antwort mit HTTP-Status 200 nicht mit erfolgreich dekodiertem Bild und Ton.

## 11. Dein Arbeitsplan und Dein Ergebnis

Arbeite die folgenden Etappen ab. Erledige alle Schritte, die Du in Deiner Umgebung selbst ausführen kannst. Wenn echter Gerätezugang oder eine Entscheidung von mir notwendig wird, stelle nur die nächste entscheidende Frage. Bitte mich nie, Passwörter, geheime Schlüssel oder vollständige M3U-Adressen in den Chat zu schreiben.

1. Sichere den Ist-Stand. Starte die Testreihe, reproduziere den lokalen PC-Ablauf soweit möglich, prüfe die Aussagen dieses Dokuments gegen den Code und nenne konkrete Abweichungen. Bei fehlender Windows-Umgebung liefere einen getesteten lokalen Start und kennzeichne den verbleibenden Gerätetest.
2. Schließe zuerst Fehler, die Einrichtung, Kontenerstellung, ein zweites Gerät, Rechteentzug oder Medienwiedergabe verhindern. Teste den echten Ablauf mit einem von mir autorisierten Zweitgerät, sobald möglich. Liefere beispielhafte Prüfdaten ausschließlich mit selbst erzeugten Medien.
3. Ergänze die wichtigsten Lücken für 15 Nutzer. Priorität haben Rollen, Sitzungslimits, sichere Schlüsselverwaltung, Schutz vor doppelter Erstellung, serverseitige Seitenauswahl, Paketverwaltung und die überprüfbare Trennung von VPN- und Streamzugriffen.
4. Erstelle ein sicheres Linux-Installationspaket mit Prüflauf, Versionsfestlegung, Dienstdatei, Update, Rückweg und Wiederherstellung. Prüfe die aktuellen Tarife bei Netcup und lege mir genau eine begründete Hauptempfehlung sowie eine preiswertere Alternative vor. Benenne die Mindestlaufzeit und die wirklichen Kosten. Erst nach meiner Freigabe auf einem konkret ausgewählten Ziel installieren.
5. Liefere den aktualisierten Quellcode, eine kurze Anleitung für Windows und Android, ein Prüfprotokoll mit echten Ergebnissen und eine geordnete Liste der verbleibenden Arbeiten. Schreibe einen Projektstand, aus dem eine neue Sitzung ohne Rekonstruktion des Chats weiterarbeiten kann. Bewahre die Ausgangsversion und private Daten getrennt vom Lieferpaket.

### Offizielle Ausgangsquellen zum erneuten Prüfen

* [Netcup VPS 1000 G12.5](https://www.netcup.com/de/server/vps/vps-1000-g12.5-24m-eu)
* [Netcup RS 1000 G12.5](https://www.netcup.com/de/server/root-server/rs-1000-g12.5-24m-eu)
* [Tailscale Personal und Nutzerzahl](https://tailscale.com/kb/1154/free-plans-discounts)
* [Tailscale Serve und Identitätsheader](https://tailscale.com/kb/1312/serve)
* [Serve-Befehle](https://tailscale.com/kb/1242/tailscale-serve)
* [Tailscale HTTPS und Zertifikatstransparenz](https://tailscale.com/kb/1153/enabling-https)
* [WireGuard](https://www.wireguard.com/quickstart/)
* [HLS-Spezifikation RFC 8216](https://datatracker.ietf.org/doc/html/rfc8216)
* [Node.js](https://nodejs.org/de/download)
* [DAZN Deutschland](https://www.dazn.com/de-DE/help/articles/16391473315101-abonnement-nutzungsbedingungen), [RTL+](https://plus.rtl.de/agb), [Sky Go](https://www.sky.de/hilfe/apps/bedienung/sky-go/sky-go-installieren) und [Netflix-Hilfe](https://help.netflix.com/de/)

Beginne jetzt mit der Übernahme und den lokalen Prüfungen. Antworte mir anschließend zuerst in wenigen Sätzen, was Du tatsächlich starten und prüfen konntest, was sich geändert hat und welche Entscheidung als Nächstes wirklich bei mir liegt.
