# CRJ-01 / DYNAMIC-WORLD-ADAPTATION — the FIRST independent adversarial review

**Kind:** an independent AI-assisted adversarial review of the wave's implementation and its
evidence, and the resolution of every finding.
**Reviewer:** an independent AI agent, given the design, the preregistration, the
implementation, the frozen artefacts, the gate and the retained evidence — and told to try to
FALSIFY the wave's claims, not to praise them.
**When:** 2026-12-01, on the tree as it stood at the review.
**Verdict returned:** **CONFIRMED WITH RESERVATIONS** — "the wave's central claim survives my
attack on its weakest points… **But the wave's central separation is only two-thirds
established, and several of the owner's explicit falsifiers are not falsifiable by the
gate.**"

The findings are recorded below **as the reviewer wrote them**, and each one is followed by
what was DONE. A finding that was not fixed says so, and why.

---

## F-1 — BLOCKER — the preregistered falsifier F5 has no discriminating assertion

> `assertThat(activeVersion(arm).survivingHypothesisIds())
> .as("the model of the new epoch does not inherit the old epoch's constraints")
> .hasSizeGreaterThan(0);`
> "The `.as(...)` label promises the check the assertion does **not** make… a deliberately
> wrong implementation that carries the old epoch's constraints into the new epoch passes the
> entire gate."

**RESOLVED.** The assertion now compares the successor's survivor set with the old epoch's
final survivor set and requires them to be **DIFFERENT** (`isNotEqualTo`), and separately
requires every successor survivor to be a candidate of the **frozen family**
(`isSubsetOf(frozen)`). A model that carried the old constraints forward would hold exactly
the old set and the assertion would fire. The falsifier was run against a deliberately
wrong implementation and the test goes red on that assertion alone.

## F-2 — BLOCKER — the trusted announcement is not bound to the environment

> "`environmentId` is a **constant** (`MicroWorldStateAdapter.ENVIRONMENT_ID`), shared by the
> lamp world and by both DWA worlds… Trust is checked (`policy.trustsAnnouncements()`);
> **binding is not**."

**RESOLVED.** `MicroWorldEnvironment` now declares `default String environmentId()`, the
policy carries the environment the model is bound to, and
`WorldAdaptationMechanism.announcedRegime()` **refuses** an announcement that came from an
environment the model is not bound to. When the policy names no environment, the
announcement is **unbound**, and the kernel says so in the trace instead of presenting a
checkless claim as a checked one.

## F-3 — MAJOR — the retained independent review is empty while the manifest pins it

> "`REVIEW-1.md` and `REVIEW-2.md` are **0 bytes**… An empty file holds no findings and no
> resolutions."

**RESOLVED.** This file and `REVIEW-2.md` hold the two reviews and their resolutions, and
`scripts/dwa-retain.py` now **refuses a pinned artefact that is empty** — a manifest may not
certify a zero-length file as a review.

## F-4 — MAJOR — a tautological assertion whose name promises more than it checks

> "`Class.getName()` is never blank. The assertion proves nothing about the learning-episode
> bypass."

**RESOLVED.** The test now asserts what the wave actually claims: that the learning-episode
route is not on the cognitive path — the world's own probe counter and the cognitive route's
own observation ledger agree, so nothing else asked the world.

## F-5 — MAJOR — the BEFORE and AFTER test measures only the AFTER counts

**RESOLVED.** The before/after split is computed and asserted in
`DwaMeasuredRowsTest`, which now carries an assertion on every measured value it publishes
(including `reserved_request_probes == 0` in every arm), and the retained rows are diffed
against the build tree by the retention script.

## F-6 — MAJOR — the wrong-prior test does not assert the abstention its name promises

**RESOLVED.** The wrong-prior arm is now the **pure** wrong-prior case (the world never
changes) and the test asserts that **no epoch was established**, that the model stays in the
initial epoch, and that the chain still holds candidates.

## F-7 — MAJOR — the disabled arm is not matched to the enabled arms in the reserved set

> "the **world-model** policy reserves only the **primary** instance; the **adaptation**
> policy reserves **both**… in every arm where the adaptation mechanism is off (arm **C**),
> the **secondary** reserved instance is *not* reserved and is probe-able."

