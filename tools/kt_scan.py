"""Kotlin sanity scan: bracket balance + quote balance per file, ignoring comments and strings.

Catches the class of damage edit_file did to DecideScreen.kt:229 (a lost opening quote in a
concatenated string). Not a compiler — just a cheap guard before pushing app code that can't be
compiled on this phone.
"""
import glob, sys

def scan(path):
    src = open(path, encoding="utf-8").read()
    i, n = 0, len(src)
    depth = {"(": 0, "[": 0, "{": 0}
    open_q = 0            # unclosed normal string at EOF
    line = 1
    problems = []
    while i < n:
        c = src[i]
        if c == "\n":
            line += 1
            i += 1
            continue
        if c == "/" and i + 1 < n and src[i + 1] == "/":
            while i < n and src[i] != "\n":
                i += 1
            continue
        if c == "/" and i + 1 < n and src[i + 1] == "*":
            i += 2
            while i + 1 < n and not (src[i] == "*" and src[i + 1] == "/"):
                if src[i] == "\n":
                    line += 1
                i += 1
            i += 2
            continue
        if c == '"':
            if src.startswith('"""', i):
                j = src.find('"""', i + 3)
                if j < 0:
                    problems.append("(line %d) unterminated raw string" % line)
                    break
                line += src.count("\n", i, j)
                i = j + 3
                continue
            j = i + 1
            while j < n:
                if src[j] == "\\":
                    j += 2
                    continue
                if src[j] == '"':
                    break
                if src[j] == "\n":
                    problems.append("(line %d) quote left open (string continues over a newline)" % line)
                    break
                j += 1
            if j >= n or (j < n and src[j] != '"'):
                open_q += 1
                break
            i = j + 1
            continue
        if c == "`":                      # backtick-quoted name: `strategy's own timeframes`
            j = src.find("`", i + 1)
            if j < 0:
                problems.append("(line %d) unterminated backtick name" % line)
                break
            line += src.count("\n", i, j)
            i = j + 1
            continue
        if c == "'":                      # char literal or (rarely) malformed apostrophe
            j = i + 1
            while j < n and src[j] != "'":
                j += 2 if src[j] == "\\" else 1
            if j >= n or src[j] != "'":
                problems.append("(line %d) unbalanced apostrophe/char literal" % line)
                break
            i = j + 1
            continue
        if c in "([{":
            depth[c] += 1
        elif c in ")]}":
            op = {")": "(", "]": "[", "}": "{"}[c]
            depth[op] -= 1
        i += 1
    if open_q:
        problems.append("unclosed string")
    for k, v in depth.items():
        if v != 0:
            problems.append("%s unbalanced by %d" % (k, v))
    return problems

files = sorted(p for p in glob.glob("**/*.kt", recursive=True)
               if "/build/" not in p and "/.git/" not in p and "build/" not in p)
bad = 0
for p in files:
    probs = scan(p)
    if probs:
        bad += 1
        for pr in probs:
            print("SUSPECT %s %s" % (p, pr))
print("scanned %d Kotlin files, %d suspect" % (len(files), bad))
sys.exit(1 if bad else 0)
