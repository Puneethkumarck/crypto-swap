"""Draw the architecture diagrams as SVG with icons, without arrows.

Four layouts: Stack (layers), Seq (use-case steps), Board (swimlanes of
numbered cards) and Tables (entity cards). See README.md.
The palette and its dark-mode variant match docs/images/architecture.svg, and
each SVG carries its own styles because GitHub shows it as an image.
"""

from html import escape

W = 1040
PAD = 24
NODE_H = 92
NODE_W = 184

STYLE = """
svg{--bg:#ffffff;--ink:#1d2226;--muted:#5b646c;--rule:#dfe3e0;--card:#ffffff;--paper:#fbfbf8;
--a-fill:#dbe8fa;--a-line:#2f6db8;--b-fill:#dcefe1;--b-line:#2c8048;--d-fill:#ebe3f7;--d-line:#6f47ad;
--c-fill:#fbecd2;--c-line:#a96a0c;--e-fill:#f9dcd8;--e-line:#b8382b;--n-fill:#f3f4f6;--n-line:#5b646c;
--t-fill:#e3f3f4;--t-line:#1d7a80;--x-fill:#fff2a8;--x-line:#8a7400}
@media (prefers-color-scheme:dark){svg{--bg:#0d1117;--ink:#e6e9eb;--muted:#9ca5ad;--rule:#30363b;--card:#161b22;--paper:#11161c;
--a-fill:#1c3453;--a-line:#84b4ef;--b-fill:#1b3a26;--b-line:#73cc8f;--d-fill:#31244b;--d-line:#b89ae9;
--c-fill:#43320f;--c-line:#eeb55a;--e-fill:#4a201c;--e-line:#f08b7f;--n-fill:#1d2125;--n-line:#c3cad0;
--t-fill:#132c2e;--t-line:#6fd0d6;--x-fill:#4a4214;--x-line:#e8d860}}
text{font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Helvetica,Arial,sans-serif;fill:var(--ink)}
.bg{fill:var(--bg)}
.title{font-size:22px;font-weight:600}
.sub{font-size:13px;fill:var(--muted)}
.tier{fill:var(--paper);stroke:var(--rule);stroke-width:1.5}
.tierlbl{font-size:12px;font-weight:700;letter-spacing:.08em;fill:var(--muted)}
.group{fill:none;stroke:var(--rule);stroke-width:1.2;stroke-dasharray:5 4}
.grouplbl{font-size:11.5px;font-weight:600;fill:var(--muted)}
.name{font-size:14.5px;font-weight:700}
.tech{font-size:11.5px;fill:var(--muted)}
.desc{font-size:12px}
.edge{fill:none;stroke:var(--muted);stroke-width:1.8}
.edge.async{stroke-dasharray:7 5}
.edge.sync{stroke-dasharray:2 4}
.badge{fill:var(--ink)}
.badgetxt{font-size:11px;font-weight:700;fill:var(--bg);text-anchor:middle}
.elbl{font-size:11.5px;font-weight:600;fill:var(--muted);paint-order:stroke;stroke:var(--bg);stroke-width:4px;stroke-linejoin:round}
.ico{fill:none;stroke-width:1.8;stroke-linecap:round;stroke-linejoin:round}
"""

for k in "abcdentx":
    STYLE += (f".f-{k}{{fill:var(--{k}-fill)}}.s-{k}{{stroke:var(--{k}-line)}}"
              f".t-{k}{{fill:var(--{k}-line)}}")

