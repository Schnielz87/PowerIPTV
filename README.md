# PowerIPTV

Android-IPTV-App (Smartphone, Tablet, Android TV / Fire TV) im Stil von IPTV Smarters –
mit **eingebautem VPN**, **Offline-Downloads** und **eigenen Favoritenlisten**.

📖 **Bedienungsanleitung (Word):** [docs/PowerIPTV-Anleitung.docx](docs/PowerIPTV-Anleitung.docx)

## Ordner / Varianten

| Ordner | Geraete | Datei im Release |
|---|---|---|
| `Android/` | Handy, Tablet, Android TV, **Fire TV mit Fire OS** (Fire TV Stick Lite/3. Gen., 4K, 4K Max, 4K Plus, Cube) | `PowerIPTV-v1.1.x.apk` · Google Play: Variante `play` (App-Bundle, siehe `Android/Play-Store-Anleitung.docx`) |
| `Windows/` | Windows-PC | `Portiva-Windows-Setup-v1.1.x.exe` |
| `Tizen Samsung/` | Samsung Smart TV (Tizen) | `PowerIPTV-Tizen-v1.1.x.zip` |
| `iOS/` | iPhone, iPad | `Portiva-iOS-v1.1.x.ipa` |
| `Enigma IPK/` | Enigma2-Receiver (VU+, Dreambox, Gigablue, Octagon … mit OpenATV/OpenPLi/VTi) | `PowerIPTV-Enigma2.ipk` |
| `Fire TV Vega/` | 🆕 **NEUE Amazon Fire TV Sticks mit Vega OS** (Fire TV Stick 4K Select, Fire TV Stick HD 2026, Fire TV Stick 4K 2026) – dort laeuft keine APK | `Portiva-FireTV-Vega-v1.1.x.vpkg` |

## Funktionen

