# Orhun AI 📱

[![Android CI](https://github.com/davidharputoglu/Orhun_AI/actions/workflows/android.yml/badge.svg)](https://github.com/davidharputoglu/Orhun_AI/actions/workflows/android.yml)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue.svg)](LICENSE)
[![Version](https://img.shields.io/badge/version-0.2.3-green.svg)](https://github.com/davidharputoglu/Orhun_AI)
[![F-Droid ready](https://img.shields.io/badge/F--Droid-ready-brightgreen.svg)](metadata/com.harputoglu.orhun.yml)

![Orhun](logo_runes.png)

[English](#english) | [Français](#français) | [Türkçe](#türkçe)

---

## English

**Intelligent, private, multi-device AI personal assistant.**

Orhun AI is an Android assistant designed to operate primarily offline, ensuring maximum privacy while providing advanced artificial intelligence features. It is specifically optimized for Turkic language support and uses an innovative floating overlay interface.

### ✨ Key Features

- **Offline AI**: Runs a free local language model (verified list: Qwen2.5 0.5B, Qwen2.5 1.5B, Mistral 7B Instruct v0.3, all Apache-2.0, GGUF format) with llama.cpp. The model is downloaded once from Hugging Face and then works without internet.
- **Device-aware model choice**: The Assistant tab reads the device RAM, free storage, CPU cores and processor type. It marks which model is recommended for that device, shows models that are too heavy (not enough RAM or storage) and disables their download. An optional Hugging Face search finds other free GGUF models (known free licenses only) that fit the device.
- **Offline Voice**: Speech recognition with 29 official Vosk small models (including French, English, Turkish, Spanish, German, Italian, Portuguese, Russian, Chinese, Japanese, Korean, Hindi, Kazakh, Kyrgyz and Uzbek; Apache-2.0), downloaded once. Falls back to the Android recognizer if no Vosk model is installed.
- **Local Commands**: "open YouTube", "volume up/down", "play", "pause", "next", "back", "home", "recent apps" (FR/EN/TR).
- **Turkic Support**: Interface in 42 languages (French, English, Turkish built in + 39 offline language packs bundled or downloadable, including all 29 Turkic languages/dialects and Latin), Orkhon rune logo, phonetic contact search adapted to Turkic languages.
- **Floating Overlay Interface**: Quick access via a draggable interactive robot.
- **Writing & Documents**: Templates and export of letters, emails, and reports in 9 formats (TXT, MD, HTML, CSV, JSON, RTF, DOCX, ODT, PDF).
- **Contact Management**: Intelligent phonetic search, call / SMS / WhatsApp with confirmation, learned corrections.
- **Notes**: Create, search, pin, archive, trash (30 days), tags, export.
- **Multi-Device**: Basic local sync protocol with a shared token (not yet tested on two devices).

### 🛡️ Privacy & Ethics

- **Zero Cloud by default**: Your data, contacts, conversations and voice stay on your device.
- **Open Source**: Licensed under GPL-3.0. No proprietary dependencies (no Google Play Services, no ML Kit).
- **Free**: No ads, no in-app purchases, no premium version.

### 🚧 Project Status

- Phase 1 (base: overlay, onboarding, settings) – done.
- Phase 2 (notes, contacts, writing, export) – done.
- Phase 3 (offline AI, offline voice) – done. Native libraries are built for `arm64-v8a`, `armeabi-v7a` and `x86_64`.
- Phase 4 (app control, multi-device, handwriting, voice) – done, with one limit:
  - App control: volume works directly; "open app" uses Android intents; media play/pause/next/previous and back/home/recents need the accessibility service and notification access, enabled by the user in Android settings.
  - Multi-device sync: TCP + NSD server, HMAC-authenticated messages (`ORHUN1|S2.<nonce>.<hmac>|command|data`) and AES-256-GCM encrypted snapshots. Pairing is done in Settings: enter the same token on both devices, then enable sync. No automatic device discovery screen yet; not yet tested on two devices.
  - Handwriting: offline recognition of one character at a time (digits 0-9 and uppercase letters A-Z) with a built-in template matcher; a handwriting pad is in the Assistant tab.
  - Voice output: reads answers with the Android system voice; speed and pitch can be changed in Settings. Voice cloning is a lightweight offline profile (speech analysis + audio import MP3/WAV/M4A/FLAC/OGG + TTS pitch/rate adaptation), not neural cloning.
- Phase 5 (v0.6.0: profiles, incognito, automations, tools, Android extras) – done in code, not yet tried on a device:
  - Profiles: main, custom, child and guest profiles, each with its own AI name, personality, language, theme and wake word. Settings are isolated per profile; each profile now has its own SQLCipher AES-256 database and key (completed in the latest series below).
  - Incognito: no saved chat, no action log, no internet, no app control, no document writing, notes and documents cannot be saved, changed or exported, no manual or scheduled ZIP backup, no restore, no handwriting PNG export, no contact learning; every local write is blocked with a clear message (settings and preferences, style profile, font and image import, profiles and permissions, automations, calendar, reminders and scheduled messages, history, storage and SD card, logs and diagnostics); quiet overlay with red border; auto-close after inactivity (default 5 min); Panic button erases history, log and media history.
  - Per-app permissions: allow / deny / once / ask for third-party apps, banking apps blocked by default, action log (viewable and erasable).
  - Automations: scenarios "if condition then action" (time, day, battery, Wi-Fi, internet, notification, wake word), custom voice commands ("when I say X then do Y"), reminders, calendar event creation and today's agenda.
  - Tools: calculator and conversions, Orkhon rune converter (Noto Sans Old Turkic font, OFL), weather (Open-Meteo), news (RSS), web search (DuckDuckGo/Wikipedia), offline translation with the local model, file search, form filling.
  - Style learning: opt-in analysis of the user's texts, "write like me" in AI writing and the Writer tab, encrypted export/import of the style profile.
  - Extras: optional AI keyboard (IME), 3 home-screen widgets (1x1, 2x2, 4x2), app shortcuts, notification quick replies, offline wake-word listening (Vosk), encrypted ZIP/plain ZIP backup and restore, scheduled export, bug report and crash log, privacy policy and terms screens, fonts (Orkhon, Serif, Monospace), one-hand mode.
  - Note: the limits listed for this old phase were completed later (handwriting, dedicated TV UI, SD card storage and encrypted per-profile database); see the latest series below.
  - System ML Kit was replaced by free components (Vosk, llama.cpp, own code) to stay F-Droid compatible.
- Phase 6 (v0.7.0: completing the specification) – done in code, not yet tried on a device:
  - Notes and writing: light rich text (bold, italic, underline, 3 colours), image attachments (gallery or shared screenshot), undo/redo, version history with restore for notes and documents.
  - Profiles: notes, documents, chat, custom commands and scenarios are separated per profile; guest data erased on exit; profile PIN or fingerprint; child daily time limit with a blocking screen; per-profile encrypted export (AES-256-GCM).
  - Incognito: optional PIN or fingerprint to leave, screenshot blocking (FLAG_SECURE), Orhun notifications hidden, incoming notifications not stored.
  - Automations: location, calendar and AI-name conditions; SMS, call, clipboard, translation, read aloud, Wi-Fi/Bluetooth/airplane/internet panels (opens Android settings); custom command variables, categories, import/export and suggestions; calendar events can be edited and deleted.
  - Notifications: categories, filter, summary, translation with the local model, voice reply, reply history.
  - Keyboard: light/dark themes, frequent-contact chips, quick paste, local history.
  - Fonts: Roboto (system), Lato, Open Sans, Montserrat, Noto Sans, Orkhon, Serif, Monospace and custom .ttf/.otf import.
  - Translation: 42 target languages (including 29 Turkic languages and Latin), history, favourites, voice input.
  - Handwriting: multi-character line recognition (lowercase, no spaces or punctuation), insert into a note, export PNG.
  - Apps and tools: YouTube and Spotify searches (+ click on the first result when Accessibility is on), screenshot to notes through Accessibility, storage and SD card screen (usage, speed test, SD removal alert, moving exports/backups to SD), tablet/TV adaptive layout (side rail, 10-foot scaling, D-pad Back).
  - Export: statistics.json, notes.csv, documents.csv, action_log.csv, translations.csv added to the ZIP.
  - Legal and docs: About screen with credits (developer, GPL-3.0, created via Emergent.sh), privacy policy and terms as PDF, 23 guides in docs/guides/.
  - Tests: 235 unit tests passing, JaCoCo coverage report, instrumented test skeleton (not run).
  - Note: the old missing list for phase 6 is obsolete; see the latest series below for the current state (v0.2.3).
- v0.7.1: built-in avatar gallery (9 avatars: Orkhun robot, 4 robot heads, 4 mini characters) chosen in Settings, with one avatar per AI profile (profile cards, profile creation and edition). An imported image still overrides the avatar.
- v0.8.0: spec completion work (in code, not tried on a device):
  - Per-profile isolation extended to app permissions, style samples/profiles, preferred message app, internet mode/consent, contact learning, style learning and translation settings (profile-scoped keys).
  - Named style profiles (for example Pro, Personal, Family) per user profile; writer styles legal, creative, academic and custom instruction; AI name with configurable aliases used in prompts and voice scenarios.
  - Fine settings: model temperature and max tokens used by the AI engine, app brightness, daily internet data limit with usage counter, visible system notifications when internet is used or an app is controlled, and a “Erase all my data” button with confirmation (blocked in incognito).
  - Forms: fill DOCX, ODT, TXT, HTML and Markdown templates with chosen placeholders, with auto-answers; clear message for PDF/Cerfa. Notes and documents keep unlimited version history; shared links/text can be saved to notes; paste-link button in notes.
  - Wake word: sensitivity slider, whisper mode (PCM gain), haptics switch, activation history. Keyboard: local AI sentence continuation. Handwriting: simple shape recognition (line, circle, rectangle, triangle) and basic arithmetic evaluation; extra operator templates.
  - Languages: 4 new packs (Chuvash, Sakha, Crimean Tatar, Tuvan) and all 23 packs bundled as APK assets so they work offline without waiting for the main branch; 26 interface languages total. Fonts: 20 options including Latin Classical (EB Garamond), Noto Serif, Noto Sans Arabic, Yenisei/Orkhon runes and Noto Sans per Turkic language.
  - SD card: note images also move with models/voices/fonts with verified copy and rollback; low-space warning below 3 GB; migration progress text. Onboarding expanded to 29 steps with tutorials. New commands: e-mail, maps navigation, browser search, YouTube video and Spotify playlist; activity notifications centralized.
  - 271 unit tests passing.
- Not yet tested on a physical Android device.

---

## Français

**Assistant personnel AI intelligent, privé et multi-appareil.**

Orhun AI est un assistant Android conçu pour fonctionner prioritairement hors ligne, garantissant une confidentialité maximale tout en offrant des fonctionnalités avancées d'intelligence artificielle. Il est particulièrement optimisé pour le support des langues turciques et utilise une interface innovante sous forme d'overlay flottant.

### ✨ Fonctionnalités Principales

- **IA hors ligne** : utilise un modèle de langage libre local (liste vérifiée : Qwen2.5 0.5B, Qwen2.5 1.5B, Mistral 7B Instruct v0.3, tous en licence Apache-2.0, format GGUF) avec llama.cpp. Le modèle est téléchargé une fois depuis Hugging Face, puis fonctionne sans internet.
- **Choix des modèles selon l'appareil** : l'onglet Assistant lit la RAM, le stockage libre, le nombre de cœurs et le type de processeur de l'appareil. Il indique le modèle recommandé pour cet appareil, signale les modèles trop lourds (RAM ou stockage insuffisants) et désactive leur téléchargement. Une recherche Hugging Face optionnelle trouve d'autres modèles GGUF libres (licences libres connues uniquement) qui tiennent sur l'appareil.
- **Voix hors ligne** : reconnaissance vocale avec 29 modèles Vosk small officiels (dont français, anglais, turc, espagnol, allemand, italien, portugais, russe, chinois, japonais, coréen, hindi, kazakh, kirghize et ouzbek ; licence Apache-2.0), téléchargés une fois. Utilise la reconnaissance Android si aucun modèle Vosk n'est installé.
- **Commandes locales** : « ouvre YouTube », « volume plus/moins », « joue », « pause », « suivant », « retour », « accueil », « applications récentes » (FR/EN/TR).
- **Support turcique** : interface en 42 langues (français, anglais et turc intégrés + 39 packs hors ligne livrés dans l'APK ou téléchargeables, dont les 29 langues/dialectes turciques et le latin), logo en runes d'Orkhon, recherche phonétique des contacts adaptée aux langues turciques.
- **Packs de langue** : 23 autres langues (espagnol, allemand, italien, portugais, russe, arabe, chinois, japonais, coréen, hindi, latin, azéri, turkmène, ouzbek, kazakh, kirghize, ouïghour, tatar, bachkir, tchouvache, sakha, tatar de Crimée, touva) livrées dans l'APK et utilisables hors ligne immédiatement ; chaque pack contient les textes, les mots des commandes et le modèle vocal Vosk quand il existe. Voir `docs/GUIDES.md`.
- **Interface Overlay Flottant** : accès rapide via un robot interactif déplaçable.
- **Rédaction & Documents** : modèles et export de lettres, emails et rapports en 9 formats (TXT, MD, HTML, CSV, JSON, RTF, DOCX, ODT, PDF).
- **Gestion des Contacts** : recherche phonétique intelligente, appel / SMS / WhatsApp avec confirmation, corrections apprises.
- **Notes** : création, recherche, épinglage, archivage, corbeille (30 jours), tags, export.
- **Multi-Device** : protocole de synchronisation locale de base avec jeton partagé (pas encore testé sur deux appareils).

### 🛡️ Confidentialité & Éthique

- **Zéro cloud par défaut** : vos données, contacts, conversations et votre voix restent sur votre appareil.
- **Logiciel libre** : licence GPL-3.0. Aucune dépendance propriétaire (pas de Google Play Services, pas de ML Kit).
- **Gratuit** : aucune publicité, aucun achat intégré, aucune version premium.

### 🚧 État du projet

- Phase 1 (socle : overlay, onboarding, paramètres) – terminée.
- Phase 2 (notes, contacts, rédaction, export) – terminée.
- Phase 3 (IA hors ligne, voix hors ligne) – terminée. Les bibliothèques natives sont compilées pour `arm64-v8a`, `armeabi-v7a` et `x86_64`.
- Phase 4 (contrôle d'applications, multi-appareils, écriture manuscrite, voix) – terminée, avec une limite :
  - Contrôle d'applications : le volume fonctionne directement ; « ouvre une application » passe par les intents Android ; lecture/pause/suivant/précédent et retour/accueil/applications récentes nécessitent le service d'accessibilité et l'accès aux notifications, activés par l'utilisateur dans les paramètres Android.
  - Synchronisation multi-appareils : serveur TCP + NSD, messages authentifiés par HMAC (`ORHUN1|S2.<nonce>.<hmac>|commande|données`) et instantanés chiffrés AES-256-GCM. L'appairage se fait dans Paramètres : saisir le même jeton sur les deux appareils, puis activer la synchronisation. Un bouton « Rechercher des appareils sur le réseau » liste les appareils Orhun du même Wi-Fi (nom, adresse, port), sans transmettre le jeton. Pas encore testé sur deux appareils.
  - Écriture manuscrite : reconnaissance hors ligne d'un caractère à la fois (chiffres 0-9 et lettres majuscules A-Z) par comparaison avec des modèles de tracés intégrés ; un pad d'écriture est dans l'onglet Assistant.
  - Voix : lecture des réponses avec la voix du système Android ; la vitesse et la hauteur se règlent dans Paramètres. Le clonage vocal est un profil léger hors ligne (analyse de la voix + import audio MP3/WAV/M4A/FLAC/OGG + réglage hauteur/débit du TTS), pas un clonage neuronal.
- Phase 5 (v0.6.0 : profils, incognito, automatisations, outils, extras Android) – faite dans le code, pas encore essayée sur un appareil :
  - Profils : principal, personnalisé, enfant et invité, chacun avec son nom d'IA, personnalité, langue, thème et mot d'activation. Les réglages sont isolés par profil ; chaque profil a maintenant sa propre base SQLCipher AES-256 et sa propre clé (voir la dernière série ci-dessous).
  - Incognito : pas de chat enregistré, pas de journal, pas d'internet, pas de contrôle d'applications, pas de rédaction de documents, notes et documents non enregistrables, non modifiables ni exportables, pas de sauvegarde ZIP manuelle ou planifiée, pas de restauration, pas d’export PNG de l’écriture manuscrite, pas d'apprentissage des contacts ; toute écriture locale est bloquée avec un message clair (réglages et préférences, profil de style, import de police et d’image, profils et permissions, automatisations, agenda, rappels et messages programmés, historique, stockage et carte SD, journaux et diagnostics) ; overlay discret avec bordure rouge ; fermeture auto après inactivité (5 min par défaut) ; bouton Panic qui efface historique, journal et historique média.
  - Permissions par application : autoriser / refuser / une fois / demander pour les applications tierces, applications bancaires bloquées par défaut, journal des actions (consultable et effaçable).
  - Automatisations : scénarios « si condition alors action » (heure, jour, batterie, Wi-Fi, internet, notification, mot d'activation), commandes personnalisées (« quand je dis X alors faire Y »), rappels, ajout d'événement au calendrier et agenda du jour.
  - Outils : calculatrice et conversions, convertisseur de runes Orkhon (police Noto Sans Old Turkic, licence OFL), météo (Open-Meteo), actualités (RSS), recherche web (DuckDuckGo/Wikipédia), traduction hors ligne avec le modèle local, recherche de fichiers, remplissage de formulaire.
  - Apprentissage du style : analyse avec consentement des textes de l'utilisateur, « écris comme moi » dans la rédaction IA et l'onglet Rédaction, export/import chiffré du profil stylistique.
  - Extras : clavier IA optionnel (IME), 3 widgets d'écran d'accueil (1x1, 2x2, 4x2), raccourcis d'application, réponses rapides aux notifications, écoute du mot d'activation hors ligne (Vosk), sauvegarde/restauration ZIP chiffrée ou simple, export planifié, rapport de bug et journal de crash, écrans de politique de confidentialité et conditions, polices (Orkhon, Serif, Monospace), mode une main.
  - Note : les limites de cette ancienne phase ont été complétées plus tard (écriture manuscrite, interface TV dédiée, carte SD et base chiffrée par profil) ; voir la dernière série ci-dessous.
  - Google ML Kit a été remplacé par des composants libres (Vosk, llama.cpp, code propre) pour rester compatible F-Droid.
- Phase 6 (v0.7.0 : fin du cahier des charges) – faite dans le code, pas encore essayée sur un appareil :
  - Notes et rédaction : texte enrichi léger (gras, italique, souligné, 3 couleurs), images jointes (galerie ou capture partagée), annuler/rétablir, historique des versions avec restauration pour les notes et les documents.
  - Profils : notes, documents, chat, commandes et scénarios sont séparés par profil ; données de l'invité effacées à la sortie ; PIN ou empreinte ; limite quotidienne du profil Enfant avec écran de blocage ; export chiffré par profil (AES-256-GCM).
  - Incognito : PIN ou empreinte facultatifs pour sortir, captures d'écran bloquées (FLAG_SECURE), notifications Orhun masquées, notifications entrantes non stockées.
  - Automatisations : conditions lieu, agenda et nom de l'IA ; actions SMS, appel, presse-papiers, traduction, lecture à voix haute, panneaux Wi-Fi/Bluetooth/avion/internet (ouvrent les réglages Android) ; variables, catégories, import/export et suggestions des commandes ; agenda modifiable et supprimable.
  - Notifications : catégories, filtre, résumé, traduction avec le modèle local, réponse vocale, historique des réponses.
  - Clavier : thèmes clair/sombre, contacts fréquents, collage rapide, historique local.
  - Polices : Roboto (système), Lato, Open Sans, Montserrat, Noto Sans, Orkhon, Serif, Monospace et import .ttf/.otf.
  - Traduction : 42 langues cibles (dont 29 langues turciques et le latin), historique, favoris, saisie vocale.
  - Écriture manuscrite : reconnaissance d'une ligne de plusieurs caractères (minuscules, sans espaces ni ponctuation), insertion dans une note, export PNG.
  - Applications et outils : recherche YouTube et Spotify (+ clic sur le premier résultat si l'accessibilité est active), capture d'écran vers les notes via l'accessibilité, écran stockage et carte SD (usage, test de vitesse, alerte de retrait, déplacement des exports/sauvegardes vers la SD), interface tablette/TV adaptative (rail latéral, mise à l'échelle 10-foot, Retour D-pad).
  - Export : statistics.json, notes.csv, documents.csv, action_log.csv, translations.csv ajoutés au ZIP.
  - Légal et docs : écran À propos avec crédits (développeur, GPL-3.0, créée via Emergent.sh), politique de confidentialité et conditions en PDF, 23 guides dans docs/guides/.
  - Tests : 235 tests unitaires OK à cette étape, rapport de couverture JaCoCo, squelette de tests instrumentés (non exécutés).
  - Note : l'ancienne liste des manques de la phase 6 est obsolète ; voir la dernière série ci-dessous pour l'état actuel (v0.2.3).
- v0.7.1 : galerie de 9 avatars intégrés (robot Orhun, 4 têtes de robot, 4 mini-personnages) à choisir dans les paramètres, avec un avatar par profil d’IA (liste des profils, création et édition). Une image importée reste prioritaire sur l’avatar.
- v0.8.0 : travail de fin du cahier des charges (dans le code, pas essayé sur un appareil) :
  - Isolation par profil étendue aux permissions par application, aux échantillons/profils de style, à l'application de messages préférée, au mode/consentement internet, à l'apprentissage des contacts, à l'apprentissage du style et aux réglages de traduction (clés suffixées par profil).
  - Profils stylistiques nommés (par exemple Pro, Perso, Famille) par profil utilisateur ; styles de rédaction juridique, créatif, académique et consigne personnalisée ; nom de l'IA avec appellations configurables utilisées dans les consignes et les scénarios vocaux.
  - Réglages fins : température et tokens max du modèle utilisés par le moteur IA, luminosité de l'application, limite quotidienne de données internet avec compteur, notifications système visibles quand internet est utilisé ou qu'une application est contrôlée, bouton « Effacer toutes mes données » avec confirmation (bloqué en incognito).
  - Formulaires : remplissage de modèles DOCX, ODT, TXT, HTML et Markdown avec champs choisis et réponses automatiques ; message clair pour PDF/Cerfa. Notes et documents gardent un historique de versions illimité ; un lien/texte partagé peut être enregistré dans les notes ; bouton coller un lien dans les notes.
  - Wake word : curseur de sensibilité, mode chuchotement (gain PCM), interrupteur haptique, historique des activations. Clavier : continuation de phrase par IA locale. Écriture manuscrite : reconnaissance de formes simples (ligne, cercle, rectangle, triangle) et calcul arithmétique de base ; modèles d'opérateurs ajoutés.
  - Langues : 4 nouveaux packs (tchouvache, sakha, tatar de Crimée, touva) et les 23 packs livrés dans les assets de l'APK pour fonctionner hors ligne sans attendre `main` ; 26 langues d'interface à cette étape (42 avec la dernière série). Polices : 20 options dont Latin Classical (EB Garamond), Noto Serif, Noto Sans Arabe, runes Yenisei/Orkhon et Noto Sans par langue turcique.
  - Carte SD : les images des notes se déplacent aussi avec modèles/voix/polices (copie vérifiée et retour en arrière) ; alerte d'espace faible sous 3 Go ; texte de progression pendant la migration. Onboarding étendu à 29 étapes avec tutoriels. Nouvelles commandes : e-mail, itinéraire, recherche navigateur, vidéo YouTube et playlist Spotify ; notifications d'activité centralisées.
  - 271 tests unitaires OK à cette étape.
- Pas encore testé sur un appareil Android réel.
- Ajouts : bulles de bande dessinée animées, envoi WhatsApp/SMS immédiat ou programmé (FR/EN/TR), envoi automatique WhatsApp par accessibilité, packs de langue téléchargeables, raccourcis clavier (Entrée, Ctrl+Entrée, Échap) et geste de fermeture des bulles, découverte des appareils sur le réseau local.
- Incognito strict : la conversation et les données temporaires vivent en RAM uniquement (effacées à la sortie, à la fermeture automatique et avec Panic) ; aucun accès internet (réseau, téléchargements, synchronisation), aucun journal, aucune traduction ni historique clavier enregistrés, pas de rédaction IA, notes et documents non enregistrables, non modifiables ni exportables, sauvegardes ZIP manuelles et planifiées, restauration et export PNG de l’écriture manuscrite bloqués (message clair), toutes les autres écritures locales bloquées avec un message clair (réglages et préférences, profil de style, import de police et d’image, profils, permissions, automatisations, agenda, rappels, messages programmés, historique, stockage et carte SD, journaux et diagnostics), pas de contacts appris, permissions non mémorisées, overlay discret (opacité réduite, bordure rouge).
- Stockage sur carte SD : les modèles d’IA (texte), les voix hors ligne Vosk et les polices importées peuvent être déplacés vers la carte SD puis ramenés en interne depuis Paramètres → Stockage (copie vérifiée, espace libre contrôlé, alertes si la carte est retirée).
- Pas encore testé sur un appareil Android réel.

---

## Türkçe

**Akıllı, özel ve çok cihazlı yapay zeka kişisel asistanı.**

Orhun AI, gelişmiş yapay zeka özellikleri sunarken maksimum gizliliği garanti eden, öncelikli olarak çevrimdışı çalışmak üzere tasarlanmış bir Android asistandır. Özellikle Türk dilleri desteği için optimize edilmiştir ve yenilikçi bir yüzen katman (overlay) arayüzü kullanır.

### ✨ Temel Özellikler

- **Çevrimdışı YZ**: llama.cpp ile özgür bir yerel dil modeli (doğrulanmış liste: Qwen2.5 0.5B, Qwen2.5 1.5B, Mistral 7B Instruct v0.3, hepsi Apache-2.0, GGUF) çalıştırır. Model bir kez Hugging Face'ten indirilir, sonra internetsiz çalışır.
- **Cihaza göre model seçimi**: Asistan sekmesi cihazın RAM'ini, boş depolamasını, çekirdek sayısını ve işlemci türünü okur. Bu cihaz için önerilen modeli gösterir, ağır modelleri (yetersiz RAM veya depolama) işaretler ve indirmelerini kapatır. İsteğe bağlı bir Hugging Face araması, cihaza sığan diğer özgür GGUF modellerini (yalnızca bilinen özgür lisanslar) bulur.
- **Çevrimdışı ses**: 29 resmi Vosk small modeliyle konuşma tanıma (Fransızca, İngilizce, Türkçe, İspanyolca, Almanca, İtalyanca, Portekizce, Rusça, Çince, Japonca, Korece, Hintçe, Kazakça, Kırgızca ve Özbekçe dahil; Apache-2.0), bir kez indirilir. Vosk modeli yoksa Android tanıma kullanılır.
- **Yerel komutlar**: "YouTube'u aç", "sesi aç/kıs", "oynat", "duraklat", "sonraki", "geri", "ana ekran", "son uygulamalar" (FR/EN/TR).
- **Türk dilleri desteği**: 42 dilde arayüz (Fransızca, İngilizce, Türkçe yerleşik + çevrimdışı kullanılabilen 39 dil paketi; 29 Türk dili/lehçesi ve Latince dahil), Orhun runeleri logosu, Türk dillerine uyarlanmış fonetik kişi arama.
- **Yüzen Katman Arayüzü**: Sürüklenebilir interaktif bir robot aracılığıyla hızlı erişim.
- **Yazım ve Belgeler**: Mektup, e-posta ve rapor şablonları; 9 formatta dışa aktarma (TXT, MD, HTML, CSV, JSON, RTF, DOCX, ODT, PDF).
- **Kişi Yönetimi**: Akıllı fonetik arama, onaylı arama / SMS / WhatsApp, öğrenilen düzeltmeler.
- **Notlar**: Oluşturma, arama, sabitleme, arşivleme, çöp kutusu (30 gün), etiketler, dışa aktarma.
- **Çoklu Cihaz**: Paylaşılan jetonla temel yerel eşitleme protokolü (henüz iki cihazda test edilmedi).

### 🛡️ Gizlilik ve Etik

- **Varsayılan Olarak Sıfır Bulut**: Verileriniz, kişileriniz, konuşmalarınız ve sesiniz cihazınızda kalır.
- **Açık Kaynak**: GPL-3.0 lisansı altında. Tescilli bağımlılık yok (Google Play Services yok, ML Kit yok).
- **Ücretsiz**: Reklam yok, uygulama içi satın alma yok, premium sürüm yok.

### 🚧 Proje Durumu

- Aşama 1 (temel: overlay, kurulum, ayarlar) – tamamlandı.
- Aşama 2 (notlar, kişiler, yazım, dışa aktarma) – tamamlandı.
- Aşama 3 (çevrimdışı YZ, çevrimdışı ses) – tamamlandı. Yerel kütüphaneler `arm64-v8a`, `armeabi-v7a` ve `x86_64` için derlendi.
- Aşama 4 (uygulama kontrolü, çoklu cihaz, el yazısı, ses) – tamamlandı, bir sınırla:
  - Uygulama kontrolü: ses doğrudan çalışır; "uygulama aç" Android intent'leriyle çalışır; oynat/duraklat/sonraki/önceki ve geri/ana ekran/son uygulamalar için kullanıcının Android ayarlarından etkinleştirdiği erişilebilirlik hizmeti ve bildirim erişimi gerekir.
  - Çoklu cihaz eşitleme: TCP + NSD sunucusu, HMAC ile doğrulanan mesajlar (`ORHUN1|S2.<nonce>.<hmac>|komut|veri`) ve AES-256-GCM ile şifrelenmiş anlık görüntüler. Eşleştirme Ayarlar'da yapılır: iki cihazda aynı jetonu girin, sonra eşitlemeyi açın. Otomatik cihaz keşif ekranı henüz yok; iki cihazda test edilmedi.
  - El yazısı: tek seferde bir karakterin (0-9 rakamları ve A-Z büyük harfleri) yerleşik şablon eşleştirme ile çevrimdışı tanınması; Asistan sekmesinde bir yazı tahtası var.
  - Ses: yanıtlar Android sistem sesiyle okunur; hız ve perde Ayarlar'dan değiştirilebilir. Ses klonlama çevrimdışı hafif bir profildir (ses analizi + MP3/WAV/M4A/FLAC/OGG içe aktarma + TTS hız/perde ayarı); sinirsel klonlama değildir.
- Aşama 5 (v0.6.0: profiller, gizli mod, otomasyonlar, araçlar, Android ekstraları) – kodda tamam, cihazda denenmedi:
  - Profiller: ana, özel, çocuk ve misafir profilleri; her birinin kendi yapay zeka adı, kişiliği, dili, teması ve uyandırma kelimesi var. Ayarlar profil başına ayrıdır; her profilin artık kendi SQLCipher AES-256 veritabanı ve anahtarı var (aşağıdaki son seriye bakın).
  - Gizli mod: kaydedilen sohbet yok, eylem günlüğü yok, internet yok, uygulama kontrolü yok, belge yazma yok, kişi öğrenimi yok; kırmızı çerçeveli sade overlay; hareketsizlikten sonra otomatik kapanma (varsayılan 5 dk); geçmişi, günlüğü ve medya geçmişini silen Panik düğmesi.
  - Uygulama başına izinler: üçüncü taraf uygulamalar için izin ver / reddet / bir kez / sor; banka uygulamaları varsayılan olarak engelli; eylem günlüğü (görüntülenebilir ve silinebilir).
  - Otomasyonlar: “koşul ise eylem” senaryoları (saat, gün, pil, Wi-Fi, internet, bildirim, uyandırma kelimesi), özel sesli komutlar (“X dediğimde Y yap”), hatırlatıcılar, takvime etkinlik ekleme ve günün ajandası.
  - Araçlar: hesap makinesi ve dönüştürücüler, Orkhon rune dönüştürücüsü (Noto Sans Old Turkic yazı tipi, OFL), hava durumu (Open-Meteo), haberler (RSS), web arama (DuckDuckGo/Vikipedi), yerel modelle çevrimdışı çeviri, dosya arama, form doldurma.
  - Stil öğrenimi: kullanıcının metinlerinin izinle analizi, YZ yazımında ve Yazım sekmesinde “benim gibi yaz”, stil profilinin şifreli dışa/içe aktarımı.
  - Ekstralar: isteğe bağlı YZ klavyesi (IME), 3 ana ekran widget'ı (1x1, 2x2, 4x2), uygulama kısayolları, bildirimlere hızlı yanıtlar, çevrimdışı uyandırma kelimesi dinleme (Vosk), şifreli ZIP/düz ZIP yedekleme ve geri yükleme, planlı dışa aktarma, hata raporu ve çökme günlüğü, gizlilik politikası ve koşullar ekranları, yazı tipleri (Orkhon, Serif, Monospace), tek elle kullanım.
  - Hâlâ kısmi: el yazısı tek seferde bir karakter tanır; Android TV aynı uyarlanabilir arayüzü D-pad odağıyla kullanır (özel 10-foot düzen yok); SD kart algılanır ve kurulum desteklenir ama veri taşıma ve depolama yönetimi yok; %70 test kapsamı hedefi ölçülmedi (146 birim testi saf mantığı kapsar, enstrümanlı test yok).
  - Google ML Kit, F-Droid uyumu için özgür bileşenlerle (Vosk, llama.cpp, kendi kodu) değiştirildi.
- Aşama 6 (v0.7.0: şartnamenin tamamlanması) – kodda tamam, cihazda denenmedi:
  - Notlar ve yazım: hafif zengin metin (kalın, eğik, altı çizili, 3 renk), resim ekleri (galeri veya paylaşılan ekran görüntüsü), geri al/yinele, notlar ve belgeler için sürüm geçmişi ve geri yükleme.
  - Profiller: notlar, belgeler, sohbet, komutlar ve senaryolar profil başına ayrıdır; misafir verileri çıkışta silinir; profil PIN veya parmak izi; çocuk profili için günlük süre sınırı ve engelleme ekranı; profil başına şifreli dışa aktarma (AES-256-GCM).
  - Gizli mod: çıkmak için isteğe bağlı PIN veya parmak izi, ekran görüntüsü engelleme (FLAG_SECURE), Orhun bildirimleri gizlenir, gelen bildirimler kaydedilmez.
  - Otomasyonlar: konum, takvim ve YZ adı koşulları; SMS, arama, pano, çeviri, sesli okuma, Wi-Fi/Bluetooth/uçak/internet panelleri (Android ayarlarını açar); özel komut değişkenleri, kategoriler, içe/dışa aktarma ve öneriler; takvim etkinlikleri düzenlenebilir ve silinebilir.
  - Bildirimler: kategoriler, filtre, özet, yerel modelle çeviri, sesli yanıt, yanıt geçmişi.
  - Klavye: açık/koyu temalar, sık kişiler, hızlı yapıştırma, yerel geçmiş.
  - Yazı tipleri: Roboto (sistem), Lato, Open Sans, Montserrat, Noto Sans, Orkhon, Serif, Monospace ve özel .ttf/.otf içe aktarma.
  - Çeviri: 42 hedef dil (29 Türk dili ve Latince dahil), geçmiş, favoriler, sesli giriş.
  - El yazısı: birden çok karakterden oluşan satır tanıma (küçük harfler, boşluk ve noktalama yok), nota ekleme, PNG dışa aktarma.
  - Uygulamalar ve araçlar: YouTube ve Spotify araması (+ erişilebilirlik açıksa ilk sonuca tıklama), erişilebilirlik ile notlara ekran görüntüsü, depolama ve SD kart ekranı (kullanım, hız testi, SD çıkarma uyarısı, dışa aktarmaların/yedeklerin SD'ye taşınması), tablet/TV uyarlanabilir arayüz (yan çubuk, 10-foot ölçekleme, D-pad geri).
  - Dışa aktarma: ZIP'e statistics.json, notes.csv, documents.csv, action_log.csv, translations.csv eklendi.
  - Yasal ve belgeler: kredilerle Hakkında ekranı (geliştirici, GPL-3.0, Emergent.sh ile oluşturuldu), PDF olarak gizlilik politikası ve koşullar, docs/guides/ içinde 23 kılavuz.
  - Testler: 202 birim testi geçiyor, JaCoCo kapsam raporu, enstrümanlı test iskeleti (çalıştırılmadı).
  - Not: 6. aşamanın eski eksik listesi geçersizdir; güncel durum (v0.2.3) için aşağıdaki son seriye bakın.
- v0.7.1: ayarlarda seçilen 9 yerleşik avatarlık galeri (Orhun robotu, 4 robot kafası, 4 mini karakter); her YZ profilinin kendi avatarı var (profil listesi, oluşturma ve düzenleme). İçe aktarılan resim avatarın önüne geçer.
- v0.8.0: şartname tamamlama çalışması (kodda, cihazda denenmedi):
  - Profil başına izolasyon uygulama izinleri, stil örnekleri/profilleri, tercih edilen mesaj uygulaması, internet modu/onayı, kişi öğrenimi, stil öğrenimi ve çeviri ayarlarına genişletildi.
  - Kullanıcı profili başına adlandırılmış stil profilleri (Pro, Kişisel, Aile gibi); hukuki, yaratıcı, akademik ve özel talimatlı yazım stilleri; istemlerde ve sesli senaryolarda kullanılan yapılandırılabilir YZ adı ve takma adları.
  - İnce ayarlar: YZ motorunun kullandığı sıcaklık ve azami token, uygulama parlaklığı, sayaçlı günlük internet veri limiti, internet kullanıldığında veya bir uygulama kontrol edildiğinde görünür sistem bildirimleri ve onaylı 'Tüm verilerimi sil' düğmesi (gizli modda engelli).
  - Formlar: DOCX, ODT, TXT, HTML ve Markdown şablonlarını seçilen alanlarla ve otomatik yanıtlarla doldurma; PDF/Cerfa için açık mesaj. Notlar ve belgeler sınırsız sürüm geçmişi tutar; paylaşılan bağlantı/metin notlara kaydedilebilir; notlarda bağlantı yapıştır düğmesi.
  - Uyandırma kelimesi: hassasiyet kaydırıcısı, fısıltı modu (PCM kazancı), titreşim anahtarı, etkinleştirme geçmişi. Klavye: yerel YZ ile cümle tamamlama. El yazısı: basit şekil tanıma (çizgi, daire, dikdörtgen, üçgen) ve temel aritmetik; ek işleç şablonları.
  - Diller: 4 yeni paket (Çuvaşça, Saha Türkçesi, Kırım Tatarcası, Tuva Türkçesi) ve 23 paketin tamamı APK varlıklarına gömüldü; `main` dalını beklemeden çevrimdışı çalışır; toplam 26 arayüz dili. Yazı tipleri: Latin Classical (EB Garamond), Noto Serif, Noto Sans Arapça, Yenisei/Orkhon runeleri ve Türk dili başına Noto Sans dahil 20 seçenek.
  - SD kart: not resimleri de modeller/sesler/yazı tipleriyle taşınır (doğrulanmış kopya ve geri alma); 3 GB altında düşük alan uyarısı; taşıma sırasında ilerleme metni. Başlangıç 29 adıma çıkarıldı. Yeni komutlar: e-posta, yol tarifi, tarayıcı araması, YouTube videosu ve Spotify çalma listesi; etkinlik bildirimleri merkezileştirildi.
  - 271 birim testi geçiyor.
- Henüz gerçek bir Android cihazda test edilmedi.

---

## 📦 Dernière série (v0.2.3, code 3) — dans le code, pas encore testée sur un appareil

- **Voix** : profil vocal léger (F0 et spectre), import audio MP3/WAV/M4A/FLAC/OGG, export/import chiffré, réglage du TTS Android (hauteur et débit), test de voix ; vérification du locuteur sur le mot d'activation. Ce n'est pas un clonage neuronal.
- **Base de données** : chiffrement AES-256 de toute la base Room avec SQLCipher et clé protégée par Android Keystore, migration sans perte depuis l'ancienne base en clair (sauvegarde `.bak`). Repli sur base en clair si la bibliothèque native manque.
- **Formulaires** : PDF et Cerfa (PDFBox, champs AcroForm) en mode interactif, automatique ou hybride, plus DOCX, ODT, TXT, HTML, Markdown, RTF, CSV, JSON et XML. Limites : PDF XFA, protégés ou scannés non remplis.
- **Applications et fichiers** : applications préférées pour messages (SMS, WhatsApp, Telegram, Signal, Messenger, Instagram), appels (téléphone, WhatsApp, Telegram, Signal) et fichiers (partage système, WhatsApp, Telegram, Signal, e-mail) ; commandes « appelle … » et « envoie le fichier … » ; ouverture pré-remplie et envoi automatique WhatsApp par accessibilité.
- **Synchronisation** : instantanés complets GZIP/Base64 (notes, documents, chats, commandes, scénarios, style, réglages), échange, envoi, réception, fusion et découverte des appareils. Pas encore testée sur deux appareils.
- **Carte SD** : sauvegarde complète, restauration, migration (copie vérifiée avec fermeture de la base), sauvegarde automatique planifiée, sauvegarde d'urgence et compression. Limite : la base active reste en stockage interne ; la migration copie vers la carte SD et la restauration remet les données en place.
- **Traduction et langues** : détection de la langue source, secours en ligne MyMemory avec accord (jamais en incognito), mode conversation, 42 langues d'interface (39 packs livrés + FR/EN/TR). Les 16 packs turciques rares sont minimaux et retombent sur le français pour les textes manquants.
- **Clavier et notifications** : corrections orthographiques en direct, suggestion IA, bouton capture d'écran, thèmes clair/sombre/bleu/vert/violet/haut contraste ; réponses rapides aux notifications avec style formel/familier ; Double Metaphone pour la recherche phonétique.
- **Écriture manuscrite** : minuscules a-z, calculs avec décimales/parenthèses/racine/pourcentage, couleurs, épaisseur, opacité, gomme, annuler/rétablir, aperçu et export PDF. Limite : les caractères turcs accentués ne sont pas reconnus.
- **Sécurité et scénarios** : verrou par motif 3x3 (profils et sortie incognito), nouvelles actions de scénario (fichier, contrôle d'application, IA, document, formulaire, capture, musique, podcast, e-mail, export, langue).
- **TV** : écran d'accueil 10 pieds, télécommande vocale, recommandations et minuterie de sommeil.
- **Compléments v0.1** : base SQLCipher AES-256 séparée par profil (un fichier et une clé Keystore par profil, migration sans perte de l'ancienne base) ; déplacement réel de la base active sur carte SD avec vérification SHA-256, temps estimé, écran bloquant et retour arrière ; réglage de qualité de traduction (rapide/équilibrée/précise) ; écriture manuscrite des lettres turques ç, ğ, ı, ö, ş, ü ; 14 modèles Vosk small officiels ajoutés (29 langues vocales au total) ; envoi automatique accessibilité étendu à Telegram, Messenger, Signal et Instagram ; liens profonds YouTube/Spotify ; appels avec clic accessibilité sur le bouton d'appel ; filtre de contenu et commandes limitées du profil Enfant ; commandes vocales alarme, police, clavier, permissions, stockage, licence, GitHub et contribution ; recherche locale globale (notes, documents, historique, commandes, scénarios, traductions, contacts, fichiers) ; comparaison ligne par ligne des versions de documents ; repli IA en ligne optionnel (API compatible OpenAI, clé locale, consentement internet) ; apprentissage local des habitudes ; overlay discret de notifications TV ; sauvegarde ZIP avec réglages, applications préférées, corrections de contacts et profils vocaux, export/partage via le sélecteur système (cloud) ; badges README, métadonnées et descriptions fastlane mises à jour.
- **Compléments v0.2.3** : vérification des services IA en ligne (Pollinations testé sans clé, Anthropic et défauts des fournisseurs corrigés, GitHub Models retiré car fermé) ; option dans les réglages pour autoriser HTTP sur le réseau local et Tailscale avec avertissement et confirmation ; affichage du service en ligne qui a répondu en mode Automatique ; clés API et jeton Hugging Face déplacés dans des préférences dédiées exclues de la sauvegarde Android ; choix élargi d’applications de messages dans l’onboarding (SMS, WhatsApp, Telegram, Messenger, Signal, Instagram) avec applications non installées grisées et désactivées ; avertissement et bouton « Repasser à SMS » dans les réglages si l’application choisie n’est plus installée.
- **Vérification** : tests unitaires ciblés OK (`OnlineLlmTest`, `ExportSettingsTest`, `PreferredAppsTest`, `MessageCommandParserTest`) et compilation debug OK pour la version 0.2.3 ; aucun test sur appareil ou émulateur réel.

## 📚 Documentation & project files

- User guide: [docs/GUIDES.md](docs/GUIDES.md) — detailed guides: [docs/guides/](docs/guides/)
- Privacy policy (FR/EN/TR): [PRIVACY.md](PRIVACY.md) — PDF: [docs/PRIVACY.pdf](docs/PRIVACY.pdf)
- Terms of use (FR/EN/TR): [TERMS.md](TERMS.md) — PDF: [docs/TERMS.pdf](docs/TERMS.pdf)
- Contributing: [CONTRIBUTING.md](CONTRIBUTING.md) — Code of conduct: [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) — Security: [SECURITY.md](SECURITY.md)
- F-Droid metadata: [metadata/com.harputoglu.orhun.yml](metadata/com.harputoglu.orhun.yml)
- Fastlane metadata (en-US, fr-FR, tr-TR): `fastlane/metadata/android/`
- CI: `.github/workflows/android.yml`

## 🔨 Build & release

- Debug and tests: `./gradlew assembleDebug testDebugUnitTest`
- Release APK and AAB: `./gradlew assembleRelease bundleRelease`
- Signing (optional): create a non-versioned `keystore.properties` (storeFile, storePassword, keyAlias, keyPassword) or set `ORHUN_KEYSTORE`, `ORHUN_KEYSTORE_PASSWORD`, `ORHUN_KEY_ALIAS`, `ORHUN_KEY_PASSWORD`. Without a key, the release build is unsigned.
- Reproducible build: JDK 17, Android SDK 35, NDK 26.1.10909125 and CMake 3.22.1 are pinned. Prebuilt llama.cpp libraries are in `app/src/main/jniLibs/`. F-Droid requires rebuilding these native libraries from source.
- F-Droid: fill the release tag in `metadata/com.harputoglu.orhun.yml` before submission. No proprietary dependencies.

## 👤 Credits

- **Developer / Créateur**: HARPUTOGLU David
- **Contact**: kasparof57@gmail.com
- **Copyright**: © 2026 HARPUTOGLU David - All rights reserved / Tous droits réservés / Tüm hakları saklıdır
- **License**: GNU General Public License v3.0 (GPL-3.0)
- **Repository**: https://github.com/davidharputoglu/Orhun_AI
- **Origine**: cahier des charges fourni par le développeur (préparé via Emergent.sh) — application créée via Emergent.sh
- **Free**: no ads, no in-app purchases, no paid version

**Developer**: HARPUTOGLU David  
**Email**: kasparof57@gmail.com  
**GitHub**: https://github.com/davidharputoglu/Orhun_AI  
**Copyright**: © 2026 HARPUTOGLU David - All rights reserved / Tüm hakları saklıdır