# 24x24 line icons, drawn with stroke only.
ICONS = {
    "person": "M12 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM4 21c0-4.4 3.6-7 8-7s8 2.6 8 7",
    "operator": "M12 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM4 21c0-4.4 3.6-7 8-7s8 2.6 8 7"
                "M6.5 8V6.5a5.5 5.5 0 0 1 11 0V8M17.5 8v2.5a2 2 0 0 1-2 2H13",
    "browser": "M3 5h18v14H3zM3 9h18M6 7h.01M8.5 7h.01",
    "gateway": "M12 3l8 3v6c0 4.5-3.4 8-8 9-4.6-1-8-4.5-8-9V6zM8 12h8M13 9l3 3-3 3",
    "service": "M12 2.5l8.2 4.75v9.5L12 21.5l-8.2-4.75v-9.5zM12 8l3.5 2v4L12 16l-3.5-2v-4z",
    "workflow": "M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM12 7v5l3.5 2",
    "queue": "M4 5h16v4H4zM4 10h16v4H4zM4 15h16v4H4zM16 7h.01M16 12h.01M16 17h.01",
    "database": "M4 6c0-1.7 3.6-3 8-3s8 1.3 8 3-3.6 3-8 3-8-1.3-8-3zM4 6v12c0 1.7 3.6 3 8 3s8-1.3 8-3V6"
                "M4 12c0 1.7 3.6 3 8 3s8-1.3 8-3",
    "vault": "M3 4h18v16H3zM12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM12 9V7M15 12h2M7 8v8",
    "swap": "M4 8h14l-4-4M20 16H6l4 4",
    "ledger": "M5 3h11l3 3v15H5zM9 8h7M9 12h7M9 16h4",
    "check": "M12 3l8 3v6c0 4.5-3.4 8-8 9-4.6-1-8-4.5-8-9V6zM8.5 12l2.5 2.5 4.5-5",
    "mail": "M3 5h18v14H3zM3 6l9 7 9-7",
    "cloud": "M7 18h10a4 4 0 0 0 .6-7.95A6 6 0 0 0 6.1 9.2 4.5 4.5 0 0 0 7 18z",
    "key": "M8 15a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM11.5 11H21M18 11v3M15 11v2",
    "exchange": "M3 21h18M5 21V10M9.5 21V10M14.5 21V10M19 21V10M2.5 8L12 3l9.5 5z",
    "eye": "M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12zM12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6z",
    "gear": "M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM12 2v3M12 19v3M2 12h3M19 12h3M4.9 4.9l2.1 2.1"
            "M17 17l2.1 2.1M4.9 19.1L7 17M17 7l2.1-2.1",
    "clock": "M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM12 7v5l3 3",
    "outbox": "M3 13h5l1.5 3h5L16 13h5M3 13l3-8h12l3 8v6H3zM12 3v7M9.5 7.5L12 10l2.5-2.5",
    "inbox": "M3 13h5l1.5 3h5L16 13h5M3 13l3-8h12l3 8v6H3zM12 10V3M9.5 5.5L12 3l2.5 2.5",
    "api": "M8 7l-5 5 5 5M16 7l5 5-5 5M14 4l-4 16",
}


def icon(name, x, y, size, color):
    s = size / 24
    return (f'<g transform="translate({x:.1f} {y:.1f}) scale({s:.3f})">'
            f'<path d="{ICONS[name]}" class="ico s-{color}"/></g>')


def fit(text, width_px, size, px):
    """A style attribute that shrinks a one-line label to fit width_px, or nothing if it fits."""
    need = text_w(text, px)
    if need <= width_px:
        return ""
    return f' style="font-size:{max(8.5, size * width_px / need):.1f}px"'


def wrap(text, width_px, px_per_char=6.4):
    words, lines, cur = text.split(), [], ""
    limit = max(8, int(width_px / px_per_char))
    for w in words:
        if len(cur) + len(w) + 1 > limit and cur:
            lines.append(cur)
            cur = w
        else:
            cur = f"{cur} {w}".strip()
    if cur:
        lines.append(cur)
    return lines


def tspans(lines, x, y, lh, cls, anchor="middle"):
    out = []
    for i, ln in enumerate(lines):
        out.append(f'<text x="{x:.1f}" y="{y + i * lh:.1f}" class="{cls}" '
                   f'text-anchor="{anchor}">{escape(ln)}</text>')
    return "".join(out)


STACK_CSS = """
.layer{fill:var(--paper);stroke:var(--rule);stroke-width:1.5}
.lnum{font-size:26px;font-weight:800;fill:var(--rule)}
.lname{font-size:12px;font-weight:700;letter-spacing:.08em;fill:var(--muted)}
.strip{fill:var(--bg)}
.wire{stroke:var(--muted);stroke-width:1.4;stroke-dasharray:3 4}
.via{font-size:12px;font-weight:600;fill:var(--muted)}
.chip{stroke-width:1.2}
.chiptxt{font-size:11.5px;font-weight:600}
.chev{fill:var(--muted)}
"""


