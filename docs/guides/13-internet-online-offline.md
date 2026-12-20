# Guide 13 — Internet : hors ligne et en ligne

## Mode par défaut : hors ligne

Orhun fonctionne hors ligne pour les fonctions de base : IA locale, notes, contacts, rédaction, runes, calculs, agenda, sauvegardes.

## Modes internet (Paramètres → Internet)

| Mode | Comportement |
|---|---|
| Hors ligne (`offline`) | Aucune connexion |
| En ligne si besoin (`on_demand`) | Internet seulement quand une fonction le demande |
| Toujours en ligne (`always`) | Internet autorisé pour les fonctions qui en ont besoin |
| Demander toujours (`ask`) | Demande ton accord avant chaque usage |

Le premier usage d'Internet demande ton consentement explicite. En mode incognito ou profil enfant, Internet est bloqué.

## Fonctions qui utilisent Internet

- Téléchargement des modèles d'IA (llama.cpp / GGUF) et de la voix (Vosk), recherche Hugging Face.
- Météo (Open-Meteo), actualités (Google News RSS), recherche web (DuckDuckGo, repli Wikipédia).
- Mise à jour ou téléchargement de polices si demandé.

## Journal et alertes

- Un journal des utilisations internet est tenu (consultable dans Paramètres → Journal).
- Une notification peut être affichée quand Internet est utilisé (option).

## Limites

- **Non testé sur un appareil réel** (téléchargements, météo, actualités).
