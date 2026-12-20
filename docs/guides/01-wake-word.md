# Guide 01 — Mot d'activation (wake word)

Orhun peut écouter un mot choisi par toi pour ouvrir la saisie vocale sans toucher le téléphone. L'écoute est hors ligne (Vosk).

## Étapes

1. Installe d'abord un modèle de reconnaissance vocale (Assistant → modèles Vosk). Le wake word utilise le modèle de la langue choisie (FR, EN ou TR).
2. Ouvre **Paramètres → Mot d'activation**.
3. Saisis ton mot ou ta phrase, par exemple « Orhun » ou « hey Orhun ». Tu peux mettre plusieurs variantes séparées par des virgules.
4. Active l'interrupteur. Un service en avant-plan démarre et une notification discrète indique « Orhun écoute le mot d'activation ».
5. Dis ton mot : la saisie vocale s'ouvre pour ta commande.

## Arrêt automatique

Le service s'arrête seul si le micro, le modèle Vosk ou le mot d'activation manque. Tu peux l'arrêter à tout moment avec le bouton **Arrêter** de la notification ou l'interrupteur des paramètres.

## Limites

- Le mot d'activation fonctionne avec l'écran allumé. Avec l'écran éteint, le fonctionnement n'est pas garanti (le système peut couper le micro).
- La consommation de batterie n'a pas été mesurée. Laisse le wake word désactivé si tu ne l'utilises pas.
- La qualité dépend du modèle Vosk installé et du bruit autour de toi.
- Le mot d'activation se règle par profil (profil courant).
- **Non testé sur un appareil réel.**
