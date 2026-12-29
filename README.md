# Textus Fact Lens

Textus Fact Lens provides Facts as input for reasoning, by generative AI and by
applications. It builds a FactSpace from the IdeaSpace of the Textus Semantic
Integration Engine (SIE), extends it with rules, and provides the part that suits
a user and a purpose as a FactScene through MCP.

**Status:** design stage. This repository has no implementation yet, and the
design can change.

## Development roadmap

**[NICT demo · 22 January 2027](docs/phase/nict-demo-2027-01-22.md)**
requires BoK, SIE, Fact Lens and approved Workbench Information together.
Start the P05-01 connection probe alongside P01-02. Deliver one end-to-end
case across all five phases before expanding each phase's coverage.

Fact Lens drives the shared Textus retrieval architecture. Establish a
working search and explanation path with Textus BoK, SIE and Fact Lens
first. Then add approved Information from Textus Knowledge Workbench
through SIE and reuse the same MCP operations. CNCF supplies the runtime
and inference SPI throughout.

The first pilot asks which BoK entries match a term, in which sense and
on what evidence. The second asks “Which publications before 1945 contain a chapter
about tides?” A reader can follow the answer to the exact edition, source
passage and survey rule. A second case tests whether an affiliation can be
shown without revealing a private contract.

| Order | Deliverable | Acceptance |
| --- | --- | --- |
| 1 | [Fact identity and the first CAR](docs/phase/phase-1.md) | [Checklist](docs/phase/phase-1-checklist.md) |
| 2 | [FactSpace and reproducible inference](docs/phase/phase-2.md) | [Checklist](docs/phase/phase-2-checklist.md) |
| 3 | [FactScene and disclosure](docs/phase/phase-3.md) | [Checklist](docs/phase/phase-3-checklist.md) |
| 4 | [Three-component MCP pilot](docs/phase/phase-4.md) | [Checklist](docs/phase/phase-4-checklist.md) |
| 5 | [Add Workbench Information](docs/phase/phase-5.md) | [Checklist](docs/phase/phase-5-checklist.md) |

All five phases are planned. The first two establish the input and inference
contracts. Phase 3 verifies disclosure before Phase 4 exposes the MCP tools.
The [design journal](docs/journal/fact-lens-pilot.md) records the proposed
decisions, examples, upstream dependencies and source documents.

## Concepts

| Term | Meaning |
| --- | --- |
| Idea | The abstraction over Information, terms in a Body of Knowledge (BoK), and Entities |
| IdeaSpace | The whole of the joined Ideas, built and searched by SIE |
| Fact | The basic unit of meaning that the Rule Engine handles: an object, or a term/predicate/term triple |
| FactSpace | The Facts made from the IdeaSpace under criteria common to every user, including what rules derive |
| FactScene | The Facts selected from the FactSpace for a user context and parameters such as interests |

```text
IdeaSpace (SIE) --> FactSpace --> FactScene --> MCP --> generative AI, applications
                    [      Textus Fact Lens     ]
```

The user context includes authentication and authorization, so two users can
receive different FactScenes from the same FactSpace.

## Responsibilities

| Component | Responsibility |
| --- | --- |
| Textus Fact Lens | Builds the FactSpace, makes FactScenes, and provides them through MCP |
| Textus SIE | Builds and searches the IdeaSpace, and connects RDF information to derive new Facts |
| Cloud Native Component Framework (CNCF) | Provides the Rule Engine and the runtime that the component runs on |
| Owner of each source | Keeps the authoritative data and corrects it |

Textus Fact Lens is read-only. It has no operation that updates a source, and it
does not edit or approve rules. Conclusions of generative AI are not Facts and do
not enter the FactSpace.
