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

Qualify the built-in provider first and use it to prepare the NICT demo.
When an installable Drools provider is available, connect it through the same
SPI. Limit the initial mapping to the topic rule and the Phase 5 publication
cutoff. Compare conclusions and support sets using the
[Drools integration procedure](../journal/fact-lens-pilot.md#drools-integration).

#### CNCF provider handoff

Coordinate with [CNCF Phase 114.1 HDR-03](https://github.com/asami/goldenport-cncf/blob/main/docs/phase/phase-114.1.md#hdr-03-symbolic-inference-adapter).
Provider development continues on the CNCF development branch in
SimpleModeling. The December 29, 2026 reply reports HDR-03 as `PLANNED`,
with CNCF Rule / Domain Decision Architecture as the planned owner. The
individual owner, branch name, source commit and artifact coordinates are
still unconfirmed. The reply found no Drools provider in the CNCF `main` or
locally published `0.5.12-SNAPSHOT` it inspected. **Availability by January 8,
2027 is unconfirmed. The earliest delivery date is unknown.**

The remaining work reported by SimpleModeling is implementing and packaging
the two pilot rules, starting the explicitly bound provider on Java 17, and
verifying its results, failures and support withdrawal. Confirm the following
with the CNCF owner.

- **Artifact.** Obtain the exact branch and source commit, the installable
  provider artifact and its coordinates or location, and the compatible CNCF,
  Drools and Java versions. Keep KIE and trusted DRL in the provider package
  so the built-in configuration can run without Drools dependencies.
- **Runtime binding.** Obtain a working `assembly.spi.bindings` example
  that identifies the Fact Lens `inference-engine` socket and the provider
  component and instance. The built-in provider matches the contract even
  when an engine selection is present. Bind Drools by component and instance
  on a required socket. The existing resolver returns `serviceUnavailable`
  when it cannot resolve that provider. Verify the package load diagnostic
  with the delivered artifact.
- **Derivation results.** The existing SPI can represent independent
  derivations with distinct output IDs by combining
  `RuleInferenceResult.ruleSet.version` with each explanation's `ruleId`,
  `resultFactIds` and `sourceFactIds`. Confirm with the real provider that
  every active derivation returns its complete set of premise IDs.
  The built-in evaluator gathers references from both operands of `OR`.
  Fact Lens groups equivalent scoped claims, resolves premise IDs to source
  records, revisions and passages, and exposes only complete permitted proofs.
- **Rule mapping and failures.** Identify the trusted DRL mapped to each
  approved pilot rule revision. Drools behavior for unsupported expressions
  and rule-version mismatches is still open. Confirm that both return
  structured failures through `infer`.
  Confirm that results contain CNCF values and that session state stays
  inside the provider.

### P02-03 — Refresh consistently

Build a replacement from one consistent selection of inputs and rules. Publish only a complete snapshot. If a change is known but rebuilding fails, withhold affected claims. Re-evaluate on source corrections, rule withdrawal or replacement, and vocabulary changes. Use explicit refresh and revision checks before considering incremental maintenance.

Exercise support withdrawal inside one isolated Drools session and compare
each state with fresh built-in inference. Ordinary Fact Lens refreshes call
the snapshot-based SPI with current source revisions. Dispose of the test
session and rebuild the scene from current sources after restart.

Use the [January 15 engine decision](nict-demo-2027-01-22.md#january-15-engine-decision)
to select the NICT demo configuration. Continue built-in demo preparation
while the Drools delivery date is open. Select Drools on January 15 if the
required checks pass with the real provider. Otherwise use the prepared
built-in configuration and keep outstanding Drools checks open in Phase 2.

## Closure

Run focused checks for each step and the integrated suite at phase close.
Record the candidate, observed results and unresolved issues against the
checklist. Carry the verified examples into the next phase.
