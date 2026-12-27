#!/usr/bin/env python3
"""Génère les packs de langue Orhun dans language-packs/<code>.json.

Sources des textes : res/values (français), secours res/values-en (anglais).
La traduction est faite hors ligne du dépôt, au moment du développement, avec le
service public de traduction de Google ; l'application, elle, ne contacte que
raw.githubusercontent.com pour télécharger un pack choisi par l'utilisateur.

Usage : python3 tools/generate_language_packs.py [--reindex] [codes...]

`--reindex` réécrit seulement index.json à partir des fichiers déjà présents
(ou après la génération des codes demandés).
"""
import concurrent.futures
import http.cookiejar
import threading
import time as _time
import glob
import json
import os
import re
import sys
import time
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app", "src", "main", "res")
OUT = os.path.join(ROOT, "language-packs")
VOSK = "https://alphacephei.com/vosk/models/"

LANGUAGES = {
    "la": "Latina",
    "es": "Español",
    "de": "Deutsch",
    "it": "Italiano",
    "pt": "Português",
    "ru": "Русский",
    "ar": "العربية",
    "zh": "中文",
    "ja": "日本語",
    "ko": "한국어",
    "hi": "हिन्दी",
    "az": "Azərbaycanca",
    "tk": "Türkmençe",
    "uz": "Oʻzbekcha",
    "kk": "Қазақша",
    "ky": "Кыргызча",
    "ug": "ئۇيغۇرچە",
    "tt": "Татарча",
    "ba": "Башҡортса",
    "cv": "Чӑвашла",
    "sah": "Саха тыла",
    "crh": "Qırımtatarca",
    "tyv": "Тыва дыл",
}

# Modèles vocaux Vosk hors ligne disponibles pour certains packs.
VOSK_MODELS = {
    "es": "vosk-model-small-es-0.42",
    "de": "vosk-model-small-de-0.15",
    "it": "vosk-model-small-it-0.22",
    "pt": "vosk-model-small-pt-0.3",
    "ru": "vosk-model-small-ru-0.22",
    "zh": "vosk-model-small-cn-0.22",
    "ja": "vosk-model-small-ja-0.22",
    "ko": "vosk-model-small-ko-0.22",
    "hi": "vosk-model-small-hi-0.22",
    "kk": "vosk-model-small-kz-0.42",
    "ky": "vosk-model-small-ky-0.42",
    "uz": "vosk-model-small-uz-0.22",
}

