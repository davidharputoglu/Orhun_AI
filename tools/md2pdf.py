#!/usr/bin/env python3
"""Générateur PDF minimal (sans dépendance) pour les documents légaux Markdown.

Encodage WinAnsi (CP1252) pour le français ; les caractères turcs absents de CP1252
sont translittérés en ASCII. Usage : python3 tools/md2pdf.py entree.md sortie.pdf
"""
import re
import sys

PAGE_W, PAGE_H = 595, 842
MARGIN = 52
BODY_SIZE = 10
BODY_LEAD = 14
MAX_CHARS_BODY = 92
MAX_CHARS_BOLD = 76

TURKISH = {
    "ş": "s", "Ş": "S", "ğ": "g", "Ğ": "G", "ı": "i", "İ": "I",
    "ç": "c", "Ç": "C", "ö": "o", "Ö": "O", "ü": "u", "Ü": "U",
    "â": "a", "î": "i", "û": "u", "ê": "e",
}
SKIP_CHARS = "✓✔✅❌⚠️📱🔒🧪"


def clean(text: str) -> str:
    text = text.replace("**", "").replace("__", "")
    text = re.sub(r"`([^`]*)`", r"\1", text)
    text = re.sub(r"\[([^\]]+)\]\(([^)]+)\)", r"\1 (\2)", text)
    for ch in SKIP_CHARS:
        text = text.replace(ch, "")
    for k, v in TURKISH.items():
        text = text.replace(k, v)
    return text


def winansi(text: str) -> bytes:
    out = bytearray()
    for ch in text:
        try:
            out += ch.encode("cp1252")
        except UnicodeEncodeError:
            out += b"?"
    return bytes(out)


def pdf_string(text: str) -> bytes:
    raw = winansi(text)
    res = bytearray(b"(")
    for b in raw:
        if b in (0x28, 0x29, 0x5C):
            res += b"\\" + bytes([b])
        elif 32 <= b <= 126:
            res.append(b)
        else:
            res += ("\\%03o" % b).encode("ascii")
    res += b")"
    return bytes(res)


def wrap(text: str, limit: int) -> list[str]:
    words = text.split(" ")
    lines, cur = [], ""
    for w in words:
        if not w:
            continue
        while len(w) > limit:
            if cur:
                lines.append(cur)
                cur = ""
            lines.append(w[:limit])
            w = w[limit:]
        cand = w if not cur else cur + " " + w
        if len(cand) <= limit:
            cur = cand
        else:
            if cur:
                lines.append(cur)
            cur = w
    if cur:
        lines.append(cur)
    return lines or [""]


def parse_markdown(md_text: str):
    """Retourne une liste de blocs (kind, texte) : ('title'|'h2'|'h3'|'body'|'gap', texte)."""
    blocks = []
    for raw in md_text.splitlines():
        line = raw.rstrip()
        stripped = line.strip()
        if not stripped:
            blocks.append(("gap", ""))
            continue
        if stripped.startswith("# "):
            blocks.append(("title", clean(stripped[2:].strip())))
        elif stripped.startswith("## "):
            blocks.append(("h2", clean(stripped[3:].strip())))
        elif stripped.startswith("### "):
            blocks.append(("h3", clean(stripped[4:].strip())))
        elif stripped in ("---", "***", "___"):
            blocks.append(("gap", ""))
        elif re.fullmatch(r"-{3,}", stripped):
            blocks.append(("gap", ""))
        elif stripped.startswith("- ") or stripped.startswith("* "):
            blocks.append(("body", "• " + clean(stripped[2:].strip())))
        elif re.match(r"^\d+\.\s", stripped):
            blocks.append(("body", clean(stripped)))
        else:
            blocks.append(("body", clean(stripped)))
    return blocks


