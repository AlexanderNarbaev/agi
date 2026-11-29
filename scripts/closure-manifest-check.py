#!/usr/bin/env python3
"""CRJ-01 / EPISTEMIC-CLOSURE — the manifest check, on its own, in the gate's own style.

WHAT THIS IS. The verification half of `scripts/closure-manifest.py`, split out so that the
evidence gate can call it and report it in the same shape as the other gates: `checks: N` and
`failures: 0`. It verifies that every artefact the milestone retains still hashes to the
digest the manifest recorded, and that the manifest itself still hashes to the digest recorded
beside it.

USAGE.
    python3 scripts/closure-manifest-check.py
"""

import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import importlib.util  # noqa: E402

_spec = importlib.util.spec_from_file_location(
    "closure_manifest", pathlib.Path(__file__).resolve().parent / "closure-manifest.py")
closure_manifest = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(closure_manifest)

ROOT = pathlib.Path(__file__).resolve().parents[1]


def main():
    artefact_list = closure_manifest.artefacts()
    failures = 0
    checks = 0

    if not closure_manifest.MANIFEST.is_file():
        print("FAILURE: the manifest is absent: %s"
              % closure_manifest.MANIFEST.relative_to(ROOT))
        print("checks: %d" % 1)
        print("failures: %d" % 1)
        return 1

    recorded = {}
    for line in closure_manifest.MANIFEST.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        digest, _, name = line.partition("  ")
        recorded[name] = digest

    for relative, path in artefact_list:
        checks += 1
        if relative not in recorded:
            print("FAILURE: the artefact %s is not pinned by the manifest" % relative)
            failures += 1
            continue
        if not path.is_file():
            print("FAILURE: the artefact %s is absent" % relative)
            failures += 1
            continue
        actual = closure_manifest.sha256_of(path)
        if actual != recorded[relative]:
            print("FAILURE: the artefact %s hashes to %s and the manifest says %s"
                  % (relative, actual, recorded[relative]))
            failures += 1

    for name in sorted(recorded):
        checks += 1
        if not any(name == relative for relative, _ in artefact_list):
            print("FAILURE: the manifest pins %s and it is no longer an artefact" % name)
            failures += 1

    checks += 1
    if not closure_manifest.MANIFEST_DIGEST.is_file():
        print("FAILURE: the manifest's own digest file is absent")
        failures += 1
    else:
        recorded_digest = closure_manifest.MANIFEST_DIGEST.read_text(
            encoding="utf-8").split()[0]
        actual_digest = closure_manifest.sha256_of(closure_manifest.MANIFEST)
        if recorded_digest != actual_digest:
            print("FAILURE: the manifest itself was edited — it says %s and it hashes to %s"
                  % (recorded_digest, actual_digest))
            failures += 1

    print("artefacts pinned: %d" % len(artefact_list))
    print("checks: %d" % checks)
    print("failures: %d" % failures)
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
