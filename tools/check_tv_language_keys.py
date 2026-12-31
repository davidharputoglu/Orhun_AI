#!/usr/bin/env python3
"""Vérifie que chaque pack de langue contient toutes les clés de libellé TV.

Les clés TV contrôlées sont :
- les clés `tvx_*` déclarées dans `app/src/main/res/values/strings_tv_extra.xml` ;
- les clés `R.string.*` utilisées dans `app/src/main/kotlin/com/harputoglu/orhun/ui/tv/*.kt`.

Le script échoue (code de sortie 1) si une clé manque, est vide ou n'est pas
une chaîne de caractères dans au moins un pack de langue.

Usage : python3 tools/check_tv_language_keys.py [dossier_packs]
Sans argument, contrôle `app/src/main/assets/language-packs`.
"""
import glob
import json
import os
import re
import sys
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DEFAULT_PACKS = os.path.join(ROOT, "app/src/main/assets/language-packs")
TV_DIR = os.path.join(ROOT, "app/src/main/kotlin/com/harputoglu/orhun/ui/tv")
TV_STRINGS_XML = os.path.join(ROOT, "app/src/main/res/values/strings_tv_extra.xml")


def tv_keys():
    keys = set()
    if not os.path.isfile(TV_STRINGS_XML):
        raise FileNotFoundError(TV_STRINGS_XML)
    root = ET.parse(TV_STRINGS_XML).getroot()
    for element in root.findall("string"):
        name = element.get("name")
        if name and name.startswith("tvx_"):
            keys.add(name)

    tv_files = sorted(glob.glob(os.path.join(TV_DIR, "*.kt")))
    if not tv_files:
        raise FileNotFoundError(f"aucun fichier Kotlin dans {TV_DIR}")
    for path in tv_files:
        with open(path, encoding="utf-8") as handle:
            text = handle.read()
        keys.update(re.findall(r"R\.string\.([A-Za-z0-9_]+)", text))
    return sorted(keys)


def check_packs(packs_dir, keys):
    errors = []
    paths = sorted(glob.glob(os.path.join(packs_dir, "*.json")))
    paths = [path for path in paths if os.path.basename(path) != "index.json"]
    if not paths:
        errors.append(f"{packs_dir}: aucun pack de langue trouvé")
        return 0, errors

    for path in paths:
        code = os.path.basename(path)[:-5]
        try:
            with open(path, encoding="utf-8") as handle:
                pack = json.load(handle)
        except Exception as exc:
            errors.append(f"{code}: JSON invalide ({exc})")
            continue
        strings = pack.get("strings") if isinstance(pack, dict) else None
        if not isinstance(strings, dict):
            errors.append(f"{code}: structure de pack invalide (strings absent)")
            continue
        for key in keys:
            value = strings.get(key)
            if value is None:
                errors.append(f"{code}.{key}: clé TV absente")
            elif not isinstance(value, str) or not value.strip():
                errors.append(f"{code}.{key}: texte TV vide")
    return len(paths), errors


def main():
    packs_dir = sys.argv[1] if len(sys.argv) > 1 else DEFAULT_PACKS
    if not os.path.isdir(packs_dir):
        print(f"ERROR dossier de packs introuvable: {packs_dir}")
        return 1
    try:
        keys = tv_keys()
    except Exception as exc:
        print(f"ERROR lecture des clés TV: {exc}")
        return 1
    if not keys:
        print("ERROR aucune clé de libellé TV trouvée")
        return 1

    count, errors = check_packs(packs_dir, keys)
    print(f"clés TV vérifiées={len(keys)} packs={count} erreurs={len(errors)}")
    for error in errors[:100]:
        print("ERROR", error)
    if len(errors) > 100:
        print(f"... {len(errors) - 100} autres erreurs")
    return 0 if not errors else 1


if __name__ == "__main__":
    sys.exit(main())
