<p align="center"><a href="../README.md">English</a> · <a href="README.de.md">Deutsch</a> · <b>Français</b> · <a href="README.es.md">Español</a> · <a href="README.nl.md">Nederlands</a> · <a href="README.zh.md">简体中文</a></p>

<p align="center"><img src="icon.svg" width="96" alt=""></p>

<h1 align="center">USB Cam</h1>

<p align="center">Utilisez la caméra ou l'appareil photo branché sur le port USB de votre téléphone : affichage, enregistrement vidéo et télécommande dans une seule application Android.</p>

<p align="center">
<a href="https://github.com/ReyvanZA/android-usb-camera/releases/latest"><img src="https://img.shields.io/github/v/release/ReyvanZA/android-usb-camera?color=1B5E20" alt="Télécharger la dernière version"></a>
<img src="https://img.shields.io/badge/Android-8.0%2B-1B5E20" alt="Android 8.0+">
<a href="../LICENSE"><img src="https://img.shields.io/badge/GPL-3.0--or--later-1B5E20" alt="GPL-3.0-or-later"></a>
</p>

<p align="center"><a href="https://github.com/ReyvanZA/android-usb-camera/releases/latest"><b>Télécharger la dernière version</b></a></p>

![Caméras vidéo USB](screenshots/main.webp)

