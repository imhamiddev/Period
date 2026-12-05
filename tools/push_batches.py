#!/usr/bin/env python3
"""Pushes a big folder of models to a GitHub repo in batches (GitHub refuses pushes that are too big and files over 100 MB).

    1. create an empty (private) repo on GitHub, e.g. period-models
    2. python tools/push_batches.py polyhaven_models https://github.com/<you>/period-models.git
       (git asks for your GitHub login / token the first time)

Every model folder is one unit; a batch is about 700 MB.  Run it again after an interruption: pushed folders are skipped.
"""
import pathlib, subprocess, sys

BATCH = 700 * 1024 * 1024
root = pathlib.Path(sys.argv[1]).resolve()
remote = sys.argv[2]


def git(*a, check=True):
    return subprocess.run(["git", "-C", str(root), *a], check=check, capture_output=True, text=True)


def size(p):
    return sum(f.stat().st_size for f in p.rglob("*") if f.is_file())


if not (root / ".git").exists():
    git("init", "-b", "main")
    git("remote", "add", "origin", remote)
big = [f for f in root.rglob("*") if f.is_file() and f.stat().st_size > 95 * 1024 * 1024]
if big:
    print("these files are over GitHub's 100 MB limit, use a smaller --res for them:", *big, sep="\n  "); sys.exit(1)
done = set(git("ls-files", "-z").stdout.split("\0"))
dirs = sorted(d for d in root.iterdir() if d.is_dir() and d.name != ".git")
batch, acc, n = [], 0, 0
def flush():
    global batch, acc, n
    if not batch: return
    n += 1
    for d in batch: git("add", d.name)
    git("add", "index.json", check=False)
    git("commit", "-m", f"models batch {n}", check=False)
    r = git("push", "-u", "origin", "main", check=False)
    print(f"batch {n}: {len(batch)} models, {acc // 2**20} MB ->", "ok" if r.returncode == 0 else r.stderr[-300:], flush=True)
    if r.returncode != 0: sys.exit(1)
    batch, acc = [], 0
for d in dirs:
    if any(f.startswith(d.name + "/") for f in done): continue
    s = size(d)
    if acc + s > BATCH: flush()
    batch.append(d); acc += s
flush()
print("done")
