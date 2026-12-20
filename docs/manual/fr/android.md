---
title: optiCLOUD Sensor sur Android
description: Ce qui change dans l’app optiCLOUD Sensor sur Android par rapport à iOS.
sidebar_label: Android
sidebar_position: 13
image: "/img/om_social_card.png"
keywords:
  - Android
  - arrière-plan
  - notification
  - réglages rapides
  - autorisations
last_update:
  date: 2026-12-20
  author: optiMEAS GmbH
license: CC-BY-4.0
copyright: © 2026 optiMEAS GmbH und optiMEAS Switzerland GmbH
---

# optiCLOUD Sensor sur Android

L’app pour Android a les mêmes onglets et les mêmes fonctions que l’app pour iOS et envoie sous les mêmes clés. Les autres pages de ce manuel valent donc aussi pour elle, sauf pour les points de cette page. Là où elles parlent de Siri, de Safari ou de l’activité en direct, c’est ce qui est écrit ici qui vaut sur Android.

L’app nécessite Android 12 ou une version ultérieure. Elle est en cours de développement et n’est pas encore sur le Play Store.

## Envoyer en arrière-plan

Tant que l’app envoie, Android affiche une notification. Grâce à elle, l’app envoie aussi écran éteint et lorsque vous utilisez une autre app. Cela fonctionne aussi sans le groupe **Localisation** ; l’app n’a pas besoin de l’accès « Toujours ».

La notification montre l’appareil, depuis combien de temps l’app envoie et combien d’échantillons attendent encore. Avec **Arrêter**, vous mettez fin à l’envoi sans ouvrir l’app. Au premier démarrage de l’envoi, Android demande si l’app peut afficher des notifications. Si vous refusez, l’app envoie quand même, mais la notification manque.

Après un redémarrage du téléphone, ouvrez l’app une fois pour qu’elle continue d’envoyer.

## Bloc dans les réglages rapides

Le bloc **optiCLOUD Sensor** démarre et arrête l’envoi. Ajoutez-le en modifiant les réglages rapides. Pour démarrer, il ouvre l’app, car Android n’autorise le démarrage que depuis l’app ouverte.

## Autorisations

Sous **Paramètres → Envoi → Capteurs**, l’app n’affiche que les capteurs présents sur votre téléphone. Si vous sélectionnez un capteur qui nécessite une autorisation, Android la demande. Si un capteur indique **Autorisation manquante**, touchez **Autoriser**. D’ici là, ses valeurs manquent ; l’app continue d’envoyer les autres.

## Capteurs

| Valeur | Sur Android |
|---|---|
| `light` | Lumière ambiante, uniquement sur Android |
| `cellularSignal` | Puissance du signal cellulaire, uniquement sur Android |
| `activityType` | N’existe pas sur Android |
| `steps` | Seulement à partir du premier minuit que l’app a passé en mesurant les pas sans interruption. Après un redémarrage du téléphone, cela recommence. |
| `altitude` | Seulement à partir d’Android 14 |
| `speed`, `course` | Seulement si la position est précise à 20 m ou mieux |

Les valeurs des groupes mouvement, environnement, activité et son dépendent aussi des capteurs intégrés au téléphone. Sur Android aussi, l’app ne mesure le niveau sonore que lorsqu’elle est ouverte.

## Notes

Dans l’onglet **Live**, vous écrivez une note avec le bouton **Note** en bas à droite et vous l’enregistrez avec **Enregistrer**. En appuyant longuement sur l’icône de l’app, vous voyez **Nouvelle note optiCLOUD**. Vous pouvez aussi faire glisser ce raccourci sur l’écran d’accueil. Il ouvre l’app avec le formulaire. Écrire une note avec un assistant vocal n’est pas possible sur Android.

## Pages d’optiCLOUD

Avec **Navigateur**, vous ouvrez la page actuelle dans le navigateur du téléphone. Vous vous y connectez vous-même. Les pages d’autres sites web s’ouvrent aussi dans le navigateur.

## Supprimer le compte

Sous **Paramètres → Compte**, vous trouvez **Supprimer le compte**. Si vous avez créé votre compte avec **Essayer optiCLOUD**, vous le supprimez à cet endroit avec votre mot de passe, en même temps que votre Tenant, ses appareils et toutes ses données. Cette action est irréversible. L’app arrête l’envoi et retire du téléphone l’appareil et les notes qui ne sont pas encore envoyées. Si un administrateur a créé votre compte, adressez-vous à l’administrateur de votre Tenant.

## Langue

L’app suit la langue du téléphone. À partir d’Android 13, vous pouvez choisir une langue propre à l’app dans ses paramètres système.

## Ce qui est enregistré sur le téléphone

L’app enregistre sous forme chiffrée l’access token de l’appareil, la session de votre connexion et l’identifiant de l’installation. La clé se trouve dans le Keystore d’Android.

---

Cette documentation est publiée sous licence [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/deed.fr). Attribution : optiMEAS GmbH et optiMEAS Switzerland GmbH.
