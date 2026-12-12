#!/usr/bin/env python3
"""Render Kash Moni Radar documentation (Markdown) to a printable PDF.

Usage:
    python3 tools/md_to_pdf.py docs/GUIDE.md docs/FAQ.md -o docs/KashMoniRadar-Manual-and-FAQ.pdf \
        --title "Kash Moni Radar" --subtitle "User Guide & FAQ" --version 1.8.0

Supported Markdown subset: #, ##, ### headings, paragraphs, - bullets, 1. numbered lists,
| tables |, --- rules, > quotes, **bold**, *italic*, `code`, and bold-only lines ending in "?"
rendered as sub-headings (used for FAQ questions).

Fonts: NotoSerif (regular/bold/italic/bold-italic) + DroidSansMono from the system font folder,
falling back to fpdf2's core fonts if they are not found. No internet needed.
"""
from __future__ import annotations

import argparse
import datetime as _dt
import os
import re
import sys

from fpdf import FPDF
from fpdf.enums import XPos, YPos
from fpdf.fonts import FontFace

# ----------------------------------------------------------------------------- fonts

FONT_DIRS = ["/system/fonts", os.path.expanduser("~/.fonts"), "tools/fonts"]
SERIF = {  # style -> file name candidates
    "": ["NotoSerif-Regular.ttf", "DejaVuSerif.ttf", "Roboto-Regular.ttf"],
    "B": ["NotoSerif-Bold.ttf", "DejaVuSerif-Bold.ttf", "DroidSans-Bold.ttf"],
    "I": ["NotoSerif-Italic.ttf", "DejaVuSerif-Italic.ttf", "Roboto-Regular.ttf"],
    "BI": ["NotoSerif-BoldItalic.ttf", "DejaVuSerif-BoldItalic.ttf", "DroidSans-Bold.ttf"],
}
MONO = ["DroidSansMono.ttf", "DejaVuSansMono.ttf", "CutiveMono.ttf"]


def find_font(names: list[str]) -> str | None:
    for d in FONT_DIRS:
        for n in names:
            p = os.path.join(d, n)
            if os.path.isfile(p):
                return p
    return None


# ----------------------------------------------------------------------------- markdown

INLINE_RE = re.compile(r"(\*\*.+?\*\*|`[^`]+`|\*[^*]+?\*)")


def inline(text: str) -> list[tuple[str, str]]:
    """Split a line into (style, text) runs. Styles: '', 'B', 'I', 'M'."""
    out: list[tuple[str, str]] = []
    for part in INLINE_RE.split(text):
        if not part:
            continue
        if part.startswith("**") and part.endswith("**") and len(part) > 4:
            out.append(("B", part[2:-2]))
        elif part.startswith("`") and part.endswith("`") and len(part) > 2:
            out.append(("M", part[1:-1]))
        elif part.startswith("*") and part.endswith("*") and len(part) > 2:
            out.append(("I", part[1:-1]))
        else:
            out.append(("", part))
    return out


def plain(text: str) -> str:
    """Markdown stripped — for table cells."""
    text = re.sub(r"\*\*(.+?)\*\*", r"\1", text)
    text = re.sub(r"`([^`]+)`", r"\1", text)
    return re.sub(r"(?<!\w)\*(?!\s)(.+?)(?<!\s)\*(?!\w)", r"\1", text)


