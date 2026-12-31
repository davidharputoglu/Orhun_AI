<div align="center">
  <img src="logo_runes.png" alt="Logo Orhun AI" width="300">
  <h1>Orhun AI</h1>
  <p><strong>Votre assistant personnel libre, privé et hors ligne — téléphone, tablette et Android TV.</strong></p>

  [![Android CI](https://github.com/davidharputoglu/Orhun_AI/actions/workflows/android.yml/badge.svg)](https://github.com/davidharputoglu/Orhun_AI/actions/workflows/android.yml)
  [![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue.svg)](LICENSE)
  [![Version](https://img.shields.io/badge/version-0.2.8-green.svg)](https://github.com/davidharputoglu/Orhun_AI)
  [![Android](https://img.shields.io/badge/Android-11%2B-brightgreen.svg)](https://developer.android.com/about/versions/11)
  [![F-Droid ready](https://img.shields.io/badge/F--Droid-ready-brightgreen.svg)](metadata/com.harputoglu.orhun.yml)

  [🇫🇷 Français](#français) · [🇬🇧 English](#english) · [🇹🇷 Türkçe](#türkçe)
</div>

---

<a id="français"></a>

## 🇫🇷 Français

**Orhun AI** est une application Android libre (GPL-3.0) pensée pour fonctionner **hors ligne par défaut**. Elle réunit un assistant IA local, la reconnaissance vocale, un bloc-notes enrichi, la rédaction, les contacts, des outils et des automatisations. Sans publicité, sans traçage, sans Google Play Services et sans ML Kit : vos données restent sur votre appareil.

### ✨ Points forts

- **Hors ligne d'abord** : IA locale avec `llama.cpp` et modèles GGUF libres (Qwen2.5 0.5B/1.5B, Mistral 7B Instruct v0.3), voix hors ligne avec 29 modèles Vosk small, traduction locale.
- **Android TV dédiée** : écran d'accueil 10 pieds, navigation à la télécommande/D-pad, télécommande vocale, recommandations, minuterie de sommeil et overlay de notifications TV.
- **Bloc-notes enrichi** : pages illimitées, thème parchemin et runes Orkhon, gras/italique/souligné, 10 couleurs de texte, images, vocaux et musiques, dessin au doigt, historique des versions, corbeille de 30 jours, tags et épinglage.
- **Rédaction & export** : 13 formats — TXT, MD, HTML, CSV, JSON, RTF, DOCX, XLSX, PPTX, ODT, ODS, ODP et PDF. Les styles et les couleurs sont conservés. Le nom du fichier est modifiable dans la fenêtre d'export et chaque nouvel export remplace le fichier existant du même nom. Conversion en runes dans Écriture (remplacer ou insérer, retour exact au texte latin).
- **Vie privée** : profils séparés (dont Enfant et Invité), mode Incognito strict, base Room chiffrée en AES-256 avec SQLCipher et clé Android Keystore, PIN/empreinte, sauvegardes ZIP chiffrées.
- **Multi-appareils** : synchronisation locale par TCP/NSD avec jeton partagé et instantanés chiffrés AES-256-GCM.
- **Langues** : interface en 42 langues (FR/EN/TR intégrés + 39 packs hors ligne, dont 29 langues/dialectes turciques et le latin), catalogue en ligne des packs, 21 polices libres aux libellés localisés, recherche phonétique des contacts.
- **Outils** : automatisations simples et avancées, calculs et conversions, météo, actualités, recherche web, braille, code Morse, épellation en langue des signes (42 langues), envoi direct vers SMS, WhatsApp ou un numéro saisi, remplissage de formulaires (PDF/AcroForm, DOCX, ODT, TXT, HTML, Markdown), écriture manuscrite, clavier IA optionnel (thèmes clair/sombre/turquoise/vert/violet/haut contraste), widgets et raccourcis.
- **Robot de bureau** : avatar « runes tournantes », tailles prédéfinies et curseur de taille libre (36 à 160 dp), accrochage aux bords et opacité réglable.
- **Mises à jour** : vérification des versions sur GitHub Releases et mise à jour automatique optionnelle (silencieuse avec root, confirmation Android sinon).

### 🆕 Version 0.2.8 (versionCode 10)

- **Demandes libres** : l’assistant comprend et exécute les demandes comme « ouvre WhatsApp » ou « envoie un message à Maman » grâce à un planificateur d’actions (application, message, appel, recherche, lien, note, rappel, alarme, médias, thème, réglages), avec les contrôles de permission, incognito et profil enfant.
- **Reconnaissance vocale** : le modèle Vosk reste en mémoire, la capture démarre plus tôt, l’écoute continue après le premier morceau de phrase et s’arrête après 3 s de silence réel (25 s maximum). Les voix faibles sont mieux prises en compte.
- **Mot d’activation** : « Orhun, ouvre WhatsApp » garde la suite de la phrase et l’exécute directement. Le service n’utilise que le modèle de la langue choisie.
- **Moteur de secours et langues** : si Vosk ne reconnaît rien, Orhun essaie une fois le moteur Android. Les commandes vocales des Outils, des Notifications et de la TV utilisent la langue choisie.
- **Fiabilité** : le texte reconnu est transmis directement au service du robot, sans délai fixe ni perte.

#### Version 0.2.7 (versionCode 9)

- **Mes comptes** : nouvel écran dans Réglages et dans la carte IA en ligne. Enregistre plusieurs comptes et plusieurs clés API chez le même fournisseur, donne un nom à chaque compte, choisis le compte utilisé par défaut (ou Automatique), modifie ou supprime un compte. Les clés restent chiffrées sur le téléphone.
- **Connexion avec Google ou GitHub** : pour OpenRouter, un bouton « Se connecter avec Google ou GitHub » crée la clé API automatiquement, en plus de la saisie manuelle d’une clé.
- **Assistant et TV** : limite de 3 minutes pour le modèle local, repli automatique sur l’IA en ligne si elle est activée, bouton Arrêter et mêmes réglages que le robot. La TV applique aussi ces limites et le repli en ligne.
- **Choix de l’IA en ligne** : option « Utiliser l’IA en ligne d’abord » avant le modèle local, choix du modèle en ligne et liste des modèles Hugging Face avec leurs variantes en couleur.

#### Version 0.2.6 (versionCode 8)

- **Mot d'activation** : « Orhun » est reconnu même avec des mots coupés. Le mot d'activation est mis en pause pendant la saisie vocale. « Désactive-toi » coupe aussi le mot d'activation. Nouveau bouton « Masquer le robot » dans Paramètres.
- **Saisie vocale** : le délai de silence (2,5 s) et la durée maximale (20 s) s'appliquent aussi quand Vosk renvoie un résultat vide, pas seulement avec un texte partiel.
- **Rédaction avec l'IA** : la réponse s'affiche au fur et à mesure, avec un bouton Arrêter et une limite de 3 minutes pour le modèle local. Si l'IA en ligne est activée et autorisée, elle est utilisée en premier ; le modèle local reste en secours. La génération locale est annulée si la fenêtre se ferme.
- **Assistant** : l'IA en ligne est utilisée en premier quand elle est activée et autorisée, avec le modèle local en secours et une limite de 3 minutes. Arrêter et Échap coupent aussi une requête en ligne.
- **Robot** : bouton Arrêter, limite locale de 45 s (20 s si l'IA en ligne est disponible) et IA en ligne utilisée directement si le modèle local est lent sur un téléphone à RAM faible. La connexion en ligne est coupée à l'arrêt.
- **Modèles et RAM faible** : l'application conseille et choisit automatiquement Qwen2.5 0.5B sur un téléphone à RAM faible, avec un avertissement si Qwen2.5 1.5B est actif. Code couleur dans la liste : vert (bon), orange « Proche de la limite », rouge (trop gros ou non pris en charge).

#### Version 0.2.5 (versionCode 7)

- **Accessibilité** : outils Braille, code Morse et épellation (dactylologie) pour les 42 langues, dans les Outils, les Notes et Écriture. Envoi direct du résultat vers SMS, WhatsApp ou n'importe quel numéro saisi.
- **Runes dans Écriture** : boutons « Tout en runes / Revenir en latin » et « Contenu en runes / Contenu en latin », avec retour exact au texte latin. Le dialogue des runes propose « Remplacer » et « Insérer ».
- **Automatisations simples** : choisissez les jours, plusieurs heures, puis une action : envoyer un message (WhatsApp, SMS, Telegram…), ouvrir une application ou afficher une notification. Nouvelles condition « Jours et heures » et action « Envoyer un message » dans les scénarios avancés.
- **Messages programmés** : envoi automatique avec le service d'accessibilité Orhun et la permission de l'application, sinon notification avec le message prêt. Meilleure prise en charge des alarmes retardées par Android.
- **Robot** : nouveau préréglage « Très petit » et curseur de taille libre de 36 à 160 dp. Nouvel avatar « runes tournantes ». Textes du service et de la notification localisés.
- **Langues** : catalogue distant des packs (nom, taille), bouton « Vérifier les autres langues », index v2, barre de progression du téléchargement. Packs des 39 langues complétés (runes, Annuler/Rétablir, accessibilité, automatisations). Noms des polices et météo localisés (kazakh, espagnol).
- **Contacts et interface** : recherche plus rapide, mise à jour automatique si les contacts changent, tirer vers le bas pour actualiser. Unités de taille plus claires (KB/MB/GB). Corrections d'affichage (traduction, assistant, commandes vocales).
- **Qualité** : nouveaux tests unitaires (Braille/Morse/signes, automatisations, planification, envoi automatique, format des packs, contacts phonétiques, traduction) et tests instrumentés UI sur émulateur dans la CI. Vérification automatique des 39 packs et des textes visibles.

#### Version 0.2.4 (versionCode 6)

- **Assistant téléphone** : la liste des modèles et la conversation défilent dans une seule zone ; le champ de saisie reste fixé en bas.
- **Navigation** : le libellé « Paramètres » ne se coupe plus sur deux lignes.

#### Version 0.2.3 (versionCode 5)

- **Interface TV** : accueil 10 pieds, navigation D-pad, commande vocale, recommandations et veille.
- **Notes** : parchemin et runes, pages illimitées, 10 couleurs, dessin proportionnel, vocaux/musiques, PDF complet (texte stylé, dessins, images, miniatures YouTube, liste audio) et partage PDF identique.
- **Exports** : XLSX, PPTX, ODS et ODP avec conservation des styles et couleurs ; copie `.txt` créée avec ces quatre formats. Champ « Nom du fichier » dans la fenêtre d'export, extension ajoutée automatiquement, titre interne conservé. Tous les formats remplacent le fichier existant du même nom, sans copie « (1) » ou « (2) ».
- **Sécurité & services** : base chiffrée par profil avec migration sans perte, vérification des services IA en ligne, autorisation optionnelle du HTTP sur le réseau local, choix élargi des applications de messages dans l'onboarding.

### 📥 Installation

- **Guide détaillé pour téléphone** : voir la page [Installation du wiki](https://github.com/davidharputoglu/Orhun_AI/wiki/Installation#-français) (méthodes, permissions, Play Protect, erreur « Application non installée »).
- **Android 11 ou plus** (minSdk 30).
- APK release signé : téléchargez [Orhun-v0.2.8.apk](https://github.com/davidharputoglu/Orhun_AI/releases/download/v0.2.8/Orhun-v0.2.8.apk) depuis la [release v0.2.8](https://github.com/davidharputoglu/Orhun_AI/releases/tag/v0.2.8). APK d’essai (debug) : [Orhun-v0.2.8-debug.apk](https://github.com/davidharputoglu/Orhun_AI/releases/download/v0.2.8/Orhun-v0.2.8-debug.apk), ou suivez la section [Télécharger l’APK depuis GitHub Actions](#apk-fr). L’artefact `orhun-debug-apk` est un ZIP qui contient `app-debug.apk`. Il est signé avec la clé debug : autorisez l’installation depuis une source inconnue, puis ouvrez le fichier.
- Pour signer vous-même une version release, fournissez votre clé via `keystore.properties` ou les variables `ORHUN_*` (voir plus bas).
- **F-Droid** : les métadonnées sont prêtes dans [metadata/com.harputoglu.orhun.yml](metadata/com.harputoglu.orhun.yml). Les bibliothèques natives `llama.cpp` sont précompilées ; F-Droid demande de les reconstruire depuis leurs sources.

<a id="apk-fr"></a>

### 📲 Télécharger l'APK depuis GitHub Actions

1. Ouvrez [Actions → Android CI](https://github.com/davidharputoglu/Orhun_AI/actions/workflows/android.yml) et choisissez le dernier lancement réussi sur `main`.
2. Dans la section **Artifacts** en bas de la page, téléchargez `orhun-debug-apk` (connexion GitHub requise).
3. Décompressez le fichier ZIP : vous obtenez `app-debug.apk`.
4. Sur le téléphone (Android 11+), autorisez l'installation depuis une source inconnue pour le navigateur ou le gestionnaire de fichiers, puis ouvrez l'APK. Vous pouvez aussi l'installer par USB avec `adb install app-debug.apk`.

### 🔐 Confidentialité

- Zéro cloud par défaut : données, contacts, conversations et voix restent sur l'appareil.
- Internet uniquement avec accord (téléchargement de modèle, météo, actualités, recherche web, traduction en ligne optionnelle).
- Incognito : conversation en RAM, aucun journal, aucun accès réseau, aucune écriture locale.
- Détails : [PRIVACY.md](PRIVACY.md) et [docs/PRIVACY.pdf](docs/PRIVACY.pdf).

### 📚 Documentation

- Guide utilisateur : [docs/GUIDES.md](docs/GUIDES.md)
- Guides détaillés (23) : [docs/guides/](docs/guides/)
- Conditions d'utilisation : [TERMS.md](TERMS.md) et [docs/TERMS.pdf](docs/TERMS.pdf)
- Contribution : [CONTRIBUTING.md](CONTRIBUTING.md) · [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) · [SECURITY.md](SECURITY.md)
- Métadonnées Fastlane : `fastlane/metadata/android/` (fr-FR, en-US, tr-TR)

### 🔨 Développement

```bash
# APK debug + tests unitaires
./gradlew assembleDebug testDebugUnitTest

# Vérification des 39 packs de langue
./gradlew testLanguagePacks

# Vérification des clés de libellé TV dans les packs
./gradlew testTvLanguageKeys

# Tests instrumentés UI (émulateur ou appareil connecté)
./gradlew connectedDebugAndroidTest

# Release (non signée sans clé)
./gradlew assembleRelease bundleRelease
```

- Contrôles des packs : `python3 tools/check_language_packs.py` et `python3 tools/check_visible_text.py` (textes visibles kk/es).
- Outils épinglés : JDK 17, Android SDK 35, NDK 26.1.10909125, CMake 3.22.1.
- Signature release : `keystore.properties` non versionné (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) ou variables `ORHUN_KEYSTORE`, `ORHUN_KEYSTORE_PASSWORD`, `ORHUN_KEY_ALIAS`, `ORHUN_KEY_PASSWORD`.
- CI : `.github/workflows/android.yml` (tests unitaires, packs de langue, APK debug, tests instrumentés sur émulateur).
- Limites connues : voir la section « Limites connues » de [docs/GUIDES.md](docs/GUIDES.md). L'application est testée sur émulateur Android TV ; elle n'a pas encore été testée sur un téléphone ou une TV physique.

### 👤 Crédits

- **Développeur** : HARPUTOGLU David — [GitHub](https://github.com/davidharputoglu/Orhun_AI) — kasparof57@gmail.com
- **Licence** : GNU General Public License v3.0 ([LICENSE](LICENSE))
- **© 2026 HARPUTOGLU David**
- Cahier des charges initial préparé via Emergent.sh.

---

<a id="english"></a>

## 🇬🇧 English

**Orhun AI** is a free, private, offline-first Android assistant (GPL-3.0) for phones, tablets and Android TV. It works without Google Play Services or ML Kit and keeps your data on your device.

### Highlights

- **Offline AI & voice**: local GGUF models with `llama.cpp` (Qwen2.5 0.5B/1.5B, Mistral 7B Instruct v0.3) and 29 Vosk small speech models.
- **Enriched notes**: unlimited pages, parchment and Orkhon runes theme, bold/italic/underline, 10 text colours, images, voice/music attachments, finger drawing, version history, 30-day trash, tags and pinning.
- **Writing & export**: 13 formats — TXT, MD, HTML, CSV, JSON, RTF, DOCX, XLSX, PPTX, ODT, ODS, ODP and PDF. Styles and colours are kept. The export dialog lets you change the file name; every export replaces the existing file with the same name. Rune conversion in Writer (replace or insert, exact return to the Latin text).
- **Dedicated Android TV UI**: 10-foot home screen, D-pad/remote navigation, voice remote, recommendations, sleep timer.
- **Privacy & profiles**: main, custom, child and guest profiles, strict Incognito, per-profile AES-256 SQLCipher database, PIN/biometric lock, encrypted ZIP backups, optional local-network sync.
- **Languages & tools**: 42 interface languages (including 29 Turkic languages and Latin), online pack catalogue, Braille, Morse code and fingerspelling tools, direct send to SMS, WhatsApp or any typed number, simple and advanced automations, translation, weather, news, web search, form filling, handwriting pad, optional AI keyboard (light/dark/turquoise/green/purple/high-contrast themes), widgets and shortcuts.
- **Desktop robot**: “spinning runes” avatar, preset sizes and free size slider (36 to 160 dp), edge snapping and adjustable opacity.
- **Updates**: GitHub Releases version checks and optional automatic update (silent with root, Android confirmation otherwise).

### 🆕 Version 0.2.8 (versionCode 10)

- **Free-form requests**: the assistant understands and runs requests such as “open WhatsApp” or “send a message to Mum” through an action planner (app, message, call, search, link, note, reminder, alarm, media, theme, settings), with the existing permission, incognito and child-profile checks.
- **Speech recognition**: the Vosk model stays in memory, capture starts earlier, listening continues after the first part of a sentence and stops after 3 seconds of real silence (25 seconds maximum). Quiet voices are better detected.
- **Wake word**: “Orhun, open WhatsApp” keeps the rest of the sentence and runs it directly. The service uses only the model for the chosen language.
- **Fallback and languages**: if Vosk recognises nothing, Orhun tries the Android engine once. Voice commands in Tools, Notifications and TV use the chosen language.
- **Reliability**: recognised text goes straight to the robot service, with no fixed delay and no lost text.

#### Version 0.2.7 (versionCode 9)

- **My accounts**: new screen in Settings and in the Online AI card. Save several accounts and API keys for the same provider, name each account, choose the account used by default (or Automatic), edit or delete an account. Keys stay encrypted on the phone.
- **Google or GitHub sign-in**: for OpenRouter, a “Sign in with Google or GitHub” button creates the API key automatically, in addition to pasting a key by hand.
- **Assistant and TV**: 3-minute limit for the local model, automatic online AI fallback when enabled, Stop button and the same settings as the robot. TV also applies these limits and online fallback.
- **Online AI choice**: “Use online AI first” option before the local model, online model choice and the Hugging Face model list with colour-coded variants.

#### Version 0.2.6 (versionCode 8)

- **Wake word**: “Orhun” is recognised even when words are split. The wake word pauses while you use voice input. “Désactive-toi” also turns off the wake word. New “Hide the robot” button in Settings.
- **Voice input**: the silence delay (2.5 s) and maximum duration (20 s) also apply when Vosk returns an empty result, not only when there is partial text.
- **AI writing**: the answer appears as it is generated, with a Stop button and a 3-minute limit for the local model. When the online AI is enabled and allowed, it is used first; the local model stays as a fallback. Local generation is cancelled if the window closes.
- **Assistant**: the online AI is used first when it is enabled and allowed, with the local model as a fallback and a 3-minute limit. Stop and Escape also cancel an online request.
- **Robot**: Stop button, 45 s local limit (20 s when the online AI is available), and the online AI is used directly when the local model is slow on a low-RAM phone. The online connection is closed on stop.
- **Models and low RAM**: the app recommends and automatically selects Qwen2.5 0.5B on a low-RAM phone, with a warning when Qwen2.5 1.5B is active. Colour code in the list: green (good), orange “Close to the limit”, red (too large or unsupported).

#### Version 0.2.5 (versionCode 7)

- **Accessibility**: Braille, Morse code and fingerspelling tools for all 42 languages, in Tools, Notes and Writer. Send the result directly to SMS, WhatsApp or any typed number.
- **Runes in Writer**: “All in runes / Back to Latin” and “Content in runes / Content in Latin”, with exact return to the Latin text. The runes dialog offers “Replace” and “Insert”.
- **Simple automations**: pick days, several times, then an action: send a message (WhatsApp, SMS, Telegram…), open an app or show a notification. New “Days and times” condition and “Send a message” action in advanced scenarios.
- **Scheduled messages**: automatic send with the Orhun accessibility service and app permission, otherwise a notification with the message ready. Better handling of alarms delayed by Android.
- **Robot**: new “Very small” preset and free size slider (36 to 160 dp). New “spinning runes” avatar. Service and notification texts are localised.
- **Languages**: remote pack catalogue (name, size), “Check other languages” button, v2 index, download progress bar. The 39 language packs are complete (runes, Undo/Redo, accessibility, automations). Font names and weather are localised (Kazakh, Spanish).
- **Contacts and UI**: faster search, automatic refresh when contacts change, pull to refresh. Clearer size units (KB/MB/GB). Display fixes (translation, assistant, voice commands).
- **Quality**: new unit tests (Braille/Morse/sign language, automations, scheduling, auto-send, pack format, phonetic contacts, translation) and instrumented UI tests on an emulator in CI. Automatic checks for the 39 packs and visible texts.

#### Version 0.2.4 (versionCode 6)

Phone Assistant screen: model list and conversation scroll in one area while the input field stays fixed at the bottom; the "Settings" label in the bottom navigation no longer wraps to two lines.

#### Version 0.2.3

TV interface; parchment/runes notes with unlimited pages, 10 colours, drawing, audio and complete PDF export; XLSX/PPTX/ODS/ODP exports with styles and `.txt` copy; custom export file name; all exports replace the existing file; per-profile encrypted database and online AI service checks.

### Install & build

- **Detailed phone guide**: see the [wiki Installation page](https://github.com/davidharputoglu/Orhun_AI/wiki/Installation#-english) (methods, permissions, Play Protect, “App not installed” error).
- Android 11+ (API 30). Signed release APK: download [Orhun-v0.2.8.apk](https://github.com/davidharputoglu/Orhun_AI/releases/download/v0.2.8/Orhun-v0.2.8.apk) from the [v0.2.8 release](https://github.com/davidharputoglu/Orhun_AI/releases/tag/v0.2.8). Test APK (debug): [Orhun-v0.2.8-debug.apk](https://github.com/davidharputoglu/Orhun_AI/releases/download/v0.2.8/Orhun-v0.2.8-debug.apk), or follow [Download the APK from GitHub Actions](#apk-en). The `orhun-debug-apk` artifact is a ZIP file that contains `app-debug.apk`. It is debug-signed: allow installation from unknown sources.
- Build: `./gradlew assembleDebug testDebugUnitTest`. Language packs: `./gradlew testLanguagePacks`. TV label keys: `./gradlew testTvLanguageKeys`. Instrumented UI tests: `./gradlew connectedDebugAndroidTest`. Release: `./gradlew assembleRelease bundleRelease` (signing via `keystore.properties` or `ORHUN_*` variables).
- Pack checks: `python3 tools/check_language_packs.py` and `python3 tools/check_visible_text.py` (visible kk/es texts).
- CI: `.github/workflows/android.yml` (unit tests, language packs, debug APK, instrumented tests on an emulator).
- Toolchain: JDK 17, Android SDK 35, NDK 26.1.10909125, CMake 3.22.1.
- Docs: [docs/GUIDES.md](docs/GUIDES.md) · [docs/guides/](docs/guides/) · [PRIVACY.md](PRIVACY.md) · [TERMS.md](TERMS.md) · [CONTRIBUTING.md](CONTRIBUTING.md)
- F-Droid metadata: [metadata/com.harputoglu.orhun.yml](metadata/com.harputoglu.orhun.yml) (prebuilt `llama.cpp` libraries must be rebuilt from source for F-Droid).
- **Developer**: HARPUTOGLU David · kasparof57@gmail.com · GPL-3.0 · © 2026 HARPUTOGLU David.

<a id="apk-en"></a>

### 📲 Download the APK from GitHub Actions

1. Open [Actions → Android CI](https://github.com/davidharputoglu/Orhun_AI/actions/workflows/android.yml) and select the latest successful run on `main`.
2. In the **Artifacts** section at the bottom of the page, download `orhun-debug-apk` (GitHub sign-in required).
3. Unzip the file to get `app-debug.apk`.
4. On the phone (Android 11+), allow installation from unknown sources for the browser or file manager, then open the APK. You can also install it over USB with `adb install app-debug.apk`.

---

<a id="türkçe"></a>

## 🇹🇷 Türkçe

**Orhun AI**, telefon, tablet ve Android TV için ücretsiz, özel ve öncelikle çevrimdışı çalışan bir Android asistanıdır (GPL-3.0). Google Play Services veya ML Kit gerektirmez; verileriniz cihazınızda kalır.

### Öne çıkanlar

- **Çevrimdışı YZ ve ses**: `llama.cpp` ile yerel GGUF modelleri (Qwen2.5 0.5B/1.5B, Mistral 7B Instruct v0.3) ve 29 Vosk small konuşma modeli.
- **Gelişmiş notlar**: sınırsız sayfa, parşömen ve Orkhon runeleri teması, kalın/eğik/altı çizili, 10 metin rengi, resimler, sesli kayıt/müzik ekleri, parmakla çizim, sürüm geçmişi, 30 günlük çöp kutusu, etiketler ve sabitleme.
- **Yazım ve dışa aktarma**: 13 format — TXT, MD, HTML, CSV, JSON, RTF, DOCX, XLSX, PPTX, ODT, ODS, ODP ve PDF. Stiller ve renkler korunur. Dışa aktarma penceresinde dosya adı değiştirilebilir; her dışa aktarma aynı adlı mevcut dosyanın üzerine yazar. Yazımda rune dönüşümü (değiştir veya ekle, Latince metne tam dönüş).
- **Android TV arayüzü**: 10 fit ana ekran, D-pad/kumanda ile gezinme, sesli kumanda, öneriler ve uyku zamanlayıcısı.
- **Gizlilik ve profiller**: ana, özel, çocuk ve misafir profilleri, katı Gizli Mod, profil başına AES-256 SQLCipher veritabanı, PIN/parmak izi, şifreli ZIP yedekleri ve isteğe bağlı yerel ağ eşitlemesi.
- **Diller ve araçlar**: 42 arayüz dili (29 Türk dili ve Latince dahil), çevrimiçi paket kataloğu, Braille, Mors kodu ve parmak alfabesi araçları, SMS, WhatsApp veya yazılan herhangi bir numaraya doğrudan gönderim, basit ve gelişmiş otomasyonlar, çeviri, hava durumu, haberler, web araması, form doldurma, el yazısı tahtası, isteğe bağlı YZ klavyesi (açık/koyu/turkuaz/yeşil/mor/yüksek kontrast temalar), widget'lar ve kısayollar.
- **Masaüstü robotu**: « dönen runeler » avatarı, hazır boyutlar ve serbest boyut kaydırıcısı (36–160 dp), kenarlara yapışma ve saydamlık ayarı.
- **Güncellemeler**: GitHub Releases sürüm kontrolü ve isteğe bağlı otomatik güncelleme (root ile sessiz, aksi halde Android onayı).

### 🆕 Sürüm 0.2.8 (versionCode 10)

- **Serbest istekler**: asistan « WhatsApp'ı aç » veya « Maman'a mesaj gönder » gibi istekleri bir eylem planlayıcıyla anlar ve uygular (uygulama, mesaj, arama, arama yapma, bağlantı, not, hatırlatma, alarm, medya, tema, ayarlar); mevcut izin, gizli mod ve çocuk profili denetimleri korunur.
- **Konuşma tanıma**: Vosk modeli bellekte kalır, kayıt daha erken başlar, dinleme cümlenin ilk parçasından sonra da sürer ve 3 saniyelik gerçek sessizlikten sonra durur (en fazla 25 saniye). Kısık sesler daha iyi algılanır.
- **Uyandırma kelimesi**: « Orhun, WhatsApp'ı aç » cümlenin devamını korur ve doğrudan uygular. Hizmet yalnızca seçilen dilin modelini kullanır.
- **Yedek motor ve diller**: Vosk hiçbir şey tanımazsa Orhun Android motorunu bir kez dener. Araçlar, Bildirimler ve TV'deki sesli komutlar seçilen dili kullanır.
- **Güvenilirlik**: tanınan metin sabit bir gecikme olmadan ve kaybolmadan doğrudan robot hizmetine gider.

#### Sürüm 0.2.7 (versionCode 9)

- **Hesaplarım**: Ayarlar'da ve Çevrimiçi YZ kartında yeni ekran. Aynı sağlayıcıda birden fazla hesap ve API anahtarı kaydedin, her hesaba ad verin, varsayılan olarak kullanılan hesabı (veya Otomatik) seçin, hesabı düzenleyin veya silin. Anahtarlar telefonda şifreli kalır.
- **Google veya GitHub ile giriş**: OpenRouter için « Google veya GitHub ile giriş yap » düğmesi API anahtarını otomatik oluşturur; anahtarı elle yapıştırmak da mümkündür.
- **Asistan ve TV**: yerel model için 3 dakikalık sınır, etkinse çevrimiçi YZ'ye otomatik geçiş, Durdur düğmesi ve robotla aynı ayarlar. TV de bu sınırları ve çevrimiçi geçişi uygular.
- **Çevrimiçi YZ seçimi**: yerel modelden önce « Önce çevrimiçi YZ'yi kullan » seçeneği, çevrimiçi model seçimi ve renk kodlu varyantlarla Hugging Face model listesi.

#### Sürüm 0.2.6 (versionCode 8)

- **Uyandırma kelimesi**: « Orhun » kelimeler bölünse bile tanınır. Sesli giriş sırasında uyandırma kelimesi duraklatılır. « Désactive-toi » uyandırma kelimesini de kapatır. Ayarlar'da yeni « Robotu gizle » düğmesi.
- **Sesli giriş**: sessizlik süresi (2,5 sn) ve en fazla süre (20 sn), yalnızca kısmi metin olduğunda değil, Vosk boş sonuç döndürdüğünde de uygulanır.
- **YZ ile yazım**: yanıt üretilirken görünür; Durdur düğmesi ve yerel model için 3 dakikalık sınır vardır. Çevrimiçi YZ etkin ve izinliyse önce o kullanılır; yerel model yedek olarak kalır. Pencere kapanırsa yerel üretim iptal edilir.
- **Asistan**: çevrimiçi YZ etkin ve izinliyse önce o kullanılır; yerel model yedek ve sınır 3 dakikadır. Durdur ve Esc çevrimiçi isteği de iptal eder.
- **Robot**: Durdur düğmesi, 45 sn yerel sınır (çevrimiçi YZ varsa 20 sn) ve düşük RAM'li telefonda yerel model yavaşsa çevrimiçi YZ doğrudan kullanılır. Durdurulunca çevrimiçi bağlantı kapatılır.
- **Modeller ve düşük RAM**: uygulama düşük RAM'li telefonda Qwen2.5 0.5B modelini önerir ve otomatik seçer; Qwen2.5 1.5B etkinse uyarı gösterir. Listede renk kodu: yeşil (iyi), turuncu « Sınıra yakın », kırmızı (çok büyük veya desteklenmiyor).

#### Sürüm 0.2.5 (versionCode 7)

- **Erişilebilirlik**: 42 dil için Braille, Mors kodu ve heceleme (parmak alfabesi) araçları; Araçlar, Notlar ve Yazım ekranlarında. Sonucu SMS, WhatsApp veya yazılan herhangi bir numaraya doğrudan gönderin.
- **Yazımda runeler**: « Tümünü runeye çevir / Latinceye dön » ve « İçeriği runeye çevir / Latinceye dön » düğmeleri, Latince metne tam dönüşle. Rune penceresinde « Değiştir » ve « Ekle » seçenekleri.
- **Basit otomasyonlar**: günleri ve birkaç saati seçin, sonra bir eylem seçin: mesaj gönderin (WhatsApp, SMS, Telegram…), uygulama açın veya bildirim gösterin. Gelişmiş senaryolarda yeni « Gün ve saatler » koşulu ve « Mesaj gönder » eylemi.
- **Zamanlanmış mesajlar**: Orhun erişilebilirlik hizmeti ve uygulama izni varsa otomatik gönderim; yoksa gönderime hazır mesajla bildirim. Android tarafından geciktirilen alarmlara daha iyi destek.
- **Robot**: yeni « Çok küçük » boyutu ve 36–160 dp serbest boyut kaydırıcısı. Yeni « dönen runeler » avatarı. Hizmet ve bildirim metinleri yerelleştirildi.
- **Diller**: uzak paket kataloğu (ad, boyut), « Diğer dilleri denetle » düğmesi, sürüm 2 dizin, indirme ilerleme çubuğu. 39 dilin paketleri tamamlandı (runeler, Geri Al/Yinele, erişilebilirlik, otomasyonlar). Yazı tipi adları ve hava durumu yerelleştirildi (Kazakça, İspanyolca).
- **Kişiler ve arayüz**: daha hızlı arama, kişiler değişince otomatik yenileme, aşağı çekerek yenileme. Daha anlaşılır boyut birimleri (KB/MB/GB). Görüntü düzeltmeleri (çeviri, asistan, sesli komutlar).
- **Kalite**: yeni birim testleri (Braille/Mors/işaret dili, otomasyonlar, zamanlama, otomatik gönderim, paket biçimi, fonetik kişiler, çeviri) ve CI'da emülatörde araçsal UI testleri. 39 paket ve görünür metinler otomatik denetlenir.

#### Sürüm 0.2.4 (versionCode 6)

Telefon Asistan ekranı: model listesi ve sohbet tek kaydırılabilir alanda; giriş alanı altta sabit kalır. Alt gezinme çubuğunda "Ayarlar" etiketi artık iki satıra bölünmez.

#### Sürüm 0.2.3

TV arayüzü; sınırsız sayfalı parşömen/rune notları, 10 renk, çizim, ses ve tam PDF dışa aktarma; stilleri koruyan XLSX/PPTX/ODS/ODP dışa aktarma ve `.txt` kopyası; özel dışa aktarma dosya adı; tüm dışa aktarmalarda mevcut dosyanın değiştirilmesi; profil başına şifreli veritabanı ve çevrimiçi YZ hizmet kontrolü.

### Kurulum ve derleme

- **Ayrıntılı telefon kılavuzu**: [wiki Kurulum sayfasına](https://github.com/davidharputoglu/Orhun_AI/wiki/Installation#-türkçe) bakın (yöntemler, izinler, Play Protect, « Uygulama yüklenemedi » hatası).
- Android 11+ (API 30). İmzalı release APK'sı: [v0.2.8 release](https://github.com/davidharputoglu/Orhun_AI/releases/tag/v0.2.8) sayfasından [Orhun-v0.2.8.apk](https://github.com/davidharputoglu/Orhun_AI/releases/download/v0.2.8/Orhun-v0.2.8.apk) dosyasını indirin. Deneme APK'sı (debug): [Orhun-v0.2.8-debug.apk](https://github.com/davidharputoglu/Orhun_AI/releases/download/v0.2.8/Orhun-v0.2.8-debug.apk) veya [APK'yı GitHub Actions'tan indirme](#apk-tr) bölümünü izleyin. `orhun-debug-apk` artefaktı `app-debug.apk` dosyasını içeren bir ZIP dosyasıdır. Debug imzalıdır: bilinmeyen kaynaklardan kuruluma izin verin.
- Derleme: `./gradlew assembleDebug testDebugUnitTest`. Dil paketleri: `./gradlew testLanguagePacks`. TV etiket anahtarları: `./gradlew testTvLanguageKeys`. Araçsal UI testleri: `./gradlew connectedDebugAndroidTest`. Release: `./gradlew assembleRelease bundleRelease` (`keystore.properties` veya `ORHUN_*` değişkenleriyle imzalama).
- Paket denetimleri: `python3 tools/check_language_packs.py` ve `python3 tools/check_visible_text.py` (kk/es görünür metinler).
- CI: `.github/workflows/android.yml` (birim testleri, dil paketleri, debug APK, emülatörde araçsal testler).
- Araçlar: JDK 17, Android SDK 35, NDK 26.1.10909125, CMake 3.22.1.
- Belgeler: [docs/GUIDES.md](docs/GUIDES.md) · [docs/guides/](docs/guides/) · [PRIVACY.md](PRIVACY.md) · [TERMS.md](TERMS.md) · [CONTRIBUTING.md](CONTRIBUTING.md)
- F-Droid meta verileri: [metadata/com.harputoglu.orhun.yml](metadata/com.harputoglu.orhun.yml) (`llama.cpp` yerel kütüphaneleri F-Droid için kaynaktan yeniden derlenmelidir).
- **Geliştirici**: HARPUTOGLU David · kasparof57@gmail.com · GPL-3.0 · © 2026 HARPUTOGLU David.

<a id="apk-tr"></a>

### 📲 APK'yı GitHub Actions'tan indirme

1. [Actions → Android CI](https://github.com/davidharputoglu/Orhun_AI/actions/workflows/android.yml) sayfasını açın ve `main` dalındaki son başarılı çalışmayı seçin.
2. Sayfanın altındaki **Artifacts** bölümünden `orhun-debug-apk` dosyasını indirin (GitHub oturumu gerekir).
3. ZIP dosyasını açın: `app-debug.apk` dosyasını elde edersiniz.
4. Telefonda (Android 11+) tarayıcı veya dosya yöneticisi için bilinmeyen kaynaklardan kuruluma izin verin, sonra APK'yı açın. USB ile `adb install app-debug.apk` komutunu da kullanabilirsiniz.
