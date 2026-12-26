#!/usr/bin/env python3
"""Brings files ported from the 26.x line into its layout and form, so they diff cleanly against their sources.

  port-conform.py [--dry-run] FILE...

For each FILE with one `// 26.x source:` marker (see port-status.py):
  - moves it to its source's package (keeping its own class name), with `git mv`, and fixes its package line and
    the references to it (imports, and imports for what it and its old package now see across); a file with
    `// 26.x package: not followed (<why>)` beside its marker stays in its package (an adaptation that works on
    another class's package-private parts, which 26.x keeps package-private);
  - gives it the SPDX header, as 26.x's files have, naming this repository, in place of the long MIT one (only the
    files it is given: the rest of the repository keeps the long one, so a change doesn't touch every file);
  - indents with four spaces, as 26.x does, where it had tabs;
  - lays out its imports as 26.x does (IntelliJ's order: the others, javax and java, the static ones; a static
    wildcard where 26.x has one for the same class);
  - takes the source's line, as written but at our indentation, wherever ours says the same once spacing, `final` and a closing "Ported from
    the 26.x line." are set aside, or where ours declares `T x = e` (`for (T x : e)`) and 26.x `var x = e`.
    It can be run again: a file already in place is only brought closer.

Nothing else changes: lines that differ in what they say stay ours. Check the meaning didn't change by compiling and
comparing the classes' bytecode before and after: a `var` takes its expression's type, which can be narrower than a
type ours declared, and taking 26.x's line drops or adds a `final`, which shows in a field's flags (a final local
with a constant value is folded where it is used: that differs, and means the same). Files with more than one marker,
or none, are left alone.
"""
import argparse
import difflib
import importlib.util
import os
import re
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location("port_status", os.path.join(HERE, "port-status.py"))
ps = importlib.util.module_from_spec(spec)
spec.loader.exec_module(ps)
ROOT = ps.ROOT
SOURCE_ROOTS = {"main": "src/main/java/", "test": "src/test/java/"}
# Beside the marker, a file can keep its package rather than its source's, saying why:
#   // 26.x package: not followed (draws from WindowStreaks' package-private arrays)
KEEP_PACKAGE = re.compile(r"^// 26\.x package: not followed \(.+\)$", re.M)
HEADER = ["// SPDX-License-Identifier: MIT",
          "// Copyright (c) OreCruncher - https://github.com/OreCruncher/DynamicSurroundings"]
DECL = re.compile(r"^(\s*)(?:final\s+)?(?!(?:return|var|else|case|throw|new|yield)\b)([\w.]+(?:<[\w.<>, ?]*>)?(?:\[\])*)\s+(\w+)\s*=\s*(.+)$")
VAR = re.compile(r"^(\s*)var\s+(\w+)\s*=\s*(.+)$")
FOR = re.compile(r"^(\s*)for\s*\(\s*(?:final\s+)?(?!var\b)[\w.<>\[\], ?]+?\s+(\w+)\s*:\s*(.+)$")
FOR_VAR = re.compile(r"^(\s*)for\s*\(\s*var\s+(\w+)\s*:\s*(.+)$")
# Said by the marker now: dropped where it ends a comment line that is otherwise 26.x's
PORTED = re.compile(r"\s*(?:Ported from|From) the 26\.x line\.")


def squeeze(line):
    """A line with its spacing, `final`s and a closing "Ported from the 26.x line." set aside"""
    return re.sub(r"\s+", "", re.sub(r"\bfinal\s+", "", PORTED.sub("", line)))


def same_but_var(ours, theirs):
    """Ours declares a type where 26.x has var, the same name and value"""
    for decl, var in ((DECL, VAR), (FOR, FOR_VAR)):
        m, v = decl.match(ours), var.match(theirs)
        if m and v and m.group(m.lastindex - 1) == v.group(2) and squeeze(m.group(m.lastindex)) == squeeze(v.group(3)):
            return True
    return False


def keep_indent(ours, theirs):
    """The source's line at our line's indentation: where ours nests differently (an adaptation's extra block, or
    one less), the source's own indentation would put it at the wrong depth"""
    return ours[:len(ours) - len(ours.lstrip())] + theirs.lstrip()


