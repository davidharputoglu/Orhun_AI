# Guide 23 — Polices et licences

## Polices intégrées

| Option | Fichier | Licence |
|---|---|---|
| Système (Roboto) | police Android par défaut | Apache 2.0 (système) |
| Serif | police système | système |
| Monospace | police système | système |
| Orkhon (runes) | `res/font/noto_sans_old_turkic.ttf` | SIL OFL 1.1 |
| Lato | `res/font/lato_regular.ttf` | SIL OFL 1.1 |
| Open Sans | `res/font/open_sans.ttf` | SIL OFL 1.1 |
| Montserrat | `res/font/montserrat.ttf` | SIL OFL 1.1 |
| Caveat (manuscrite) | `res/font/caveat.ttf` | SIL OFL 1.1 |
| Noto Sans (et options Turkish, Azerbaijani, Kazakh, Uzbek, Turkmen, Kyrgyz, Tatar) | `res/font/noto_sans.ttf` | SIL OFL 1.1 |
| Noto Serif | `res/font/noto_serif.ttf` | SIL OFL 1.1 |
| Noto Sans Arabe | `res/font/noto_sans_arabic.ttf` | SIL OFL 1.1 |
| Latin Classical (EB Garamond) | `res/font/eb_garamond.ttf` | SIL OFL 1.1 |
| Yenisei (runes) | `res/font/noto_sans_old_turkic.ttf` (même police vieux-turc) | SIL OFL 1.1 |

Textes de licence : `docs/licenses/` (`OFL-NotoSansOldTurkic.txt`, `OFL-Lato.txt`, `OFL-OpenSans.txt`, `OFL-Montserrat.txt`, `OFL-Caveat.txt`, `OFL-NotoSans.txt`, `OFL-NotoSerif.txt`, `OFL-NotoSansArabic.txt`, `OFL-EBGaramond.txt`).

## Utilisation des polices

- La police **Caveat** (manuscrite) s'applique au bloc-notes et reste disponible dans les réglages de police.
- La police **Orkhon** s'applique aux runes (notes, documents, messages, Outils → Runes Orkhon, export PDF).
- **Serif** et **Monospace** s'appliquent aux documents (Rédaction).
- Les autres polices (Lato, Open Sans, Montserrat, Noto Sans) sont disponibles dans les réglages de police.
- L'import d'une police personnelle `.ttf` ou `.otf` est disponible : le fichier est copié dans le stockage privé et peut être déplacé sur la carte SD.

## Runes Orkhon

- Bloc Unicode « Old Turkic » U+10C00–U+10C48.
- Conversion latin/turc → runes : une rune par lettre ; plusieurs lettres partagent une rune (a/â, ı/i, o/u, ö/ü, c/ç, g/ğ).
- Lettres sans équivalent (`h, j, v, w, x`) et chiffres : inchangés.
- La conversion inverse (runes → texte) redonne la lettre par défaut : `u→o`, `ü→ö`, `i→ı`, `ç→c`, `ğ→g`, `â→a`.
- Référence : https://www.turkbitig.com/orhun-yazitlari/

## Polices non incluses

- Google Sans et polices propriétaires : non incluses (licences).
- Les options Noto Sans par langue turcique réutilisent la police Noto Sans complète (latin étendu et cyrillique) au lieu de fichiers séparés.
- **Non testé sur un appareil réel** (rendu des polices à l'écran).