class Stack:
    """Layers stacked top to bottom, no arrows.

    Boxes sit on a 12-column grid, so a box drawn under another in the same
    columns is what that box uses. Between two layers a strip names how the
    upper layer reaches the lower one.
    """

    COLS = 12
    LEFT = 150  # room for the layer number and name

    def __init__(self, title, subtitle=""):
        self.title, self.subtitle, self.rows = title, subtitle, []

    def layer(self, num, name, boxes, groups=None, height=None):
        """boxes: dicts col, span, icon, name, tech, desc, color, chips, external."""
        self.rows.append(("layer", num, name, boxes, groups or [], height))

    def via(self, text, chips=()):
        """How the layer above reaches the layer below."""
        self.rows.append(("via", text, list(chips)))

    def render(self):
        gx0, gx1 = PAD + self.LEFT, W - PAD - 14
        colw = (gx1 - gx0) / self.COLS
        out, y = [], PAD
        out.append(f'<text x="{PAD}" y="{y + 20}" class="title">{escape(self.title)}</text>')
        y += 30
        if self.subtitle:
            out.append(f'<text x="{PAD}" y="{y + 12}" class="sub">{escape(self.subtitle)}</text>')
            y += 22
        y += 12
        for row in self.rows:
            if row[0] == "via":
                _, text, chips = row
                h = 40
                cy = y + h / 2
                out.append(f'<line x1="{PAD + 20}" y1="{cy}" x2="{W - PAD - 20}" y2="{cy}" class="wire"/>')
                for cx in (PAD + 60, W - PAD - 60):
                    out.append(f'<path d="M{cx - 6} {cy - 4}L{cx + 6} {cy - 4}L{cx} {cy + 5}z" class="chev"/>')
                tw = text_w(text, 6.7) + 24
                cw = sum(text_w(c[0], 6.6) + 30 for c in chips)
                total = tw + cw
                x = W / 2 - total / 2
                out.append(f'<rect x="{x:.1f}" y="{cy - 12}" width="{total:.1f}" height="24" class="strip"/>')
                out.append(f'<text x="{x + 12:.1f}" y="{cy + 4}" class="via">{escape(text)}</text>')
                x += tw
                for label, c in chips:
                    w = text_w(label, 6.6) + 20
                    out.append(f'<rect x="{x:.1f}" y="{cy - 10}" width="{w:.1f}" height="20" rx="10" '
                               f'class="chip f-{c} s-{c}"/><text x="{x + w / 2:.1f}" y="{cy + 4}" '
                               f'class="chiptxt" text-anchor="middle">{escape(label)}</text>')
                    x += w + 10
                y += h
                continue
            _, num, name, boxes, groups, height = row
            gpad = 22 if groups else 0
            bh = height or NODE_H
            h = 18 + gpad + bh + 18 + (10 if groups else 0)
            out.append(f'<rect x="{PAD}" y="{y}" width="{W - 2 * PAD}" height="{h}" rx="14" class="layer"/>')
            out.append(f'<text x="{PAD + 16}" y="{y + 38}" class="lnum">{num}</text>')
            for i, ln in enumerate(wrap(name.upper(), self.LEFT - 30, 7.4)):
                out.append(f'<text x="{PAD + 16}" y="{y + 60 + i * 15}" class="lname">{escape(ln)}</text>')
            by = y + 18 + gpad
            for gname, c0, span in groups:
                gx = gx0 + c0 * colw + 2
                out.append(f'<rect x="{gx:.1f}" y="{by - 24}" width="{span * colw - 4:.1f}" '
                           f'height="{bh + 34}" rx="10" class="group"/>'
                           f'<text x="{gx + 10:.1f}" y="{by - 9}" class="grouplbl">{escape(gname)}</text>')
            for b in boxes:
                bx = gx0 + b["col"] * colw + 8
                bw = b["span"] * colw - 16
                out.append(self._box(b, bx, by, bw, bh))
            y += h + 2
        h = y + PAD
        return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {h:.0f}" width="{W}" '
                f'height="{h:.0f}" role="img" aria-labelledby="t"><title id="t">{escape(self.title)}</title>'
                f'<style>{STYLE}{STACK_CSS}</style><rect width="{W}" height="{h:.0f}" class="bg"/>'
                + "".join(out) + "</svg>")

    def _box(self, b, x, y, w, h):
        c = b.get("color", "a")
        dash = ' stroke-dasharray="6 4"' if b.get("external") else ""
        parts = [f'<rect x="{x:.1f}" y="{y:.1f}" width="{w:.1f}" height="{h}" rx="10" '
                 f'class="f-{c} s-{c}" stroke-width="1.8"{dash}/>',
                 icon(b["icon"], x + 12, y + 12, 28, c),
                 f'<text x="{x + 50:.1f}" y="{y + 25:.1f}" class="name"{fit(b["name"], w - 58, 14.5, 7.4)}>'
                 f'{escape(b["name"])}</text>']
        if b.get("tech"):
            parts.append(f'<text x="{x + 50:.1f}" y="{y + 40:.1f}" class="tech"{fit(b["tech"], w - 58, 11.5, 6.0)}>'
                         f'{escape(b["tech"])}</text>')
        ty = y + 62
        if b.get("desc"):
            lines = wrap(b["desc"], w - 24)
            parts.append(tspans(lines, x + 12, ty, 14.5, "desc", "start"))
            ty += 14.5 * len(lines) + 4
        if b.get("chips"):
            cx = x + 12
            for label in b["chips"]:
                cw = text_w(label, 6.4) + 16
                if cx + cw > x + w - 8:
                    cx, ty = x + 12, ty + 24
                parts.append(f'<rect x="{cx:.1f}" y="{ty - 6:.1f}" width="{cw:.1f}" height="20" rx="6" '
                             f'class="chip" style="fill:var(--bg)" stroke="var(--{c}-line)"/>'
                             f'<text x="{cx + cw / 2:.1f}" y="{ty + 8:.1f}" class="chiptxt" '
                             f'text-anchor="middle">{escape(label)}</text>')
                cx += cw + 6
        return "".join(parts)


