# Guide 21 — Déploiement et build

## Prérequis

- JDK 17
- Android SDK 35, NDK 26.1.10909125, CMake 3.22.1
- Gradle wrapper fourni (`./gradlew`)

## Commandes

```bash
# Débogage + tests unitaires
./gradlew assembleDebug testDebugUnitTest

# Version release (APK + AAB)
./gradlew assembleRelease bundleRelease

# Empreintes SHA-256 des fichiers produits
sha256sum app/build/outputs/apk/debug/app-debug.apk
sha256sum app/build/outputs/apk/release/app-release-unsigned.apk
sha256sum app/build/outputs/bundle/release/app-release.aab
```

## Signature de la release

Sans clé, l'APK release s'appelle `app-release-unsigned.apk` (non signé). Pour signer :

1. Crée un keystore avec `keytool` (garde-le hors du dépôt).
2. Crée un fichier `keystore.properties` à la racine (non versionné, ignoré par `.gitignore`) :

   ```
   storeFile=chemin/vers/orhun-release.jks
   storePassword=...
   keyAlias=orhun
   keyPassword=...
   ```

   Ou utilise les variables d'environnement `ORHUN_KEYSTORE`, `ORHUN_KEYSTORE_PASSWORD`, `ORHUN_KEY_ALIAS`, `ORHUN_KEY_PASSWORD` (par exemple dans les secrets GitHub).
3. Relance `./gradlew assembleRelease bundleRelease` : l'APK et l'AAB sont signés.

L'obfuscation et la réduction R8 sont activées en release (`app/proguard-rules.pro`).

## Intégration continue

`.github/workflows/android.yml` construit l'APK debug, lance les tests unitaires, puis construit l'APK release et l'AAB.

## F-Droid

- Métadonnées : `metadata/com.harputoglu.orhun.yml` (renseigne le tag de version).
- Fastlane : `fastlane/metadata/android/{en-US,fr-FR,tr-TR}/`.
- Aucune dépendance propriétaire. Les bibliothèques natives llama.cpp précompilées (`app/src/main/jniLibs/`) doivent être reconstruites depuis les sources par le serveur de build F-Droid.
- Build reproductible : versions épinglées, mais non vérifié.

## Limites

- Le build release n'a pas été testé sur un appareil.
- Le hash SHA-256 doit être calculé après chaque build et publié avec la release GitHub.
