# Toilettes Paris — application Android (APK léger : 665 Ko)

Application Android **native minimale** qui embarque l'application web
« Toilettes publiques de Paris » (dossier voisin `../toilettes-paris`) dans
une WebView. **Aucun framework** : pas de Gradle, pas d'AndroidX, pas de
Kotlin — une seule `Activity` plateforme Java + une WebView.

```
APK final : dist/toilettes-paris.apk   (680 836 octets ≈ 665 Ko)
├── classes.dex .............. 8,0 Ko   (une seule Activity + son pont GPS !)
├── AndroidManifest.xml ...... 3,1 Ko
├── resources.arsc + icônes .. ~10 Ko
└── assets/www/index.html .... 2,9 Mo → ~640 Ko compressé dans l'APK
```

## Installer sur un téléphone

```bash
adb install -r dist/toilettes-paris.apk
```

Ou copier l'APK sur le téléphone et l'ouvrir (autoriser « sources
inconnues »). L'app fonctionne **hors-ligne** dès l'installation. Deux
permissions, toutes deux utilisées uniquement à la demande :
- `INTERNET` : uniquement pour le bouton « ↻ ACTUALISER » (opendata.paris.fr) ;
- `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` : uniquement pour le
  bouton « ◎ ME LOCALISER », demandée à l'utilisateur au premier clic
  (jamais au démarrage). Déclarées **optionnelles** (`uses-feature
  required="false"`) : l'app reste installable sur un appareil sans GPS.

Compatible Android 6 (API 23) → Android 15. Signé avec un keystore debug
local (schémas v1 + v2 + v3 vérifiés) — pour une publication Play Store,
générer une clé de release et modifier `build.sh` en conséquence.

## Ergonomie mobile (spécifique à l'app Android)

L'app est détectée côté page via le pont `AndroidLocation` (classe
`app-android` sur le `<body>`) : les améliorations ci-dessous ne
s'appliquent **qu'à l'application Android**, la version web est inchangée.

- **Bandeau défilant supprimé** : le bandeau noir « ★ OPEN DATA… » en haut
  de page est retiré dans l'app (il est conservé sur le web), ce qui
  libère de la place et fait remonter la carte.
- **« ☰ RÉSULTATS » : la liste en un tap** : bouton dans la barre
d'outils (toujours visible) avec **pastille du nombre de résultats**,
  synchronisée avec les filtres. La section résultats s'ouvre en
  **panneau glissant plein écran** par le bas (fond assombri, fermeture
  par le fond ou le bouton, défilement de page bloqué). Un **tap sur un
  résultat** referme la liste, **recentre la carte** sur la toilette et
  affiche sa **fiche juste sous la carte**.
- **Filtres jamais perdus en scrollant** : bouton **« ⚙ FILTRES »** dans la
  barre d'outils de la carte (toujours visible, la carte étant collante en
  haut) qui ouvre les filtres en panneau glissant par le bas, avec fond
  assombri et pastille orange indiquant le nombre de filtres actifs.
  Fermeture par ×, par le fond ou par le bouton ; le défilement de la page
  est bloqué pendant l'ouverture.
- **« ◎ ME LOCALISER » (GPS)** : le bouton de la barre d'outils appelle le
  pont Java `AndroidLocation.locate()` (`addJavascriptInterface`). Le code
  natif demande la permission POSITION au premier clic, réutilise une
  position en cache de moins de 2 min sinon interroge GPS + réseau avec un
  timeout de 20 s, puis transmet les coordonnées à la page via
  `window.setUserPosition(lat, lon)` (`evaluateJavascript`). La page
  projette le point (Mercator, mêmes paramètres que le build), teste son
  appartenance à Paris par lancer de rayon sur les polygones des
  arrondissements embarqués, puis : dans Paris → marqueur orange « VOUS »
  + recentrage de la carte ; hors Paris → message « HORS DE PARIS · à
  environ X km du centre de Paris » (Lyon, Saint-Denis, banlieue…).
  Erreurs gérées : permission refusée, GPS/localisation éteinte, timeout,
  coordonnées invalides. Hors Android (version web), le bouton se replie
  sur `navigator.geolocation`.
- **Zoom/dézoom à deux doigts** (pinch) et déplacement à deux doigts sur
  la carte, en plus des boutons +/− et du glisser à un doigt. Le point de
  la carte situé sous les doigts reste fixe pendant le pinch.
- **Carte plus grande** : la vue d'accueil remplit la largeur de l'écran
  (mode « cover », ~1,75× plus grande), les marqueurs sont dimensionnés en
  pixels écran avec croissance au zoom (9 → 18 px) pour rester lisibles,
  et la carte reste collée en haut pendant le défilement de la liste.
