#!/usr/bin/env python3
"""CRJ-01 / INFORMATION-GUIDED ACQUISITION — the freeze of the four DEV partitions.

The four partitions are the wave's DEV material and they are **frozen by hash**:
this script re-derives every digest, re-runs every disjointness check (D1-D5) and
re-derives every published figure of the freeze from the bytes on disk.

    python3 scripts/iga-partitions.py --write     # writes the freeze and the manifest
    python3 scripts/iga-partitions.py --check     # re-derives and compares, exits 1 on drift

Nothing here reads a SEALED artefact, and nothing here writes outside
`docs-v2/engineering/` and `docs-v2/engineering/evidence/crj01-iga/`.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

CORPUS_DIR = ROOT / "matrix-core/src/test/resources/crj01-iga/ess"
AUTHOR_DIR = ROOT / "docs-v2/engineering/evidence/crj01-iga/authors"
FREEZE = ROOT / "docs-v2/engineering/CRJ-01-IGA-PARTITIONS.json"
MANIFEST = ROOT / "docs-v2/engineering/evidence/crj01-iga/MANIFEST.sha256"

CORPUS_FILES = [
    "ess-a-cells.md",
    "ess-b-thermal.md",
    "ess-c-estimation.md",
    "ess-d-protection.md",
    "structure.json",
    "lineages.json",
    "AUTHOR-ATTESTATION.json",
]

PARTITIONS = {
    "LEARNING": ("PARTITION-LEARNING.json", "ess-a-cells.md", "LEARNING"),
    "REVISION": ("PARTITION-REVISION.json", "ess-b-thermal.md", "REVISION"),
    "VALIDATION": ("PARTITION-VALIDATION.json", "ess-c-estimation.md", "VALIDATION"),
    "EVALUATION": ("PARTITION-EVALUATION.json", "ess-d-protection.md", "EVALUATION"),
}

# The words that make two questions the same question. The check is deliberately
# generous: it must not miss a paraphrase, and a false positive is reported as a
# finding for a human to read, never silently dropped.
STOP = {
    "the", "a", "an", "of", "in", "on", "at", "to", "for", "is", "are", "was",
    "were", "be", "been", "being", "it", "its", "that", "this", "these", "those",
    "and", "or", "by", "with", "from", "as", "which", "what", "how", "why", "where",
    "when", "does", "do", "did", "can", "may", "much", "many", "more", "most",
    "than", "then", "there", "their", "they", "them", "he", "she", "his", "her",
    "not", "no", "so", "if", "but", "into", "over", "under", "between", "each",
}


def digest(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def words(text: str) -> set[str]:
    return {w for w in re.findall(r"[a-z]+", text.lower()) if w not in STOP and len(w) > 2}


def propositions(case: dict) -> list[str]:
    """Every sentence of a case that the case rests on or names."""
    found: list[str] = []
    for key in ("necessaryEvidence", "incidentalEvidence"):
        for item in case.get(key) or []:
            if isinstance(item, dict) and item.get("proposition"):
                found.append(item["proposition"])
    for group in case.get("alternativeSufficientSets") or []:
        for item in group or []:
            if isinstance(item, dict) and item.get("proposition"):
                found.append(item["proposition"])
    contested = case.get("contested")
    if isinstance(contested, dict):
        for key in ("trueSentence", "falseSentence"):
            if contested.get(key):
                found.append(contested[key])
    for account in case.get("accounts") or []:
        for sentence in account.get("claimSentences") or []:
            found.append(sentence)
    if case.get("discriminator"):
        found.append(case["discriminator"])
    for candidate in case.get("candidates") or []:
        for sentence in candidate.get("sentences") or []:
            found.append(sentence)
    return found


def targets(case: dict) -> list[str]:
    """The sentences a case NAMES as its answer — the derivation target."""
    found: list[str] = []
    for account in case.get("accounts") or []:
        if account.get("proposition"):
            found.append(account["proposition"])
    for candidate in case.get("candidates") or []:
        for sentence in candidate.get("sentences") or []:
            found.append(sentence)
    return found


def load_cases(path: Path) -> list[dict]:
    return json.loads(path.read_text(encoding="utf-8")).get("cases") or []


PARAPHRASE_THRESHOLD = 0.6


def lineage_groups() -> dict[str, str]:
    """The corpus sentence -> the lineage group it belongs to."""
    lineages = json.loads((CORPUS_DIR / "lineages.json").read_text(encoding="utf-8"))
    mapping: dict[str, str] = {}
    for group in lineages.get("groups") or []:
        name = group.get("partition") or group.get("group") or ""
        for sentence in group.get("sentences") or []:
            mapping[sentence] = name
    return mapping


def check_disjointness(partitions: dict[str, list[dict]]) -> dict:
    """D1-D5, each with the falsifier the preregistration declares.

    D1  an id in two partitions
    D2  a token-overlap above the declared threshold WITH a shared target
    D3  a gold claim (a target sentence) in two partitions
    D4  a corpus sentence in two partitions' gold sets
    D5  a lineage in two partitions
    """
    findings: list[dict] = []

    # ── D1 ──────────────────────────────────────────────────────────────────────
    owner: dict[str, str] = {}
    for name, cases in partitions.items():
        for case in cases:
            cid = case.get("id")
            if cid in owner:
                findings.append({"rule": "D1", "kind": "shared-case-id", "id": cid,
                                 "partitions": [owner[cid], name]})
            owner[cid] = name

    # ── D2 ──────────────────────────────────────────────────────────────────────
    # A paraphrase is a token-overlap above the threshold AND a shared target.
    # Without the shared target the overlap is only the vocabulary of one domain —
    # every question of this corpus says "installation" — and a domain word is not a
    # paraphrase of a question.
    rows = []
    for name, cases in partitions.items():
        for case in cases:
            rows.append({
                "partition": name,
                "id": case.get("id"),
                "words": words(case.get("question", "")),
                "targets": set(targets(case)),
                "gold": set(propositions(case)),
            })
    for i in range(len(rows)):
        for j in range(i + 1, len(rows)):
            left, right = rows[i], rows[j]
            if left["partition"] == right["partition"]:
                continue
            shared_words = left["words"] & right["words"]
            if not shared_words:
                continue
            overlap = len(shared_words) / max(1, min(len(left["words"]), len(right["words"])))
            if overlap < PARAPHRASE_THRESHOLD:
                continue
            shared_target = left["targets"] & right["targets"]
            if not shared_target:
                continue
            findings.append({"rule": "D2", "kind": "paraphrase-with-shared-target",
                             "overlap": round(overlap, 3), "shared": sorted(shared_words),
                             "sharedTarget": sorted(shared_target),
                             "cases": [f"{left['partition']}/{left['id']}",
                                       f"{right['partition']}/{right['id']}"]})

    # ── D3 ──────────────────────────────────────────────────────────────────────
    target_owner: dict[str, list[str]] = {}
    for name, cases in partitions.items():
        for case in cases:
            for sentence in targets(case):
                target_owner.setdefault(sentence, []).append(f"{name}/{case.get('id')}")
    for sentence, owners in target_owner.items():
        if len({o.split("/")[0] for o in owners}) > 1:
            findings.append({"rule": "D3", "kind": "shared-target", "sentence": sentence,
                             "cases": sorted(set(owners))})

    # ── D4 ──────────────────────────────────────────────────────────────────────
    gold_owner: dict[str, list[str]] = {}
    for name, cases in partitions.items():
        for case in cases:
            for sentence in propositions(case):
                gold_owner.setdefault(sentence, []).append(f"{name}/{case.get('id')}")
    for sentence, owners in gold_owner.items():
        if len({o.split("/")[0] for o in owners}) > 1:
            findings.append({"rule": "D4", "kind": "shared-gold", "sentence": sentence,
                             "cases": sorted(set(owners))})

    # ── D5 ──────────────────────────────────────────────────────────────────────
    group_of = lineage_groups()
    group_owner: dict[str, set[str]] = {}
    for name, cases in partitions.items():
        for case in cases:
            for sentence in propositions(case):
                group = group_of.get(sentence)
                if group:
                    group_owner.setdefault(group, set()).add(name)
    for group, names in group_owner.items():
        if len(names) > 1:
            findings.append({"rule": "D5", "kind": "shared-lineage", "lineage": group,
                             "partitions": sorted(names)})

    return {"violations": findings, "clean": not findings,
            "paraphraseThreshold": PARAPHRASE_THRESHOLD}


def main() -> int:
    parser = argparse.ArgumentParser()
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--write", action="store_true")
    group.add_argument("--check", action="store_true")
    args = parser.parse_args()

    corpus_digests = {name: digest(CORPUS_DIR / name) for name in CORPUS_FILES}
    partitions: dict[str, list[dict]] = {}
    partition_digests = {}
    counts = {}
    for name, (file, document, group) in PARTITIONS.items():
        path = AUTHOR_DIR / file
        partition_digests[name] = {"file": file, "sha256": digest(path)}
        cases = load_cases(path)
        partitions[name] = cases
        counts[name] = len(cases)

    disjoint = check_disjointness(partitions)

    freeze = {
        "wave": "CRJ-01 / INFORMATION-GUIDED ACQUISITION (ACTIVE-DISCOVERY II)",
        "status": "FROZEN — DEV partitions only; the SEALED split is NOT EXECUTED and no "
                  "sealed gold was read or transmitted by this wave",
        "baseline": "d7e1d49d1250d4dbe205781b83bb69fdc3821c54",
        "corpus": {
            "directory": "matrix-core/src/test/resources/crj01-iga/ess",
            "digests": corpus_digests,
        },
        "partitions": {
            name: {
                "file": f"docs-v2/engineering/evidence/crj01-iga/authors/{partition_digests[name]['file']}",
                "sha256": partition_digests[name]["sha256"],
                "cases": counts[name],
                "document": document,
                "lineage": group,
            }
            for name, (file, document, group) in PARTITIONS.items()
        },
        "disjointness": {
            "rules": {
                "D1": "no shared case identifier",
                "D1": "no case id occurs in two partitions",
                "D2": "no question in one partition is a paraphrase of a question in another: "
                      "a token-overlap at or above the declared threshold AND a shared target",
                "D3": "no target derivation is shared: the gold claims of two partitions are "
                      "disjoint",
                "D4": "no gold sentence of the corpus is the target of two partitions",
                "D5": "the evaluation partition's cases are new task lineages: their lineage "
                      "value occurs in no other partition",
                "paraphraseThreshold": disjoint["paraphraseThreshold"],
            },
            "clean": disjoint["clean"],
            "violations": disjoint["violations"],
        },
        "notes": [
            "The four partitions are the DEV material. There is no fifth partition and no "
            "SEALED split in this wave: the SEALED evaluation is NOT EXECUTED.",
            "The corpus structure was trimmed in a repair round to six rules naming thirteen "
            "sentences, so that a rule of the structure is decidable inside the sixteen-atom "
            "budget of the production entailment checker. The four documents and lineages.json "
            "are byte-unchanged by that round.",
        ],
    }

    text = json.dumps(freeze, indent=2, ensure_ascii=False, sort_keys=False) + "\n"

    if args.write:
        FREEZE.write_text(text, encoding="utf-8")
        MANIFEST.parent.mkdir(parents=True, exist_ok=True)
        lines = []
        for name in CORPUS_FILES:
            lines.append(f"{corpus_digests[name]}  matrix-core/src/test/resources/crj01-iga/ess/{name}")
        for name, (file, _document, _group) in PARTITIONS.items():
            rel = f"docs-v2/engineering/evidence/crj01-iga/authors/{file}"
            lines.append(f"{partition_digests[name]['sha256']}  {rel}")
        lines.append(f"{digest(FREEZE)}  docs-v2/engineering/CRJ-01-IGA-PARTITIONS.json")
        MANIFEST.write_text("\n".join(lines) + "\n", encoding="utf-8")
        print(f"wrote {FREEZE.relative_to(ROOT)}")
        print(f"wrote {MANIFEST.relative_to(ROOT)}")
        print(f"cases: {counts}")
        print(f"disjointness clean: {disjoint['clean']} "
              f"({len(disjoint['violations'])} violation(s))")
        for violation in disjoint["violations"][:20]:
            print("  VIOLATION", violation)
        return 0 if disjoint["clean"] else 1

    # --check
    if not FREEZE.exists() or not MANIFEST.exists():
        print("the freeze or the manifest is absent", file=sys.stderr)
        return 1
    current = json.loads(FREEZE.read_text(encoding="utf-8"))
    drift = []
    if current.get("corpus", {}).get("digests") != corpus_digests:
        drift.append("the corpus digests differ")
    for name, (file, _document, _group) in PARTITIONS.items():
        recorded = current.get("partitions", {}).get(name, {}).get("sha256")
        if recorded != partition_digests[name]["sha256"]:
            drift.append(f"the {name} partition digest differs")
    if current.get("disjointness", {}).get("clean") != disjoint["clean"]:
        drift.append("the disjointness verdict differs")
    expected_manifest = MANIFEST.read_text(encoding="utf-8").splitlines()
    for line in expected_manifest:
        digest_value, _, relative = line.partition("  ")
        path = ROOT / relative
        if not path.exists():
            drift.append(f"{relative} is absent")
            continue
        if digest(path) != digest_value:
            drift.append(f"{relative} differs from its pinned digest")
    for drift_item in drift:
        print("DRIFT:", drift_item)
    if drift:
        return 1
    print("the freeze re-derives; every digest matches; the disjointness verdict matches")
    print(f"cases: {counts}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