# Mots-clés des commandes d'envoi de message (verbes, message, WhatsApp, SMS,
# préposition, mot d'introduction, aujourd'hui, demain, suffixes datifs).
COMMANDS = {
    "la": dict(v=["mitte", "mittere", "da"], m=["nuntium", "epistulam"], w=["whatsapp"], s=["sms"], t=["ad"], sa=["dicens"], td=["hodie"], tm=["cras"]),
    "es": dict(v=["enviar", "envía", "envia", "manda", "mandar", "mándale", "envíale"], m=["mensaje"], w=["whatsapp"], s=["sms"], t=["a", "al", "para"], sa=["diciendo"], td=["hoy"], tm=["mañana"]),
    "de": dict(v=["senden", "sende", "schicken", "schicke", "schick"], m=["nachricht"], w=["whatsapp"], s=["sms"], t=["an"], sa=["sagend"], td=["heute"], tm=["morgen"]),
    "it": dict(v=["invia", "inviare", "manda", "mandare"], m=["messaggio"], w=["whatsapp"], s=["sms"], t=["a", "al"], sa=["dicendo"], td=["oggi"], tm=["domani"]),
    "pt": dict(v=["enviar", "envie", "manda", "mandar", "mande"], m=["mensagem"], w=["whatsapp"], s=["sms"], t=["para", "a", "ao"], sa=["dizendo"], td=["hoje"], tm=["amanhã"]),
    "ru": dict(v=["отправить", "отправь", "отправьте", "послать", "пошли", "написать", "напиши"], m=["сообщение"], w=["whatsapp", "ватсап"], s=["смс", "sms"], t=["для", "к"], sa=["говоря"], td=["сегодня"], tm=["завтра"]),
    "ar": dict(v=["أرسل", "ارسل", "ابعث"], m=["رسالة"], w=["واتساب", "whatsapp"], s=["sms", "رسالة قصيرة"], t=["إلى", "الى", "ل"], sa=["تقول", "قائلا"], td=["اليوم"], tm=["غدا", "غدًا"]),
    "zh": dict(v=["发送", "发给", "发"], m=["消息", "信息"], w=["whatsapp"], s=["短信", "sms"], t=["给", "向"], sa=["说", "内容是"], td=["今天"], tm=["明天"]),
    "ja": dict(v=["送信", "送って", "送る"], m=["メッセージ"], w=["whatsapp"], s=["sms", "ショートメール"], t=["へ", "に"], sa=["と"], td=["今日"], tm=["明日"]),
    "ko": dict(v=["보내", "보내줘", "전송"], m=["메시지", "문자"], w=["whatsapp"], s=["sms"], t=["에게", "한테"], sa=["라고"], td=["오늘"], tm=["내일"]),
    "hi": dict(v=["भेजो", "भेजें", "भेजना"], m=["संदेश", "मैसेज"], w=["whatsapp"], s=["sms"], t=["को"], sa=["कहते हुए", "कि"], td=["आज"], tm=["कल"]),
    "az": dict(v=["göndər", "yolla", "at", "yaz"], m=["mesaj"], w=["whatsapp"], s=["sms"], t=["üzrə"], sa=["deyə", "deyərək"], td=["bu gün", "bugün"], tm=["sabah"], ds=["'a", "'ə", "'ya", "'yə"]),
    "tk": dict(v=["iber", "ýolla", "gönder", "ýaz"], m=["habar", "mesaj"], w=["whatsapp"], s=["sms"], t=[], sa=["diýip"], td=["şu gün", "bugün"], tm=["ertir"], ds=["'a", "'ä", "'e"]),
    "uz": dict(v=["yubor", "yuboring", "jo'nat", "jo‘nat", "yoz"], m=["xabar", "habar"], w=["whatsapp"], s=["sms"], t=[], sa=["deb"], td=["bugun"], tm=["ertaga"], ds=["ga", "ka", "qa"]),
    "kk": dict(v=["жібер", "жіберіңіз", "жаз"], m=["хабарлама", "хат"], w=["whatsapp"], s=["sms"], t=[], sa=["деп"], td=["бүгін"], tm=["ертең"], ds=["ға", "ге", "қа", "ке", "на", "не"]),
    "ky": dict(v=["жибер", "жибергиле", "жаз"], m=["билдирүү", "кат"], w=["whatsapp"], s=["sms"], t=[], sa=["деп"], td=["бүгүн"], tm=["эртең"], ds=["га", "ге", "го", "гө", "ка", "ке"]),
    "ug": dict(v=["ئەۋەت", "يوللا"], m=["خەۋەر", "ئۇچۇر"], w=["whatsapp"], s=["sms"], t=[], sa=["دەپ"], td=["بۈگۈن"], tm=["ئەتە"]),
    "tt": dict(v=["җибәр", "язу"], m=["хәбәр", "хат"], w=["whatsapp"], s=["sms"], t=[], sa=["дип"], td=["бүген"], tm=["иртәгә"], ds=["га", "гә", "ка", "кә"]),
    "ba": dict(v=["ебәр", "яҙ"], m=["хәбәр", "хат"], w=["whatsapp"], s=["sms"], t=[], sa=["тип"], td=["бөгөн"], tm=["иртәгә"], ds=["ға", "гә", "ҡа", "кә"]),
    "cv": dict(v=["яр", "җибәр"], m=["хәбәр"], w=["whatsapp"], s=["sms"], t=[], sa=["тесе"], td=["паян"], tm=["ыран"]),
    "sah": dict(v=["ыыт", "суруй"], m=["сурук", "билэ"], w=["whatsapp"], s=["sms"], t=[], sa=["диэн"], td=["бүгүн"], tm=["сарсын"]),
    "crh": dict(v=["yolla", "cibär", "yaz"], m=["haber", "mektüp"], w=["whatsapp"], s=["sms"], t=[], sa=["dep"], td=["bugün"], tm=["yarın"], ds=["ğa", "ge", "qa", "ke", "na"]),
    "tyv": dict(v=["чорут", "бижи"], m=["чагаа", "медээ"], w=["whatsapp"], s=["sms"], t=[], sa=["деп"], td=["бөгүн"], tm=["даарта"]),
}

