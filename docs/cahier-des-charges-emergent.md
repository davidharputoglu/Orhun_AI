# Cahier des charges — extrait Emergent.sh (partiel)

> **Statut : document incomplet.** Ce fichier reprend le résumé fourni par l’utilisateur.
> Ce résumé a été écrit par l’assistant d’Emergent.sh à propos du fichier `/app/memory/PRD.md`.
> Le contenu complet du PRD (les 5 priorités et le détail de chaque fonction) n’a pas été fourni.
> L’utilisateur indique que la rédaction ne s’est pas terminée.

## Texte fourni (extrait de la réponse d’Emergent)

```text
## Orhun description written
I wrote a document that says what Orhun must do. It is in `/app/memory/PRD.md`. I didn't change the app itself.

- **What it covers:** the app's goal, your 5 priorities in order, and every feature in detail. That includes the scenarios, the chat with the AI of your choice, the personality, the custom name, translation, languages, the turquoise themes and the settings.
- **Choice of AI:** the document says users can pick their AI from OpenAI, Claude and Gemini. It also says the list must be able to grow to other AIs, such as Mistral, Llama or DeepSeek. Those three AIs are not in the app yet.
- **What it can't do yet:** this version can't have a floating bubble over other apps, AI that works without internet, voice cloning, installing on an SD card or an Android TV version. Those features would need a separate app built specifically for Android.
- **Progress:** the four screens and the server work. Earlier tests passed. Since I added more AI models, I haven't checked that each one really replies. The app's languages and the light and custom themes are still to be finished.
```

## Comparaison avec l’application Android actuelle

Ce résumé décrit le prototype web préparé dans Emergent. L’application Android `Orhun_AI` a été construite séparément et couvre déjà une grande partie de ces points.

| Point du résumé Emergent | État dans le code Android | Référence |
| --- | --- | --- |
| Scénarios | Présents : automatisations simples, scénarios avancés, planification, exécution | `util/ScenarioEngine.kt`, `util/ScenarioExecutor.kt`, `util/ScenarioScheduler.kt` |
| Chat avec l’IA de son choix | Présent : assistant avec modèle local et comptes en ligne | `ui/AssistantScreen.kt`, `ai/LlmEngine.kt`, `ai/OnlineLlm.kt` |
| Personnalité et nom personnalisé | Présents : nom, personnalité, appellations dans les réglages et les prompts | `ai/PromptBuilder.kt`, `docs/guides/05-personnalites.md`, `docs/guides/06-nom-ia.md` |
| Traduction | Présente : traduction hors ligne et en ligne | `util/Translator.kt`, `docs/guides/07-traduction.md` |
| Langues | 42 langues d’interface (FR/EN/TR intégrés + 39 packs), 29 langues/dialectes turciques | `README.md`, `docs/guides/19-langues-turciques.md` |
| Thèmes turquoise | Partiel : l’application a les thèmes Système, Clair et Sombre. Le turquoise existe pour le clavier et comme couleur de texte dans les notes | `ui/theme/Theme.kt`, `ime/OrhunImeService.kt`, `ui/NotesScreen.kt` |
| Réglages | Présents : réglages complets, profils, Internet, IA en ligne, volume, etc. | `ui/SettingsScreen.kt` |
| Choix de l’IA : OpenAI, Claude, Gemini | Présents comme fournisseurs en ligne | `ai/OnlineLlm.kt` (`PRESETS`) |
| Liste extensible : Mistral, DeepSeek, autres | Présents : Mistral, DeepSeek, Qwen, Grok, OpenRouter, Groq, Together, Fireworks, Perplexity, Cerebras, SambaNova, NVIDIA NIM, Hugging Face, Cohere, Kimi, GLM, SiliconFlow, Pollinations et compte personnalisé. Llama n’est pas un fournisseur nommé, mais il est utilisable avec un compte compatible (OpenRouter, Groq, Together, Hugging Face…) ou un modèle GGUF local téléchargé | `ai/OnlineLlm.kt`, `ai/ModelCatalog.kt`, `ai/HfSearch.kt` |
| IA sans internet | Présente : moteur local `llama.cpp` avec modèles GGUF libres (Qwen2.5 0.5B/1.5B, Mistral 7B) | `ai/LlmEngine.kt`, `ai/ModelCatalog.kt` |
| Bulle flottante par-dessus les autres applications | Présente : robot flottant avec discussion, menu et commandes | `service/OverlayService.kt`, `docs/guides/10-interaction-overlay.md` |
| Installation sur carte SD | Présente : stockage des modèles et données sur carte SD, sauvegardes et migration | `util/StorageManager.kt`, `util/StorageMigration.kt`, `docs/guides/09-carte-sd.md` |
| Version Android TV | Présente : écran d’accueil TV, télécommande vocale, notifications TV | `ui/tv/`, `README.md` |
| Clonage vocal | Limité : profil vocal léger (analyse de la voix, réglage hauteur/débit de la voix système). Pas de clonage neuronal | `docs/guides/02-clonage-vocal.md` |
| Quatre écrans et serveur | Concerne le prototype Emergent. L’application Android a 5 onglets principaux (Notes, Contacts, Rédaction, Assistant, Paramètres) et n’a pas de serveur | `docs/GUIDES.md` |
| Langues et thèmes à finir | Côté Android : langues et thèmes présents. Vérifications faites sur émulateur, pas encore sur téléphone ou TV physiques | `README.md`, `docs/GUIDES.md` |

## Ce qui manque pour comparer en détail

- Les **5 priorités dans l’ordre**.
- Le **détail de chaque fonction** décrit dans `/app/memory/PRD.md`.
- La partie **« Orhun description »** complète (objectif de l’application, cahier des charges des thèmes turquoise, etc.).

Pour compléter ce document, il faut récupérer le contenu de `/app/memory/PRD.md` dans l’espace de travail Emergent (explorateur de fichiers ou téléchargement), ou demander à Emergent d’afficher le fichier en entier.
