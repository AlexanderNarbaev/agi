#!/usr/bin/env python3
"""CRJ-01 / EPISTEMIC-CLOSURE — the immutable manifest of the milestone's retained artefacts.

WHAT THIS IS. A SHA-256 manifest over every artefact this milestone retains: the two grids'
raw rows, the JUnit XMLs (the RED one and the GREEN ones), the independently authored case
files, the locked structures and corpora, and the derived case set. The manifest is written
ONCE, after the final run, and it PINS THE BYTES: any later edit of any retained artefact
breaks `scripts/closure-manifest-check.py`.

WHY IT IS WRITTEN THIS WAY. The manifest's own digest is written beside it, in
`MANIFEST.sha256.sha256`, and the digest of that file is quoted in the milestone report and in
the capability registry. So the chain is: the artefacts are pinned by the manifest, the manifest
is pinned by its own digest, and that digest is pinned by the report. A reader who wants to know
that the measurement was made against the bytes the authors wrote and against the bytes the
instrument retained can check all three links.

WHAT IT DOES NOT CLAIM. The manifest pins the RETAINED BYTES, not a reproducible function.
The rows carry measured nanosecond counts, so re-running the instrument produces different
bytes and the manifest must be regenerated — which is recorded as the manifest's own
generation time, not as a defect. The manifest's job is to make an EDIT visible, not to make a
RE-RUN reproducible.

WHAT IT DOES NOT PIN, AND WHY. The milestone's REPORT and the capability REGISTRY are outside
the manifest by construction: the registry **quotes the manifest's digest**, so pinning the
registry in the manifest would be circular. The chain is therefore **artefacts → manifest →
registry**, and a reader who wants the report pinned too can hash it beside the registry's
quote.

USAGE.
    python3 scripts/closure-manifest.py            # write the manifest
    python3 scripts/closure-manifest.py --check    # verify it and write nothing
"""

import argparse
import hashlib
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
EVIDENCE = "docs-v2/engineering/evidence/crj01-closure"
MANIFEST = ROOT / EVIDENCE / "MANIFEST.sha256"
MANIFEST_DIGEST = ROOT / EVIDENCE / "MANIFEST.sha256.sha256"

# THE ARTEFACTS THE MANIFEST PINS — every retained artefact of this milestone.
FILES = (
    # THE TWO GRIDS' RAW ROWS.
    EVIDENCE + "/CRJ-01-CLOSURE-GRID-ROWS.json",
    EVIDENCE + "/CRJ-01-CLOSURE-SCOPES.json",
    EVIDENCE + "/CRJ-01-CLOSURE-THEORY-ROWS.json",
    # THE CASE SET — the derived one, and the independently authored ones.
    "docs-v2/engineering/CRJ-01-CLOSURE-DEV-CASES.json",
    EVIDENCE + "/case-authors/Q1.json",
    EVIDENCE + "/case-authors/Q2.json",
    EVIDENCE + "/case-authors/Q3.json",
    EVIDENCE + "/case-authors/Q4.json",
    EVIDENCE + "/case-authors/T1.json",
    EVIDENCE + "/case-authors/T2.json",
    # THE LOCKED STRUCTURES AND CORPORA — the inputs the structure authors hashed first.
    "matrix-core/src/test/resources/crj01-answer/hpx/structure.json",
    "matrix-core/src/test/resources/crj01-answer/hpx/hpx-a-transfer.md",
    "matrix-core/src/test/resources/crj01-answer/hpx/hpx-b-fouling.md",
    "matrix-core/src/test/resources/crj01-answer/hpx/hpx-c-cleaning.md",
    "matrix-core/src/test/resources/crj01-answer/hpx/hpx-d-duty.md",
    # THE LOCKED THEORY.
    EVIDENCE + "/theories/hxt.json",
    # THE CI DIAGNOSIS OF THE H2 TRANSFER TEST — the reproduction evidence for the single
    # failure on pull request #93, retained because it is evidence about this milestone's
    # blast radius and about what it did NOT cause.
    "docs-v2/engineering/evidence/crj01-h2-ci-diagnosis/CI-DIAGNOSIS.json",
)

