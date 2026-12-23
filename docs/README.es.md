<p align="center"><a href="../README.md">English</a> · <a href="README.de.md">Deutsch</a> · <a href="README.fr.md">Français</a> · <b>Español</b> · <a href="README.nl.md">Nederlands</a> · <a href="README.zh.md">简体中文</a></p>

<p align="center"><img src="icon.svg" width="96" alt=""></p>

<h1 align="center">USB Cam</h1>

<p align="center">Usa la cámara conectada al puerto USB del teléfono: visor de webcam, grabadora de vídeo y control remoto en una sola app de Android.</p>

<p align="center">
<a href="https://github.com/ReyvanZA/android-usb-camera/releases/latest"><img src="https://img.shields.io/github/v/release/ReyvanZA/android-usb-camera?color=1B5E20" alt="Descargar la última versión"></a>
<img src="https://img.shields.io/badge/Android-8.0%2B-1B5E20" alt="Android 8.0+">
<a href="../LICENSE"><img src="https://img.shields.io/badge/GPL-3.0--or--later-1B5E20" alt="GPL-3.0-or-later"></a>
</p>

<p align="center"><a href="https://github.com/ReyvanZA/android-usb-camera/releases/latest"><b>Descargar la última versión</b></a></p>

![Cámaras de vídeo USB](screenshots/main.webp)

| Ajuste del contraste en una cámara de vídeo USB | Time-lapse con una Nikon D70s |
|---|---|
| ![Ajuste del contraste en una cámara de vídeo USB](screenshots/adjust-es.webp) | ![Time-lapse con una Nikon D70s](screenshots/remote-es.webp) |
| **Herramientas de captura** | **Time-lapse con cuadrícula, nivel y resaltado de enfoque** |
| ![Herramientas de captura](screenshots/tools-es.webp) | ![Time-lapse con cuadrícula, nivel y resaltado de enfoque](screenshots/aids-es.webp) |

<sub>Las pantallas se han generado a partir de los diseños de la app. La flor y el lago son ilustraciones, no fotos hechas con la app.</sub>

> Esta traducción se ha hecho de forma automática y no la ha revisado ningún hablante nativo. Las correcciones son bienvenidas. La versión de referencia es la inglesa.

## Qué hace la app

### Cámaras de vídeo USB
Webcams, capturadoras de vídeo, microscopios, endoscopios y otros dispositivos UVC.

- Vista previa a pantalla completa con zoom, desplazamiento, rotación y espejo
- Fotos a la resolución máxima de la cámara; la app puede hacer 3 o 5 tomas y quedarse con la más nítida
- Vídeo MP4, con sonido si lo deseas
- Exposición, enfoque, balance de blancos, brillo, contraste, antiparpadeo y más, guardados para cada cámara
- Temporizador, time-lapse, y fotos o vídeo cuando algo se mueve
- Disparo con las teclas de volumen o un disparador Bluetooth
- Cuadrícula, nivel, resaltado de enfoque y cebra de sobreexposición
- Imagen en directo en el navegador de otro dispositivo de la misma red wifi, o en una ventana pequeña sobre otras apps
- Ubicación y fecha en las fotos, si lo activas

### Control remoto para cámaras de fotos
Nikon, Canon, Sony, Fujifilm y otras cámaras compatibles con PTP por USB.

- Cambiar desde el teléfono la velocidad de obturación, la abertura, el ISO, la compensación de exposición y el balance de blancos
- Temporizador, time-lapse, horquillado HDR, trazas de estrellas, exposición Bulb y apilado de enfoque
- Los programas largos siguen en marcha con la pantalla apagada
- Cada foto nueva se muestra en el teléfono con un histograma y se puede copiar en él como JPEG o como JPEG y RAW
- Visión en directo en las cámaras que la ofrecen por USB

USB Cam se comunica con la cámara directamente por USB, así que también funciona en teléfonos cuyo fabricante no admite cámaras externas. La app está disponible en inglés, alemán, francés, español, neerlandés y chino simplificado.

