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

## Remplir un fichier DOCX, ODT, TXT, HTML ou Markdown

1. Dans **Outils → Remplissage de formulaire**, appuie sur **Choisir un fichier** et sélectionne un modèle DOCX, ODT, TXT, HTML ou Markdown avec des champs `{{nom}}` ou `[nom]`.
2. Orhun lit les champs et propose les réponses trouvées dans **Sources**.
3. Remplis les champs puis **Remplir** : le fichier rempli est enregistré dans Téléchargements/Orhun.
4. En incognito, l'enregistrement est bloqué avec un message clair.

## Limites

- Les champs placés dans un même bloc de texte du DOCX/ODT sont remplacés ; un champ coupé entre plusieurs blocs peut rester inchangé.
- Les champs de formulaires PDF et Cerfa ne sont pas remplis : Orhun affiche un message clair. Utilise DOCX, ODT, TXT, HTML ou Markdown.
- **Non testé sur un appareil réel.**