# THE SCRIPTS — the only link between the artefacts and the published numbers. A silent edit of
# an analysis script would change every number the report prints while the manifest still
# passed, so the scripts are pinned with the artefacts they read.
SCRIPTS = (
    "scripts/closure-analysis.py",
    "scripts/closure-case-check.py",
    "scripts/closure-cases.py",
    "scripts/closure-corpus-check.py",
    "scripts/closure-gate.py",
    "scripts/closure-manifest.py",
    "scripts/closure-manifest-check.py",
    "scripts/closure-report-check.py",
    "scripts/closure-matrices.py",
    "scripts/closure-theory-check.py",
)

# THE JUNIT XMLs — the glob, because their names carry the suite and the verdict.
XML_GLOB = EVIDENCE + "/TEST-*.xml"


def sha256_of(path):
    """The SHA-256 digest of a file's bytes."""
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for block in iter(lambda: handle.read(1 << 16), b""):
            digest.update(block)
    return digest.hexdigest()


def artefacts():
    """Every artefact the manifest pins, as (relative path, absolute path) pairs, sorted."""
    found = []
    for relative in list(FILES) + list(SCRIPTS):
        found.append((relative, ROOT / relative))
    for path in sorted(ROOT.glob(XML_GLOB)):
        found.append((str(path.relative_to(ROOT)), path))
    return sorted(found, key=lambda pair: pair[0])


def check():
    """Verifies the manifest against the files on disk. Returns the number of failures."""
    if not MANIFEST.is_file():
        print("the manifest is absent: %s" % MANIFEST.relative_to(ROOT), file=sys.stderr)
        return 1
    failures = 0
    recorded = {}
    for line in MANIFEST.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        digest, _, name = line.partition("  ")
        recorded[name] = digest
    for relative, path in artefacts():
        if relative not in recorded:
            print("  NOT PINNED: %s" % relative)
            failures += 1
            continue
        if not path.is_file():
            print("  ABSENT: %s" % relative)
            failures += 1
            continue
        actual = sha256_of(path)
        if actual != recorded[relative]:
            print("  CHANGED: %s — the manifest says %s and the file hashes to %s"
                  % (relative, recorded[relative], actual))
            failures += 1
    for name in sorted(recorded):
        if not any(name == relative for relative, _ in artefacts()):
            print("  STALE: %s — the manifest pins it and it is no longer an artefact" % name)
            failures += 1
    # THE MANIFEST'S OWN DIGEST.
    if MANIFEST_DIGEST.is_file():
        recorded_digest = MANIFEST_DIGEST.read_text(encoding="utf-8").split()[0]
        actual_digest = sha256_of(MANIFEST)
        if recorded_digest != actual_digest:
            print("  THE MANIFEST ITSELF WAS EDITED — it says %s and it hashes to %s"
                  % (recorded_digest, actual_digest))
            failures += 1
    return failures


def write():
    """Writes the manifest and its own digest."""
    lines = ["# CRJ-01 / EPISTEMIC-CLOSURE — the immutable manifest of the retained artefacts.",
             "# One line per artefact: the SHA-256 digest, two spaces, the repository-relative",
             "# path. The digest of THIS FILE is recorded in MANIFEST.sha256.sha256.",
             "# Generated by scripts/closure-manifest.py after the final run; re-running the",
             "# instrument changes the measured nanosecond counts, so the manifest must be",
             "# regenerated — its job is to make an EDIT visible, not to make a RE-RUN",
             "# reproducible."]
    for relative, path in artefacts():
        if not path.is_file():
            print("the artefact is absent and cannot be pinned: %s" % relative, file=sys.stderr)
            return 1
        lines.append("%s  %s" % (sha256_of(path), relative))
    MANIFEST.parent.mkdir(parents=True, exist_ok=True)
    MANIFEST.write_text("\n".join(lines) + "\n", encoding="utf-8")
    MANIFEST_DIGEST.write_text("%s  %s\n" % (sha256_of(MANIFEST), MANIFEST.name),
                                encoding="utf-8")
    print("MANIFEST %s" % MANIFEST.relative_to(ROOT))
    print("  artefacts pinned: %d" % (len(lines) - 7))
    print("  the manifest's own digest: %s" % sha256_of(MANIFEST))
    print("  recorded in: %s" % MANIFEST_DIGEST.relative_to(ROOT))
    return 0


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--check", action="store_true",
                        help="verify the manifest and write nothing")
    arguments = parser.parse_args()
    if arguments.check:
        failures = check()
        print("artefacts: %d" % len(artefacts()))
        print("checks: %d" % (len(artefacts()) + 1))
        print("failures: %d" % failures)
        return 1 if failures else 0
    return write()


if __name__ == "__main__":
    sys.exit(main())