def parse(md: str) -> list[tuple]:
    blocks: list[tuple] = []
    lines = md.split("\n")
    i = 0
    while i < len(lines):
        raw = lines[i]
        line = raw.rstrip()
        s = line.strip()
        if not s:
            i += 1
            continue
        # headings
        m = re.match(r"^(#{1,4})\s+(.*)$", s)
        if m:
            blocks.append(("h", len(m.group(1)), m.group(2).strip()))
            i += 1
            continue
        # horizontal rule
        if re.fullmatch(r"-{3,}|\*{3,}", s):
            blocks.append(("hr",))
            i += 1
            continue
        # table
        if s.startswith("|"):
            rows = []
            while i < len(lines) and lines[i].strip().startswith("|"):
                cells = [c.strip() for c in lines[i].strip().strip("|").split("|")]
                if not all(re.fullmatch(r":?-{2,}:?", c) for c in cells if c):
                    rows.append(cells)
                i += 1
            blocks.append(("table", rows))
            continue
        # blockquote
        if s.startswith(">"):
            buf = []
            while i < len(lines) and lines[i].strip().startswith(">"):
                buf.append(lines[i].strip().lstrip(">").strip())
                i += 1
            blocks.append(("quote", " ".join(buf)))
            continue
        # bullets / numbered lists (with indented continuation lines)
        m_ul, m_ol = re.match(r"^[-*]\s+(.*)$", s), re.match(r"^\d+[.)]\s+(.*)$", s)
        if m_ul or m_ol:
            pattern = r"^[-*]\s+(.*)$" if m_ul else r"^\d+[.)]\s+(.*)$"
            items = [ (m_ul or m_ol).group(1) ]
            i += 1
            while i < len(lines):
                cur, stripped = lines[i], lines[i].strip()
                if not stripped:
                    break
                mm = re.match(pattern, stripped)
                if mm:
                    items.append(mm.group(1))
                    i += 1
                    continue
                cont = cur.startswith(("  ", "\t"))
                blocky = stripped.startswith(("|", ">", "#")) or re.match(r"^\d+[.)]\s", stripped)
                if items and cont and not blocky:
                    items[-1] = items[-1] + " " + stripped
                    i += 1
                    continue
                break
            blocks.append(("ol" if m_ol else "ul", items))
            continue
        # paragraph (may continue on following non-blank lines)
        buf = [s]
        i += 1
        while i < len(lines):
            nxt = lines[i].strip()
            if not nxt or nxt.startswith(("|", ">", "#", "-", "*")) or re.match(r"^\d+[.)]\s", nxt):
                break
            buf.append(nxt)
            i += 1
        text = " ".join(buf)
        # FAQ style: a leading bold question becomes a sub-heading, the rest is its answer
        m_q = re.match(r"^\*\*(.+?\?)\*\*\s*(.*)$", text)
        if m_q:
            blocks.append(("q", m_q.group(1)))
            if m_q.group(2).strip():
                blocks.append(("p", m_q.group(2).strip()))
        else:
            blocks.append(("p", text))
    return blocks


# ----------------------------------------------------------------------------- pdf

INK = (26, 28, 31)
MID = (96, 102, 110)
ACCENT = (11, 105, 88)
GOLD = (168, 118, 30)
LIGHT = (232, 235, 238)


