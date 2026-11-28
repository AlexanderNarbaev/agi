#!/usr/bin/env python3
"""CRJ-01 / ANSWER-NECESSITY — retain the measurement's JUnit XML and refresh the manifest.

The served test writes the measured rows and the summary into the evidence directory and
refreshes the manifest over what is there. The JUnit XML of the run is written by Gradle
AFTER the test that produced it, so it can only be copied afterwards — and then the manifest
must be refreshed again, or the manifest would not cover the file the gate checks.

This script does exactly that and nothing else:

1. it copies the three JUnit XMLs of the milestone's own suites into the evidence directory;
2. it rewrites CHECKSUMS.sha256 over every regular file of the evidence directory (the
   manifest itself excepted), in the same format the served test writes.

Usage:
    python3 scripts/answer-retain.py
"""

import hashlib
import pathlib
import shutil
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
EVIDENCE = ROOT / "docs-v2/engineering/evidence/crj01-answer"
RESULTS = ROOT / "matrix-core/build/test-results/test"

# the milestone's own suites, and what each XML must show
SUITES = {
    "TEST-io.matrix.knowledge.AnswerNecessityServedTest.xml": "green",
    "TEST-io.matrix.knowledge.AnswerDependencyDerivationTest.xml": "green",
    "TEST-io.matrix.knowledge.AnswerNecessityRedReproduction.xml": "red",
}


def sha256_of(path: pathlib.Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def main() -> int:
    if not EVIDENCE.is_dir():
        print("RED   the evidence directory is absent: %s" % EVIDENCE, file=sys.stderr)
        return 1
    copied = 0
    for name, expectation in SUITES.items():
        source = RESULTS / name
        if not source.is_file():
            # Gradle clears the results directory between runs, so a suite that was not in
            # THIS run is simply not copied — the durable copy already in the evidence
            # directory is the one that matters, and it is checked at the end.
            continue
        text = source.read_text(encoding="utf-8", errors="replace")
        if expectation == "green" and "<failure" in text:
            print("RED   %s carries a failure and must be green" % name, file=sys.stderr)
            return 1
        if expectation == "red" and "<failure" not in text:
            print("RED   %s carries no failure and must be red" % name, file=sys.stderr)
            return 1
        shutil.copyfile(source, EVIDENCE / name)
        copied += 1
    for name, expectation in SUITES.items():
        retained = EVIDENCE / name
        if not retained.is_file():
            print("RED   the retained XML is absent: %s" % retained, file=sys.stderr)
            return 1
        text = retained.read_text(encoding="utf-8", errors="replace")
        if expectation == "green" and "<failure" in text:
            print("RED   the retained %s carries a failure and must be green" % name,
                  file=sys.stderr)
            return 1
        if expectation == "red" and "<failure" not in text:
            print("RED   the retained %s carries no failure and must be red" % name,
                  file=sys.stderr)
            return 1

    # The assembled case set's digest: it is the ORACLE, it lives outside the evidence
    # directory, and a change to it changes every number the summary carries.
    case_set = ROOT / "docs-v2/engineering/CRJ-01-ANSWER-DEV-CASES.json"
    if case_set.is_file():
        (EVIDENCE / "CASE-SET.sha256").write_text(
            "%s  docs-v2/engineering/CRJ-01-ANSWER-DEV-CASES.json\n"
            % hashlib.sha256(case_set.read_bytes()).hexdigest(), encoding="utf-8")

    lines = []
    for path in sorted(EVIDENCE.iterdir(), key=lambda item: item.name):
        if not path.is_file() or path.name == "CHECKSUMS.sha256":
            continue
        lines.append("%s  %s" % (sha256_of(path), path.name))
    (EVIDENCE / "CHECKSUMS.sha256").write_text("\n".join(lines) + "\n", encoding="utf-8")
    print("GREEN %d XML retained and the manifest refreshed over %d file(s)"
          % (copied, len(lines)))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
