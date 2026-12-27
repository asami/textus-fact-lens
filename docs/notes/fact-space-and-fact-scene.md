# FactSpace and FactScene

Status: working note, not a contract\
Date: 2026-12-25\
Plan: [Phase 1](../phase/phase-1.md)\
Rationale: [Why a separate component provides FactScenes](../journal/2026/12/2026-12-25-fact-lens-establishment.md)

Textus Fact Lens turns joined knowledge into input for reasoning. It builds a
FactSpace from the IdeaSpace, lets rules extend the Facts, and provides the part
that suits one user and purpose as a FactScene through MCP. This note describes
the design. Of the three stages Information, Idea and Fact, this component provides the
last, and `textus-knowledge-workbench` is where people confirm the first. Content is marked **Decided** (by the owner), **Proposed** or
**Open**. Nothing is implemented.

## Terms

| Term | Meaning | Owner |
| --- | --- | --- |
| Information | Knowledge that a person has confirmed and registered through the Workbench | `textus-knowledge-workbench`; CNCF stores it |
| Idea | The abstraction over Information, BoK terms and Entities | The owner of each source |
| IdeaSpace | The whole of the joined Ideas | Textus SIE |
| Fact | The basic unit of meaning that the Rule Engine handles: an object, or a term/predicate/term triple | The Rule Engine contract in CNCF |
| FactSpace | The whole of the Facts made under criteria common to every user | Textus Fact Lens |
| FactScene | The Facts selected for a user context and parameters such as interests | Textus Fact Lens |

A Fact is either data or derived. A conclusion of generative AI is not a Fact.
It is unconfirmed AI explicit knowledge. Once a person confirms it in the Workbench and it
is registered as Information, it becomes an Idea and can return as a Fact.

## Flow

```text
IdeaSpace (SIE)
   |  snapshot, and search that connects RDF information
   v
common criteria --> Facts --> Rule Engine (CNCF) --> derived Facts
                       |                                 |
                       +------------ FactSpace ----------+
                                        |
            user context, permissions, interests, purpose
                                        v
                                    FactScene --> MCP --> generative AI
```

## Responsibilities

**Decided**

- Build and hold the FactSpace internally.
- Make a FactScene from the user context, including authentication and
  authorization, and from parameters such as interests.
- Provide it through MCP. There are no update operations.
- Extend Facts with rules. The Rule Engine stays in CNCF, and this component
  calls it.

**Decided for others**

| Component | Responsibility |
| --- | --- |
| `textus-knowledge-workbench` | Candidates, and the approval, registration and revision of Information |
| Textus SIE | Joins and searches Ideas, and connects RDF information to derive new Facts. It does not use the Rule Engine |
| CNCF | Rule Engine, Operations, Events, Jobs, MCP publication, and the contracts between the components |
| Component that owns a source | The authoritative data |
| Component that owns a rule | The standard rule model written in CML |

## Building the FactSpace

**Proposed**

1. Take one snapshot of the IdeaSpace.
2. Apply the common criteria: versions, validity period, confirmation state, and
   the type definitions and rules in use. These are the same for every user.
3. Translate Ideas into Facts. An Entity becomes an object. A relation from RDF
   can stay a triple.
4. Request the content that SIE derives by connecting RDF information, with its
   premises.
5. Evaluate the RuleSets for deriving Facts, by identifier and version, through
   the CNCF RuleEngine SPI. Business decisions use other RuleSets.
6. Publish the complete result as one version. If a step fails, keep the
   previous version and report the failure.

A FactSpace names the versions of the IdeaSpace, rules and type definitions it
was made from. It can be made again and is never an authoritative source. Rule
conclusions are not written back to the IdeaSpace.

It also has to be rebuilt when a validity period starts or ends, even if no
source changed. While the IdeaSpace is newer than the FactSpace, the older
version is used and marked as waiting for a rebuild.

### Ideas before and after approval of their meaning

The owner sees a need both for using Ideas for Information before their meaning is approved
and for not using them (2026-12-27).

**Decided** (2026-12-28 JST): an Idea before approval holds only the content of the
registered Information. A candidate for its meaning that no person has confirmed does not
reach a Fact.

**Proposed**, shared with goldenport-cncf PR 8:

- The state of an Idea is one of the common criteria. The default is approved only.
  Exploration can choose to include Ideas before approval.
- Each choice has its own FactSpace, and a request for a FactScene selects one. Filtering
  one mixed FactSpace afterwards is not enough, because a calculation, a condition over all
  values or an unknown result can change with the Ideas that were included.
