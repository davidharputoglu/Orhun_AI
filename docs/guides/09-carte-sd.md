# Guide 09 — Carte SD et stockage

## Installation sur carte micro-SD

- Orhun déclare `android:installLocation="auto"` : Android peut installer l'application sur la carte SD si elle est disponible.
- Au premier lancement (onboarding), Orhun détecte une carte SD et te propose de l'utiliser.
- Sans carte SD, l'installation reste sur le stockage interne.

## Espace de stockage

- **Paramètres → Stockage** affiche l'espace utilisé et disponible, et alerte s'il reste moins de 3 Go libres.
- Les dossiers de l'application (modèles d'IA, voix, images des notes, polices, exports, sauvegardes, journaux, cache) sont affichés avec leur taille.

## Modèles d'IA, voix et polices sur la carte SD

- Bouton **« Déplacer modèles et polices vers la carte SD »** : déplace les modèles d'IA (texte), les voix hors ligne Vosk, les polices importées (.ttf/.otf) et les images des notes vers le dossier de l'application sur la carte SD.
- Un texte indique la progression de la migration.
- Avant le déplacement : contrôle de l'espace libre sur la carte (taille des fichiers + 1 Mo de marge), annulation des téléchargements en cours, déchargement du modèle d'IA en mémoire et arrêt temporaire de l'écoute du mot d'activation.
- La copie est vérifiée fichier par fichier (même taille). La source n'est supprimée qu'après une copie réussie ; en cas d'échec, tout est remis en place.
- Le bouton **« Ramener modèles et polices en interne »** fait l'inverse (chemin de la police importée et dossier des modèles mis à jour).
- Exports et sauvegardes se déplacent avec leurs propres boutons.
- Si la carte SD est retirée, l'application revient au stockage interne et les fichiers restés sur la carte ne sont plus disponibles jusqu'à son retour ; l'alerte de retrait le signale.

## Notes et pièces jointes

- Les notes et leurs images jointes restent dans l'espace privé de l'application (les images suivent le choix carte SD). La base SQLCipher active peut être déplacée sur la carte SD (Paramètres → Stockage → Base de données) : copie vérifiée SHA-256, progression, temps estimé, dialogue bloquant, réouverture et rollback en cas d'échec. Chaque profil a sa propre base et sa propre clé AES-256. Rien ne va dans le Cloud sans action de l'utilisateur.

## Limites

- Le déplacement des modèles, de la voix, des polices, des images de notes et de la base active vers la carte SD n'a pas été essayé sur un appareil réel.
- Si la carte est retirée, une notification l'indique et l'application se replie sur l'interne ; les données écrites pendant l'absence de la carte peuvent ne pas être reportées sur la carte au retour.