SEQ_CSS = """
.lband{stroke-width:1.4}
.lbandtxt{font-size:11px;font-weight:700;letter-spacing:.04em}
.pname{font-size:12.5px;font-weight:700;text-anchor:middle}
.life{stroke:var(--rule);stroke-width:1.4;stroke-dasharray:2 5}
.bar{stroke-width:1.3}
.reply{fill:var(--bg);stroke-dasharray:5 3}
.stxt{font-size:12px}
.frame{fill:var(--paper);stroke:var(--muted);stroke-width:1;stroke-opacity:.5}
.ftab{fill:var(--muted)}
.ftabtxt{font-size:11px;font-weight:700;fill:var(--bg)}
.felse{stroke:var(--muted);stroke-width:1;stroke-dasharray:5 4;stroke-opacity:.7}
.felsetxt{font-size:11px;font-weight:600;font-style:italic;fill:var(--muted)}
.note{fill:var(--paper);stroke:var(--rule);stroke-width:1.2}
.notetxt{font-size:11.5px;font-style:italic;fill:var(--muted)}
"""


def text_w(s, px=6.3):
    """Rough rendered width of s: px is the width of an average lower-case letter."""
    k = px / 6.3
    w = 0.0
    for ch in s:
        if ch in "iljtfr.,:;'|!()[] ":
            w += 3.6
        elif ch in "mwMW":
            w += 9.6
        elif ch.isupper() or ch in "_%&@#":
            w += 8.0
        elif ch.isdigit():
            w += 6.8
        else:
            w += 6.4
    return w * k


