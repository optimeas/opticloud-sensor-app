---
title: optiCLOUD Sensor su Android
description: Che cosa cambia nell’app optiCLOUD Sensor su Android rispetto a iOS.
sidebar_label: Android
sidebar_position: 13
image: "/img/om_social_card.png"
keywords:
  - Android
  - background
  - notifica
  - impostazioni rapide
  - autorizzazioni
last_update:
  date: 2026-12-20
  author: optiMEAS GmbH
license: CC-BY-4.0
copyright: © 2026 optiMEAS GmbH und optiMEAS Switzerland GmbH
---

# optiCLOUD Sensor su Android

L’app per Android ha le stesse schede e le stesse funzioni dell’app per iOS e invia con le stesse chiavi. Le altre pagine di questa guida valgono quindi anche per lei, tranne che per i punti di questa pagina. Dove si parla di Siri, di Safari o dell’attività in tempo reale, su Android vale quello che è scritto qui.

L’app richiede Android 12 o successivo. È in fase di sviluppo e non è ancora nel Play Store.

## Inviare in background

Mentre l’app invia, Android mostra una notifica. Grazie a essa l’app invia anche a schermo spento e mentre usi un’altra app. Funziona anche senza il gruppo **Posizione**; l’app non ha bisogno dell’accesso «Sempre».

La notifica mostra il dispositivo, da quanto tempo l’app invia e quanti campioni sono ancora in attesa. Con **Interrompi** termini l’invio senza aprire l’app. Al primo avvio dell’invio Android chiede se l’app può mostrare notifiche. Se rifiuti, l’app invia comunque, ma la notifica manca.

Dopo un riavvio del telefono apri l’app una volta, così continua a inviare.

## Riquadro nelle impostazioni rapide

Il riquadro **optiCLOUD Sensor** avvia e interrompe l’invio. Aggiungilo modificando le impostazioni rapide. Per l’avvio apre l’app, perché Android consente l’avvio solo dall’app aperta.

## Autorizzazioni

In **Impostazioni → Invio → Sensori** l’app mostra solo i sensori presenti nel tuo telefono. Se selezioni un sensore che richiede un’autorizzazione, Android la chiede. Se per un sensore compare **Autorizzazione mancante**, tocca **Consenti**. Fino ad allora i suoi valori mancano; l’app continua a inviare gli altri.

## Sensori

| Valore | Su Android |
|---|---|
| `light` | Luce ambientale, solo su Android |
| `cellularSignal` | Intensità del segnale cellulare, solo su Android |
| `activityType` | Non esiste su Android |
| `steps` | Solo dalla prima mezzanotte che l’app ha attraversato misurando i passi senza pause. Dopo un riavvio del telefono si ricomincia. |
| `altitude` | Solo da Android 14 |
| `speed`, `course` | Solo se la posizione è precisa entro 20 m |

I valori dei gruppi movimento, ambiente, attività e suono dipendono inoltre dai sensori integrati nel telefono. Anche su Android l’app misura il livello sonoro solo mentre è aperta.

## Note

Nella scheda **Live** scrivi una nota con il pulsante **Nota** in basso a destra e la salvi con **Salva**. Tenendo premuta l’icona dell’app compare **Nuova nota optiCLOUD**. Puoi anche trascinare questa scorciatoia nella schermata Home. Apre l’app con il modulo. Su Android non è possibile scrivere una nota con un assistente vocale.

## Pagine di optiCLOUD

Con **Browser** apri la pagina attuale nel browser del telefono. Lì accedi da solo. Anche le pagine di altri siti web si aprono nel browser.

## Eliminare l’account

In **Impostazioni → Account** trovi **Elimina account**. Se hai creato il tuo account con **Prova optiCLOUD**, lo elimini lì con la tua password, insieme al tuo tenant, ai suoi dispositivi e a tutti i dati. L’operazione non può essere annullata. L’app interrompe l’invio e rimuove dal telefono il dispositivo e le note non ancora inviate. Se il tuo account è stato creato da un amministratore, rivolgiti all’amministratore del tuo tenant.

## Lingua

L’app segue la lingua del telefono. Da Android 13 puoi scegliere una lingua diversa per l’app nelle sue impostazioni di sistema.

## Che cosa viene salvato sul telefono

L’app salva in forma cifrata l’access token del dispositivo, la sessione del tuo accesso e l’identificativo dell’installazione. La chiave si trova nel Keystore di Android.

---

Questa documentazione è distribuita con licenza [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/deed.it). Attribuzione: optiMEAS GmbH e optiMEAS Switzerland GmbH.
