# Textus Fact Lens Development Strategy

status=active
scope=internal development strategy
updated_at=2026-12-25

## Purpose

Textus Fact Lens provides Facts as input for reasoning. It builds a FactSpace
from the IdeaSpace of Textus SIE, extends it with rules, and provides a FactScene
for a user context through MCP. Of the three stages Information, Idea and Fact, it covers
the last. People confirm Information in Textus Knowledge Workbench.

Current execution state belongs in `docs/phase/`. This strategy gives the
direction and the order of Phases.

## Development Principles

- Provide, never update. Sources are corrected by their owners.
- Keep the stages apart: Ideas belong to SIE, Facts to this component.
- Extend Facts with rules through the CNCF Rule Engine. Do not add a second
  engine, a rule editor or an authoritative rule copy.
- Apply common criteria when building, and the user context when providing.
- Every Fact names its class, grounds and versions.
- Do not reveal that a hidden premise exists.
- Keep conclusions of generative AI outside the FactSpace.
- Depend on the contracts of CNCF, not on the internals of SIE, a store or a
  reasoner.
- Accept a specification before implementing it.

## Component Relationships

| Component | Relationship |
| --- | --- |
| CNCF | Supplies the Rule Engine, the IdeaSpace SPI, the source-read contract, Jobs and MCP publication |
| Textus SIE | Supplies IdeaSpace snapshots and search through the SPI |
| Textus BoK | Owns terms. They arrive through SIE; there is no direct dependency |
| Components with Entities or rules | Own sources, read decisions and the standard rule model |
| Textus AI | Executes generative AI. It receives a FactScene as input and does not own it |
| Textus Knowledge Workbench | Is where people confirm Information, which reaches this component as Ideas. Receives conclusions as Candidates through its own operations. This component does not call it |

## Phase Overview

### Phase 1: FactSpace and FactScene Baseline

Settle the specification, establish the CAR project, and prove one route from an
IdeaSpace snapshot to a FactScene over MCP with two users.

Status: Planned. See the [plan](../phase/phase-1.md) and the
[checklist](../phase/phase-1-checklist.md).

### Later work, not scheduled

- Partial rebuild and sharing a FactSpace between runtimes.
- A FactSpace for a past date.
- Operation at larger volumes, and release of a public CAR.

## Current Priority

Phase 1 specification work, together with CNCF P114-11. Implementation has not
started.