class Seq:
    """A use case as numbered steps between lanes, grouped by layer.

    A step is a bar from the caller's lane to the callee's: a dot marks the
    caller, a bar end marks the callee. A dashed bar is a reply.
    """

    ROW = 34

    def __init__(self, title, subtitle=""):
        self.title, self.subtitle = title, subtitle
        self.layers, self.items, self.n = [], [], 0

    def layer(self, name, color, *participants):
        """participants: (id, icon, name)."""
        self.layers.append((name, color, participants))

    def step(self, a, b, text, reply=False):
        self.n += 1
        self.items.append(("step", a, b, text, reply, self.n))

    def do(self, a, text):
        self.step(a, a, text)

    def reply(self, a, b, text):
        self.step(a, b, text, reply=True)

    def alt(self, kind, label):
        self.items.append(("open", kind, label))

    def otherwise(self, label):
        self.items.append(("else", label))

    def end(self):
        self.items.append(("close",))

    def note(self, text):
        self.items.append(("note", text))

    def render(self):
        cols, color_of = [], {}
        for lname, c, ps in self.layers:
            for p in ps:
                cols.append(p)
                color_of[p[0]] = c
        n = len(cols)
        x0, x1 = PAD + 8, W - PAD - 8
        cw = (x1 - x0) / n
        cx = {p[0]: x0 + cw * (i + 0.5) for i, p in enumerate(cols)}
        out, y = [], PAD
        out.append(f'<text x="{PAD}" y="{y + 20}" class="title">{escape(self.title)}</text>')
        y += 30
        if self.subtitle:
            out.append(f'<text x="{PAD}" y="{y + 12}" class="sub">{escape(self.subtitle)}</text>')
            y += 22
        y += 12
        # layer bands, tall enough for the longest participant name
        nl = max(len(wrap(p[2], cw - 8, 7.0)) for p in cols)
        bandh = 64 + 14 * nl
        i = 0
        for lname, c, ps in self.layers:
            bx = x0 + cw * i + 3
            bw = cw * len(ps) - 6
            out.append(f'<rect x="{bx:.1f}" y="{y}" width="{bw:.1f}" height="{bandh}" rx="10" '
                       f'class="lband f-{c} s-{c}"/>')
            lbl = lname.upper()
            fs = min(11.0, 11.0 * (bw - 10) / max(1.0, text_w(lbl, 6.6)))
            out.append(f'<text x="{bx + bw / 2:.1f}" y="{y + 17}" class="lbandtxt t-{c}" '
                       f'text-anchor="middle" style="font-size:{fs:.1f}px">{escape(lbl)}</text>')
            for p in ps:
                px = cx[p[0]]
                out.append(icon(p[1], px - 13, y + 26, 26, c))
                lines = wrap(p[2], cw - 8, 7.0)
                out.append(tspans(lines, px, y + 70, 14, "pname"))
            i += len(ps)
        top = y + bandh
        y = top + 16
        body, frames, stack = [], [], []
        for it in self.items:
            k = it[0]
            if k == "open":
                stack.append({"kind": it[1], "label": it[2], "y": y, "elses": []})
                y += 26
            elif k == "else":
                stack[-1]["elses"].append((y + 2, it[1]))
                y += 24
            elif k == "close":
                f = stack.pop()
                f["y2"] = y + 4
                f["depth"] = len(stack)
                frames.append(f)
                y += 12
            elif k == "note":
                tw = text_w(it[1], 6.0) + 28
                body.append(f'<rect x="{W / 2 - tw / 2:.1f}" y="{y + 2}" width="{tw:.1f}" height="24" rx="6" '
                            f'class="note"/><text x="{W / 2:.1f}" y="{y + 18}" class="notetxt" '
                            f'text-anchor="middle">{escape(it[1])}</text>')
                y += 32
            else:
                _, a, b, text, reply, num = it
                body.append(self._step(cx[a], cx[b], y + self.ROW / 2, text, reply, num, color_of[a], cw))
                y += self.ROW
        bottom = y + 10
        for f in sorted(frames, key=lambda f: f["depth"]):
            d = f["depth"] * 6
            fx, fw = x0 + d, (x1 - x0) - 2 * d
            lab = f'{f["kind"]} · {f["label"]}'
            tw = text_w(lab, 6.7) + 20
            out.append(f'<rect x="{fx:.1f}" y="{f["y"]:.1f}" width="{fw:.1f}" height="{f["y2"] - f["y"]:.1f}" '
                       f'rx="8" class="frame"/>'
                       f'<path d="M{fx:.1f} {f["y"] + 8:.1f}a8 8 0 0 1 8 -8H{fx + tw:.1f}v20H{fx:.1f}z" class="ftab"/>'
                       f'<text x="{fx + 8:.1f}" y="{f["y"] + 14:.1f}" class="ftabtxt">{escape(lab)}</text>')
            for ey, el in f["elses"]:
                out.append(f'<line x1="{fx:.1f}" y1="{ey:.1f}" x2="{fx + fw:.1f}" y2="{ey:.1f}" class="felse"/>'
                           f'<text x="{fx + 10:.1f}" y="{ey + 15:.1f}" class="felsetxt">else · {escape(el)}</text>')
        for p in cols:
            out.append(f'<line x1="{cx[p[0]]:.1f}" y1="{top}" x2="{cx[p[0]]:.1f}" y2="{bottom}" class="life"/>')
        out.extend(body)
        h = bottom + PAD
        return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {h:.0f}" width="{W}" '
                f'height="{h:.0f}" role="img" aria-labelledby="t"><title id="t">{escape(self.title)}</title>'
                f'<style>{STYLE}{SEQ_CSS}</style><rect width="{W}" height="{h:.0f}" class="bg"/>'
                + "".join(out) + "</svg>")

    def _step(self, ax, bx, y, text, reply, num, c, cw):
        out = []
        tw = text_w(text)
        if ax == bx:  # a step inside one lane
            w = tw + 40
            x = ax - 12
            if x + w > W - PAD - 30:
                x = max(PAD + 30, W - PAD - 30 - w)
            out.append(f'<rect x="{x:.1f}" y="{y - 11:.1f}" width="{w:.1f}" height="22" rx="11" '
                       f'class="bar f-{c} s-{c}"/>')
            out.append(self._num(x + 11, y, num, c))
            out.append(f'<text x="{x + 26:.1f}" y="{y + 4:.1f}" class="stxt">{escape(text)}</text>')
            return "".join(out)
        left, right = min(ax, bx), max(ax, bx)
        cls = f"bar reply s-{c}" if reply else f"bar f-{c} s-{c}"
        out.append(f'<rect x="{left:.1f}" y="{y - 11:.1f}" width="{right - left:.1f}" height="22" rx="11" '
                   f'class="{cls}"/>')
        # callee end: a solid bar end
        out.append(f'<rect x="{bx - 2.5:.1f}" y="{y - 14:.1f}" width="5" height="28" rx="2.5" class="t-{c}"/>')
        out.append(self._num(ax, y, num, c))
        inner = right - left - 40
        if tw <= inner:
            tx = left + 22 if ax < bx else left + 18
            out.append(f'<text x="{tx:.1f}" y="{y + 4:.1f}" class="stxt">{escape(text)}</text>')
        elif W - PAD - right - 26 >= tw:
            out.append(f'<text x="{right + (24 if ax == right else 12):.1f}" y="{y + 4:.1f}" class="stxt">{escape(text)}</text>')
        elif left - PAD - 26 >= tw:
            out.append(f'<text x="{left - (24 if ax == left else 12):.1f}" y="{y + 4:.1f}" class="stxt" text-anchor="end">'
                       f'{escape(text)}</text>')
        else:
            tx = left + 22
            out.append(f'<text x="{tx:.1f}" y="{y + 4:.1f}" class="stxt" style="paint-order:stroke;'
                       f'stroke:var(--bg);stroke-width:4px">{escape(text)}</text>')
        return "".join(out)

    def _num(self, x, y, num, c):
        return (f'<circle cx="{x:.1f}" cy="{y:.1f}" r="10" class="t-{c}"/>'
                f'<text x="{x:.1f}" y="{y + 4:.1f}" class="badgetxt" style="fill:var(--bg)">{num}</text>')