## Qué cámaras de fotos funcionan
Hasta ahora solo se ha probado una Nikon D70s. La compatibilidad con las demás marcas ya está desarrollada, pero no se ha probado y está a la espera de que alguien la pruebe con una de esas cámaras. Los comentarios son muy bienvenidos.

| Marca | Modo USB que hay que elegir en la cámara | Visión en directo | Probado |
|---|---|---|---|
| Nikon | PTP | Sí, sin probar | D70s |
| Canon EOS | Dejar el valor predeterminado | Sí, sin probar | No |
| Sony Alpha | PC Remote | Sí, sin probar | No |
| Fujifilm | USB tether shooting | Sí, sin probar | No |
| Panasonic Lumix | PC (Tether) | Sí, sin probar | No |
| Olympus / OM System | La opción de control por PC que aparece al conectarla | Sí, sin probar | No |
| Pentax / Ricoh | PTP | No | No |
| Otras cámaras PTP | PTP | No | No |

## Qué necesitas
- Un teléfono o una tableta con Android 8.0 o posterior y compatibilidad con USB host (OTG)
- Un adaptador USB OTG o un cable que encaje en el teléfono y en la cámara
- Una cámara de vídeo USB (UVC) o una cámara de fotos compatible con PTP

## Instalación
1. En el teléfono, abre la [última versión](https://github.com/ReyvanZA/android-usb-camera/releases/latest) y descarga el archivo `.apk` que aparece en **Assets**.
2. Abre el archivo. Si Android lo pide, permite que tu navegador o gestor de archivos instale aplicaciones.
3. Es posible que Google Play Protect avise de que el desarrollador es desconocido. Puedes elegir instalarla de todos modos.

Para actualizar, instala el archivo nuevo encima de la versión anterior. Los ajustes y las fotos se conservan. Si Android avisa de un conflicto de paquetes, desinstala primero la versión anterior: las fotos y los vídeos se conservan, pero los ajustes de la app se restablecen.

## Primeros pasos
- **Cámara de vídeo USB:** conéctala, toca **Aceptar** cuando Android pida acceso al USB y aparecerá la imagen. El botón blanco hace una foto y el rojo graba vídeo.
- **Herramientas de captura:** toca el icono del cronómetro, arriba a la derecha, para usar el temporizador, el time-lapse, la captura por movimiento, la imagen en otro dispositivo, la ventana pequeña y las ayudas de imagen.
- **Cámara de fotos:** elige el modo USB que indica la tabla anterior, enciende la cámara y conéctala. La app abre automáticamente la pantalla **Control remoto de cámara**. Toca un ajuste para cambiarlo o el botón de programa para preparar un time-lapse u otra serie.

Si la cámara no responde, apágala, espera 5 segundos, enciéndela y vuelve a conectarla.

## ¿Algo no funciona?
Abre los **Ajustes** (el engranaje de la esquina superior derecha) y toca **Mostrar el registro**, casi al final. Toca **Actualizar** y después **Compartir** o **Copiar**, y añádelo a una [nueva incidencia](https://github.com/ReyvanZA/android-usb-camera/issues/new) explicando qué hiciste y qué esperabas. El registro está en inglés y no contiene fotos, cuentas ni números de serie. No hace falta un ordenador.

## Más información
- [Guía de uso](GUIDE.md) (en inglés): explicación de todos los botones y ajustes
- [Lista de funciones y mapa del código](FEATURES.md) (en inglés)
- [Compilar desde el código fuente](BUILDING.md) (en inglés)

## Licencia
Copyright © 2026 ReyvanZA. USB Cam es software libre bajo la [GNU GPL v3.0 o posterior](../LICENSE). Quien distribuya una versión modificada debe publicar su código fuente con la misma licencia y conservar esta mención en el README y en la app:

> Based on USB Cam by ReyvanZA - https://github.com/ReyvanZA/android-usb-camera

Consulta [NOTICE](../NOTICE) para ver las condiciones completas y las licencias de terceros.
