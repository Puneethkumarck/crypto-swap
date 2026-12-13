"""Sends one HTTP request and records it with its answer, as evidence for a test case.

    python3 -I local/capture.py <case-id> <METHOD> <url> [json-body] [-H 'Name: value' ...]

Appends one JSON object a line to local/.run/evidence/<case-id>.jsonl, holding the request (method,
URL, headers, body) and the response (status, headers, body), and prints the response body. An
Authorization header and an actionSecret field are recorded as "<redacted>". Standard library only.
"""

import json
import os
import sys
import time
import urllib.error
import urllib.request

EVIDENCE = os.path.join(os.path.dirname(os.path.abspath(__file__)), ".run", "evidence")
REDACTED = {"authorization", "x-api-key", "x-mbx-apikey"}
SECRET_FIELDS = {"actionSecret"}


def parse(text):
    try:
        return json.loads(text)
    except ValueError:
        return text


def redact(value):
    if isinstance(value, dict):
        return {key: "<redacted>" if key in SECRET_FIELDS else redact(item) for key, item in value.items()}
    if isinstance(value, list):
        return [redact(item) for item in value]
    return value


def main(argv):
    if len(argv) < 4:
        print(__doc__, file=sys.stderr)
        return 2
    case, method, url = argv[1], argv[2].upper(), argv[3]
    rest = argv[4:]
    body = None
    if rest and not rest[0].startswith("-H"):
        body = rest.pop(0)
    headers = {"Accept": "application/json"}
    while rest:
        flag = rest.pop(0)
        value = flag[2:].strip() if flag != "-H" else rest.pop(0)
        name, _, content = value.partition(":")
        headers[name.strip()] = content.strip()
    data = None
    if body is not None:
        data = body.encode()
        headers.setdefault("Content-Type", "application/json")
    request = urllib.request.Request(url, data=data, method=method, headers=headers)
    started = time.time()
    try:
        with urllib.request.urlopen(request, timeout=60) as answer:
            status, answer_headers, text = answer.status, dict(answer.headers), answer.read().decode()
    except urllib.error.HTTPError as refusal:
        status, answer_headers, text = refusal.code, dict(refusal.headers), refusal.read().decode()
    record = {
        "case": case,
        "at": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime(started)),
        "millis": int((time.time() - started) * 1000),
        "request": {
            "method": method,
            "url": url,
            "headers": {key: "<redacted>" if key.lower() in REDACTED else value for key, value in headers.items()},
            "body": redact(parse(body)) if body is not None else None,
        },
        "response": {"status": status, "headers": answer_headers, "body": parse(text)},
    }
    os.makedirs(EVIDENCE, exist_ok=True)
    with open(os.path.join(EVIDENCE, case + ".jsonl"), "a", encoding="utf-8") as out:
        out.write(json.dumps(record) + "\n")
    print(status, text)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
