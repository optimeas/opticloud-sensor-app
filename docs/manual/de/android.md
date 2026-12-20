---
title: optiCLOUD Sensor auf Android
description: Was in der App optiCLOUD Sensor auf Android anders ist als auf iOS.
sidebar_label: Android
sidebar_position: 13
image: "/img/om_social_card.png"
keywords:
  - Android
  - Hintergrund
  - Benachrichtigung
  - Schnelleinstellungen
  - Berechtigungen
last_update:
  date: 2026-12-20
  author: optiMEAS GmbH
license: CC-BY-4.0
copyright: © 2026 optiMEAS GmbH und optiMEAS Switzerland GmbH
---

# optiCLOUD Sensor auf Android

Die App für Android hat dieselben Tabs und Funktionen wie die App für iOS und sendet unter denselben Schlüsseln. Die übrigen Seiten dieser Anleitung gelten deshalb auch für sie, bis auf die Punkte auf dieser Seite. Wo dort Siri, Safari oder die Live-Aktivität vorkommt, gilt auf Android, was hier steht.

Die App braucht Android 12 oder neuer. Sie ist in Entwicklung und noch nicht im Play Store.

## Im Hintergrund senden

Solange die App sendet, zeigt Android eine Benachrichtigung. Mit ihr sendet die App auch bei ausgeschaltetem Bildschirm und wenn du eine andere App benutzt. Das gilt auch ohne die Gruppe **Standort**; den Zugriff „Immer“ braucht die App nicht.

Die Benachrichtigung zeigt das Gerät, wie lange die App schon sendet und wie viele Proben noch warten. Mit **Stoppen** beendest du das Senden, ohne die App zu öffnen. Beim ersten Start des Sendens fragt Android, ob die App Benachrichtigungen zeigen darf. Lehnst du ab, sendet die App trotzdem, aber die Benachrichtigung fehlt.

Nach einem Neustart des Telefons öffnest du die App einmal, damit sie weiter sendet.

## Kachel in den Schnelleinstellungen

Die Kachel **optiCLOUD Sensor** startet und stoppt das Senden. Füge sie über das Bearbeiten der Schnelleinstellungen hinzu. Zum Starten öffnet sie die App, denn Android erlaubt den Start nur aus der geöffneten App.

## Berechtigungen

Unter **Einstellungen → Senden → Sensoren** zeigt die App nur Sensoren, die dein Telefon hat. Wählst du einen Sensor, der eine Berechtigung braucht, fragt Android danach. Steht bei einem Sensor **Berechtigung fehlt**, tippe auf **Erlauben**. Seine Werte fehlen bis dahin; die übrigen sendet die App weiter.

## Sensoren

| Wert | Auf Android |
|---|---|
| `light` | Umgebungslicht, nur auf Android |
| `cellularSignal` | Signalstärke des Mobilfunks, nur auf Android |
| `activityType` | Gibt es auf Android nicht |
| `steps` | Erst ab der ersten Mitternacht, über die die App die Schritte ohne Pause gemessen hat. Nach einem Neustart des Telefons beginnt das von vorn. |
| `altitude` | Erst ab Android 14 |
| `speed`, `course` | Nur, wenn die Position auf 20 m oder besser genau ist |

Die Werte der Gruppen Bewegung, Umgebung, Aktivität und Schall hängen außerdem davon ab, welche Sensoren das Telefon eingebaut hat. Den Schallpegel misst die App auch auf Android nur, solange sie geöffnet ist.

## Notizen

Im Tab **Live** schreibst du eine Notiz mit der Schaltfläche **Notiz** unten rechts und sicherst sie mit **Speichern**. Hältst du das App-Symbol gedrückt, erscheint **Neue optiCLOUD-Notiz**. Du kannst diese Verknüpfung auch auf den Startbildschirm ziehen. Sie öffnet die App mit dem Formular. Eine Notiz per Sprachassistent gibt es auf Android nicht.

## Seiten von optiCLOUD

Mit **Browser** öffnest du die aktuelle Seite im Browser des Telefons. Dort meldest du dich selbst an. Seiten anderer Websites öffnen sich ebenfalls im Browser.

## Konto löschen

Unter **Einstellungen → Konto** findest du **Konto löschen**. Hast du dein Konto mit **optiCLOUD ausprobieren** angelegt, löschst du es dort mit deinem Passwort, zusammen mit deinem Tenant, seinen Geräten und allen Daten. Das lässt sich nicht rückgängig machen. Die App beendet das Senden und entfernt das Gerät und die noch nicht gesendeten Notizen vom Telefon. Hat ein Administrator dein Konto eingerichtet, wende dich an den Administrator deines Tenants.

## Sprache

Die App folgt der Sprache des Telefons. Ab Android 13 kannst du in den Systemeinstellungen der App eine eigene Sprache wählen.

## Was auf dem Telefon gespeichert wird

Das Access Token des Geräts, die Sitzung deiner Anmeldung und die Kennung der Installation speichert die App verschlüsselt. Der Schlüssel dazu liegt im Keystore von Android.

---

Diese Dokumentation steht unter [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/deed.de). Namensnennung: optiMEAS GmbH und optiMEAS Switzerland GmbH.
