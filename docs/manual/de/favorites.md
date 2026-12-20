---
title: Favoriten
description: Dashboards, Geräte und andere Seiten von optiCLOUD aus der App optiCLOUD Sensor direkt und angemeldet öffnen.
sidebar_label: Favoriten
sidebar_position: 8
image: "/img/om_social_card.png"
keywords:
  - Favoriten
  - Dashboard
  - Standard-Dashboard
  - Safari
last_update:
  date: 2026-10-27
  author: optiMEAS GmbH
license: CC-BY-4.0
copyright: © 2026 optiMEAS GmbH und optiMEAS Switzerland GmbH
---

# Favoriten

Der Tab **Favoriten** öffnet Seiten der optiCLOUD-Webanwendung direkt in der App, bereits angemeldet: Dashboards, Geräte und Listen. So kommst du vom Telefon mit einem Tipp zu den Daten, die es sendet.

## Was der Tab zeigt

| Bereich | Inhalt |
|---|---|
| ganz oben | Das Standard-Dashboard. Ist keines festgelegt, die **optiCLOUD-Startseite**. |
| **In optiCLOUD** | Die Favoriten, die du in der optiCLOUD-Webanwendung angelegt hast, in derselben Reihenfolge. Sie gehören zu deiner Rolle im Tenant. |
| **Auf diesem Telefon** | Seiten, die du in der App hinzugefügt hast |

Die Favoriten aus optiCLOUD änderst du in der Webanwendung; die App zeigt sie nur an. Sie liest sie jedes Mal, wenn du den Tab öffnest, und wenn du die Liste nach unten ziehst. Ohne Netz zeigt sie den letzten Stand.

Ohne Anmeldung zeigt der Tab nur den ersten Eintrag.

## Favoriten auf dem Telefon hinzufügen

Tippe oben rechts auf **+** und wähle:

- **Dashboard …**: ein Dashboard aus dem Projekt, in dem du angemeldet bist,
- **Gerät …**: ein Gerät aus diesem Projekt, von jedem Typ,
- **Gerät dieses Telefons**: das Gerät, an das dieses Telefon sendet,
- **Dashboard-Liste** oder **Geräteliste**: die Listen in optiCLOUD.

Mit **Bearbeiten** änderst du die Reihenfolge und löschst Favoriten. Die Favoriten auf dem Telefon gehören zum Server und zum Tenant; meldest du dich in einem anderen Tenant an, siehst du dessen Favoriten.

Hältst du einen Favoriten aus optiCLOUD gedrückt, kannst du ihn mit **Zu diesem Telefon hinzufügen** übernehmen.

## Standard-Dashboard

Halte ein Dashboard gedrückt und wähle **Als Standard-Dashboard festlegen**. Es steht dann ganz oben. Jedes andere Dashboard des Projekts wählst du mit **Standard-Dashboard wählen …** unter dem ersten Eintrag. Mit **Standard-Dashboard entfernen** auf dem ersten Eintrag zeigt die App dort wieder die optiCLOUD-Startseite.

Das Standard-Dashboard kann auch beim Gerät in optiCLOUD stehen, im Shared Attribute `dashboard` (siehe [Das Gerät in optiCLOUD](device-in-opticloud.md)). So ist es, wenn die App das Dashboard beim Anlegen des Geräts erstellt hat. Wählst du dann ein anderes Standard-Dashboard, ändert die App das Attribut in optiCLOUD. Dafür musst du angemeldet sein, und die Änderung gilt für jedes Telefon, das dieses Gerät verwendet. Entfernen lässt sich ein solches Standard-Dashboard nur in optiCLOUD, indem du das Attribut löschst.

## Seiten öffnen

Eine Seite von optiCLOUD öffnet sich in der App, angemeldet mit deinem Konto, mit dem Tenant und dem Projekt, in denen du in der App angemeldet bist. Du musst dich nicht noch einmal anmelden.

- Mit **Zurück** und **Neu laden** unten bewegst du dich in der Seite, mit **Fertig** schliesst du sie.
- **In Safari öffnen** öffnet die aktuelle Seite in Safari. Dort meldest du dich selbst an.
- Die App speichert nichts von der Seite auf dem Telefon. Schliesst du sie, endet die Anmeldung darin.
- Ein Favorit, der auf eine andere Website führt, öffnet sich in Safari.
- Ein Gerät aus einem anderen Projekt oder eine Seite aus einem anderen Tenant öffnet sich nicht.

---

Diese Dokumentation steht unter [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/deed.de). Namensnennung: optiMEAS GmbH und optiMEAS Switzerland GmbH.
