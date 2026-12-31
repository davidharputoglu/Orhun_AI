#!/usr/bin/env python3
"""Tâche de test automatique des packs de langue Orhun.

Génère les clés utilisées par les fonctionnalités accessibilité, automatisations,
outils, le sélecteur de langues (catalogue distant compris), la télécommande TV,
les recommandations Watch Next et les erreurs IA de la télécommande, puis vérifie
que les 39 packs livrés les contiennent. Contrôle aussi :

- le format : placeholders `%1$s`, jetons techniques, préfixes et heures ;
- la synchronisation : copies racine/assets, index JSON et packs minimaux ;
- les caractères suspects : espaces invisibles, contrôles, marqueurs de
  traduction, échappements littéraux, espaces multiples et ponctuation mal espacée.

Usage : python3 tools/check_language_packs.py
Code de sortie : 0 si tout est valide, 1 sinon.
"""
import glob
import json
import os
import re
import sys
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app/src/main/assets/language-packs")
ROOT_PACKS = os.path.join(ROOT, "language-packs")
RES = os.path.join(ROOT, "app/src/main/res")
KOTLIN = os.path.join(ROOT, "app/src/main/kotlin/com/harputoglu/orhun")
REPORT_DIR = os.path.join(ROOT, "app/build/reports/language-packs")

EXPECTED_PACKS = 39

FMT_RE = re.compile(r"%(?:\d+\$)?[-#+ 0,(<]*\d*(?:\.\d+)?[a-zA-Z%]")

MINIMAL_SOURCE = {
    "afsh": "ug", "kmz": "ug", "qxq": "ug",
    "alt": "kk", "cjs": "kk", "kjh": "kk", "nog": "kk",
    "argh": "az", "klj": "az", "ybe": "az",
    "dlg": "sah", "krc": "tt", "kum": "tt", "kaa": "tk",
    "gag": "tr", "slr": "tr",
}

SPECIAL_TOKENS = {
    "auto_extra_cmd_help": [
        "control_app:", "write_doc:", "fill_form:", "language:", "podcast:",
        "screenshot", "email:", "music:", "file:", "ai:", "export",
    ],
    "auto_extra_act_hint_control_app": ["youtube|"],
    "auto_extra_act_hint_email": ["contact@example.com|"],
    "auto_extra_act_hint_file": ["+33612345678|"],
}

DAY_KEYS = {
    "auto_simple_day_mon": 0, "auto_simple_day_tue": 1, "auto_simple_day_wed": 2,
    "auto_simple_day_thu": 3, "auto_simple_day_fri": 4, "auto_simple_day_sat": 5,
    "auto_simple_day_sun": 6,
}

DAYS = {
    "ar": ["الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد"],
    "az": ["B.e", "Ç.a", "Ç", "C.a", "C", "Ş", "B"],
    "ba": ["Дүш", "Сиш", "Чәр", "Пәнҗ", "Җом", "Шим", "Якш"],
    "crh": ["Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz"],
    "cv": ["Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"],
    "de": ["Mo", "Di", "Mi", "Do", "Fr", "Sa", "So"],
    "es": ["Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom"],
    "hi": ["सोम", "मंगल", "बुध", "गुरु", "शुक्र", "शनि", "रवि"],
    "it": ["Lun", "Mar", "Mer", "Gio", "Ven", "Sab", "Dom"],
    "ja": ["月", "火", "水", "木", "金", "土", "日"],
    "kk": ["Дс", "Сс", "Ср", "Бс", "Жм", "Сб", "Жс"],
    "ko": ["월", "화", "수", "목", "금", "토", "일"],
    "ky": ["Дүй", "Шейш", "Шарш", "Бейш", "Жума", "Ишм", "Жек"],
    "la": ["Lun", "Mar", "Mer", "Iov", "Ven", "Sat", "Sol"],
    "pt": ["Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom"],
    "ru": ["Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"],
    "sah": ["Бн", "Оп", "Сэ", "Чп", "Бэ", "Сб", "Бс"],
    "tk": ["Duş", "Siş", "Çar", "Pen", "Ann", "Şen", "Ýek"],
    "tt": ["Дүш", "Сиш", "Чәр", "Пәнҗ", "Җом", "Шим", "Якш"],
    "tyv": ["Бир", "Ийи", "Үш", "Дөрт", "Беш", "Чарт", "Улуг"],
    "ug": ["دۈ", "سە", "چا", "پە", "جۈ", "شە", "يە"],
    "uz": ["Dush", "Sesh", "Chor", "Pay", "Jum", "Shan", "Yak"],
    "zh": ["周一", "周二", "周三", "周四", "周五", "周六", "周日"],
    "tr": ["Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz"],
}

