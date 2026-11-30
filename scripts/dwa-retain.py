#!/usr/bin/env python3
"""CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the retention and verification of the wave's evidence.

WHAT THIS IS. The retention step of the dynamic-world wave: it verifies the evidence
manifest, re-derives every figure the wave's report publishes from the RETAINED artefacts, and
compares the re-derived figures with the numbers the report and the canonical registers carry.

WHY THIS EXISTS. The predecessor wave's independent review found that the published gate
count, the published RED count and the published manifest count had all DRIFTED from the
source while the report still presented them as verified. A report whose figures are
hand-transcribed is a report that goes stale silently. This script is the link between the
artefacts and the published numbers, and it is the thing that makes a drift a FAILURE rather
than a quiet change.

WHAT THE CHECK DOES.
    1. it verifies `MANIFEST.sha256` — every retained artefact's digest must match, and the
       manifest must cover exactly the artefacts the wave retains;
    2. it re-derives the GREEN and the RED counts from the retained JUnit XMLs and compares
       them with the numbers the report and the canonical registers carry;
    3. it re-derives the PER-WORLD measurements from the retained rows and compares them with
       the report's figures;
    4. it re-derives the structural blockers from the retained identifiability output and
       compares them with the report's blockers;
    5. it re-verifies the PREDECESSOR WAVE's own evidence — the historical pin checks must
       still pass after this wave's changes to the shared production files;
    6. it re-derives the manifest's own entry count, so that a manifest that stopped covering
       an artefact is a failure.

WHAT IT DOES NOT CLAIM. Nothing here computes an arm comparison, a p-value or an effect size.
The reserved evaluation is DEV evidence, it is not a sealed gold set, and the wave claims no
superiority and no generalisation. The counts here are counts of WORLDS, and the script
reports them as such.

USAGE.
    python3 scripts/dwa-retain.py --write    # re-pin the manifest from the files
    python3 scripts/dwa-retain.py --check    # verify the manifest and re-derive the figures
"""

import argparse
import hashlib
import json
import pathlib
import re
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
EVIDENCE = "docs-v2/engineering/evidence/crj01-dwa"
MANIFEST = f"{EVIDENCE}/MANIFEST.sha256"
GREEN = f"{EVIDENCE}/CRJ-01-DWA-REPRODUCTION-green.xml"
RED = f"{EVIDENCE}/CRJ-01-DWA-REPRODUCTION-red.xml"
ROWS = f"{EVIDENCE}/CRJ-01-DWA-ROWS.json"
IDENTIFIABILITY = f"{EVIDENCE}/CRJ-01-DWA-IDENTIFIABILITY.txt"
REPORT = "docs-v2/engineering/CRJ-01-DYNAMIC-WORLD-ADAPTATION.md"
PREREGISTRATION = "docs-v2/engineering/CRJ-01-DYNAMIC-WORLD-ADAPTATION-PREREGISTRATION.md"
ROADMAP = "docs-v2/governance/ROADMAP.md"
STATE = "docs-v2/governance/PROJECT-STATE.md"
CATALOGUE = "docs-v2/engineering/TEST-CATALOGUE.yml"

