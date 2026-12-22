# Guide 04 — Export et sauvegarde

## Exporter une note ou un document

Dans l'éditeur d'une note ou d'un document, bouton **Exporter**. Formats disponibles (9) :

| Format | Extension |
|---|---|
| Texte | `.txt` |
| Markdown | `.md` |
| HTML | `.html` |
| CSV | `.csv` |
| JSON | `.json` |
| RTF | `.rtf` |
| Word | `.docx` |
| OpenDocument | `.odt` |
| PDF | `.pdf` |

Le fichier est enregistré dans **Téléchargements/Orhun** ou partagé selon l'écran. L'export PDF utilise la police Noto Sans Old Turkic si le texte contient des runes.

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
