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

## Remplir un fichier DOCX, ODT, TXT, HTML, Markdown, RTF, CSV, JSON, XML, PDF ou Cerfa

1. Dans **Outils → Remplissage de formulaire**, choisis un fichier. Formats acceptés : DOCX, ODT, TXT, HTML, Markdown, RTF, CSV, JSON, XML et PDF/Cerfa avec champs de formulaire (AcroForm).
2. Pour un PDF/Cerfa, Orhun liste les champs détectés. Choisis le mode **interactif** (tu remplis les champs), **automatique** (réponses trouvées dans **Sources**) ou **hybride**.
3. Pour les autres formats, Orhun lit les champs `{{nom}}` ou `[nom]` et propose les réponses trouvées dans **Sources**.
4. Remplis les champs puis lance le remplissage : le fichier rempli est enregistré dans Téléchargements/Orhun.
5. En incognito, l'enregistrement est bloqué avec un message clair.

## Limites

- Les champs placés dans un même bloc de texte du DOCX/ODT sont remplacés ; un champ coupé entre plusieurs blocs peut rester inchangé.
- Les PDF XFA, les PDF protégés par mot de passe ou scannés (images sans champs) ne sont pas remplis.
- Les signatures et cases à cocher complexes peuvent demander une vérification manuelle avant envoi.
- Le remplissage PDF n'a pas encore été vérifié sur un appareil réel.
- **Non testé sur un appareil réel.**
