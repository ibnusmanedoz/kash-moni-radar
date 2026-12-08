"""Kotlin sanity scan: bracket balance + quote balance + composable-context checks.

1. Bracket/quote balance — catches the class of damage edit_file did to DecideScreen.kt:229 (a lost
   opening quote in a concatenated string).
2. Composable tokens in non-composable lambdas — catches the CI failure v1.10.1 hit: a theme colour
   (`Hairline`, `TextMid`, ...) read inside `Modifier.drawBehind { }`. Those are @Composable
   properties, and draw/Canvas lambdas are plain lambdas, so the Kotlin compiler rejects them with
   "@Composable invocations can only happen from the context of a @Composable function" — in CI, only
   after an 8-minute round trip. Hoist the colour into a val before the lambda instead.

Not a compiler — just a cheap guard before pushing app code that can't be compiled on this phone.
"""
import glob, re, sys

# @Composable @ReadOnlyComposable colour/text tokens from app/ui/theme/Theme.kt, plus the composable
# helpers that stand in for them. Reading one inside a plain (non-inline) lambda is a compile error.
COMPOSABLE_TOKENS = [
    "Hairline", "Subtle", "TextMid", "OkGreen", "DangerRed", "WarnAmber", "SignalTeal",
    "RadarGold", "AccentTeal", "MonoNumber", "LocalRadarColors", "MaterialTheme",
    "LocalContext", "LocalContentColor", "stringResource", "colorResource", "dimensionResource",
]
# Lambdas the compiler does NOT inline, so composable context is lost inside them.
PLAIN_LAMBDAS = [
    r"\.drawBehind\s*\{", r"\.drawWithContent\s*\{", r"\.drawWithCache\s*\{",
    r"\bCanvas\s*\(", r"\bonDraw\s*=", r"\.onDrawBehind\s*\{",
]

def composable_context_problems(path, src):
    lines = src.split("\n")
    # strip line comments and string bodies so tokens in text do not count
    clean = []
    for ln in lines:
        ln = re.sub(r"//.*$", "", ln)
        ln = re.sub(r'"[^"]*"', '""', ln)
        clean.append(ln)
    problems = []
    for i, ln in enumerate(clean):
        if not any(re.search(rx, ln) for rx in PLAIN_LAMBDAS):
            continue
        # walk forward, tracking brace depth from the opening '{' of this lambda
        depth = ln.count("{") - ln.count("}")
        j = i
        while j < len(clean) and depth > 0:
            if j > i:
                depth += clean[j].count("{") - clean[j].count("}")
            for tok in COMPOSABLE_TOKENS:
                if re.search(r"\b%s\b" % tok, clean[j]):
                    problems.append(
                        "(line %d) composable %s read inside a non-composable draw lambda opened on "
                        "line %d - hoist it into a val" % (j + 1, tok, i + 1))
            j += 1
    return problems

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
    if p.endswith(".kt") and "/ui/" in p:
        try:
            probs = probs + composable_context_problems(p, open(p, encoding="utf-8").read())
        except Exception as e:                      # never let the guard itself break the gate
            print("SUSPECT %s scan error: %s" % (p, e))
    if probs:
        bad += 1
        for pr in probs:
            print("SUSPECT %s %s" % (p, pr))
print("scanned %d Kotlin files, %d suspect" % (len(files), bad))
sys.exit(1 if bad else 0)