class Manual(FPDF):
    def __init__(self, meta: dict, doc_title: str):
        super().__init__(unit="mm", format="A4")
        self.meta = meta
        self.doc_title = doc_title
        self.set_margins(18, 16, 18)
        self.set_auto_page_break(True, 18)
        self.alias_nb_pages()
        self._setup_fonts()
        self.toc: list[tuple[int, str, int]] = []

    def _setup_fonts(self):
        ok = True
        for style, names in SERIF.items():
            p = find_font(names)
            if p:
                self.add_font("Serif", style, p)
            else:
                ok = False
        mp = find_font(MONO)
        if mp:
            self.add_font("Mono", "", mp)
            self.add_font("Mono", "B", mp)
            self.add_font("Mono", "I", mp)
            self.add_font("Mono", "BI", mp)
        else:
            ok = False
        self.serif_ok = ok
        if not ok:  # last-resort fallback to core fonts
            self.set_font("helvetica", "", 10)

    # ---- chrome
    def footer(self):
        if self.page_no() == 1:
            return
        self.set_y(-13)
        self.set_draw_color(*LIGHT)
        self.set_line_width(0.2)
        self.line(18, self.get_y() - 2, 192, self.get_y() - 2)
        self.set_font("Serif", "", 7.6)
        self.set_text_color(*MID)
        self.cell(120, 5, f"{self.meta['title']} — {self.meta['subtitle']}", align="L")
        self.cell(54, 5, f"Page {self.page_no()} of {{nb}}", align="R")

    def f(self, style: str, size: float, color=INK):
        fam = "Mono" if style == "M" else "Serif"
        st = "" if style == "M" else style
        self.set_font(fam, st, size)
        self.set_text_color(*color)

    # ---- inline runs
    def write_runs(self, runs: list[tuple[str, str]], size: float, color=INK, indent: float = 0.0):
        self.set_x(self.l_margin + indent)
        for style, text in runs:
            self.f(style, size, color)
            self.write(5.4, self.wrap_long(text))
        self.ln(5.6)

    @staticmethod
    def wrap_long(text: str, limit: int = 46, width: int = 34) -> str:
        """Insert hard breaks inside very long tokens (URLs) so they cannot overflow."""
        out = []
        for word in text.split(" "):
            if len(word) > limit and ("/" in word or "." in word):
                segs = re.findall(r"[^/]*/|[^/]+$", word) or [word]
                lines, cur = [], ""
                for seg in segs:
                    if cur and len(cur) + len(seg) > width:
                        lines.append(cur)
                        cur = seg
                    else:
                        cur += seg
                if cur:
                    lines.append(cur)
                word = "\n".join(lines)
            out.append(word)
        return " ".join(out)

    # ---- blocks
    def cover(self):
        self.add_page()
        self.set_draw_color(*GOLD)
        self.set_line_width(1.6)
        self.line(18, 40, 92, 40)
        self.set_y(48)
        self.f("", 34, INK)
        self.multi_cell(0, 13, self.meta["title"], new_x=XPos.LMARGIN, new_y=YPos.NEXT)
        self.f("", 19, ACCENT)
        self.multi_cell(0, 10, self.meta["subtitle"], new_x=XPos.LMARGIN, new_y=YPos.NEXT)
        self.ln(4)
        self.f("", 11.5, MID)
        self.multi_cell(0, 6, self.meta["tagline"], new_x=XPos.LMARGIN, new_y=YPos.NEXT)
        self.ln(10)
        self.set_draw_color(*LIGHT)
        self.set_line_width(0.3)
        self.line(18, self.get_y(), 192, self.get_y())
        self.ln(6)
        self.f("", 10)
        for k, v in self.meta["facts"]:
            self.f("B", 9.5, MID)
            self.cell(38, 6, k)
            self.f("", 10)
            self.multi_cell(0, 6, v, new_x=XPos.LMARGIN, new_y=YPos.NEXT)
        self.ln(6)
        self.set_y(250)
        self.f("", 8.6, MID)
        self.multi_cell(
            0,
            5,
            "Alerts only. Kash Moni Radar never trades, never asks for API keys or account "
            "credentials, and stores everything on the phone.",
            new_x=XPos.LMARGIN,
            new_y=YPos.NEXT,
        )

    def contents(self, entries: list[tuple[int, str, int]]):
        self.add_page()
        self.f("B", 20, INK)
        self.multi_cell(0, 11, "Contents", new_x=XPos.LMARGIN, new_y=YPos.NEXT)
        self.ln(2)
        self.set_draw_color(*GOLD)
        self.set_line_width(1.0)
        self.line(18, self.get_y(), 58, self.get_y())
        self.ln(7)
        for level, text, page in entries:
            size = 10.4 if level == 2 else 9.2
            indent = 0.0 if level == 2 else 7.0
            self.set_x(self.l_margin + indent)
            self.f("B" if level == 2 else "", size, INK if level == 2 else MID)
            label = plain(text)
            w = 174 - indent
            dots = " " + "." * max(2, int((w - len(label) * size * 0.19) / (size * 0.115)))
            self.cell(w - 8, 6.4, label + (dots if page else ""))
            self.f("", size, MID)
            self.cell(8, 6.4, str(page) if page else "", align="R")
            self.ln(6.4)
        self.ln(3)

    def heading(self, level: int, text: str, collect: bool):
        if level == 1:
            if self.page_no() > 1:
                self.add_page()
            self.ln(1)
            self.f("B", 22, INK)
            self.multi_cell(0, 12, plain(text), new_x=XPos.LMARGIN, new_y=YPos.NEXT)
            self.ln(2)
            self.set_draw_color(*ACCENT)
            self.set_line_width(1.2)
            self.line(18, self.get_y(), 72, self.get_y())
            self.ln(6)
            return
        if level == 2:
            if self.get_y() > 232:
                self.add_page()
            else:
                self.ln(4)
            self.f("B", 15.5, ACCENT)
            self.multi_cell(0, 8.5, plain(text), new_x=XPos.LMARGIN, new_y=YPos.NEXT)
            self.set_draw_color(*LIGHT)
            self.set_line_width(0.3)
            self.line(18, self.get_y(), 192, self.get_y())
            self.ln(3)
            if collect:
                self.toc.append((2, text, self.page_no()))
            return
        # level 3+
        if self.get_y() > 250:
            self.add_page()
        else:
            self.ln(2)
        self.f("B", 11.6, INK)
        self.multi_cell(0, 6.4, plain(text), new_x=XPos.LMARGIN, new_y=YPos.NEXT)
        self.ln(1.4)
        if collect:
            self.toc.append((3, text, self.page_no()))

    def question(self, text: str):
        if self.get_y() > 258:
            self.add_page()
        else:
            self.ln(2.4)
        self.f("B", 10.6, ACCENT)
        self.multi_cell(0, 5.8, plain(text), new_x=XPos.LMARGIN, new_y=YPos.NEXT)
        self.ln(0.6)

    def paragraph(self, text: str, size: float = 10.2, color=INK):
        self.write_runs(inline(text), size, color)

    def bullets(self, items: list[str], ordered: bool):
        left0 = self.l_margin
        for n, item in enumerate(items, 1):
            marker = f"{n}." if ordered else "•"
            self.set_x(left0 + 2)
            self.f("", 10.2, ACCENT if not ordered else INK)
            self.cell(6.5, 5.4, marker)
            self.set_left_margin(left0 + 8)          # hanging indent for wrapped lines
            try:
                for style, chunk in inline(item):
                    self.f(style, 10.2)
                    self.write(5.4, self.wrap_long(chunk))
            finally:
                self.set_left_margin(left0)
            self.ln(5.6)
        self.ln(1)

    def md_table(self, rows: list[list[str]]):
        if not rows:
            return
        n = max(len(r) for r in rows)
        rows = [r + [""] * (n - len(r)) for r in rows]
        epw = 174.0
        if n == 2:
            frac = [0.34, 0.66]
        elif n == 3:
            frac = [0.28, 0.26, 0.46]
        else:
            frac = [1 / n] * n
        widths = [f * epw for f in frac]
        self.ln(1)
        self.set_draw_color(*LIGHT)
        self.set_line_width(0.2)
        head = FontFace(emphasis="BOLD", color=INK, fill_color=(243, 245, 246), size_pt=8.6)
        body = FontFace(color=INK, size_pt=8.6)
        with self.table(
            col_widths=widths,
            headings_style=head,
            text_align="LEFT",
            line_height=4.4,
            padding=(1.4, 1.4, 1.0, 1.0),
            cell_fill_color=(252, 252, 253),
            cell_fill_mode="NONE",
        ) as t:
            for r_i, r in enumerate(rows):
                row = t.row()
                for c in r:
                    row.cell(plain(c), style=body)
        self.ln(2.5)

    def rule(self):
        self.ln(1.5)
        self.set_draw_color(*LIGHT)
        self.set_line_width(0.3)
        self.line(18, self.get_y(), 192, self.get_y())
        self.ln(3)

    def quote(self, text: str):
        self.set_fill_color(247, 249, 249)
        self.set_x(self.l_margin)
        y0 = self.get_y()
        self.f("I", 10, MID)
        self.multi_cell(170, 5.4, plain(text), fill=True, new_x=XPos.LMARGIN, new_y=YPos.NEXT)
        self.ln(2.5)


