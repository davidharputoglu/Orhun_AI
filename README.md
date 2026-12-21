# Orhun AI 📱

![Orhun](logo_runes.png)

[English](#english) | [Français](#français) | [Türkçe](#türkçe)

---

## English

**Intelligent, private, multi-device AI personal assistant.**

Orhun AI is an Android assistant designed to operate primarily offline, ensuring maximum privacy while providing advanced artificial intelligence features. It is specifically optimized for Turkic language support and uses an innovative floating overlay interface.

### ✨ Key Features

- **Offline AI**: Runs a free local language model (verified list: Qwen2.5 0.5B, Qwen2.5 1.5B, Mistral 7B Instruct v0.3, all Apache-2.0, GGUF format) with llama.cpp. The model is downloaded once from Hugging Face and then works without internet.
- **Device-aware model choice**: The Assistant tab reads the device RAM, free storage, CPU cores and processor type. It marks which model is recommended for that device, shows models that are too heavy (not enough RAM or storage) and disables their download. An optional Hugging Face search finds other free GGUF models (known free licenses only) that fit the device.
- **Offline Voice**: Speech recognition with Vosk small models (French, English, Turkish; Apache-2.0, about 40 MB each), downloaded once. Falls back to the Android recognizer if no Vosk model is installed.
- **Local Commands**: "open YouTube", "volume up/down", "play", "pause", "next", "back", "home", "recent apps" (FR/EN/TR).
- **Turkic Support**: Interface in French, English and Turkish, Orkhon rune logo, phonetic contact search adapted to Turkic languages.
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
  - Multi-device sync: TCP + NSD server and signed messages (`ORHUN1|token|command|data`). Pairing is done in Settings: enter the same token on both devices, then enable sync. No automatic device discovery screen yet; not yet tested on two devices.
  - Handwriting: offline recognition of one character at a time (digits 0-9 and uppercase letters A-Z) with a built-in template matcher; a handwriting pad is in the Assistant tab.
  - Voice output: reads answers with the Android system voice; speed and pitch can be changed in Settings. **Voice cloning is not available** (no free, lightweight offline cloning engine is integrated).
- Phase 5 (v0.6.0: profiles, incognito, automations, tools, Android extras) – done in code, not yet tried on a device:
  - Profiles: main, custom, child and guest profiles, each with its own AI name, personality, language, theme and wake word. Settings are isolated per profile; notes, documents and chat share the same local database. Per-profile AES-256 key derivation is available for encrypted exports.
  - Incognito: no saved chat, no action log, no internet, no app control, no document writing, notes and documents cannot be saved, changed or exported, no manual or scheduled ZIP backup, no restore, no handwriting PNG export, no contact learning; every local write is blocked with a clear message (settings and preferences, style profile, font and image import, profiles and permissions, automations, calendar, reminders and scheduled messages, history, storage and SD card, logs and diagnostics); quiet overlay with red border; auto-close after inactivity (default 5 min); Panic button erases history, log and media history.
  - Per-app permissions: allow / deny / once / ask for third-party apps, banking apps blocked by default, action log (viewable and erasable).
  - Automations: scenarios "if condition then action" (time, day, battery, Wi-Fi, internet, notification, wake word), custom voice commands ("when I say X then do Y"), reminders, calendar event creation and today's agenda.
  - Tools: calculator and conversions, Orkhon rune converter (Noto Sans Old Turkic font, OFL), weather (Open-Meteo), news (RSS), web search (DuckDuckGo/Wikipedia), offline translation with the local model, file search, form filling.
  - Style learning: opt-in analysis of the user's texts, "write like me" in AI writing and the Writer tab, encrypted export/import of the style profile.
  - Extras: optional AI keyboard (IME), 3 home-screen widgets (1x1, 2x2, 4x2), app shortcuts, notification quick replies, offline wake-word listening (Vosk), encrypted ZIP/plain ZIP backup and restore, scheduled export, bug report and crash log, privacy policy and terms screens, fonts (Orkhon, Serif, Monospace), one-hand mode.
  - Still partial: handwriting recognises one character at a time only; Android TV uses the same responsive UI with D-pad focus (no dedicated 10-foot layout); SD card detection and installation are supported but data migration and storage management are not; the 70% test coverage target is not measured (146 unit tests cover the pure logic, no instrumented tests).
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
  - Still missing or limited: voice cloning and audio import (no free lightweight offline engine); 40+ interface languages (FR/EN/TR built in + 19 downloadable packs, 22 total; 4 rare Turkic languages not covered); fastlane/device screenshots (no device); signed APK/AAB (needs your keystore); GitHub Releases with SHA-256 (not published); reproducible build not verified; 70% coverage not reached (UI is not covered); the database itself is not fully encrypted per profile (exports/backups are encrypted AES-256); in incognito, notes and documents cannot be saved, changed or exported, ZIP backups (manual and scheduled), restores and handwriting PNG exports are blocked, and all other local writes (settings, style profile, font and image import, profiles, permissions, automations, calendar, reminders, scheduled messages, history, storage, logs and diagnostics) are blocked with a clear message; note images stay in internal storage; Wi-Fi/Bluetooth/airplane cannot be toggled directly on Android 11+ (settings panels open instead).
- v0.7.1: built-in avatar gallery (9 avatars: Orkhun robot, 4 robot heads, 4 mini characters) chosen in Settings, with one avatar per AI profile (profile cards, profile creation and edition). An imported image still overrides the avatar.
- Not yet tested on a physical Android device.

---

## Français

**Assistant personnel AI intelligent, privé et multi-appareil.**

Orhun AI est un assistant Android conçu pour fonctionner prioritairement hors ligne, garantissant une confidentialité maximale tout en offrant des fonctionnalités avancées d'intelligence artificielle. Il est particulièrement optimisé pour le support des langues turciques et utilise une interface innovante sous forme d'overlay flottant.

### ✨ Fonctionnalités Principales

- **IA hors ligne** : utilise un modèle de langage libre local (liste vérifiée : Qwen2.5 0.5B, Qwen2.5 1.5B, Mistral 7B Instruct v0.3, tous en licence Apache-2.0, format GGUF) avec llama.cpp. Le modèle est téléchargé une fois depuis Hugging Face, puis fonctionne sans internet.
- **Choix des modèles selon l'appareil** : l'onglet Assistant lit la RAM, le stockage libre, le nombre de cœurs et le type de processeur de l'appareil. Il indique le modèle recommandé pour cet appareil, signale les modèles trop lourds (RAM ou stockage insuffisants) et désactive leur téléchargement. Une recherche Hugging Face optionnelle trouve d'autres modèles GGUF libres (licences libres connues uniquement) qui tiennent sur l'appareil.
- **Voix hors ligne** : reconnaissance vocale avec les petits modèles Vosk (français, anglais, turc ; licence Apache-2.0, environ 40 Mo chacun), téléchargés une fois. Utilise la reconnaissance Android si aucun modèle Vosk n'est installé.
- **Commandes locales** : « ouvre YouTube », « volume plus/moins », « joue », « pause », « suivant », « retour », « accueil », « applications récentes » (FR/EN/TR).
- **Support turcique** : interface en français, anglais et turc, logo en runes d'Orkhon, recherche phonétique des contacts adaptée aux langues turciques.
- **Packs de langue** : 19 autres langues (espagnol, allemand, italien, portugais, russe, arabe, chinois, japonais, coréen, hindi, latin, azéri, turkmène, ouzbek, kazakh, kirghize, ouïghour, tatar, bachkir) téléchargeables au choix dans l'assistant ou les paramètres ; chaque pack contient les textes, les mots des commandes et le modèle vocal Vosk quand il existe. Voir `docs/GUIDES.md`.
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
  - Synchronisation multi-appareils : serveur TCP + NSD et messages signés (`ORHUN1|jeton|commande|données`). L'appairage se fait dans Paramètres : saisir le même jeton sur les deux appareils, puis activer la synchronisation. Un bouton « Rechercher des appareils sur le réseau » liste les appareils Orhun du même Wi-Fi (nom, adresse, port), sans transmettre le jeton. Pas encore testé sur deux appareils.
  - Écriture manuscrite : reconnaissance hors ligne d'un caractère à la fois (chiffres 0-9 et lettres majuscules A-Z) par comparaison avec des modèles de tracés intégrés ; un pad d'écriture est dans l'onglet Assistant.
  - Voix : lecture des réponses avec la voix du système Android ; la vitesse et la hauteur se règlent dans Paramètres. **Le clonage vocal n'est pas disponible** (aucun moteur de clonage hors ligne libre et léger n'est intégré).