# The files the manifest pins. The frozen author artefacts are here ON PURPOSE: a freeze that
# does not cover the thing that consumes it is not a freeze. So are the production files the
# wave changed — the shared sources are pinned by THIS wave's manifest, and the PREDECESSOR
# wave's baseline manifest keeps pinning their pre-wave bytes.
PINNED = [
    # the frozen author artefacts
    "matrix-core/src/test/resources/crj01-dwa/w1-world.json",
    "matrix-core/src/test/resources/crj01-dwa/w2-world.json",
    "matrix-core/src/test/resources/crj01-dwa/dwa-families-v1.json",
    "matrix-core/src/test/resources/crj01-dwa/dwa-evaluation-instrument-v1.json",
    # the mechanism
    "matrix-core/src/main/java/io/matrix/cognitive/WorldAdaptationEvent.java",
    "matrix-core/src/main/java/io/matrix/cognitive/WorldAdaptationPolicy.java",
    "matrix-core/src/main/java/io/matrix/cognitive/WorldAdaptationMechanism.java",
    # the shared production files the wave changed
    "matrix-core/src/main/java/io/matrix/cognitive/CognitiveStore.java",
    "matrix-core/src/main/java/io/matrix/cognitive/CognitiveKernel.java",
    "matrix-core/src/main/java/io/matrix/cognitive/CognitiveService.java",
    "matrix-core/src/main/java/io/matrix/cognitive/WorldModelRevision.java",
    "matrix-core/src/main/java/io/matrix/cognitive/microworld/MicroWorldEnvironment.java",
    "matrix-core/src/main/java/io/matrix/cognitive/MicroWorldCodec.java",
    # the gate and the measurement
    "matrix-core/src/test/java/io/matrix/cognitive/DynamicWorldAdaptationServedTest.java",
    "matrix-core/src/test/java/io/matrix/cognitive/DwaMeasuredRowsTest.java",
    "matrix-core/src/test/java/io/matrix/crj/dwa/DwaWorldSpec.java",
    "matrix-core/src/test/java/io/matrix/crj/dwa/SpecDrivenWorld.java",
    "matrix-core/src/test/java/io/matrix/crj/dwa/DwaFamilyCatalogue.java",
    "matrix-core/src/test/java/io/matrix/crj/dwa/DwaEvaluationInstrument.java",
    "matrix-core/src/test/java/io/matrix/crj/dwa/DwaOracle.java",
    # the documents
    "docs-v2/engineering/CRJ-01-DYNAMIC-WORLD-ADAPTATION-PREREGISTRATION.md",
    "docs-v2/engineering/CRJ-01-DYNAMIC-WORLD-ADAPTATION.md",
    "docs-v2/engineering/CRJ-01-DYNAMIC-WORLD-ADAPTATION-DESIGN.md",
    # the retained evidence
    f"{EVIDENCE}/CRJ-01-DWA-REPRODUCTION-green.xml",
    f"{EVIDENCE}/CRJ-01-DWA-REPRODUCTION-red.xml",
    f"{EVIDENCE}/CRJ-01-DWA-ROWS.json",
    f"{IDENTIFIABILITY}",
    f"{EVIDENCE}/README.md",
    f"{EVIDENCE}/REVIEW-1.md",
    f"{EVIDENCE}/REVIEW-2.md",
    # the drift instruments themselves (R3): an unpinned instrument is a hole in the very
    # mechanism the wave relies on.
    "scripts/dwa-retain.py",
    "scripts/dwa-identifiability.py",
    "scripts/wmr-retain.py",
]

# The artefacts that carry the WAVE'S OWN published figures. The report and the canonical
# registers must agree with the retained XMLs, or the wave is not verified. The
# PREREGISTRATION is NOT here: it was written BEFORE the run, and a preregistration that
# carries the result is not a preregistration.
FIGURES = (REPORT, ROADMAP, STATE)