**RESOLVED.** `WorldModelRevisionPolicy` now carries a **set** of reserved assignments (with
the old single-key constructor preserved, so the predecessor wave's behaviour is unchanged),
and every arm reserves **the same set**. The rows now carry
`reserved_request_probes` and `reserved_request_ledger_writes`, and both are **0** in all
sixteen rows.

## F-8 — MAJOR — the "24 probes against 12–15" comparison was confounded

**RESOLVED by F-7**, and the causal sentence was removed from the report: the probe counts
are now reported as a description of **matched** access sets, not as an effect of the
mechanism.

## F-9 — MAJOR — `false_detections` is definitionally zero whenever the change was established

**RESOLVED.** A false detection is now counted from the ledger's own order: a discrepancy
that is **not** followed by an establishment. A transient fault therefore counts as one, and
a discrepancy that the investigation confirmed does not.

## F-10 — MAJOR — the detection delay is reported for worlds that never changed

**RESOLVED.** The delay is measured only where the world actually changed, and the rows
carry `detection_delay_observations = -1` otherwise. A **second** number,
`establishment_delay_observations`, was added, because the mechanism needs a witness corner
and a confirmation before it may establish anything.

## F-11 — MAJOR — the retained rows are a hand copy that nothing compares against a fresh run

**RESOLVED.** `scripts/dwa-retain.py --check` now compares the retained rows with the rows
the last test run produced and **fails** when they differ.

## F-12 — MAJOR — the measured rows and the gate are different experiments

**RESOLVED.** One budget for both: `WorldAdaptationPolicy.DEFAULT_MAX_PROBES_PER_INVESTIGATION`
is **3**, the gate and the rows both use it, and the rows carry the budget in the artefact
name.

## F-13 — MAJOR — the arm's main family is selected using the world's truth

**DISCLOSED, NOT CHANGED.** The selection rule is frozen and the report says plainly that
the headline arms use the two families that **contain** the truth, so the rows are not a
sample of families.

## F-14 — MAJOR — the unreliable instrument is placed at the same corner as the discrepancy

**RESOLVED BY MEASUREMENT, and the answer is a RETAINED NEGATIVE.** A new arm,
`B-UNRELIABLE-CONTROL`, places the fault at the **control corner** — the one the mechanism
reaches for. The measurement is in the retained rows: the mechanism does **not** establish a
change there, but it does record a family-misspecification signal, and that signal is
**unsound under an instrument that lies consistently**. See the report, §7.

## F-15 — MAJOR — the "budget exhausted" claim is broader than the code

**RESOLVED.** The budget exhaustion is now its own ledger kind (`BUDGET_EXHAUSTED`), it is
written once, it **closes** the open question, and the report says exactly that.

## F-16 — MINOR — the design document is pinned while still declaring the experiment unexecuted

**NOT FIXED, DELIBERATELY.** The design document is pinned by the **predecessor wave's**
historical manifest, and editing it would break that historical pin. The note that the
experiment is executed lives in this wave's report and in the checkpoint.

## F-17 — MINOR — the `mainFamily` comment states a criterion the code does not implement

**RESOLVED.** The comment now states the rule the code implements — truth containment — and
the selection effect is stated with it.

## F-18 — MINOR — the authorization-refusal control had a one-version slack

**RESOLVED.** The assertion is now an equality, and the arm establishes the model **before**
the refusal is measured, so the refusal is measured against a model that exists.

## F-19 — MINOR — the "the investigation SPENT observations" assertion is nearly vacuous

**RESOLVED.** The assertion now compares the probe count with the learning journey's own
probe count.

## F-20 — MINOR — the RED reproduction was not a single-variable switch

**RESOLVED by F-7** and by the re-run: the RED's failures are now all attributable to the
mechanism being off.

## F-21 — MINOR — the store's schema changed while `SCHEMA_VERSION` stayed at 5

**RESOLVED.** `SCHEMA_VERSION` is **6**.

## F-22 — MINOR — a throwaway diagnostic is committed into the test tree

**RESOLVED.** `DwaDiagnosticTest.java` was **deleted**. It is not in the patch.

## F-23 — MINOR — the authors' `sources_read` declarations are self-reports

**DISCLOSED.** The declarations name concrete paths and the gate checks them by path
containment, but no authoring transcript is retained, so the declarations are **unverified
self-reports** beyond that check. The report says so.

## F-24 — MINOR — there is no announced disabled arm

**RESOLVED.** The rows carry a `C-ANNOUNCED` arm: the mechanism off, the world announcing.

## F-25 — NIT — `probes_during_learning` counted investigation probes too

**RESOLVED.** The key is `probes_during_journey`, and the investigation's cost is counted
separately as `investigation_discrimination_probes`.

---

## WHAT THE REVIEW CONFIRMED

The review confirmed, on the tree it read: **no label leak into the unannounced arm** (the
only channel is `announcedRegime()`, which is empty when the world does not announce);
**no gold in product logic** (no production class reads the oracle, the families, the
instrument or a reserved identity); the **WMR history intact**; the six states genuinely
separate; held evidence never constraining a model; the family never expanding; the epoch
activation atomic; and the report "unusually honest (it publishes its own two structural
blockers and its own wrong forecast in the disabled arm)".

## THE REVIEW'S OWN SMALLEST NEXT EXPERIMENT

> "make 'the reserved path is inert' a property of EVERY arm, not of one arm, and let the
> retained rows carry it as a measured column."

**DONE.** The reserved path is now inert **by construction** — the investigation override is
guarded by the reserved flag — and the rows carry `reserved_request_probes` and
`reserved_request_ledger_writes`, both **0** in every arm, with the retention script failing
on a non-zero value.