| Bereich | Details |
|---|---|
| **Zugaenge** | Xtream Codes API (Server/Benutzer/Passwort), M3U-URL, lokale M3U-Datei · mehrere Benutzer · M3U-Link mit Zugangsdaten → Umwandlung in Xtream |
| **Start-Animation** | „Lichtsprung“: Lichtstreifen, Blitz, Logo fliegt auf den Zuschauer zu, sanfter Streicher-Klang („Kinosaal“), gut 3,5 s auf allen Geraeten; Taste/Klick/Tipp ueberspringt, Klang abschaltbar |
| **Belegung der Zugaenge** | Benutzer-Liste (Maennchen auf der Startseite) zeigt je Xtream-Zugang live vom Anbieter (bei offener Liste alle 5 s aktualisiert): frei / teilweise belegt / in Benutzung (`active_cons` von `max_connections`) – auch unterwegs, alle Geraete |
| **Bedienung** | Querformat (einstellbar), Kategorie-Spalte links mit Sprachfilter (DE, EN, ...) und Kategorie-Suche, Inhalte rechts |
| **Suche & Filter** | Titelsuche ueber alle Kategorien, globale Suche (Live + Filme + Serien), Sortierung, Mindestbewertung, Jahrzehnt, Genre |
| **Aktualisierung** | Playlist wird lokal gespeichert (schneller Start), automatische Aktualisierung alle 24 h beim Oeffnen, manuell per Button |
| **Live TV** | Kategorien mit Anzahl, Kanalliste mit Logos, Live-Vorschau (Android TV, Windows), Suche, EPG (Jetzt/Danach), Kanal vor/zurueck, Direktwahl per Zifferntasten |
| **TV-Guide (EPG)** | Lueckenloses Timeline-Raster (Kanaele × Zeit), XMLTV vom Server (Xtream `xmltv.php`) oder `url-tvg`, Kanalgruppen-Filter, Jetzt-Markierung |
| **Catch-up / Timeshift** | Live pausieren und zeitversetzt weiterschauen (lokaler Puffer), vergangene Sendungen per Server-Archiv (Xtream `tv_archive`) |
| **Aufnahmen (PVR)** | Sofort-Aufnahme im Player, geplante Aufnahmen aus dem EPG, mehrere parallel, laeuft im Hintergrund, auch nach Neustart |
| **Multi-Screen** | Bis zu 4 Kanaele gleichzeitig (2er- oder 4er-Ansicht), Ton per Auswahl; zusaetzlich Bild-in-Bild |
| **Kindersicherung** | PIN, gesperrte Kategorien, automatische Sperre fuer Erwachseneninhalte, PIN-Schutz fuer Einstellungen |
| **KI-Empfehlungen** | ChatGPT-Anbindung (*Mit ChatGPT anmelden* ueber das Abo oder OpenAI-API-Schluessel): personalisierte Vorschlaege aus Verlauf + Favoriten, nur Titel aus deinem Angebot |
| **Fernbedienungen** | Android TV, Fire TV, Gamepads: deutlicher Fokus-Rahmen, CH+/CH-, Zifferntasten, INFO/GUIDE/MENU, Aufnahme-/Farbtasten, Medientasten |
| **Filme** | Poster-Raster, Detailseite (Handlung, Genre, Laufzeit, Besetzung, Bewertung), Abspielen, Download |
| **Serien** | Staffeln & Episoden, automatische naechste Episode, Intro/Abspann wird gelernt und gilt nach Serienname fuer alle Zugaenge, Download einzelner Episoden |
| **Favoriten & Listen** | Herz-Favoriten + beliebig viele eigene Listen (anlegen, umbenennen, loeschen) · Herz auf dem Poster fuer alles, was in einer Liste steckt, Filmseite zeigt „In deinen Listen“ – am TV-Stick mit Knoepfen direkt auf der Seite |
| **DAZN Darts (Pluto TV)** | Kachel auf der Startseite: kostenloser Pluto-TV-Sender direkt im Player (inoffizielle Pluto-Schnittstelle, kann sich ändern) |
| **Störungs-Analyse** | Android/TV: bei jedem Hänger/Abbruch prüft die App Internet (neutraler Test), Leitungsgeschwindigkeit, Anbieter-Server, belegte Verbindungen, Datenrate und WLAN sowie im Player Datenfluss, Puffer, verworfene Bilder und Formatwechsel (genauere Ursache statt „Unklar“) – Ergebnis „Internet/WLAN bei dir“, „Anbieter-Server“, „Zugang belegt“ oder „App“; Einstellungen → Störungen: Fehlerzusammenfassung + ausführlicher Bericht (Teilen, TXT, QR) |
| **Fehlerprotokoll** | Android/TV: Einstellungen → Störungen → Protokoll für die Fehlersuche – Player-/VLC-Ereignisse, Ladezeiten, Formate, Fehler und Abstuerze; als QR-Code ans Handy (Text an den Support) oder zum Abfotografieren. Ohne Zugangsdaten |
| **Selbst-Update am Fernseher** | Samsung-TV und Fire TV Vega laden neue Versionen der Oberflaeche selbst von GitHub (digital signiert, Ed25519) und starten sie beim naechsten Oeffnen – ohne PC. Einmalig 1.1.167 vom PC aufspielen; zurueck zur installierten Version, falls eine neue zweimal nicht startet |
| **Synchronisieren** | Favoriten, eigene Listen, „Weiterschauen“ und gelernte Intros/Abspänne per Knopf mit allen Geraeten im Heimnetz abgleichen, auf denen derselbe Benutzer (Server + Benutzername + Passwort bzw. M3U-Link) eingerichtet ist – ohne Cloud, ueber Portiva Link. Neuere Aenderung gewinnt, Loeschungen werden uebernommen. Alle Geraete (Samsung-TV/Fire TV Vega nur als Anfragender) |
| **Downloads** | Filme/Episoden offline speichern, Pause/Fortsetzen (Resume), Offline-Wiedergabe |
| **VPN** | WireGuard-VPN eingebaut (.conf importieren oder einfuegen), Kill-Switch, Auto-Connect, Split-Tunneling (nur PowerIPTV), externe VPN-Apps werden erkannt |
| **Player** | ExoPlayer (Media3): HLS, MPEG-TS, MP4, MKV · Untertitel/Tonspuren · Bild-in-Bild |
| **Sicherheit** | Zugangsdaten & VPN-Konfig verschluesselt gespeichert (Android Keystore, Windows DPAPI, iOS Schluesselbund, Receiver nur fuer das System lesbar) · Zugangs-QR und Passwort-Eingabe vor Bildschirmfotos geschuetzt (Android) |
| **Mediathek** | ARD, ZDF, Arte, 3sat, Phoenix, KiKA, dritte Programme, ORF, SRF & Co. – kostenlos und unabhaengig vom IPTV-Zugang (freie MediathekView-Datenbank): Sender waehlen, suchen, neueste Sendungen, HD, Weiterschauen. Alle Geraete |
| **Mitteilung vom Anbieter** | Nachricht des IPTV-Anbieters (Xtream `user_info.message`) wird beim Start einmal angezeigt und bleibt im Konto-Bereich lesbar – auf allen Geraeten |
| **PowerIPTV Link** | Zugang per QR auf die eigenen Geraete uebertragen, Wiedergabe an ein anderes Geraet senden · nur im Heimnetz, keine Befehle aus Webseiten, Sperre nach 5 falschen Codes |

## APK herunterladen

Jede neue Version erscheint automatisch unter **Releases**:

1. Im Repo auf **Releases** tippen → oberster Eintrag **„PowerIPTV v1.1.x (neueste Version)“**
2. Unter **Assets** die Datei `PowerIPTV-v1.1.x.apk` herunterladen
3. Installieren („Installation aus unbekannten Quellen“ erlauben)

### Updates ohne Neuinstallation (einmalig einrichten)

Android installiert Updates nur, wenn jede Version mit demselben Schluessel signiert ist.
Dafuer einmalig einen Schluessel erzeugen und als GitHub-Secret hinterlegen:

```bash
keytool -genkeypair -keystore release.jks -alias poweriptv -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 release.jks > release.jks.b64
```

