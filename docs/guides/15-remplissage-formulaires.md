# Guide 15 — Remplissage de formulaires

**Outils → Remplissage de formulaire** remplit un modèle à partir de quelques informations.

## Étapes

1. Colle ton modèle dans le champ **Modèle**. Les champs à remplir s'écrivent `{{nom}}`, `{{objet}}` ou `[nom]`, `[objet]`.
2. Dans **Sources**, saisis une ligne par champ, au format `clé: valeur` :

   ```
   nom: David
   objet: demande de rendez-vous
   date: 24 décembre
   ```

3. Appuie sur **Analyser** : Orhun liste les champs trouvés.
4. Remplis les champs qui manquent, puis **Remplir**.
5. Le résultat s'affiche ; tu peux le copier dans une note ou un document.

## Limites

- Les modes « recherche automatique dans les documents » et « lecture directe de formulaires PDF ou Cerfa » ne sont pas disponibles : Orhun remplit un texte modèle.
- **Non testé sur un appareil réel.**
