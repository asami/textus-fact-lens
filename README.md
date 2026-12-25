# Textus Fact Lens

Textus Fact Lens provides Facts as input for reasoning, by generative AI and by
applications. It builds a FactSpace from the IdeaSpace of the Textus Semantic
Integration Engine (SIE), extends it with rules, and provides the part that suits
a user and a purpose as a FactScene through MCP.

**Status:** design stage. This repository has no implementation yet, and the
design can change.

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

## Documents

- [FactSpace and FactScene](docs/notes/fact-space-and-fact-scene.md): design
  note, with what is decided, proposed and open.
- [Development strategy](docs/strategy/textus-fact-lens-development-strategy.md)
  and [Phase 1](docs/phase/phase-1.md): plan. Phase 1 has not started.
- [Why a separate component provides FactScenes](docs/journal/2026/12/2026-12-25-fact-lens-establishment.md):
  design rationale.
