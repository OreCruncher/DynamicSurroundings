#!/usr/bin/env python3
"""Keeps track of the files that follow one in the 26.x line (DynamicSurroundingsFabric), and what changed there since.

A file that follows a 26.x file says so on a line of its own, one line for each 26.x file it follows:

    // 26.x source: common/src/main/java/org/orecruncher/dsurround/runtime/weather/Wind.java @ 4924dfd187

The path is the 26.x file's at that commit, and the commit is the version ours matches: changes there after it are
the ones not looked at yet. In Java the line goes just above `package`, in a shader just below the license line, in a
script at the top.

  port-status.py report [--ref REF]... [--diff] [--all] [FILE...]
        for each marker whose 26.x file's code is different on a ref than at the marker's commit (followed through
        renames; comments, license headers and imports aside), the commits since that changed its code;
        --diff prints the file's diff from the marker's commit to the ref, --all lists the markers with nothing new
        too. Refs default to main (released) and the newest local OreCruncher/26.* branch (in the works).
  port-status.py stamp FILE SOURCE [--at REF]
        writes FILE's marker for 26.x's SOURCE (a path in the 26.x repository, or a 26.x file name if it is the only
        one by that name): at the commit whose version of SOURCE is most like FILE; where none is much like it (an
        adaptation more than a port), at the version there was when FILE came over (the first commit with "the 26.x
        line" in it, else its first); or at REF (after a backport of everything up to it, `--at
        OreCruncher/26.3-5.3.0`). Stamping again replaces the marker for that source.
  port-status.py list
        every marker, with how alike the two files are at the marker's commit (1 is the same code once comments,
        imports, packages and a few name changes between the lines are set aside).
  port-status.py verify [--since DATE] [--below SHARE] [FILE...]
        what a marker claims: for each 26.x commit that changed its source's code up to the marker's commit (since
        our file came over, or DATE), the names that commit added (on its added lines, not on its removed ones) and
        how many of them our file has. A commit whose names are mostly missing (under SHARE, 0.5) may never have come
        over, though the marker says it did: a stamp takes the most alike version, which can be past work left out
        (26.3's culling of the drops to the view's edges, and its point lights in one pass, hid that way). Names that
        are only 26.x's API (a Vulkan pass, a newer Minecraft's class) show too; look, then bring the change over, or
        say why not with a line in our file, `// 26.x not taken: <commit> <why>`, which verify then passes over.
        stamp runs it on the file it stamps.

--repo names the 26.x checkout (default: ../DynamicSurroundingsFabric beside this repository).
"""
import argparse
import functools
import os
import re
import subprocess
import sys
import time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SCAN = ("src", "scripts")
EXTENSIONS = (".java", ".frag", ".vert", ".glsl", ".py")
MARKER = re.compile(r"^(?://|#) 26\.x source: (\S+) @ ([0-9a-f]{7,40})\s*$", re.M)
SHA_LENGTH = 10
# verify: a claimed commit whose added names our file has fewer of than this share is listed
VERIFY_BELOW = 0.5
# Below this, the most alike version of a source is chance: the version there was when ours was made is taken
CLOSE = 0.2

# Other lines in the 26.x repository's history: 1.21.1's releases were squashed onto its main (the first parent
# there, up to the 26.2 merge), so the 26.x line has them as ancestors without being them. Versions on them aren't
# 26.x's. Not 1.21.11's, which branched from 26.x.
OTHER_LINES = "refs/tags/1.21.1-*"

# Names that differ between the lines for the same thing, set aside when comparing
SAME = (("MathHelper", "Mth"), ("RandomSource", "Random"), ("ResourceLocation", "Identifier"))


def git(repo, *args, check=True):
    r = subprocess.run(["git", "-C", repo, *args], capture_output=True, text=True, encoding="utf-8",
                       errors="replace")
    if check and r.returncode != 0:
        sys.exit(f"git {' '.join(args)}: {r.stderr.strip()}")
    return r.stdout if r.returncode == 0 else None


