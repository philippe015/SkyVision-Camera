# SkyVision Camera 1.6.0 — prototype Android

**[Télécharger l'APK Android (dès compilation réussie)](https://github.com/philippe015/SkyVision-Camera/releases)** · [Suivre la compilation](https://github.com/philippe015/SkyVision-Camera/actions)

Application native Java : caméra arrière, aperçu filtré en direct, comparaison originale/filtrée, 15 réglages, intensité de 0 à 100 %, capture unique PNG filtrée dans Pictures/SkyVision. Android 10 et ultérieur (API 29). Aucune autorisation Internet ni collecte. Le seul accès demandé est la caméra.

![SkyVision](app/src/main/res/drawable-nodpi/skyvision_icon.webp)

## Nouveautés 1.6.0 — Direct Filter
- Un seul fichier PNG filtré par déclenchement PHOTO FILTRÉE. Aucun JPEG original supplémentaire n'est écrit dans la galerie. En cas d'échec, pas de sauvegarde de secours non filtrée.
- Traitement appliqué à la capture haute résolution (jusqu'à 12,5 MP selon la caméra), pas à une capture d'écran de l'aperçu. La caméra fournit toujours un JPEG en mémoire, qualité demandée 100 ; le PNG évite une nouvelle compression avec perte, mais n'est pas un RAW et peut être volumineux. Les métadonnées EXIF du JPEG ne sont pas recopiées.
- Détails 70 % au premier démarrage ou lors de la migration depuis une version avec Détails OFF. Le bouton Vidéo 100 % conserve la restauration du profil vidéo exact approximé, Détails OFF.
- Si l'aperçu est en mode Original, le déclencheur réactive le filtre ; une intensité de zéro revient à 100 % avant capture. Les réglages personnalisés non neutres sont conservés.
- Bouton Dernière photo : ouverture du PNG de la session. Les photos existantes ne sont pas supprimées.
- Les outils d'analyse et la vidéo MP4 restent disponibles. Le rendu dépend de la lumière, du capteur et des réglages ; les motifs ne constituent pas une preuve de structures physiques.

## Nouveautés 1.5.0 — Ultra Detail Pro
- Ultra luminance et Ultra bleu : contraste local sur trois rayons (1, 4, 12 pixels), gain limité, seuil de bruit, traitement exclusivement à partir des pixels source. Disponible dans Analyser une photo.
- Comparaison avant/après superposée : séparation réglable, panoramique et zoom identiques ; export PNG de la vue traitée seule.
- Le profil Filtre vidéo d'origine et les cinq modes existants sont conservés.
- Tests supplémentaires : image uniforme, signal faible, gain zéro, symétrie et dimensions minimales.
- Les traitements locaux peuvent révéler des artefacts de compression ou de bruit et ne constituent pas une détection de structures réelles.
- RAW, Camera2, vidéo haute définition et calibration quantitative sur les captures source ne sont pas inclus dans cette version.

## Nouveautés 1.4.0 — Detail Explorer Pro
- Nouvelle icône Android adaptative, issue du visuel SkyVision approuvé.
- Analyse indépendante par luminance ou canal rouge, vert et bleu : contraste à percentiles 1/99, gain borné, sans fausse géométrie.
- Histogramme 256 niveaux de la vue (canal choisi pour l'original, luminance pour le résultat), échelle logarithmique et pourcentage aux extrêmes.
- Bouton 1:1 : affichage d'un pixel source par pixel écran sans interpolation, retour ajusté, comparaison au même endroit.
- Export PNG avec nom du mode d'analyse ; données sources jamais modifiées.
- Limite photo portée à 12,5 MP pour préserver les formats proches de 12,2 MP lorsque le téléphone les propose. Import toujours limité selon la mémoire.
- Les modes par canal concernent l'analyse de photos importées, le filtre caméra existant reste inchangé. Ils peuvent amplifier le bruit ou la compression ; ne pas les considérer comme une détection d'objets.

## Nouveautés 1.3.0 — Detail Explorer
- Bouton Détails OFF / 40 / 70 / 100 % : microcontraste à deux échelles, limitation du gain et restitution partielle des nuances sombres. Fonctionne en photo et MP4.
- Le profil Vidéo 100 % remet le mode Détails à zéro : le rendu v1.2.0 est conservé.
- Analyser une photo : sélecteur Android, traitement local, zoom au pincement jusqu'à 16×, déplacement au doigt, comparaison original/filtré à la même position et export PNG sans recompression JPEG.
- Import jusqu'à 12 MP selon la mémoire disponible ; le zoom d'affichage n'augmente pas la résolution réelle. Source jamais modifiée.
- Tests de non-régression, conservation des ombres, détails faibles et absence de motif sur une image uniforme.
- Les détails amplifiés peuvent être du bruit, des artefacts ou de vrais contrastes : aucune preuve de structure physique. Ne pas viser le Soleil.

## Nouveautés 1.2.0
- Profil vidéo calibré sur les captures avant/après vers 41 s : noirs profonds, bleu électrique et magenta dans les tons clairs.
- Calibration uniquement à partir des couleurs et de la luminance de chaque pixel, sans motifs ni géométrie ajoutés. Effet maximal aux valeurs du préréglage, qui diminue progressivement si elles sont modifiées.
- Sélecteur de réglage et curseur en direct sous l'aperçu, valeurs signées, restauration individuelle et bouton Vidéo 100 %.
- Netteté, définition et réduction du bruit de 0 à 100 ; autres réglages de −100 à +100.
- Tests de régression des trois transitions chromatiques du ciel, des limites des curseurs et du mode original.
- Réglages photo/vidéo partagés ; algorithme indépendant, rendu Apple exact non garanti.

## Fonctions héritées de 1.1.0
- PHOTO et VIDÉO : MP4 H.264, sans audio, filtre intégré aux images ; le bouton Arrêter finalise le fichier dans Movies/SkyVision.
- Compteur, zoom (si pris en charge), accès à la dernière vidéo de la session, mémorisation des réglages et intensité.
- Vidéo expérimentale à la résolution de l'aperçu (environ 640 × 480), cadence variable, jusqu'à environ 15 images/s. Le filtre peut être changé pendant la capture.
- Enregistrement arrêté si l'application quitte le premier plan. Pas d'enregistrement vidéo original simultané ; sélectionner Original pour filmer sans filtre.

## Préréglage vidéo
Exposition +80 ; Brillance −100 ; Tons clairs −100 ; Ombres +100 ; Contraste +100 ; Luminosité −100 ; Point noir +100 ; Saturation +100 ; Éclat +100 ; Température +100 ; Teinte +100 ; Netteté +100 ; Définition +100 ; Réduction du bruit 0 ; Vignette 0.

Plusieurs curseurs de la vidéo étaient partiellement masqués. Le traitement Java est une interprétation indépendante, pas l'algorithme Apple. Les couleurs, le bruit et les contours peuvent différer ; ces artefacts ne prouvent pas l'existence de structures dans le ciel. Les réglages sont appliqués numériquement et non aux paramètres physiques du capteur.

## Installation Android
Dans Releases, choisir SkyVision-1.6.0-test.apk, ouvrir le fichier sur le téléphone et autoriser temporairement l'installation depuis cette source si Android le demande. Le workflow compile et vérifie la signature avant publication. Le fichier est une version de test signée avec la clé debug du runner. Une compilation ultérieure peut utiliser une autre clé : conserver les captures et désinstaller l'ancienne version si Android refuse la mise à jour.

## Compilation locale
JDK 17, SDK Android 35, Build Tools 35.0.0, Gradle 8.9. Dans Android Studio ouvrir le projet, ou lancer gradle :app:assembleDebug. Tests Java : bash test-filter.sh.

## Limites
Prototype non testé sur téléphone à ce stade. Aperçu via l'API Camera historique, traitement CPU d'environ 10 images/s au maximum. Capture traitée limitée à environ 12 MP. Pas de RAW, de microphone ni de choix d'objectif. Le fonctionnement vidéo dépend du codec AVC du téléphone et reste à tester. Ne jamais viser directement le Soleil avec la caméra.