FMT_RE = re.compile(r"%(?:\d+\$)?[-#+ 0,(<]*\d*(?:\.\d+)?[a-zA-Z%]")
TOKEN_RE = re.compile(r"\[\[P(\d+)\]\]")


def unescape_android(text: str) -> str:
    out = []
    i = 0
    while i < len(text):
        ch = text[i]
        if ch == "\\" and i + 1 < len(text):
            nxt = text[i + 1]
            if nxt == "n":
                out.append("\n"); i += 2; continue
            if nxt == "t":
                out.append("\t"); i += 2; continue
            if nxt in "'\"\\":
                out.append(nxt); i += 2; continue
            if nxt == "u" and i + 5 < len(text):
                try:
                    out.append(chr(int(text[i + 2:i + 6], 16))); i += 6; continue
                except ValueError:
                    pass
        out.append(ch); i += 1
    return "".join(out)


def load_strings(lang_dir: str) -> dict:
    strings = {}
    for path in sorted(glob.glob(os.path.join(RES, lang_dir, "*.xml"))):
        root = ET.parse(path).getroot()
        for el in root.findall("string"):
            name = el.get("name")
            if not name:
                continue
            raw = "".join(el.itertext())
            strings[name] = unescape_android(raw)
    return strings


BING_CODES = {"zh": "zh-Hans"}


class BingSession:
    """Session Bing Translator (jeton public de la page traducteur, usage ponctuel)."""

    UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    def __init__(self):
        self.cj = http.cookiejar.CookieJar()
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.cj))
        self.opener.addheaders = [("User-Agent", self.UA)]
        self.ig = ""
        self.iid = ""
        self.key = ""
        self.token = ""
        self.n = 0

    def refresh(self):
        html = self.opener.open("https://www.bing.com/translator", timeout=20).read().decode("utf-8", "ignore")
        self.ig = re.search(r'IG:"([^"]+)"', html).group(1)
        self.iid = re.search(r'data-iid="([^"]+)"', html).group(1)
        p = re.search(r'params_AbusePreventionHelper\s*=\s*\[(\d+),"([^"]+)",(\d+)\]', html)
        self.key, self.token = p.group(1), p.group(2)
        self.n = 0

    def translate(self, text, to):
        if not self.token:
            self.refresh()
        self.n += 1
        data = urllib.parse.urlencode(
            {"fromLang": "fr", "text": text, "to": BING_CODES.get(to, to), "token": self.token, "key": self.key}
        ).encode()
        url = "https://www.bing.com/ttranslatev3?isVertical=1&&IG=%s&IID=%s.%d" % (self.ig, self.iid, self.n)
        req = urllib.request.Request(
            url,
            data=data,
            headers={
                "User-Agent": self.UA,
                "Content-Type": "application/x-www-form-urlencoded",
                "Referer": "https://www.bing.com/translator",
                "Origin": "https://www.bing.com",
            },
        )
        with self.opener.open(req, timeout=30) as resp:
            payload = json.loads(resp.read().decode("utf-8"))
        if isinstance(payload, list) and payload and "translations" in payload[0]:
            return payload[0]["translations"][0]["text"]
        return None


_BING_LOCAL = threading.local()


def bing_session():
    if not hasattr(_BING_LOCAL, "session"):
        _BING_LOCAL.session = BingSession()
    return _BING_LOCAL.session