def tokens(text):
    text = re.sub(r"/\*.*?\*/", " ", text, flags=re.S)
    text = re.sub(r"//[^\n]*", " ", text)
    text = re.sub(r"^\s*(?:import|package)\s[^;]*;", " ", text, flags=re.M)
    text = re.sub(r"\b(?:final|var)\s+", " ", text)
    for a, b in SAME:
        text = re.sub(rf"\b{a}\b", b, text)
    return re.findall(r"[A-Za-z_]\w*|\d+(?:\.\d*)?[fFdDL]?|\S", text)


@functools.lru_cache(maxsize=4096)
def shingles(text, n=5):
    t = tokens(text)
    return {tuple(t[i:i + n]) for i in range(max(0, len(t) - n + 1))}


def alike(a, b):
    if not a or not b:
        return 0.0
    return len(a & b) / len(a | b)


def our_files(paths):
    if paths:
        for p in paths:
            yield os.path.relpath(os.path.abspath(p), ROOT).replace(os.sep, "/")
        return
    for top in SCAN:
        for d, dirs, files in os.walk(os.path.join(ROOT, top)):
            dirs[:] = [x for x in dirs if x not in ("build", "__pycache__")]
            for f in sorted(files):
                if f.endswith(EXTENSIONS):
                    yield os.path.relpath(os.path.join(d, f), ROOT).replace(os.sep, "/")


def read(rel):
    with open(os.path.join(ROOT, rel), encoding="utf-8", newline="") as f:
        return f.read()


def markers(paths=None):
    for rel in our_files(paths):
        for m in MARKER.finditer(read(rel)):
            yield rel, m.group(1), m.group(2)


def default_refs(repo):
    refs = ["main"]
    newest = git(repo, "for-each-ref", "--sort=-committerdate", "--count=1", "--format=%(refname:short)",
                 "refs/heads/OreCruncher/26.*").strip()
    if newest:
        refs.append(newest)
    return refs


_logs = {}


_cat = {}


@functools.lru_cache(maxsize=None)
def cat(repo, spec):
    """An object's id and text ("ref:path", "sha^{commit}"), or None if there is none. One git process reads them
    all: starting a process for each made a report take a minute on Windows."""
    proc = _cat.get(repo)
    if proc is None:
        proc = _cat[repo] = subprocess.Popen(["git", "-C", repo, "cat-file", "--batch"], stdin=subprocess.PIPE,
                                             stdout=subprocess.PIPE)
    proc.stdin.write(spec.encode("utf-8") + b"\n")
    proc.stdin.flush()
    header = proc.stdout.readline().decode("utf-8", "replace").split()
    if len(header) != 3:
        return None
    data = proc.stdout.read(int(header[2]))
    proc.stdout.read(1)
    return header[0], data.decode("utf-8", "replace").replace("\r\n", "\n")


def blob(repo, ref, path):
    found = cat(repo, f"{ref}:{path}")
    return found[0] if found else None


@functools.lru_cache(maxsize=None)
def is_ancestor(repo, sha, ref):
    return git(repo, "merge-base", "--is-ancestor", sha, ref, check=False) is not None


def follow(repo, path, since, ref):
    """The file's name at ref (None if it is gone), and the commits that changed it after since, on ref: none when
    it is the same at ref as at since. 26.x's lines were merged into each other both ways, so a commit after since
    can have touched the file on a side the merge then left out: only the file's content says whether it changed."""
    key = (since, ref)
    if key not in _logs:
        _logs[key] = git(repo, "log", "--first-parent", "-M", "--format=", "--name-status", f"{since}..{ref}")
    current = path
    # The renames along the way (oldest first)
    for line in reversed(_logs[key].splitlines()):
        parts = line.split("\t")
        if parts[0].startswith("R") and parts[1] == current:
            current = parts[2]
    if blob(repo, ref, current) is None:
        # Renamed on a side branch, or deleted: let git find it
        out = git(repo, "log", "-M", "--diff-filter=RD", "--format=", "--name-status", f"{since}..{ref}")
        for line in reversed(out.splitlines()):
            parts = line.split("\t")
            if parts[0].startswith("R") and parts[1] == current:
                current = parts[2]
        if blob(repo, ref, current) is None:
            return None, [("", "deleted")]
    if blob(repo, ref, current) == blob(repo, since, path):
        return current, []
    # Comments, license headers and imports aren't anything to bring over
    if shingles(show(repo, ref, current)) == shingles(show(repo, since, path)):
        return current, []
    paths = [path] if current == path else [path, current]
    out = git(repo, "log", "--format=%h %as %s", f"{since}..{ref}", "--not", f"--glob={OTHER_LINES}", "--", *paths)
    commits = [(c, None) for c in out.splitlines() if code_changed(repo, c.split()[0], paths)]
    if current != path:
        commits.append(("", f"now {current}"))
    return current, commits or [("", "differs, by a merge")]