def layout(blocks):
    """Produit des pages : chaque page est une liste de (x, y, size, bold, text)."""
    pages = []
    page = []
    y = PAGE_H - MARGIN
    bottom = MARGIN + 18

    def new_page():
        nonlocal page, y
        pages.append(page)
        page = []
        y = PAGE_H - MARGIN

    def ensure(height):
        nonlocal y
        if y - height < bottom:
            new_page()

    for kind, text in blocks:
        if kind == "gap":
            y -= 6
            if y < bottom:
                new_page()
            continue
        if kind == "title":
            ensure(26)
            for ln in wrap(text, 60):
                ensure(BODY_LEAD + 4)
                page.append((MARGIN, y, 15, True, ln))
                y -= 20
            y -= 4
        elif kind == "h2":
            y -= 8
            ensure(22)
            for ln in wrap(text, MAX_CHARS_BOLD):
                ensure(BODY_LEAD + 2)
                page.append((MARGIN, y, 12, True, ln))
                y -= 17
            y -= 2
        elif kind == "h3":
            ensure(18)
            for ln in wrap(text, MAX_CHARS_BOLD):
                ensure(BODY_LEAD + 2)
                page.append((MARGIN, y, 10.5, True, ln))
                y -= 15
            y -= 1
        else:
            for ln in wrap(text, MAX_CHARS_BODY):
                ensure(BODY_LEAD)
                page.append((MARGIN, y, BODY_SIZE, False, ln))
                y -= BODY_LEAD
    if page:
        pages.append(page)
    return pages


def build_pdf(pages) -> bytes:
    objects = []  # 1-based

    def add(obj: bytes) -> int:
        objects.append(obj)
        return len(objects)

    catalog_id = add(b"")  # placeholder 1
    pages_id = add(b"")    # placeholder 2
    helv_id = add(b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>")
    helv_bold_id = add(b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>")

    page_ids = []
    total = len(pages)
    for index, items in enumerate(pages, start=1):
        ops = []
        for x, y, size, bold, text in items:
            font = "F2" if bold else "F1"
            ops.append(
                b"BT /" + font.encode() + b" " + ("%g" % size).encode() + b" Tf "
                + ("1 0 0 1 %g %g Tm " % (x, y)).encode() + pdf_string(text) + b" Tj ET"
            )
        # Pied de page : « Page X / N » + titre de l'application
        footer = "Orhun AI  -  page %d / %d" % (index, total)
        ops.append(
            b"BT /F1 8 Tf 0.45 0.45 0.45 rg 1 0 0 1 %g %g Tm " .replace(b"rg", b"rg")
            % (MARGIN, MARGIN - 18)
            + pdf_string(footer) + b" Tj ET"
        )
        stream = b"\n".join(ops)
        content_id = add(b"<< /Length " + str(len(stream)).encode() + b" >>\nstream\n" + stream + b"\nendstream")
        page_obj = (
            b"<< /Type /Page /Parent " + str(pages_id).encode() + b" 0 R "
            b"/MediaBox [0 0 " + str(PAGE_W).encode() + b" " + str(PAGE_H).encode() + b"] "
            b"/Resources << /Font << /F1 " + str(helv_id).encode() + b" 0 R /F2 "
            + str(helv_bold_id).encode() + b" 0 R >> >> "
            b"/Contents " + str(content_id).encode() + b" 0 R >>"
        )
        page_ids.append(add(page_obj))

    kids = b" ".join(str(pid).encode() + b" 0 R" for pid in page_ids)
    objects[pages_id - 1] = b"<< /Type /Pages /Kids [" + kids + b"] /Count " + str(total).encode() + b" >>"
    objects[catalog_id - 1] = b"<< /Type /Catalog /Pages " + str(pages_id).encode() + b" 0 R >>"

    out = bytearray(b"%PDF-1.4\n%\xe2\xe3\xcf\xd3\n")
    offsets = [0]
    for i, obj in enumerate(objects, start=1):
        offsets.append(len(out))
        out += str(i).encode() + b" 0 obj\n" + obj + b"\nendobj\n"
    xref_pos = len(out)
    out += b"xref\n0 " + str(len(objects) + 1).encode() + b"\n"
    out += b"0000000000 65535 f \n"
    for off in offsets[1:]:
        out += ("%010d 00000 n \n" % off).encode()
    out += b"trailer\n<< /Size " + str(len(objects) + 1).encode() + b" /Root " + str(catalog_id).encode() + b" 0 R >>\n"
    out += b"startxref\n" + str(xref_pos).encode() + b"\n%%EOF\n"
    return bytes(out)


def main():
    if len(sys.argv) != 3:
        print("Usage: md2pdf.py entree.md sortie.pdf")
        sys.exit(2)
    src, dst = sys.argv[1], sys.argv[2]
    with open(src, encoding="utf-8") as f:
        md = f.read()
    pages = layout(parse_markdown(md))
    data = build_pdf(pages)
    with open(dst, "wb") as f:
        f.write(data)
    print("%s : %d pages, %d octets" % (dst, len(pages), len(data)))


if __name__ == "__main__":
    main()
