# Why a separate component provides FactScenes

Date: 2026-12-25\
Status: design rationale, not a contract\
Related: [FactSpace and FactScene](../../../notes/fact-space-and-fact-scene.md), [Phase 1](../../../phase/phase-1.md)

## Problem

Generative AI should reason on explicit knowledge that Textus prepares: recorded
data, and what rules and RDF information derive from it. That input depends on
the user, their permissions and their purpose. The question was which component
prepares it.

## Alternatives

| Alternative | Reason it was not selected |
| --- | --- |
| Textus SIE makes and provides everything | SIE is close to a search engine and neutral to domains. It has no user permissions, and rules handle Facts, a stage above the Ideas it manages |
| Textus Knowledge Workbench publishes it through MCP | The Workbench handles Information and Candidates. Providing input for reasoning is a different responsibility |
| CNCF core holds it | CNCF provides the Rule Engine and contracts. A FactSpace is product data with its own versions and rebuilds |
| Each application makes its own | Permission checks and grounds would be implemented again in every application |

A separate read-only component was selected. The owner fixed its name as
`textus-fact-lens` on 2026-12-25: it shows the same Facts through the lens of a
user's context.

## Two steps instead of one

Making a FactScene directly from the IdeaSpace for every request was possible.
The owner separated a FactSpace, made under criteria common to every user, from
the FactScene made for a context.

- Rule and RDF derivation is done once instead of for every request.
- Common criteria and user permissions are different kinds of condition. Keeping
  them apart makes each one testable.
- The cost is a stored version that can lag behind the IdeaSpace, and a store
  that holds Facts for every user. The design therefore reports versions and has
  no operation that returns the content before narrowing.

## Names

The result for a context was first called a fact model. That name did not show
that it is a view of a situation, so the owner chose FactScene. The common stage
is the FactSpace, parallel to the IdeaSpace.

## Conclusions of generative AI

They were first considered as a third class of Fact. A later rule could then use
an unconfirmed conclusion as if it were established. They are now called
unconfirmed AI explicit knowledge and stay outside the FactSpace. After a person
confirms one and it is registered as Information, it returns through the
IdeaSpace as data.

## Dependencies

The component depends on contracts that do not exist yet: the IdeaSpace SPI, the
source-read contract and the revised Rule Engine, all in CNCF Phase 114. The
first Phase can settle its own specification and use test implementations before
SIE Phase 8 is complete. This keeps the specification ahead of the
implementation, as the owner asked.
