<p align="center"><a href="../README.md">English</a> · <b>Deutsch</b> · <a href="README.fr.md">Français</a> · <a href="README.es.md">Español</a> · <a href="README.nl.md">Nederlands</a> · <a href="README.zh.md">简体中文</a></p>

<p align="center"><img src="icon.svg" width="96" alt=""></p>

<h1 align="center">USB Cam</h1>

<p align="center">Die Kamera am USB-Anschluss deines Telefons nutzen: Webcam-Ansicht, Videoaufnahme und Kamera-Fernsteuerung in einer Android-App.</p>

<p align="center">
<a href="https://github.com/ReyvanZA/android-usb-camera/releases/latest"><img src="https://img.shields.io/github/v/release/ReyvanZA/android-usb-camera?color=1B5E20" alt="Neueste Version herunterladen"></a>
<img src="https://img.shields.io/badge/Android-8.0%2B-1B5E20" alt="Android 8.0+">
<a href="../LICENSE"><img src="https://img.shields.io/badge/GPL-3.0--or--later-1B5E20" alt="GPL-3.0-or-later"></a>
</p>

<p align="center"><a href="https://github.com/ReyvanZA/android-usb-camera/releases/latest"><b>Neueste Version herunterladen</b></a></p>

![USB-Videokameras](screenshots/main.webp)

| Kontrast einer USB-Videokamera anpassen | Zeitraffer mit einer Nikon D70s |
|---|---|
| ![Kontrast einer USB-Videokamera anpassen](screenshots/adjust-de.webp) | ![Zeitraffer mit einer Nikon D70s](screenshots/remote-de.webp) |
| **Aufnahmewerkzeuge** | **Zeitraffer mit Gitterlinien, Wasserwaage und Fokus-Peaking** |
| ![Aufnahmewerkzeuge](screenshots/tools-de.webp) | ![Zeitraffer mit Gitterlinien, Wasserwaage und Fokus-Peaking](screenshots/aids-de.webp) |

<sub>Die Bildschirme sind aus den Layouts der App gerendert. Die Blume und der See sind Illustrationen und keine mit der App aufgenommenen Fotos.</sub>

> Diese Übersetzung wurde maschinell erstellt und nicht von Muttersprachlern geprüft. Korrekturen sind willkommen. Maßgeblich ist die englische Fassung.

## Was die App kann

### USB-Videokameras
Webcams, Capture-Karten, Mikroskope, Endoskope und andere UVC-Geräte.

- Vollbildvorschau mit Zoom, Verschieben, Drehen und Spiegeln
- Fotos in der vollen Auflösung der Kamera; auf Wunsch macht die App 3 oder 5 Aufnahmen und behält die schärfste
- MP4-Videos, auf Wunsch mit Ton
- Belichtung, Fokus, Weißabgleich, Helligkeit, Kontrast, Flimmerunterdrückung und mehr, für jede Kamera gespeichert
- Selbstauslöser, Zeitraffer sowie Fotos oder Videos, sobald sich etwas bewegt
- Auslösen mit den Lautstärketasten oder einem Bluetooth-Auslöser
- Gitterlinien, Wasserwaage, Fokus-Peaking und Streifen bei Überbelichtung
- Livebild im Browser eines anderen Geräts im selben WLAN oder in einem kleinen Fenster über anderen Apps
- Standort und Datum in Fotos, wenn du es einschaltest

### Fernsteuerung für Fotokameras
Nikon, Canon, Sony, Fujifilm und andere Kameras, die PTP über USB unterstützen.

- Verschlusszeit, Blende, ISO, Belichtungskorrektur und Weißabgleich vom Telefon aus ändern
- Selbstauslöser, Zeitraffer, HDR-Belichtungsreihen, Sternspuren, Bulb und Focus-Stacking
- Lange Programme laufen auch bei ausgeschaltetem Bildschirm weiter
- Jedes neue Foto erscheint mit Histogramm auf dem Telefon und kann als JPEG oder als JPEG und RAW dorthin kopiert werden
- Live-View bei Kameras, die es über USB anbieten

USB Cam spricht direkt über USB mit der Kamera. Deshalb funktioniert die App auch auf Telefonen, deren Hersteller externe Kameras nicht unterstützt. Die App selbst gibt es auf Englisch, Deutsch, Französisch, Spanisch, Niederländisch und vereinfachtem Chinesisch.

