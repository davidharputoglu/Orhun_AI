# Contributing to Orhun AI

Thank you for your interest in Orhun AI. Contributions are welcome.

## Ground rules

- Orhun AI is free software under the GNU GPL-3.0. By contributing, you agree that your work is released under the same license.
- The application must stay 100% free: no ads, no in-app purchases, no paid "Pro" version.
- No proprietary dependencies (no Google Play Services, no ML Kit, no tracking or analytics SDKs). This keeps the app compatible with F-Droid.
- Respect privacy: data stays on the device unless the user explicitly allows internet use.
- Be respectful. See [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md).

## How to contribute

1. Open an issue on GitHub (https://github.com/davidharputoglu/Orhun_AI/issues) to describe a bug or a feature idea.
2. Fork the repository and create a branch for your change.
3. Keep changes focused. Follow the existing Kotlin and Compose style.
4. Add unit tests for pure logic (calculators, parsers, matchers, exporters).
5. Run `./gradlew testDebugUnitTest assembleDebug` before opening a pull request.
6. Describe what you changed, why, and what you could test (device, Android version).

## Reporting bugs

Use the issue tracker. Give the Android version, the device model, the steps to reproduce, and what you expected. Do not paste private data (contacts, messages, tokens).

## Security

Do not report security problems in public issues. See [SECURITY.md](SECURITY.md).

## Résumé en français

- Logiciel libre sous GPL-3.0, gratuit, sans publicité ni achat intégré.
- Pas de dépendance propriétaire, pas de traçage. Les données restent sur l'appareil.
- Ouvrez une issue pour un bug ou une idée, puis une pull request avec des tests.
- Lancez `./gradlew testDebugUnitTest assembleDebug` avant de proposer la modification.
- Pour un problème de sécurité, voir [SECURITY.md](SECURITY.md), ne publiez pas de détail sensible.
