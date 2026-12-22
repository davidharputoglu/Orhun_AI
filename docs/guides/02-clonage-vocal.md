# Guide 02 — Clonage vocal et import audio

**Paramètres → Vocal** permet de créer un profil vocal léger et de l'utiliser pour la synthèse.

## Ce qui est disponible

- Enregistrement guidé de 5 à 10 échantillons courts pour créer un profil vocal.
- Import d'un fichier audio **MP3, WAV, M4A, FLAC ou OGG** (décodage local par Android).
- Analyse locale : fréquence fondamentale (F0), centroïde spectral et stabilité de la voix.
- La voix du système Android (TextToSpeech) est adaptée : hauteur et débit sont réglés selon le profil.
- Test de la voix active, export et import chiffrés du profil, suppression du profil.
- Reconnaissance du locuteur pour le mot d'activation : seuil réglable, échantillons d'enrôlement et vérification avant d'accepter le mot.

## Limites honnêtes

- Ce n'est **pas** un clonage neuronal : Orhun ne crée pas une nouvelle voix à partir de zéro.
- Il n'y a pas de modèle TTS neuronal intégré (taille et calcul trop lourds pour rester hors ligne et léger).
- L'analyse et le seuil du locuteur sont expérimentaux et dépendent du micro de l'appareil.
- Ces fonctions n'ont pas encore été vérifiées sur un appareil réel.
