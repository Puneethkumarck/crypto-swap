#!/usr/bin/env python3
"""Render a GitHub pull request as a walkthrough page with the diff annotated inline.

usage: render.py <pr-number> <notes.json> <out.html>   (run inside the repo; needs gh)

notes.json: {"lede": str, "points": [str], "picture": html-str (optional),
             "notes": {"path": [{"match": "text on a diff line", "text": str}]}}
Each note is placed after the first diff line of that file containing "match".
"""
import html, json, re, subprocess, sys

n, notes_path, out = sys.argv[1], sys.argv[2], sys.argv[3]
gh = lambda *a: subprocess.run(["gh", *a], check=True, capture_output=True, text=True).stdout
pr = json.loads(gh("pr", "view", n, "--json", "number,title,url,mergedAt,additions,deletions,files,headRefName,baseRefName"))
diff = gh("pr", "diff", n)
notes = json.load(open(notes_path))
e = html.escape
# Recorded or generated files: listed with their size, diff not shown.
FOLD = re.compile(notes.get("fold", r"src/test/resources/.*\.json$|/openapi/|\.lock$|lockfile"))

# split diff into files
files, cur = [], None
for line in diff.splitlines():
    if line.startswith("diff --git "):
        cur = {"path": line.split(" b/", 1)[1], "lines": []}
        files.append(cur)
    elif cur is not None and not line.startswith(("index ", "--- ", "+++ ", "new file mode", "deleted file mode")):
        cur["lines"].append(line)

stats = {f["path"]: (f["additions"], f["deletions"]) for f in pr["files"]}
biggest = max(a + d for a, d in stats.values()) or 1
used = 0

def render_file(f):
    global used
    if FOLD.search(f["path"]) and f["path"] not in notes.get("notes", {}):
        return ""
    pending = list(notes.get("notes", {}).get(f["path"], []))
    rows = []
    old = new = 0
    for ln in f["lines"]:
        if ln.startswith("@@"):
            try:
                o, nn = ln.split(" ")[1:3]
                old, new = int(o[1:].split(",")[0]), int(nn[1:].split(",")[0])
            except Exception:
                pass
            rows.append(f'<tr class="h"><td></td><td></td><td>{e(ln)}</td></tr>')
            continue
        k = ln[:1]
        cls = {"+": "a", "-": "d"}.get(k, "c")
        lo = "" if k == "+" else old
        ln_new = "" if k == "-" else new
        if k != "+": old += 1
        if k != "-": new += 1
        rows.append(f'<tr class="{cls}"><td>{lo}</td><td>{ln_new}</td><td>{e(ln) or " "}</td></tr>')
        for p in list(pending):
            if p["match"] in ln:
                rows.append(f'<tr class="n"><td colspan="3"><div>{e(p["text"])}</div></td></tr>')
                pending.remove(p); used += 1
    for p in pending:  # unmatched notes go at the end of the file, never lost
        rows.append(f'<tr class="n"><td colspan="3"><div>{e(p["text"])}</div></td></tr>'); used += 1
    a, d = stats.get(f["path"], (0, 0))
    fid = "f-" + "".join(c if c.isalnum() else "-" for c in f["path"]).strip("-").lower()
    return (f'<section class="file" id="{fid}"><h3><code>{e(f["path"])}</code> <span class="pl">+{a}</span> <span class="mi">−{d}</span></h3>'
            f'<div class="scroll"><table class="diff"><tbody>{"".join(rows)}</tbody></table></div></section>')

bars = "".join(
    f'<li><a href="#f-{"".join(c if c.isalnum() else "-" for c in p).strip("-").lower()}"><code>{e(p)}</code></a>'
    f'<span class="bar"><i class="pa" style="width:{a/biggest*100:.1f}%"></i><i class="ma" style="width:{d/biggest*100:.1f}%"></i></span>'
    f'<span class="ct"><span class="pl">+{a}</span> <span class="mi">−{d}</span></span></li>'
    for p, (a, d) in stats.items())
body_files = "".join(render_file(f) for f in files)
folded = [p for p in stats if FOLD.search(p) and p not in notes.get("notes", {})]
if folded:
    fl = sum(sum(stats[p]) for p in folded)
    body_files += (f'<section class="file"><h3>{len(folded)} recorded or generated files, {fl:,} lines, not shown</h3>'
                   '<ul class="pts">' + "".join(f'<li><code>{e(p)}</code> <span class="pl">+{stats[p][0]:,}</span> <span class="mi">−{stats[p][1]:,}</span></li>' for p in folded) + '</ul></section>')
points = "".join(f"<li>{e(p)}</li>" for p in notes.get("points", []))
merged = (pr["mergedAt"] or "")[:10]
title = f'PR #{pr["number"]} walkthrough'