- A FactSpace that includes Ideas before approval is built only where it is configured.
- A Fact carries the state of its premises. A derived Fact counts as approved only when
  every premise is approved. The FactScene names the choice it was made from.

### Rule evaluation

**Decided** for the rule evaluation in step 5:

- An object enters as a copy that does not change during evaluation.
- A derived result is a triple by default.
- An association with several values needs an explicit quantifier, all or any, in the rule.
- The engine evaluates the standard rule model directly. There is no separate
  InferenceEngine to call.

## Making a FactScene

**Proposed**

- Select Facts by target, depth of relations, interest and purpose, within
  limits.
- Ask the owner of each source whether the user may read it, through the CNCF
  source-read contract. No answer means that the Fact is withheld.
- Return a derived Fact only when the user may read its target and every
  premise. A hidden premise and an absent one give the same answer.
- Give each Fact its class, grounds and definition versions, and give the
  FactScene the version of its FactSpace.
- Name terms as the BoK defines them, so that a prompt and its Facts use the same
  words.

The FactSpace contains Facts for every user. No operation returns it before
narrowing.

## Reasons and grounds

**Decided:** every rule evaluation gives a reason, including a Constraint or
Guideline that is false. The value of the Function and the reason are separate. An
evaluation returns a `Determination`, which holds the value and a `Conclusion` that
explains it.

**Proposed**, following the CNCF note:

- A reason refers to the Facts used by identifier, version and attribute. It
  may also hold the values that decided the result. A confidential value is held
  as `Confidential`, the goldenport-core type that masks it in logs and other output
  ([goldenport-core PR 2](https://github.com/asami/goldenport-core/pull/2)).
- The value becomes the derived Fact. Its grounds, which are the rule, its version and
  the Facts used, are taken from the Conclusion of the Determination. No second
  provenance structure is kept.
- An outcome of not matched or unknown derives no Fact.
- A derived Fact is still withheld as a whole when a premise is hidden. For a
  Constraint or Guideline evaluated on request, such a user gets only the message.
  Neither answer shows that a hidden premise exists.
- Masking protects logs and does not replace the permission check. The details of a
  reason go only to a user who can read every Fact used.
- The Rule Engine does not check permission. This component does, before it returns
  a reason.

## Dynamic inference

**Proposed:** a request can evaluate a permitted RuleSet with declared
conditions, such as a base year. The engine receives only premises the user may
read. The result states the conditions and is not stored in the FactSpace. Only
the Rule Engine runs, because the RDF derivation is already in the FactSpace.

## Unknown

**Decided:** when an attribute that a rule needs is missing or conflicting, the
result is unknown, kept apart from not matched. A Constraint stops processing on unknown.

**Proposed:** a FactScene reports unknown with the missing attributes, unless
naming them would reveal content the user may not read. Refusal, unknown and
failure are different results, with the exception above for hidden premises.

## Public surface

**Proposed**, with provisional names:

| Operation | Result |
| --- | --- |
| Get a FactScene | Facts and relations for a target, interest and purpose |
| Explain a Fact | Reason, premises, rule versions and sources, for a user who may read all of them |
| Infer with conditions | Conclusions under declared conditions, not stored |
| Status | Versions, and whether a rebuild is waiting |

Rebuilding is an internal operation that a CNCF Job calls. It is not published
through MCP.

## Open questions

| Question | Settled by |
| --- | --- |
| Whether RDF derivation is part of an SIE search or an operation of its own | CNCF P114-11 |
| Form of the source-read contract, and who permits disclosing a conclusion without its premises | CNCF P114-11 and the owner |
| How a triple and a derived Fact get their confidentiality class. Proposal for a derived Fact: the highest class among the Facts used | CNCF P114-04, Phase 1 |
| Whether the proposal on Ideas before and after approval of their meaning is accepted, and who may request Facts that include those before approval | The owner, CNCF P114-11.h, Phase 1 |
| Storage of the FactSpace, sharing between runtimes, and full or partial rebuild | Phase 1 |
| Which requests compare the source versions before answering | Phase 1 |
| A question about a past date, which needs a FactSpace for that date | Phase 1 |
| How interests and purpose are declared, and the form of the FactScene | Phase 1 |
| Combining a type that a rule derived with the type hierarchy in SIE | Phase 1, SIE Phase 8 |

## References

- CNCF: [goldenport-cncf PR 8](https://github.com/asami/goldenport-cncf/pull/8),
  notes `idea-and-fact-space-architecture.md` and
  `standard-rule-model-provisional-specification.md`.
- Technical guide (Japanese):
  [textus-technical-documentation PR 1](https://github.com/asami/textus-technical-documentation/pull/1).