## Welche Fotokameras funktionieren
Bisher wurde nur eine Nikon D70s getestet. Die Unterstützung für die anderen Marken ist bereits eingebaut, aber noch ungetestet, und wartet darauf, dass jemand sie mit einer solchen Kamera ausprobiert. Rückmeldungen sind sehr willkommen.

| Marke | USB-Modus an der Kamera | Live-View | Getestet |
|---|---|---|---|
| Nikon | PTP | Ja, ungetestet | D70s |
| Canon EOS | Voreinstellung beibehalten | Ja, ungetestet | Nein |
| Sony Alpha | PC Remote | Ja, ungetestet | Nein |
| Fujifilm | USB tether shooting | Ja, ungetestet | Nein |
| Panasonic Lumix | PC (Tether) | Ja, ungetestet | Nein |
| Olympus / OM System | Die PC-Steuerungsoption, die beim Anschließen erscheint | Ja, ungetestet | Nein |
| Pentax / Ricoh | PTP | Nein | Nein |
| Andere PTP-Kameras | PTP | Nein | Nein |

## Was du brauchst
- Ein Telefon oder Tablet mit Android 8.0 oder neuer und USB-Host-Unterstützung (OTG)
- Einen USB-OTG-Adapter oder ein Kabel, das zu Telefon und Kamera passt
- Eine USB-Videokamera (UVC) oder eine Fotokamera mit PTP

## Installieren
1. Öffne auf dem Telefon die [neueste Version](https://github.com/ReyvanZA/android-usb-camera/releases/latest) und lade unter **Assets** die `.apk`-Datei herunter.
2. Öffne die Datei. Falls Android nachfragt, erlaube deinem Browser oder Dateimanager, Apps zu installieren.
3. Google Play Protect warnt eventuell, dass der Entwickler unbekannt ist. Du kannst die App trotzdem installieren.

Zum Aktualisieren installierst du einfach die neue Datei. Sie ersetzt die alte Version. Einstellungen und Fotos bleiben erhalten. Meldet Android einen Paketkonflikt, deinstalliere zuerst die alte Version: Fotos und Videos bleiben erhalten, die Einstellungen der App werden aber zurückgesetzt.

## Schnellstart
- **USB-Videokamera:** Kamera anschließen, bei der USB-Abfrage von Android auf **OK** tippen, und das Bild erscheint. Die weiße Taste macht ein Foto, die rote Taste nimmt ein Video auf.
- **Aufnahmewerkzeuge:** Tippe oben rechts auf das Stoppuhr-Symbol. Dort findest du Timer, Zeitraffer, Aufnahme bei Bewegung, die Anzeige auf einem anderen Gerät, das kleine Fenster und die Bildhilfen.
- **Fotokamera:** Stelle den USB-Modus wie in der Tabelle oben ein, schalte die Kamera ein und schließe sie an. Die App öffnet die **Kamera-Fernsteuerung** von selbst. Tippe auf eine Einstellung, um sie zu ändern, oder auf die Programmtaste, um einen Zeitraffer oder eine andere Serie einzurichten.

Wenn die Kamera nicht antwortet, schalte sie aus, warte 5 Sekunden, schalte sie wieder ein und schließe sie erneut an.

## Etwas funktioniert nicht?
Öffne die **Einstellungen** (das Zahnrad oben rechts) und tippe weit unten auf **Protokoll anzeigen**. Tippe dann auf **Neu laden** und auf **Teilen** oder **Kopieren**. Füge es einem [neuen Issue](https://github.com/ReyvanZA/android-usb-camera/issues/new) hinzu und beschreibe, was du getan und was du erwartet hast. Das Protokoll ist auf Englisch und enthält keine Fotos, Konten oder Seriennummern. Ein Computer ist nicht nötig.

## Mehr
- [Benutzerhandbuch](GUIDE.md) (Englisch): alle Tasten und Einstellungen erklärt
- [Funktionsliste und Codeübersicht](FEATURES.md) (Englisch)
- [Aus dem Quellcode bauen](BUILDING.md) (Englisch)

## Lizenz
Copyright © 2026 ReyvanZA. USB Cam ist freie Software unter der [GNU GPL v3.0 oder neuer](../LICENSE). Wer eine geänderte Version weitergibt, muss deren Quellcode unter derselben Lizenz veröffentlichen und diesen Hinweis in der README und in der App beibehalten:

> Based on USB Cam by ReyvanZA - https://github.com/ReyvanZA/android-usb-camera

Die vollständigen Bedingungen und die Lizenzen Dritter stehen in [NOTICE](../NOTICE).