page = f"""<!DOCTYPE html><html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>{e(title)}</title>
<meta name="claude:search" content="A walkthrough of one merged GitHub pull request: what it changes and why, a bar per changed file sized by lines added and removed, and the full diff with notes placed inline beside the lines they explain. Reads like an annotated code review page.">
<link rel="preconnect" href="https://fonts.googleapis.com"><link href="https://fonts.googleapis.com/css2?family=Hanken+Grotesk:wght@300;400;600&family=JetBrains+Mono:wght@400&display=swap" rel="stylesheet">
<style>
:root{{color-scheme:dark;--bg:#0a2540;--ink:#fff;--sky:#8fd3ff;--pink:#ff5c8a;--soft:#c9d8e6;--panel:#0d2e4f;--line:#1d4468;--add:#0f3d3a;--del:#4a1830}}
*{{box-sizing:border-box;min-width:0}}
body{{margin:0;background:var(--bg);color:var(--ink);font:16px/1.55 "Hanken Grotesk",system-ui,sans-serif;overflow-x:clip}}
.band{{padding-block:clamp(28px,4vw,64px);padding-inline:max(5vw,16px)}}.in{{max-width:1240px;margin:auto}}
header.band{{padding-bottom:24px}}
.meta{{color:var(--sky);margin:0 0 12px}}.meta a{{color:var(--sky)}}
h1{{font-weight:300;font-size:clamp(32px,5vw,52px);line-height:1.05;margin:0 0 20px;max-width:22ch}}
.lede{{font-size:18px;max-width:68ch;color:var(--soft);margin:0}}
.top{{display:grid;grid-template-columns:minmax(0,1.1fr) minmax(0,1fr);gap:clamp(20px,4vw,56px);margin-top:32px;align-items:start}}
@media(max-width:820px){{.top{{grid-template-columns:minmax(0,1fr)}}}}
h2{{font-weight:600;font-size:22px;margin:0 0 14px}}
ul.pts{{margin:0;padding-left:1.1em}}ul.pts li{{margin-bottom:8px;max-width:70ch}}
ul.files{{list-style:none;margin:0;padding:0}}ul.files li{{display:grid;grid-template-columns:minmax(0,1fr) auto;gap:4px 12px;padding:10px 0;border-top:1px solid var(--line)}}
ul.files a{{color:var(--ink);text-decoration:none;overflow-wrap:anywhere}}ul.files a:hover code{{color:var(--sky)}}
.bar{{grid-column:1/-1;display:flex;height:10px;background:#081d33;border-radius:2px;overflow:hidden}}.bar i{{display:block}}.pa{{background:var(--sky)}}.ma{{background:var(--pink)}}
.ct{{grid-row:1;grid-column:2;font-size:14px}}.pl{{color:var(--sky)}}.mi{{color:var(--pink)}}
.picture{{margin-top:28px}}
.tot{{font-size:clamp(40px,6vw,64px);font-weight:300;line-height:1;margin:0 0 18px}}
.file{{margin-bottom:40px}}.file h3{{font-size:17px;font-weight:600;margin:0 0 10px;overflow-wrap:anywhere}}
.scroll{{overflow-x:auto;background:var(--panel);border:1px solid var(--line);border-radius:6px}}
table.diff{{border-collapse:collapse;width:100%;font:13px/1.5 "JetBrains Mono",ui-monospace,monospace}}
.diff td{{padding:0 10px;white-space:pre;vertical-align:top}}.diff td:nth-child(-n+2){{color:#6f8aa5;text-align:right;user-select:none;width:1%}}
.diff tr.a{{background:var(--add)}}.diff tr.d{{background:var(--del)}}.diff tr.h td{{color:var(--sky);padding-block:6px;background:#0b2a48}}
.diff tr.n td{{white-space:normal;padding:8px 10px 10px}}
.diff tr.n div{{font:15px/1.5 "Hanken Grotesk",system-ui,sans-serif;color:var(--ink);background:#14385c;border-left:3px solid var(--pink);padding:10px 14px;border-radius:0 4px 4px 0;max-width:70ch}}
table.lv{{border-collapse:collapse;width:100%;font-size:15px}}.lv th,.lv td{{text-align:left;padding:8px 10px 8px 0;border-top:1px solid var(--line);vertical-align:top}}.lv th{{color:var(--sky);font-weight:600}}
.steps{{display:flex;flex-wrap:wrap;gap:8px;margin:0;padding:0;list-style:none}}.steps li{{background:#14385c;padding:8px 12px;border-radius:4px;font-size:15px}}.steps li.k{{background:var(--pink);color:#0a2540;font-weight:600}}
code{{font-family:"JetBrains Mono",ui-monospace,monospace;font-size:.92em;overflow-wrap:anywhere}}
footer{{color:#8aa3bb;font-size:14px}}
@media(max-width:600px){{table{{font-size:13px}}.stack thead{{display:none}}.stack tr{{display:grid;padding-block:10px}}.stack td{{display:flow-root;border:0;padding:3px 0;padding-inline-start:8em;text-align:start}}.stack td::before{{content:attr(data-l);float:inline-start;width:7.5em;margin-inline-start:-8em;white-space:normal}}.stack td:empty{{display:none}}}}
</style><script>new MutationObserver(()=>{{for(const c of document.querySelectorAll('.stack td:not([data-l])')){{let i=0,p=c;while(p=p.previousElementSibling)i+=p.colSpan;c.dataset.l=c.closest('table').rows[0].cells[i]?.textContent||''}}}}).observe(document,{{childList:true,subtree:true}})</script></head><body>
<header class="band"><div class="in">
<p class="meta">Pull request <a href="{e(pr['url'])}">#{pr['number']}</a> · merged {merged} · <code>{e(pr['headRefName'])}</code> → <code>{e(pr['baseRefName'])}</code></p>
<h1>{e(pr['title'])}</h1>
<p class="lede">{e(notes.get('lede',''))}</p>
<div class="top">
<div><h2>What changes</h2><ul class="pts">{points}</ul>{('<div class="picture">'+notes['picture']+'</div>') if notes.get('picture') else ''}</div>
<div><p class="tot"><span class="pl">+{pr['additions']}</span> <span class="mi">−{pr['deletions']}</span></p><h2>{len(stats)} files</h2><ul class="files">{bars}</ul></div>
</div></div></header>
<main class="band" style="padding-top:8px"><div class="in"><h2>The diff, annotated</h2>{body_files}</div></main>
<footer class="band"><div class="in">Made from <code>gh pr view {pr['number']}</code> and <code>gh pr diff {pr['number']}</code>; the notes are Claude's reading of the change. {used} notes.</div></footer>
</body></html>"""
open(out, "w").write(page)
print(f"wrote {out}: {len(files)} files, {used} notes")
