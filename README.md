# Toilettes Paris — application Android (APK : 573 Kio) — attention, c'est full vibe codé.

Application Android toute simple qui montre les sanisettes de Paris intra-muros

```
APK final : dist/toilettes-paris.apk   (586 628 octets ≈ 573 Kio)
├── classes.dex .............. 8 176 octets (une seule Activity + son pont GPS !)
├── AndroidManifest.xml ...... 3 144 octets
├── resources.arsc + icônes .. ~10 Ko
└── assets/www/index.html .... 2 036 292 octets → 557 974 octets compressés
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

## Fond de carte OpenStreetMap

Le fond est un **SVG vectoriel local allégé généré depuis OpenStreetMap** :
5 781 bâtiments importants, 19 606 tronçons de rues, 6 027 espaces verts,
511 étendues d’eau et 500 étiquettes. L’extrait **PBF** est lu directement avec
Pyosmium, qui assemble les relations multipolygon ; aucun shapefile intermédiaire
n’est utilisé. Le rail, les chemins piétons et cycles, les escaliers, les routes
de service et le bâti ordinaire sont exclus. Les bâtiments importants sont
visibles dès la vue générale et les rues résidentielles apparaissent au zoom.
Un test automatique détecte les segments artificiels dans les plans d’eau.
Il n’utilise ni tuiles raster ni service de carte en ligne.

La mention **© OpenStreetMap contributors** est visible sur la carte et dans le
pied de page (licence ODbL, <https://www.openstreetmap.org/copyright>). Les
toilettes, filtres, marqueurs et le GPS conservent la projection Mercator et les
limites des arrondissements de la Ville de Paris.

Pour mettre à jour le fond, reconstruire d’abord la version web dans
`../toilettes-paris` (voir son README : `refresh_osm.py`, `build_map.py`, puis
`build_standalone.py`), puis relancer `./build.sh` ici. Le bouton « ACTUALISER »
de l’app ne met à jour que les toilettes, jamais le fond OSM.

## Ergonomie mobile

C'est tout simple, mais je n'ai pas vraiment fait attention à la lisibilité pour les daltoniens.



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
  uniquement) ; l'essentiel du poids reste l'app web (compressée ~×3,6
  dans le zip de l'APK).

## Notes et limites (honnêteté)

- **Vérifications effectuées** (statiques) : `aapt2 dump badging` (package,
  label, icônes, activity launchable, min/target SDK), `apksigner verify`
  (v1+v2+v3), `zipalign -c`, contenu du DEX (`apkanalyzer` : bien
  `fr.toilettesparis.MainActivity`), checksum SHA-256 de l'asset web identique
  à la source et à celui empaqueté dans l'APK.
- **Non testé à l'exécution** : aucun émulateur/appareil dans cet
  environnement. À valider sur un vrai téléphone (`adb install` puis
  lancer) — notamment le bouton « ↻ ACTUALISER » depuis une page
  `file:///android_asset/` (les flags `setAllowUniversalAccessFromFileURLs`
  sont activés exprès pour ça ; c'est une relaxation de sécurité acceptable
  car le contenu embarqué est local et de confiance), et le bouton
  « ◎ ME LOCALISER » (chaîne complète permission système → GPS → pont JS →
  marqueur). Côté web, **151 vérifications Playwright passent** (positions
  mockées, clics réels, rotation, mode hors ligne) ; seule la partie native
  (permission, `LocationManager`) reste à valider sur appareil.
- **Pont JavaScript** `addJavascriptInterface(new GeoBridge(),
  "AndroidLocation")` : exposer une interface Java à une page est sensible
  (CVE-2012-6636 sur les vieux Android). Ici le risque est maîtrisé :
  minSdk 23 (les versions affectées < 4.2 sont exclues), `@JavascriptInterface`
  explicite sur la seule méthode `locate()`, et la page chargée est
  exclusivement le contenu embarqué local (le `WebViewClient` garde toute
  navigation dans la WebView, aucune URL externe n'est chargée).
- `onBackPressed()` est déprécié sur API 33+ (back prédictif) mais reste
  fonctionnel ; à migrer vers `OnBackInvokedDispatcher` si besoin.
- Pour alléger **encore** : l'asset web domine (~558 Ko compressés). Ajuster
  `MAX_LABELS`, les seuils `BUILDING_*` / `GREEN_*` et les tolérances de
  simplification dans `scripts/build_osm_map.py`, puis relancer la génération
  web et `./build.sh`.