- **Bouton AGRANDIR / RÉDUIRE** : passe la carte en plein écran (toute la
  hauteur de l'écran) et restaure la vue précédente à la sortie.
- Côté WebView (`MainActivity.java`) : `setUseWideViewPort(true)` +
  `setLoadWithOverviewMode(true)` pour un rendu à l'échelle du téléphone,
  et les flags `setAllowUniversalAccessFromFileURLs` pour le bouton
  « ↻ ACTUALISER ».

## Builder

Depuis GitHub :

```bash
git clone https://github.com/Maxhour/toilettes-paris-android.git
cd toilettes-paris-android
./build.sh
```

Pour une copie locale existante, lancez simplement `./build.sh`.

Le SDK Android, `ecj.jar` et le keystore debug sont des fichiers locaux non
versionnés. S'ils sont absents, installez le SDK et `ecj.jar` avec les
commandes de la section « Outils » ci-dessous ; le keystore debug est généré
au premier build. L'asset web autonome est déjà inclus dans le dépôt : le
dossier voisin `../toilettes-paris` n'est nécessaire que pour le
resynchroniser après une modification de la version web.

Le script :
1. copie `../toilettes-paris/dist/toilettes-paris.html` dans
   `app/src/main/assets/www/index.html` (l'app web est donc resynchronisée
   à chaque build — régénérer côté web avec `python3 scripts/build_standalone.py`
   puis relancer `./build.sh`) ;
2. `aapt2` : manifest + ressources + assets → APK non signé ;
3. `ecj` : compile `MainActivity.java` (cible Java 8, simple JRE suffit) ;
4. `d8` : classes → `classes.dex` ;
5. `zipalign` puis `apksigner` (keystore debug généré dans `tools/`) .

### Outils locaux (non versionnés, ~450 Mo)

| Outil | Rôle | Installation |
|---|---|---|
| `tools/android-sdk/` | SDK Android | `cmdline-tools` + `sdkmanager "platforms;android-35" "build-tools;35.0.0"` |
| `tools/ecj.jar` | compilateur Java (remplace javac/JDK) | jar Maven Central `org.eclipse.jdt:ecj:3.37.0` |

Pour réinstaller from scratch :

```bash
cd tools
curl -LO https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip
mkdir -p android-sdk/cmdline-tools && unzip -q commandlinetools-linux-11076708_latest.zip -d android-sdk/cmdline-tools
mv android-sdk/cmdline-tools/cmdline-tools android-sdk/cmdline-tools/latest
yes | android-sdk/cmdline-tools/latest/bin/sdkmanager --sdk_root=android-sdk --licenses
android-sdk/cmdline-tools/latest/bin/sdkmanager --sdk_root=android-sdk "platforms;android-35" "build-tools;35.0.0"
curl -LO https://repo1.maven.org/maven2/org/eclipse/jdt/ecj/3.37.0/ecj-3.37.0.jar && mv ecj-3.37.0.jar ecj.jar
```

## Structure du projet

```
toilettes-paris-android/
├── .gitignore                      exclusions Git (SDK, outils locaux, build, keystore)
├── build.sh                        build APK manuel (aapt2 → ecj → d8 → apksigner)
├── app/src/main/
│   ├── AndroidManifest.xml         package fr.toilettesparis, minSdk 23, targetSdk 34
│   ├── java/fr/toilettesparis/MainActivity.java   (~256 lignes, zéro dépendance : WebView + pont GPS)
│   ├── res/mipmap-*/ic_launcher.png  icône brutaliste (5 densités)
│   └── assets/www/index.html       l'app web autonome (copiée par build.sh)
├── dist/toilettes-paris.apk        APK signé prêt à installer
└── tools/                          outils locaux non versionnés (SDK, ecj, keystore)
```

## Choix techniques pour la légèreté

- **`android.app.Activity` plateforme** au lieu d'`AppCompatActivity` :
  zéro bibliothèque AndroidX (qui ajoute ~1 Mo à elle seule).
- **Java** au lieu de Kotlin : pas de stdlib Kotlin dans le DEX.
- **Pas de Gradle** : build manuel en 5 commandes, reproductible.
- **Thème plateforme** `Theme.Material.Light.NoActionBar` : aucune ressource
  de style embarquée.
- **App web en un seul fichier** (`dist/toilettes-paris.html`) : pas de
  fetch file:// au chargement, un seul asset à embarquer.
- **`targetSdk 34`** : pas d'edge-to-edge forcé (Android 15), donc zéro code
  de gestion des insets.
- Le DEX ne fait que **8 Ko** (WebView + pont GPS, APIs plateforme
  uniquement) ; l'essentiel du poids reste l'app web (compressée ~×4,5
  dans le zip de l'APK).

## Notes et limites (honnêteté)

- **Vérifications effectuées** (statiques) : `aapt2 dump badging` (package,
  label, icônes, activity launchable, min/target SDK), `apksigner verify`
  (v1+v2+v3), `zipalign -c`, contenu du DEX (`apkanalyzer` : bien
  `fr.toilettesparis.MainActivity`), checksum MD5 de l'asset web identique
  à la source.
- **Non testé à l'exécution** : aucun émulateur/appareil dans cet
  environnement. À valider sur un vrai téléphone (`adb install` puis
  lancer) — notamment le bouton « ↻ ACTUALISER » depuis une page
  `file:///android_asset/` (les flags `setAllowUniversalAccessFromFileURLs`
  sont activés exprès pour ça ; c'est une relaxation de sécurité acceptable
  car le contenu embarqué est local et de confiance), et le bouton
  « ◎ ME LOCALISER » (chaîne complète permission système → GPS → pont JS →
  marqueur). Côté web, la logique de localisation est testée (95 checks
  Playwright, position mockée) ; seule la partie native (permission,
  `LocationManager`) reste à valider sur appareil.
- **Pont JavaScript** `addJavascriptInterface(new GeoBridge(),
  "AndroidLocation")` : exposer une interface Java à une page est sensible
  (CVE-2012-6636 sur les vieux Android). Ici le risque est maîtrisé :
  minSdk 23 (les versions affectées < 4.2 sont exclues), `@JavascriptInterface`
  explicite sur la seule méthode `locate()`, et la page chargée est
  exclusivement le contenu embarqué local (le `WebViewClient` garde toute
  navigation dans la WebView, aucune URL externe n'est chargée).
- `onBackPressed()` est déprécié sur API 33+ (back prédictif) mais reste
  fonctionnel ; à migrer vers `OnBackInvokedDispatcher` si besoin.
- Pour alléger **encore** : l'asset web domine (~640 Ko compressés).
  Régénérer une variante « lite » côté web (moins d'étiquettes de rues,
  simplification plus agressive dans `scripts/build_map.py`) puis relancer
  `./build.sh`.