# Caractères et motifs qui ne doivent jamais apparaître dans un texte livré.
SUSPICIOUS = [
    ("espace invisible", re.compile("[\u200b\u2060\ufeff\u00ad]")),
    ("caractère de contrôle", re.compile(r"[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]")),
    ("marqueur de traduction", re.compile(r"\[\[|\]\]|⟦|⟧|\{\d+\}|�")),
    ("échappement littéral", re.compile(r"\\")),
    ("espaces multiples", re.compile(r" {2,}")),
    ("espace avant saut de ligne", re.compile(r"[ \t]+\n")),
    ("espace après saut de ligne", re.compile(r"\n +")),
    ("espace en fin de texte", re.compile(r"[ \t]+$")),
    ("espace avant point", re.compile(r" +\.(?=\s|$)")),
    ("espace avant virgule", re.compile(r" +,")),
]


def load_xml_strings(lang_dir):
    strings = {}
    for path in sorted(glob.glob(os.path.join(RES, lang_dir, "*.xml"))):
        root = ET.parse(path).getroot()
        for el in root.findall("string"):
            name = el.get("name")
            if not name:
                continue
            raw = "".join(el.itertext())
            out, i = [], 0
            while i < len(raw):
                ch = raw[i]
                if ch == "\\" and i + 1 < len(raw):
                    nxt = raw[i + 1]
                    if nxt == "n":
                        out.append("\n")
                        i += 2
                        continue
                    if nxt == "t":
                        out.append("\t")
                        i += 2
                        continue
                    if nxt in "'\"\\":
                        out.append(nxt)
                        i += 2
                        continue
                    if nxt == "u" and i + 5 < len(raw):
                        try:
                            out.append(chr(int(raw[i + 2:i + 6], 16)))
                            i += 6
                            continue
                        except ValueError:
                            pass
                out.append(ch)
                i += 1
            strings[name] = "".join(out)
    return strings


def used_keys():
    """Génère dynamiquement les clés utilisées par les écrans concernés par les packs."""
    def used_in(paths):
        keys = set()
        for path in paths:
            if not os.path.isfile(path):
                raise FileNotFoundError(path)
            with open(path, encoding="utf-8") as fh:
                text = fh.read()
            keys.update(re.findall(r"R\.string\.([A-Za-z0-9_]+)", text))
        return keys

    accessibility = used_in([os.path.join(KOTLIN, "ui/AccessibilityUi.kt")])
    all_kt = glob.glob(os.path.join(KOTLIN, "**/*.kt"), recursive=True)
    auto_files = [
        path for path in all_kt
        if any(word in path for word in [
            "Automation", "Scenario", "ScheduledMessage", "MessageSender",
            "ScenarioExecutor", "ScenarioScheduler", "ScenarioReceiver",
        ])
    ]
    auto = used_in(auto_files)
    tools = used_in([
        os.path.join(KOTLIN, "ui/ToolsScreen.kt"),
        os.path.join(KOTLIN, "ui/GlobalSearchSection.kt"),
        os.path.join(KOTLIN, "ui/TranslationSuite.kt"),
    ])
    # Sélecteur de langues : inclut les libellés du catalogue distant
    # (langpack_check_remote, langpack_catalog_loading, langpack_catalog_failed,
    # langpack_none_remote), contrôlés dans les 39 packs.
    picker = used_in([os.path.join(KOTLIN, "ui/LanguagePicker.kt")])
    # Télécommande TV et recommandations Watch Next (ui/tv/*.kt) + textes
    # d'interface Android TV de strings_tv_extra.xml.
    tv = used_in(sorted(glob.glob(os.path.join(KOTLIN, "ui/tv/*.kt"))))
    tv_extra_path = os.path.join(RES, "values", "strings_tv_extra.xml")
    if not os.path.isfile(tv_extra_path):
        raise FileNotFoundError(tv_extra_path)
    tv_extra = {
        el.get("name") for el in ET.parse(tv_extra_path).getroot().findall("string")
        if el.get("name")
    }
    # Messages d'erreur IA affichés par la télécommande (object AiErrors).
    llm_path = os.path.join(KOTLIN, "ai/LlmEngine.kt")
    with open(llm_path, encoding="utf-8") as fh:
        llm_text = fh.read()
    start = llm_text.find("object AiErrors")
    if start < 0:
        raise ValueError("object AiErrors introuvable dans ai/LlmEngine.kt")
    open_brace = llm_text.find("{", start)
    depth, i = 0, open_brace
    while i < len(llm_text):
        if llm_text[i] == "{":
            depth += 1
        elif llm_text[i] == "}":
            depth -= 1
            if depth == 0:
                break
        i += 1
    ai_errors = set(re.findall(r"R\.string\.([A-Za-z0-9_]+)", llm_text[open_brace:i + 1]))
    return sorted(accessibility | auto | tools | picker | tv | tv_extra | ai_errors)