def adopt_lines(ours, theirs):
    """Our lines, with the source's taken where they say the same"""
    a = [squeeze(l) for l in ours]
    b = [squeeze(l) for l in theirs]
    out = list(ours)
    taken = 0
    matcher = difflib.SequenceMatcher(None, a, b, autojunk=False)
    for tag, i1, i2, j1, j2 in matcher.get_opcodes():
        if tag == "equal":
            for k in range(i2 - i1):
                line = keep_indent(ours[i1 + k], theirs[j1 + k])
                if out[i1 + k] != line:
                    out[i1 + k] = line
                    taken += 1
        elif tag == "replace":
            # Line by line within the block, where one is the other with var
            for k in range(min(i2 - i1, j2 - j1)):
                if same_but_var(ours[i1 + k], theirs[j1 + k]):
                    out[i1 + k] = keep_indent(ours[i1 + k], theirs[j1 + k])
                    taken += 1
    return out, taken


def sort_imports(body, theirs):
    """The imports as 26.x lays them out (IntelliJ's): the others, sorted; javax and java; the static ones. Our
    static imports from a class 26.x imports with a wildcard become its wildcard."""
    imports = [l for l in body if l.startswith("import ")]
    if not imports:
        return body
    first = body.index(imports[0])
    last = max(i for i, l in enumerate(body) if l.startswith("import "))
    if any(l.strip() and not l.startswith("import ") for l in body[first:last + 1]):
        return body  # something between the imports: leave them
    plain = sorted({l for l in imports if not l.startswith("import static ")})
    static = {l for l in imports if l.startswith("import static ")}
    wildcards = {l for l in theirs if l.startswith("import static ") and l.rstrip().endswith(".*;")}
    for w in wildcards:
        cls = w[len("import static "):-len(".*;")].strip()
        covered = {s for s in static if s[len("import static "):].rsplit(".", 1)[0] == cls}
        if covered:
            static = (static - covered) | {w.rstrip()}
    java = [l for l in plain if re.match(r"import javax?\.", l)]
    others = [l for l in plain if l not in java]
    java.sort(key=lambda l: (not l.startswith("import javax."), l))
    groups = [g for g in (others, java, sorted(static)) if g]
    block = []
    for g in groups:
        if block:
            block.append("")
        block.extend(g)
    return body[:first] + block + body[last + 1:]


def header_of(text):
    """The comment lines before the package line, and the rest"""
    lines = text.split("\n")
    pkg = next(i for i, l in enumerate(lines) if l.startswith("package "))
    return lines[:pkg], lines[pkg:]


def conform(rel, dry_run):
    found = [(p, s) for r, p, s in ps.markers([rel])]
    if len(found) != 1:
        print(f"{rel}: {len(found)} markers, left alone")
        return None
    path, sha = found[0]
    source = ps.show(ps_repo, sha, path)
    if source is None:
        print(f"{rel}: {path} @ {sha} not found")
        return None
    side = "test" if rel.startswith(SOURCE_ROOTS["test"]) else "main"
    m = re.match(r"common/src/(main|test)/java/(.+)/[^/]+\.java$", path)
    if not m:
        print(f"{rel}: {path} isn't a Java source of 26.x's common/")
        return None
    new_pkg = m.group(2).replace("/", ".")
    new_rel = SOURCE_ROOTS[side] + m.group(2) + "/" + os.path.basename(rel)

    raw = ps.read(rel)
    crlf = "\r\n" in raw
    text = raw.replace("\r\n", "\n")
    old_pkg = re.search(r"^package ([\w.]+);", text, re.M).group(1)
    stays = KEEP_PACKAGE.search(text)
    if stays:
        # It says why it isn't in its source's package: it stays where it is
        new_pkg, new_rel = old_pkg, rel
    theirs = source.replace("\r\n", "\n")

    # The SPDX header (this repository's), our marker, then the rest
    head, body = header_of(text)
    # What the file says it didn't take from its source stays with the marker (verify passes over those commits)
    notes = [l for l in head if l.startswith("// 26.x not taken:")]
    marker = f"// 26.x source: {path} @ {sha}"
    body[0] = f"package {new_pkg};"
    # Four spaces for each leading tab
    body = [re.sub(r"^\t+", lambda t: "    " * len(t.group(0)), l) for l in body]
    _, their_body = header_of(theirs)
    body = sort_imports(body, their_body)
    body, taken = adopt_lines(body, their_body)
    out = "\n".join(HEADER + ["", marker] + ([stays.group(0)] if stays else []) + notes + [""] + body)
    if crlf:
        out = out.replace("\n", "\r\n")
    print(f"{rel} -> {new_rel}: {taken} lines as 26.x's")
    if dry_run:
        return None
    if new_rel != rel:
        os.makedirs(os.path.join(ROOT, os.path.dirname(new_rel)), exist_ok=True)
        subprocess.run(["git", "-C", ROOT, "mv", rel, new_rel], check=True)
    with open(os.path.join(ROOT, new_rel), "w", encoding="utf-8", newline="") as f:
        f.write(out)
    return old_pkg, new_pkg, os.path.basename(rel)[:-5], new_rel


