# Guide 07 — Traduction

Orhun traduit du texte hors ligne avec le modèle d'IA local installé. Rien n'est envoyé sur internet.

## Utilisation

1. Installe un modèle d'IA dans l'onglet **Assistant** (Qwen2.5 1.5B ou Mistral 7B donnent de meilleurs résultats que 0.5B).
2. Ouvre **Outils → Traduction**.
3. Choisis la langue cible et tape ou colle le texte, puis **Traduire**.
4. En chat : « traduis ceci en turc : … », « traduis en kazakh : … ».

## Langues

Le code prévoit le français, l'anglais, les principales langues turciques et plusieurs langues internationales : turc, azéri, kazakh, ouzbek, turkmène, kirghize, tatar, bachkir, ouïghour, yakoute, tatar de Crimée, gagaouze, karatchaï-balkar, koumyk, nogaï, tuvan, altaï, karakalpak, plus espagnol, allemand, italien, portugais, russe, arabe, chinois, et d'autres. La liste complète est dans `Translator.LANGUAGES` dans le code.

## Limites

- La qualité dépend du modèle local. Un petit modèle traduit approximativement ; le turc et le français sont les mieux couverts.
- La traduction vocale en direct, l'historique et les favoris ne sont pas garantis dans toutes les versions.
- **Non testé sur un appareil réel.**
