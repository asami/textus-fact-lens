# Fact Lens pilot decisions

Status: proposed for implementation. The source papers leave disclosure,
rule selection and execution timing open.

## Search architecture driven by the pilots

Start with BoK → SIE → Fact Lens → MCP. Add Workbench → SIE in Phase 5.
These arrows describe information flow. BoK already publishes generations
through SIE KnowledgeFederation. Fact Lens reads through supported contracts.
The source owner performs publication, replacement and removal.

| Question | Owner | Evidence to retain |
| --- | --- | --- |
| Which sense does this label denote? | BoK | Vocabulary, concept, generation and definition locator |
| Which entries or passages might match? | SIE | Source, indexed revision, retrieval method and coverage |
| What does the record assert? | Workbench from Phase 5 | Approved Information identity, revision, edition and passage |
| Which scoped claims follow and may be shown? | Fact Lens using CNCF | Authorized support paths and rule versions |

At each integration step, compare the same query against the source,
the SIE response and the resulting scene. Record expected and observed
identifiers, omissions, ranking and provenance. A search hit is a candidate.
Require owner-confirmed meaning before using it as a premise. Preserve
unresolved senses and distinguish partial retrieval from an empty complete
result. Apply permissions before releasing any candidates to clients.

Qualify SIE dataset access first. Verify coverage, version and access fields
before using them for cross-source joins. Keep RDF and vector access inside
SIE. Feed reproducible gaps back to SIE for general retrieval, BoK for
terminology and Workbench for canonical readback. Confirm the fix through
the same Fact Lens scenario before closing each integration gap.

## SIE retrieval contract

Baseline inspected in SIE 0.2.0, commit `984d8a4`. Check tool discovery
in the deployed assembly. `SemanticRetrieval.status` reports provider
readiness. Verify actual dataset visibility with a known hit separately.

- `query(text, sourceId?, limit?)` returns chunks with source and document
  IDs, text and optional scores and metadata. In this implementation a
  source filter selects vector retrieval only. Without a filter, vector
  hits consume the limit first and RDF concept search uses remaining slots.
  Empty RDF results alone cannot establish that a concept is absent.
- `explain(entityType, id)` retrieves entity context, taking graph matches
  first and filling remaining slots with vector results. Fact Lens must
  reconstruct a proof from authorized premises and rule versions separately.
- Set `registerKnowledgeSpace=false` explicitly for both reads. Its default
  is true. Verify the demo leaves KnowledgeSpace unchanged. Treat optional
  KnowledgeFrame content as retrieval context.
- `KnowledgeFederation.queryDataset` is a source-scoped component operation.
  Compare its results with generic discovery using the same generation.
  Document coverage differences before selecting the production path.

### Target IdeaSpace and owner handoffs

Carry source namespace, native identity and revision alongside a shared
Idea reference. Explicit links connect a BoK concept, an Information
assertion and an Entity such as a publication edition. Two records about
the same edition keep their own identities. Verify that graph traversal
returns typed links and evidence for each hop. Require definition versions
for RDF entailments. Search scores alone cannot establish identity.

Use the Phase 5 scenario to measure which links are available today.
For each missing link, report the source pair, reader, expected IDs,
observed candidates and smallest failing query to the responsible owner.
SIE owns general federation, graph traversal, semantic inference and access
filtering at retrieval. Source owners decide access and authoritative meaning.
Fact Lens rechecks visibility across the complete proof. Test direct SIE
access separately because clients can bypass Fact Lens. Restrict the demo
index to approved audience-safe content if per-reader filtering is unavailable.
Record that limitation and keep restricted evidence behind authorized reads.

## Rule adapter

Bind one bounded context to WorkingMemory and call the CNCF InferenceEngine
SPI with RuleSet, RuleProgram and that memory. Translate derivedFacts and
explanations back to scoped claims. The current built-in evaluator requires
unique derivation output IDs and collects references from both operands
of OR. Express independent alternatives as separate derivations with
distinct IDs. Resolve all premise IDs to the original assertions and
retain alternative proofs when merging equal conclusions. Test this with
the public and restricted paths below before considering a CNCF extension.

## Drools integration

