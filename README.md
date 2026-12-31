# Swayo – Functional Training

Application Android qui génère des séances de circuit training selon le matériel coché
et guide la séance à la voix. Interface en 6 langues (anglais, français, espagnol, chinois, hindi, arabe),
100 % hors ligne, sans compte, sans publicité ni traqueur. Licence GPL-3.0 ou ultérieure (voir `LICENSE`).

*Android circuit training app: workouts built from your equipment, voice coaching, fully offline,
no account, no ads, no trackers. Download the latest APK from the
[Releases](https://github.com/JPN-LNX/BlockT/releases) page.*

## Installer l'APK

Chaque push lance le workflow **Build APK** (onglet *Actions*) :

- chaque build est publié dans une **release** (`build-N`, en préversion hors de `main`) avec le `.apk` en téléchargement direct ;
- le dernier APK construit est aussi seul sur la branche `apk` (et dans les artefacts du run).

Sur le téléphone (Android 8.0 ou plus), ouvrez le fichier `.apk` et autorisez l'installation depuis
cette source. Toutes les versions sont signées avec la même clé : une nouvelle version s'installe
par-dessus l'ancienne sans perdre les données.

## Signature

La clé de signature n'est pas dans le dépôt. Le workflow la lit dans les secrets du dépôt
(*Settings > Secrets and variables > Actions*) :

- `CT_KEYSTORE_BASE64` : le fichier `.keystore` encodé en base64 (`base64 -w0 ct.keystore`) ;
- `CT_KEYSTORE_PASSWORD` : son mot de passe (la clé a le même mot de passe et l'alias `ct`).

En local, définissez `CT_KEYSTORE_FILE` et `CT_KEYSTORE_PASSWORD` pour signer ; sans eux, l'APK
release n'est pas signé (c'est le cas sur F-Droid, qui signe avec sa propre clé).

## Versions

`versionCode` et `versionName` sont écrits en dur dans `defaultConfig` de `app/build.gradle.kts`
(F-Droid les y lit tels quels pour détecter les nouvelles versions). Les builds GitHub Actions prennent le numéro de build comme `versionCode`
quand il est plus grand, pour s'installer par-dessus le précédent.

Pour publier une nouvelle version :

1. augmenter `versionCode` et `versionName` dans `defaultConfig` (nombre et texte en dur) ;
2. ajouter `fastlane/metadata/android/fr-FR/changelogs/<versionCode>.txt` (et `en-US`) ;
3. poser le tag `v<versionName>` (ex. `v1.1.0`) sur ce commit de `main`. F-Droid détecte les tags `v*`.

## Structure

- `core/` : logique pure Kotlin, testée sans Android : génération de séance (blocs haut / bas / core /
  full body, pyramide ou alternance de niveaux, répartition par matériel, replis, rotation), enchaînement
  des phases et annonces vocales, import txt / html, statistiques.
- Séance en deux parties (réglable sur l'accueil) : après l'échauffement, un **bloc force** (exercices marqués
  Force dans la bibliothèque, tri-set tirage / poussée / jambes), puis le **circuit** avec le temps qui reste.
  Chaque exercice est marqué Force ou Circuit (champ `block`).
- Format **Movement Pattern** (case de l'écran Format) : tours de 10 exercices SQUAT, PULL_V, PUSH_H, HINGE, PULL_H,
  ROTATION, LUNGE, HANG (suspendu à la barre, bras tendus ; nommé « Hang » pour ne pas le confondre avec les sangles « Suspensions »), PUSH_V, CARRY (affiché MOTION : porter une charge ou se déplacer à quatre pattes), pyramide de niveaux par tour, matériels à
  parts égales. Sans la barre, la place HANG disparaît (tours de 9) ; jamais de suspension juste avant ou après une traction. Chaque exercice porte un
  schéma de mouvement (`pattern`, `pattern2`) attribué d'après son nom (`core/.../Pattern.kt`) et modifiable à la main.
- `app/` : application Jetpack Compose, base Room, chrono en service au premier plan avec synthèse
  vocale Android et notification Pause / Passer.
- `app/src/main/assets/exercise_board.json` : les 395 exercices de la bibliothèque (dont 38 échauffements et 28 étirements du retour au calme), chargés au premier lancement puis réappliqués à chaque nouvelle version (historique, rotation et favoris gardés).
- `fastlane/metadata/android/` : titre, descriptions, icône et notes de version pour F-Droid.
- `fdroid/com.jpnlnx.ct.yml` : la fiche (recette de build) à proposer à fdroiddata. Le workflow
  **Contrôle F-Droid** construit l'appli avec elle dans l'image du serveur de build de F-Droid
  (`fdroid lint`, scanner, `fdroid build`) quand la configuration de build change.

## Développement

```
./gradlew :core:test          # tests de la génération de séance
./gradlew :app:assembleRelease  # APK dans app/build/outputs/apk/release/
```
