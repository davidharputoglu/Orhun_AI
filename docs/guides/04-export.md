# Guide 04 — Export et sauvegarde

## Exporter une note ou un document

Dans l'éditeur d'une note ou d'un document, bouton **Exporter**. Formats disponibles (13) :

| Format | Extension |
|---|---|
| Texte | `.txt` |
| Markdown | `.md` |
| HTML | `.html` |
| CSV | `.csv` |
| JSON | `.json` |
| RTF | `.rtf` |
| Word | `.docx` |
| Excel | `.xlsx` |
| PowerPoint | `.pptx` |
| LibreOffice Texte | `.odt` |
| LibreOffice Calc | `.ods` |
| LibreOffice Impress | `.odp` |
| PDF | `.pdf` |

Le fichier est enregistré dans **Téléchargements/Orhun** ou partagé selon l'écran. L'export PDF utilise la police Noto Sans Old Turkic si le texte contient des runes. Pour une note, les exports HTML, DOCX, XLSX, PPTX, ODT, ODS, ODP et PDF gardent les couleurs du texte (rouge, bleu, vert, turquoise, aigue-marine, orange, violet, rose, marron, gris) et les styles gras, italique et souligné. Dans Excel et Calc, chaque ligne du texte devient une ligne du classeur. Dans PowerPoint et Impress, chaque page de la note devient une diapositive. Le PDF contient aussi les dessins au doigt de chaque page (la gomme est respectée), les images jointes, les vidéos YouTube et la liste des vocaux et musiques joints (nom et durée), à la suite du texte ; le partage d'une note avec texte stylé ou coloré, dessin, image, vidéo YouTube ou audio (vocal/musique) envoie ce même PDF. Dans le PDF, chaque vidéo YouTube apparaît avec sa miniature (affiche téléchargée depuis `img.youtube.com`, ou cadre sombre hors ligne) et son lien ; la miniature et le lien sont des liens cliquables qui ouvrent la vidéo. Quand une note contient un dessin, chaque page de la note commence sur une nouvelle page PDF pour garder son texte et son dessin ensemble. Le dessin garde les proportions de la zone de dessin de l'écran où il a été fait (par exemple l'écran large de la TV). Pour les exports XLSX, PPTX, ODS et ODP, un fichier `.txt` du même nom est aussi créé dans **Téléchargements/Orhun** avec le titre et le texte brut. Dans la fenêtre d'export, le champ **Nom du fichier** est prérempli avec le titre ; on peut le modifier avant de choisir le format. L'extension est ajoutée automatiquement et le titre à l'intérieur du document ne change pas. Tous les exports remplacent le fichier existant du même nom et de la même extension, sans copie « (1) » ou « (2) ».

## Sauvegarde complète

**Paramètres → Sauvegarde & export** :

- **Exporter en ZIP** : archive non chiffrée.
- **Exporter chiffré (mot de passe)** : ZIP chiffré AES-256-GCM, clé dérivée par PBKDF2. Le mot de passe doit être assez long (l'export échoue sinon).
- **Importer une sauvegarde** : relit l'archive (ZIP simple ou chiffrée avec le bon mot de passe).
- **Export automatique** : tous les X jours (0 = jamais), planifié par Android.

Contenu de l'archive : notes, documents, commandes personnalisées, scénarios, échantillons de style et historique de conversation, au format JSON (`manifest.json`, `notes.json`, `documents.json`, `commands.json`, `scenarios.json`, etc.).

## Profil stylistique

**Paramètres → Style d'écriture** : export et import chiffrés par mot de passe, séparés de la sauvegarde générale.

## Limites

- La sauvegarde globale est un ZIP de fichiers JSON. L'export « tous formats » (PDF, CSV, DOCX…) s'applique aux notes et documents, pas à toute la base. Les statistiques d'export ne sont pas garanties dans toutes les versions.
- Une sauvegarde importée peut créer des doublons ou remplacer des entrées de même identifiant.
- **Non testé sur un appareil réel.**