Im Repo unter *Settings → Secrets and variables → Actions* anlegen:
`SIGNING_KEYSTORE_BASE64` (Inhalt von `release.jks.b64`), `SIGNING_STORE_PASSWORD`,
`SIGNING_KEY_ALIAS` (`poweriptv`), `SIGNING_KEY_PASSWORD`.
Ohne diese Secrets wird mit einem wechselnden Debug-Schluessel signiert (dann vor einem Update die alte Version deinstallieren).

## Fire TV / Android TV

**Installieren mit der App „Downloader“:** Code **1665340** eingeben – fuehrt immer zur neuesten APK
(`github.com/Schnielz87/PowerIPTV/releases/latest/download/PowerIPTV.apk`).

Eine APK fuer alles: Die App erkennt Fernseher und TV-Sticks automatisch (Fire TV, Android TV, Google TV)
und schaltet in den TV-Modus: immer Querformat, Vollbild, Sicherheitsrand gegen Overscan,
Bedienung komplett per Fernbedienung, Suchfelder oeffnen die Tastatur erst nach „OK“.

**Bildformate:** Videos werden automatisch im richtigen Seitenverhaeltnis angezeigt (Auto / Zoom / Strecken,
im Player per blauer Taste umschaltbar). **AFR:** Die Bildwiederholrate des Fernsehers wird an das Video
angepasst (z.B. 50 Hz fuer TV, 24 Hz fuer Filme). Auf Fire TV zusaetzlich *Einstellungen → Display & Ton →
Display → Originalbildfrequenz anpassen* aktivieren.

**Installation auf dem Fire TV Stick:**
1. Fire TV: *Einstellungen → Mein Fire TV → Entwickleroptionen → Apps unbekannter Herkunft* fuer die App „Downloader“ erlauben
   (Entwickleroptionen erscheinen nach 7× Klick auf *Info → Fire TV Stick*)
2. App **Downloader** (Amazon Appstore) installieren
3. Im Downloader den APK-Link eingeben (siehe unten) → herunterladen → installieren

Hinweis: Solange dieses Repository **privat** ist, kann der Fire TV die Datei nicht direkt von GitHub laden.
Alternativen: App „Send Files to TV“ (Handy → Fire TV), oder die APK auf einen eigenen Speicher/Link legen.

## KI-Empfehlungen (ChatGPT) einrichten

**Einfachster Weg (Handy, Tablet, Windows):** Einstellungen → Dienste → **Mit ChatGPT anmelden** – nutzt dein ChatGPT-Plus/Pro-Abo, kein Schluessel noetig.

**Alternativ mit API-Schluessel:**

1. Auf https://platform.openai.com → *API keys* einen Schluessel erstellen (ein ChatGPT-Plus-Abo enthaelt **keine** API-Nutzung; die API wird separat nach Verbrauch abgerechnet)
2. In der App: **Einstellungen → KI-Empfehlungen** → Schluessel einfuegen → *Speichern & testen*
3. Startseite → **KI-Empfehlungen**

Modell und API-Adresse sind einstellbar (auch OpenAI-kompatible Anbieter).

## VPN einrichten

1. Beim VPN-Anbieter (z.B. Mullvad, ProtonVPN, Surfshark, NordVPN, IVPN, AirVPN – oder eigener Server)
   eine **WireGuard-Konfiguration (.conf)** erzeugen und herunterladen
2. In der App: **VPN & Sicherheit** → **.conf importieren**
3. **VPN verbinden** – Android fragt einmalig nach der VPN-Berechtigung
4. Optional: **Kill-Switch** aktivieren → ohne VPN laedt die App gar nichts (auch keine Downloads)

## Logo austauschen

Das Logo (Portiva-P in der IPTV-Variante: Play-Button + Signalwellen) liegt als Vektor in `Android/app/src/main/res/drawable/portiva_logo.xml`.
Zum Ersetzen die Datei loeschen und das Original als `portiva_logo.png` in denselben Ordner legen.
Das App-Icon befindet sich in `ic_launcher_background.xml` / `ic_launcher_foreground.xml`.
Fernseher (Fire TV / Android TV) nutzen eine eigene Startkachel (`TvLauncher`) mit festem PNG-Symbol `mipmap-*/ic_launcher_tv.png` und Banner `drawable-xhdpi/tv_banner.png`; das adaptive Handy-Symbol (`PhoneLauncher`) wird auf Fernsehern beim ersten Start abgeschaltet.

## Selbst bauen

Android Studio (Koala oder neuer) oeffnen → Projekt laden → *Run*.
Oder per Kommandozeile: `cd Android && ./gradlew assembleRelease` (JDK 17, Android SDK 34).

## Technik

Kotlin · Jetpack Compose (Material 3) · Media3 ExoPlayer · OkHttp · kotlinx.serialization · Coil ·
WireGuard Tunnel-Library (`com.wireguard.android:tunnel`)

> Hinweis: Die App enthaelt keine Inhalte. Nutze nur IPTV-Dienste, fuer die du die Rechte besitzt.
