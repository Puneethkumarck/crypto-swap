#!/usr/bin/env python3
"""Attach a pull request's Assessment (Markdown + PNG) and Code Tour (HTML) as PR artifacts.

usage: publish.py <owner/repo> <pr-number> <dir> [--expect-head <sha>]   (needs an authenticated gh)

<dir> holds assessment-<n>.md, lines-<n>.png and, when there is one, pr-<n>.html from
assessment.py and render.py; without pr-<n>.html only the Assessment is published.
With --expect-head, nothing is published if the PR's head is no longer that commit
(the pr-assessment workflow passes the commit it ran for, so a later push wins).
Each artifact is tied to the PR's head commit. Publishing again under the same name saves
a new version of that artifact, which GitHub keeps in its history.
"""
import json, os, subprocess, sys, urllib.parse

repo, n, d = sys.argv[1], sys.argv[2], sys.argv[3]
expect = sys.argv[sys.argv.index("--expect-head") + 1] if "--expect-head" in sys.argv else None

def gh(*a, input=None):
    return subprocess.run(["gh", *a], check=True, capture_output=True, text=True, input=input).stdout

pull = json.loads(gh("api", f"repos/{repo}/pulls/{n}"))
head, repo_id = pull["head"]["sha"], pull["base"]["repo"]["id"]
if expect and head != expect:
    print(f"PR #{n} head is {head[:7]}, not {expect[:7]}: a newer push will publish instead.")
    sys.exit(0)

def upload(path, ctype):
    """Send the bytes to GitHub's upload host. In Actions, reserve an upload grant on the PR first
    (as gh-pr-artifact does): that is how an Actions token may upload; a user token needs none."""
    name, size = os.path.basename(path), os.path.getsize(path)
    q = {"name": name, "content_type": ctype, "repository_id": repo_id}
    if os.environ.get("GITHUB_ACTIONS") == "true":
        grant = json.loads(gh("api", "--method", "POST", f"repositories/{repo_id}/pulls/{n}/artifacts/attachment-uploads",
                              "-f", f"name={name}", "-F", f"size={size}", "-f", f"content_type={ctype}"))
        q["upload_token"] = grant["upload_token"]
    q = urllib.parse.urlencode(q)
    token = gh("auth", "token").strip()
    out = subprocess.run(["curl", "-sS", "--fail-with-body", "-X", "POST", "-H", "@-",
                          "-H", "Content-Type: application/octet-stream", "-H", "Accept: application/vnd.github+json",
                          "--data-binary", f"@{path}", f"https://uploads.github.com/user-attachments/assets?{q}"],
                         input=f"Authorization: Bearer {token}\n", capture_output=True, text=True, check=True).stdout
    return json.loads(out)["url"]

def put(name, typ, body_path):
    r = json.loads(gh("api", "--method", "PUT", f"repos/{repo}/pulls/{n}/artifacts/{urllib.parse.quote(name)}",
                      "-f", f"type={typ}", "-f", f"commit_oid={head}", "-F", f"body=@{body_path}"))
    print(f"{name}: {typ}, artifact #{r.get('number')}, commit {head[:7]}")

md_path, png = f"{d}/assessment-{n}.md", f"{d}/lines-{n}.png"
md = open(md_path).read()
try:
    url = upload(png, "image/png")
    print(f"uploaded {os.path.basename(png)} -> {url}")
    md = md.replace(f"./lines-{n}.png", url)
except subprocess.CalledProcessError as e:
    # The grant answers 404 when the token cannot write the repository's contents, which the
    # pr-assessment workflow does not ask for. The Size line already gives the lines per area.
    print(f"::warning::chart not attached ({(e.stderr or '').strip()[:200]}); publishing without it")
    md = "\n".join(l for l in md.split("\n") if f"(./lines-{n}.png)" not in l)
final = f"{d}/assessment-{n}.published.md"
open(final, "w").write(md)
put("Assessment", "generic", final)
if os.path.exists(f"{d}/pr-{n}.html"):
    put("Code Tour", "embedded_html", f"{d}/pr-{n}.html")
