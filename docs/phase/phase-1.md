# Phase 1: FactSpace and FactScene Baseline

status=planned
planned_at=2026-12-25
strategy=[Textus Fact Lens Development Strategy](../strategy/textus-fact-lens-development-strategy.md)
checklist=[Phase 1 Checklist](phase-1-checklist.md)
notes=[FactSpace and FactScene](../notes/fact-space-and-fact-scene.md)
depends_on=CNCF Phase 114 (planned in [goldenport-cncf PR 8](https://github.com/asami/goldenport-cncf/pull/8)), SIE Phase 8 for P1-E

## Stage Status

- Current status: PLANNED
- Owner: Textus Fact Lens maintainers
- Update rule: Update this Phase and its checklist only from accepted
  specifications, executable evidence, review evidence, or an explicit scope
  decision.
- Entry rule: P1-A can start. P1-B and later start only after the owner accepts
  the P1-A specification.

## Goal

Prove one complete route: an IdeaSpace snapshot becomes a FactSpace, rules extend
its Facts, and two users with different permissions receive different FactScenes
through MCP.

## Scope

- Specification of the FactSpace, the FactScene, their versions and failures.
- A CAR project in the standard Cozy form.
- Build, extend, publish and rebuild a FactSpace version.
- Make a FactScene, explain a Fact, and infer with declared conditions.
- Read-only MCP publication through CNCF.

## Non-Goals

- Building or searching the IdeaSpace, and RDF reasoning. SIE owns them.
- A Rule Engine, a rule editor, or approval of rules.
- Update operations, and registration of conclusions as Candidates.
- Execution of generative AI.
- Partial rebuild, sharing between runtimes, and a FactSpace for a past date,
  unless P1-A finds that the baseline needs them.

## Work Groups

| Group | Result | Depends on |
| --- | --- | --- |
| P1-A Specification | Accepted contract for both stages, disclosure and operations | CNCF P114-11 for shared contracts |
| P1-B CAR baseline | Component boundary in CML, build, empty read-only operations | P1-A |
| P1-C FactSpace | Versioned build with rule extension, using the CNCF test implementation of the IdeaSpace SPI | P1-B, CNCF P114-05 (result metadata, which needs a goldenport-core release), P114-07 (evaluation by identifier) and P114-12 |
| P1-D FactScene | Selection, disclosure, explanation, dynamic inference and MCP | P1-C, CNCF P114-13 (source-read contract) |
| P1-E Joined route | The same scenarios with SIE and a rebuild request from a CNCF Job | P1-D, SIE Phase 8 handoff |
| P1-F Closure | Validation, document alignment and independent review | P1-E |

P1-C and P1-D use the test implementation supplied by CNCF, so they do not wait
for SIE. Phase 1 does not close without P1-E.

## Completion Conditions

Phase 1 closes only when every checklist item is checked. Planning starts no
implementation.
