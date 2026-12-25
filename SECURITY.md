# Security Policy

## Supported versions

| Version | Supported |
|---------|-----------|
| 0.6.x   | yes       |
| < 0.6   | no        |

## Reporting a vulnerability

Do not open a public issue for a security problem.

Send a description to the maintainer:

- **Maintainer**: HARPUTOGLU David
- **Email**: kasparof57@gmail.com
- **Repository**: https://github.com/davidharputoglu/Orhun_AI

Please include: the affected version, Android version and device, the steps to reproduce, and the possible impact.

You can expect an acknowledgement within a few days. A fix and a public note are published after the problem is corrected.

## Scope and design notes

Orhun AI is designed to work offline by default.

- Data (notes, contacts, chats, history, settings) is stored on the device.
- Internet is used only when the user allows it: model download, Hugging Face search, optional online tools. There is no analytics, no advertising SDK and no hidden collection.
- The sync server uses a shared token, HMAC-authenticated frames (`ORHUN1|S2.<nonce>.<hmac>|command|data`) and AES-256-GCM encrypted snapshots. The token is not sent in clear. Old `ORHUN1|token|command|data` frames are still accepted for compatibility. Keep the token secret; anyone with the token can send commands to a paired device on the same network.
- Speech recognition uses on-device models (Vosk). The system recognizer is used only as a fallback.
- Export files with sensitive content should be encrypted (encrypted ZIP export) or kept private.

## Resume en francais

Ne publiez pas de probleme de securite dans une issue publique. Envoyez-le a kasparof57@gmail.com avec la version, le materiel, les etapes et l'impact possible. Aucune analyse ni publicite cachee n'est integree ; internet n'est utilise que si l'utilisateur l'autorise. Gardez le jeton de synchronisation secret.
