# Guide 09 — Carte SD et stockage

## Installation sur carte micro-SD

- Orhun déclare `android:installLocation="auto"` : Android peut installer l'application sur la carte SD si elle est disponible.
- Au premier lancement (onboarding), Orhun détecte une carte SD et te propose de l'utiliser.
- Sans carte SD, l'installation reste sur le stockage interne.

## Espace de stockage

- **Paramètres → Stockage** affiche l'espace utilisé et disponible, et alerte s'il reste moins de 3 Go libres.
- Les modèles d'IA et de reconnaissance vocale sont stockés dans le dossier privé de l'application.

## Notes et pièces jointes

- Les notes et images jointes sont enregistrées dans le dossier privé de l'application (pas dans le Cloud).

## Limites

- La migration automatique des données existantes vers la carte SD n'est pas garantie dans toutes les versions.
- L'alerte de retrait de carte et le test de vitesse de la carte ne sont pas garantis dans toutes les versions.
- **Non testé sur un appareil réel.**