| Réglage du contraste d'une caméra vidéo USB | Time-lapse avec un Nikon D70s |
|---|---|
| ![Réglage du contraste d'une caméra vidéo USB](screenshots/adjust-fr.webp) | ![Time-lapse avec un Nikon D70s](screenshots/remote-fr.webp) |
| **Outils de prise de vue** | **Time-lapse avec grille, niveau et focus peaking** |
| ![Outils de prise de vue](screenshots/tools-fr.webp) | ![Time-lapse avec grille, niveau et focus peaking](screenshots/aids-fr.webp) |

<sub>Les écrans sont générés à partir des mises en page de l'application. La fleur et le lac sont des illustrations, pas des photos prises avec l'application.</sub>

> Cette traduction a été réalisée par une machine et n'a pas été relue par une personne de langue maternelle française. Les corrections sont les bienvenues. La version anglaise fait foi.

## Ce que fait l'application

### Caméras vidéo USB
Webcams, cartes d'acquisition, microscopes, endoscopes et autres périphériques UVC.

- Aperçu plein écran avec zoom, déplacement, rotation et effet miroir
- Photos à la pleine résolution de la caméra ; l'application peut prendre 3 ou 5 vues et garder la plus nette
- Vidéo MP4, avec le son si vous le souhaitez
- Exposition, mise au point, balance des blancs, luminosité, contraste, anti-scintillement et plus encore, mémorisés pour chaque caméra
- Retardateur, time-lapse, et photos ou vidéo dès que quelque chose bouge
- Déclenchement avec les touches de volume ou une télécommande Bluetooth
- Grille, niveau, focus peaking et zébra de surexposition
- Image en direct dans le navigateur d'un autre appareil du même réseau Wi-Fi, ou dans une petite fenêtre par-dessus les autres applications
- Position et date dans les photos, si vous l'activez

### Télécommande pour appareils photo
Nikon, Canon, Sony, Fujifilm et autres appareils compatibles PTP via USB.

- Modifier depuis le téléphone la vitesse d'obturation, l'ouverture, la sensibilité ISO, la correction d'exposition et la balance des blancs
- Retardateur, time-lapse, bracketing HDR, filés d'étoiles, pose B et focus stacking
- Les longs programmes continuent même lorsque l'écran est éteint
- Chaque nouvelle photo s'affiche avec un histogramme et peut être copiée sur le téléphone en JPEG ou en JPEG et RAW
- Visée directe sur les appareils qui la proposent via USB

USB Cam communique directement avec la caméra ou l'appareil via USB. L'application fonctionne donc aussi sur les téléphones dont le fabricant ne prend pas en charge les caméras externes. Elle est disponible en anglais, allemand, français, espagnol, néerlandais et chinois simplifié.

## Quels appareils photo fonctionnent
Pour l'instant, seul un Nikon D70s a été testé. La prise en charge des autres marques est déjà développée, mais n'a pas encore été testée : elle attend d'être essayée par une personne possédant un tel appareil. Vos retours sont les bienvenus.

| Marque | Mode USB à choisir sur l'appareil | Visée directe | Testé |
|---|---|---|---|
| Nikon | PTP | Oui, non testée | D70s |
| Canon EOS | Laisser le réglage par défaut | Oui, non testée | Non |
| Sony Alpha | PC Remote | Oui, non testée | Non |
| Fujifilm | USB tether shooting | Oui, non testée | Non |
| Panasonic Lumix | PC (Tether) | Oui, non testée | Non |
| Olympus / OM System | L'option de contrôle par PC qui apparaît au branchement | Oui, non testée | Non |
| Pentax / Ricoh | PTP | Non | Non |
| Autres appareils PTP | PTP | Non | Non |

## Ce qu'il vous faut
- Un téléphone ou une tablette sous Android 8.0 ou plus récent, avec prise en charge de l'hôte USB (OTG)
- Un adaptateur USB OTG ou un câble compatible avec le téléphone et l'appareil
- Une caméra vidéo USB (UVC) ou un appareil photo compatible PTP

## Installation
1. Sur le téléphone, ouvrez la [dernière version](https://github.com/ReyvanZA/android-usb-camera/releases/latest) et téléchargez le fichier `.apk` sous **Assets**.
2. Ouvrez le fichier. Si Android le demande, autorisez votre navigateur ou votre gestionnaire de fichiers à installer des applications.
3. Google Play Protect peut signaler que le développeur est inconnu. Vous pouvez choisir d'installer quand même.

Pour mettre à jour, installez le nouveau fichier par-dessus l'ancienne version. Vos réglages et vos photos sont conservés. Si Android signale un conflit de package, désinstallez d'abord l'ancienne version : vos photos et vidéos restent en place, mais les paramètres de l'application sont réinitialisés.

## Prise en main
- **Caméra vidéo USB :** branchez-la, touchez **OK** lorsque Android demande l'accès USB, et l'image apparaît. Le bouton blanc prend une photo, le bouton rouge enregistre une vidéo.
- **Outils de prise de vue :** touchez l'icône de chronomètre en haut à droite pour accéder au retardateur, au time-lapse, au déclenchement par mouvement, à l'affichage sur un autre appareil, à la petite fenêtre et aux aides à l'image.
- **Appareil photo :** choisissez le mode USB indiqué dans le tableau ci-dessus, allumez l'appareil et branchez-le. L'application ouvre d'elle-même l'écran **Télécommande d'appareil photo**. Touchez un réglage pour le modifier, ou le bouton de programme pour préparer un time-lapse ou une autre série.

Si l'appareil ne répond pas, éteignez-le, attendez 5 secondes, rallumez-le et rebranchez-le.

## Un problème ?
Ouvrez les **Paramètres** (la roue dentée en haut à droite) et touchez **Afficher le journal** vers le bas. Touchez **Actualiser**, puis **Partager** ou **Copier**, et joignez-le à un [nouveau ticket](https://github.com/ReyvanZA/android-usb-camera/issues/new) en précisant ce que vous avez fait et ce que vous attendiez. Le journal de l'application est en anglais et ne contient ni photos, ni comptes, ni numéros de série. Aucun ordinateur n'est nécessaire.

## En savoir plus
- [Guide d'utilisation](GUIDE.md) (en anglais) : tous les boutons et réglages expliqués
- [Liste des fonctions et plan du code](FEATURES.md) (en anglais)
- [Compiler à partir du code source](BUILDING.md) (en anglais)

## Licence
Copyright © 2026 ReyvanZA. USB Cam est un logiciel libre sous [GNU GPL v3.0 ou ultérieure](../LICENSE). Toute personne qui distribue une version modifiée doit en publier le code source sous la même licence et conserver cette mention dans le README et dans l'application :

> Based on USB Cam by ReyvanZA - https://github.com/ReyvanZA/android-usb-camera

Voir [NOTICE](../NOTICE) pour les conditions complètes et les licences tierces.
