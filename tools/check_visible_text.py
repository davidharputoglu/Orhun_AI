#!/usr/bin/env python3
"""Contrôle des textes visibles Orhun pour les packs kk et es.

Toutes les clés R.string référencées dans le code Kotlin sont auditées :
- présence dans le pack ;
- texte non vide ;
- texte non identique à l'anglais ;
- texte kazakh contenant de l'écriture cyrillique.

Les exceptions légitimes sont déclarées dans tools/visible_text_exceptions.json
(marques, polices, langues, Braille, formats et jetons techniques).

Usage : python3 tools/check_visible_text.py [kk es]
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
EXCEPTIONS = os.path.join(ROOT, "tools/visible_text_exceptions.json")

CYRILLIC = re.compile(r"[А-Яа-яӘәҒғҚқҢңӨөҰұҮүҺһІі]")


def load_xml_strings(lang_dir):
    strings = {}
    for path in sorted(glob.glob(os.path.join(RES, lang_dir, "*.xml"))):
        root = ET.parse(path).getroot()
        for el in root.findall("string"):
            name = el.get("name")
            if name:
                strings[name] = "".join(el.itertext())
    return strings


def used_visible_keys():
    keys = set()
    for path in glob.glob(os.path.join(KOTLIN, "**/*.kt"), recursive=True):
        with open(path, encoding="utf-8") as fh:
            keys.update(re.findall(r"R\.string\.([A-Za-z0-9_]+)", fh.read()))
    return sorted(keys)


def load_exceptions():
    with open(EXCEPTIONS, encoding="utf-8") as fh:
        data = json.load(fh)
    return data, set(data.get("key_exceptions", {}))


def check_visible(codes=("kk", "es")):
    errors = []
    keys = used_visible_keys()
    en = load_xml_strings("values-en")
    fr = load_xml_strings("values")
    _, exception_keys = load_exceptions()

    unused = sorted(exception_keys - set(keys))
    for key in unused:
        errors.append(f"exception obsolète: {key} n'est plus utilisée")
    if not keys:
        return ["aucune clé R.string visible trouvée"]

    for code in codes:
        path = os.path.join(ASSETS, code + ".json")
        try:
            with open(path, encoding="utf-8") as fh:
                strings = json.load(fh).get("strings", {})
        except Exception as exc:
            errors.append(f"{code}: pack illisible ({exc})")
            continue
        for key in keys:
            value = strings.get(key)
            if value is None:
                errors.append(f"{code}.{key}: clé visible absente")
                continue
            if not isinstance(value, str) or not value.strip():
                errors.append(f"{code}.{key}: texte visible vide")
                continue
            source = en.get(key, fr.get(key, ""))
            if key not in exception_keys and source and value.strip() == source.strip():
                errors.append(f"{code}.{key}: texte identique à l'anglais")
                continue
            if code == "kk" and key not in exception_keys and not CYRILLIC.search(value):
                errors.append(f"{code}.{key}: texte kazakh sans cyrillique")
    return errors


def main():
    codes = tuple(sys.argv[1:]) or ("kk", "es")
    errors = check_visible(codes)
    print(f"textes visibles: {len(used_visible_keys())} clés, langues={','.join(codes)}, erreurs={len(errors)}")
    for error in errors[:100]:
        print("ERROR", error)
    if len(errors) > 100:
        print(f"... {len(errors) - 100} autres erreurs")
    return 0 if not errors else 1


if __name__ == "__main__":
    sys.exit(main())
