---
title: Novità
description: Cosa c’è di nuovo, di migliorato e di corretto nelle versioni dell’app optiCLOUD Sensor.
sidebar_label: Novità
sidebar_position: 12
image: "/img/om_social_card.png"
keywords:
  - novità
  - versioni
  - registro delle modifiche
  - benvenuto
last_update:
  date: 2026-12-20
  author: optiMEAS GmbH
license: CC-BY-4.0
copyright: © 2026 optiMEAS GmbH e optiMEAS Switzerland GmbH
---

# Novità

Questa pagina elenca tutte le versioni dell’app per iOS, la più recente per prima.

## Benvenuto e novità nell’app

- Al primo avvio l’app ti accoglie con una **schermata di benvenuto**. Mostra in pochi punti cosa fa l’app. Con **Iniziamo** passi all’accesso.
- Dopo un aggiornamento l’app mostra una volta **Novità di optiCLOUD Sensor** con le novità principali della versione. Se hai saltato delle versioni, mostra quelle di ogni versione dall’ultima che hai visto. Con **Continua** chiudi la schermata. Nuovi build della stessa versione non la mostrano di nuovo.
- Trovi entrambe le schermate in qualsiasi momento in **Impostazioni** → **Informazioni su optiCLOUD Sensor**: **Benvenuto** e **Cronologia versioni**. Nella cronologia ogni modifica è segnata come nuova (✦), migliorata (↑) o corretta (chiave inglese).

## Versione 1.2.0

20 dicembre 2026

- **Nuovo:** In Impostazioni → Account puoi eliminare il tuo account. Se l’hai creato con Prova optiCLOUD, viene eliminato anche il tuo Tenant con i suoi dispositivi e i dati.
- **Migliorato:** Se scegli un altro dispositivo, le impostazioni che optiCLOUD gestiva per il dispositivo precedente tornano ai valori predefiniti. Le tue impostazioni restano.
- **Corretto:** Con una posizione imprecisa, per esempio al chiuso, l’app poteva inviare una velocità molto sbagliata. Ora invia velocità e rotta solo se la posizione è precisa entro 20 m.
- **Corretto:** Con il telefono rivolto a nord, l’app poteva inviare la direzione yaw come 360°. Ora invia 0°.
- **Corretto:** La sezione In optiCLOUD della scheda Preferiti restava vuota. Ora mostra i preferiti del tuo ruolo nel Tenant.

## Versione 1.1.0

15 dicembre 2026

- **Nuovo:** quando crei un dispositivo, l’app crea anche un Dashboard in optiCLOUD e lo rende il Dashboard predefinito. Un interruttore nel modulo lo disattiva.
- **Nuovo:** nella scheda Preferiti puoi scegliere qualsiasi Dashboard del progetto come Dashboard predefinito, anche quando optiCLOUD lo salva con il dispositivo.
- **Migliorato:** Il Dashboard predefinito di un dispositivo compare nella scheda Preferiti appena scegli il dispositivo, prima ancora che il telefono invii.
- **Corretto:** Rilevare un dispositivo collegato a un altro telefono non riusciva con HTTP 400. Ora funziona.

## Versione 1.0.0

13 dicembre 2026

- **Nuovo:** la prima versione per i test pubblici. Le funzioni sono le stesse della versione 0.9.0.

## Versione 0.9.0

28 ottobre 2026

- **Nuovo:** finché l’app invia, un’attività in tempo reale sulla schermata di blocco e nella Dynamic Island mostra lo stato, il dispositivo e i valori in attesa, con un pulsante per interrompere. Vedi [Background e posizione](background.md).
- **Nuovo:** il controllo «Invia a optiCLOUD» avvia e interrompe l’invio dal Centro di Controllo, dalla schermata di blocco o con il tasto Azione.
- **Migliorato:** dopo un aggiornamento di più versioni, «Novità di optiCLOUD Sensor» mostra i punti salienti di ciascuna.

## Versione 0.8.0

27 ottobre 2026

- **Nuovo:** la scheda Preferiti mostra la dashboard predefinita, i tuoi preferiti dell’applicazione web e preferiti tuoi, e li apre con l’accesso già fatto. Vedi [Preferiti](favorites.md).
- **Nuovo:** nota rapida dalla vista dal vivo. Il titolo è facoltativo; senza, la nota prende la prima riga del testo. Vedi [Note](notes.md).
- **Nuovo:** Siri e l’app Comandi: «Nuova nota optiCLOUD» salva una nota dettata senza aprire l’app.
- **Nuovo:** senza rete o accesso le note aspettano e vengono inviate più tardi. La scheda Diagnostica le mostra.
- **Nuovo:** schermata di benvenuto, questa panoramica delle novità e la cronologia versioni.
- **Corretto:** l’app non si interrompe più quando la connessione cade mentre arrivano dati, per esempio in treno.
- **Corretto:** il tenant resta visibile dopo la scelta di un dispositivo.
- **Corretto:** l’elenco dei dispositivi mostra solo i dispositivi del progetto scelto.

## Versione 0.1.0 (build 74)

26 ottobre 2026

- **Migliorato:** l’invio in background continua a schermo bloccato, con posizioni aggiornate.
- **Nuovo:** segnale di test per verificare in optiCLOUD che ogni valore sia arrivato.
- **Migliorato:** il registro di diagnostica resta quando l’app si riavvia.
- **Corretto:** il registro non mostra più l’identificativo dell’installazione.

## Versione 0.1.0 (build 66)

26 ottobre 2026. La prima versione su TestFlight.

- **Nuovo:** accesso a optiCLOUD e scelta del dispositivo di questo telefono.
- **Nuovo:** sensori per movimento, ambiente, posizione, attività, dispositivo e suono.
- **Nuovo:** invio in background e una coda offline che consegna i valori più tardi.
- **Nuovo:** comandi e impostazioni da optiCLOUD e volume dati dell’app.
- **Nuovo:** diagnostica con registro e valori di test, in cinque lingue, con un manuale.

---

Questa documentazione è distribuita con licenza [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/deed.it). Attribuzione: optiMEAS GmbH e optiMEAS Switzerland GmbH.