BOARD_CSS = """
.lane{fill:var(--paper);stroke:var(--rule);stroke-width:1.3}
.lanelbl{font-size:12px;font-weight:700}
.lanesub{font-size:11px;fill:var(--muted)}
.card{stroke-width:1.5}
.ctxt{font-size:12px}
.ckind{font-size:9.5px;font-weight:700;letter-spacing:.06em}
.track{stroke:var(--rule);stroke-width:1.4;stroke-dasharray:2 5}
.colhdr{font-size:11px;font-weight:700;letter-spacing:.05em;fill:var(--muted);text-anchor:middle}
"""


class Board:
    """Swimlanes as rows, numbered cards placed left to right in time order.

    No arrows: reading order is the number and the column. A card spans one
    column unless given span.
    """

    LANE_LABEL = 130
    CARD_H = 64

    def __init__(self, title, subtitle="", columns=None, col_headers=None):
        self.title, self.subtitle = title, subtitle
        self.lanes, self.cards, self.columns, self.col_headers = [], [], columns, col_headers or []
        self.n = 0

    def lane(self, lid, icon_name, name, color="n", sub=""):
        self.lanes.append((lid, icon_name, name, color, sub))

    def card(self, lane, col, text, color=None, kind="", span=1, number=True):
        num = None
        if number:
            self.n += 1
            num = self.n
        self.cards.append(dict(lane=lane, col=col, text=text, color=color, kind=kind, span=span, num=num))

    def render(self):
        ncols = self.columns or (max(c["col"] + c["span"] for c in self.cards))
        x0 = PAD + self.LANE_LABEL
        x1 = W - PAD - 8
        cw = (x1 - x0) / ncols
        for k in self.cards:
            w = cw * k["span"] - 10
            if k["kind"]:
                n = len(wrap(k["text"], w - 16, 6.1)) + 1
            else:
                first = wrap(k["text"], w - (36 if k["num"] else 16), 6.1)
                n = 1 + len(wrap(" ".join(first[1:]), w - 16, 6.1)) if len(first) > 1 else 1
            k["h"] = 18 + n * 14 + 4
        out, y = [], PAD
        out.append(f'<text x="{PAD}" y="{y + 20}" class="title">{escape(self.title)}</text>')
        y += 30
        if self.subtitle:
            out.append(f'<text x="{PAD}" y="{y + 12}" class="sub">{escape(self.subtitle)}</text>')
            y += 22
        y += 12
        if self.col_headers:
            for i, h in enumerate(self.col_headers):
                span = 1
                if isinstance(h, tuple):
                    h, span = h
                for j, ln in enumerate(wrap(h.upper(), cw * span - 6, 6.8)[:2]):
                    out.append(f'<text x="{x0 + cw * (i + span / 2):.1f}" y="{y + 10 + j * 13}" '
                               f'class="colhdr">{escape(ln)}</text>')
            y += 34
        lane_y = {}
        color_of = {}
        for lid, ic, name, c, sub in self.lanes:
            cards = [k for k in self.cards if k["lane"] == lid]
            # cards in the same column of one lane stack
            depth = {}
            for k in cards:
                k["row"] = depth.get(k["col"], 0)
                for cc in range(k["col"], k["col"] + k["span"]):
                    depth[cc] = max(depth.get(cc, 0), k["row"] + 1)
            rows = max([1] + list(depth.values()))
            # each row of a lane is as tall as its tallest card
            rh = [max([k["h"] for k in cards if k["row"] == r] or [40]) for r in range(rows)]
            for k in cards:
                k["y"] = 12 + sum(rh[:k["row"]]) + 8 * k["row"]
                k["h"] = rh[k["row"]]
            nl = len(wrap(name, self.LANE_LABEL - 30, 6.9)[:3])
            sl = len(wrap(sub, self.LANE_LABEL - 30, 5.8)[:3]) if sub else 0
            lh = max(16 + sum(rh) + 8 * rows + 8, 50 + 15 * nl + 13 * sl)
            lane_y[lid] = (y, lh)
            color_of[lid] = c
            out.append(f'<rect x="{PAD}" y="{y}" width="{W - 2 * PAD}" height="{lh}" rx="12" class="lane"/>')
            out.append(icon(ic, PAD + 14, y + 14, 24, c))
            for j, ln in enumerate(wrap(name, self.LANE_LABEL - 30, 6.9)[:3]):
                out.append(f'<text x="{PAD + 14}" y="{y + 58 + j * 15}" class="lanelbl">{escape(ln)}</text>')
            if sub:
                for j, ln in enumerate(wrap(sub, self.LANE_LABEL - 30, 5.8)[:3]):
                    out.append(f'<text x="{PAD + 14}" y="{y + 58 + 15 * len(wrap(name, self.LANE_LABEL - 30, 6.9)[:3]) + j * 13}" '
                               f'class="lanesub">{escape(ln)}</text>')
            y += lh + 8
        bottom = y
        for i in range(ncols + 1):
            if 0 < i < ncols:
                xx = x0 + cw * i
                out.append(f'<line x1="{xx:.1f}" y1="{PAD + 40}" x2="{xx:.1f}" y2="{bottom - 8}" class="track"/>')
        for k in self.cards:
            ly, _ = lane_y[k["lane"]]
            c = k["color"] or color_of[k["lane"]]
            cx = x0 + cw * k["col"] + 5
            w = cw * k["span"] - 10
            cy = ly + k["y"]
            out.append(f'<rect x="{cx:.1f}" y="{cy:.1f}" width="{w:.1f}" height="{k["h"]}" rx="8" '
                       f'class="card f-{c} s-{c}"/>')
            tx = cx + 8
            ty = cy + 16
            if k["num"] is not None:
                out.append(f'<circle cx="{cx + 14:.1f}" cy="{cy + 14:.1f}" r="9" class="t-{c}"/>'
                           f'<text x="{cx + 14:.1f}" y="{cy + 18:.1f}" class="badgetxt" '
                           f'style="fill:var(--bg)">{k["num"]}</text>')
                tx = cx + 28
            if k["kind"]:
                out.append(f'<text x="{tx:.1f}" y="{ty + 2:.1f}" class="ckind t-{c}">{escape(k["kind"].upper())}</text>')
                ty += 16
                lines = wrap(k["text"], w - 16, 6.1)
                out.append(tspans(lines, cx + 8, ty + 6, 14, "ctxt", "start"))
            else:
                first = wrap(k["text"], w - (36 if k["num"] else 16), 6.1)
                rest = " ".join(first[1:])
                out.append(f'<text x="{tx:.1f}" y="{ty + 3:.1f}" class="ctxt">{escape(first[0])}</text>')
                if rest:
                    out.append(tspans(wrap(rest, w - 16, 6.1), cx + 8, ty + 21, 14, "ctxt", "start"))
        h = bottom + PAD - 8
        return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {h:.0f}" width="{W}" '
                f'height="{h:.0f}" role="img" aria-labelledby="t"><title id="t">{escape(self.title)}</title>'
                f'<style>{STYLE}{BOARD_CSS}</style><rect width="{W}" height="{h:.0f}" class="bg"/>'
                + "".join(out) + "</svg>")