def render(md_texts: list[str], meta: dict, toc_pages: dict | None = None, collect: bool = False):
    pdf = Manual(meta, meta["title"])
    pdf.cover()
    if toc_pages is None:
        # placeholder contents (same page count as the real one: estimate from entry count)
        entries = []
        for md in md_texts:
            for b in parse(md):
                if b[0] == "h" and b[1] in (2, 3):
                    entries.append((b[1], b[2], 0))
        pdf.contents([(l, t, 0) for l, t, _ in entries])
    else:
        pdf.contents([(l, t, toc_pages.get(f"{l}:{t}", 0)) for l, t, _ in toc_pages["__order__"]])
    for md in md_texts:
        blocks = parse(md)
        for b in blocks:
            if b[0] == "h":
                pdf.heading(b[1], b[2], collect)
            elif b[0] == "p":
                pdf.paragraph(b[1])
            elif b[0] == "q":
                pdf.question(b[1])
            elif b[0] == "ul":
                pdf.bullets(b[1], False)
            elif b[0] == "ol":
                pdf.bullets(b[1], True)
            elif b[0] == "table":
                pdf.md_table(b[1])
            elif b[0] == "hr":
                pdf.rule()
            elif b[0] == "quote":
                pdf.quote(b[1])
    return pdf


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("files", nargs="+")
    ap.add_argument("-o", "--out", required=True)
    ap.add_argument("--title", default="Kash Moni Radar")
    ap.add_argument("--subtitle", default="User Guide & FAQ")
    ap.add_argument("--version", default="")
    ap.add_argument("--date", default="")
    ap.add_argument("--tagline", default="Know the setup before the move.")
    ap.add_argument("--covers", default="every screen and tool in the shipped app, plus the FAQ")
    ap.add_argument("--platform", default="Android · alerts only")
    args = ap.parse_args()

    texts = [open(f, encoding="utf-8").read() for f in args.files]
    meta = {
        "title": args.title,
        "subtitle": args.subtitle,
        "tagline": args.tagline,
        "facts": [
            ("Version", args.version or "—"),
            ("Build date", args.date or _dt.date.today().isoformat()),
            ("Platform", args.platform),
            ("Covers", args.covers),
        ],
    }

    # pass 1: find heading pages
    p1 = render(texts, meta, toc_pages=None, collect=True)
    pages = {f"{l}:{t}": pg for l, t, pg in p1.toc}
    order = p1.toc
    # pass 2..4: insert the real TOC and correct for the pagination shift
    prev = None
    for _ in range(4):
        toc = {"__order__": order, **pages}
        p2 = render(texts, meta, toc_pages=toc, collect=True)
        new_pages = {f"{l}:{t}": pg for l, t, pg in p2.toc}
        if new_pages == pages:
            break
        pages = new_pages
        order = p2.toc
        prev = p2
    out_pdf = p2 if prev is None else prev
    out_pdf.output(args.out)
    n = out_pdf.page_no()
    print(f"wrote {args.out} — {n} pages, {len(pages)} TOC entries")
    return 0


if __name__ == "__main__":
    sys.exit(main())
