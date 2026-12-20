---
title: Neuigkeiten
description: Was in den Versionen der App optiCLOUD Sensor neu ist, verbessert und behoben wurde.
sidebar_label: Neuigkeiten
sidebar_position: 12
image: "/img/om_social_card.png"
keywords:
  - Neuigkeiten
  - Versionen
  - Changelog
  - Willkommen
last_update:
  date: 2026-12-20
  author: optiMEAS GmbH
license: CC-BY-4.0
copyright: © 2026 optiMEAS GmbH und optiMEAS Switzerland GmbH
---

# Neuigkeiten

Diese Seite listet alle Versionen der App für iOS, die neueste zuerst.

## Willkommen und Neuigkeiten in der App

- Beim ersten Start begrüßt dich die App mit einem **Willkommensbildschirm**. Er zeigt in wenigen Punkten, was die App kann. Mit **Los geht’s** geht es weiter zur Anmeldung.
- Nach einem Update zeigt die App einmal **Neu in optiCLOUD Sensor** mit den wichtigsten Neuerungen der Version. Hast du Versionen übersprungen, zeigt sie die jeder Version seit der zuletzt gesehenen. Mit **Weiter** schließt du den Bildschirm. Neue Builds derselben Version zeigen ihn nicht noch einmal.
- Beide Bildschirme findest du jederzeit unter **Einstellungen** → **Über optiCLOUD Sensor**: **Willkommen** und **Versionsverlauf**. Im Versionsverlauf ist jede Änderung als neu (✦), verbessert (↑) oder behoben (Werkzeug) markiert.

## Version 1.2.0

20. Dezember 2026

- **Neu:** Unter Einstellungen → Konto kannst du dein Konto löschen. Hast du es mit optiCLOUD ausprobieren angelegt, wird auch dein Tenant mit seinen Geräten und Daten gelöscht.
- **Verbessert:** Wählst du ein anderes Gerät, gehen die Einstellungen, die optiCLOUD für das bisherige Gerät verwaltet hat, auf ihre Grundwerte zurück. Deine eigenen Einstellungen bleiben.
- **Behoben:** Bei einer ungenauen Position, zum Beispiel drinnen, konnte die App eine weit falsche Geschwindigkeit senden. Geschwindigkeit und Kurs sendet sie jetzt nur, wenn die Position auf 20 m oder besser genau ist.
- **Behoben:** Zeigte das Telefon nach Norden, konnte die App die Richtung yaw als 360° senden. Jetzt sendet sie 0°.
- **Behoben:** Der Abschnitt In optiCLOUD im Tab Favoriten blieb leer. Jetzt zeigt er die Favoriten deiner Rolle im Tenant.

## Version 1.1.0

15. Dezember 2026

- **Neu:** Wenn du ein Gerät anlegst, legt die App dazu ein Dashboard in optiCLOUD an und macht es zum Standard-Dashboard. Ein Schalter im Formular schaltet das aus.
- **Neu:** Im Tab Favoriten wählst du jedes Dashboard des Projekts als Standard-Dashboard, auch wenn optiCLOUD es beim Gerät speichert.
- **Verbessert:** Das Standard-Dashboard eines Geräts erscheint im Tab Favoriten, sobald du das Gerät wählst, noch bevor das Telefon sendet.
- **Behoben:** Ein Gerät zu übernehmen, das an ein anderes Telefon gebunden ist, scheiterte mit HTTP 400. Das funktioniert jetzt.

## Version 1.0.0

13. Dezember 2026

- **Neu:** Die erste Version für öffentliche Tests. Die Funktionen sind dieselben wie in Version 0.9.0.

## Version 0.9.0

28. Oktober 2026

- **Neu:** Solange die App sendet, zeigt eine Live-Aktivität auf dem Sperrbildschirm und in der Dynamic Island den Zustand, das Gerät und die wartenden Werte, mit einem Knopf zum Stoppen. Siehe [Hintergrund und Standort](background.md).
- **Neu:** Das Steuerelement „An optiCLOUD senden“ startet und stoppt das Senden aus dem Kontrollzentrum, vom Sperrbildschirm oder mit der Aktionstaste.
- **Verbessert:** Nach einem Update über mehrere Versionen zeigt „Neu in optiCLOUD Sensor“ die Highlights jeder dieser Versionen.

## Version 0.8.0

27. Oktober 2026

- **Neu:** Der Tab Favoriten zeigt das Standard-Dashboard, deine Favoriten aus der Webanwendung und eigene Favoriten und öffnet sie angemeldet. Siehe [Favoriten](favorites.md).
- **Neu:** Schnellnotiz aus der Live-Ansicht. Der Titel ist freiwillig; ohne ihn nimmt die Notiz die erste Zeile des Texts. Siehe [Notizen](notes.md).
- **Neu:** Siri und die App Kurzbefehle: „Neue optiCLOUD-Notiz“ sichert eine diktierte Notiz, ohne die App zu öffnen.
- **Neu:** Notizen warten ohne Netz oder Anmeldung und werden später gesendet. Der Tab Diagnose zeigt sie.
- **Neu:** Willkommensbildschirm, diese Übersicht über das Neue und der Versionsverlauf.
- **Behoben:** Die App bricht nicht mehr ab, wenn die Verbindung abreißt, während Daten ankommen, zum Beispiel im Zug.
- **Behoben:** Der Tenant bleibt angezeigt, nachdem ein Gerät gewählt wurde.
- **Behoben:** Die Geräteliste zeigt nur die Geräte des gewählten Projekts.

## Version 0.1.0 (Build 74)

26. Oktober 2026

- **Verbessert:** Das Senden im Hintergrund läuft bei gesperrtem Bildschirm weiter, mit aktuellen Positionen.
- **Neu:** Testsignal, um in optiCLOUD zu prüfen, ob jeder Wert angekommen ist.
- **Verbessert:** Das Diagnoseprotokoll bleibt erhalten, wenn die App neu startet.
- **Behoben:** Das Protokoll zeigt die Kennung der Installation nicht mehr.

## Version 0.1.0 (Build 66)

26. Oktober 2026. Die erste Version auf TestFlight.

- **Neu:** In optiCLOUD anmelden und das Gerät dieses Telefons wählen.
- **Neu:** Sensoren für Bewegung, Umgebung, Standort, Aktivität, das Gerät und Schall.
- **Neu:** Senden im Hintergrund und eine Offline-Warteschlange, die Werte nachliefert.
- **Neu:** Befehle und Einstellungen aus optiCLOUD und das Datenvolumen der App.
- **Neu:** Diagnose mit Protokoll und Testwerten, in fünf Sprachen, mit Handbuch.

---

Diese Dokumentation steht unter [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/deed.de). Namensnennung: optiMEAS GmbH und optiMEAS Switzerland GmbH.
