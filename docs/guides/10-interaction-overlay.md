# Guide 10 — Robot flottant et interaction avec l'overlay

Au lancement, Orhun n'ouvre pas un écran plein : il affiche un robot flottant par-dessus les autres applications.

## Gestes

| Geste | Effet |
|---|---|
| Appui simple | Ouvre un champ de saisie rapide (texte) avec bouton micro |
| Double appui | Ouvre l'interface complète |
| Appui long | Menu rapide : taille, image, paramètres, masquer |
| Glisser | Déplace le robot ; il se fixe au bord si l'option est active |
| Glisser horizontalement sur la bulle de réponse | Ferme la discussion |
| Entrée / touche d'envoi du clavier | Envoie le texte du champ rapide |

## Personnalisation (Paramètres → Robot)

- Taille : petit, moyen, grand.
- Opacité : 50 % à 100 %.
- Fixation au bord (snap to edge).
- Image : choisis ta propre image depuis la galerie.

## Commandes depuis l'overlay

Écris ou dis une commande (« ouvre WhatsApp », « mets le thème sombre », « quelle heure est-il ? », « chiffre bonjour »…). Orhun l'exécute. Les envois de messages et appels demandent une confirmation.

## Incognito

En mode incognito, le robot devient discret (opacité réduite à 55 %) et une bordure rouge apparaît sur le robot et dans l'application. Aucune commande d'application tierce n'est permise. La conversation affichée en bulles reste en mémoire et disparaît à la sortie du mode.

## Limites

- L'overlay a besoin de la permission « Afficher par-dessus d'autres applications » et d'une notification permanente.
- **Non testé sur un appareil réel** (affichage, gestes, fixation aux bords).
