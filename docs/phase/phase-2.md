# Phase 2: FactSpace and reproducible inference

## Stage Status

- Status: `PLANNED`
- Entry: Complete [Phase 1](phase-1.md) and carry forward its examples and open dependencies.
- Acceptance: [Phase 2 checklist](phase-2-checklist.md)

## Objective

Construct a shared, revisioned FactSpace. Start with a bounded in-memory snapshot and a full rebuild on input changes.

## Steps

### P02-01 — Read and normalize

Read the selected BoK generation through the agreed boundary. Keep candidate
hits separate from BoK-confirmed senses. Project confirmed term, definition
and relation assertions with typed values and evidence. Compare exact lookup,
alias search and ambiguous search. Use a bounded complete example to detect
missed results. A ranked subset cannot prove absence.

### P02-02 — Apply approved rules

First return a recorded definition without inference. Then use a pilot rule
to select entries for a topic from an explicit concept link and an approved
topic mapping. Keep this survey selection distinct from BoK terminology.
Use CNCF InferenceEngine through the component SPI. Give each grounded
derivation a distinct output ID and group equivalent claims in Fact Lens.
Preserve rule version and every premise per alternative. Bound recursive work.
See the [adapter design](../journal/fact-lens-pilot.md#rule-adapter).

### P02-03 — Refresh consistently

Build a replacement from one consistent selection of inputs and rules. Publish only a complete snapshot. If a change is known but rebuilding fails, withhold affected claims. Re-evaluate on source corrections, rule withdrawal or replacement, and vocabulary changes. Use explicit refresh and revision checks before considering incremental maintenance.

## Closure

Run focused checks for each step and the integrated suite at phase close.
Record the candidate, observed results and unresolved issues against the
checklist. Carry the verified examples into the next phase.
