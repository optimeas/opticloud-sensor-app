# App Store

The texts for the App Store page of the iOS app, as they are entered in App Store Connect under **Distribution → iOS App → version** for each language. English is the source; German, French, Italian, and Spanish follow it and address the reader as the app does (see [`docs/manual/TRANSLATING.md`](../../docs/manual/TRANSLATING.md)). The texts for TestFlight are in [testflight.md](testflight.md).

Limits of App Store Connect: name and subtitle 30 characters, promotional text 170, description 4000, keywords 100 (separated by commas, without spaces after them). The name of the app is indexed anyway and is not repeated in the keywords.

## Same in every language

| Field | Value |
| --- | --- |
| Name | optiCLOUD Sensor |
| Support URL | `https://github.com/optimeas/opticloud-sensor-app/tree/main/docs/manual/<language>` (en, de, fr, it, es) until the manual is published on the optiMEAS documentation site |
| Marketing URL | `https://www.optimeas.ch` |
| Copyright | 2026 optiMEAS GmbH und optiMEAS Switzerland GmbH |

## Screenshots

In [`screenshots/`](screenshots/), in English and German; French, Italian, and Spanish show the English ones. App Store Connect requires the size of the medium display (6.1" and 6.3"): the files in `screenshots/<language>/6.3-inch/`, 1206 × 2622 pixels, JPEG without alpha channel. The PNG files beside them are the originals for the 6.9" display, 1320 × 2868 pixels. All were taken in the tenant for the review.

| No. | Screen | Taken on |
| --- | --- | --- |
| 01 | Welcome | Simulator |
| 02 | Live tab while sending | iPhone |
| 03 | Sensor selection | iPhone |
| 04 | Demo dashboard | iPhone |
| 05 | Quick note | Simulator |
| 06 | Favorites | Simulator |
| 07 | Lock Screen with the Live Activity | iPhone |

## Age rating

4+ in App Store Connect. All questions are answered with no, except "shared location": the position the app sends is visible in optiCLOUD to everyone who may see the device.

## English

**Subtitle:** Your iPhone as an IoT sensor

**Promotional text:**

Try optiCLOUD without any hardware: your iPhone measures motion, location, air pressure, and sound and sends the values live to your device in optiCLOUD.

**Keywords:** IoT,sensor,telemetry,dashboard,accelerometer,GPS,barometer,sound level,data logger,MQTT,optiMEAS

**Description:**

optiCLOUD Sensor turns your iPhone into a sensor for optiCLOUD, the IoT platform by optiMEAS. Try optiCLOUD without hardware of your own, or use your phone as a mobile measuring point – on a drive, during an inspection, or on your desk.

WHAT IT MEASURES
• Motion: acceleration, rotation rate, magnetic field, and attitude
• Location: position, altitude, speed, and course
• Environment: air pressure and sound level
• Activity: steps and the kind of movement
• The device: battery, charging, network, and the data volume of the app

HOW IT WORKS
Sign in with your optiCLOUD account, pick the tenant, the project, and the device, and start sending. The values arrive live in optiCLOUD, also with the screen locked. Without a network, they wait on the phone and follow later with their original time. In optiCLOUD you see them like the data of any other device: in dashboards, alarms, and reports.

ALSO IN THE APP
• Quick notes by tap or with Siri
• Your dashboards and favorites in one tab, opened signed in
• A Live Activity on the Lock Screen and a control for Control Center
• A diagnosis log and a user manual, in five languages

OPEN AND PRIVATE
The app sends only what you choose, to the device you choose. Its code is open source under the MIT license.

REQUIREMENT
An optiCLOUD account with the right to create devices.

## Deutsch

**Untertitel:** Dein iPhone als IoT-Sensor

**Werbetext:**

optiCLOUD ohne eigene Hardware ausprobieren: Dein iPhone misst Bewegung, Standort, Luftdruck und Schall und sendet die Werte live an dein Gerät in optiCLOUD.

**Schlüsselwörter:** IoT,Sensor,Telemetrie,Dashboard,Beschleunigung,GPS,Luftdruck,Schallpegel,Datenlogger,MQTT,optiMEAS