def code_changed(repo, commit, paths):
    """Whether a commit changed the file's code, not only its comments (taken as changed where it can't be told)"""
    for p in reversed(paths):
        after = show(repo, commit, p)
        if after is not None:
            before = next((t for t in (show(repo, f"{commit}^", q) for q in paths) if t is not None), None)
            return before is None or shingles(before) != shingles(after)
    return True


def show(repo, sha, path):
    found = cat(repo, f"{sha}:{path}")
    return found[1] if found else None


def resolve_source(repo, source, ref):
    if "/" in source:
        return source
    found = [p for p in git(repo, "ls-tree", "-r", "--name-only", ref).splitlines() if os.path.basename(p) == source
             or os.path.basename(p).rsplit(".", 1)[0] == source]
    found = [p for p in found if "/build/" not in p]
    if len(found) != 1:
        sys.exit(f"{source}: {'no file' if not found else 'several files: ' + ', '.join(found)} in the 26.x repository")
    return found[0]


def made(rel):
    """When our file came over from the 26.x line: the first commit that said so in it ("the 26.x line", which the
    ports' comments say), else when it was first committed, else now. An old file made to follow 26.x later was made
    years before. Not followed through renames: git takes a new file for a copy of some old one as often as not."""
    for args in (("-G", r"26\.x line"), ("--diff-filter=A",)):
        out = git(ROOT, "log", *args, "--format=%ct", "--", rel, check=False)
        times = out.split() if out else []
        if times:
            return int(times[-1])
    return int(time.time())


def best_version(repo, rel, source, ref):
    """The commit (on ref) whose version of source is most like ours, the path it had then, how alike they are and
    how it was picked. A file too unlike its source for that to mean anything (an adaptation) gets the version
    there was when ours was made: changes since may be ones it never had, but none it has are hidden.
    Versions on the other lines in 26.x's history (OTHER_LINES) don't count."""
    out = git(repo, "log", "--follow", "--format=@%H %ct", "--name-only", ref, "--not", f"--glob={OTHER_LINES}",
              "--", source)
    target = shingles(read(rel))
    versions = []  # newest first
    head = None
    for line in out.splitlines():
        if line.startswith("@"):
            head = line[1:].split()
        elif line.strip() and head:
            text = show(repo, head[0], line.strip())
            if text is not None:
                versions.append((alike(target, shingles(text)), head[0], line.strip(), int(head[1])))
            head = None
    if not versions:
        sys.exit(f"{source}: no history on {ref}")
    best = versions[0]
    for v in versions[1:]:
        # A later commit wins ties, so ties keep the newest
        if v[0] > best[0] + 1e-9:
            best = v
    if best[0] >= CLOSE:
        return best[:3] + ("most alike",)
    when = made(rel)
    before = [v for v in versions if v[3] <= when]
    by_date = max(before, key=lambda v: v[3]) if before else min(versions, key=lambda v: v[3])
    return by_date[:3] + ("by date",)