def load_packs(directory, errors, label):
    packs = {}
    for path in sorted(glob.glob(os.path.join(directory, "*.json"))):
        code = os.path.basename(path)[:-5]
        if code == "index":
            continue
        try:
            with open(path, encoding="utf-8") as fh:
                pack = json.load(fh)
        except Exception as exc:
            errors.append(f"{label}/{code}: JSON invalide ({exc})")
            continue
        if not isinstance(pack, dict) or not isinstance(pack.get("strings"), dict):
            errors.append(f"{label}/{code}: structure de pack invalide")
            continue
        if pack.get("code") != code:
            errors.append(f"{label}/{code}: code interne {pack.get('code')!r}")
        if not str(pack.get("name", "")).strip():
            errors.append(f"{label}/{code}: nom vide")
        if not isinstance(pack.get("version"), int) or pack.get("version", 0) < 1:
            errors.append(f"{label}/{code}: version invalide")
        packs[code] = pack
    return packs


def check_index(directory, codes, errors, label):
    path = os.path.join(directory, "index.json")
    try:
        with open(path, encoding="utf-8") as fh:
            index = json.load(fh)
    except Exception as exc:
        errors.append(f"{label}/index.json: illisible ({exc})")
        return
    entries = index.get("languages") if isinstance(index, dict) else None
    if not isinstance(entries, list):
        errors.append(f"{label}/index.json: liste languages absente")
        return
    seen = []
    for entry in entries:
        if not isinstance(entry, dict):
            errors.append(f"{label}/index.json: entrée non enrichie {entry!r}")
            continue
        code = entry.get("code")
        seen.append(code)
        if code not in codes:
            errors.append(f"{label}/index.json: fichier absent pour {code!r}")
            continue
        pack_path = os.path.join(directory, code + ".json")
        with open(pack_path, encoding="utf-8") as fh:
            pack = json.load(fh)
        if entry.get("name") != pack.get("name"):
            errors.append(f"{label}/index.json: nom désynchronisé pour {code}")
        if entry.get("version") != pack.get("version"):
            errors.append(f"{label}/index.json: version désynchronisée pour {code}")
        if entry.get("file") != code + ".json":
            errors.append(f"{label}/index.json: fichier invalide pour {code}")
        if entry.get("sizeBytes") != os.path.getsize(pack_path):
            errors.append(f"{label}/index.json: taille désynchronisée pour {code}")
    if len(seen) != len(set(seen)):
        errors.append(f"{label}/index.json: codes en double")
    if sorted(seen) != sorted(codes):
        errors.append(f"{label}/index.json: codes différents des fichiers du dossier")


def check_sync(packs, asset_codes, errors):
    root_packs = load_packs(ROOT_PACKS, errors, "language-packs")
    full_codes = set(asset_codes) - set(MINIMAL_SOURCE)
    if set(root_packs) != full_codes:
        errors.append(
            "language-packs: copies racine attendues pour les packs complets "
            f"{sorted(full_codes)}, trouvées {sorted(root_packs)}"
        )
    for code in sorted(set(root_packs) & set(packs)):
        with open(os.path.join(ROOT_PACKS, code + ".json"), "rb") as fh:
            root_bytes = fh.read()
        with open(os.path.join(ASSETS, code + ".json"), "rb") as fh:
            asset_bytes = fh.read()
        if root_bytes != asset_bytes:
            errors.append(f"{code}: copie racine différente de l'assets")
    check_index(ASSETS, asset_codes, errors, "assets")
    check_index(ROOT_PACKS, sorted(root_packs), errors, "language-packs")
    return root_packs