TABLE_CSS = """
.tbl{fill:var(--card);stroke-width:1.6}
.thead{font-size:13.5px;font-weight:700}
.tnote{font-size:11px;fill:var(--muted)}
.col{font-size:12px}
.ctype{font-size:11px;fill:var(--muted)}
.pk{font-weight:700}
.fk{font-size:10.5px;font-weight:700}
.rowline{stroke:var(--rule);stroke-width:1}
"""


class Tables:
    """Entity cards for an ERD, without relationship lines.

    A foreign key shows the table it points at as a coloured tag, in that
    table's colour, so the relationship reads off the row.
    """

    def __init__(self, title, subtitle="", ncols=3):
        self.title, self.subtitle, self.ncols = title, subtitle, ncols
        self.tables, self.groups = [], []

    def table(self, name, color, columns, note="", col=None):
        """columns: (name, type, flag) with flag '' | 'PK' | 'UK' | '→ table'."""
        self.tables.append(dict(name=name, color=color, columns=columns, note=note, col=col))

    def render(self):
        x0, x1 = PAD, W - PAD
        gap = 18
        cw = (x1 - x0 - gap * (self.ncols - 1)) / self.ncols
        colors = {t["name"]: t["color"] for t in self.tables}
        heights = [PAD + 64 + (22 if self.subtitle else 0)] * self.ncols
        out = [f'<text x="{PAD}" y="{PAD + 20}" class="title">{escape(self.title)}</text>']
        if self.subtitle:
            out.append(f'<text x="{PAD}" y="{PAD + 42}" class="sub">{escape(self.subtitle)}</text>')
        for t in self.tables:
            ci = t["col"] if t["col"] is not None else heights.index(min(heights))
            x, y = x0 + ci * (cw + gap), heights[ci]
            c = t["color"]
            note_lines = wrap(t["note"], cw - 20, 5.9) if t["note"] else []
            h = 36 + len(note_lines) * 13 + len(t["columns"]) * 21 + 8
            out.append(f'<rect x="{x:.1f}" y="{y:.1f}" width="{cw:.1f}" height="{h}" rx="10" class="tbl s-{c}"/>')
            out.append(f'<path d="M{x:.1f} {y + 30:.1f}V{y + 10:.1f}a10 10 0 0 1 10 -10H{x + cw - 10:.1f}'
                       f'a10 10 0 0 1 10 10V{y + 30:.1f}z" class="f-{c}"/>')
            out.append(icon("database", x + 10, y + 7, 17, c))
            out.append(f'<text x="{x + 34:.1f}" y="{y + 20:.1f}" class="thead">{escape(t["name"])}</text>')
            yy = y + 30
            if note_lines:
                out.append(tspans(note_lines, x + 10, yy + 15, 13, "tnote", "start"))
                yy += len(note_lines) * 13 + 4
            for cname, ctype, flag in t["columns"]:
                yy += 21
                cls = "col pk" if flag == "PK" else "col"
                lx = x + 10
                if flag in ("PK", "UK"):
                    out.append(icon("key", x + 8, yy - 12, 14, c))
                    lx = x + 26
                out.append(f'<text x="{lx:.1f}" y="{yy:.1f}" class="{cls}">{escape(cname)}</text>')
                if flag.startswith("→"):
                    ref = flag[1:].strip()
                    rc = colors.get(ref, "n")
                    tw = text_w(ref, 7.0) + 24
                    out.append(f'<rect x="{x + cw - tw - 8:.1f}" y="{yy - 13:.1f}" width="{tw:.1f}" height="17" '
                               f'rx="8.5" class="f-{rc} s-{rc}" stroke-width="1"/>'
                               f'<text x="{x + cw - 8 - tw / 2:.1f}" y="{yy - 1:.1f}" class="fk t-{rc}" '
                               f'text-anchor="middle">→ {escape(ref)}</text>')
                else:
                    tag = ctype + (f" · {flag}" if flag and flag != "PK" else "")
                    out.append(f'<text x="{x + cw - 10:.1f}" y="{yy:.1f}" class="ctype" '
                               f'text-anchor="end">{escape(tag)}</text>')
            heights[ci] = y + h + gap
        h = max(heights) + PAD - gap
        return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {h:.0f}" width="{W}" '
                f'height="{h:.0f}" role="img" aria-labelledby="t"><title id="t">{escape(self.title)}</title>'
                f'<style>{STYLE}{TABLE_CSS}</style><rect width="{W}" height="{h:.0f}" class="bg"/>'
                + "".join(out) + "</svg>")