def write_marker(rel, path, sha):
    # Lines keep their own endings: some files mix them
    lines = read(rel).splitlines(keepends=True)

    def ending(i):
        near = lines[i] if i < len(lines) else (lines[-1] if lines else "\n")
        return near[len(near.rstrip("\r\n")):] or "\n"

    def text(i, s):
        return s + ending(i)

    marker = f"{'#' if rel.endswith('.py') else '//'} 26.x source: {path} @ {sha[:SHA_LENGTH]}"
    stem = os.path.basename(path).rsplit(".", 1)[0]
    same = [i for i, l in enumerate(lines)
            if (m := MARKER.match(l.rstrip("\r\n"))) and os.path.basename(m.group(1)).rsplit(".", 1)[0] == stem]
    if same:
        lines[same[0]] = text(same[0], marker)
    else:
        existing = [i for i, l in enumerate(lines) if MARKER.match(l.rstrip("\r\n"))]
        if existing:
            at = existing[-1] + 1
        elif rel.endswith(".java"):
            at = next((i for i, l in enumerate(lines) if l.startswith("package ")), None)
            if at is None:
                sys.exit(f"{rel}: no package line")
            lines.insert(at, ending(at))
        elif rel.endswith(".py"):
            at = 1 if lines and lines[0].startswith("#!") else 0
        else:
            at = next((i + 1 for i, l in enumerate(lines[:3]) if "This file is part of" in l), 0)
            if at == 0 and lines and lines[0].startswith("#version"):
                at = 1
        lines.insert(at, text(at, marker))
    with open(os.path.join(ROOT, rel), "w", encoding="utf-8", newline="") as f:
        f.write("".join(lines))


def cmd_stamp(args):
    rel = os.path.relpath(os.path.abspath(args.file), ROOT).replace(os.sep, "/")
    ref = args.at or args.ref or default_refs(args.repo)[-1]
    source = resolve_source(args.repo, args.source, ref)
    if args.at:
        sha = git(args.repo, "rev-parse", args.at).strip()
        path = source
        if show(args.repo, sha, path) is None:
            sys.exit(f"{path} isn't in {args.at}")
        score, how = alike(shingles(read(rel)), shingles(show(args.repo, sha, path))), f"at {args.at}"
    else:
        score, sha, path, how = best_version(args.repo, rel, source, ref)
    write_marker(rel, path, sha)
    print(f"{rel}: {path} @ {sha[:SHA_LENGTH]} ({how}, alike {score:.2f})")
    lines = verify(args.repo, rel, VERIFY_BELOW)
    if lines:
        print("the marker claims changes the file may not have (bring them over, or `// 26.x not taken: <commit> <why>`):")
        print("\n".join(lines))


def cmd_list(args):
    for rel, path, sha in markers(args.files):
        text = show(args.repo, sha, path)
        score = "missing" if text is None else f"{alike(shingles(read(rel)), shingles(text)):.2f}"
        print(f"{score:>7}  {rel}\n         {path} @ {sha}")


IDENT = re.compile(r"\b[A-Za-z_]\w{5,}\b")
NOT_TAKEN = re.compile(r"26\.x not taken: ([0-9a-f]{7,40})")
# Words of the languages, not names a change adds
COMMON = set("""return private public protected static final double float boolean import package include sampler2D
uniform texture vec2 vec3 vec4 mat4 ivec2 int void class extends implements this super null true false while break
continue switch default assert throws throw interface record String Override Nonnull Nullable layout varying""".split())


def added_names(diff):
    plus, minus = set(), set()
    for line in diff.splitlines():
        if line.startswith(("+++", "---")):
            continue
        body = line[1:].lstrip()
        if body.startswith(("//", "*", "/*", "#")) and not body.startswith(("#define", "#include")):
            continue
        if line.startswith("+"):
            plus |= set(IDENT.findall(body))
        elif line.startswith("-"):
            minus |= set(IDENT.findall(body))
    names = set()
    for n in plus - minus - COMMON:
        for a, b in SAME:
            n = b if n == a else n
        names.add(n)
    return names


def claimed(repo, rel, path, sha, since):
    """The commits that changed path's code up to sha (followed through renames), after since (a unix time), with the
    path each had: newest first"""
    out = git(repo, "log", "--follow", "--format=@%H %ct %as %s", "--name-only", sha, "--not", f"--glob={OTHER_LINES}",
              "--", path)
    found, head = [], None
    for line in out.splitlines():
        if line.startswith("@"):
            head = line[1:].split(" ", 3)
        elif line.strip() and head:
            if int(head[1]) > since and code_changed(repo, head[0], [line.strip()]):
                found.append((head[0], head[2], head[3], line.strip()))
            head = None
    return found


