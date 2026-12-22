# iPod Player

Une télécommande musicale pour Android, inspirée de l'iPod classique et du style Liquid Glass d'iOS 26.

L'application ne lit pas de fichiers audio : elle contrôle la musique déjà lancée sur le téléphone (Spotify, Deezer, YouTube Music, etc.) grâce à l'accès aux notifications.

## Captures d'écran

<!-- Ajoute tes images dans un dossier "screenshots", puis retire ces commentaires.
| Portrait | Paysage |
|---|---|
| ![Portrait](screenshots/portrait.png) | ![Paysage](screenshots/paysage.png) |
-->

*À venir.*

## Fonctionnalités

- Lecture, pause, musique suivante et précédente
- Pochette, titre, artiste et album de la musique en cours
- Temps écoulé, temps restant et déplacement dans la musique
- Molette tactile avec vibrations, pour le volume et le réglage précis
- Choix de la source si plusieurs applications de musique sont actives
- Fond flouté aux couleurs de la pochette
- Apparence claire ou sombre
- Modes portrait et paysage
- Animation de la barre de lecture, activable dans les paramètres

## Commandes

### Portrait

| Geste | Action |
|---|---|
| ⏮ / ⏭ | Musique précédente / suivante |
| ⏯ | Lecture / pause |
| Tourner la molette | Régler le volume |
| Bouton central, puis tourner la molette | Se déplacer précisément dans la musique |
| Glisser sur la barre de lecture | Changer de position |
| MENU | Ouvrir les sources et les paramètres |

### Paysage

La molette est remplacée par une barre de commandes : volume −, précédent, lecture/pause, suivant et volume +.

## Compatibilité

| Version d'Android | Rendu |
|---|---|
| Android 13 et plus | Effet Liquid Glass complet, avec déformation |
| Android 12 | Flou et transparence, sans déformation |
| Android 8 à 11 | Verre transparent simplifié |

## Installation

### Prérequis

- Une version récente d'Android Studio
- Le SDK Android 37 (`compileSdk 37`)
- Un appareil sous Android 8.0 (API 26) ou plus

### Étapes

1. Clone le dépôt :

   ```bash
   git clone https://github.com/soso100911/ipodplayer.git
   ```

2. Ouvre le dossier dans Android Studio et attends la fin de la synchronisation Gradle.
3. Branche ton téléphone, puis clique sur **Run ▶**.
4. Dans l'application, appuie sur **Ouvrir les réglages** et active **iPod**.
5. Lance une musique, puis reviens dans l'application.

## Autorisation et confidentialité

L'accès aux notifications est requis par Android pour détecter et contrôler les lecteurs de musique actifs.

L'application utilise cet accès uniquement pour les sessions multimédias. Elle ne lit pas le contenu des notifications et ne demande pas l'autorisation d'accéder à Internet.

## Technologies

- Kotlin
- Jetpack Compose
- `MediaSessionManager` et `MediaController`
- `NotificationListenerService`
- `RuntimeShader` (AGSL) pour l'effet de verre

## Limites connues

- Certaines applications et publicités bloquent le changement de position ou de titre.
- Avec beaucoup d'applications, le premier appui sur ⏮ revient au début du titre. Un deuxième appui passe à la musique précédente.
- La pochette s'affiche seulement si l'application de musique la fournit.
- Le réglage précis à la molette est disponible uniquement en portrait.

## Contribuer

Les idées et les corrections sont les bienvenues. Ouvre une *issue* pour signaler un problème, ou une *pull request* pour proposer une modification.

## Avertissement

Projet personnel non affilié à Apple. iPod, iPhone et iOS sont des marques d'Apple Inc. Les autres noms cités appartiennent à leurs propriétaires respectifs.