def translate_bing(texts, code):
    for attempt in range(3):
        try:
            out = bing_session().translate("\n<<<>>>\n".join(texts), code)
        except Exception:
            out = None
        if out:
            parts = re.split(r"\s*<<<>>>\s*", out.strip("\n"))
            if len(parts) == len(texts):
                return parts
        # Trop long ou jeton expiré : on repart avec un nouveau jeton.
        try:
            bing_session().refresh()
        except Exception:
            pass
        _time.sleep(0.6)
    if len(texts) > 1:
        mid = len(texts) // 2
        left = translate_bing(texts[:mid], code)
        right = translate_bing(texts[mid:], code)
        if left is not None and right is not None:
            return left + right
    return None


def translate_batch(texts, code):
    """Traduit une liste de textes ; renvoie None si le service échoue."""
    if os.environ.get("PACK_ENGINE", "google") == "bing":
        return translate_bing(texts, code)
    for attempt in range(4):
        try:
            q = "\n<<<>>>\n".join(texts)
            data = urllib.parse.urlencode(
                {"client": "gtx", "sl": "fr", "tl": code, "dt": "t", "q": q}
            ).encode("utf-8")
            req = urllib.request.Request(
                "https://translate.googleapis.com/translate_a/single",
                data=data,
                headers={"Content-Type": "application/x-www-form-urlencoded", "User-Agent": "Mozilla/5.0"},
            )
            with urllib.request.urlopen(req, timeout=25) as resp:
                payload = json.load(resp)
            translated = "".join(seg[0] for seg in payload[0] if seg and seg[0])
            parts = re.split(r"\s*<<<>>>\s*", translated.strip("\n"))
            if len(parts) == len(texts):
                return parts
        except Exception:
            pass
        time.sleep(1.5 * (attempt + 1))
    return None


def translate_strings(fr: dict, en: dict, code: str) -> dict:
    result = {}
    keys = list(fr.keys())
    todo = []
    for key in keys:
        src = fr[key]
        if not src.strip() or not re.search(r"[A-Za-zÀ-ÿ]", src):
            result[key] = src
            continue
        tokens = []

        def protect(match):
            tokens.append(match.group(0))
            return "[[P%d]]" % (len(tokens) - 1)

        result[key] = None
        todo.append((key, FMT_RE.sub(protect, src), tokens))

    chunk_size = int(os.environ.get("PACK_CHUNK", "40"))
    if os.environ.get("PACK_ENGINE", "google") == "bing":
        max_chars = int(os.environ.get("PACK_CHARS", "850"))
        batches = []
        cur = []
        size = 0
        for item in todo:
            length = len(item[1]) + 9
            if cur and (size + length > max_chars or len(cur) >= chunk_size):
                batches.append(cur)
                cur = []
                size = 0
            cur.append(item)
            size += length
        if cur:
            batches.append(cur)
    else:
        batches = [todo[i:i + chunk_size] for i in range(0, len(todo), chunk_size)]
    for batch in batches:
        _time.sleep(float(os.environ.get("PACK_DELAY", "1.0")))
        texts = [b[1] for b in batch]
        parts = translate_batch(texts, code)
        if parts is None:
            for key, text, tokens in batch:
                one = translate_batch([text], code)
                parts_one = one[0] if one else None
                result[key] = restore(key, parts_one, tokens, text, en)
            continue
        for (key, text, tokens), part in zip(batch, parts):
            result[key] = restore(key, part, tokens, text, en, fr[key])
    # Textes absents de la source française : reprendre l'anglais.
    for key, val in en.items():
        if key not in result or result[key] is None:
            result[key] = val
    return {k: v for k, v in result.items() if isinstance(v, str)}


def restore(key, translated, tokens, protected, en, original=None):
    if translated is None:
        return en.get(key, original or protected)
    text = translated.strip("\n")

    def put(match):
        idx = int(match.group(1))
        return tokens[idx] if idx < len(tokens) else match.group(0)

    text = TOKEN_RE.sub(put, text)
    if "[[P" in text:
        return en.get(key, original or protected)
    # Les retours à la ligne internes doivent survivre.
    return text


