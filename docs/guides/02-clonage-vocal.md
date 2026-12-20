# Guide 02 — Clonage vocal et import audio

## Non disponible

Le clonage vocal et l'import de voix (MP3, WAV, M4A, FLAC, OGG) **ne sont pas disponibles** dans Orhun.

## Pourquoi

- Le clonage de voix de bonne qualité exige un moteur de synthèse vocale (TTS) neuronal et un entraînement local lourd : plusieurs centaines de Mo de modèle, plusieurs minutes de calcul, un appareil puissant.
- Aucun moteur libre, léger et hors ligne ne peut être intégré simplement dans l'APK sans dépasser la taille raisonnable de l'application ni dépendre d'un service en ligne.
- Orhun reste hors ligne par défaut : envoyer ta voix à un service externe n'est pas acceptable.

## Ce qui est proposé à la place

- La voix du système Android (TextToSpeech) lit les réponses.
- Dans **Paramètres → Vocal**, tu règles la vitesse et la hauteur de la voix.
- La lecture des réponses se choisit dans les réglages vocaux.
- La reconnaissance vocale hors ligne (Vosk) est disponible en FR, EN et TR.

## Ce qui n'existe pas

- Enregistrement guidé de 5 à 10 minutes de voix.
- Profils vocaux multiples, export/import du modèle vocal.
- Extraction de voix depuis un fichier audio.

Cette fonction du cahier des charges reste ouverte pour une version future si un moteur libre adapté devient disponible.