CNCF Phase 114.1 HDR-03 and HDR-08 plan a real external provider. Confirm
availability with its owner before integration. Keep KIE, trusted DRL and
session lifetime in a separately packaged provider. CNCF core and the Fact
Lens CAR must also run with only the built-in provider. Select a stable
[Drools 10 release compatible with Java 17](https://kie.apache.org/docs/10.1.x/drools/drools/release-notes/index.html)
and record actual versions and class origins during packaged execution.

Use one approved rule revision and identical typed inputs. Map the two
pilot rules into a built-in program and equivalent provider-owned DRL.
Reject unsupported expressions explicitly. Return ordinary CNCF results.
Compare scoped conclusions and each set of premise IDs independently of
firing order. Keep engine identity as diagnostic evidence. Only approved
rules run. MCP clients supply query parameters, never executable rules.

In the provider test, logically insert one conclusion keyed by claim and
scope. Track separate justifications keyed by rule revision and premise
IDs so independent supports do not overwrite one another. Remove the
public support first. The auditor retains the conclusion and the public
reader loses access. Correct the remaining premise and verify retraction.
Expose distinct derivation IDs in CNCF results. Compare each snapshot
with a fresh built-in run and pass it through the same scene projection.
The stateful test stays inside the provider. Ordinary Fact Lens requests
use the immutable SPI. Dispose sessions between runs and re-evaluate
current source revisions after restart. Never retract source Information.

## What makes a conclusion visible?

Suppose a register states that A is affiliated with B. Independently, a
Commons rule infers the same relation from membership and a contract.
Keep both derivations on one scoped claim. A path requires all of its
premises. Any one complete permitted path can justify the claim, subject
to permission for the claim itself. Reapply this recursively. A reader
permitted to see a conclusion but unable to see any complete path gets
no result in the pilot. Any exception needs a separate owner policy.

| Available support | Public reader | Authorized auditor |
| --- | --- | --- |
| Register only | Register | Register |
| Membership and restricted contract only | No result | Rule and both inputs |
| Both paths | Register | Both paths |
| Both paths, purpose excludes contracts | Register | Register |
| Neither path or conclusion denied | No result | No result |

For the public reader, compare the first and third rows through all three
MCP operations. Even a hint that another proof exists can disclose the
contract. Keep the internal proof graph separate from the visible response.
Limit the first rule set to positive derivations. Absence, unrestricted
aggregates and negation over private data require separate disclosure rules.

## Execution and ownership

1. SIE owns identity links, vocabulary interpretation and RDF entailment.
   Check its actual retrieval and explanation responses before committing
   to an adapter. Request missing revisions, support links or visibility
   resolution from the relevant owner. Do not infer access from a search hit.
2. Fact Lens projects a bounded snapshot and indexes claims by typed
   subject, predicate, value and scope, or by identified relation and roles.
   Keep the bibliographic edition separate from the revision of its record.
   Each assertion references its owner, record revision and passage.
3. The Commons owner supplies the applicable approved rule revision.
   CNCF evaluates it. Fact Lens connects the resulting scoped conclusion to
   its premises. Confirm that the engine exposes adequate support references
   for each alternative. If it cannot, request the missing contract from
   CNCF and withhold unsupported results.
4. Materialize common positive derivations on refresh. Resolve access and
   purpose at query time. Compare the cost of full rebuilds with measured
   pilot workloads before adding incremental storage or shared caches.
5. Applications compose the answer and may suggest hypotheses. Editors
   confirm corrections at the source. Fact Lens consumes the revised record
   on refresh. Editing, approval and AI feedback writes stay with the owners.

## Design sources

- [KnowledgeHub, inference and MCP, 26 December draft](https://drive.google.com/file/d/1JXvTaFc4Q0EYnDMdpIidiKfTHNQbM_ia/view) — research scenario and three reads.
- [Inference architecture](https://drive.google.com/file/d/1Y2pHJM5VnYEqEMlxVdNs6G5lQ7QWmsz5/view) — search, semantic entailment, rules and hypotheses.
- [Information and Rule Engine](https://drive.google.com/file/d/1-LmcV7TlTGZIBWI3dEtaYWTFjcUSuN9p/view) — edition identity, provenance and comparison boundaries.