def head_size(url: str):
    for attempt in range(3):
        try:
            req = urllib.request.Request(url, method="HEAD", headers={"User-Agent": "Orhun/1.0"})
            with urllib.request.urlopen(req, timeout=20) as resp:
                size = resp.headers.get("Content-Length")
                if size and resp.status == 200:
                    return int(size)
        except Exception:
            time.sleep(1)
    return 0


def build(code: str, fr: dict, en: dict) -> dict:
    strings = translate_strings(fr, en, code)
    cmd = COMMANDS.get(code, {})
    commands = {
        "sendVerbs": cmd.get("v", []),
        "messageWords": cmd.get("m", []),
        "whatsappWords": cmd.get("w", []),
        "smsWords": cmd.get("s", []),
        "toWords": cmd.get("t", []),
        "sayingWords": cmd.get("sa", []),
        "todayWords": cmd.get("td", []),
        "tomorrowWords": cmd.get("tm", []),
        "dativeSuffixes": cmd.get("ds", []),
    }
    pack = {"code": code, "name": LANGUAGES[code], "version": 1, "source": "fr", "strings": strings, "commands": commands}
    folder = VOSK_MODELS.get(code)
    if folder:
        url = VOSK + folder + ".zip"
        size = head_size(url)
        if size > 0:
            pack["voice"] = {"voskUrl": url, "voskFolder": folder, "voskSizeBytes": size}
    return pack


def write_index(out_dir: str, codes) -> None:
    languages = []
    for code in sorted(set(codes)):
        path = os.path.join(out_dir, code + ".json")
        if not os.path.isfile(path):
            continue
        try:
            with open(path, encoding="utf-8") as fh:
                pack = json.load(fh)
            name = pack.get("name") or code
            version = int(pack.get("version", 1))
        except Exception:
            name = code
            version = 1
        languages.append({
            "code": code,
            "name": name,
            "version": version,
            "file": code + ".json",
            "sizeBytes": os.path.getsize(path),
        })
    index = {"version": 2, "languages": languages}
    with open(os.path.join(out_dir, "index.json"), "w", encoding="utf-8") as fh:
        json.dump(index, fh, ensure_ascii=False, indent=2)
        fh.write("\n")


def main():
    args = sys.argv[1:]
    reindex_only = False
    if "--reindex" in args:
        args = [a for a in args if a != "--reindex"]
        reindex_only = not args
    wanted = args or ([] if reindex_only else list(LANGUAGES.keys()))
    os.makedirs(OUT, exist_ok=True)
    if reindex_only:
        existing = [f[:-5] for f in os.listdir(OUT) if f.endswith(".json") and f != "index.json"]
        write_index(OUT, existing)
        print("INDEX", len(existing), flush=True)
        return
    fr = load_strings("values")
    en = load_strings("values-en")
    print("strings fr=%d en=%d" % (len(fr), len(en)), flush=True)
    done = []
    workers = int(os.environ.get("PACK_WORKERS", "1"))
    with concurrent.futures.ThreadPoolExecutor(max(1, workers)) as pool:
        futures = {pool.submit(build, code, fr, en): code for code in wanted}
        for fut in concurrent.futures.as_completed(futures):
            code = futures[fut]
            try:
                pack = fut.result()
                path = os.path.join(OUT, code + ".json")
                with open(path, "w", encoding="utf-8") as fh:
                    json.dump(pack, fh, ensure_ascii=False, separators=(",", ":"))
                same = sum(1 for k, v in pack["strings"].items() if fr.get(k) == v)
                print("OK %s strings=%d identical=%d voice=%s size=%d" % (
                    code, len(pack["strings"]), same, "voice" in pack, os.path.getsize(path)), flush=True)
                done.append(code)
            except Exception as exc:
                print("FAIL %s %r" % (code, exc), flush=True)
    existing = [f[:-5] for f in os.listdir(OUT) if f.endswith(".json") and f != "index.json"]
    write_index(OUT, set(done) | set(existing))
    print("DONE", len(done), sorted(done), flush=True)


if __name__ == "__main__":
    main()
