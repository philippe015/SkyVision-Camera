# SkyVision Camera 1.0.0 — prototype Android

**[Télécharger l'APK Android (dès compilation réussie)](https://github.com/philippe015/SkyVision-Camera/releases)** · [Suivre la compilation](https://github.com/philippe015/SkyVision-Camera/actions)

Application native Java : caméra arrière, aperçu filtré en direct, comparaison originale/filtrée, 15 réglages, intensité de 0 à 100 %, capture JPEG originale et traitée dans Pictures/SkyVision. Android 10 et ultérieur (API 29). Aucune autorisation Internet ni collecte. Le seul accès demandé est la caméra.

## Préréglage vidéo
Exposition +80 ; Brillance −100 ; Tons clairs −100 ; Ombres +100 ; Contraste +100 ; Luminosité −100 ; Point noir +100 ; Saturation +100 ; Éclat +100 ; Température +100 ; Teinte +100 ; Netteté +100 ; Définition +100 ; Réduction du bruit 0 ; Vignette 0.

Plusieurs curseurs de la vidéo étaient partiellement masqués. Le traitement Java est une interprétation indépendante, pas l'algorithme Apple. Les couleurs, le bruit et les contours peuvent différer ; ces artefacts ne prouvent pas l'existence de structures dans le ciel. Les réglages sont appliqués numériquement et non aux paramètres physiques du capteur.

## Installation Android
Dans Releases, choisir SkyVision-1.0.0-test.apk, ouvrir le fichier sur le téléphone et autoriser temporairement l'installation depuis cette source si Android le demande. Le workflow compile et vérifie la signature avant publication. Le fichier est une version de test signée avec la clé debug du runner. Une compilation ultérieure peut utiliser une autre clé : conserver les captures et désinstaller l'ancienne version si Android refuse la mise à jour.

## Compilation locale
JDK 17, SDK Android 35, Build Tools 35.0.0, Gradle 8.9. Dans Android Studio ouvrir le projet, ou lancer gradle :app:assembleDebug. Tests Java : bash test-filter.sh.

## Limites
Prototype non testé sur téléphone à ce stade. Aperçu via l'API Camera historique, traitement CPU d'environ 10 images/s au maximum. Capture traitée limitée à environ 12 MP. Photographie uniquement, pas de RAW, de vidéo ni de choix d'objectif. Réglages non persistants. Ne jamais viser directement le Soleil avec la caméra.
