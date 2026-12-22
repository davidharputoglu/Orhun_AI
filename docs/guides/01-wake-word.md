# Guide 01 — Mot d'activation (wake word)

Orhun peut écouter un mot choisi par toi pour ouvrir la saisie vocale sans toucher le téléphone. L'écoute est hors ligne (Vosk).

## Étapes

1. Installe d'abord un modèle de reconnaissance vocale (Assistant → modèles Vosk, 29 modèles officiels disponibles). Le wake word utilise le modèle de la langue choisie (FR, EN, TR ou une autre langue installée).
2. Ouvre **Paramètres → Mot d'activation**.
3. Saisis ton mot ou ta phrase, par exemple « Orhun » ou « hey Orhun ». Tu peux mettre plusieurs variantes séparées par des virgules.
4. Active l'interrupteur. Un service en avant-plan démarre et une notification discrète indique « Orhun écoute le mot d'activation ».
5. Dis ton mot : la saisie vocale s'ouvre pour ta commande.

## Arrêt automatique

Le service s'arrête seul si le micro, le modèle Vosk, le mot d'activation manque ou si le mode incognito est actif. Tu peux l'arrêter à tout moment avec le bouton **Arrêter** de la notification ou l'interrupteur des paramètres.

## Réglages du wake word

- **Sensibilité** : curseur dans **Paramètres → Mot d'activation** (basse = correspondance stricte, haute = tolère plus d'erreurs de reconnaissance).
- **Mode chuchotement** : amplifie le son du micro (gain PCM) pour la voix faible.
- **Vibration** : active ou coupe le retour haptique à la détection.
- **Historique** : les 20 dernières activations sont affichées dans les paramètres et peuvent être effacées.
- En incognito, le wake word s'arrête et rien n'est enregistré.

## Limites

- Le mot d'activation fonctionne avec l'écran allumé. Avec l'écran éteint, le fonctionnement n'est pas garanti (le système peut couper le micro).
- Pas de reconnaissance du locuteur par échantillons vocaux.
- La consommation de batterie n'a pas été mesurée. Laisse le wake word désactivé si tu ne l'utilises pas.
- La qualité dépend du modèle Vosk installé et du bruit autour de toi.
- Le mot d'activation se règle par profil (profil courant).
- **Non testé sur un appareil réel.**
