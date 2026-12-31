# Phase 1: Fact identity and the first CAR

## Stage Status

- Status: `PLANNED`
- Entry: Use the [pilot decisions](../journal/fact-lens-pilot.md) and confirm the proposed disclosure rule with the data owners.
- Acceptance: [Phase 1 checklist](phase-1-checklist.md)

## Objective

Build a loadable Fact Lens CAR and settle what a reader can learn from a single conclusion. Use synthetic examples before requesting new upstream capabilities.

## Steps

### P01-01 — Define the example

Choose an actual term and its definition from a published BoK generation.
Capture its source locator and concept ID. Add controlled examples with an
alias, a homonym and two paths to one claim. Use a public register and a
restricted contract as a separate synthetic disclosure case. Phases 1–4
must run without Workbench or bibliographic data.

### P01-02 — Agree on the read boundary

Trace BoK publication into SIE KnowledgeFederation and inspect queryDataset
against the selected generation. Compare results with BoK searchTerms and
explainTerm. Check caller scope before selecting an API. If only the owner
may query a dataset, use an authorized BoK read backed by SIE or request a
scoped SIE read. Never impersonate the publisher. Compare SemanticRetrieval
query and explain for broader discovery without assuming they see this dataset.
Map identity, generation, locator, permission and completeness to actual fields.
Give each gap an owning component, failing example and expected response.

Replay the [SIE retrieval contract](../journal/fact-lens-pilot.md#sie-retrieval-contract)
using a known term, an entity and a missing ID. Compare generic and scoped
results with the same limit. Check tool exposure and read-only behavior.

### P01-03 — Build the component

Use project.yaml and CML to generate a Textus CAR with Cozy. Select released dependencies compatible with the CNCF baseline at implementation time and record versions. Model Fact, scoped claim, source assertion, derivation and scene context as typed values. Support typed triples and identified relation objects. Keep source revision, verification scope and verifier distinct from derivation kind. Use Record or JSON at adapters.

## Closure

Run focused checks for each step and the integrated suite at phase close.
Record the candidate, observed results and unresolved issues against the
checklist. Carry the verified examples into the next phase.