def digest(path: pathlib.Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def manifest_entries(path: pathlib.Path) -> dict:
    entries = {}
    for line in path.read_text().split("\n"):
        line = line.strip()
        if not line or line.startswith("#") or "  " not in line:
            continue
        value, name = line.split("  ", 1)
        entries[name] = value
    return entries


def write_manifest() -> int:
    lines = [
        "# CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the evidence manifest",
        "#",
        "# Every artefact of the wave, with the SHA-256 that pins it.",
        "#",
        "# Verify with:  sha256sum -c MANIFEST.sha256   (run from the repository root)",
        "#",
        "# THIS MANIFEST IS WRITTEN BY scripts/dwa-retain.py --write. It is never hand-edited:",
        "# a hand-edited manifest is a manifest nobody can check.",
        "#",
        "# The predecessor wave's own manifest, MANIFEST.sha256 under crj01-wmr, keeps pinning",
        "# the WMR wave's artefacts. The wave that followed WMR re-pinned the digests of the",
        "# SHARED production files there — because the files legitimately changed — and it did",
        "# NOT touch the WMR report's findings. The BASELINE manifest of that wave keeps the",
        "# pre-wave bytes, so the historical pin check is still a check.",
        "",
    ]
    for name in PINNED:
        target = ROOT / name
        if not target.exists():
            print(f"the artefact {name} does not exist")
            return 1
        lines.append(f"{digest(target)}  {name}")
    (ROOT / MANIFEST).write_text("\n".join(lines) + "\n")
    print(f"the manifest now pins {len(PINNED)} artefact(s)")
    return 0


def xml_counts(path: pathlib.Path) -> dict:
    import xml.etree.ElementTree as ET

    root = ET.parse(path).getroot()
    return {
        "tests": int(root.get("tests") or 0),
        "failures": int(root.get("failures") or 0),
        "errors": int(root.get("errors") or 0),
        "skipped": int(root.get("skipped") or 0),
    }


def check_manifest(problems: list) -> None:
    manifest = ROOT / MANIFEST
    if not manifest.exists():
        problems.append(f"the manifest {MANIFEST} does not exist")
        return
    entries = manifest_entries(manifest)
    for name in PINNED:
        if name not in entries:
            problems.append(f"the manifest does not cover {name}")
            continue
        target = ROOT / name
        if not target.exists():
            problems.append(f"the artefact {name} does not exist")
            continue
        actual = digest(target)
        if target.stat().st_size == 0:
            problems.append(f"the artefact {name} is EMPTY — a manifest may not certify a "
                            f"zero-length file as a review or a piece of evidence")
        if actual != entries[name]:
            problems.append(f"the digest of {name} drifted: the manifest says "
                            f"{entries[name]} and the file is {actual}")
    for name in entries:
        if name not in PINNED:
            problems.append(f"the manifest covers {name}, which the retention step does not "
                            f"know about — the manifest and the script have diverged")


def check_counts(problems: list):
    """The GREEN and the RED counts, re-derived from the retained XMLs."""
    green = xml_counts(ROOT / GREEN)
    red = xml_counts(ROOT / RED)
    if green["failures"] or green["errors"]:
        problems.append(f"the retained GREEN XML carries {green['failures']} failure(s) and "
                        f"{green['errors']} error(s) — it is not a green run")
    if red["failures"] == 0:
        problems.append("the retained RED XML carries no failure — a RED that stops failing is "
                        "not a RED")
    expected_green = f"{green['tests']} tests, 0 failures"
    expected_red = f"{red['tests']} tests, {red['failures']} failures"
    for document in FIGURES:
        text = (ROOT / document).read_text()
        if expected_green not in text:
            problems.append(f"{document} does not carry the re-derived GREEN figure "
                            f"'{expected_green}'")
        if expected_red not in text:
            problems.append(f"{document} does not carry the re-derived RED figure "
                            f"'{expected_red}'")
        # The STALE check is scoped to THIS wave's own gate: a document may legitimately
        # carry the PREDECESSOR wave's figure ("24 tests, 0 failures" is the WMR gate's),
        # so a bare number is not evidence of staleness. What must not happen is a figure
        # with THIS gate's test count and a failure count that is neither the GREEN one nor
        # the RED one.
        if document == REPORT:
            for match in re.finditer(r"(?<![0-9])(\d+) tests, (\d+) failures", text):
                if int(match.group(1)) != green["tests"]:
                    continue
                if int(match.group(2)) not in (0, red["failures"]):
                    problems.append(f"{document} carries the STALE figure "
                                    f"'{match.group(0)}'")
    catalogue = (ROOT / CATALOGUE).read_text()
    if "SCOPE-CRJ01-DYNAMIC-WORLD-ADAPTATION\n" not in catalogue:
        problems.append("the test catalogue does not carry the scope "
                        "SCOPE-CRJ01-DYNAMIC-WORLD-ADAPTATION")
    if "SCOPE-CRJ01-DYNAMIC-WORLD-ADAPTATION-RED\n" not in catalogue:
        problems.append("the test catalogue does not carry the scope "
                        "SCOPE-CRJ01-DYNAMIC-WORLD-ADAPTATION-RED")
    if f"methods_executed: {green['tests']}" not in catalogue:
        problems.append(f"the test catalogue does not carry the re-derived GREEN method count "
                        f"{green['tests']}")
    if f"failed: {red['failures']}" not in catalogue:
        problems.append(f"the test catalogue does not carry the re-derived RED failure count "
                        f"{red['failures']}")
    return green, red


def check_rows(problems: list) -> dict:
    """The PER-WORLD measurement, re-derived from the retained rows."""
    rows = json.loads((ROOT / ROWS).read_text())
    measured = rows.get("rows") or []
    if not measured:
        problems.append("the retained rows carry no row")
        return {}
    worlds = sorted({row["world_id"] for row in measured})
    arms = sorted({row["arm"] for row in measured})
    switching = [row for row in measured if row["world_switches_rule"]]
    unchanged = [row for row in measured if not row["world_switches_rule"]]
    established = [row for row in switching if row["epoch_established"]]
    # The DISABLED arms are TWO comparators, each with its own enabled counterpart:
    #   C           (the world silent)      against B           (the world silent)
    #   C-ANNOUNCED (the world announces)   against A           (the world announces)
    # Pooling them without saying so is how a report ends up with a number that no single
    # row supports, so both the per-comparator and the pooled counts are derived.
    comparators = {"C": "B", "C-ANNOUNCED": "A"}
    disabled = [row for row in switching if row["arm"] in comparators]
    enabled = [row for row in switching if row["arm"] in comparators.values()]
    disabled_incorrect = sum(row["reserved_after"]["incorrect"] for row in disabled)
    enabled_incorrect = sum(row["reserved_after"]["incorrect"] for row in enabled)
    per_comparator = {}
    for disabled_arm, enabled_arm in comparators.items():
        arm_rows = [row for row in disabled if row["arm"] == disabled_arm]
        other = [row for row in enabled if row["arm"] == enabled_arm]
        per_comparator[disabled_arm] = {
            "disabled_incorrect": sum(row["reserved_after"]["incorrect"] for row in arm_rows),
            "enabled_incorrect": sum(row["reserved_after"]["incorrect"] for row in other),
            "worlds_with_wrong": len([row for row in arm_rows
                                      if row["reserved_after"]["incorrect"] > 0]),
            "worlds": len({row["world_id"] for row in arm_rows}),
        }
    disabled_worlds_with_wrong = [row["world_id"] for row in disabled
                                  if row["reserved_after"]["incorrect"] > 0]
    # A FALSE ALERT is a discrepancy that was never confirmed as an establishment. A FALSE
    # ESTABLISHED CHANGE is an epoch established in an arm whose world did not change or
    # whose only disturbance was a fault. The two numbers are NOT the same and must not be
    # confused.
    false_alerts = sum(int(row.get("false_detections") or 0) for row in measured)
    false_established = 0
    for row in measured:
        if not row["epoch_established"]:
            continue
        if not row["world_switches_rule"] or row["world_fault"] != "NONE":
            false_established += 1
    # The ACTUAL probes every arm spends, and the LEDGER count of the investigation
    # discriminations. The investigation probes REPLACE learning probes, so the total is
    # the same in every arm and the cost is NOT a difference of two probe counts.
    probes = sorted({int(row["probes_during_journey"]) for row in measured})
    investigation_costs = {row["world_id"]: row["investigation_discrimination_probes"]
                            for row in enabled if row["arm"] == "B"}
    faults = [row for row in measured if row["world_fault"] != "NONE"]

    # The DENOMINATORS: the requests every arm receives and the observations every arm
    # produces. The request stream is 2 rounds x (6 learning + 2 reserved) and the
    # observations are one per world probe.
    learning = int(measured[0].get("learning_instances") or 0)
    reserved = 2
    rounds = 2
    reserved_probes = sum(int(row.get("reserved_request_probes") or 0) for row in measured)
    reserved_ledger = sum(int(row.get("reserved_request_ledger_writes") or 0)
                          for row in measured)
    if reserved_probes or reserved_ledger:
        problems.append(f"the RESERVED path was not inert: {reserved_probes} probe(s) and "
                        f"{reserved_ledger} ledger write(s) happened inside a reserved "
                        f"request. The wave's own falsifier F7 is FIRED.")
    figures = {
        "rows": len(measured),
        "worlds": len(worlds),
        "arms": len(arms),
        "switching_arms": len(switching),
        "unchanged_arms": len(unchanged),
        "established_arms": len(established),
        "disabled_incorrect": disabled_incorrect,
        "enabled_incorrect": enabled_incorrect,
        "disabled_worlds_with_wrong": len(disabled_worlds_with_wrong),
        "per_comparator": per_comparator,
        "false_alerts": false_alerts,
        "false_established": false_established,
        "probes": probes,
        # rounds x learning learning requests, and EVERY reserved instance is asked after
        # EVERY one of them: rounds x learning x (1 + reserved).
        "requests_per_arm": rounds * learning * (1 + reserved),
        "observations_per_arm": probes[0],
        "delays": {row["world_id"]: row["detection_delay_observations"]
                   for row in enabled if row["arm"] == "B"},
        "costs": {row["world_id"]: row["investigation_discrimination_probes"]
                  for row in enabled if row["arm"] == "B"},
    }
    text = (ROOT / REPORT).read_text()
    expected = [
        f"{figures['rows']} measured rows",
        f"in 2 of 2 worlds",
        f"{figures['established_arms']} of {figures['switching_arms']} switching arms",
        # the POOLED disabled count and the per-comparator count are BOTH required, so a
        # report that quotes one of them and not the other fails.
        f"{figures['disabled_incorrect']} incorrect reserved forecast",
        f"{figures['enabled_incorrect']} incorrect reserved forecast",
        f"{figures['disabled_worlds_with_wrong']} of {figures['worlds']} worlds",
        f"{figures['false_alerts']} false ALERTS",
        f"{figures['false_established']} false ESTABLISHED changes",
        # the ACTUAL probes every arm spends, and the request/observation denominators
        f"**{figures['probes'][0]}** in every",
        f"**{figures['requests_per_arm']} requests** per",
        f"**{figures['observations_per_arm']} observations**",
        # the attribution that was NOT executed
        "same-observation-sequence attribution is **NOT EXECUTED**",
    ]
    for figure in expected:
        if figure not in text:
            problems.append(f"{REPORT} does not carry the re-derived figure '{figure}'")
    for arm, comparator in figures["per_comparator"].items():
        figure = (f"{comparator['disabled_incorrect']} incorrect reserved forecast per "
                  f"comparator")
        if figure not in text:
            problems.append(f"{REPORT} does not carry the re-derived per-comparator figure "
                            f"'{figure}'")
        if f"{comparator['worlds_with_wrong']} of {comparator['worlds']} worlds" not in text:
            problems.append(f"{REPORT} does not carry the re-derived per-comparator figure "
                            f"'{comparator['worlds_with_wrong']} of {comparator['worlds']} "
                            f"worlds' for the comparator {arm}")
    for world, delay in figures["delays"].items():
        if delay < 0:
            continue
        if f"{world}: {delay} observation" not in text:
            problems.append(f"{REPORT} does not carry the re-derived detection delay "
                            f"'{world}: {delay} observation'")
    for world, cost in figures["costs"].items():
        if f"{world}: {cost} probe" not in text:
            problems.append(f"{REPORT} does not carry the re-derived investigation cost "
                            f"'{world}: {cost} probe'")
    return figures


def check_corner_counts(problems: list) -> dict:
    """The corner counts, re-derived from the frozen world specifications.

    <p>A figure that a human typed into the report and that no instrument re-derives is
    exactly the class of defect the predecessor wave's review found, so the counts are
    computed here from the frozen truth tables.</p>

    :param problems: the list the defects are appended to
    :return the counts per world
    """
    counts = {}
    for world, path in (("dwa-w1", "matrix-core/src/test/resources/crj01-dwa/w1-world.json"),
                        ("dwa-w2", "matrix-core/src/test/resources/crj01-dwa/w2-world.json")):
        specification = json.loads((ROOT / path).read_text())
        first = specification.get("rule_first") or {}
        second = specification.get("rule_second") or {}
        differing = 0
        for key, value in (first.get("truth_table") or {}).items():
            if (second.get("truth_table") or {}).get(key) != value:
                differing += 1
        counts[world] = differing
    text = (ROOT / REPORT).read_text()
    figure = "the two worlds differing at {w1} and {w2} corners".format(
        w1=counts["dwa-w1"], w2=counts["dwa-w2"])
    if figure not in text:
        problems.append(f"{REPORT} does not carry the re-derived figure '{figure}'")
    return counts


def check_rows_against_the_build(problems: list) -> None:
    """The retained rows must be what the last test run produced (F-11).

    <p>The rows are written into the BUILD directory by the measurement and copied into the
    evidence directory by the retention step. If the copy ever drifts from what the test
    produces, the published numbers are a hand transcription — and nothing would say so.</p>

    :param problems: the list the defects are appended to
    """
    produced = ROOT / "matrix-core/build/dynamic-world-adaptation/CRJ-01-DWA-ROWS.json"
    if not produced.exists():
        return
    if produced.read_bytes() != (ROOT / ROWS).read_bytes():
        problems.append("the retained rows are NOT what the last test run produced: the "
                        "build tree and the evidence directory differ")


def check_identifiability(problems: list) -> list:
    """The structural blockers, re-derived from the retained identifiability output."""
    text = (ROOT / IDENTIFIABILITY).read_text()
    blockers = [line.strip("- ").strip() for line in text.split("\n")
                if line.strip().startswith("- ")]
    if not blockers:
        problems.append("the retained identifiability output carries no blocker")
        return []
    report = (ROOT / REPORT).read_text()
    for blocker in blockers:
        if blocker not in report:
            problems.append(f"{REPORT} does not carry the re-derived structural blocker "
                            f"'{blocker}'")
    return blockers


def check_predecessor(problems: list) -> bool:
    """The predecessor wave's own evidence must still verify."""
    script = ROOT / "scripts/wmr-retain.py"
    if not script.exists():
        problems.append("the predecessor wave's retention script does not exist")
        return False
    completed = subprocess.run([sys.executable, str(script), "--check"],
                                capture_output=True, text=True, cwd=str(ROOT))
    if completed.returncode != 0:
        problems.append("the predecessor wave's retention check FAILS — this wave's changes to "
                        "the shared production files invalidated the historical pin checks")
        return False
    return True


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--write", action="store_true",
                       help="re-pin the manifest from the files")
    group.add_argument("--check", action="store_true",
                       help="verify the manifest and re-derive the published figures")
    arguments = parser.parse_args()

    if arguments.write:
        return write_manifest()

    problems: list = []
    check_manifest(problems)
    green, red = check_counts(problems)
    figures = check_rows(problems)
    check_rows_against_the_build(problems)
    corners = check_corner_counts(problems)
    blockers = check_identifiability(problems)
    predecessor = check_predecessor(problems)

    print("CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the verification of the wave's evidence")
    if green:
        print(f"  the retained GREEN run: {green['tests']} tests, {green['failures']} failures, "
              f"{green['errors']} errors")
    if red:
        print(f"  the retained RED run:   {red['tests']} tests, {red['failures']} failures")
    if figures:
        print(f"  the retained rows:      {figures['rows']} rows, {figures['worlds']} worlds, "
              f"{figures['arms']} arms")
        print(f"  the epoch was established in {figures['established_arms']} of "
              f"{figures['switching_arms']} switching arms")
        print(f"  the disabled arms asserted {figures['disabled_incorrect']} incorrect reserved "
              f"forecast(s); the enabled arms asserted {figures['enabled_incorrect']}")
        print(f"  the false ALERTS (discrepancies never confirmed): {figures['false_alerts']}")
        print(f"  the false ESTABLISHED changes: {figures['false_established']}")
        print(f"  the world probes per arm: {figures['probes']}")
        print(f"  the requests per arm: {figures['requests_per_arm']}")
    for blocker in blockers:
        print(f"  the structural blocker: {blocker}")
    print(f"  the predecessor wave's evidence still verifies: {predecessor}")
    if problems:
        print(f"  the defects: {len(problems)}")
        for problem in problems:
            print(f"    {problem}")
        print("  the exit code: 1")
        return 1
    print("  the defects: 0 — the manifest verifies and every published figure re-derives")
    print("  the exit code: 0")
    return 0


if __name__ == "__main__":
    sys.exit(main())
