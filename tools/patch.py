import sys, io, re

def patch(path, old, new, count=1):
    with io.open(path, encoding="utf-8") as fh:
        src = fh.read()
    n = src.count(old)
    if n != count:
        print("FAIL %s: found %d occurrences (wanted %d)" % (path, n, count))
        sys.exit(1)
    src = src.replace(old, new, count)
    with io.open(path, "w", encoding="utf-8") as fh:
        fh.write(src)
    print("OK %s: %d char(s) -> %d char(s)" % (path, len(old), len(new)))