def check_used_keys(keys, packs, fr, en, tr, errors):
    missing_ref = [key for key in keys if key not in fr and key not in en]
    for key in missing_ref:
        errors.append(f"R.string.{key}: absent des ressources FR/EN")
    missing_fr = [key for key in keys if key not in fr]
    for key in missing_fr:
        errors.append(f"R.string.{key}: absent des ressources FR")
    used = set(keys)
    for code, pack in sorted(packs.items()):
        strings = pack["strings"]
        for key in keys:
            value = strings.get(key)
            if value is None:
                errors.append(f"{code}.{key}: clé absente")
                continue
            if not isinstance(value, str) or not value.strip():
                errors.append(f"{code}.{key}: texte vide")
                continue
            source = en.get(key, fr.get(key, ""))
            fmt_value = sorted(FMT_RE.findall(value))
            fmt_source = sorted(FMT_RE.findall(source))
            if fmt_value != fmt_source:
                errors.append(f"{code}.{key}: format {fmt_value} != {fmt_source}")
            for token in SPECIAL_TOKENS.get(key, []):
                if token not in value:
                    errors.append(f"{code}.{key}: jeton manquant {token!r}")
            for prefix in ("whatsapp|", "youtube|", "contact@example.com|"):
                if prefix in source and prefix not in value:
                    errors.append(f"{code}.{key}: préfixe manquant {prefix!r}")
            if "HH:MM" in source and not (
                "HH:MM" in value or re.search(r"\([^):：]{1,10}[:：][^):：]{1,10}\)", value)
            ):
                errors.append(f"{code}.{key}: HH:MM manquant")
            if "10:30" in source and "10:30" not in value:
                errors.append(f"{code}.{key}: 10:30 manquant")
            if "07:00" in source and ("07:00" not in value or "08:00" not in value):
                errors.append(f"{code}.{key}: 07:00/08:00 manquant")
        if code in DAYS:
            for key, index in DAY_KEYS.items():
                if key in used and strings.get(key) != DAYS[code][index]:
                    errors.append(
                        f"{code}.{key}: jour {strings.get(key)!r} != {DAYS[code][index]!r}"
                    )

    # Les packs minimaux reprennent les textes de leur pack source.
    for code, source_code in sorted(MINIMAL_SOURCE.items()):
        if code not in packs:
            errors.append(f"{code}: pack minimal absent")
            continue
        strings = packs[code]["strings"]
        if source_code == "tr":
            source_strings = tr
        else:
            source_strings = packs.get(source_code, {}).get("strings", {})
            if not source_strings:
                errors.append(f"{code}: pack source {source_code} absent")
                continue
        for key in keys:
            if strings.get(key) != source_strings.get(key):
                errors.append(f"{code}.{key}: minimal différent de {source_code}")


def check_suspicious(packs, errors):
    for code, pack in sorted(packs.items()):
        for key, value in pack["strings"].items():
            if not isinstance(value, str) or not value.strip():
                errors.append(f"{code}.{key}: texte vide")
                continue
            for label, pattern in SUSPICIOUS:
                match = pattern.search(value)
                if match:
                    errors.append(f"{code}.{key}: {label} {match.group(0)!r}")


def main():
    errors = []
    try:
        keys = used_keys()
    except Exception as exc:
        print(f"ERROR génération des clés: {exc}")
        return 1
    os.makedirs(REPORT_DIR, exist_ok=True)
    with open(os.path.join(REPORT_DIR, "used-keys.txt"), "w", encoding="utf-8") as fh:
        fh.write("\n".join(keys) + "\n")

    fr = load_xml_strings("values")
    en = load_xml_strings("values-en")
    tr = load_xml_strings("values-tr")

    packs = load_packs(ASSETS, errors, "assets")
    asset_codes = sorted(packs)
    if len(packs) != EXPECTED_PACKS:
        errors.append(f"assets: {len(packs)} packs trouvés au lieu de {EXPECTED_PACKS}")

    check_used_keys(keys, packs, fr, en, tr, errors)
    check_sync(packs, asset_codes, errors)
    check_suspicious(packs, errors)

    from check_visible_text import check_visible, used_visible_keys
    visible_errors = check_visible(("kk", "es"))
    errors.extend(visible_errors)

    print(f"clés générées={len(keys)} packs={len(packs)} erreurs={len(errors)}")
    print(f"textes visibles: {len(used_visible_keys())} clés, langues=kk,es, erreurs={len(visible_errors)}")
    print(f"liste des clés: {os.path.relpath(os.path.join(REPORT_DIR, 'used-keys.txt'), ROOT)}")
    for error in errors[:100]:
        print("ERROR", error)
    if len(errors) > 100:
        print(f"... {len(errors) - 100} autres erreurs")
    return 0 if not errors else 1


if __name__ == "__main__":
    sys.exit(main())