def verify(repo, rel, below, since=None):
    """The lines verify prints for one of our files: the commits its markers claim whose added names it mostly lacks"""
    text = read(rel)
    have = set(IDENT.findall(text))
    for a, b in SAME:
        if a in have:
            have.add(b)
    passed = {m.group(1) for m in NOT_TAKEN.finditer(text)}
    lines = []
    for m in MARKER.finditer(text):
        path, sha = m.group(1), m.group(2)
        if cat(repo, f"{sha}^{{commit}}") is None:
            lines.append(f"  {path} @ {sha}: commit not in the 26.x repository (fetch?)")
            continue
        start = since if since is not None else made(rel) - 45 * 86400
        for c, date, subject, at in claimed(repo, rel, path, sha, start):
            if any(c.startswith(p) or p.startswith(c[:len(p)]) for p in passed):
                continue
            names = added_names(git(repo, "show", c, "--format=", "-U0", "--", at))
            if len(names) < 4:
                continue
            share = len(names & have) / len(names)
            if share < below:
                missing = " ".join(sorted(names - have)[:10])
                lines.append(f"  {share:4.0%} of {len(names):3d}  {c[:SHA_LENGTH]} {date} {subject[:70]}\n"
                             f"              missing: {missing}")
    return lines


def cmd_verify(args):
    since = int(time.mktime(time.strptime(args.since, "%Y-%m-%d"))) if args.since else None
    flagged = 0
    for rel in sorted({rel for rel, _, _ in markers(args.files)}):
        lines = verify(args.repo, rel, args.below, since)
        if lines:
            flagged += 1
            print(rel)
            print("\n".join(lines))
            print()
    print(f"{flagged} file(s) whose markers claim changes they may not have")


def cmd_report(args):
    refs = args.ref or default_refs(args.repo)
    other_lines = set(git(args.repo, "rev-list", f"--glob={OTHER_LINES}").split())
    pending = 0
    for rel, path, sha in markers(args.files):
        commit = cat(args.repo, f"{sha}^{{commit}}")
        if commit is None:
            print(f"{rel}\n  {path} @ {sha}: commit not in the 26.x repository (fetch?)\n")
            pending += 1
            continue
        seen = set()
        lines = []
        if commit[0] in other_lines:
            lines.append(f"  {sha} is on another line ({OTHER_LINES}): stamp it again")
            seen.add(("", "other line"))
        for ref in refs:
            if not is_ancestor(args.repo, sha, ref):
                lines.append(f"  {ref}: {sha} is not on it")
                continue
            now, commits = follow(args.repo, path, sha, ref)
            for c, note in commits:
                if (c, note) not in seen:
                    seen.add((c, note))
                    lines.append(f"  {ref}: " + " ".join(x for x in (c, f"({note})" if note else "") if x))
            if args.diff and commits and now:
                lines.append(git(args.repo, "diff", "-M", f"{sha}:{path}", f"{ref}:{now}"))
        if seen or args.all:
            print(f"{rel}\n  26.x {path} @ {sha}")
            print("\n".join(lines) if lines else "  nothing new")
            print()
        if seen:
            pending += 1
    print(f"{pending} file(s) with 26.x changes to look at")


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--repo", default=os.path.join(os.path.dirname(ROOT), "DynamicSurroundingsFabric"))
    sub = p.add_subparsers(dest="cmd", required=True)
    r = sub.add_parser("report")
    r.add_argument("--ref", action="append")
    r.add_argument("--diff", action="store_true")
    r.add_argument("--all", action="store_true")
    r.add_argument("files", nargs="*")
    s = sub.add_parser("stamp")
    s.add_argument("file")
    s.add_argument("source")
    s.add_argument("--at")
    s.add_argument("--ref", help="the branch to look for the best matching version on (default: the newest 26.*)")
    li = sub.add_parser("list")
    li.add_argument("files", nargs="*")
    v = sub.add_parser("verify")
    v.add_argument("--since", help="look at commits after this date (YYYY-MM-DD) rather than since the file came over")
    v.add_argument("--below", type=float, default=VERIFY_BELOW)
    v.add_argument("files", nargs="*")
    args = p.parse_args()
    if not os.path.isdir(os.path.join(args.repo, ".git")) and not os.path.isfile(os.path.join(args.repo, ".git")):
        sys.exit(f"{args.repo}: not a git checkout (--repo)")
    {"report": cmd_report, "stamp": cmd_stamp, "list": cmd_list, "verify": cmd_verify}[args.cmd](args)


if __name__ == "__main__":
    main()
