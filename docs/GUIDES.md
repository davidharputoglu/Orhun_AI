# Orhun AI — Guide utilisateur / User Guide

Ce guide décrit les fonctions présentes dans le code (version 0.2.3). L'interface Android TV, les notes enrichies, les exports et le remplacement des fichiers ont été vérifiés sur émulateur Android TV ; certaines fonctions n'ont pas encore été essayées sur un appareil réel : voir « Limites connues ».

This guide describes features present in the code (version 0.2.3). The Android TV interface, enriched notes, exports and file replacement were checked on an Android TV emulator; some features have not yet been tried on a real device: see "Known limits".

## Guides détaillés / Detailed guides

Guides séparés dans [`docs/guides/`](guides/) :

- [01 — Mot d'activation](guides/01-wake-word.md) · [02 — Clonage vocal (profil TTS léger)](guides/02-clonage-vocal.md) · [03 — Clavier AI](guides/03-clavier-ai.md) · [04 — Export et sauvegarde](guides/04-export.md)
- [05 — Personnalités](guides/05-personnalites.md) · [06 — Nom de l'IA](guides/06-nom-ia.md) · [07 — Traduction](guides/07-traduction.md) · [08 — Permissions](guides/08-permissions.md)
- [09 — Carte SD et stockage](guides/09-carte-sd.md) · [10 — Robot flottant](guides/10-interaction-overlay.md) · [11 — Bloc-notes](guides/11-bloc-notes.md) · [12 — Contrôle des applications](guides/12-controle-applications-tierces.md)
- [13 — Internet hors ligne/en ligne](guides/13-internet-online-offline.md) · [14 — Rédaction de documents](guides/14-redaction-documents.md) · [15 — Remplissage de formulaires](guides/15-remplissage-formulaires.md) · [16 — Apprentissage du style](guides/16-apprentissage-style.md)
- [17 — Contacts](guides/17-contacts.md) · [18 — Applications préférées](guides/18-applications-preferees.md) · [19 — Langues turciques](guides/19-langues-turciques.md) · [20 — Compatibilité Android 11](guides/20-compatibilite-android-11.md)
- [21 — Déploiement](guides/21-deploiement.md) · [22 — Liste des permissions](guides/22-liste-permissions.md) · [23 — Polices et licences](guides/23-polices-et-licences.md)

Documents légaux en PDF : [PRIVACY.pdf](PRIVACY.pdf) · [TERMS.pdf](TERMS.pdf) (sources Markdown à la racine : `PRIVACY.md`, `TERMS.md`).

---

## 1. Premier lancement / First launch

1. Installer l'APK (Android 11 ou plus).
2. L'application ne s'ouvre pas en plein écran : elle lance l'assistant. Au premier lancement, l'onboarding (29 étapes) demande : langue, police, nom et personnalité de l'IA, thème, mode internet, permissions, overlay, applications préférées, consentements style/contacts, wake word, voix, tutoriels, profil, appareil, carte SD et clause de non-responsabilité.
3. Après l'onboarding, un robot flottant apparaît. Il faut autoriser « Afficher par-dessus d'autres applications » (overlay) et les notifications.

First launch: 29-step onboarding (language, font, AI name and personality, theme, internet mode, permissions, overlay, preferred apps, style/contact consents, wake word, voice, tutorials, profile, device, SD card, legal notice). Then the floating robot overlay starts; allow overlay and notification permissions.

## 2. Robot flottant / Floating overlay

- Simple tap : champ de saisie rapide (texte) + bouton micro.
- Discussion en bulles : après l’envoi (texte ou voix), la bulle du robot s’écrit progressivement, puis le message de l’utilisateur s’affiche à droite. Lecture vocale au rythme de la voix si activée.
- Menu (tap long) : taille (petit, moyen, grand), image (galerie), paramètres, masquer.
- Glisser le robot : déplacement ; il se fixe au bord si l'option est active.
- Paramètres → Robot : taille, opacité (50–100 %), fixation au bord, image importée, et galerie de 9 avatars intégrés. Chaque profil garde son avatar.
- En mode Incognito, l'overlay devient discret (bordure rouge) et aucune commande d'application tierce n'est permise.

## 3. Onglets principaux / Main tabs

Barre du bas : Notes, Contacts, Rédaction, Assistant, Paramètres. Le menu latéral (icône ☰) donne accès aux Profils, Automatisations, Outils, Journal des actions, Notifications, Polices, Orkhon, Export, etc.

### Notes
Créer, modifier, rechercher, épingler, archiver, corbeille (30 jours), tags, catégories, coller, partager, exporter en 13 formats (TXT, MD, HTML, CSV, JSON, RTF, DOCX, XLSX, PPTX, ODT, ODS, ODP, PDF). Bloc-notes parchemin et runes Orkhon, pages illimitées, gras/italique/souligné, 10 couleurs de texte, images jointes, vocaux/musiques, dessin au doigt, historique de versions avec restauration, bouton « Coller le lien ». Le PDF et le partage PDF gardent le texte stylé, les dessins, les images, les miniatures YouTube et la liste des audios.

### Contacts
Recherche phonétique et floue (ex. « Emre Cep » ≈ « aimerais », Double Metaphone), appel / SMS / WhatsApp avec confirmation, applications préférées par action (messages, appels, fichiers), corrections apprises, journal des contacts contactés (effaçable), incognito = pas d'apprentissage. Autorisation par application (Autoriser / Refuser / Une fois / Demander), applications bancaires bloquées par défaut.

### Rédaction / Writing
Modèles (lettre, email, rapport, motivation, réseaux sociaux) + texte libre, rédaction assistée par l'IA locale, styles (utilisateur, soutenu, familier, professionnel, juridique, créatif, académique, personnalisé), export en 13 formats (TXT, MD, HTML, CSV, JSON, RTF, DOCX, XLSX, PPTX, ODT, ODS, ODP, PDF). Dans la fenêtre d'export, le champ « Nom du fichier » est prérempli avec le titre et modifiable ; l'extension est ajoutée automatiquement et le titre interne ne change pas. Chaque export remplace le fichier existant du même nom, sans copie « (1) » ou « (2) ». Option « écris comme moi ». Historique des versions avec restauration et **comparaison ligne par ligne**.

### Messages « chiffrés » en runes
Ce n’est pas un vrai chiffrement : le texte est transcrit en runes Orkhon (une rune par lettre). Outils → Runes Orkhon ou partage vers Orhun. En chat : « chiffre <texte> » et « déchiffre <runes> ».

### Assistant (IA)
- Raccourcis clavier : Entrée ou Ctrl+Entrée envoie ; Maj+Entrée passe à la ligne ; Échap arrête la génération. Gestes : glisser sur la bulle ferme la discussion.
- Messages WhatsApp / SMS / Telegram / Messenger / Signal / Instagram : ouverture pré-remplie, envoi automatique par accessibilité quand le service Orhun est activé et l'application autorisée (WhatsApp, Telegram, Messenger, Signal, Instagram), messages programmés (WhatsApp automatique ; notification pour les autres).
- Profil de l'appareil : RAM, stockage libre, cœurs, processeur. Modèle recommandé, compatible ou bloqué.
- Liste vérifiée : Qwen2.5 0.5B, Qwen2.5 1.5B, Mistral 7B Instruct v0.3 (Apache-2.0, GGUF). Recherche Hugging Face optionnelle (licences libres connues).
- **Repli IA en ligne optionnel** : API compatible OpenAI (URL de base, modèle, clé stockée localement), désactivé par défaut, soumis au consentement internet, interdit en incognito et profil Enfant.
- **Apprentissage des habitudes** : option locale (compteurs de demandes/heures), injectée dans la consigne système si activée, hors incognito.
- Voix hors ligne : Vosk small (29 langues téléchargeables, dont FR, EN, TR, ES, DE, IT, PT, RU, ZH, JA, KO, HI, KK, KY, UZ et 14 autres). Repli sur la reconnaissance Android si aucun modèle Vosk.
- Écriture manuscrite : pad dans l'onglet Assistant, reconnaissance de lignes de plusieurs caractères (minuscules, chiffres, lettres turques ç ğ ı ö ş ü, calculs et formes simples), insertion dans une note et export PNG/PDF.
- Filtre Enfant : demandes interdites bloquées, réponses filtrées, commandes limitées (pas d'appels, fichiers, e-mail, export, incognito, contrôle d'applications ; messages seulement vers un contact enregistré).
- Commandes comprises sans IA : ouvrir une application, volume, lecture/pause/suivant/précédent, retour, accueil, applications récentes, alarme (« mets une alarme à 7h »), changement de police, réglages clavier, permissions accordées, stockage, licence, GitHub, contribution.
- Autres commandes : calcul et conversions, météo, actualités, recherche web, recherche de fichiers, traduction, rappel, rendez-vous, note, profil, incognito.

### Outils
Calculatrice et conversions, météo (Open-Meteo), actualités (RSS), recherche web (DuckDuckGo/Wikipédia), recherche locale de fichiers, **recherche locale globale** (notes, documents, historique, commandes, scénarios, traductions, contacts, fichiers), traduction avancée (texte, conversation, qualité rapide/équilibrée/précise, détection de langue, historique, favoris), formulaires PDF/Cerfa et documents, runes Orkhon.

## 4. Profils, chiffrement et incognito / Profiles, encryption and Incognito

- Chaque profil utilisateur possède **sa propre base SQLCipher chiffrée AES-256** (fichier distinct) et sa propre clé aléatoire emballée par Android Keystore. Les données d'un profil ne sont pas déchiffrables avec la clé d'un autre. L'ancienne base unique est migrée sans perte (sauvegarde `.bak`).
- Profils : Principal, personnalisés, Invité (temporaire, effacé à la sortie), Enfant (filtre de contenu, commandes limitées, limite quotidienne, internet et contrôle d'applications bloqués). Verrouillage par code PIN, **motif 3x3** ou biométrie de l'appareil (visage si disponible). Chaque profil a son nom d'IA, personnalité, langue, thème, wake word, style, permissions, applications préférées et modèle vocal.
- Incognito : conversation et données temporaires en RAM uniquement, pas d’internet, pas de journal, pas de contrôle d'applications, pas de rédaction IA, notes/documents non enregistrables, non modifiables ni exportables, sauvegardes et restauration bloquées, écritures locales bloquées avec message clair. Bouton « Panique », fermeture automatique après inactivité, bordure rouge, captures d'écran bloquées, notifications Orhun masquées.

## 5. Scénarios, commandes personnalisées, rappels / Automations

- Scénario : « Si [condition] alors [action] ». Conditions : heure, jour, batterie, Wi-Fi, internet, notification, application ouverte, wake word, nom de l'IA, lieu, événement du calendrier. Actions : notification, ouvrir/contrôler une application, lire un texte, thème, incognito, URL, note, SMS, appel, fichier, e-mail, presse-papiers, traduction, lecture à voix haute, panneaux Wi-Fi/Bluetooth/avion/internet, IA, document, formulaire, capture d'écran, musique, podcast, export, langue.
- Commandes personnalisées : « Quand je dis [phrase] alors faire [action] » (plusieurs phrases, variables, catégories, import/export, suggestions).
- Rappels et agenda : « Rappelle-moi de [action] à [heure] », « ajoute un rendez-vous… », agenda du jour modifiable/supprimable.

## 6. Notifications et wake word

- Réponses rapides contextualisées (style formel/familier), traduction avec le modèle local, réponse vocale, historique, catégories, filtre, résumé.
- **Overlay discret de notifications TV** : carte 4 s en haut à droite sur Android TV (nécessite la permission overlay, désactivable, masqué en incognito).
- Wake word : mot personnalisé, reconnaissance hors ligne Vosk, sensibilité réglable, mode chuchotement, vibration, historique, vérification du locuteur par échantillons vocaux. Écran éteint et batterie < 1 %/jour non garantis ni mesurés.

## 7. Clavier, widgets, raccourcis / Keyboard, widgets, shortcuts

- Clavier AI : activer dans Paramètres → Clavier, puis choisir « Orhun AI ». Barre d'outils : IA, micro, presse-papiers, traduction, capture d'écran, correction orthographique en direct, continuation IA, thèmes (clair/sombre/turquoise/vert/violet/haut contraste), contacts fréquents.
- Widgets : 1x1, 2x2, 4x2. Raccourcis : Notes, IA, Voix, Incognito.

## 8. Export, sauvegarde, journal / Export, backup, log

- Export des notes et documents : 13 formats.
- Sauvegarde complète : ZIP clair ou chiffré AES-256-GCM + PBKDF2. Contient notes, documents, commandes, scénarios, chat, permissions, échantillons de style, **réglages, applications préférées, corrections de contacts, profils vocaux (métadonnées)**, statistiques et CSV. Restauration validée et bornée, interdite en incognito.
- **Exporter vers un autre emplacement / cloud** via le sélecteur système Android (SAF/Drive/Nextcloud…) et **Partager la sauvegarde** (chooser). Planification automatique tous les X jours.
- Journal des actions consultable et effaçable ; rapport de bug et export des journaux ; crash log local.

## 9. Polices et runes Orkhon

- 21 polices libres : Roboto, Lato, Open Sans, Montserrat, Caveat (manuscrite), Noto Sans, Noto Sans Turkish/Azerbaijani/Kazakh/Uzbek/Turkmen/Kyrgyz/Tatar/Arabe, EB Garamond (Latin Classical), Noto Serif, Orkhon/Yenisei (runes), Serif, Monospace, police personnalisée .ttf/.otf.
- Convertisseur latin turc → runes Orkhon (Unicode U+10C00, police Noto Sans Old Turkic, licence SIL OFL).

## 10. Android TV, tablettes, écrans

- Interface adaptative Compose (rail latéral tablette/TV, mise à l'échelle 10-foot, mode une main, paysage, clavier physique, stylet).
- **Android TV dédiée** : écran d'accueil 10 pieds, navigation D-pad, télécommande vocale (assistante/recherche), recommandations, minuterie de sommeil, overlay de notifications TV. Notes, exports et remplacement des fichiers accessibles à la télécommande. Vérifié sur émulateur Android TV (Android 13, 1920×1080) ; pas encore testé sur TV physique.

## 11. Carte SD et stockage / SD card and storage

- `android:installLocation="auto"`, détection de la carte SD à l'onboarding, alerte si moins de 3 Go libres, affichage de l'espace utilisé/disponible, estimations, test de vitesse, alertes de retrait.
- Modèles d'IA, voix Vosk, polices importées, images des notes et exports/sauvegardes peuvent être déplacés vers la carte SD.
- **Base de données active** : boutons « Déplacer la base sur la carte SD » / « Ramener la base en interne ». Fermeture propre de Room, copie vérifiée (taille + SHA-256), bascule du pointeur, réouverture, suppression de l'ancienne copie, retour arrière en cas d'échec. Progression réelle, temps restant estimé et dialogue bloquant. Si la carte est retirée, une notification claire est affichée et l'application se replie sur l'interne.
- La migration complète (`StorageMigration.migrateAllToSd`) sauvegarde, copie, déplace réellement la base et conserve un rollback.

## 12. F-Droid et builds

- Dépôt : https://github.com/davidharputoglu/Orhun_AI — licence GPL-3.0. CI GitHub Actions (tests, APK debug, release APK/AAB).
- Métadonnées F-Droid : `metadata/com.harputoglu.orhun.yml`. Fastlane : `fastlane/metadata/android/` (fr-FR, en-US, tr-TR).
- Build : `./gradlew assembleDebug testDebugUnitTest` ; release : `./gradlew assembleRelease bundleRelease` (signature via `keystore.properties` ou `ORHUN_*`).
- Versions épinglées : JDK 17, NDK 26.1.10909125, CMake 3.22.1, Gradle wrapper, SDK 35.
- **Limite F-Droid** : les bibliothèques natives `llama.cpp` sont précompilées dans `app/src/main/jniLibs/` (le CMake les importe). F-Droid exige de les reconstruire depuis les sources : il faut ajouter les sources complètes de `llama.cpp` et un CMake de build avant soumission. Le tag `v0.2.3` (versionCode 5) reste à créer sur le commit final.

## Limites connues / Known limits

- **Pas encore testé sur un appareil Android réel** (téléphone, tablette, TV). L'émulateur Android TV a vérifié l'interface TV, les notes, les 13 formats d'export, le remplacement des fichiers et le nettoyage ; la compilation, les tests unitaires JVM ciblés et les builds APK debug / release non signé / AAB sont vérifiés ; les tests instrumentés ne sont pas exécutés.
- **Clonage vocal** : profil léger hors ligne (analyse F0/spectre, import audio, réglage hauteur/débit du TTS Android), **pas un clonage neuronal** ; pas de modèle TTS entraîné localement de 100–300 Mo.
- **Langues** : interface et 39 packs (42 langues, dont 29 langues/dialectes turciques et le latin). Les packs turciques rares sont minimaux (textes manquants en français). Traduction hors ligne via le modèle local, secours MyMemory en ligne avec consentement ; qualité non garantie pour les langues rares. Voix Vosk : 29 langues disponibles (aucun modèle officiel pour les autres langues turciques).
- **Écriture manuscrite** : lignes de plusieurs caractères (minuscules, chiffres, lettres turques ç ğ ı ö ş ü), calculs de base et formes simples ; pas de majuscules accentuées, de ponctuation complète, de formules complexes ni de schémas/diagrammes avancés.
- **Applications tierces** : envoi automatique par accessibilité (WhatsApp, Telegram, Messenger, Signal, Instagram) et appels avec clic sur le bouton d'appel : sélecteurs non testés sur appareil, échec possible selon la version de l'application ; repli sur l'ouverture pré-remplie. Instagram exige un nom d'utilisateur. YouTube/Spotify : liens profonds (ID/URL/URI) et recherche + clic sur le premier résultat. Wi-Fi, Bluetooth, mode avion : panneaux de réglages Android (Android 11+ interdit le basculement direct).
- **Profil Enfant** : filtre par mots-clés FR/EN/TR (faux positifs/négatifs possibles), temps d'écran, blocage internet/contrôle d'applications, commandes limitées ; pas de classification de contenu par IA.
- **Carte SD** : déplacement réel de la base et des fichiers non testé sur carte réelle ; retrait à chaud : alerte et repli interne, les données écrites pendant l'absence de la carte peuvent ne pas être reportées sur la carte au retour.
- **Wake word** : écran éteint et batterie < 1 %/jour non garantis ni mesurés ; reconnaissance du locuteur expérimentale.
- **IA en ligne** : nécessite une URL/modèle/clé fournis par l'utilisateur ; non testée avec un vrai fournisseur ; refusée en incognito/profil Enfant/hors consentement.
- **Synchronisation** : découverte réseau + jeton partagé ; pas testée sur deux appareils.
- **Android TV / tablette** : écran TV, notes, exports, commandes D-pad/vocales, recommandations, veille et overlay de notifications vérifiés sur émulateur Android TV ; pas encore testés sur TV ou tablette physiques.
- **Distribution** : APK debug 0.2.3 (versionCode 5) vérifié et installé sur émulateur TV ; APK release non signé et AAB produits par Gradle ; signature absente tant que la clé n'est pas fournie ; APK ignoré par git (à joindre aux GitHub Releases) ; pas de captures d'écran fastlane ; build reproductible non vérifié.
- **F-Droid** : bibliothèques natives `llama.cpp` précompilées à reconstruire depuis les sources ; tag `v0.2.3` à créer.
