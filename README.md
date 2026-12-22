# Cadran

Écran d'ambiance paysage pour un téléphone Android recyclé : horloge sur un fond de ciel
météo, animal de compagnie tactile (chat ou chien), et ce que le navigateur ne sait pas faire.

## Ce que fait l'app

- **Format « Ciel »** (choisi par Fabrice le 22/12/2026) : heure, date, temps qu'il fait
  (« Il pleut » / « Pluie dans N min » / « Temps sec »), température, pluie animée, animal
  avec parapluie quand la pluie approche. Météo : Open-Meteo (gratuit, sans clé).
- **Animal** : chat par défaut, **appui long** sur la tête = chien (mémorisé). Humeurs :
  dort (nuit < 15 lx ou téléphone de Fabrice absent du réseau), réveillé, caressé (yeux
  fermés, joues roses, cœurs, vibration 12 ms).
- **Mode concentration** : double tap n'importe où = il ne reste que la grande horloge sur
  le fond de ciel et la pluie. Double tap à nouveau pour sortir.
- **Capteur de lumière** : la page passe en thème nuit sous 15 lx, l'animal dort.
- **Luminosité** : 80 % en usage, **tamisée à 5 % après 45 s sans contact**, **réveillée à
  100 % pendant 10 s à chaque notification** (NotificationListenerService, avec bannière
  titre + texte), puis retour au tamisé. Un doigt sur l'écran rallume à 80 %.
- **Présence** : `GET http://192.168.0.191:666/presence` toutes les 15 s (même origine que
  le hub ARGOS) ; si l'adresse répond `{"present":true|false}`, la pastille suit. En cas
  d'échec, la dernière valeur connue est conservée (défaut : présent).
- **Auto-update GitHub** : release roulante `latest` + `version.json`, contrôle au lancement
  puis toutes les 30 min (plancher 1 h), pré-téléchargement Wi-Fi, pastille « Installer la
  mise à jour » en bas à droite.

## Pourquoi une app compagnon

Chrome Android n'expose ni le capteur de lumière, ni la luminosité de la fenêtre, ni les
notifications. L'app est une `ComponentActivity` avec une `WebView` plein écran (page
`assets/cadran.html`, cadre 844 × 390 mis à l'échelle), qui pousse l'état au JS via
`window.Cadran.setState(...)` / `Cadran.notify(titre, texte)`.

## Stack

| Élément | Valeur |
|---|---|
| Langage | Kotlin 2.0.21 |
| UI | WebView + une TextView (pastille de mise à jour) |
| minSdk / targetSdk | 26 / 35 |
| Dépendances réseau | OkHttp (updater) + HttpURLConnection (présence) |
| Package | `com.trucdecomptable.cadran` |

## Build local

```bash
python3 tools/build_asset.py          # regénère app/src/main/assets/cadran.html (polices incluses)
export ANDROID_HOME=/opt/android-sdk
set -a && . /root/.secrets/keystores-android/cadran-keystore.env && set +a
export CADRAN_KEYSTORE_PASSWORD="$STORE_PASSWORD" CADRAN_KEY_PASSWORD="${KEY_PASSWORD:-$STORE_PASSWORD}" CADRAN_KEY_ALIAS="$KEY_ALIAS"
./gradlew testDebugUnitTest assembleRelease --no-daemon
```

Le keystore vit sous `/root/.secrets/keystores-android/cadran-release.keystore` (alias
`cadran`), les mêmes 4 valeurs sont poussées en secrets GitHub (`CADRAN_*`).

## Structure

```
app/src/main/assets/cadran.html        ← page finale (générée par tools/build_asset.py)
app/src/main/java/.../MainActivity.kt  ← WebView, capteur, luminosité, présence, updater
app/src/main/java/.../NotificationSvc.kt
app/src/main/java/.../update/          ← updater repris de notes-de-frais
tools/cadran.html.template             ← source de la page
tools/build_asset.py
```
