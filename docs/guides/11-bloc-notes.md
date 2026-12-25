# Guide 11 — Bloc-notes

Le bloc-notes est intégré à Orhun. Les notes sont stockées localement (base Room).

## Fonctions

- Créer, modifier, supprimer une note : titre, contenu, catégorie, tags.
- **Note rapide** : sur l'accueil TV, le bouton « Note rapide » de l'en-tête (à côté de l'heure) ouvre directement une nouvelle note dans l'éditeur, sans passer par l'onglet Notes. Dans l'écran principal, l'icône crayon « Note rapide » de la barre du haut fait la même chose depuis n'importe quel onglet. La note utilise le même stockage et les mêmes pages que les autres notes.
- Épingler, archiver, corbeille (les notes supprimées sont vidées après 30 jours).
- Recherche dans le titre, le contenu et les tags.
- Coller du texte depuis le presse-papiers, ou bouton **Coller le lien** dans l'éditeur pour insérer le lien copié.
- Partager une note vers une autre application. Si la note contient un texte stylé ou coloré, un dessin au doigt, une image jointe, une vidéo YouTube ou un audio (vocal/musique), le partage envoie un fichier PDF avec le texte (couleurs et styles gras, italique, souligné compris), les dessins, les images, les vidéos et la liste des vocaux/musiques ; sinon le texte simple est partagé.
- Un lien ou texte partagé depuis une autre application vers Orhun peut être ajouté au bloc-notes (bouton **Ajouter au bloc-notes** dans l'écran de partage).
- Images jointes (galerie ou capture partagée), historique des versions illimité avec restauration.
- **Vidéos YouTube** : bouton « Ajouter une vidéo YouTube », coller le lien (vidéo officielle ou non officielle : youtube.com/watch, youtu.be, shorts, live, embed, musique). La note affiche alors la miniature (affiche) de la vidéo, cliquable pour l'ouvrir, et le lien en dessous. Bouton « Retirer la vidéo » pour l'enlever. Aucun service Google requis. Les vidéos apparaissent aussi dans l'export PDF et le partage PDF de la note : miniature cliquable, lien cliquable, à la suite du texte et des dessins.
- Exporter une note en 13 formats (TXT, MD, HTML, CSV, JSON, RTF, DOCX, XLSX, PPTX, ODT, ODS, ODP, PDF). Dans la fenêtre d'export, le champ « Nom du fichier » permet de changer le nom du fichier. Les exports XLSX, PPTX, ODS et ODP créent aussi un fichier `.txt` du même nom avec le titre et le texte brut.
- **Runes Orkhon** : bouton « Runes Orkhon » pour afficher le texte de la note en runes et l'insérer à la fin. « Tout en runes » convertit le titre et le contenu en runes, puis « Revenir en latin ». Pour convertir séparément : « Titre en runes » / « Titre en latin » (titre seul) et « Contenu en runes » / « Contenu en latin » (pages seules).
- **Présentation parchemin** : fond papier ancien, encres brunes, écriture manuscrite (police Caveat) et lignes de papier dans l'éditeur. Chaque page a son propre parchemin : teinte, taches, plis et lignes changent d'une page à l'autre. Les runes s'affichent avec la police vieux-turc.
- **Couleur du texte** : sélectionner du texte puis choisir Rouge, Bleu, Vert, Turquoise ou Aigue-marine (l'aperçu et la note affichent la couleur).
- **Liste de tâches** : bouton « Case à cocher » pour ajouter ou retirer « ☐ » au début de la ligne.
- **Enregistrement vocal et musique** : bouton « Enregistrer un vocal » (micro autorisé, refusé en incognito) et bouton « Importer une musique » qui accepte les fichiers audio courants (sélecteur Android, aucune permission de stockage). Sur un appareil sans sélecteur de fichiers (Android TV), la liste des fichiers audio de l'appareil s'affiche (accès aux fichiers audio demandé). Seuls les formats courants lisibles par Android sont pris en compte (mp3, m4a/aac, ogg, opus, wav, flac, etc.) ; les formats rares (wma, ape, modules de tracker…) sont ignorés par le sélecteur de secours et refusés s'ils sont choisis (« Format audio non pris en charge »). La lecture se fait avec « Lire », puis « Pause » / « Reprendre » et « Arrêter ». La durée de chaque vocal et musique (m:ss) s'affiche sous son nom. Chaque élément se supprime avec « Supprimer ». Les fichiers sont dans le dossier privé `note_audio`.
- **Son de tourne-page** : bouton « Choisir un son de page » (ou « Changer le son de page ») pour prendre n'importe quel fichier audio lisible par Android, et « Son de page d’origine » pour revenir au son intégré. Le son choisi est copié dans le dossier privé `note_sounds`.
- **Écriture au doigt et dessin** : sous la page, bouton « Dessiner / écrire au doigt », palette de six couleurs, « Gomme », « Annuler le dernier trait » (retire le dernier trait ou le dernier coup de gomme) et « Effacer la page ». Un dessin par page, rangé dans le dossier privé `note_ink`. Les dessins, les images jointes et les vidéos YouTube apparaissent dans l'export PDF et dans le partage PDF de la note, avec le texte de chaque page. Le PDF garde aussi les couleurs du texte (rouge, bleu, vert, turquoise, aigue-marine, orange, violet, rose, marron, gris) et les styles gras, italique et souligné. Le dessin garde les proportions de la zone de dessin de l'écran où il a été fait. Si la note contient un dessin, chaque page de la note commence sur une nouvelle page du PDF : le dessin reste avec le texte de sa page.
- **Pages** : boutons « Page précédente », « Page suivante » et « Nouvelle page ». Le nombre de pages n'est pas limité. Changer de page déclenche une animation de feuille qui se tourne et un son de papier. Les pages sont séparées par un saut de page dans le contenu de la note.
- **Orhun AI écrit une note** : dire par exemple « fais-moi un résumé de … et mets-le dans mon bloc-notes », « écris un rapport sur … dans mes notes » ou « prends une note : … ». La note est ajoutée au profil actif (refusé en mode incognito).
- Messages en runes : partage d'un texte reçu vers « Orhun — runes » pour le retranscrire, ou Outils → Runes Orkhon.

## Lisibilité

- Les notes sont visibles dans l'onglet Notes et l'écran d'accueil lit les dernières notes.
- Raccourci Android : appui long sur l'icône Orhun → Notes.

## Incognito

- En mode incognito, l’enregistrement d’une note est refusé avec un message clair. Rien n’est écrit sur le téléphone. C’est aussi le cas pour l’ajout d’une image dans une note, une image partagée vers Orhun, l’ajout d’un lien partagé, le bouton Coller le lien et une note créée depuis l’écriture manuscrite.
- Toujours en incognito, les actions sur les notes existantes sont refusées avec un message clair : épingler, archiver, supprimer, restaurer, vider la corbeille, restaurer ou effacer l’historique des versions, et exporter une note.

## Limites

- La mise en forme est légère (marqueurs **gras**, *italique*, __souligné__, couleurs), pas un éditeur WYSIWYG complet.
- Les images des notes suivent le stockage choisi (interne ou carte SD) ; la base active peut aussi être déplacée sur la carte SD (Paramètres → Stockage).
- **Non testé sur un appareil réel.**