**Beschreibung:**

optiCLOUD Sensor macht dein iPhone zu einem Sensor für optiCLOUD, die IoT-Plattform von optiMEAS. Probiere optiCLOUD ohne eigene Hardware aus, oder nutze dein Telefon als mobilen Messpunkt – auf der Fahrt, bei einer Inspektion oder auf dem Schreibtisch.

WAS DIE APP MISST
• Bewegung: Beschleunigung, Drehrate, Magnetfeld und Lage
• Standort: Position, Höhe, Geschwindigkeit und Kurs
• Umgebung: Luftdruck und Schallpegel
• Aktivität: Schritte und die Art der Bewegung
• Das Gerät: Akku, Laden, Netz und das Datenvolumen der App

SO FUNKTIONIERT ES
Melde dich mit deinem optiCLOUD-Konto an, wähle Tenant, Projekt und Gerät und starte das Senden. Die Werte kommen live in optiCLOUD an, auch bei gesperrtem Bildschirm. Ohne Netz warten sie auf dem Telefon und kommen später mit ihrer ursprünglichen Zeit nach. In optiCLOUD siehst du sie wie die Daten jedes anderen Geräts: in Dashboards, Alarmen und Berichten.

AUSSERDEM IN DER APP
• Schnellnotizen per Tippen oder mit Siri
• Deine Dashboards und Favoriten in einem Tab, bereits angemeldet geöffnet
• Eine Live-Aktivität auf dem Sperrbildschirm und ein Steuerelement für das Kontrollzentrum
• Ein Diagnoseprotokoll und ein Handbuch, in fünf Sprachen

OFFEN UND PRIVAT
Die App sendet nur, was du auswählst, an das Gerät, das du auswählst. Ihr Code ist Open Source unter der MIT-Lizenz.

VORAUSSETZUNG
Ein optiCLOUD-Konto mit dem Recht, Geräte anzulegen.

## Français

**Sous-titre :** Votre iPhone, capteur IoT

**Texte promotionnel :**

Essayez optiCLOUD sans matériel : votre iPhone mesure mouvement, position, pression atmosphérique et son, et envoie les valeurs en direct à votre appareil dans optiCLOUD.

**Mots-clés :** IoT,capteur,télémétrie,dashboard,accéléromètre,GPS,baromètre,son,enregistreur,MQTT,optiMEAS

**Description :**

optiCLOUD Sensor transforme votre iPhone en capteur pour optiCLOUD, la plateforme IoT d’optiMEAS. Essayez optiCLOUD sans matériel propre, ou utilisez votre téléphone comme point de mesure mobile – en route, lors d’une inspection ou sur votre bureau.

CE QUE L’APP MESURE
• Mouvement : accélération, vitesse de rotation, champ magnétique et orientation
• Position : coordonnées, altitude, vitesse et cap
• Environnement : pression atmosphérique et niveau sonore
• Activité : pas et type de mouvement
• L’appareil : batterie, charge, réseau et volume de données de l’app

COMMENT ÇA MARCHE
Connectez-vous avec votre compte optiCLOUD, choisissez le Tenant, le projet et l’appareil, et lancez l’envoi. Les valeurs arrivent en direct dans optiCLOUD, même écran verrouillé. Sans réseau, elles attendent sur le téléphone et suivent plus tard avec leur heure d’origine. Dans optiCLOUD, vous les voyez comme les données de tout autre appareil : dans les Dashboards, les alarmes et les rapports.

ÉGALEMENT DANS L’APP
• Des notes rapides d’un toucher ou avec Siri
• Vos Dashboards et favoris dans un onglet, ouverts déjà connectés
• Une activité en direct sur l’écran verrouillé et une commande pour le centre de contrôle
• Un journal de diagnostic et un manuel, en cinq langues

OUVERTE ET PRIVÉE
L’app n’envoie que ce que vous choisissez, à l’appareil que vous choisissez. Son code est open source sous licence MIT.

PRÉREQUIS
Un compte optiCLOUD avec le droit de créer des appareils.

## Italiano

**Sottotitolo:** Il tuo iPhone come sensore IoT

