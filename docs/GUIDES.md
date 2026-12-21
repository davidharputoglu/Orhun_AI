# Orhun AI — Guide utilisateur / User Guide

Ce guide décrit les fonctions présentes dans le code (version 0.1). Certaines fonctions n'ont pas encore été essayées sur un appareil réel : voir « Limites connues ».

This guide describes features present in the code (version 0.1). Some features have not yet been tried on a real device: see "Known limits".

## Guides détaillés / Detailed guides

Guides séparés dans [`docs/guides/`](guides/) :

- [01 — Mot d'activation](guides/01-wake-word.md) · [02 — Clonage vocal (non disponible)](guides/02-clonage-vocal.md) · [03 — Clavier AI](guides/03-clavier-ai.md) · [04 — Export et sauvegarde](guides/04-export.md)
- [05 — Personnalités](guides/05-personnalites.md) · [06 — Nom de l'IA](guides/06-nom-ia.md) · [07 — Traduction](guides/07-traduction.md) · [08 — Permissions](guides/08-permissions.md)
- [09 — Carte SD et stockage](guides/09-carte-sd.md) · [10 — Robot flottant](guides/10-interaction-overlay.md) · [11 — Bloc-notes](guides/11-bloc-notes.md) · [12 — Contrôle des applications](guides/12-controle-applications-tierces.md)
- [13 — Internet hors ligne/en ligne](guides/13-internet-online-offline.md) · [14 — Rédaction de documents](guides/14-redaction-documents.md) · [15 — Remplissage de formulaires](guides/15-remplissage-formulaires.md) · [16 — Apprentissage du style](guides/16-apprentissage-style.md)
- [17 — Contacts](guides/17-contacts.md) · [18 — Applications préférées](guides/18-applications-preferees.md) · [19 — Langues turciques](guides/19-langues-turciques.md) · [20 — Compatibilité Android 11](guides/20-compatibilite-android-11.md)
- [21 — Déploiement](guides/21-deploiement.md) · [22 — Liste des permissions](guides/22-liste-permissions.md) · [23 — Polices et licences](guides/23-polices-et-licences.md)

Documents légaux en PDF : [PRIVACY.pdf](PRIVACY.pdf) · [TERMS.pdf](TERMS.pdf) (sources Markdown à la racine : `PRIVACY.md`, `TERMS.md`).

---

## 1. Premier lancement / First launch

1. Installer l'APK (Android 11 ou plus).
2. L'application ne s'ouvre pas en plein écran : elle lance l'assistant. Au premier lancement, l'assistant (onboarding) demande : langue, nom et personnalité de l'IA, thème, mode internet, permissions, détection de l'appareil et carte SD, puis la clause de non-responsabilité à accepter.
3. Après l'onboarding, un robot flottant apparaît. Il faut autoriser « Afficher par-dessus d'autres applications » (overlay) et les notifications.

First launch: onboarding (language, AI name and personality, theme, internet mode, permissions, device/SD card detection, legal notice). Then the floating robot overlay starts; allow overlay and notification permissions.

## 2. Robot flottant / Floating overlay

- Simple tap : champ de saisie rapide (texte) + bouton micro.
- Discussion en bulles : après l’envoi (texte ou voix), la bulle du robot s’écrit progressivement sous ses yeux, puis le message de l’utilisateur s’affiche à droite. Avec la lecture vocale, la réponse s’écrit au rythme de la voix ; sinon à vitesse de lecture. La réponse apparaît avec une petite animation (la bulle grandit doucement). Un tap sur la bulle ferme la discussion.
- Menu (tap long) : taille (petit, moyen, grand), image (galerie), paramètres, masquer.
- Glisser le robot : déplacement ; il se fixe au bord si l'option est active.
- Paramètres → Robot : taille, opacité (50–100 %), fixation au bord, image importée, et galerie de 9 avatars intégrés (tête de robot par défaut, 4 têtes de robot et 4 mini-personnages). Chaque profil d’IA garde son propre avatar ; l’image importée reste prioritaire sur l’avatar.
- En mode Incognito, l'overlay devient discret et aucune commande d'application tierce n'est permise.

## 3. Onglets principaux / Main tabs

Barre du bas : Notes, Contacts, Rédaction, Assistant, Paramètres. Le menu latéral (icône ☰) donne accès aux Profils, Automatisations, Journal des actions, Notifications, Polices, Orkhon, Export, etc. (selon la version).

### Notes
Créer, modifier, rechercher, épingler, archiver, corbeille (30 jours), tags, catégories, coller, partager, exporter (PDF, TXT, DOCX, Markdown…). Bouton « Runes Orkhon » : aperçu en runes turciques du texte, insertion à la fin de la note ou copie.

### Contacts
Recherche phonétique et floue (ex. « Emre Cep » ≈ « aimerais »), appel / SMS / WhatsApp avec confirmation, application préférée par action (SMS ou WhatsApp), corrections apprises, journal des contacts contactés (effaçable), mode Incognito = pas d'apprentissage. Avant d'agir dans une application tierce, l'application demande l'autorisation (Autoriser / Refuser / Une fois). Les applications bancaires sont bloquées par défaut.

### Rédaction / Writing
Modèles (lettre, email, rapport, motivation, réseaux sociaux) + texte libre, rédaction assistée par l'IA locale, export en 9 formats : TXT, MD, HTML, CSV, JSON, RTF, DOCX, ODT, PDF. Option « écris comme moi » : utilise le profil stylistique (apprentissage activé avec consentement). Bouton « Runes Orkhon » : aperçu en runes turciques, insertion dans le document ou copie (l’export PDF utilise la police Noto Sans Old Turkic si le texte contient des runes).

### Messages « chiffrés » en runes
Ce n’est pas un vrai chiffrement : le texte est simplement transcrit en runes Orkhon (une rune par lettre), que seuls les utilisateurs d’Orhun lisent facilement. Dans Outils → Runes Orkhon, un texte en latin s’affiche en runes ; un message reçu en runes redevient du texte normal (détection automatique). Boutons Coller, Copier, Partager (SMS, WhatsApp…). Un message reçu peut aussi être partagé directement vers Orhun (« Orhun — runes ») ou sélectionné avec « Traiter le texte » : Orhun affiche alors la retranscription et permet de la copier ou de la renvoyer. En chat : « chiffre <texte> » et « déchiffre <runes> ».

### Assistant (IA)
- Raccourcis clavier (clavier physique) : Entrée ou Ctrl+Entrée envoie le message ; Maj+Entrée passe à la ligne ; Échap arrête la génération en cours. Depuis le clavier à l'écran, la touche d'envoi envoie le message.
- Gestes : glisser horizontalement sur la bulle de réponse du robot ferme la discussion (comme un tap).
- Messages WhatsApp / SMS : « envoie un whatsapp à Emre : bonjour » ou « envoie un message à Emre pour dire à bientôt » (application préférée, ou WhatsApp/SMS selon le mot employé). L’application s’ouvre sur la conversation avec le texte pré-rempli ; il reste à appuyer sur Envoyer. Avec une heure : « programme un message à Emre demain à 14h30 pour dire bonjour » ou « envoie un sms à Emre à 9h05 : … » (une heure déjà passée aujourd’hui vaut pour demain). Envoi automatique WhatsApp : si le service d’accessibilité Orhun est activé (Paramètres Android → Accessibilité) et WhatsApp autorisé (dis « autorise WhatsApp »), Orhun ouvre la conversation à l’heure dite, vérifie le texte et appuie sur Envoyer. Sinon (SMS, accessibilité coupée, permission absente, écran verrouillé) une notification « Envoyer » ouvre la conversation avec le texte prêt. Les messages programmés sont replanifiés après un redémarrage ; le numéro doit être un portable (WhatsApp exige l’indicatif pays dans le contact). Commandes aussi en turc : « Emre'ye WhatsApp mesajı gönder: merhaba », « Emre'ye yarın saat 14:30'da mesaj gönder: yarın görüşürüz », « Emre'ye SMS gönder: geliyorum ».
- Bulles de bande dessinée : les messages de l’utilisateur sont à droite, ceux d’Orhun à gauche avec la pointe vers son avatar. Chaque bulle apparaît avec une petite animation (elle grandit doucement en 0,2 s). La réponse rapide du robot flottant s’affiche aussi en bulle à pointe.
- Profil de l'appareil : RAM, stockage libre, cœurs. Modèle recommandé, compatible, ou bloqué (RAM / stockage / processeur insuffisants).
- Liste vérifiée : Qwen2.5 0.5B, Qwen2.5 1.5B, Mistral 7B Instruct v0.3 (Apache-2.0, GGUF).
- Recherche Hugging Face optionnelle : licences libres connues seulement, fichiers qui tiennent sur l'appareil.
- Voix hors ligne : Vosk FR / EN / TR (téléchargés une fois) et, pour les autres langues téléchargées, modèle Vosk de la langue quand il existe (espagnol, allemand, italien, portugais, russe, chinois, japonais, coréen, hindi, kazakh, kirghize, ouzbek). Repli sur la reconnaissance Android si aucun modèle Vosk.
- Écriture manuscrite : pad dans l'onglet Assistant, un caractère à la fois (chiffres 0–9, lettres A–Z).
- Commandes comprises sans IA : ouvrir une application, volume, lecture / pause / suivant / précédent, retour, accueil, applications récentes.
- Autres commandes : calcul et conversions, météo, actualités, recherche web, recherche de fichiers, traduction (modèle local), rappel, rendez-vous, note, profil, incognito.

### Paramètres
Nom de l'IA, personnalité (9 choix), langue (FR/EN/TR inclus ; autres langues téléchargées au choix), thème, mode internet (hors ligne, à la demande, toujours, demander), robot, overlay, IA et voix, contacts, synchronisation multi-appareils (jeton partagé + NSD/TCP), profils, incognito, wake word, style d'écriture, polices, clavier, stockage, journal, à propos (version, licence GPL-3.0, dépôt GitHub, clause de non-responsabilité).

## 4. Profils et incognito / Profiles and Incognito

- Profils : Principal, personnalisés, Invité (temporaire, effacé à la sortie), Enfant (contrôles limités). Chaque profil a son nom d'IA, sa personnalité, sa langue, son thème et son wake word.
- Incognito : pas d'historique, pas de journal, pas de synchronisation, pas d'internet, pas de contrôle d'applications, pas de rédaction IA, notes et documents non enregistrables, non modifiables (épingler, archiver, supprimer, restaurer) ni exportables, sauvegardes ZIP manuelles et planifiées, restauration et export PNG de l’écriture manuscrite bloqués (message clair), et toutes les autres écritures locales bloquées avec un message clair : réglages et préférences, profil de style, import de police et d’image, profils et permissions, automatisations, agenda, rappels et messages programmés, historique, stockage et carte SD, journaux et diagnostics. Bouton « Panique » : efface immédiatement les données temporaires et sort du mode. Fermeture automatique après inactivité (réglable). Bordure rouge pour signaler le mode.

## 5. Scénarios, commandes personnalisées, rappels / Automations

- Scénario : « Si [condition] alors [action] ». Conditions : heure, jour, batterie, WiFi, internet, notification, application ouverte, wake word. Actions : notification, ouvrir une application, lire un texte, thème, incognito, URL, note.
- Commandes personnalisées : « Quand je dis [phrase] alors faire [action] » (plusieurs phrases séparées par des virgules, catégories, activation / désactivation).
- Rappels : « Rappelle-moi de [action] à [heure] » ou depuis les automatisations ; notification à l'heure dite (alarme exacte si autorisée).

## 6. Outils / Tools

- **Calculatrice et conversions** : tapez « calcule 12*3+5 » ou « convertis 5 km en miles ». Unités : longueur, masse, température, volume, données.
- **Météo** : « météo à Paris » (Open-Meteo, sans clé ; internet requis).
- **Actualités** : « actualités » ou « news » (flux RSS Google News selon la langue).
- **Recherche web** : « cherche [sujet] » (DuckDuckGo, repli Wikipédia ; internet requis).
- **Recherche locale** : « cherche le fichier [nom] » (documents, images, audio, vidéo de l'appareil).
- **Traduction** : « traduis [texte] en turc » (via le modèle local ; langues : français, anglais, turc et autres langues turciques).
- **Calendrier** : « ajoute un rendez-vous [titre] à [heure] » (ouvre l'application calendrier Android).

## 7. Clavier, widgets, raccourcis / Keyboard, widgets, shortcuts

- **Clavier AI** : activer dans Paramètres → Clavier, puis choisir « Orhun AI » comme clavier dans Android. Les claviers natifs restent disponibles. Barre d'outils : IA (ouvre l'assistant), micro, presse-papiers.
- **Widgets** : 1x1, 2x2, 4x2 sur l'écran d'accueil (saisie rapide, bouton IA, bouton voice).
- **Raccourcis** : appui long sur l'icône Orhun (Notes, IA, Voix, Incognito).

## 8. Notifications et wake word

- Réponses rapides : quand une notification de messagerie arrive, Orhun propose des réponses courtes et permet de répondre sans ouvrir l'application (si l'application accepte les réponses directes).
- Wake word : mot personnalisé (plusieurs variantes séparées par des virgules), reconnaissance hors ligne via le modèle Vosk installé. Fonctionne avec l'écran allumé ; écran éteint non garanti. Consommation batterie plus élevée quand activé : laissez-le désactivé si vous ne l'utilisez pas.

## 9. Export, journal, diagnostic / Export, log, diagnostics

- Export des notes et documents : 9 formats.
- Export complet : ZIP (non chiffré) ou ZIP chiffré (AES-256-GCM + PBKDF2, mot de passe choisi). Option de planification tous les X jours.
- Journal des actions : consultable et effaçable (internet, contrôle d'applications, documents, contacts, permissions, système).
- Rapport de bug : journal interne + version + appareil, à partager. Les journaux sont locaux.

## 10. Polices et runes Orkhon

- Copie de texte, choix de polices (système, serif, monospace, Orkhon).
- Convertisseur latin turc → runes Orkhon (Unicode U+10C00, police Noto Sans Old Turkic sous licence SIL OFL).

## 11. Android TV, tablettes, écrans

- Interface adaptative Compose, bannière TV, navigation au focus (D-pad), mode une main, prise en charge des grands écrans, paysage, clavier physique, stylet (écriture manuscrite).
- Android TV : les fonctions tactiles (pad manuscrit, overlay) demandent une souris ou une télécommande ; non testé sur TV.

## 12. Carte SD et stockage / SD card and storage

- Installation sur stockage externe possible (`installLocation="auto"`), détection de la carte SD à l'onboarding.
- Espace utilisé et disponible affiché dans Paramètres → Stockage ; alerte si moins de 3 Go libres.
- Les modèles d’IA (texte), les voix hors ligne Vosk et les polices importées peuvent être déplacés vers la carte SD puis ramenés en interne (Paramètres → Stockage). Sans carte SD ou après son retrait, l’application revient au stockage interne et ces fichiers ne sont plus disponibles.

## 13. F-Droid et builds

- Dépôt : https://github.com/davidharputoglu/Orhun_AI — licence GPL-3.0.
- Métadonnées F-Droid : `metadata/com.harputoglu.orhun.yml`. Métadonnées fastlane : `fastlane/metadata/android/`.
- Build : `./gradlew assembleDebug testDebugUnitTest` ; release : `./gradlew assembleRelease bundleRelease` (signature via `keystore.properties` ou variables `ORHUN_KEYSTORE`, `ORHUN_KEYSTORE_PASSWORD`, `ORHUN_KEY_ALIAS`, `ORHUN_KEY_PASSWORD`).
- Build reproductible : versions épinglées (JDK 17, NDK 26.1.10909125, CMake 3.22.1, Gradle wrapper). Les bibliothèques natives llama.cpp précompilées sont dans `app/src/main/jniLibs/` ; F-Droid demande de les reconstruire depuis les sources.

## Limites connues / Known limits

- **Pas encore testé sur un appareil Android réel** (téléphone, tablette, TV). Seuls la compilation, les tests unitaires JVM (271) et le rapport de couverture JaCoCo sont vérifiés ; les tests instrumentés ne sont pas exécutés.
- **Clonage vocal : non disponible.** Aucun moteur libre et léger n'est intégré. L'import audio et les profils vocaux clonés ne sont pas faits. La voix est celle du système Android (vitesse et hauteur réglables).
- **Langues** : interface, commandes et voix hors ligne intégrées en FR / EN / TR. 23 autres langues sont livrées dans les assets de l'APK et utilisables hors ligne immédiatement : espagnol, allemand, italien, portugais, russe, arabe, chinois, japonais, coréen, hindi, latin, azéri, turkmène, ouzbek, kazakh, kirghize, ouïghour, tatar, bachkir, tchouvache, sakha, tatar de Crimée, touva (26 langues au total). Un pack contient les textes des écrans, les mots des commandes et le modèle vocal Vosk de la langue quand il existe. Les packs peuvent aussi être téléchargés depuis le dépôt GitHub (`language-packs/<code>.json`) pour mise à jour. Les textes des packs sont traduits automatiquement lors de leur préparation, pas par l'application. 14 dialectes turciques rares ne sont pas couverts faute de moteur de traduction : gagaouze, karakalpak, koumyk, nogaï, karatchaï-balkar, altaï, khakas, chor, dolgan, turc khorassani, qashqai, salar, yugur occidental, khalaj. La traduction propose 42 langues avec le modèle local.
- **Écriture manuscrite** : reconnaissance d'une ligne de plusieurs caractères (minuscules, chiffres et quelques opérateurs), sans espaces ni ponctuation ; formes simples reconnues (ligne, cercle/ovale, rectangle, triangle) et calcul arithmétique de base (+ - x / parenthèses) ; pas de schémas complexes ni de formules élaborées.
- **Notes et documents** : mise en forme légère par marqueurs (**gras**, *italique*, __souligné__, couleurs), images dans les notes, historique de versions illimité par note/document ; la comparaison est un affichage vertical, pas un diff ligne à ligne. Un lien ou texte partagé depuis une autre application peut être enregistré dans le bloc-notes, et les notes ont un bouton « Coller le lien ».
- **Profils et incognito** : données séparées par profil (notes, documents, chat, commandes, scénarios, permissions par application, profils stylistiques, application préférée, mode/consentement internet, apprentissage des contacts et du style, traduction), PIN/empreinte ou biométrie de l'appareil (visage si disponible), limite enfant, exports et sauvegardes chiffrés AES-256. Pas de verrouillage par motif. En incognito, la conversation et les données temporaires restent en RAM uniquement et sont effacées à la sortie, à la fermeture automatique et avec Panic ; pas d’internet (ni téléchargement, ni synchronisation), pas de journal, pas d’historique de traduction ni de clavier, pas de rédaction IA, notes et documents non enregistrables, non modifiables (épingler, archiver, supprimer, restaurer) ni exportables, sauvegardes ZIP manuelles et planifiées, restauration et export PNG de l’écriture manuscrite bloqués (message clair), toutes les autres écritures locales bloquées avec un message clair (réglages, profil de style, import de police et d’image, profils, permissions, automatisations, agenda, rappels, messages programmés, historique, stockage et carte SD, journaux et diagnostics), pas de contacts appris, permissions non mémorisées, overlay discret à bordure rouge. La base elle-même n’est pas chiffrée en entier.
- **Contrôle des applications tierces** : ouverture, volume, lecture / pause / navigation ; recherche YouTube/Spotify avec clic sur le premier résultat si le service d'accessibilité est actif ; envoi WhatsApp automatique ; e-mail, itinéraire, recherche navigateur, vidéo YouTube et playlist Spotify par intentions ; capture d'écran via l'accessibilité. Pas d'envoi automatique direct dans Telegram, Messenger, Signal ou Instagram. Pas de contrôle précis garanti dans toutes les applis.
- **Wi-Fi, Bluetooth, mode avion, internet** : les scénarios ouvrent les panneaux de réglages Android (Android 11+ interdit le basculement direct).
- **Carte SD** : exports, sauvegardes, modèles d’IA (texte), voix hors ligne Vosk, polices importées et images des notes peuvent être déplacés sur la carte SD (copie vérifiée, retour en arrière si échec, progression affichée). La base de données reste en stockage interne. Alerte si moins de 3 Go libres. Le déplacement n’a pas été essayé sur un appareil réel.
- **Wake word** : dépend du modèle Vosk et du microphone ; sensibilité réglable, mode chuchotement (gain audio), vibration réglable et historique des activations. Pas de reconnaissance du locuteur par échantillons vocaux ; pas de garantie écran éteint ni de batterie < 1 %/jour mesurée.
- **Synchronisation** : un bouton « Rechercher des appareils sur le réseau » liste les appareils Orhun du même Wi-Fi (nom, adresse, port), sans transmettre le jeton ; le jeton reste à saisir sur les deux appareils. Pas encore testé sur deux appareils.
- **Android TV / tablette** : interface adaptative (rail latéral, mise à l'échelle 10-foot, Retour D-pad), non testée à la télécommande. Pas d'interface TV 10-foot dédiée, de télécommande vocale, de recommandations d'accueil ni de mode veille intelligent.
- **Distribution** : APK release non signé tant que `keystore.properties` ou les variables `ORHUN_*` ne sont pas fournis ; pas de GitHub Releases ni de captures d'écran fastlane (pas d'appareil) ; build reproductible non vérifié ; 70 % de couverture non atteint (271 tests unitaires, pas de tests d'interface/instrumentés/appareil).
- **F-Droid** : les bibliothèques natives précompilées devront être reconstruites par le serveur de build.