def java_files():
    for side in SOURCE_ROOTS.values():
        for d, _, files in os.walk(os.path.join(ROOT, side)):
            for f in files:
                if f.endswith(".java"):
                    yield os.path.relpath(os.path.join(d, f), ROOT).replace(os.sep, "/")


def package_of(text):
    m = re.search(r"^package ([\w.]+);", text, re.M)
    return m.group(1) if m else ""


def add_import(text, name):
    """After the last import (the IDE sorts them later), or after the package line"""
    nl = "\r\n" if "\r\n" in text else "\n"
    if re.search(rf"^import {re.escape(name)};", text, re.M):
        return text
    imports = list(re.finditer(r"^import [\w.]+;[ \t]*\r?\n", text, re.M))
    if imports:
        at = imports[-1].end()
        return text[:at] + f"import {name};{nl}" + text[at:]
    m = re.search(r"^package [\w.]+;[ \t]*\r?\n", text, re.M)
    return text[:m.end()] + f"{nl}import {name};{nl}" + text[m.end():]


def mentions(text, simple):
    body = re.sub(r"^(?:package|import) [^;]+;", "", text, flags=re.M)
    body = re.sub(r"/\*.*?\*/|//[^\n]*", "", body, flags=re.S)
    return re.search(rf"(?<![\w.]){simple}\b", body) is not None


def fix_references(moves):
    """Imports of moved classes, and imports across the old and new packages for what was seen without one"""
    moved = {(old + "." + name): (new + "." + name) for old, new, name, _ in moves}
    moved_files = {r for *_, r in moves}
    classes_by_pkg = {}
    for rel in java_files():
        classes_by_pkg.setdefault(package_of(ps.read(rel)), set()).add(os.path.basename(rel)[:-5])
    # The moved classes were in their old packages too
    for old_pkg, _, name, _ in moves:
        classes_by_pkg.setdefault(old_pkg, set()).add(name)
    for rel in java_files():
        text = ps.read(rel)
        orig = text
        for old, new in moved.items():
            text = re.sub(rf"\b{re.escape(old)}\b", new, text)
        pkg = package_of(text)
        # What it saw in its own package without an import, and has to import now
        for old_pkg, new_pkg, name, new_rel in moves:
            if rel == new_rel:
                # A moved file: what it used from its old package, where that is now (moved too, maybe elsewhere)
                for other in classes_by_pkg.get(old_pkg, ()):
                    full = moved.get(f"{old_pkg}.{other}", f"{old_pkg}.{other}")
                    if other != name and full.rsplit(".", 1)[0] != pkg and mentions(text, other):
                        text = add_import(text, full)
            elif pkg == old_pkg and pkg != new_pkg and mentions(text, name):
                text = add_import(text, f"{new_pkg}.{name}")
        # Moved classes now beside each other need no import of each other
        for old, new in moved.items():
            if new.rsplit(".", 1)[0] == pkg:
                text = re.sub(rf"^import {re.escape(new)};[ \t]*\r?\n", "", text, flags=re.M)
        if text != orig:
            with open(os.path.join(ROOT, rel), "w", encoding="utf-8", newline="") as f:
                f.write(text)
            print(f"  references: {rel}")


def main():
    global ps_repo
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--repo", default=os.path.join(os.path.dirname(ROOT), "DynamicSurroundingsFabric"))
    p.add_argument("--dry-run", action="store_true")
    p.add_argument("files", nargs="+")
    args = p.parse_args()
    ps_repo = args.repo
    moves = []
    for f in args.files:
        rel = os.path.relpath(os.path.abspath(f), ROOT).replace(os.sep, "/")
        done = conform(rel, args.dry_run)
        if done:
            moves.append(done)
    if moves:
        fix_references(moves)


if __name__ == "__main__":
    main()