**Testo promozionale:**

Prova optiCLOUD senza hardware: il tuo iPhone misura movimento, posizione, pressione atmosferica e suono e invia i valori in tempo reale al tuo dispositivo in optiCLOUD.

**Parole chiave:** IoT,sensore,telemetria,dashboard,accelerometro,GPS,barometro,suono,data logger,MQTT,optiMEAS

**Descrizione:**

optiCLOUD Sensor trasforma il tuo iPhone in un sensore per optiCLOUD, la piattaforma IoT di optiMEAS. Prova optiCLOUD senza hardware tuo, oppure usa il telefono come punto di misura mobile – in viaggio, durante un’ispezione o sulla scrivania.

COSA MISURA L’APP
• Movimento: accelerazione, velocità di rotazione, campo magnetico e assetto
• Posizione: coordinate, altitudine, velocità e rotta
• Ambiente: pressione atmosferica e livello sonoro
• Attività: passi e tipo di movimento
• Il dispositivo: batteria, ricarica, rete e volume di dati dell’app

COME FUNZIONA
Accedi con il tuo account optiCLOUD, scegli Tenant, progetto e dispositivo e avvia l’invio. I valori arrivano in tempo reale in optiCLOUD, anche a schermo bloccato. Senza rete, attendono sul telefono e arrivano più tardi con il loro orario originale. In optiCLOUD li vedi come i dati di qualsiasi altro dispositivo: nei Dashboard, negli allarmi e nei report.

INOLTRE NELL’APP
• Note rapide con un tocco o con Siri
• I tuoi Dashboard e preferiti in una scheda, aperti con l’accesso già fatto
• Un’attività in tempo reale sulla schermata di blocco e un controllo per il Centro di Controllo
• Un registro di diagnostica e un manuale, in cinque lingue

APERTA E PRIVATA
L’app invia solo ciò che scegli, al dispositivo che scegli. Il suo codice è open source con licenza MIT.

REQUISITO
Un account optiCLOUD con il diritto di creare dispositivi.

## Español

**Subtítulo:** Tu iPhone como sensor IoT

**Texto promocional:**

Prueba optiCLOUD sin hardware propio: tu iPhone mide movimiento, ubicación, presión atmosférica y sonido, y envía los valores en directo a tu dispositivo en optiCLOUD.

**Palabras clave:** IoT,sensor,telemetría,dashboard,acelerómetro,GPS,barómetro,nivel sonoro,registrador,MQTT,optiMEAS

**Descripción:**

optiCLOUD Sensor convierte tu iPhone en un sensor para optiCLOUD, la plataforma IoT de optiMEAS. Prueba optiCLOUD sin hardware propio, o usa tu teléfono como punto de medición móvil: en un trayecto, durante una inspección o en tu escritorio.

QUÉ MIDE LA APP
• Movimiento: aceleración, velocidad de rotación, campo magnético y orientación
• Ubicación: posición, altitud, velocidad y rumbo
• Entorno: presión atmosférica y nivel sonoro
• Actividad: pasos y tipo de movimiento
• El dispositivo: batería, carga, red y el volumen de datos de la app

CÓMO FUNCIONA
Inicia sesión con tu cuenta de optiCLOUD, elige el Tenant, el proyecto y el dispositivo, y empieza a enviar. Los valores llegan en directo a optiCLOUD, también con la pantalla bloqueada. Sin red, esperan en el teléfono y llegan más tarde con su hora original. En optiCLOUD los ves como los datos de cualquier otro dispositivo: en Dashboards, alarmas e informes.

ADEMÁS EN LA APP
• Notas rápidas con un toque o con Siri
• Tus Dashboards y favoritos en una pestaña, abiertos con la sesión iniciada
• Una Actividad en Vivo en la pantalla bloqueada y un control para el centro de control
• Un registro de diagnóstico y un manual, en cinco idiomas

ABIERTA Y PRIVADA
La app solo envía lo que eliges, al dispositivo que eliges. Su código es de código abierto con licencia MIT.

REQUISITO
Una cuenta de optiCLOUD con permiso para crear dispositivos.
