# Manga Reminder

Application Android pour se souvenir des tomes de manga qu'on possède déjà.

## Fonctionnalités

- Barre de navigation en bas : Accueil (la collection), Sorties (prochaines sorties des séries surveillées) et
  Options (scans, liste à acheter, statistiques, sauvegardes, clé d'API, apparence, mise à jour, avec la version installée).
- Liste des séries avec recherche (loupe en haut), nombre de tomes possédés et tomes manquants.
- Filtres de la liste (toutes, incomplètes, complètes, surveillées, nouveautés, prêtées) et tri (titre, ajout
  récent, tomes manquants), mémorisés entre deux ouvertures.
- Accueil : chaque série est une étagère, avec une tranche par tome possédé et un emplacement pâle par
  tome manquant (plusieurs rangées pour les longues séries).
- Fiche d'une série : les tomes rangés sur des planches, un appui coche ou décoche un tome.
- Ajout rapide de plusieurs tomes : `1-12, 15, 17`.
- Appui long sur un tome possédé : « Lu » et « Prêté à… » (nom, date). Petites icônes dans la grille,
  résumé « Lus » / « Prêtés » sur la fiche et la carte, filtre « Prêtés » dans la liste. Décocher un tome
  efface son statut. Champs facultatifs `read` et `loans` dans `series.json` (donc dans l'export).
- « Nouvelle série » : scanner un tome (la série est reconnue ou créée à partir du livre) ou saisir la série
  à la main.
- Scanner un tome (Options ou « Nouvelle série ») : le scanner de code-barres de Google (services Play, sans permission caméra
  dans l'app) lit l'ISBN, l'app le cherche sur Google Books et répond « tu l'as » / « tu ne l'as pas »
  (avec « Je l'ai acheté »), ou propose de créer la série. L'ISBN est cherché en même temps sur Google Books
  et dans le catalogue de la BnF (`catalogue.bnf.fr`, sans clé ni quota), dont les titres « Série. 11 » donnent
  la série même quand Google Books n'a que le titre du tome (« L'insectomonstre », tome 11 de One-Punch Man).
  Le premier qui rattache le livre à une série de la collection l'emporte ; sinon les noms proposés par chacun
  sont affichés au choix, et le nom reste modifiable (le tome rejoint la série de ce nom si elle existe).
  Saisie de l'ISBN au clavier si le scanner est fermé ou indisponible. Le module ML Kit du scanner inclut les statistiques d'utilisation anonymes de Google.
- Scanner plusieurs tomes (Options) : le scanner se rouvre après chaque code-barres, les tomes absents de la
  collection sont cochés d'eux-mêmes. À la fermeture du scanner, un récapitulatif liste les tomes ajoutés,
  déjà possédés et non reconnus (livres d'une série absente de la collection : aucune série n'est créée), avec
  « Tout annuler » pour retirer les tomes ajoutés.
- Scanner un tome depuis la fiche d'une série (icône code-barres) : le livre n'est rapproché que de cette
  série. Un tome absent est coché avec « Je l'ai acheté », et la couverture du livre (Google Books) est
  proposée : case cochée d'office si la série n'a pas de couverture choisie, décochée sinon (une couverture
  choisie n'est jamais remplacée sans le demander). Un livre qui ne semble pas être de cette série n'est
  ajouté qu'après confirmation (« L'ajouter comme tome n »).
- Liste d'envies : cocher « Envie » en ajoutant une série qu'on veut commencer. Elle n'apparaît que sous le filtre
  « Envies », hors des statistiques et de la liste à acheter, et entre dans la collection dès le premier tome
  coché. Champ facultatif `wish` dans `series.json` (donc dans l'export).
- Prix : un prix par tome pour la série (modifier la série), modifiable pour un tome (appui long sur un tome
  possédé). La liste « À acheter » affiche son total, les statistiques la valeur de la collection et la dépense
  des derniers mois (mois noté quand un tome est coché dans l'app). Seuls les prix connus comptent. Champs
  facultatifs `price`, `prices` et `bought` dans `series.json`, bornés à l'import (0 à 1 000 €).
- En magasin : chercher « one piece 45 » (ou `t45`, `tome 45`, `#45`) répond directement en haut de la liste
  « tu l'as » ou « tu ne l'as pas », avec un bouton « Je l'ai acheté » qui coche le tome.
- Nombre total de tomes optionnel (série en cours) : la case « + » marque le tome suivant.
- Données stockées sur le téléphone (`series.json`), incluses dans la sauvegarde Android (Google et
  transfert vers un nouveau téléphone). Seule la collection est sauvegardée : pas les fichiers
  temporaires, ni le cache des sorties (`releases.json`, reconstruit), ni un `series.json.corrupt` mis de
  côté. Règles : `res/xml/data_extraction_rules.xml` (Android 12+) et `res/xml/backup_rules.xml` (8 à 11).
- Import d'une sauvegarde au choix : « Fusionner » (rapproche les séries par titre, ajoute les tomes et les
  séries qui manquent, ne retire rien ; résumé avant de confirmer) ou « Remplacer » toute la collection.
- Export / import de la collection dans un fichier JSON (Options). Après un import ou la suppression d'une série,
  un message « Annuler » permet de revenir en arrière pendant une dizaine de secondes.
- Sauvegarde automatique (Options) : on choisit une fois un dossier (téléphone, Google Drive…) et
  l'app y écrit la collection une trentaine de secondes après chaque modification. Un fichier par jour
  (`manga-reminder-AAAA-MM-JJ.json`, même format que l'export), les 7 derniers sont gardés ; aucun autre
  fichier du dossier n'est touché. Une collection vide ou illisible n'est jamais sauvegardée, pour ne pas
  écraser de bonnes versions. Restauration : « Importer une sauvegarde ».
- Surveillance des sorties : la cloche 🔔 d'une série lance la recherche des nouveaux tomes
  (Google Books), deux fois par jour en arrière-plan, avec une notification quand un tome plus récent
  que le dernier possédé (ou que le total indiqué) apparaît. « Vérifier les sorties » (Options) force
  une recherche. Le jour de la sortie d'un tome daté qu'on n'a pas encore (ou dans les 7 jours si le
  téléphone était hors ligne), une seconde notification rappelle qu'il est disponible, une seule fois.
  Les notifications et les lignes de sortie de la fiche ont un bouton « Je l'ai », qui coche le tome.

  À l'ajout d'une série, « Rechercher sur Google Books » propose les séries trouvées pour le titre saisi :
  en choisir une remplit le titre, la couverture et le nombre de tomes parus (modifiables). La saisie libre
  reste possible, y compris hors connexion.
  Chaque série fait deux recherches (par titre, puis libre) ; seuls les livres en français sont gardés,
  et un « s » d'écart est toléré dans un titre d'au moins trois mots.
  Un livre n'est compté comme un tome de la série que si son titre commence par le titre de la série, suivi
  seulement de mots neutres (« édition originale », « tome »…) avant le numéro : les séries dérivées
  (« Dragon Ball Super », « Boruto - Naruto Next Generations ») et les éditions à numérotation différente
  (perfect, double…) sont écartées. Nommer la série comme sur la couverture.

  Sans clé, l'API Google Books est appelée anonymement : son quota est partagé entre toutes les applis
  qui l'appellent ainsi, une recherche peut échouer (429) et sera retentée plus tard.

  Clé d'API personnelle (Options > « Clé d'API Google Books ») : chacun crée sa propre clé gratuite
  (console Google Cloud > activer « Books API » > Identifiants > Créer une clé API, à restreindre à
  la Books API) et la colle dans l'app, qui l'ajoute à toutes les requêtes Google Books (sorties,
  couvertures, ISBN). Aucune clé n'est livrée avec l'app : le dépôt et l'APK sont publics. La clé est
  chiffrée par une clé du Keystore Android, dans des préférences privées ; la sauvegarde Android ne
  garde que `series.json`, la clé n'est donc ni sauvegardée, ni exportée, ni transférée. Elle n'est
  jamais réaffichée en entier (seulement ses 4 derniers caractères). « Tester » vérifie une clé avant
  ou après l'enregistrement ; le message « quota épuisé » d'une fiche mène à ce réglage.
- Couvertures : la fiche d'une série propose « Choisir la couverture » parmi celles trouvées sur Google
  Books et [Open Library](https://openlibrary.org) (une recherche sur chacun, seulement à la demande). Le titre
  cherché peut être corrigé sans renommer la série (titre original, anglais…). Sans choix, une série surveillée
  prend la couverture du plus petit tome trouvé. Miniatures en HTTPS depuis les serveurs d'images de Google Books
  et d'Open Library (archive.org) uniquement, 500 Ko au plus, gardées dans le cache de l'app (hors sauvegarde).
  La couverture choisie est enregistrée dans `series.json` (champ `cover`, facultatif) et donc dans l'export.
  AniList, Kitsu et MangaDex ne sont pas utilisés : leurs conditions ne le permettent pas à cette app.
- Couverture en photo : « Prendre une photo » ou « Galerie », pour les titres introuvables. L'image est réduite
  (800 px) et copiée dans les fichiers de l'app (`photos/`), sans permission demandée. Elle est incluse dans la
  sauvegarde Android, mais **pas dans l'export JSON**, qui n'en garde que la référence : importé sur un autre
  téléphone, il laisse un cadre vide à la place de la photo. Une photo inutilisée est supprimée après 30 jours.
- Liste « À acheter » (Options) : tomes manquants et nouveaux tomes trouvés par la surveillance (parus ou à
  paraître), toutes séries confondues, avec un bouton Partager (texte simple, ex. « One Piece : 45, 47-48 »).
- « Acheter… » (liste « À acheter » et fiche d'une série) : pour chaque tome à acheter, un bouton ouvre une
  recherche chez le revendeur par défaut, un menu « Chercher chez… » chez les autres (Amazon.fr, Fnac,
  Cdiscount, Cultura, Leslibraires.fr, Place des Libraires, Momox). Recherche par ISBN quand la surveillance
  l'a trouvé, sinon par « titre tome n ». Liens neutres, sans affiliation : rien ne part avant le toucher.
  Revendeur par défaut et revendeurs du menu se règlent dans la fenêtre (bouton « Revendeurs »). Le choix
  « Papier / E-book », mémorisé, cherche l'e-book par titre au rayon numérique (Kindle, Kobo, Google Play
  Livres) ; l'ISBN gardé est toujours celui du livre papier.
- « Statistiques » (Options) : nombre de séries, de tomes possédés, de séries complètes, de tomes
  manquants, de séries surveillées, de tomes lus et prêtés, puis les séries les plus fournies et celles où il
  manque le plus de tomes (un appui ouvre la fiche).
- « Prochaines sorties » (onglet « Sorties ») : tomes à paraître de toutes les séries surveillées, le plus proche
  d'abord, puis ceux déjà parus mais pas encore achetés. Lit les résultats de la surveillance, sans requête ;
  un appui ouvre la fiche de la série.
- Widget d'écran d'accueil « Tomes à acheter » : nombre de tomes à acheter (manquants, plus les tomes
  déjà parus après le dernier connu des séries surveillées) et les 3 prochaines sorties. Mis à jour après
  chaque modification et chaque vérification des sorties ; un appui ouvre la liste « À acheter ».
- Widget « Prochaine sortie » : la prochaine sortie attendue parmi les séries surveillées (couverture si elle
  est déjà dans le cache de l'app, titre, tome, jours restants), lue dans le cache des sorties sans requête
  réseau. Sans sortie annoncée, il l'indique ; un appui ouvre « Prochaines sorties ».
- Apparence (Options) : neuf thèmes, choisis sur une vignette, qui colorent toute l'app, menu du bas compris
  (Classique, Manga, Sakura, Océan, Forêt, Néon, Papier, Terminal, Contraste élevé). Mode comme le téléphone /
  clair / sombre ; Néon et Terminal n'existent qu'en sombre, Papier qu'en clair. Pour le thème Classique : noir
  pur (OLED), couleurs du téléphone (Material You, Android 12+) ou couleur principale au choix. Taille des cases des tomes, fond d'écran tiré
  de la galerie (sélecteur de photos, sans permission), copié et réduit dans l'app, atténué par un filtre
  réglable, derrière toutes les pages. Réglages gardés sur le téléphone, hors collection et hors sauvegarde.
- Mise à jour (Options > « Rechercher une mise à jour ») : l'app lit la dernière release stable de GitHub
  et vérifie son `version.json` (tag, `versionCode` plus récent, APK présent, taille, SHA-256 identique à
  l'empreinte calculée par GitHub). Seuls les hôtes GitHub sont contactés, en HTTPS.
  « Mettre à jour » télécharge l'APK dans le cache et ne l'installe que si sa taille et son SHA-256 sont
  ceux annoncés, que c'est bien Manga Reminder, dans la version annoncée (jamais de retour en arrière), et
  signé avec la même clé que l'app installée. L'installation passe par l'installeur d'Android
  (`PackageInstaller`) : la première fois, Android fait autoriser l'app à installer des applications, puis
  chaque mise à jour est confirmée. Comme dans Ongaku, l'écran de confirmation d'Android est gardé et
  ouvert dès que l'app est à l'écran (Android refuse de l'ouvrir depuis l'arrière-plan), un résultat
  d'une autre session est ignoré et « Annuler » n'est pas une erreur. En secours, « Ouvrir dans le
  navigateur » télécharge l'APK par le navigateur ; l'empreinte SHA-256 attendue reste affichée.

  Vérification automatique une fois par semaine (réseau requis) : si une version plus récente existe, une
  notification (canal « Mises à jour de l'application », distinct des sorties) le signale, une seule fois
  par version ; un appui ouvre la fenêtre de mise à jour. Rien n'est téléchargé sans l'utilisateur.
  Désactivable dans la fenêtre de mise à jour (« Vérifier chaque semaine et me prévenir »).

## Vérifier un APK téléchargé

Les APK publiés ici ont le nom de paquet `com.mangareminder` et sont signés avec ce certificat (SHA-256) :

```
df049f29f919327d1bf1c863d8782d3125a2e546745369e198bea2f08d110d5c
```

Avec les build-tools du SDK Android :

```bash
apksigner verify --print-certs manga-reminder.apk
```

La ligne « certificate SHA-256 digest » doit donner exactement cette empreinte. C'est important pour une
**première installation** : Android n'a alors rien à comparer. Pour une mise à jour, l'installeur doit
proposer « Mettre à jour » ; s'il propose « Installer » alors que l'application est déjà là, c'est une autre
application : annuler. L'empreinte SHA-256 de `version.json` ne sert qu'à détecter un téléchargement abîmé.

## Licence

[MIT](LICENSE).

Les polices [Dela Gothic One](https://github.com/syakuzen/DelaGothic) (titres) et
[Zen Kaku Gothic New](https://github.com/googlefonts/zen-kakugothic) (texte) sont sous licence SIL Open Font
License 1.1. Leurs licences sont dans `app/src/main/assets/licenses`, donc aussi dans l'APK. Les fichiers de
`res/font` sont réduits aux caractères latins avec `pyftsubset` ; les autres écritures utilisent la police du
téléphone.

## Stack

Kotlin, Jetpack Compose (Material 3), minSdk 26 (Android 8.0), targetSdk 36 (Android 16), compilé avec
les API d'Android 17 (compileSdk 37.2, exigé par les bibliothèques AndroidX). Gradle 9, AGP 9 (qui
compile Kotlin lui-même). Toutes les versions sont dans `gradle/libs.versions.toml`.

## Compiler

Avec Android Studio : *File > Open* sur ce dossier, puis *Run*.

En ligne de commande (JDK 17+ et SDK Android requis, `local.properties` avec `sdk.dir=...`) :

```bash
./gradlew assembleDebug
```

L'APK est généré dans `app/build/outputs/apk/debug/app-debug.apk`.

### Version release signée

Créer un fichier `keystore.properties` à la racine (ignoré par git) :

```properties
storeFile=C:/chemin/vers/manga-reminder-release.jks
storePassword=...
keyAlias=manga-reminder
keyPassword=...
```

puis :

```bash
./gradlew assembleRelease
```

L'APK signé est dans `app/build/outputs/apk/release/app-release.apk`. Garder la clé `.jks` et son mot de passe
en lieu sûr : sans eux, impossible de publier une mise à jour installable par-dessus.

### Intégrité de Gradle et des dépendances

- `gradle-wrapper.properties` contient `distributionSha256Sum` (somme officielle publiée sur gradle.org) :
  une distribution Gradle modifiée est refusée. La CI valide aussi `gradle-wrapper.jar`
  (`gradle/actions/wrapper-validation`).
- `gradle/verification-metadata.xml` liste le SHA-256 de chaque dépendance : un artefact modifié fait
  échouer la compilation.

Après une mise à jour de dépendance ou de plugin, régénérer ce fichier :

```bash
./gradlew --write-verification-metadata sha256 spotlessCheck lintDebug testDebugUnitTest assembleDebug assembleDebugAndroidTest assembleRelease :app:cyclonedxDirectBom
```

`:app:cyclonedxDirectBom` (SBOM, lancé par la CI) lit des `.pom` que les autres tâches n'utilisent pas : sans
lui, leurs empreintes manquent et la CI échoue.

`aapt2` est un artefact propre à chaque système : Gradle n'enregistre que celui de la machine. Ajouter à
la main les variantes `-linux.jar` (utilisée par la CI) et `-osx.jar`, avec leur SHA-256, en vérifiant le
fichier téléchargé contre le `.sha1` publié sur `https://dl.google.com/dl/android/maven2/com/android/tools/build/aapt2/<version>/`.
Relire le diff du fichier : chaque nouvelle entrée doit correspondre à une dépendance attendue.

La CI part d'un cache Gradle vide et résout des fichiers de métadonnées (`.pom`, `.module` de BOM)
que la compilation locale ne télécharge pas. Pour les enregistrer d'un coup, régénérer avec un cache
vide (PowerShell) :

```powershell
$env:GRADLE_USER_HOME = "$env:TEMP\gradle-home-vierge"; .\gradlew.bat --no-daemon --write-verification-metadata sha256 spotlessCheck lintDebug testDebugUnitTest assembleDebug assembleDebugAndroidTest assembleRelease :app:cyclonedxDirectBom; Remove-Item Env:GRADLE_USER_HOME
```

S'il en manque encore, le log de la CI indique « Dependency verification failed » avec le nom des
fichiers, à ajouter après vérification contre le `.sha1` du dépôt Maven.

## Tests sur émulateur

Les tests unitaires (`app/src/test`) ne couvrent que la logique pure. Les tests de `app/src/androidTest`
lancent l'application sur un émulateur Android et la pilotent comme un utilisateur (Compose) : ajouter
une série, cocher des tomes, chercher, supprimer puis annuler, collection illisible, liste à acheter,
statistiques. Chaque test part d'une application neuve (orchestrateur AndroidX, données effacées).

L'application testée est `com.mangareminder.debug` (suffixe de la variante debug) : ce n'est pas celle du
téléphone. **Ne jamais lancer ces tests sur un téléphone réel** : Gradle désinstalle l'application testée
à la fin. `scripts/ui-tests.sh` ne vise qu'un émulateur, le démarre s'il n'y en a pas (puis l'arrête) et
lit le SDK dans `ANDROID_HOME` ou `local.properties`.

Créer l'émulateur une fois (image système Android 16 à installer avant avec `sdkmanager`, accélération
matérielle : WHPX ou Hyper-V sous Windows, KVM sous Linux) :

```bash
sdkmanager "system-images;android-36;google_apis;x86_64"
avdmanager create avd -n manga_reminder_test -k "system-images;android-36;google_apis;x86_64" -d pixel_7
```

Lancer les tests (environ 5 minutes, un peu plus si l'émulateur doit démarrer) :

```bash
scripts/ui-tests.sh
```

### Avant chaque commit

Un hook Git lance ces tests avant tout commit qui touche au code (`app/src`, les fichiers de
compilation) : s'ils échouent, le commit est arrêté, on corrige puis on recommence. À activer une fois
par clone :

```bash
git config core.hooksPath .githooks
```

Un commit de documentation ou de CI ne lance rien. Pour sauter les tests (à éviter) :
`SKIP_UI_TESTS=1 git commit ...` ou `git commit --no-verify`. Le hook teste le dossier de travail, pas
seulement ce qui est indexé. La CI ne lance pas d'émulateur : elle compile seulement les tests
(`assembleDebugAndroidTest`) pour qu'ils ne se périment pas.

Hors de ces tests : le scanner de codes-barres (services Play), les sélecteurs de fichiers et de dossier
(Drive) et le widget restent à essayer à la main sur le téléphone.

## Formatage du code

Le code Kotlin (scripts Gradle compris) est mis en forme par [ktlint](https://pinterest.github.io/ktlint/),
lancé par le plugin Spotless. Les règles sont dans `.editorconfig` (style Android Studio, 120 caractères).
La CI échoue sur un code mal formaté ; la première commande le vérifie, la seconde le corrige :

```bash
./gradlew spotlessCheck
./gradlew spotlessApply
```

Les erreurs que `spotlessApply` ne sait pas corriger (ligne trop longue, par exemple) sont à reprendre à la main.

## Compilation automatique (GitHub Actions)

Le workflow `.github/workflows/build-apk.yml` compile l'APK à chaque push, pull request ou lancement manuel
(onglet *Actions > Compilation APK > Run workflow*).

- **Tag `vX.Y`** : **version stable**, release `vX.Y` avec `manga-reminder-X.Y.apk` et `version.json`,
  marquée *Latest*. C'est elle que renvoie `GET /repos/mehdiAberkane/check-manga-android/releases/latest`.
- **Push sur `main`** : **build de développement**, pre-release `latest` (jamais marquée *Latest*), remplacée
  à chaque push, toujours au même lien :
  https://github.com/mehdiAberkane/check-manga-android/releases/download/latest/manga-reminder.apk
- **Pull request** et lancement manuel : tests et APK **debug** en artefact du run (onglet *Actions*),
  sans secret ni publication.

Les jobs :

- `build` (tous les événements) : tests, APK debug et APK release **non signé**, en lecture seule, sans
  aucun secret. Tout ce qui lance Gradle est là. C'est le check exigé par la protection de `main`.
- `sign` (push sur `main`) : aligne et signe cet APK avec `zipalign` et `apksigner`, sans Gradle ni cache,
  vérifie le certificat et la signature v2, et atteste sa provenance. Lui seul accède à la clé, via
  l'environnement `release`, réservé à `main`.
- `publish-latest` (après `sign`) : remplace la pre-release `latest`.
- `publish-stable` (tag `v*`) : sans validation manuelle (l'environnement `stable`, sans secret, n'accepte
  que les tags `v*`), vérifie que le commit est sur `main`, puis publie l'APK que `main` a déjà signé
  pour ce commit (artefact gardé 90 jours).

Les tags `v*` sont protégés par des rulesets : seul un administrateur les crée, personne ne les déplace
ni ne les supprime. Pour vérifier qu'un APK téléchargé sort bien de ce dépôt :

```bash
gh attestation verify manga-reminder.apk --repo mehdiAberkane/check-manga-android
```

Les actions sont épinglées sur un SHA de commit ; Dependabot (`.github/dependabot.yml`) propose leurs
mises à jour.

### Contrôles avant fusion et dépendances

`main` n'accepte une pull request que si les checks `build` (tests, lint, APK debug, APK release non
signé) et `analyze` (CodeQL) réussissent. Les bibliothèques de l'APK, lues dans le SBOM, sont envoyées au
graphe de dépendances de GitHub (`dependency-submission.yml`) : Dependabot alerte sur les versions
vulnérables, et `dependency-review.yml` les signale sur la pull request (check non exigé). Les outils de
compilation ne sont pas dans ce graphe.

### Analyse de code (CodeQL)

Le workflow `.github/workflows/codeql.yml` analyse le code Kotlin avec CodeQL (analyse statique, SAST) sur
chaque pull request, chaque push sur `main` et chaque lundi. Il compile l'APK debug pour que CodeQL observe
la compilation, sans secret ni publication. Les alertes sont dans l'onglet *Security > Code scanning* du
dépôt. Le check `analyze` est exigé par la protection de `main` : une analyse en échec bloque la fusion, mais
une alerte trouvée par une analyse réussie ne bloque pas, il faut la consulter.

Chaque release contient aussi son **SBOM** au format CycloneDX (`manga-reminder-X.Y.cdx.json`, ou
`manga-reminder.cdx.json` pour la pre-release `latest`) : la liste des bibliothèques embarquées dans l'APK et
leurs versions, générée par le plugin Gradle CycloneDX. Un outil comme OSV-Scanner ou Grype peut le comparer
aux failles connues sans recompiler :

```bash
grype sbom:manga-reminder-1.6.cdx.json
```

`version.json` décrit l'APK de la release :

```json
{ "versionCode": 5, "versionName": "1.4", "apk": "manga-reminder-1.4.apk", "sha256": "…", "commit": "…" }
```

### Publier une version stable

1. Dans `app/build.gradle.kts`, augmenter `versionCode` (entier, +1) et `versionName` (ex. `1.4`).
2. Faire fusionner ce changement dans `main`.
3. Créer et pousser le tag `v<versionName>` sur `main`.

PowerShell :

```powershell
git checkout main; git pull; git tag -a v1.4 -m "Manga Reminder 1.4"; if ($?) { git push origin v1.4 }
```

bash :

```bash
git checkout main && git pull && git tag -a v1.4 -m "Manga Reminder 1.4" && git push origin v1.4
```

Le workflow refuse de publier (et ne crée pas la release) si le tag ne vaut pas `v<versionName>`, ou si
`versionCode` n'est pas supérieur à celui de la version stable précédente.

### Signature

Les APK publiés (push sur `main`, tags `v*`) sont toujours des APK **release** signés avec la clé de l'app,
installables en mise à jour par-dessus la version du téléphone. Le workflow échoue si :

- les secrets de signature manquent (il ne publie jamais d'APK debug) ;
- l'APK est signé avec un autre certificat que celui attendu (`RELEASE_CERT_SHA256` dans le workflow).

Les pull requests et les lancements manuels produisent un APK **debug** (clé jetable, non installable
par-dessus), uniquement en artefact : ils n'ont jamais accès à la clé.

Secrets à créer dans l'environnement `release` (*Settings > Environments > release*), qui n'est
accessible qu'à `main` :

| Secret              | Valeur                                        |
|---------------------|-----------------------------------------------|
| `KEYSTORE_BASE64`   | le fichier `.jks` encodé : `base64 -w0 manga-reminder-release.jks` |
| `KEYSTORE_PASSWORD` | `storePassword`                               |
| `KEY_ALIAS`         | `keyAlias` (ex. `manga-reminder`)             |
| `KEY_PASSWORD`      | `keyPassword`                                 |