- Phase 5 (v0.6.0 : profils, incognito, automatisations, outils, extras Android) – faite dans le code, pas encore essayée sur un appareil :
  - Profils : principal, personnalisé, enfant et invité, chacun avec son nom d'IA, personnalité, langue, thème et mot d'activation. Les réglages sont isolés par profil ; notes, documents et chat partagent la même base locale. Une clé AES-256 par profil est disponible pour les exports chiffrés.
  - Incognito : pas de chat enregistré, pas de journal, pas d'internet, pas de contrôle d'applications, pas de rédaction de documents, notes et documents non enregistrables, non modifiables ni exportables, pas de sauvegarde ZIP manuelle ou planifiée, pas de restauration, pas d’export PNG de l’écriture manuscrite, pas d'apprentissage des contacts ; toute écriture locale est bloquée avec un message clair (réglages et préférences, profil de style, import de police et d’image, profils et permissions, automatisations, agenda, rappels et messages programmés, historique, stockage et carte SD, journaux et diagnostics) ; overlay discret avec bordure rouge ; fermeture auto après inactivité (5 min par défaut) ; bouton Panic qui efface historique, journal et historique média.
  - Permissions par application : autoriser / refuser / une fois / demander pour les applications tierces, applications bancaires bloquées par défaut, journal des actions (consultable et effaçable).
  - Automatisations : scénarios « si condition alors action » (heure, jour, batterie, Wi-Fi, internet, notification, mot d'activation), commandes personnalisées (« quand je dis X alors faire Y »), rappels, ajout d'événement au calendrier et agenda du jour.
  - Outils : calculatrice et conversions, convertisseur de runes Orkhon (police Noto Sans Old Turkic, licence OFL), météo (Open-Meteo), actualités (RSS), recherche web (DuckDuckGo/Wikipédia), traduction hors ligne avec le modèle local, recherche de fichiers, remplissage de formulaire.
  - Apprentissage du style : analyse avec consentement des textes de l'utilisateur, « écris comme moi » dans la rédaction IA et l'onglet Rédaction, export/import chiffré du profil stylistique.
  - Extras : clavier IA optionnel (IME), 3 widgets d'écran d'accueil (1x1, 2x2, 4x2), raccourcis d'application, réponses rapides aux notifications, écoute du mot d'activation hors ligne (Vosk), sauvegarde/restauration ZIP chiffrée ou simple, export planifié, rapport de bug et journal de crash, écrans de politique de confidentialité et conditions, polices (Orkhon, Serif, Monospace), mode une main.
  - Encore partiel : l'écriture manuscrite reconnaît un caractère à la fois ; Android TV utilise la même interface adaptative avec navigation D-pad (pas de mise en page 10-foot dédiée) ; carte SD détectée et installation possible mais pas de migration des données ni de gestion de l'espace ; l'objectif de 70 % de couverture n'est pas mesuré (146 tests unitaires couvrent la logique pure, pas de tests instrumentés).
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
  - Tests : 235 tests unitaires OK, rapport de couverture JaCoCo, squelette de tests instrumentés (non exécutés).
  - Encore manquant ou limité : clonage vocal et import audio (aucun moteur libre léger) ; 40+ langues d'interface (FR/EN/TR intégrés + 19 packs téléchargeables, soit 22 langues ; 4 langues turciques rares non couvertes) ; captures d'écran fastlane/appareil (pas d'appareil) ; APK/AAB signé (ta clé requise) ; GitHub Releases avec SHA-256 (non publiées) ; build reproductible non vérifié ; 70 % de couverture non atteint (couverture JaCoCo mesurée à 13 %, l'interface n'est pas couverte) ; la base n'est pas chiffrée en entier par profil (exports et sauvegardes chiffrés AES-256 par profil) ; en incognito, les notes et documents ne peuvent être enregistrés, modifiés ni exportés, les sauvegardes ZIP (manuelles et planifiées), la restauration et l’export PNG de l’écriture manuscrite sont bloqués, et toutes les autres écritures locales (réglages, profil de style, import de police et d’image, profils, permissions, automatisations, agenda, rappels, messages programmés, historique, stockage, journaux et diagnostics) sont bloquées avec un message clair ; les images des notes restent en stockage interne ; Wi-Fi/Bluetooth/avion ne peuvent pas être basculés directement sur Android 11+ (ouverture des panneaux de réglages).
- v0.7.1 : galerie de 9 avatars intégrés (robot Orhun, 4 têtes de robot, 4 mini-personnages) à choisir dans les paramètres, avec un avatar par profil d’IA (liste des profils, création et édition). Une image importée reste prioritaire sur l’avatar.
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
- **Çevrimdışı ses**: Vosk küçük modelleriyle konuşma tanıma (Fransızca, İngilizce, Türkçe; Apache-2.0, her biri yaklaşık 40 MB), bir kez indirilir. Vosk modeli yoksa Android tanıma kullanılır.
- **Yerel komutlar**: "YouTube'u aç", "sesi aç/kıs", "oynat", "duraklat", "sonraki", "geri", "ana ekran", "son uygulamalar" (FR/EN/TR).
- **Türk dilleri desteği**: Fransızca, İngilizce ve Türkçe arayüz, Orhun runeleri logosu, Türk dillerine uyarlanmış fonetik kişi arama.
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
  - Çoklu cihaz eşitleme: TCP + NSD sunucusu ve imzalı mesajlar (`ORHUN1|jeton|komut|veri`). Eşleştirme Ayarlar'da yapılır: iki cihazda aynı jetonu girin, sonra eşitlemeyi açın. Otomatik cihaz keşif ekranı henüz yok; iki cihazda test edilmedi.
  - El yazısı: tek seferde bir karakterin (0-9 rakamları ve A-Z büyük harfleri) yerleşik şablon eşleştirme ile çevrimdışı tanınması; Asistan sekmesinde bir yazı tahtası var.
  - Ses: yanıtlar Android sistem sesiyle okunur; hız ve perde Ayarlar'dan değiştirilebilir. **Ses klonlama kullanılamaz** (özgür ve hafif bir çevrimdışı klonlama motoru entegre edilmedi).
- Aşama 5 (v0.6.0: profiller, gizli mod, otomasyonlar, araçlar, Android ekstraları) – kodda tamam, cihazda denenmedi:
  - Profiller: ana, özel, çocuk ve misafir profilleri; her birinin kendi yapay zeka adı, kişiliği, dili, teması ve uyandırma kelimesi var. Ayarlar profil başına ayrıdır; notlar, belgeler ve sohbet aynı yerel veritabanını paylaşır. Şifreli dışa aktarma için profil başına AES-256 anahtarı vardır.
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
  - Hâlâ eksik veya kısmi: ses klonlama ve ses dosyası içe aktarma (özgür ve hafif çevrimdışı motor yok); 40+ arayüz dili (yalnızca FR/EN/TR); fastlane/cihaz ekran görüntüleri (cihaz yok); imzalı APK/AAB (senin anahtarın gerekli); SHA-256 ile GitHub Releases (yayınlanmadı); yeniden üretilebilir derleme doğrulanmadı; %70 kapsam ulaşılmadı (arayüz kapsanmıyor); "yalnızca RAM" gizli mod ve profil başına tüm veritabanı şifrelemesi katı değil (geçmiş/günlük silinir, veriler ayrılır, dışa aktarmalar şifrelenir); YZ modelleri ve içe aktarılan yazı tipleri dahili depolamada kalır (yalnızca dışa aktarmalar/yedekler SD'ye taşınır); özel komutlar için klavye kısayolları ve hareketler yapılmadı; Wi-Fi/Bluetooth/uçak modu Android 11+ üzerinde doğrudan değiştirilemez (ayar panelleri açılır).
- v0.7.1: ayarlarda seçilen 9 yerleşik avatarlık galeri (Orhun robotu, 4 robot kafası, 4 mini karakter); her YZ profilinin kendi avatarı var (profil listesi, oluşturma ve düzenleme). İçe aktarılan resim avatarın önüne geçer.
- Henüz gerçek bir Android cihazda test edilmedi.

---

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
