<p align="center"><a href="../README.md">English</a> · <a href="README.de.md">Deutsch</a> · <a href="README.fr.md">Français</a> · <a href="README.es.md">Español</a> · <b>Nederlands</b> · <a href="README.zh.md">简体中文</a></p>

<p align="center"><img src="icon.svg" width="96" alt=""></p>

<h1 align="center">USB Cam</h1>

<p align="center">Gebruik de camera op de USB-poort van je telefoon: webcambeeld, video-opname en camera-afstandsbediening in één Android-app.</p>

<p align="center">
<a href="https://github.com/ReyvanZA/android-usb-camera/releases/latest"><img src="https://img.shields.io/github/v/release/ReyvanZA/android-usb-camera?color=1B5E20" alt="Nieuwste versie downloaden"></a>
<img src="https://img.shields.io/badge/Android-8.0%2B-1B5E20" alt="Android 8.0+">
<a href="../LICENSE"><img src="https://img.shields.io/badge/GPL-3.0--or--later-1B5E20" alt="GPL-3.0-or-later"></a>
</p>

<p align="center"><a href="https://github.com/ReyvanZA/android-usb-camera/releases/latest"><b>Nieuwste versie downloaden</b></a></p>

![USB-videocamera's](screenshots/main.webp)

| Contrast van een USB-videocamera aanpassen | Timelapse met een Nikon D70s |
|---|---|
| ![Contrast van een USB-videocamera aanpassen](screenshots/adjust-nl.webp) | ![Timelapse met een Nikon D70s](screenshots/remote-nl.webp) |
| **Opnamehulpmiddelen** | **Timelapse met rasterlijnen, waterpas en focus peaking** |
| ![Opnamehulpmiddelen](screenshots/tools-nl.webp) | ![Timelapse met rasterlijnen, waterpas en focus peaking](screenshots/aids-nl.webp) |

<sub>De schermen zijn gemaakt op basis van de lay-outs van de app. De bloem en het meer zijn illustraties, geen foto's die met de app zijn gemaakt.</sub>

> Deze vertaling is door een machine gemaakt en niet door een moedertaalspreker gecontroleerd. Verbeteringen zijn welkom. De Engelse versie is leidend.

## Wat de app doet

### USB-videocamera's
Webcams, capturekaarten, microscopen, endoscopen en andere UVC-apparaten.

- Voorbeeldweergave op volledig scherm met zoomen, verschuiven, draaien en spiegelen
- Foto's op de volledige resolutie van de camera; de app kan 3 of 5 opnamen maken en de scherpste bewaren
- MP4-video, met geluid als je dat wilt
- Belichting, scherpstelling, witbalans, helderheid, contrast, antiflikkering en meer, per camera bewaard
- Zelfontspanner, timelapse, en foto's of video zodra er iets beweegt
- Afdrukken met de volumeknoppen of een bluetooth-ontspanner
- Rasterlijnen, waterpas, focus peaking en zebrastrepen bij overbelichting
- Livebeeld in de browser van een ander apparaat op hetzelfde wifi-netwerk, of in een klein venster boven andere apps
- Locatie en datum in foto's, als je dat aanzet

### Afstandsbediening voor fotocamera's
Nikon, Canon, Sony, Fujifilm en andere camera's die PTP via USB ondersteunen.

- Sluitertijd, diafragma, ISO, belichtingscompensatie en witbalans wijzigen vanaf de telefoon
- Zelfontspanner, timelapse, HDR-bracketing, sterrensporen, bulb en focus stacking
- Lange programma's lopen door als het scherm uit is
- Elke nieuwe foto verschijnt met een histogram op de telefoon en kan ernaartoe worden gekopieerd als JPEG of als JPEG en RAW
- Livebeeld op camera's die dat via USB aanbieden

USB Cam praat rechtstreeks via USB met de camera. Daardoor werkt de app ook op telefoons waarvan de fabrikant externe camera's niet ondersteunt. De app zelf is er in het Engels, Duits, Frans, Spaans, Nederlands en vereenvoudigd Chinees.

## Welke fotocamera's werken
Tot nu toe is alleen een Nikon D70s getest. De ondersteuning voor de andere merken is geprogrammeerd, maar nog niet getest, en wacht op iemand die dit met zo'n camera uitprobeert. Ervaringen zijn zeer welkom.

| Merk | USB-modus op de camera | Livebeeld | Getest |
|---|---|---|---|
| Nikon | PTP | Ja, niet getest | D70s |
| Canon EOS | Standaardinstelling laten staan | Ja, niet getest | Nee |
| Sony Alpha | PC Remote | Ja, niet getest | Nee |
| Fujifilm | USB tether shooting | Ja, niet getest | Nee |
| Panasonic Lumix | PC (Tether) | Ja, niet getest | Nee |
| Olympus / OM System | De optie voor pc-bediening die bij het aansluiten verschijnt | Ja, niet getest | Nee |
| Pentax / Ricoh | PTP | Nee | Nee |
| Andere PTP-camera's | PTP | Nee | Nee |

## Wat je nodig hebt
- Een telefoon of tablet met Android 8.0 of nieuwer en ondersteuning voor USB-host (OTG)
- Een USB-OTG-adapter of een kabel die op zowel de telefoon als de camera past
- Een USB-videocamera (UVC) of een fotocamera die PTP ondersteunt

## Installeren
1. Open op de telefoon de [nieuwste versie](https://github.com/ReyvanZA/android-usb-camera/releases/latest) en download het `.apk`-bestand onder **Assets**.
2. Open het bestand. Als Android erom vraagt, sta dan toe dat je browser of bestandsbeheerder apps installeert.
3. Google Play Protect kan waarschuwen dat de ontwikkelaar onbekend is. Je kunt ervoor kiezen de app toch te installeren.

Installeer voor een update het nieuwe bestand over de oude versie heen. Je instellingen en foto's blijven bewaard. Meldt Android een pakketconflict, verwijder dan eerst de oude versie: je foto's en video's blijven bewaard, maar de instellingen van de app worden gereset.

## Snel aan de slag
- **USB-videocamera:** sluit de camera aan, tik op **OK** als Android om USB-toegang vraagt en het beeld verschijnt. De witte knop maakt een foto, de rode knop neemt video op.
- **Opnamehulpmiddelen:** tik rechtsboven op het stopwatchpictogram voor de timer, timelapse, opname bij beweging, beeld op een ander apparaat, het kleine venster en de beeldhulpmiddelen.
- **Fotocamera:** stel de USB-modus in zoals in de tabel hierboven, zet de camera aan en sluit hem aan. De app opent vanzelf het scherm **Camera-afstandsbediening**. Tik op een instelling om die te wijzigen, of op de programmaknop om een timelapse of een andere reeks in te stellen.

Reageert de camera niet? Zet hem uit, wacht 5 seconden, zet hem weer aan en sluit hem opnieuw aan.

## Werkt er iets niet?
Open de **Instellingen** (het tandwiel rechtsboven) en tik bijna onderaan op **Logboek tonen**. Tik op **Vernieuwen** en daarna op **Delen** of **Kopiëren**. Voeg het toe aan een [nieuw issue](https://github.com/ReyvanZA/android-usb-camera/issues/new) en vermeld wat je deed en wat je verwachtte. Het logboek is in het Engels en bevat geen foto's, accounts of serienummers. Je hebt geen computer nodig.

## Meer
- [Gebruikershandleiding](GUIDE.md) (Engels): uitleg van alle knoppen en instellingen
- [Functielijst en overzicht van de code](FEATURES.md) (Engels)
- [Bouwen vanuit de broncode](BUILDING.md) (Engels)

## Licentie
Copyright © 2026 ReyvanZA. USB Cam is vrije software onder de [GNU GPL v3.0 of later](../LICENSE). Wie een aangepaste versie verspreidt, moet de broncode daarvan onder dezelfde licentie publiceren en deze vermelding in de README en in de app behouden:

> Based on USB Cam by ReyvanZA - https://github.com/ReyvanZA/android-usb-camera

Zie [NOTICE](../NOTICE) voor de volledige voorwaarden en de licenties van derden.
