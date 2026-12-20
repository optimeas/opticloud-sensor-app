---
title: Nouveautés
description: Ce qui est nouveau, amélioré et corrigé dans les versions de l’app optiCLOUD Sensor.
sidebar_label: Nouveautés
sidebar_position: 12
image: "/img/om_social_card.png"
keywords:
  - nouveautés
  - versions
  - historique des modifications
  - bienvenue
last_update:
  date: 2026-12-20
  author: optiMEAS GmbH
license: CC-BY-4.0
copyright: © 2026 optiMEAS GmbH et optiMEAS Switzerland GmbH
---

# Nouveautés

Cette page liste toutes les versions de l’app pour iOS, la plus récente en premier.

## Bienvenue et nouveautés dans l’app

- Au premier démarrage, l’app vous accueille avec un **écran de bienvenue**. Il montre en quelques points ce que fait l’app. **Commencer** vous mène à la connexion.
- Après une mise à jour, l’app affiche une fois **Nouveautés d’optiCLOUD Sensor** avec les principales nouveautés de la version. Si vous avez sauté des versions, elle montre celles de chaque version depuis la dernière que vous avez vue. **Continuer** ferme l’écran. Les nouveaux builds de la même version ne l’affichent plus.
- Vous trouvez les deux écrans à tout moment sous **Réglages** → **À propos d’optiCLOUD Sensor** : **Bienvenue** et **Historique des versions**. Dans l’historique, chaque modification est marquée comme nouvelle (✦), améliorée (↑) ou corrigée (clé).

## Version 1.2.0

20 décembre 2026

- **Nouveau :** Sous Réglages → Compte, vous pouvez supprimer votre compte. Si vous l’avez créé avec Essayer optiCLOUD, votre Tenant est également supprimé avec ses appareils et ses données.
- **Amélioré :** Si vous choisissez un autre appareil, les réglages qu’optiCLOUD gérait pour l’appareil précédent reviennent à leurs valeurs par défaut. Vos propres réglages restent.
- **Corrigé :** Avec une position imprécise, par exemple à l’intérieur, l’app pouvait envoyer une vitesse très fausse. Elle n’envoie désormais la vitesse et le cap que si la position est précise à 20 m ou mieux.
- **Corrigé :** Un téléphone orienté vers le nord pouvait envoyer la direction yaw comme 360°. L’app envoie maintenant 0°.
- **Corrigé :** La section Dans optiCLOUD de l’onglet Favoris restait vide. Elle affiche maintenant les favoris de votre rôle dans le Tenant.

## Version 1.1.0

15 décembre 2026

- **Nouveau :** quand vous créez un appareil, l’app crée aussi pour lui un Dashboard dans optiCLOUD et en fait le Dashboard par défaut. Un interrupteur dans le formulaire désactive cela.
- **Nouveau :** dans l’onglet Favoris, vous pouvez choisir n’importe quel Dashboard du projet comme Dashboard par défaut, même quand optiCLOUD l’enregistre avec l’appareil.
- **Amélioré :** Le Dashboard par défaut d’un appareil apparaît dans l’onglet Favoris dès que vous choisissez l’appareil, avant même que le téléphone n’envoie.
- **Corrigé :** Reprendre un appareil lié à un autre téléphone échouait avec HTTP 400. Cela fonctionne maintenant.

## Version 1.0.0

13 décembre 2026

- **Nouveau :** la première version pour les tests publics. Les fonctions sont les mêmes que dans la version 0.9.0.

## Version 0.9.0

28 octobre 2026

- **Nouveau :** tant que l’app envoie, une activité en direct sur l’écran verrouillé et dans la Dynamic Island montre l’état, l’appareil et les valeurs en attente, avec un bouton pour arrêter. Voir [Arrière-plan et localisation](background.md).
- **Nouveau :** la commande « Envoyer à optiCLOUD » démarre et arrête l’envoi depuis le centre de contrôle, l’écran verrouillé ou le bouton Action.
- **Amélioré :** après une mise à jour sur plusieurs versions, « Nouveautés d’optiCLOUD Sensor » montre les points forts de chacune.

## Version 0.8.0

27 octobre 2026

- **Nouveau :** l’onglet Favoris montre le dashboard par défaut, vos favoris de l’application web et vos propres favoris, et les ouvre en étant connecté. Voir [Favoris](favorites.md).
- **Nouveau :** note rapide depuis la vue en direct. Le titre est facultatif ; sans titre, la note prend la première ligne du texte. Voir [Notes](notes.md).
- **Nouveau :** Siri et l’app Raccourcis : « Nouvelle note optiCLOUD » enregistre une note dictée sans ouvrir l’app.
- **Nouveau :** sans réseau ou sans connexion au compte, les notes attendent et partent plus tard. L’onglet Diagnostic les montre.
- **Nouveau :** écran de bienvenue, cet aperçu des nouveautés et l’historique des versions.
- **Corrigé :** l’app ne s’arrête plus quand la connexion tombe pendant la réception de données, par exemple dans le train.
- **Corrigé :** le tenant reste affiché après le choix d’un appareil.
- **Corrigé :** la liste des appareils ne montre que les appareils du projet choisi.

## Version 0.1.0 (build 74)

26 octobre 2026

- **Amélioré :** l’envoi en arrière-plan continue écran verrouillé, avec des positions à jour.
- **Nouveau :** signal de test pour vérifier dans optiCLOUD que chaque valeur est arrivée.
- **Amélioré :** le journal de diagnostic est conservé quand l’app redémarre.
- **Corrigé :** le journal n’affiche plus l’identifiant de l’installation.

## Version 0.1.0 (build 66)

26 octobre 2026. La première version sur TestFlight.

- **Nouveau :** connexion à optiCLOUD et choix de l’appareil de ce téléphone.
- **Nouveau :** capteurs de mouvement, d’environnement, de position, d’activité, de l’appareil et de son.
- **Nouveau :** envoi en arrière-plan et file hors ligne qui livre les valeurs plus tard.
- **Nouveau :** commandes et réglages depuis optiCLOUD, et volume de données de l’app.
- **Nouveau :** diagnostic avec journal et valeurs de test, en cinq langues, avec un manuel.

---

Cette documentation est publiée sous licence [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/deed.fr). Attribution : optiMEAS GmbH et optiMEAS Switzerland GmbH.
